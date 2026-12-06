package com.github.xandergos.terraindiffusionmc.hydro;

import com.github.xandergos.terraindiffusionmc.infinitetensor.FloatTensor;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;
import com.github.xandergos.terraindiffusionmc.world.WorldTerrain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Continental drainage on the coarse grid (one cell = 256 native pixels, 7.68 km).
 *
 * <h2>Method</h2>
 * <ol>
 *   <li>The coarse model's 5th-percentile elevation ({@code p5}) stands for the valley floor of
 *       each cell. Cells whose mean elevation is below sea level are the sea.</li>
 *   <li>A priority flood from the sea (and the window edge) fills every closed depression to
 *       its spill level and gives each land cell one receiver, so all water finds a way down.
 *       On open slopes the receiver is the steepest way down. Across a filled depression,
 *       where the filled surface is flat, water takes the cheapest way to the depression's
 *       outlet along the lowest valley floors, as real rivers thread a basin along its
 *       valleys rather than straight across its ridges.</li>
 *   <li>Discharge accumulates downstream from local runoff. Runoff is precipitation minus
 *       actual evapotranspiration from the Budyko curve (Fu's form), with potential
 *       evapotranspiration from temperature. Rivers crossing dry land lose water to their
 *       bed, and filled depressions (lakes) lose open-water evaporation: a basin whose
 *       evaporation exceeds its inflow never spills and becomes endorheic.</li>
 * </ol>
 *
 * <p>In worlds since terrain version 3 ({@link WorldTerrain#naturalRivers()}) rivers lose less
 * on their way and only basins in truly arid country close, so nearly every river reaches the
 * sea, directly or through another river; channels are wider and deeper (see {@link #width} and
 * {@link #depth}).
 *
 * <h2>Determinism across the infinite world</h2>
 * The world is split into regions {@value #R} cells apart. Each region solves the drainage
 * on a window reaching {@value #H} cells beyond the area it is used for, so routing inside
 * that area is independent of where the window ends. Discharge of a cell is the bilinear
 * blend of the four nearest regions, so rivers whose basins are larger than a window change
 * width gradually rather than with a step at a region border. Every value is a pure function
 * of the world seed and the cell, whichever tile asks first.
 */
public final class HydroNetwork {
    /** Native pixels per coarse cell. */
    public static final int CELL = 256;
    /** Region spacing in coarse cells. */
    static final int R = 32;
    /** Extra halo around the area a region answers for. */
    static final int H = 24;
    static final int WIN = 2 * (R + H);

    public static final int SEA = 1, LAKE = 2, ENDORHEIC = 4, RIVER = 8, EDGE = 16;
    /**
     * Terrain version 4: downstream of a river, all the way to the sea or a closed basin, so a
     * river whose discharge dips below the threshold on its way (a lake's evaporation, a dry
     * stretch, the blend between regions) does not stop and start again.
     */
    public static final int TRUNK = 32;

    /**
     * Smallest discharge (m^3/s) drawn as a river: a catchment of a few hundred km² in a wet
     * climate, so streams begin well up their valleys. Smaller streams are not drawn.
     */
    public static final float RIVER_MIN_Q = 6f;
    /**
     * The same since terrain version 4: rivers begin further up their valleys (a catchment of
     * about a hundred km² in a wet climate), so they run longer and more of them join.
     */
    public static final float RIVER_MIN_Q_V4 = 2.5f;

    /** Smallest discharge drawn as a river in the current world. */
    public static float riverMinQ() {
        return WorldTerrain.riverHierarchy() ? RIVER_MIN_Q_V4 : RIVER_MIN_Q;
    }
    /** Filled depth (m) above which a cell counts as part of a lake/closed depression. */
    static final float LAKE_MIN_DEPTH = 3f;
    static final float FLOOD_EPS = 0.02f;
    /**
     * Aridity (potential over actual precipitation) above which a lake's evaporation can close its
     * basin, in worlds since terrain version 3: deserts such as the Great Basin, not steppe.
     */
    static final float ARID_BASIN_PHI = 3f;
    static final double YEAR_S = 3.156e7;

    /** D8 offsets (di, dj); index is the stored direction. */
    public static final int[] DI = {-1, -1, -1, 0, 0, 1, 1, 1};
    public static final int[] DJ = {-1, 0, 1, -1, 1, -1, 0, 1};
    /**
     * The directions water may take between cells: to the four sharing an edge. A diagonal step
     * would cross the corner between the two other cells, which may both stand higher (a ridge
     * the fine terrain cannot get through); stepping only across edges keeps every step of a
     * river's way going down.
     */
    static final int[] FLOW_DIRS = {1, 3, 4, 6};

    /** Supplies coarse tensor slices [7, ci1-ci0, cj1-cj0] (weighted channels, weight in 6). */
    public interface CoarseSource {
        FloatTensor get(int ci0, int cj0, int ci1, int cj1);
    }

    /** Hydrology of one coarse cell. */
    public record Cell(int ci, int cj, int dir, float discharge, float level, float p5, float elev,
                       float temperature, float precipitation, int flags) {
        public boolean is(int flag) {
            return (flags & flag) != 0;
        }

        /** Receiver cell row, or Integer.MIN_VALUE for an outlet (sea or window edge). */
        public int receiverI() {
            return dir >= 0 ? ci + DI[dir] : Integer.MIN_VALUE;
        }

        public int receiverJ() {
            return dir >= 0 ? cj + DJ[dir] : Integer.MIN_VALUE;
        }

        public boolean isRiver() {
            return is(RIVER);
        }
    }

    private final CoarseSource source;
    private final float cellArea;
    private final long seed;
    /** The terrain version the regions held were solved for. */
    private int solvedFor = WorldTerrain.version();
    private final Map<Long, Region> regions = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Region> e) {
            return size() > 40;
        }
    };

    public HydroNetwork(CoarseSource source, long seed) {
        this.source = source;
        this.seed = seed;
        float cellM = CELL * WorldPipelineModelConfig.nativeResolution();
        this.cellArea = cellM * cellM;
    }

    public synchronized void clear() {
        regions.clear();
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    /** Hydrology of coarse cell (ci = row/Z, cj = column/X). */
    public Cell cell(int ci, int cj) {
        int a0 = Math.floorDiv(ci, R), b0 = Math.floorDiv(cj, R);
        float fa = (ci - a0 * R) / (float) R, fb = (cj - b0 * R) / (float) R;
        float q = 0f, lvl = 0f, wBest = -1f;
        Region best = null;
        for (int da = 0; da <= 1; da++) {
            float wa = da == 0 ? 1f - fa : fa;
            if (wa <= 0f) continue;
            for (int db = 0; db <= 1; db++) {
                float wb = db == 0 ? 1f - fb : fb;
                float w = wa * wb;
                if (w <= 0f) continue;
                Region r = region(a0 + da, b0 + db);
                int k = r.index(ci, cj);
                q += w * r.q[k];
                lvl += w * r.level[k];
                if (w > wBest) {
                    wBest = w;
                    best = r;
                }
            }
        }
        int k = best.index(ci, cj);
        int flags = best.flags[k] & ~RIVER;
        boolean trunk = (flags & TRUNK) != 0 && q >= 0.3f * riverMinQ();
        if ((q >= riverMinQ() || trunk) && (flags & SEA) == 0) flags |= RIVER;
        return new Cell(ci, cj, best.dir[k], q, lvl, best.p5[k], best.elev[k], best.temp[k], best.precip[k], flags);
    }

    /**
     * Elevation (m), mean temperature (degC) and annual precipitation (mm) of a cell, read only
     * from regions already solved: null when its region has not been solved. Never computes, so
     * it is safe to call from any thread.
     */
    public float[] peekClimate(int ci, int cj) {
        long key = ((long) Math.floorDiv(ci, R) << 32) ^ (Math.floorDiv(cj, R) & 0xffffffffL);
        Region r;
        synchronized (this) {
            r = regions.get(key);
        }
        if (r == null) return null;
        int k = r.index(ci, cj);
        return new float[]{r.elev[k], r.temp[k], r.precip[k]};
    }

    private Region region(int a, int b) {
        long key = ((long) a << 32) ^ (b & 0xffffffffL);
        synchronized (this) {
            if (solvedFor != WorldTerrain.version()) {   // another world: its rivers are made differently
                regions.clear();
                solvedFor = WorldTerrain.version();
            }
            Region r = regions.get(key);
            if (r != null) return r;
        }
        Region r = new Region(a, b);   // computed outside the lock; the coarse source is thread-confined
        synchronized (this) {
            Region prev = regions.putIfAbsent(key, r);
            return prev != null ? prev : r;
        }
    }

    // ------------------------------------------------------------------
    // Climate helpers
    // ------------------------------------------------------------------

    /** Potential evapotranspiration (mm/yr) from mean annual temperature (degC). */
    public static float pet(float t) {
        return Math.max(60f, 350f + 45f * t);
    }

    /** Annual runoff (mm/yr): precipitation minus Budyko (Fu, w = 2.6) evapotranspiration. */
    public static float runoff(float t, float p) {
        if (p <= 1f) return 0f;
        double phi = pet(t) / p, w = 2.6;
        double etRatio = 1.0 + phi - Math.pow(1.0 + Math.pow(phi, w), 1.0 / w);
        return (float) Math.max(0.0, p * (1.0 - etRatio));
    }

    // ------------------------------------------------------------------
    // Region solve
    // ------------------------------------------------------------------

    private final class Region {
        final int ci0, cj0;
        final byte[] dir;
        final float[] q, level, p5, elev, temp, precip;
        final byte[] flags;

        int index(int ci, int cj) {
            int r = ci - ci0, c = cj - cj0;
            if (r < 0 || c < 0 || r >= WIN || c >= WIN) {
                throw new IllegalStateException("cell outside region window");
            }
            return r * WIN + c;
        }

        Region(int a, int b) {
            this.ci0 = a * R - R - H;
            this.cj0 = b * R - R - H;
            int n = WIN * WIN;
            FloatTensor t = source.get(ci0, cj0, ci0 + WIN, cj0 + WIN);
            dir = new byte[n];
            q = new float[n];
            level = new float[n];
            p5 = new float[n];
            elev = new float[n];
            temp = new float[n];
            precip = new float[n];
            flags = new byte[n];
            for (int i = 0; i < n; i++) {
                float w = t.data[6 * n + i];
                float e = w > 1e-6f ? t.data[i] / w : 0f;
                float p = w > 1e-6f ? t.data[n + i] / w : 0f;
                elev[i] = Math.signum(e) * e * e;
                p5[i] = Math.min(elev[i], Math.signum(p) * p * p);
                temp[i] = w > 1e-6f ? t.data[2 * n + i] / w : 0f;
                precip[i] = w > 1e-6f ? Math.max(0f, t.data[4 * n + i] / w) : 0f;
            }
            solve(n);
        }

        /**
         * Receivers across filled depressions: the cheapest way to where the depression drains
         * (an open slope, the sea or the window edge), never uphill on the filled surface, and
         * cheaper the deeper a cell's valley floor lies below the filled level.
         */
        private void routeFlats(int n, boolean[] filled) {
            float[] dist = new float[n];
            java.util.Arrays.fill(dist, Float.MAX_VALUE);
            PriorityQueue<long[]> pq = new PriorityQueue<>((x, y) -> x[0] != y[0] ? Long.compare(x[0], y[0]) : Long.compare(x[1], y[1]));
            for (int c = 0; c < n; c++) {
                if (filled[c]) continue;
                dist[c] = 0f;
                pq.add(new long[]{sortable(0f), c});
            }
            while (!pq.isEmpty()) {
                long[] e = pq.poll();
                int c = (int) e[1];
                if (sortable(dist[c]) != e[0]) continue;
                int r = c / WIN, col = c % WIN;
                for (int d : FLOW_DIRS) {
                    int nr = r + DI[d], nc = col + DJ[d];
                    if (nr < 0 || nc < 0 || nr >= WIN || nc >= WIN) continue;
                    int nb = nr * WIN + nc;
                    if (!filled[nb] || level[nb] < level[c] - 1e-3f) continue;
                    // a cell whose floor lies just under the filled level is a ridge between valleys
                    float depth = level[nb] - p5[nb];
                    float cost = 1f + 4f * Math.max(0f, Math.min(1f, 1f - depth / 150f));
                    float nd = dist[c] + cost;
                    if (nd < dist[nb]) {
                        dist[nb] = nd;
                        dir[nb] = (byte) (7 - d);   // towards c
                        pq.add(new long[]{sortable(nd), nb});
                    }
                }
            }
        }

        /**
         * Valley floors plus a little roughness scaled by local relief. A smooth coarse surface
         * routes water down parallel lines; real slopes are uneven, which is what makes streams
         * converge into trunk valleys. The roughness is a fixed function of the cell.
         */
        private float[] routingSurface(int n) {
            float[] z = new float[n];
            for (int i = 0; i < n; i++) {
                int r = i / WIN, c = i % WIN;
                float lo = p5[i], hi = p5[i];
                for (int d = 0; d < 8; d++) {
                    int nr = r + DI[d], nc = c + DJ[d];
                    if (nr < 0 || nc < 0 || nr >= WIN || nc >= WIN) continue;
                    float v = p5[nr * WIN + nc];
                    lo = Math.min(lo, v);
                    hi = Math.max(hi, v);
                }
                float amp = Math.max(1.5f, Math.min(90f, 0.35f * (hi - lo)));
                z[i] = p5[i] + amp * roughness(ci0 + r, cj0 + c);
            }
            return z;
        }

        private void solve(int n) {
            float[] zr = routingSurface(n);
            boolean[] seen = new boolean[n];
            int[] order = new int[n];
            int ord = 0;
            PriorityQueue<long[]> pq = new PriorityQueue<>(n, (x, y) -> {
                int c = Long.compare(x[0], y[0]);
                return c != 0 ? c : Long.compare(x[1], y[1]);
            });
            for (int i = 0; i < n; i++) {
                int r = i / WIN, c = i % WIN;
                boolean border = r == 0 || c == 0 || r == WIN - 1 || c == WIN - 1;
                if (elev[i] < 0f) {
                    flags[i] |= SEA;
                    level[i] = Math.min(0f, p5[i]);
                    dir[i] = -1;
                    seen[i] = true;
                    pq.add(new long[]{sortable(level[i]), i});
                } else if (border) {
                    flags[i] |= EDGE;
                    level[i] = zr[i];
                    dir[i] = -1;
                    seen[i] = true;
                    pq.add(new long[]{sortable(level[i]), i});
                }
            }
            while (!pq.isEmpty()) {
                int c = (int) pq.poll()[1];
                order[ord++] = c;
                int r = c / WIN, col = c % WIN;
                for (int d : FLOW_DIRS) {
                    int nr = r + DI[d], nc = col + DJ[d];
                    if (nr < 0 || nc < 0 || nr >= WIN || nc >= WIN) continue;
                    int nb = nr * WIN + nc;
                    if (seen[nb]) continue;
                    seen[nb] = true;
                    level[nb] = Math.max(zr[nb], level[c] + FLOOD_EPS);
                    if (level[nb] - zr[nb] > LAKE_MIN_DEPTH) flags[nb] |= LAKE;
                    pq.add(new long[]{sortable(level[nb]), nb});
                }
            }

            // receivers on open slopes: steepest descent on the filled surface across the four
            // edges; filled cells are routed below
            boolean[] filled = new boolean[n];
            for (int c = 0; c < n; c++) filled[c] = (flags[c] & (SEA | EDGE)) == 0 && level[c] > zr[c] + 1e-3f;
            for (int c = 0; c < n; c++) {
                if ((flags[c] & (SEA | EDGE)) != 0 || filled[c]) continue;
                int r = c / WIN, col = c % WIN;
                float best = 0f;
                int bestD = -1;
                for (int d : FLOW_DIRS) {
                    int nr = r + DI[d], nc = col + DJ[d];
                    if (nr < 0 || nc < 0 || nr >= WIN || nc >= WIN) continue;
                    float drop = level[c] - level[nr * WIN + nc];
                    if (drop <= 0f) continue;
                    float slope = drop;
                    if (slope > best) {
                        best = slope;
                        bestD = d;
                    }
                }
                dir[c] = (byte) bestD;
            }
            routeFlats(n, filled);

            // discharge, upstream cells first
            int[] indeg = new int[n];
            for (int c = 0; c < n; c++) {
                if ((flags[c] & SEA) != 0 || dir[c] < 0) continue;
                indeg[(c / WIN + DI[dir[c]]) * WIN + c % WIN + DJ[dir[c]]]++;
            }
            int[] topo = new int[n];
            int head = 0, tail = 0;
            for (int c = 0; c < n; c++) if (indeg[c] == 0) topo[tail++] = c;
            while (head < tail) {
                int c = topo[head++];
                if ((flags[c] & SEA) != 0 || dir[c] < 0) continue;
                int r = (c / WIN + DI[dir[c]]) * WIN + c % WIN + DJ[dir[c]];
                if (--indeg[r] == 0) topo[tail++] = r;
            }
            for (int k = 0; k < tail; k++) {
                int c = topo[k];
                if ((flags[c] & SEA) != 0) continue;
                float pet = pet(temp[c]);
                boolean natural = WorldTerrain.naturalRivers();
                float before = q[c] + (float) (runoff(temp[c], precip[c]) / 1000.0 * cellArea / YEAR_S);
                float qq = before;
                if ((flags[c] & LAKE) != 0) {
                    // open-water evaporation from the part of the cell under the lake
                    float frac = Math.min(1f, 0.25f + (level[c] - p5[c]) / 200f);
                    float loss = (float) (Math.max(0f, pet * 1.25f - precip[c]) / 1000.0 * cellArea * frac / YEAR_S);
                    float phi = pet / Math.max(precip[c], 1f);
                    if (natural) {
                        // most basins fill and spill: only hyperarid ones dry up
                        loss *= phi > ARID_BASIN_PHI ? 1f : 0.25f;
                        qq = Math.max(phi > ARID_BASIN_PHI ? 0f : 0.3f * before, qq - loss);
                    } else {
                        qq = Math.max(0f, qq - loss);
                    }
                    if (before > 0.05f && qq <= 0f) flags[c] |= ENDORHEIC;
                }
                float phi = pet / Math.max(precip[c], 1f);
                if (natural) {
                    // transmission losses: only in truly dry country, and little in each cell, so a
                    // river crossing a desert still reaches the sea, as the Nile and the Colorado do
                    if (phi > 2f) qq *= (float) Math.max(0.93, Math.exp(-0.02 * (phi - 2f)));
                } else if (phi > 1.5f) {
                    // transmission losses of rivers crossing dry country
                    qq *= (float) Math.max(0.55, Math.exp(-0.08 * (phi - 1.5)));
                }
                q[c] = qq;
                if (dir[c] >= 0) {
                    int r = c / WIN + DI[dir[c]], col = c % WIN + DJ[dir[c]];
                    q[r * WIN + col] += qq;
                }
            }
            if (WorldTerrain.riverHierarchy()) {
                // once a river, a river all the way down
                for (int k = 0; k < tail; k++) {
                    int c = topo[k];
                    if ((flags[c] & (SEA | ENDORHEIC)) != 0) continue;
                    if (q[c] >= RIVER_MIN_Q_V4) flags[c] |= TRUNK;
                    if ((flags[c] & TRUNK) != 0 && dir[c] >= 0) {
                        int r = c / WIN + DI[dir[c]], col = c % WIN + DJ[dir[c]];
                        flags[r * WIN + col] |= TRUNK;
                    }
                }
            }
            // a closed basin is endorheic all the way to its floor when nothing leaves it
            for (int c = 0; c < n; c++) {
                if ((flags[c] & ENDORHEIC) != 0) continue;
                if ((flags[c] & LAKE) != 0 && q[c] <= 0.05f) {
                    float phi = pet(temp[c]) / Math.max(precip[c], 1f);
                    if (phi > (WorldTerrain.naturalRivers() ? ARID_BASIN_PHI : 1.2f)) flags[c] |= ENDORHEIC;
                }
            }
        }
    }

    /** Smooth value noise in [-1, 1] with a correlation length of about two cells. */
    private float roughness(int ci, int cj) {
        float x = ci / 2.3f, y = cj / 2.3f;
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash01(x0, y0), b = hash01(x0 + 1, y0), c = hash01(x0, y0 + 1), d = hash01(x0 + 1, y0 + 1);
        float v = a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
        float fine = hash01(ci * 7 + 3, cj * 7 + 5);
        return (v * 2f - 1f) * 0.75f + (fine * 2f - 1f) * 0.25f;
    }

    private float hash01(int a, int b) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL) ^ 0x5DEECE66DL;
        h = (h ^ (h >>> 30)) * 0xbf58476d1ce4e5b9L;
        h = (h ^ (h >>> 27)) * 0x94d049bb133111ebL;
        h ^= h >>> 31;
        return (h >>> 40) / (float) (1L << 24);
    }

    private static long sortable(float f) {
        int bits = Float.floatToIntBits(f);
        bits ^= (bits >> 31) & 0x7fffffff;
        return bits;
    }

    // ------------------------------------------------------------------
    // Hydraulic geometry
    // ------------------------------------------------------------------

    /**
     * Bankfull channel width (m): W = 4.5 Q^0.5 (Leopold and Maddock); W = 6 Q^0.5 since terrain
     * version 3, so rivers widen more as they gather their tributaries; since version 4 W = 8 Q^0.5
     * up to 100 m^3/s and faster above, as wide lowland rivers on their own sediment spread
     * (W = 8 Q^0.5 (Q/100)^0.3: 10 m^3/s: 25 m; 100: 80 m; 200: 139 m; 500: 289 m; 1000: 505 m),
     * so every river that joins widens the one it joins and the largest are hundreds of metres
     * across.
     */
    public static float width(float q) {
        q = Math.max(q, 0f);
        if (WorldTerrain.riverHierarchy()) {
            float w = 8f * (float) Math.sqrt(q);
            return q > 100f ? w * (float) Math.pow(q / 100f, 0.3) : w;
        }
        float a = WorldTerrain.naturalRivers() ? 6f : 4.5f;
        return a * (float) Math.sqrt(q);
    }

    /**
     * Channel depth (m) at the centre line: D = 0.4 Q^0.4 (bankfull, real rivers); since terrain
     * version 3 D = Q^0.45, about three to four times as deep, so a river's depth shows in blocks
     * and grows downstream (6 m^3/s: 2 m; 200: 11 m; 1000: 22 m; 5000: 46 m).
     */
    public static float depth(float q) {
        if (WorldTerrain.naturalRivers()) return (float) Math.pow(Math.max(q, 0f), 0.45);
        return 0.4f * (float) Math.pow(Math.max(q, 0f), 0.4);
    }
}

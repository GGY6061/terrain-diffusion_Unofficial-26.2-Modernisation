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
 * that area is independent of where the window ends. Before terrain version 4, discharge of a
 * cell is the bilinear blend of the four nearest regions, so rivers whose basins are larger
 * than a window change width gradually rather than with a step at a region border; but water
 * from beyond a window (about 860 km across) is never counted.
 *
 * <p>Since terrain version 4 ({@link WorldTerrain#riverHierarchy()}) discharge comes from one
 * flow field over the whole world instead. Each cell takes its receiver from the region that
 * owns it (the one {@link #cell} weights most, whose window reaches at least 39 cells beyond
 * it, so the receiver does not depend on where that window ends). A cell's discharge is its
 * own runoff plus the discharge of every neighbour that drains into it, less the same lake and
 * transmission losses a region applies, gathered upstream over as many regions as the basin
 * covers, so a river carries the water of its whole basin up to {@value #MAX_RIVER_KM} km
 * upstream. Water from further up is not counted, which keeps the work bounded. Where two
 * owners' receivers disagree so that water would go round in a closed loop, the loop's lowest
 * cell (by level, then row, then column) becomes an outlet, as a closed basin: the rule
 * depends only on the loop's own cells.
 *
 * <p>Every value is a pure function of the world seed and the cell, whichever tile asks
 * first: discharge worked out for one cell is kept and reused for another only where it
 * counts the same water (its whole basin, which is shorter than the way left to the limit).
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
     * stretch) does not stop and start again.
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

    /**
     * Since terrain version 4: the longest way (km) along the drainage network whose water a
     * cell's discharge counts. A river up to this long carries the water of its whole basin.
     */
    public static final int MAX_RIVER_KM = 4000;
    /** Regions held at once, about 330 KB each. */
    private static final int MAX_REGIONS = 64;
    /** Blocks of the world-wide flow field held at once, about 25 KB each. */
    private static final int MAX_BLOCKS = 512;
    /** Loop cells recorded before the flow field is worked out afresh. */
    private static final int MAX_LOOP_CELLS = 16384;
    /** Block cell kind: a lake there may dry up entirely (aridity above {@link #ARID_BASIN_PHI}). */
    private static final int HYPERARID = 64;
    /** No cell (packed coordinates never used by a real cell). */
    private static final long NO_CELL = Long.MIN_VALUE;
    /** Longest upstream way of a cell whose discharge counts only part of its basin. */
    private static final short PART_OF_BASIN = Short.MAX_VALUE;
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
    /** {@link #MAX_RIVER_KM} in steps from cell to cell. */
    private final int maxSteps;
    /** The terrain version the regions held were solved for. */
    private int solvedFor = WorldTerrain.version();
    private final Map<Long, Region> regions = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Region> e) {
            return size() > MAX_REGIONS;
        }
    };
    /**
     * Guards {@link #blocks} and the discharge kept in them. Taken before the lock on this
     * network (never the other way round), which is only held for moments, so
     * {@link #peekClimate} never waits for discharge being worked out.
     */
    private final Object flowLock = new Object();
    /** The terrain version the blocks held were made for. */
    private int blocksFor = WorldTerrain.version();
    /** The world-wide flow field, by the region owning each block. */
    private final Map<Long, Block> blocks = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Block> e) {
            return size() > MAX_BLOCKS;
        }
    };
    /**
     * Every cell found on a loop of receivers, with the loop's outlet: rare (none among 16,000
     * cells tested). Dropped only together with the discharge worked out with them, which
     * counts a loop's water once, at its outlet.
     */
    private final Map<Long, Long> loops = new java.util.HashMap<>();

    public HydroNetwork(CoarseSource source, long seed) {
        this.source = source;
        this.seed = seed;
        float cellM = CELL * WorldPipelineModelConfig.nativeResolution();
        this.cellArea = cellM * cellM;
        this.maxSteps = (int) Math.floor(MAX_RIVER_KM * 1000.0 / cellM);
    }

    public void clear() {
        synchronized (this) {
            regions.clear();
        }
        synchronized (flowLock) {
            blocks.clear();
            loops.clear();
        }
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
        if (WorldTerrain.riverHierarchy()) return worldCell(ci, cj, best, k, lvl);
        int flags = best.flags[k] & ~RIVER;
        boolean trunk = (flags & TRUNK) != 0 && q >= 0.3f * riverMinQ();
        if ((q >= riverMinQ() || trunk) && (flags & SEA) == 0) flags |= RIVER;
        return new Cell(ci, cj, best.dir[k], q, lvl, best.p5[k], best.elev[k], best.temp[k], best.precip[k], flags);
    }

    /**
     * A cell as terrain version 4 sees it: level blended between regions as before, lakes from
     * the owning region, and receiver, discharge, trunk and closed basins from the world-wide
     * flow field (so rivers are laid along the very receivers their water was gathered along).
     * The outlet of a loop of receivers has no receiver, so no river leaves it.
     */
    private Cell worldCell(int ci, int cj, Region owner, int k, float lvl) {
        Flow f = flow(ci, cj);
        float q = f.q();
        int flags = (owner.flags[k] & ~(RIVER | TRUNK | ENDORHEIC)) | (f.state() & (TRUNK | ENDORHEIC));
        boolean trunk = (flags & TRUNK) != 0 && q >= 0.3f * RIVER_MIN_Q_V4;
        if ((q >= RIVER_MIN_Q_V4 || trunk) && (flags & SEA) == 0) flags |= RIVER;
        return new Cell(ci, cj, f.dir(), q, lvl, owner.p5[k], owner.elev[k], owner.temp[k], owner.precip[k], flags);
    }

    /**
     * Elevation (m), mean temperature (degC), annual precipitation (mm), temperature seasonality
     * (WorldClim BIO4: SD of the monthly means x100) and precipitation seasonality (BIO15: CV of the
     * monthly totals, %) of a cell, read only from regions already solved: null when its region has
     * not been solved. Never computes, so it is safe to call from any thread.
     */
    public float[] peekClimate(int ci, int cj) {
        long key = ((long) Math.floorDiv(ci, R) << 32) ^ (Math.floorDiv(cj, R) & 0xffffffffL);
        Region r;
        synchronized (this) {
            r = regions.get(key);
        }
        if (r == null) return null;
        int k = r.index(ci, cj);
        return new float[]{r.elev[k], r.temp[k], r.precip[k], r.tStd[k], r.pCv[k]};
    }

    /** Key of the region holding coarse cell (ci, cj), as {@link #peekClimate} looks it up. */
    public static long regionKey(int ci, int cj) {
        return ((long) Math.floorDiv(ci, R) << 32) ^ (Math.floorDiv(cj, R) & 0xffffffffL);
    }

    /** Solves the region holding coarse cell (ci, cj) if it is not held (on the coarse source's thread). */
    public void solveRegion(int ci, int cj) {
        region(Math.floorDiv(ci, R), Math.floorDiv(cj, R));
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
    // World-wide flow field (terrain version 4)
    // ------------------------------------------------------------------

    /**
     * A cell on the world-wide flow field: discharge (m^3/s), TRUNK and ENDORHEIC bits, and
     * receiver direction (-1 for the outlet of a loop).
     */
    private record Flow(float q, int state, int dir) {
    }

    private static long key(int ci, int cj) {
        return ((long) ci << 32) ^ (cj & 0xffffffffL);
    }

    /**
     * The region owning coarse row (or column) c: the one {@link #cell} weights most, ties to the
     * lower, as its loop picks it. Region a owns rows a*R-15 to a*R+16.
     */
    private static int ownerOf(int c) {
        int a0 = Math.floorDiv(c, R);
        return (c - a0 * R) / (float) R > 0.5f ? a0 + 1 : a0;
    }

    /** The block holding cell (ci, cj), made from its owning region if not held. Under {@link #flowLock}. */
    private Block block(int ci, int cj) {
        int a = ownerOf(ci), b = ownerOf(cj);
        long k = key(a, b);
        Block blk = blocks.get(k);
        if (blk == null) {
            blk = new Block(a, b, region(a, b));
            blocks.put(k, blk);
        }
        return blk;
    }

    /**
     * Discharge and state of cell (ci, cj) on the world-wide flow field: its own runoff plus all
     * the water that reaches it from up to {@link #MAX_RIVER_KM} km upstream, with every cell's
     * losses on the way. Worked out up the drainage network, upstream cells first, keeping on an
     * explicit stack the cells whose upstream is still being gathered. A cell's result is kept
     * when it counts the whole basin above it, together with the longest way up that basin; it
     * is reused only where that way fits in what is left of the limit, so it counts the same
     * water as working it out again would, and the result never depends on which cell was asked
     * first.
     *
     * <p>A loop of receivers shows when the cell asked for turns up again above itself: the cells
     * on the stack are then the loop. Its outlet is recorded for every cell of the loop and kept
     * as long as the discharge is, so a loop is opened the same way whether it is found or its
     * cells' discharge is already known.
     */
    private Flow flow(int ci, int cj) {
        synchronized (flowLock) {
            if (blocksFor != WorldTerrain.version() || loops.size() > MAX_LOOP_CELLS) {
                // another world, whose rivers are made differently (or very many loops seen: the
                // loops are dropped together with all the discharge that depends on them)
                blocks.clear();
                loops.clear();
                blocksFor = WorldTerrain.version();
            }
            long origin = key(ci, cj);
            Block home = block(ci, cj);
            int hm = home.at(ci, cj);
            if (home.longest[hm] < 0) gather(ci, cj, home, hm);
            return new Flow(home.q[hm], home.state[hm], isLoopOutlet(origin) ? -1 : home.dir[hm]);
        }
    }

    /** Whether a cell is the outlet of a loop found so far. Under {@link #flowLock}. */
    private boolean isLoopOutlet(long cell) {
        if (loops.isEmpty()) return false;
        Long o = loops.get(cell);
        return o != null && o == cell;
    }

    /** Works out the discharge of cell (ci, cj) and keeps it in its block. Under {@link #flowLock}. */
    private void gather(int ci, int cj, Block home, int hm) {
        long origin = key(ci, cj), outlet = NO_CELL;
        int n = maxSteps + 1;
        // frame s: a cell s steps up from (ci, cj), draining into frame s - 1
        Block[] fb = new Block[n];
        int[] fi = new int[n], fj = new int[n], fm = new int[n], next = new int[n], longest = new int[n];
        float[] in = new float[n];
        boolean[] trunkIn = new boolean[n], whole = new boolean[n];
        restart:
        while (true) {
            fb[0] = home;
            fi[0] = ci;
            fj[0] = cj;
            fm[0] = hm;
            next[0] = 0;
            longest[0] = 0;
            in[0] = 0f;
            trunkIn[0] = false;
            whole[0] = true;
            int top = 1;
            while (true) {
                int s = top - 1;
                if (next[s] < FLOW_DIRS.length) {
                    // the next neighbour: gather its water if it drains into this cell
                    int d = FLOW_DIRS[next[s]++];
                    int ni = fi[s] + DI[d], nj = fj[s] + DJ[d];
                    Block nb = fb[s].holds(ni, nj) ? fb[s] : block(ni, nj);
                    int nm = nb.at(ni, nj), nd = nb.dir[nm];
                    if (nd < 0 || ni + DI[nd] != fi[s] || nj + DJ[nd] != fj[s]) continue;
                    long nk = key(ni, nj);
                    if (nk == outlet || isLoopOutlet(nk)) continue;   // opens a loop: its water stops there
                    if (s + 1 > maxSteps) {
                        whole[s] = false;   // further up than the longest way counted
                        continue;
                    }
                    if (nk == origin && outlet == NO_CELL) {
                        // back where it started: the cells on the stack form a loop (a cell lies
                        // on one loop at most, and once it is opened no other way leads back)
                        outlet = lowest(fb, fi, fj, fm, top);
                        for (int k = 0; k < top; k++) loops.put(key(fi[k], fj[k]), outlet);
                        continue restart;
                    }
                    if (nb.longest[nm] >= 0 && nb.longest[nm] <= maxSteps - s - 1) {
                        // its whole basin is known and lies within the limit from here
                        in[s] += nb.q[nm];
                        if ((nb.state[nm] & (TRUNK | ENDORHEIC)) == TRUNK) trunkIn[s] = true;
                        longest[s] = Math.max(longest[s], nb.longest[nm] + 1);
                        continue;
                    }
                    fb[top] = nb;
                    fi[top] = ni;
                    fj[top] = nj;
                    fm[top] = nm;
                    next[top] = 0;
                    longest[top] = 0;
                    in[top] = 0f;
                    trunkIn[top] = false;
                    whole[top] = true;
                    top++;
                    continue;
                }

                // everything upstream gathered: the cell's own water and losses, as Region.solve
                // applies them since terrain version 3
                Block b = fb[s];
                int m = fm[s], kind = b.kind[m], state = 0;
                float q;
                if ((kind & SEA) != 0) {
                    q = in[s];   // the sea takes what flows in
                    if (trunkIn[s]) state |= TRUNK;
                } else {
                    float before = in[s] + b.runoff[m], qq = before;
                    boolean closed = false;
                    if ((kind & LAKE) != 0) {
                        qq = Math.max((kind & HYPERARID) != 0 ? 0f : 0.3f * before, qq - b.lakeLoss[m]);
                        closed = before > 0.05f && qq <= 0f;
                    }
                    qq *= b.keep[m];
                    // a closed basin is endorheic all the way to its floor when nothing leaves it
                    if ((kind & (LAKE | HYPERARID)) == (LAKE | HYPERARID) && qq <= 0.05f) closed = true;
                    q = qq;
                    if (closed) state |= ENDORHEIC;
                    // once a river, a river all the way down
                    if (trunkIn[s] || (!closed && q >= RIVER_MIN_Q_V4)) state |= TRUNK;
                }
                top--;
                if (whole[s] || top == 0) {
                    b.q[m] = q;
                    b.longest[m] = whole[s] ? (short) longest[s] : PART_OF_BASIN;
                    b.state[m] = (byte) state;
                }
                if (top == 0) return;
                int p = top - 1;
                in[p] += q;
                if ((state & (TRUNK | ENDORHEIC)) == TRUNK) trunkIn[p] = true;
                longest[p] = Math.max(longest[p], longest[s] + 1);
                whole[p] &= whole[s];
            }
        }
    }

    /** The lowest of the first {@code count} cells on the stack (by level, then row, then column). */
    private static long lowest(Block[] fb, int[] fi, int[] fj, int[] fm, int count) {
        int best = 0;
        for (int s = 1; s < count; s++) {
            float l = fb[s].level[fm[s]], lb = fb[best].level[fm[best]];
            if (l < lb || (l == lb && (fi[s] < fi[best] || (fi[s] == fi[best] && fj[s] < fj[best])))) best = s;
        }
        return key(fi[best], fj[best]);
    }

    /**
     * The cells one region owns (32 x 32 about its centre) as the world-wide flow field sees
     * them: the region's receivers and lakes, each cell's own runoff and losses, and the
     * discharge worked out so far.
     */
    private final class Block {
        /** First owned row and column. */
        final int ci0, cj0;
        final byte[] dir = new byte[R * R];
        /** SEA, LAKE and HYPERARID. */
        final byte[] kind = new byte[R * R];
        /** Filled level (m) as the owner solved it: picks the outlet of a loop. */
        final float[] level = new float[R * R];
        /** Local runoff (m^3/s). */
        final float[] runoff = new float[R * R];
        /** Open-water evaporation (m^3/s) of a lake cell. */
        final float[] lakeLoss = new float[R * R];
        /** Share of the discharge left after transmission losses. */
        final float[] keep = new float[R * R];
        /** Discharge (m^3/s) worked out so far. */
        final float[] q = new float[R * R];
        /**
         * Longest way up (steps) of a cell whose discharge counts its whole basin;
         * {@link #PART_OF_BASIN} for one whose basin reaches beyond the limit; -1 until worked out.
         */
        final short[] longest = new short[R * R];
        /** TRUNK and ENDORHEIC. */
        final byte[] state = new byte[R * R];

        Block(int a, int b, Region r) {
            ci0 = a * R - R / 2 + 1;
            cj0 = b * R - R / 2 + 1;
            java.util.Arrays.fill(longest, (short) -1);
            for (int x = 0; x < R; x++) {
                for (int y = 0; y < R; y++) {
                    int k = r.index(ci0 + x, cj0 + y), m = x * R + y;
                    float t = r.temp[k], p = r.precip[k], pet = pet(t), phi = pet / Math.max(p, 1f);
                    dir[m] = r.dir[k];
                    kind[m] = (byte) ((r.flags[k] & (SEA | LAKE)) | (phi > ARID_BASIN_PHI ? HYPERARID : 0));
                    level[m] = r.level[k];
                    // the same water and losses as Region.solve applies
                    runoff[m] = (float) (runoff(t, p) / 1000.0 * cellArea / YEAR_S);
                    if ((r.flags[k] & LAKE) != 0) {
                        float frac = Math.min(1f, 0.25f + (r.level[k] - r.p5[k]) / 200f);
                        float loss = (float) (Math.max(0f, pet * 1.25f - p) / 1000.0 * cellArea * frac / YEAR_S);
                        lakeLoss[m] = loss * (phi > ARID_BASIN_PHI ? 1f : 0.25f);
                    }
                    keep[m] = phi > 2f ? (float) Math.max(0.93, Math.exp(-0.02 * (phi - 2f))) : 1f;
                }
            }
        }

        boolean holds(int ci, int cj) {
            return ci >= ci0 && cj >= cj0 && ci < ci0 + R && cj < cj0 + R;
        }

        int at(int ci, int cj) {
            return (ci - ci0) * R + (cj - cj0);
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
        /** Seasonality of the climate (BIO4, BIO15), for the weather only: the drainage does not read them. */
        final float[] tStd, pCv;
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
            tStd = new float[n];
            pCv = new float[n];
            flags = new byte[n];
            for (int i = 0; i < n; i++) {
                float w = t.data[6 * n + i];
                float e = w > 1e-6f ? t.data[i] / w : 0f;
                float p = w > 1e-6f ? t.data[n + i] / w : 0f;
                elev[i] = Math.signum(e) * e * e;
                p5[i] = Math.min(elev[i], Math.signum(p) * p * p);
                temp[i] = w > 1e-6f ? t.data[2 * n + i] / w : 0f;
                precip[i] = w > 1e-6f ? Math.max(0f, t.data[4 * n + i] / w) : 0f;
                tStd[i] = w > 1e-6f ? Math.max(0f, t.data[3 * n + i] / w) : Float.NaN;
                pCv[i] = w > 1e-6f ? Math.max(0f, Math.min(300f, t.data[5 * n + i] / w)) : Float.NaN;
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

package com.github.xandergos.terraindiffusionmc.hydro;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;
import com.github.xandergos.terraindiffusionmc.world.WorldTerrain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * River courses inside each coarse cell of the {@link HydroNetwork}.
 *
 * <p>The drainage network says which cell drains into which. This class finds where the water
 * actually runs: along the valley floors of the low-frequency elevation (one sample per
 * {@link #LC} native pixels, 240 m), from where a river enters a cell to where it leaves.
 *
 * <h2>Locality</h2>
 * A cell's rivers are a function of the cell, its eight neighbours' drainage and the elevation
 * of the cell plus a one-sample ring, so they can be computed for any tile in any order:
 * <ul>
 *   <li>A river crosses from one cell into the next at a point on their shared edge that both
 *       cells compute alike: the lowest stretch of the edge, away from the corners.</li>
 *   <li>Near the edge it runs straight across, at the crossing's water level and discharge, for
 *       further than its channel and banks reach. Everywhere else it keeps that far away from
 *       the cell's edges. A pixel is therefore only ever carved by its own cell's rivers, and
 *       the two halves of a crossing meet exactly.</li>
 *   <li>A river leaving a cell diagonally passes through one of the two cells beside the corner,
 *       chosen alike by every cell that sees it.</li>
 * </ul>
 *
 * <h2>Water level</h2>
 * The level at a crossing is the ground there. Inside a cell the water runs down the valley
 * floor and never rises. A river cuts up to {@link #CUT_MAX} into a sill across its way; behind a
 * higher sill the water rises into a lake until it spills over (less that cut), and the river
 * goes on from the outlet. A river only takes ways along which its water never has to rise, so
 * it goes round a ridge rather than through it. A lake stays inside its cell and below the
 * rivers that feed it; where it would not, its outlet is cut deeper, at most as deep as a gorge.
 *
 * <h2>Ridges across the way</h2>
 * The drainage network is solved on cells 7.68 km wide, so now and then it sends a river over
 * a ridge that the finer elevation puts across its way. Like real water, the river then leaves
 * its valley where the rim is lowest: over another edge of the cell into the valley of a lower
 * river beside it (or the sea). Only where no edge is low enough does it cut through, and only
 * a low ridge: the crossing beyond takes the level the river gets to, a little lower still,
 * and the drop is spread through the gap as rapids. Over a high ridge the river ends in a lake
 * and the river beyond rises again from springs.
 *
 * <p>Each cell decides its exits from its own ground and the flows the network sends into it,
 * so a neighbour can ask what it decided without looking further: a cell's final rivers take
 * their entries from its four neighbours' decisions. Water a neighbour turns away is made up by
 * a spring, so every exit keeps its river.
 *
 * <h2>On the ground as it will be (terrain version 3)</h2>
 * The low-frequency elevation decides where rivers go; the finished 30 m elevation (see
 * {@link Fine}) decides where exactly they run and how high their water stands. Each course moves
 * across its way onto the valley floor of the finished ground and meanders only where that floor
 * is flat; its water stands a little below the ground under the channel and never rises
 * downstream, held up only by the lakes it flows through and the level where it leaves the cell.
 * Where a crossing joins two cells, its level comes from the ground at the crossing, which both
 * cells see alike, within {@link #CROSSING_DROP_MAX} of the low-frequency level. Reaches also
 * carry what the carver needs to shape their beds: distance along the course, curvature, how
 * braided they are, and, at the sea, deltas.
 *
 * <p>Coordinates are native pixels: {@code i} along Z (rows), {@code j} along X (columns).
 */
public final class RiverRouter {
    /** Supplies low-frequency elevation (m) for latent rows li0..li1 and columns lj0..lj1, row-major. */
    public interface Lowfreq {
        float[] get(int li0, int lj0, int li1, int lj1);
    }

    /** Supplies the finished 30 m elevation (m) for native rows i0..i1 and columns j0..j1, row-major. */
    public interface Fine {
        float[] get(int i0, int j0, int i1, int j1);
    }

    /** Native pixels per elevation sample. */
    public static final int LC = WorldPipelineModelConfig.latentCompression();
    /** Samples along a cell side. */
    public static final int CL = HydroNetwork.CELL / LC;
    static final float RES = WorldPipelineModelConfig.nativeResolution();
    /** Metres per sample. */
    static final float SAMPLE_M = LC * RES;
    /** Grid side including the one-sample ring. */
    static final int GS = CL + 2;
    /** Deepest pool (m) a river may stand in behind the sill where it leaves a cell; deeper, it ends in the basin. */
    static final float POND_MAX = 10f;
    /** Elevation (m) above the cell's lowest ground that doubles the cost of a step. */
    static final float VALLEY_H = 15f;
    /** Highest ridge (m above where the water gets to) a river cuts through rather than ending in a lake. */
    static final float GORGE_MAX_CUT = 40f;
    /** Deepest cut (m) a version 4 river makes through a ridge that bars its only way on (a water gap). */
    static final float GAP_MAX_CUT = 400f;
    /** Deepest pool (m) a water gap's river may stand in on its way, held in by low natural levees. */
    static final float GAP_MAX_POND = 20f;
    /** Samples before the crossing over which the rapids of a gorge fall at the least. */
    static final int RAPIDS_MIN_SAMPLES = 3;
    /** Deepest a river cuts (m) into a sill across its valley; behind a higher one the water rises into a lake. */
    static final float CUT_MAX = 20f;
    /** Deepest a river's way out of a lake, or down from where it enters a cell, is cut (m); deeper, it is barred. */
    static final float OUTLET_MAX_CUT = 60f;
    /** Water this much (m) above the ground makes a lake that fills its basin, not just a channel. */
    static final float LAKE_MIN_DEPTH = 3f;
    /** {@code Tree.badness()} of a way out that is barred. */
    static final float BLOCKED = 1e6f;
    /** Furthest (m) a crossing's water is lowered below its low-frequency level to lie in the finished ground. */
    static final float CROSSING_DROP_MAX = 120f;
    /** Length (samples) of the curve by which a course leaves or reaches a crossing's corridor (terrain version 3). */
    static final float BEND_IN = 1.5f;
    /** Radius (m) around a crossing within which its water finds the valley floor of the finished ground. */
    static final float CROSSING_FLOOR_M = 150f;
    /** Smallest discharge (m^3/s) that builds a delta where it reaches the sea. */
    static final float DELTA_MIN_Q = 40f;
    /**
     * How close (m) standing water must come to the edge of a river's channel for the river to
     * run into it rather than along its shore (terrain version 4).
     */
    static final float SHORE_CONTACT_M = 45f;
    /** Smallest body of standing water (native pixels) a river runs into rather than past (terrain version 4). */
    static final int WATER_MIN_PIXELS = 12;
    /**
     * Depth (m) of lake water a river's channel runs out to where it enters or leaves a lake
     * (terrain version 4): shallower water at the rim may lie within its surface's block and
     * show as dry ground.
     */
    static final float SHORE_SHALLOWS_M = 8f;
    /**
     * How far (m) a river's water may stand above standing water beside it and still run into it
     * (terrain version 4). A river passing higher up beside the water runs on past it; past this
     * height, cutting the river down to the water's level where it came out again would carve a
     * gorge.
     */
    static final float SHORE_RISE_M = 6f;

    /** A river course: a polyline with its hydraulic geometry at every vertex. */
    public static final class Reach {
        public final int n;
        /** Vertex positions, native pixels. */
        public final float[] i, j;
        /** Water surface (m). */
        public final float[] level;
        /** Half the channel width (m). */
        public final float[] halfWidth;
        /** Channel depth at the centre line (m). */
        public final float[] depth;
        /** Banks reshaped beyond the channel (m). */
        public final float[] bank;
        /** Furthest distance from the centre line this vertex may change the ground (m). */
        public final float[] reachLimit;
        /** True where the reach ends in the sea. */
        public final boolean mouth;
        /** Distance along the course from its first vertex (m). */
        public final float[] along;
        /**
         * Curvature of the course (1/m), signed so that the outer bank of a bend lies on the side
         * where {@code (p - a) x (b - a)} (with {@code x} as {@code di * dj' - dj * di'}) has the
         * same sign.
         */
        public final float[] curvature;
        /** How braided the river is here, 0 (one channel) to 1. */
        public final float[] braid;
        /**
         * How freely the bed may vary here, 0 to 1: 0 on the straight stretch at a cell's edge,
         * which must be carved alike from both sides.
         */
        public final float[] detail;
        /** Bounds of the vertices widened by their reach limit, native pixels. */
        public final float minI, minJ, maxI, maxJ;
        /** True where the reach ends by joining another river (its last vertex is the confluence). */
        public boolean junction;

        Reach(float[] i, float[] j, float[] level, float[] halfWidth, float[] depth, float[] bank, float[] reachLimit,
              boolean mouth) {
            this(i, j, level, halfWidth, depth, bank, reachLimit, mouth, null, null, null, null);
        }

        Reach(float[] i, float[] j, float[] level, float[] halfWidth, float[] depth, float[] bank, float[] reachLimit,
              boolean mouth, float[] along, float[] curvature, float[] braid, float[] detail) {
            this.n = i.length;
            this.along = along != null ? along : new float[i.length];
            this.curvature = curvature != null ? curvature : new float[i.length];
            this.braid = braid != null ? braid : new float[i.length];
            this.detail = detail != null ? detail : new float[i.length];
            this.i = i;
            this.j = j;
            this.level = level;
            this.halfWidth = halfWidth;
            this.depth = depth;
            this.bank = bank;
            this.reachLimit = reachLimit;
            this.mouth = mouth;
            float a = Float.MAX_VALUE, b = Float.MAX_VALUE, c = -Float.MAX_VALUE, d = -Float.MAX_VALUE;
            for (int k = 0; k < n; k++) {
                float r = reachLimit[k] / RES;
                a = Math.min(a, i[k] - r);
                b = Math.min(b, j[k] - r);
                c = Math.max(c, i[k] + r);
                d = Math.max(d, j[k] + r);
            }
            this.minI = a;
            this.minJ = b;
            this.maxI = c;
            this.maxJ = d;
        }
    }

    /**
     * A lake filling a basin of one cell up to the level where it spills: the samples of the cell
     * below that level. Water stands at the level wherever the ground lies below it within the
     * squares of four samples that touch the basin.
     */
    public static final class Lake {
        public final int ci, cj;
        /** Water surface (m). */
        public final float level;
        /** Level of the basin in the low-frequency ground, before it was laid on the finished ground. */
        float basinLevel;
        private final boolean[] mask;
        /** Bounds of the basin, native pixels. */
        public final float minI, minJ, maxI, maxJ;

        Lake(int ci, int cj, float level, boolean[] mask) {
            this.ci = ci;
            this.cj = cj;
            this.level = level;
            this.basinLevel = level;
            this.mask = mask;
            int r0 = CL, c0 = CL, r1 = -1, c1 = -1;
            for (int v = 0; v < mask.length; v++) {
                if (!mask[v]) continue;
                r0 = Math.min(r0, v / CL);
                r1 = Math.max(r1, v / CL);
                c0 = Math.min(c0, v % CL);
                c1 = Math.max(c1, v % CL);
            }
            this.minI = (ci * CL + r0 - 0.5f) * LC;
            this.maxI = (ci * CL + r1 + 1.5f) * LC;
            this.minJ = (cj * CL + c0 - 0.5f) * LC;
            this.maxJ = (cj * CL + c1 + 1.5f) * LC;
        }

        /** Whether native pixel position (i, j) lies where this lake may stand. */
        public boolean covers(float i, float j) {
            float rs = i / LC - ci * CL, cs = j / LC - cj * CL;
            int a = (int) Math.floor(rs - 0.5f), b = (int) Math.floor(cs - 0.5f);
            return has(a, b) || has(a + 1, b) || has(a, b + 1) || has(a + 1, b + 1);
        }

        boolean has(int r, int c) {
            return r >= 0 && r < CL && c >= 0 && c < CL && mask[r * CL + c];
        }

        boolean has(int v) {
            return mask[v];
        }

        public int samples() {
            int n = 0;
            for (boolean b : mask) if (b) n++;
            return n;
        }
    }

    /** The rivers of one coarse cell. */
    public static final class CellRivers {
        public final int ci, cj;
        public final List<Reach> reaches;
        /** Lakes the rivers fill on their way. */
        public final List<Lake> lakes;
        /** Pools behind sills where the river leaves the cell higher than it entered (diagnostics). */
        public final float pondRise;
        /** Diagnostics: the crossings and trees of the cell. */
        public final StringBuilder notes = new StringBuilder();
        /** Where the cell's rivers leave it. */
        final ExitInfo info;
        /** Gorges cut through low ridges, and rivers turned from where the network sent them (diagnostics). */
        public int gorges, turns;

        CellRivers(int ci, int cj, List<Reach> reaches, List<Lake> lakes, float pondRise, ExitInfo info) {
            this.ci = ci;
            this.cj = cj;
            this.reaches = reaches;
            this.lakes = lakes;
            this.pondRise = pondRise;
            this.info = info;
        }

        public boolean isEmpty() {
            return reaches.isEmpty() && lakes.isEmpty();
        }
    }

    private final HydroNetwork hydro;
    private final Lowfreq lowfreq;
    private final long seed;
    private final FastNoiseLite meander;
    private final Map<Long, CellRivers> cache = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, CellRivers> e) {
            return size() > 256;
        }
    };
    /** Where each cell's rivers leave it, as decided by the cell. */
    private final Map<Long, ExitInfo> exitMemo = new LinkedHashMap<>(512, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, ExitInfo> e) {
            return size() > 1024;
        }
    };
    /** Elevation of a cell plus its one-sample ring. */
    private final Map<Long, float[]> rings = new LinkedHashMap<>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, float[]> e) {
            return size() > 192;
        }
    };
    private final Fine fineSource;
    /** Finished elevation of cells whose rivers were laid on it. */
    private final Map<Long, FineGround> fines = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, FineGround> e) {
            return size() > 12;
        }
    };
    /** The terrain version the cached rivers were made for. */
    private int madeFor = WorldTerrain.version();

    public RiverRouter(HydroNetwork hydro, Lowfreq lowfreq, long seed) {
        this(hydro, lowfreq, null, seed);
    }

    /** @param fine the finished elevation, or null to lay rivers on the low-frequency elevation alone */
    public RiverRouter(HydroNetwork hydro, Lowfreq lowfreq, Fine fine, long seed) {
        this.hydro = hydro;
        this.lowfreq = lowfreq;
        this.fineSource = fine;
        this.seed = seed;
        this.meander = new FastNoiseLite((int) (seed ^ (seed >>> 32)) ^ 0x51ab1e);
        meander.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        meander.SetFrequency(1f);
        meander.SetFractalType(FastNoiseLite.FractalType.FBm);
        meander.SetFractalOctaves(2);
        meander.SetFractalGain(0.35f);
    }

    /** Rivers of coarse cell (ci = row/Z, cj = column/X). Call on the inference thread. */
    public CellRivers cell(int ci, int cj) {
        long key = ((long) ci << 32) ^ (cj & 0xffffffffL);
        synchronized (cache) {
            if (madeFor != WorldTerrain.version()) {   // another world, whose rivers are made differently
                cache.clear();
                synchronized (exitMemo) {
                    exitMemo.clear();
                }
                madeFor = WorldTerrain.version();
            }
            CellRivers r = cache.get(key);
            if (r != null) return r;
        }
        CellRivers r = compute(ci, cj, true);
        synchronized (cache) {
            cache.put(key, r);
        }
        return r;
    }

    private float[] ring(int ci, int cj) {
        long key = ((long) ci << 32) ^ (cj & 0xffffffffL);
        synchronized (rings) {
            float[] r = rings.get(key);
            if (r != null) return r;
        }
        float[] r = lowfreq.get(ci * CL - 1, cj * CL - 1, ci * CL + CL + 1, cj * CL + CL + 1);
        synchronized (rings) {
            rings.put(key, r);
        }
        return r;
    }

    /** The finished elevation of a cell and {@link FineGround#PAD} pixels around it, or null without a source. */
    private FineGround fine(int ci, int cj) {
        if (fineSource == null) return null;
        long key = ((long) ci << 32) ^ (cj & 0xffffffffL);
        synchronized (fines) {
            FineGround f = fines.get(key);
            if (f != null) return f;
        }
        int n = HydroNetwork.CELL + 2 * FineGround.PAD;
        int i0 = ci * HydroNetwork.CELL - FineGround.PAD, j0 = cj * HydroNetwork.CELL - FineGround.PAD;
        FineGround f = new FineGround(fineSource.get(i0, j0, i0 + n, j0 + n), i0, j0, n);
        synchronized (fines) {
            fines.put(key, f);
        }
        return f;
    }

    /** The finished 30 m elevation over a cell and a margin around it. */
    static final class FineGround {
        /** Native pixels beyond the cell: the far end of a crossing's straight stretch, and more. */
        static final int PAD = 40;
        final float[] g;
        final int i0, j0, n;

        FineGround(float[] g, int i0, int j0, int n) {
            this.g = g;
            this.i0 = i0;
            this.j0 = j0;
            this.n = n;
        }

        /** Bilinear elevation at native position (i, j); pixel centres lie at index + 0.5. */
        float at(float i, float j) {
            float y = Math.max(0f, Math.min(n - 1.001f, i - i0 - 0.5f));
            float x = Math.max(0f, Math.min(n - 1.001f, j - j0 - 0.5f));
            int y0 = (int) y, x0 = (int) x;
            float fy = y - y0, fx = x - x0;
            int p = y0 * n + x0;
            return (g[p] * (1 - fx) + g[p + 1] * fx) * (1 - fy) + (g[p + n] * (1 - fx) + g[p + n + 1] * fx) * fy;
        }

        /** The highest ground within {@code r} native pixels of (i, j): the centre and two rings of eight. */
        float maxAround(float i, float j, float r) {
            float m = at(i, j);
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                m = Math.max(m, at(i + r * (float) Math.cos(a), j + r * (float) Math.sin(a)));
                double b = a + Math.PI / 8;
                m = Math.max(m, at(i + 0.5f * r * (float) Math.cos(b), j + 0.5f * r * (float) Math.sin(b)));
            }
            return m;
        }

        /** The lowest ground within {@code r} native pixels of (i, j): the centre and up to two rings of eight. */
        float minAround(float i, float j, float r) {
            float m = at(i, j);
            if (r < 0.25f) return m;
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                m = Math.min(m, at(i + r * (float) Math.cos(a), j + r * (float) Math.sin(a)));
                if (r > 1.5f) {
                    double b = a + Math.PI / 8;
                    m = Math.min(m, at(i + 0.5f * r * (float) Math.cos(b), j + 0.5f * r * (float) Math.sin(b)));
                }
            }
            return m;
        }
    }

    /**
     * Standing water on the finished ground of a cell and its margin (terrain version 4): ground
     * below sea level, which the sea fills (the sea itself, and hollows below sea level inland),
     * and the water of the cell's lakes. Water that touches is one body.
     */
    static final class Water {
        final FineGround fg;
        /** Body of each pixel of {@link #fg}, counted from 1; 0 where the ground is dry. */
        final int[] body;
        /** Pixels of each body (index body - 1). */
        final int[] size;
        /** Water level of each body (m): its highest lake, or the sea. */
        final float[] level;

        Water(FineGround fg, List<Lake> lakes) {
            this.fg = fg;
            int n = fg.n, total = n * n;
            boolean[] wet = new boolean[total];
            float[] lv = new float[total];
            for (int p = 0; p < total; p++) wet[p] = fg.g[p] < 0f;
            for (Lake lk : lakes) {
                // where the carver lets a lake's water stand
                int y0 = Math.max(0, (int) Math.floor(lk.minI) - fg.i0), y1 = Math.min(n - 1, (int) Math.ceil(lk.maxI) - fg.i0);
                int x0 = Math.max(0, (int) Math.floor(lk.minJ) - fg.j0), x1 = Math.min(n - 1, (int) Math.ceil(lk.maxJ) - fg.j0);
                for (int y = y0; y <= y1; y++) {
                    for (int x = x0; x <= x1; x++) {
                        int p = y * n + x;
                        if (fg.g[p] >= lk.level || !lk.covers(fg.i0 + y + 0.5f, fg.j0 + x + 0.5f)) continue;
                        wet[p] = true;
                        lv[p] = Math.max(lv[p], lk.level);
                    }
                }
            }
            body = new int[total];
            List<Integer> sizes = new ArrayList<>();
            List<Float> levels = new ArrayList<>();
            int[] queue = new int[total];
            for (int p0 = 0; p0 < total; p0++) {
                if (!wet[p0] || body[p0] != 0) continue;
                int id = sizes.size() + 1, head = 0, tail = 0;
                float top = 0f;
                body[p0] = id;
                queue[tail++] = p0;
                while (head < tail) {
                    int p = queue[head++];
                    top = Math.max(top, lv[p]);
                    int y = p / n, x = p % n;
                    for (int d = 0; d < 4; d++) {
                        int yy = y + SIDE_DI[d], xx = x + SIDE_DJ[d];
                        if (yy < 0 || xx < 0 || yy >= n || xx >= n) continue;
                        int q = yy * n + xx;
                        if (!wet[q] || body[q] != 0) continue;
                        body[q] = id;
                        queue[tail++] = q;
                    }
                }
                sizes.add(tail);
                levels.add(top);
            }
            size = new int[sizes.size()];
            level = new float[sizes.size()];
            for (int k = 0; k < size.length; k++) {
                size[k] = sizes.get(k);
                level[k] = levels.get(k);
            }
        }

        /** The body at native position (i, j) if it has at least {@code minSize} pixels, else 0. */
        int at(float i, float j, int minSize) {
            int y = (int) Math.floor(i) - fg.i0, x = (int) Math.floor(j) - fg.j0;
            if (y < 0 || x < 0 || y >= fg.n || x >= fg.n) return 0;
            int b = body[y * fg.n + x];
            return b != 0 && size[b - 1] >= minSize ? b : 0;
        }
    }

    /** How far (m) a river's water stands below the ground under its channel: deeper for larger rivers. */
    static float incision(float q) {
        return Math.min(6f, 1.5f + 0.02f * HydroNetwork.width(q));
    }

    /** The level a crossing beyond a ridge takes: where the river gets to, less the fall of its rapids. */
    static float gorgeLevel(float natural, float ground) {
        float drop = Math.max(4f, Math.min(24f, 0.08f * (ground - natural)));
        return Math.max(natural - drop, Math.min(natural, 1f));
    }

    // ------------------------------------------------------------------
    // Hydraulic geometry shared by the router and the carver
    // ------------------------------------------------------------------

    /**
     * Corridor depth class (samples) of a crossing carrying discharge q: the straight stretch
     * either side of a crossing reaches {@code band - 0.5} samples in, just past the channel and
     * banks, and the crossing keeps {@code band} samples from the cell's corners.
     */
    static int band(float q) {
        return Math.max(1, interiorMargin(q));
    }

    static float halfWidthM(float q) {
        return 0.5f * HydroNetwork.width(q);
    }

    static float bankM(float hw) {
        return Math.max(40f, Math.min(250f, 2f * hw + 40f));
    }

    /**
     * Rows of samples by the cell's edges a river's centre line keeps out of: enough for its
     * channel and banks (a sample's centre lies half a sample in from its edge).
     */
    static int interiorMargin(float q) {
        float hw = halfWidthM(q);
        float reach = hw + bankM(hw) + 20f;
        return Math.max(0, Math.min(4, (int) Math.ceil(reach / SAMPLE_M - 0.5f)));
    }

    // ------------------------------------------------------------------
    // Flows through the cell
    // ------------------------------------------------------------------

    /** One orthogonal step of a flow between two cells, local offsets in -1..1 relative to the cell. */
    private record Step(int fa, int fb, int ta, int tb, float q) {
    }

    /** An edge of the cell with a flow direction across it. */
    private static final class Crossing {
        final int side;     // 0 top, 1 bottom, 2 left, 3 right
        final boolean out;  // leaves the cell
        float q;            // total discharge across
        int k;              // sample index along the edge
        float ground;       // ground at the crossing (m)
        float level;        // water level (m): the ground, or lower where a gorge cuts through
        boolean turned;     // opened by the cell for a river a ridge turned from the network's way

        Crossing(int side, boolean out) {
            this.side = side;
            this.out = out;
        }
    }

    /** Neighbour across each side, and the side it sees this cell on. */
    private static final int[] SIDE_DI = {-1, 1, 0, 0}, SIDE_DJ = {0, 0, -1, 1}, OPPOSITE = {1, 0, 3, 2};

    private static int sideOf(int a, int b) {
        if (a == -1) return 0;
        if (a == 1) return 1;
        if (b == -1) return 2;
        return 3;
    }

    private HydroNetwork.Cell at(HydroNetwork.Cell[] h, int a, int b) {
        return h[(a + 1) * 3 + (b + 1)];
    }

    /**
     * The orthogonal neighbour a diagonal flow from (a, b) in direction (da, db) passes through:
     * the lower of the two cells beside the corner, avoiding one that would send water back.
     */
    private int[] via(HydroNetwork.Cell[] h, int a, int b, int da, int db) {
        int[][] cand = {{a + da, b}, {a, b + db}};
        HydroNetwork.Cell r = at(h, a + da, b + db);
        float bestS = Float.MAX_VALUE;
        int best = 0;
        for (int k = 0; k < 2; k++) {
            HydroNetwork.Cell m = at(h, cand[k][0], cand[k][1]);
            float s = m.level();
            if (m.dir() >= 0 && m.receiverI() == m.ci() - cand[k][0] + a && m.receiverJ() == m.cj() - cand[k][1] + b) {
                s += 1e6f;   // m drains into c: crossing back would loop
            }
            if (r.dir() >= 0 && r.receiverI() == m.ci() && r.receiverJ() == m.cj()) s += 1e6f;
            if (s < bestS || (s == bestS && hash01(m.ci(), m.cj(), 7) < 0.5f)) {
                bestS = s;
                best = k;
            }
        }
        return cand[best];
    }

    /** Where a cell's rivers leave it, as its neighbours see them. */
    static final class ExitInfo {
        /** Crossings leaving the cell, by side (null where none). */
        final Crossing[] out = new Crossing[4];
        /** Side a river leaves by, for each side the drainage network sends it out of. */
        final int[] route = {0, 1, 2, 3};
    }

    private static final ExitInfo NO_EXITS = new ExitInfo();

    /**
     * Whether water in cell {@code x} may leave towards neighbour {@code n} instead of where the
     * network sends it, when a ridge bars that way: into the sea, or into another river whose way
     * down never comes back through {@code x}.
     */
    private boolean canTurn(HydroNetwork.Cell x, HydroNetwork.Cell n) {
        if (!x.isRiver() || x.is(HydroNetwork.SEA)) return false;
        if (n.is(HydroNetwork.SEA)) return true;
        if (n.dir() < 0) return false;
        if (!n.isRiver()) {
            // a side valley without a river of its own carries the water down to the river (or
            // sea) it drains into; lower than x, so water turned this way never comes round again
            if (!carrier(n) || n.level() >= x.level() - 0.01f) return false;
            n = hydro.cell(n.receiverI(), n.receiverJ());
            if (n.ci() == x.ci() && n.cj() == x.cj()) return false;
            if (n.is(HydroNetwork.SEA)) return true;
        }
        // follow n's river down until it is lower than x (it can then never reach x)
        HydroNetwork.Cell c = n;
        for (int step = 0; step < 256; step++) {
            if (c.ci() == x.ci() && c.cj() == x.cj()) return false;
            if (c.dir() < 0 || c.is(HydroNetwork.SEA) || c.level() < x.level() - 0.01f) return true;
            c = hydro.cell(c.receiverI(), c.receiverJ());
        }
        return false;
    }

    /** A land cell without a river that drains straight into a river or the sea. */
    private boolean carrier(HydroNetwork.Cell n) {
        if (n.isRiver() || n.is(HydroNetwork.SEA) || n.dir() < 0) return false;
        if (HydroNetwork.DI[n.dir()] != 0 && HydroNetwork.DJ[n.dir()] != 0) return false;
        HydroNetwork.Cell r = hydro.cell(n.receiverI(), n.receiverJ());
        return r.is(HydroNetwork.SEA) || r.isRiver();
    }

    /** Of two rivers turned towards each other across the edge between x and n, whether x's goes on. */
    private boolean turnWins(HydroNetwork.Cell x, HydroNetwork.Cell n) {
        if (x.level() != n.level()) return x.level() > n.level();
        return x.ci() != n.ci() ? x.ci() < n.ci() : x.cj() < n.cj();
    }

    /** The exits a cell decides on from its own ground and the flows the network sends into it. */
    private ExitInfo exitInfo(int ci, int cj) {
        long key = ((long) ci << 32) ^ (cj & 0xffffffffL);
        synchronized (exitMemo) {
            ExitInfo r = exitMemo.get(key);
            if (r != null) return r;
        }
        ExitInfo r = compute(ci, cj, false).info;
        synchronized (exitMemo) {
            exitMemo.put(key, r);
        }
        return r;
    }

    private static Crossing copyOf(Crossing o, int side, boolean out) {
        Crossing c = new Crossing(side, out);
        c.q = o.q;
        c.k = o.k;
        c.ground = o.ground;
        c.level = o.level;
        c.turned = o.turned;
        return c;
    }

    /**
     * The rivers of a cell. Deciding ({@code fin} false), the cell takes the flows the drainage
     * network sends in and works out where each leaves: where the network says if the water can
     * get there, else over the lowest edge into a lower valley beside, else through a low ridge
     * in a gorge, else into a lake (the river beyond rising again from springs). The final cell
     * keeps those exits and takes its entries from what its neighbours decided.
     */
    private CellRivers compute(int ci, int cj, boolean fin) {
        boolean v4 = WorldTerrain.riverHierarchy();
        HydroNetwork.Cell[] h = new HydroNetwork.Cell[9];
        for (int a = -1; a <= 1; a++)
            for (int b = -1; b <= 1; b++)
                h[(a + 1) * 3 + (b + 1)] = hydro.cell(ci + a, cj + b);
        HydroNetwork.Cell self = at(h, 0, 0);

        // every orthogonal step of every river flow among the 3x3 cells
        List<Step> steps = new ArrayList<>();
        // through flows: the step into this cell paired with the step out of it
        List<Step[]> through = new ArrayList<>();
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                HydroNetwork.Cell c = at(h, a, b);
                if (!c.isRiver() || c.dir() < 0) continue;
                int da = HydroNetwork.DI[c.dir()], db = HydroNetwork.DJ[c.dir()];
                int ra = a + da, rb = b + db;
                if (Math.abs(ra) > 1 || Math.abs(rb) > 1) continue;
                float q = c.discharge();
                if (da == 0 || db == 0) {
                    steps.add(new Step(a, b, ra, rb, q));
                } else {
                    int[] m = via(h, a, b, da, db);
                    Step s1 = new Step(a, b, m[0], m[1], q);
                    steps.add(s1);
                    if (!at(h, m[0], m[1]).is(HydroNetwork.SEA)) {
                        Step s2 = new Step(m[0], m[1], ra, rb, q);
                        steps.add(s2);
                        if (m[0] == 0 && m[1] == 0) through.add(new Step[]{s1, s2});
                    }
                }
            }
        }

        // crossings the network puts on this cell's four edges
        Crossing[] in = new Crossing[4], out = new Crossing[4];
        for (Step s : steps) {
            if (s.fa == 0 && s.fb == 0) {
                int side = sideOf(s.ta, s.tb);
                if (out[side] == null) out[side] = new Crossing(side, true);
                out[side].q += s.q;
            } else if (s.ta == 0 && s.tb == 0) {
                int side = sideOf(s.fa, s.fb);
                if (in[side] == null) in[side] = new Crossing(side, false);
                in[side].q += s.q;
            }
        }
        boolean[] clean = new boolean[4];
        for (int k = 0; k < 4; k++) clean[k] = in[k] == null && out[k] == null;
        // neighbours that may turn their river into this cell across an edge without network flow
        boolean[] mayTurnIn = new boolean[4];
        for (int k = 0; k < 4; k++) {
            HydroNetwork.Cell m = at(h, SIDE_DI[k], SIDE_DJ[k]);
            mayTurnIn[k] = clean[k] && (canTurn(m, self) || (fin && carrier(m)
                    && m.receiverI() == ci && m.receiverJ() == cj));
        }
        boolean carrying = !fin && carrier(self);

        boolean any = false;
        for (int k = 0; k < 4; k++) any |= in[k] != null || out[k] != null || (fin && mayTurnIn[k]);
        boolean source = self.isRiver() && !self.is(HydroNetwork.SEA);
        if (carrying) return carrierExits(ci, cj, h, self, clean);
        if (!any && !source) return new CellRivers(ci, cj, List.of(), List.of(), 0f, NO_EXITS);

        // the exits this cell decided on, and the water its neighbours send in
        ExitInfo own = fin ? exitInfo(ci, cj) : new ExitInfo();
        Crossing[] up = new Crossing[4];
        boolean[] turnedIn = new boolean[4], cancelled = new boolean[4];
        if (fin) {
            boolean anyIn = false;
            for (int k = 0; k < 4; k++) {
                if (in[k] == null && !mayTurnIn[k]) continue;
                Crossing o = exitInfo(ci + SIDE_DI[k], cj + SIDE_DJ[k]).out[OPPOSITE[k]];
                if (o != null) {
                    up[k] = o;
                    turnedIn[k] = in[k] == null;
                    anyIn = true;
                }
            }
            // two rivers turned towards each other across one edge: the one turned down into the
            // lower cell goes on, the other ends in a lake here
            for (int k = 0; k < 4; k++) {
                if (up[k] == null || !up[k].turned || own.out[k] == null || !own.out[k].turned) continue;
                if (turnWins(self, at(h, SIDE_DI[k], SIDE_DJ[k]))) {
                    up[k] = null;
                    turnedIn[k] = false;
                } else {
                    cancelled[k] = true;
                }
            }
            boolean anyOut = false;
            for (int k = 0; k < 4; k++) anyOut |= own.out[k] != null;
            if (!anyIn && !anyOut) return new CellRivers(ci, cj, List.of(), List.of(), 0f, NO_EXITS);
        }

        int ownExit = -1;   // side, or -1 for none
        boolean ownSea = self.is(HydroNetwork.SEA);
        if (!ownSea && (self.isRiver() || carrier(self)) && self.dir() >= 0) {
            int da = HydroNetwork.DI[self.dir()], db = HydroNetwork.DJ[self.dir()];
            if (da == 0 || db == 0) ownExit = sideOf(da, db);
            else {
                int[] m = via(h, 0, 0, da, db);
                ownExit = sideOf(m[0], m[1]);
            }
        }

        // how far from the edges the rivers keep: room for the largest one's channel and banks
        float qMax = source ? self.discharge() : 0f;
        for (int k = 0; k < 4; k++) {
            if (in[k] != null) qMax = Math.max(qMax, in[k].q);
            if (out[k] != null) qMax = Math.max(qMax, out[k].q);
            if (mayTurnIn[k]) qMax = Math.max(qMax, at(h, SIDE_DI[k], SIDE_DJ[k]).discharge());
            if (up[k] != null) qMax = Math.max(qMax, up[k].q);
        }

        float[] g = ring(ci, cj);
        for (int side = 0; side < 4; side++) placeCrossings(ci, cj, g, side, in[side], out[side]);
        Grid grid = new Grid(g, interiorMargin(qMax), ci, cj);
        if (fin && WorldTerrain.naturalRivers()) grid.fine = fine(ci, cj);
        if (v4 && grid.fine != null) {
            grid.pending = new ArrayList<>();
            for (HydroNetwork.Cell c : h) grid.coast |= c.is(HydroNetwork.SEA);
        }

        // the trees each entry feeds: the cell's own (water ending here) and those of through flows
        boolean[] ownSide = new boolean[4];
        boolean ownInflow = false;
        for (Step s : steps) {
            if (!(s.ta == 0 && s.tb == 0) || (s.fa == 0 && s.fb == 0)) continue;
            boolean isThrough = false;
            for (Step[] t : through) isThrough |= t[0] == s;
            if (!isThrough) {
                ownSide[sideOf(s.fa, s.fb)] = true;
                ownInflow = true;
            }
        }
        if (fin) {
            // entries as the neighbours let them go; a river turned elsewhere does not come in
            for (int k = 0; k < 4; k++) {
                in[k] = up[k] != null ? copyOf(up[k], k, false) : null;
                if (turnedIn[k]) ownSide[k] = true;
                out[k] = own.out[k] != null && !cancelled[k] ? copyOf(own.out[k], k, true) : null;
            }
        }
        Map<Integer, List<Crossing>> feeds = new LinkedHashMap<>();
        for (int side = 0; side < 4; side++)
            if (ownSide[side] && in[side] != null) feeds.computeIfAbsent(ownExit, x -> new ArrayList<>()).add(in[side]);
        for (Step[] t : through) {
            int si = sideOf(t[0].fa, t[0].fb), so = sideOf(t[1].ta, t[1].tb);
            List<Crossing> l = feeds.computeIfAbsent(so, x -> new ArrayList<>());
            if (in[si] != null && !l.contains(in[si])) l.add(in[si]);
        }
        if (source && !ownInflow) feeds.computeIfAbsent(ownExit, x -> new ArrayList<>());
        if (fin && v4 && ownExit >= 0 && !feeds.containsKey(ownExit)) {
            // every exit this cell decided keeps its river: where the river coming in was turned
            // away by a neighbour, a spring feeds the exit
            int fe = own.route[ownExit];
            if (fe >= 0 && out[fe] != null && !cancelled[fe]) feeds.put(ownExit, new ArrayList<>());
        }

        StringBuilder notes = new StringBuilder();
        List<Reach> reaches = new ArrayList<>();
        List<Lake> lakes = new ArrayList<>();
        if (grid.pending != null) grid.lakes = lakes;
        float pondRise = 0f;
        int gorges = 0, turns = 0;
        ExitInfo info = fin ? own : new ExitInfo();
        Crossing[] turned = new Crossing[4];   // exits this cell opened for turned rivers

        for (Map.Entry<Integer, List<Crossing>> f : feeds.entrySet()) {
            int exit = f.getKey();
            List<Crossing> entries = f.getValue();
            int finalExit = exit >= 0 && fin ? own.route[exit] : exit;
            boolean lost = finalExit >= 0 && cancelled[finalExit];
            if (lost) {
                notes.append(String.format(" [turn %d -> %d lost: lake]", exit, finalExit));
                finalExit = -1;
            }
            Crossing ex = finalExit >= 0 ? out[finalExit] : null;
            if (finalExit >= 0 && ex == null) {
                // an exit without a step: before version 4 the river was dropped at the cell's
                // edge; since, it ends in this cell (in the sea, or a lake)
                if (!v4 || entries.isEmpty()) continue;
                finalExit = -1;
            }
            int mode = finalExit >= 0 ? Tree.EDGE : (ownSea && !lost ? Tree.SEA : Tree.SINK);
            float qOut = ex != null ? ex.q : 0f;
            if (mode != Tree.EDGE) {
                for (Crossing e : entries) qOut += e.q;
                if (mode == Tree.SINK) qOut *= 0.5f;
            }
            // a river rising here, or water the network sends this way that a neighbour turned elsewhere
            float srcQ = 0f;
            if (entries.isEmpty()) srcQ = exit == ownExit && source ? self.discharge() : (ex != null ? ex.q : 0f);
            if (entries.isEmpty() && srcQ <= 0f) continue;
            boolean headwater = entries.isEmpty() && exit == ownExit && source;
            Tree tree = tree(grid, entries, ex, mode, qOut, srcQ, headwater);
            if (fin) {
                // an exit taken lower than the ground there runs through a gorge
                tree.gorge = ex != null && ex.level < ex.ground - 0.01f;
                if (tree.gorge) {
                    gorges++;
                    notes.append(String.format(" [gorge: exit %.0f at %.0f]", ex.ground, ex.level));
                }
                if (finalExit != exit) {
                    turns++;
                    notes.append(String.format(" [turned %d -> %d]", exit, finalExit));
                }
            } else if (mode == Tree.EDGE && tree.badness() > POND_MAX) {
                // a ridge bars the way the network sends this river: find the best way out
                float bestPond = tree.badness();
                Crossing best = ex;
                for (int k = 0; k < 4; k++) {
                    if (!clean[k] || !canTurn(self, at(h, SIDE_DI[k], SIDE_DJ[k]))) continue;
                    Crossing c = turned[k];
                    if (c == null) {
                        c = new Crossing(k, true);
                        c.turned = true;
                        c.q = ex.q;
                        boolean horizontal = k <= 1;
                        int ea = horizontal ? ci + (k == 1 ? 1 : 0) : ci;
                        int eb = horizontal ? cj : cj + (k == 3 ? 1 : 0);
                        c.k = bestK(g, k, ea, eb, horizontal, -100, band(c.q));
                        c.ground = c.level = edgeGround(g, k, c.k);
                    }
                    float p = tree(grid, entries, c, mode, c.q, srcQ, headwater).badness();
                    if (p < bestPond - 0.5f) {
                        bestPond = p;
                        best = c;
                    }
                }
                if (best != ex) {
                    Tree probe = tree(grid, entries, best, mode, best.q, srcQ, headwater);
                    if (bestPond <= POND_MAX || (bestPond < BLOCKED && best.ground - gorgeNatural(probe) <= GORGE_MAX_CUT)) {
                        // over the lowest edge into the valley beside
                        if (turned[best.side] == best) best.q += ex.q;   // joins another turned river
                        else turned[best.side] = best;
                        out[exit] = null;
                        out[best.side] = best;
                        info.route[exit] = best.side;
                        ex = best;
                        qOut = ex.q;
                        tree = tree(grid, entries, ex, mode, qOut, srcQ, headwater);
                        turns++;
                        notes.append(String.format(" [turned %d -> %d, pond %.0f]", exit, best.side, bestPond));
                    }
                }
                if (tree.badness() > POND_MAX) {
                    // still barred: a low ridge is cut through in a gorge with rapids
                    Tree probe = tree(grid, entries, ex, mode, qOut, srcQ, headwater);
                    if (ex.ground - gorgeNatural(probe) <= GORGE_MAX_CUT) {
                        float keep = ex.level;
                        Tree g2 = tree(grid, entries, ex, mode, qOut, srcQ, headwater);
                        g2.gorge = true;
                        g2.setExit = true;
                        g2.route();
                        if (!g2.blocked) {
                            tree = g2;
                            gorges++;
                            notes.append(String.format(" [gorge: exit %.0f -> %.0f]", ex.ground, ex.level));
                        } else {
                            ex.level = keep;
                        }
                    }
                }
            }
            // side streams only where one river system has the cell, so none crosses another's
            boolean single = feeds.size() == 1;
            tree.streams = single;
            float pond = tree.build(reaches, lakes);
            if (pond == Float.POSITIVE_INFINITY && ex != null && v4 && fin) {
                // version 4: rather than end in a lake and rise again beyond the ridge, the river
                // cuts its way through it in a gorge, down the lowest ground
                Tree cut = tree(grid, entries, ex, mode, qOut, srcQ, headwater);
                cut.plain = true;
                cut.gorge = true;
                cut.gap = true;
                cut.streams = single;
                float[] fit = cut.gapFit();
                if (fit[0] <= GAP_MAX_POND && fit[1] <= GAP_MAX_CUT) {
                    pond = cut.build(reaches, lakes);
                    if (pond != Float.POSITIVE_INFINITY) notes.append(String.format(" [cut through: pond %.0f, cut %.0f]", fit[0], fit[1]));
                } else {
                    // a hollow too deep to cross, or a ridge too high to cut: as before
                    notes.append(String.format(" [no gap: pond %.0f, cut %.0f]", fit[0], fit[1]));
                }
            }
            if (pond == Float.POSITIVE_INFINITY && ex == null) {
                // to the sea or a closed basin: the water just runs down the lowest ground
                Tree plain = tree(grid, entries, null, mode, qOut, srcQ, headwater);
                plain.plain = true;
                plain.streams = single;
                pond = plain.build(reaches, lakes);
                notes.append(" [no lakes]");
            }
            if (pond == Float.POSITIVE_INFINITY) {
                // no way out but over a high ridge: the river ends in a lake in this basin, and the one
                // below rises again in the valley that drains to the crossing
                float qSink = 0f;
                for (Crossing e : entries) qSink += e.q;
                if (!entries.isEmpty()) {
                    new Tree(grid, entries, null, Tree.SINK, qSink * 0.5f, 0f).build(reaches, lakes);
                }
                // (since version 4 it rises small, from springs below the ridge, and gathers its
                // water on the way, rather than starting at full width)
                Tree spring = new Tree(grid, List.of(), ex, Tree.EDGE, ex.q, v4 ? Math.min(ex.q, 8f) : ex.q);
                spring.springRange = new float[]{2.5f, 7f};
                spring.headwater = true;   // at the head of a valley draining to the exit, if there is one
                spring.gorge = ex.level < ex.ground - 0.01f;
                spring.build(reaches, lakes);
                notes.append(" [ridge -> lake: ").append(tree.why).append("]");
                pond = 0f;
            }
            pondRise = Math.max(pondRise, pond);
            notes.append(String.format(" tree exit=%d mode=%d qOut=%.0f src=%.0f exitLvl=%s |", finalExit, mode, qOut, srcQ,
                    ex != null ? String.format("%.0f@k%d", ex.level, ex.k) : "-"));
            for (Crossing e : entries) notes.append(String.format(" in side %d k%d lvl %.0f q %.0f;", e.side, e.k, e.level, e.q));
        }
        // (version 4) the rivers on the finished ground, now that every lake of the cell is known
        if (grid.pending != null) for (Runnable r : grid.pending) r.run();
        if (!fin) for (int k = 0; k < 4; k++) info.out[k] = out[k];
        CellRivers res = new CellRivers(ci, cj, reaches, lakes, pondRise, info);
        res.gorges = gorges;
        res.turns = turns;
        res.notes.append(String.format("self river=%b sea=%b dir=%d q=%.0f lvl=%.0f p5=%.0f", self.isRiver(),
                self.is(HydroNetwork.SEA), self.dir(), self.discharge(), self.level(), self.p5())).append(notes);
        return res;
    }

    /**
     * What a side valley without a river of its own decides: rivers its neighbours turned into
     * it leave towards the river or sea it drains into, over the lowest stretch of that edge.
     */
    private CellRivers carrierExits(int ci, int cj, HydroNetwork.Cell[] h, HydroNetwork.Cell self, boolean[] clean) {
        float q = 0f;
        for (int k = 0; k < 4; k++) {
            HydroNetwork.Cell m = at(h, SIDE_DI[k], SIDE_DJ[k]);
            if (!clean[k] || !m.isRiver() || !canTurn(m, self)) continue;
            Crossing o = exitInfo(ci + SIDE_DI[k], cj + SIDE_DJ[k]).out[OPPOSITE[k]];
            if (o != null && o.turned) q += o.q;
        }
        if (q <= 0f) return new CellRivers(ci, cj, List.of(), List.of(), 0f, NO_EXITS);
        int side = sideOf(HydroNetwork.DI[self.dir()], HydroNetwork.DJ[self.dir()]);
        float[] g = ring(ci, cj);
        boolean horizontal = side <= 1;
        int ea = horizontal ? ci + (side == 1 ? 1 : 0) : ci;
        int eb = horizontal ? cj : cj + (side == 3 ? 1 : 0);
        Crossing c = new Crossing(side, true);
        c.q = q;
        c.turned = true;
        c.k = bestK(g, side, ea, eb, horizontal, -100, band(q));
        c.ground = c.level = edgeGround(g, side, c.k);
        ExitInfo info = new ExitInfo();
        info.out[side] = c;
        CellRivers r = new CellRivers(ci, cj, List.of(), List.of(), 0f, info);
        r.notes.append(String.format("carrier q=%.0f -> side %d", q, side));
        return r;
    }

    private Tree tree(Grid grid, List<Crossing> entries, Crossing exit, int mode, float qOut, float srcQ, boolean headwater) {
        Tree t = new Tree(grid, entries, exit, mode, qOut, srcQ);
        t.headwater = headwater;
        return t;
    }

    /** Where the water gets to at the exit when it keeps to the valley floor (the bottom of a gorge). */
    private static float gorgeNatural(Tree probe) {
        probe.gorge = true;
        return probe.naturalLevel();
    }

    // ------------------------------------------------------------------
    // Crossings
    // ------------------------------------------------------------------

    /** Ground (m) along one edge of the cell at sample k: the mean of the samples on either side. */
    private static float edgeGround(float[] g, int side, int k) {
        return switch (side) {
            case 0 -> 0.5f * (g[k + 1] + g[GS + k + 1]);
            case 1 -> 0.5f * (g[CL * GS + k + 1] + g[(CL + 1) * GS + k + 1]);
            case 2 -> 0.5f * (g[(k + 1) * GS] + g[(k + 1) * GS + 1]);
            default -> 0.5f * (g[(k + 1) * GS + CL] + g[(k + 1) * GS + CL + 1]);
        };
    }

    /**
     * Places the crossings of one edge. Both cells sharing the edge see the same flows across it
     * and the same ground along it, so they place the crossings alike. Water going down/right is
     * placed first; water going the other way (rare) keeps clear of it.
     */
    private void placeCrossings(int ci, int cj, float[] g, int side, Crossing in, Crossing out) {
        if (in == null && out == null) return;
        // global identity of the edge: horizontal edges by (row boundary, column), vertical by (row, column boundary)
        boolean horizontal = side <= 1;
        int ea = horizontal ? ci + (side == 1 ? 1 : 0) : ci;
        int eb = horizontal ? cj : cj + (side == 3 ? 1 : 0);
        // "forward" is down (horizontal edge) or right (vertical edge)
        boolean outForward = side == 1 || side == 3;
        Crossing fwd = outForward ? out : in, back = outForward ? in : out;
        int kf = -100;
        if (fwd != null) {
            kf = bestK(g, side, ea, eb, horizontal, -100, band(fwd.q));
            fwd.k = kf;
            fwd.ground = fwd.level = edgeGround(g, side, kf);
        }
        if (back != null) {
            back.k = bestK(g, side, ea, eb, horizontal, kf, band(back.q));
            back.ground = back.level = edgeGround(g, side, back.k);
        }
    }

    /**
     * The lowest stretch of the edge. A crossing keeps {@code kMin} samples from the corners, so its
     * straight corridor (and the banks it carves) never reaches the cell's other edges.
     */
    private int bestK(float[] g, int side, int ea, int eb, boolean horizontal, int avoid, int kMin) {
        float best = Float.MAX_VALUE;
        int bk = CL / 2;
        float mid = (CL - 1) / 2f;
        for (int k = kMin; k <= CL - 1 - kMin; k++) {
            if (avoid > -100 && Math.abs(k - avoid) < 6) continue;
            float t = (k - mid) / mid;
            float s = edgeGround(g, side, k) + 8f * t * t * t * t
                    + 4f * hash01(ea * 2 + (horizontal ? 0 : 1), eb, k);
            if (s < best) {
                best = s;
                bk = k;
            }
        }
        return bk;
    }

    // ------------------------------------------------------------------
    // Valley-floor routing inside the cell
    // ------------------------------------------------------------------

    /** The cell's elevation grid and the nodes a river may use away from the edges. */
    private final class Grid {
        final float[] g;
        final int lo, hi;     // allowed node rows/columns
        final int ci, cj;
        final float gMin;
        /** The finished elevation the final rivers are laid on (terrain version 3), else null. */
        FineGround fine;
        /**
         * Terrain version 4, on the finished ground: trees waiting to lay their rivers on it until
         * every tree of the cell has filled its lakes, so each river meets all of them; else null.
         */
        List<Runnable> pending;
        /** The cell's lakes (terrain version 4, on the finished ground). */
        List<Lake> lakes = List.of();
        /** Whether the cell or one beside it is sea in the drainage network (terrain version 4). */
        boolean coast;
        private Water water;

        /** Whether each body of {@link #water()} is the open sea: 0 not yet known, 1 yes, 2 no. */
        private byte[] openBody;

        /** Standing water on the finished ground with all of the cell's lakes (terrain version 4). */
        Water water() {
            if (water == null) water = new Water(fine, lakes);
            return water;
        }

        /**
         * Whether body b of {@link #water()} is the open sea: somewhere in it the low-frequency
         * ground lies below sea level, or the sea lies all around for 150 m (as
         * {@code Poly.openSea} judges a vertex). Only meaningful by a coast.
         */
        boolean openSea(int b) {
            Water w = water();
            if (openBody == null) openBody = new byte[w.size.length];
            if (openBody[b - 1] == 0) {
                FineGround fg = w.fg;
                boolean open = false;
                for (int y = 0; y < fg.n && !open; y += 2) {
                    for (int x = 0; x < fg.n && !open; x += 2) {
                        if (w.body[y * fg.n + x] != b) continue;
                        float i = fg.i0 + y + 0.5f, j = fg.j0 + x + 0.5f;
                        open = ground(i / LC - ci * CL, j / LC - cj * CL) < 0f || fg.maxAround(i, j, 150f / RES) < 0f;
                    }
                }
                openBody[b - 1] = (byte) (open ? 1 : 2);
            }
            return openBody[b - 1] == 1;
        }

        Grid(float[] g, int band, int ci, int cj) {
            this.g = g;
            this.lo = band;
            this.hi = CL - 1 - band;
            this.ci = ci;
            this.cj = cj;
            float m = Float.MAX_VALUE;
            for (int r = lo; r <= hi; r++) for (int c = lo; c <= hi; c++) m = Math.min(m, at(r, c));
            this.gMin = m;
        }

        float at(int r, int c) {
            return g[(r + 1) * GS + c + 1];
        }

        /** Bilinear ground at local sample coordinates (sample centres at index + 0.5). */
        float ground(float r, float c) {
            float y = r - 0.5f + 1f, x = c - 0.5f + 1f;   // grid coordinates
            y = Math.max(0f, Math.min(GS - 1.001f, y));
            x = Math.max(0f, Math.min(GS - 1.001f, x));
            int y0 = (int) y, x0 = (int) x;
            float fy = y - y0, fx = x - x0;
            float a = g[y0 * GS + x0], b = g[y0 * GS + x0 + 1], c2 = g[(y0 + 1) * GS + x0], d = g[(y0 + 1) * GS + x0 + 1];
            return (a * (1 - fx) + b * fx) * (1 - fy) + (c2 * (1 - fx) + d * fx) * fy;
        }

        boolean allowed(int r, int c) {
            return r >= lo && r <= hi && c >= lo && c <= hi;
        }

        private float[] rim;

        /**
         * The level at which water standing at each sample would spill to the cell's outermost
         * samples: a lake there must stay below it to keep inside the cell.
         */
        float rim(int v) {
            if (rim == null) {
                int n = CL * CL;
                float[] f = new float[n];
                Arrays.fill(f, Float.MAX_VALUE);
                PriorityQueue<long[]> pq = new PriorityQueue<>((x, y) -> Long.compare(x[0], y[0]));
                for (int u = 0; u < n; u++) {
                    int r = u / CL, c = u % CL;
                    if (r == 0 || c == 0 || r == CL - 1 || c == CL - 1) {
                        f[u] = at(r, c);
                        pq.add(new long[]{sortable(f[u]), u});
                    }
                }
                while (!pq.isEmpty()) {
                    long[] e = pq.poll();
                    int u = (int) e[1];
                    if (sortable(f[u]) != e[0]) continue;
                    int ur = u / CL, uc = u % CL;
                    for (int d = 0; d < 8; d++) {
                        int vr = ur + HydroNetwork.DI[d], vc = uc + HydroNetwork.DJ[d];
                        if (vr < 0 || vc < 0 || vr >= CL || vc >= CL) continue;
                        int w = vr * CL + vc;
                        float nf = Math.max(at(vr, vc), f[u]);
                        if (nf < f[w]) {
                            f[w] = nf;
                            pq.add(new long[]{sortable(nf), w});
                        }
                    }
                }
                rim = f;
            }
            return rim[v];
        }

        /**
         * Cost of stepping onto a node: length times how far it sits above the valley floor, or, for
         * a river that must leave the cell at level {@code ref}, how far it strays from that level:
         * hollows below the exit would leave the river standing in a pond, so they cost more.
         */
        float cost(int r, int c, float len, float ref) {
            return cost(r, c, at(r, c), len, ref);
        }

        /** {@link #cost(int, int, float, float)} for a node whose water stands at {@code e}. */
        float cost(int r, int c, float e, float len, float ref) {
            float lift = e >= ref ? (e - ref) / VALLEY_H : 3f * (ref - e) / VALLEY_H;
            float wander = 0.25f * valueNoise(ci * CL + r, cj * CL + c);
            return len * (1f + lift) * (1f + wander);
        }
    }

    private final class Tree {
        static final int EDGE = 0, SEA = 1, SINK = 2;
        final Grid grid;
        final List<Crossing> entries;
        final Crossing exit;
        final int mode;
        final float qOut;
        final float sourceQ;
        /** Distance (samples) from the exit within which a rising river starts. */
        float[] springRange = {0.35f * CL, 0.6f * CL};
        /** The river rises in this cell: it starts at the head of its valley. */
        boolean headwater;
        /** The river leaves through a gorge below the ground at the exit, and keeps to the valley floor. */
        boolean gorge;
        /**
         * Version 4's way through a ridge where there is no other (a water gap): the path keeps
         * to ground at or above the exit level, cutting through what stands higher, and goes down
         * into hollows below it only where there is no way round them.
         */
        boolean gap;
        /** Small streams may run down side valleys into this tree's rivers (terrain version 4). */
        boolean streams;
        /** Work out the exit level from where the river gets to (a gorge cut here); otherwise it is given. */
        boolean setExit;

        Tree(Grid grid, List<Crossing> entries, Crossing exit, int mode, float qOut, float sourceQ) {
            this.grid = grid;
            this.entries = entries;
            this.exit = exit;
            this.mode = mode;
            this.qOut = qOut;
            this.sourceQ = sourceQ;
        }

        int innerNode(Crossing c) {
            int lo = grid.lo, hi = grid.hi;
            // where the crossing's straight corridor ends
            int d = Math.max(lo, band(c.q) - 1);
            int k = Math.max(lo, Math.min(hi, c.k));
            return switch (c.side) {
                case 0 -> d * CL + k;
                case 1 -> (CL - 1 - d) * CL + k;
                case 2 -> k * CL + d;
                default -> k * CL + (CL - 1 - d);
            };
        }

        /** Boundary point and the end of the straight stretch, local sample coordinates {r0, c0, r1, c1}. */
        float[] corridor(Crossing c) {
            float d = band(c.q) - 0.5f;   // constant stretch: deeper than the crossing's carving reaches
            float k = c.k + 0.5f;
            return switch (c.side) {
                case 0 -> new float[]{0f, k, d, k};
                case 1 -> new float[]{CL, k, CL - d, k};
                case 2 -> new float[]{k, 0f, k, d};
                default -> new float[]{k, CL, k, CL - d};
            };
        }

        // routing state: the level water fills each node to on its way out, the valley-floor paths
        // to the exit along which that level never rises, and where the branches start
        float[] dist, plen, fill;
        int[] next, par;
        List<Integer> targets;
        float exitLevel;
        List<Branch> branches;
        /** No way out but through a lake that would spill over the cell's edge, or a cut deeper than a gorge. */
        boolean blocked;
        /** The water follows the lowest ground met so far, whatever it cuts through, and fills no lakes. */
        boolean plain;
        /** Diagnostics: why the tree is blocked. */
        String why = "";

        void route() {
            if (branches != null) return;
            int n = CL * CL;
            targets = new ArrayList<>();
            if (mode == EDGE) {
                targets.add(innerNode(exit));
                exitLevel = exit.level;
            } else if (mode == SEA) {
                for (int r = grid.lo; r <= grid.hi; r++)
                    for (int c = grid.lo; c <= grid.hi; c++) if (grid.at(r, c) < 0f) targets.add(r * CL + c);
                if (targets.isEmpty()) targets.add(argmin());
                exitLevel = -Float.MAX_VALUE;
            } else {
                targets.add(argmin());
                exitLevel = -Float.MAX_VALUE;   // a river ending in a basin only runs down
            }
            // the water leaves no lower than the crossing (unless this works out a gorge's level)
            float floor0 = mode == EDGE && !setExit ? exitLevel : -Float.MAX_VALUE;
            float[] cut = new float[n];
            Arrays.fill(cut, CUT_MAX);
            if (gorge) for (int t : targets) cut[t] = GORGE_MAX_CUT;
            for (int it = 0; it < 6; it++) {
                flood(cut, floor0);
                descend();
                placeBranches();
                if (plain) break;
                // lakes that would spill over the cell's edge, and entries the water would have to
                // rise above: cut the way out deeper so they sit lower
                List<float[]> caps = new ArrayList<>();
                boolean[] seen = new boolean[n];
                for (Branch b : branches) {
                    if (b.entry != null && fill[b.start] > b.entry.level + 0.01f) caps.add(new float[]{b.start, b.entry.level});
                    for (int v = b.start, guard = 0; v >= 0 && !seen[v] && guard++ < n; v = next[v]) {
                        seen[v] = true;
                        float z = grid.at(v / CL, v % CL), rim = grid.rim(v) - 0.5f;
                        if (fill[v] > z + LAKE_MIN_DEPTH && fill[v] > rim) caps.add(new float[]{v, rim});
                    }
                }
                boolean changed = false;
                for (float[] cp : caps) {
                    int v = (int) cp[0];
                    float cap = cp[1];
                    if (cap < floor0 - 0.01f) {
                        // it cannot sit lower than where the river leaves: a shallow pool stays a
                        // pool in the channel, a deep one has no way out
                        if (fill[v] - Math.min(cap, grid.at(v / CL, v % CL)) > POND_MAX) {
                            blocked = true;
                            why = String.format("%s pool %.0f>%.0f at r%d c%d", b2s(v == branches.get(0).start), fill[v], cap, v / CL, v % CL);
                        }
                        continue;
                    }
                    for (int u = v, guard = 0; u >= 0 && fill[u] > cap + 1e-3f && guard++ < n; u = par[u]) {
                        float need = grid.at(u / CL, u % CL) - cap;
                        if (need > cut[u]) {
                            if (need > OUTLET_MAX_CUT && !blocked) {
                                blocked = true;
                                why = String.format("cut %.0f at r%d c%d for cap %.0f from r%d c%d (z %.0f fill %.0f)", need, u / CL, u % CL, cap,
                                        v / CL, v % CL, grid.at(v / CL, v % CL), fill[v]);
                            }
                            cut[u] = need;
                            changed = true;
                        }
                    }
                }
                if (blocked || !changed) break;
                if (it == 5) {
                    blocked = true;
                    why = "iterations";
                }
            }
            if (!branches.isEmpty() && mode == EDGE && setExit) {
                // the level the water gets to at the exit, less the fall of the rapids through the gap
                exit.level = gorgeLevel(naturalLevel(), exit.ground);
                exitLevel = exit.level;
            }
        }

        /**
         * Fills the cell from its outlets: the lowest level the water at each node must rise to on
         * its way out, where it may cut {@code cut} into the ground on the way. Nodes filled to the
         * same level spread from the outlet outwards.
         */
        private void flood(float[] cut, float floor0) {
            int n = CL * CL;
            fill = new float[n];
            par = new int[n];
            Arrays.fill(fill, Float.MAX_VALUE);
            Arrays.fill(par, -1);
            boolean[] done = new boolean[n];
            PriorityQueue<long[]> pq = new PriorityQueue<>((x, y) -> x[0] != y[0] ? Long.compare(x[0], y[0]) : Long.compare(x[1], y[1]));
            long seq = 0;
            for (int t : targets) {
                fill[t] = Math.max(grid.at(t / CL, t % CL) - cut[t], floor0);
                pq.add(new long[]{sortable(fill[t]), seq++, t});
            }
            while (!pq.isEmpty()) {
                long[] e = pq.poll();
                int u = (int) e[2];
                if (done[u]) continue;
                done[u] = true;
                int ur = u / CL, uc = u % CL;
                for (int d = 0; d < 8; d++) {
                    int vr = ur + HydroNetwork.DI[d], vc = uc + HydroNetwork.DJ[d];
                    if (!grid.allowed(vr, vc)) continue;
                    int v = vr * CL + vc;
                    if (done[v]) continue;
                    float f = Math.max(grid.at(vr, vc) - cut[v], fill[u]);
                    if (f < fill[v]) {
                        fill[v] = f;
                        par[v] = u;
                        pq.add(new long[]{sortable(f), seq++, v});
                    }
                }
            }
        }

        /**
         * Cost of a water gap's step onto ground at {@code z}: the depth of the cut through ground
         * above the exit level, and far more for a hollow below it, where the water would stand
         * above the ground.
         */
        private float gapCost(float z, float len, float ref) {
            float lift = z >= ref ? (z - ref) / VALLEY_H : 40f * (ref - z) / VALLEY_H;
            return len * (1f + lift);
        }

        /** Cheapest valley-floor paths to the outlets along which the water never has to rise. */
        private void descend() {
            int n = CL * CL;
            dist = new float[n];
            plen = new float[n];
            next = new int[n];
            Arrays.fill(dist, Float.MAX_VALUE);
            Arrays.fill(next, -1);
            PriorityQueue<long[]> pq = new PriorityQueue<>((x, y) -> Long.compare(x[0], y[0]));
            for (int t : targets) {
                dist[t] = 0f;
                plen[t] = 0f;
                pq.add(new long[]{0L, t});
            }
            float ref = mode == EDGE && (!gorge || gap) ? exitLevel : grid.gMin;
            while (!pq.isEmpty()) {
                long[] e = pq.poll();
                int u = (int) e[1];
                if (sortable(dist[u]) != e[0]) continue;
                int ur = u / CL, uc = u % CL;
                for (int d = 0; d < 8; d++) {
                    int vr = ur + HydroNetwork.DI[d], vc = uc + HydroNetwork.DJ[d];
                    if (!grid.allowed(vr, vc)) continue;
                    int v = vr * CL + vc;
                    // water would flow uphill from v to u (a water gap's level follows its path instead)
                    if (!gap && fill[v] < fill[u] - 1e-3f) continue;
                    float len = (HydroNetwork.DI[d] != 0 && HydroNetwork.DJ[d] != 0) ? 1.4142f : 1f;
                    float z = grid.at(vr, vc);
                    float nd = dist[u] + (gap ? gapCost(z, len, ref) : grid.cost(vr, vc, gorge ? z : Math.max(z, fill[v]), len, ref));
                    if (nd < dist[v]) {
                        dist[v] = nd;
                        plen[v] = plen[u] + len;
                        next[v] = u;
                        pq.add(new long[]{sortable(nd), v});
                    }
                }
            }
        }

        /** Branch starts: entry corridors, or a spring for a river rising in this cell. */
        private void placeBranches() {
            branches = new ArrayList<>();
            for (Crossing c : entries) branches.add(new Branch(innerNode(c), c.q, c.level, c));
            if (sourceQ > 0f) {
                int s = spring(plen, exitLevel);
                branches.add(new Branch(s, 0.3f * sourceQ, grid.at(s / CL, s % CL), null));
            }
        }

        /**
         * How badly the way to the exit is barred: {@link #BLOCKED} where there is none, else the
         * deepest pool the water would stand in behind the exit sill (m).
         */
        float badness() {
            route();
            return blocked ? BLOCKED : pondDepth();
        }

        /** Deepest pool the water would stand in behind the exit sill (m); 0 for a river that only runs down. */
        float pondDepth() {
            route();
            return mode == EDGE && !branches.isEmpty() ? probePond(branches, next, exitLevel) : 0f;
        }

        /**
         * For a water gap: the deepest water standing above the ground on the way (m) and the
         * deepest cut through the ground (m), with the levels {@link #build} gives the water.
         */
        float[] gapFit() {
            route();
            float pond = 0f, cutDepth = 0f;
            if (blocked) return new float[]{Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
            for (Branch b : branches) {
                float cm = b.startLevel;
                int v = b.start, guard = 0;
                while (v >= 0 && guard++ < CL * CL) {
                    float z = grid.at(v / CL, v % CL);
                    cm = Math.min(cm, z);
                    float l = Math.max(cm, exitLevel);
                    pond = Math.max(pond, l - z);
                    cutDepth = Math.max(cutDepth, z - l);
                    v = next[v];
                }
            }
            return new float[]{pond, cutDepth};
        }

        /** The lowest level the water has fallen to by the time it gets to the exit. */
        float naturalLevel() {
            route();
            float natural = Float.MAX_VALUE;
            for (Branch b : branches) natural = Math.min(natural, reachedLevel(b, next));
            return natural;
        }

        /**
         * Builds the reaches and lakes of this tree; returns the deepest water above the ground on
         * its way (m), or infinity where it has no way out.
         */
        float build(List<Reach> outReaches, List<Lake> outLakes) {
            route();
            int n = CL * CL;
            if (branches.isEmpty()) return 0f;
            if (blocked) return Float.POSITIVE_INFINITY;
            if (streams && WorldTerrain.riverHierarchy() && grid.fine != null) addStreams();
            branches.sort((x, y) -> Float.compare(y.q, x.q));

            float sumIn = 0f, lref = 1f;
            float[] accum = new float[n];
            float[] lvl = new float[n];
            Arrays.fill(lvl, Float.MAX_VALUE);
            float pond = 0f;
            for (Branch b : branches) {
                b.path = trace(b.start, next);
                sumIn += b.q;
                lref = Math.max(lref, plen[b.start]);
                int pl = b.path.length;
                float[] lv = new float[pl];
                float cm = b.startLevel;
                for (int k = 0; k < pl; k++) {
                    int v = b.path[k];
                    accum[v] += b.q;
                    float z = grid.at(v / CL, v % CL);
                    cm = Math.min(cm, z);
                    lv[k] = plain ? Math.max(cm, exitLevel) : Math.max(cm, fill[v]);
                    pond = Math.max(pond, lv[k] - z);
                }
                if (mode == EDGE && gorge) rapids(b.path, lv, plen, exitLevel);
                for (int k = 0; k < pl; k++) lvl[b.path[k]] = Math.min(lvl[b.path[k]], lv[k]);
            }
            if (!plain) collectLakes(lvl, outLakes);
            float[] qn = new float[n];
            for (int v = 0; v < n; v++) {
                if (accum[v] <= 0f) continue;
                float w = Math.max(0f, Math.min(1f, 1f - plen[v] / lref));
                qn[v] = Math.max(0.25f * accum[v], accum[v] + (qOut - sumIn) * w);
            }

            // smoothed node positions along the tree
            float[] pr = new float[n], pc = new float[n];
            int[] up = new int[n];
            Arrays.fill(up, -1);
            boolean[] fixed = new boolean[n];
            for (Branch b : branches) {
                fixed[b.start] = true;
                for (int k = 0; k + 1 < b.path.length; k++) {
                    int v = b.path[k], d = b.path[k + 1];
                    if (up[d] < 0 || accum[v] > accum[up[d]]) up[d] = v;
                }
            }
            for (int t : targets) fixed[t] = true;
            for (int v = 0; v < n; v++) {
                pr[v] = v / CL + 0.5f;
                pc[v] = v % CL + 0.5f;
            }
            for (int it = 0; it < 3; it++) {
                float[] nr = pr.clone(), nc = pc.clone();
                for (int v = 0; v < n; v++) {
                    if (accum[v] <= 0f || fixed[v] || up[v] < 0 || next[v] < 0) continue;
                    nr[v] = 0.5f * pr[v] + 0.25f * (pr[up[v]] + pr[next[v]]);
                    nc[v] = 0.5f * pc[v] + 0.25f * (pc[up[v]] + pc[next[v]]);
                }
                pr = nr;
                pc = nc;
            }

            // polylines: the largest branch runs to the exit, the others to where they join
            boolean[] emitted = new boolean[n];
            int[] owner = new int[n];
            List<Poly> polys = new ArrayList<>();
            for (Branch b : branches) {
                int stop = b.path.length - 1;
                boolean joins = false;
                for (int k = 1; k < b.path.length; k++) {
                    if (emitted[b.path[k]]) {
                        stop = k;
                        joins = true;
                        break;
                    }
                }
                Poly p = new Poly();
                p.entryC = b.entry;
                if (b.entry != null) {
                    float[] cor = corridor(b.entry);
                    p.add(cor[0], cor[1], b.entry.level, b.entry.q, true);
                    p.add(cor[2], cor[3], b.entry.level, b.entry.q, true);
                }
                p.interiorStart = p.size();
                for (int k = 0; k <= stop; k++) {
                    int v = b.path[k];
                    // (terrain version 4) a tributary's mouth carries its own water, not the river's
                    // below the confluence, so it is no wider than the tributary
                    float qv = joins && k == stop && WorldTerrain.riverHierarchy() ? qn[b.path[stop - 1]] : qn[v];
                    p.add(pr[v], pc[v], lvl[v], qv, false);
                }
                p.interiorEnd = p.size() - 1;
                if (joins) {
                    p.joins = owner[b.path[stop]];
                } else if (mode == EDGE) {
                    p.exitC = exit;
                    float[] cor = corridor(exit);
                    p.add(cor[2], cor[3], exit.level, exit.q, true);
                    p.add(cor[0], cor[1], exit.level, exit.q, true);
                }
                for (int k = 0; k < stop; k++) {
                    emitted[b.path[k]] = true;
                    owner[b.path[k]] = polys.size();
                }
                if (!joins) {
                    emitted[b.path[stop]] = true;
                    owner[b.path[stop]] = polys.size();
                }
                polys.add(p);
            }

            if (grid.pending != null) {
                // version 4: laid on the ground once every tree of the cell has filled its lakes
                grid.pending.add(() -> emit(polys, outLakes, outReaches));
                return pond;
            }
            if (grid.fine != null) {
                layOnGround(polys, outLakes, outReaches);
            } else {
                for (Poly p : polys) p.smooth(2);
                for (Poly p : polys) p.meander();
                for (Poly p : polys) if (p.joins >= 0) p.snapTo(polys.get(p.joins));
                for (Poly p : polys) {
                    Reach r = p.toReach();
                    if (r != null) outReaches.add(r);
                }
            }
            if (mode == SINK && !playa()) {
                Reach lake = lake(targets.get(0), qOut);
                if (lake != null) outReaches.add(lake);
            }
            return pond;
        }

        /**
         * Terrain version 4: lays the polylines on the finished ground with every lake of the cell
         * known. A river ending in a closed basin ends in the water standing there if it meets
         * any, else in a small round lake.
         */
        void emit(List<Poly> polys, List<Lake> lakes, List<Reach> out) {
            layOnGround(polys, lakes, out);
            if (mode != SINK || playa()) return;
            int t = targets.get(0);
            float ti = (grid.ci * CL + t / CL + 0.5f) * LC, tj = (grid.cj * CL + t % CL + 0.5f) * LC;
            if (polys.get(0).endedInWater || grid.water().at(ti, tj, WATER_MIN_PIXELS) != 0) return;
            Reach lake = lake(t, qOut);
            if (lake != null) out.add(lake);
        }

        /**
         * Terrain version 3: lays the polylines on the finished ground (valley floors, levels a
         * little below the ground), smooths their bends and makes their reaches, with deltas.
         * Tributaries end on the stream they join once that stream's levels are settled. Since
         * terrain version 4 a tributary ends where it first reaches its river, and the river is
         * lowered there if it would stand above the tributary's mouth ({@link Poly#lowerFor}).
         */
        void layOnGround(List<Poly> polys, List<Lake> lakes, List<Reach> out) {
            for (Poly p : polys) p.bendIn();
            for (Poly p : polys) p.smooth(2);
            for (Poly p : polys) p.place();
            for (Poly p : polys) p.smooth(2);
            if (WorldTerrain.riverHierarchy()) {
                for (Poly p : polys) if (p.joins >= 0) p.endAtRiver(polys.get(p.joins));
            }
            for (Poly p : polys) p.groundLevels(lakes);
            if (WorldTerrain.riverHierarchy()) {
                // tributaries before the rivers they join (a river comes before its tributaries),
                // so a river lowered for its tributary lowers the river it joins in turn
                for (int i = polys.size() - 1; i >= 0; i--) {
                    Poly p = polys.get(i);
                    if (p.joins >= 0) polys.get(p.joins).lowerFor(p, lakes);
                }
            }
            for (Poly p : polys) {
                if (p.joins < 0) continue;
                p.snapTo(polys.get(p.joins));
                p.smooth(1);
            }
            for (Poly p : polys) p.owners = polys;
            for (Poly p : polys) p.toReaches(out);
        }

        /** A closed basin in dry country: the river dies away on a salt pan instead of ending in a lake. */
        boolean playa() {
            HydroNetwork.Cell c = hydro.cell(grid.ci, grid.cj);
            return c.is(HydroNetwork.ENDORHEIC) && HydroNetwork.pet(c.temperature()) / Math.max(1f, c.precipitation()) > 2f;
        }

        /**
         * The lakes along the rivers: every basin a river stands in more than
         * {@link #LAKE_MIN_DEPTH} deep, filled to its level. A basin reaching the cell's outermost
         * samples is left to the channel (a shallow pool the route could not lower).
         */
        void collectLakes(float[] lvl, List<Lake> out) {
            int n = CL * CL;
            boolean[] done = new boolean[n];
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            for (Branch b : branches) {
                for (int v : b.path) {
                    if (done[v]) continue;
                    float level = lvl[v];
                    if (level - grid.at(v / CL, v % CL) <= LAKE_MIN_DEPTH) continue;
                    boolean known = false;
                    for (Lake o : out) known |= o.ci == grid.ci && o.cj == grid.cj && o.has(v) && Math.abs(o.basinLevel - level) < 0.5f;
                    if (known) continue;
                    boolean[] mask = new boolean[n];
                    boolean open = false;
                    mask[v] = true;
                    queue.add(v);
                    while (!queue.isEmpty()) {
                        int u = queue.poll();
                        done[u] = true;
                        int ur = u / CL, uc = u % CL;
                        if (ur == 0 || uc == 0 || ur == CL - 1 || uc == CL - 1) open = true;
                        for (int d = 0; d < 8; d++) {
                            int wr = ur + HydroNetwork.DI[d], wc = uc + HydroNetwork.DJ[d];
                            if (wr < 0 || wc < 0 || wr >= CL || wc >= CL) continue;
                            int w = wr * CL + wc;
                            if (!mask[w] && grid.at(wr, wc) < level) {
                                mask[w] = true;
                                queue.add(w);
                            }
                        }
                    }
                    if (open) continue;
                    float lakeLevel = grid.fine != null ? onGround(mask, level) : level;
                    if (Float.isNaN(lakeLevel)) continue;
                    Lake lake = new Lake(grid.ci, grid.cj, lakeLevel, mask);
                    lake.basinLevel = level;
                    out.add(lake);
                }
            }
        }

        /**
         * Terrain version 3: the level a basin's lake can hold in the finished ground, no higher
         * than the lowest ground just outside its samples (so it never stands on a built rim), or
         * NaN where that leaves it shallower than {@link #LAKE_MIN_DEPTH}.
         */
        float onGround(boolean[] mask, float level) {
            float rim = Float.MAX_VALUE, bottom = Float.MAX_VALUE, around = 0.5f * LC;
            for (int u = 0; u < mask.length; u++) {
                if (!mask[u]) continue;
                int ur = u / CL, uc = u % CL;
                bottom = Math.min(bottom, fineAtSample(ur, uc, around));
                for (int d = 0; d < 8; d++) {
                    int wr = ur + HydroNetwork.DI[d], wc = uc + HydroNetwork.DJ[d];
                    if (wr < 0 || wc < 0 || wr >= CL || wc >= CL || mask[wr * CL + wc]) continue;
                    rim = Math.min(rim, fineAtSample(wr, wc, around));
                }
            }
            float lv = Math.min(level, rim);
            return lv - bottom > LAKE_MIN_DEPTH ? lv : Float.NaN;
        }

        /** Lowest finished ground within {@code radius} native pixels of sample (r, c)'s centre. */
        private float fineAtSample(int r, int c, float radius) {
            return grid.fine.minAround((grid.ci * CL + r + 0.5f) * LC, (grid.cj * CL + c + 0.5f) * LC, radius);
        }

        /** A small round lake where a river ends in a closed basin. */
        Reach lake(int node, float q) {
            float r = node / CL + 0.5f, c = node % CL + 0.5f;
            float edge = Math.min(Math.min(r, CL - r), Math.min(c, CL - c)) * SAMPLE_M;
            float radius = Math.min(Math.max(60f, 40f + 18f * (float) Math.sqrt(Math.max(q, 1f))), 400f);
            float bank = bankM(radius * 0.5f);
            radius = Math.min(radius, edge - bank - 20f);
            if (radius < 30f) return null;
            float level = grid.at(node / CL, node % CL);
            if (grid.fine != null) {
                level = Math.min(level, grid.fine.minAround((grid.ci * CL + r) * LC, (grid.cj * CL + c) * LC,
                        radius / RES) - incision(q));
            }
            float lim = edge - 10f;
            float oi = (grid.ci * CL + r) * LC, oj = (grid.cj * CL + c) * LC;
            return new Reach(new float[]{oi, oi + 0.01f}, new float[]{oj, oj}, new float[]{level, level},
                    new float[]{radius, radius}, new float[]{Math.max(3f, radius / 25f), Math.max(3f, radius / 25f)},
                    new float[]{bank, bank}, new float[]{lim, lim}, false);
        }

        /** The level a branch's water has fallen to when it gets to the exit: the lowest ground on its way. */
        float reachedLevel(Branch b, int[] next) {
            float cm = b.startLevel;
            int v = b.start, guard = 0;
            while (v >= 0 && guard++ < CL * CL) {
                cm = Math.min(cm, grid.at(v / CL, v % CL));
                v = next[v];
            }
            return cm;
        }

        /**
         * Spreads the fall to a gorge exit over the stretch where the river runs below the ground
         * (at least {@link #RAPIDS_MIN_SAMPLES} samples), instead of one step at the crossing.
         */
        void rapids(int[] path, float[] lv, float[] plen, float exitLevel) {
            int pl = path.length;
            if (pl < 2) return;
            int g0 = 0;
            for (int k = 0; k < pl; k++) if (grid.at(path[k] / CL, path[k] % CL) <= lv[k] + 1f) g0 = k;
            g0 = Math.min(g0, Math.max(0, pl - 1 - RAPIDS_MIN_SAMPLES));
            float top = lv[g0], len0 = plen[path[g0]];
            if (len0 <= 0f || top <= exitLevel) return;
            for (int k = g0 + 1; k < pl; k++) {
                float t = Math.max(0f, Math.min(1f, plen[path[k]] / len0));
                lv[k] = Math.min(lv[k], exitLevel + (top - exitLevel) * t);
            }
        }

        /** Deepest water the branches would stand in behind the exit sill. */
        float probePond(List<Branch> branches, int[] next, float exitLevel) {
            float pond = 0f;
            for (Branch b : branches) {
                float cm = b.startLevel;
                int v = b.start, guard = 0;
                while (v >= 0 && guard++ < CL * CL) {
                    cm = Math.min(cm, grid.at(v / CL, v % CL));
                    pond = Math.max(pond, exitLevel - cm);
                    v = next[v];
                }
            }
            return pond;
        }

        int argmin() {
            float best = Float.MAX_VALUE;
            int bi = (CL / 2) * CL + CL / 2;
            for (int r = grid.lo; r <= grid.hi; r++)
                for (int c = grid.lo; c <= grid.hi; c++)
                    if (grid.at(r, c) < best) {
                        best = grid.at(r, c);
                        bi = r * CL + c;
                    }
            return bi;
        }

        /** Where a river rising in the cell starts: a valley floor about half a cell above the exit. */
        int spring(float[] plen, float exitLevel) {
            if (headwater) {
                int hv = valleyHead(plen, exitLevel);
                if (hv >= 0) return hv;
            }
            float best = Float.MAX_VALUE;
            int bi = -1;
            float far = -1f;
            int farI = argmin();
            float floor = mode == EDGE && !setExit ? exitLevel + 2f : -Float.MAX_VALUE;
            for (int r = grid.lo; r <= grid.hi; r++)
                for (int c = grid.lo; c <= grid.hi; c++) {
                    int v = r * CL + c;
                    float l = plen[v];
                    if (l > far && grid.at(r, c) >= floor) {
                        far = l;
                        farI = v;
                    }
                    if (l < springRange[0] || l > springRange[1] || grid.at(r, c) < floor) continue;
                    float s = grid.at(r, c) + 6f * hash01(grid.ci * CL + r, grid.cj * CL + c, 11);
                    if (s < best) {
                        best = s;
                        bi = v;
                    }
                }
            return bi >= 0 ? bi : farI;
        }

        /**
         * Where a river rising in the cell starts: the head of the longest valley draining to the
         * exit, a hollow (lower than the ground around it) from which the way down never climbs
         * more than a few metres over a saddle. Real streams begin in such valley heads below the
         * crests, and grow as the slopes around feed them.
         */
        int valleyHead(float[] plen, float exitLevel) {
            float floor = mode == EDGE && !setExit ? exitLevel + 2f : -Float.MAX_VALUE;
            float bestS = -Float.MAX_VALUE;
            int bi = -1;
            for (int r = grid.lo; r <= grid.hi; r++)
                for (int c = grid.lo; c <= grid.hi; c++) {
                    int v = r * CL + c;
                    float l = plen[v], e = grid.at(r, c);
                    if (l < 0.3f * CL || e < floor || next[v] < 0) continue;
                    float around = 0f;
                    for (int d = 0; d < 8; d++) around += grid.at(r + HydroNetwork.DI[d], c + HydroNetwork.DJ[d]);
                    if (around / 8f - e < 1.5f) continue;   // on a slope or a crest, not in a hollow
                    float s = l + 3f * hash01(grid.ci * CL + r, grid.cj * CL + c, 13);
                    if (s <= bestS) continue;
                    // the way down must not climb over a saddle
                    float cm = e, rise = 0f;
                    int u = next[v], guard = 0;
                    while (u >= 0 && guard++ < CL * CL) {
                        float eu = grid.at(u / CL, u % CL);
                        if (eu > cm) rise = Math.max(rise, eu - cm);
                        else cm = eu;
                        u = next[u];
                    }
                    if (rise > 12f) continue;
                    bestS = s;
                    bi = v;
                }
            return bi;
        }

        /**
         * Terrain version 4: small streams rising in the side valleys of the cell and running
         * down into its river (or straight to the sea), so a river gathers streams along its way
         * as real ones do, beside the rivers coming in over the cell's edges. One to three, by how
         * much water the cell's own ground sheds; each starts in a hollow at least about 1.5 km
         * up its valley, keeps away from the river and from the others, and runs down the way the
         * water goes without standing in a pool. Their water is part of what the cell sheds, so
         * the river leaves with the same discharge.
         */
        private void addStreams() {
            float qMax = 0f, qIn = 0f;
            for (Branch b : branches) {
                qMax = Math.max(qMax, b.q);
                qIn += b.q;
            }
            float local = qOut - qIn;
            if (local < 0.6f || qMax <= 0f) return;
            int want = local > 6f ? 3 : local > 2f ? 2 : 1;
            float qs = Math.min(0.25f * qMax, Math.max(0.4f, 0.3f * local / want));
            int n = CL * CL;
            // distance (samples, chessboard) from the river's course
            int[] dist = new int[n];
            Arrays.fill(dist, Integer.MAX_VALUE);
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            for (Branch b : branches) {
                for (int v : trace(b.start, next)) {
                    if (dist[v] != 0) {
                        dist[v] = 0;
                        queue.add(v);
                    }
                }
            }
            boolean[] onRiver = new boolean[n];
            for (int v = 0; v < n; v++) onRiver[v] = dist[v] == 0;
            while (!queue.isEmpty()) {
                int v = queue.poll(), r = v / CL, c = v % CL;
                for (int d = 0; d < 8; d++) {
                    int rr = r + HydroNetwork.DI[d], cc = c + HydroNetwork.DJ[d];
                    if (rr < 0 || cc < 0 || rr >= CL || cc >= CL) continue;
                    int u = rr * CL + cc;
                    if (dist[u] > dist[v] + 1) {
                        dist[u] = dist[v] + 1;
                        queue.add(u);
                    }
                }
            }
            // candidate heads: hollows well up their valleys, away from the river
            List<int[]> cands = new ArrayList<>();
            int lo = Math.max(grid.lo, 3), hi = Math.min(grid.hi, CL - 4);
            for (int r = lo; r <= hi; r++) {
                for (int c = lo; c <= hi; c++) {
                    int v = r * CL + c;
                    float e = grid.at(r, c);
                    if (dist[v] < 5 || next[v] < 0 || e <= 0f || fill[v] > e + 0.5f) continue;
                    float around = 0f;
                    for (int d = 0; d < 8; d++) around += grid.at(r + 2 * HydroNetwork.DI[d], c + 2 * HydroNetwork.DJ[d]);
                    float hollow = around / 8f - e;
                    if (hollow < 1f) continue;
                    float score = hollow + 0.6f * dist[v] + 4f * hash01(grid.ci * CL + r, grid.cj * CL + c, 17);
                    cands.add(new int[]{v, Math.round(score * 100f)});
                }
            }
            cands.sort((x, y) -> y[1] != x[1] ? Integer.compare(y[1], x[1]) : Integer.compare(x[0], y[0]));
            List<Integer> chosen = new ArrayList<>();
            boolean[] taken = new boolean[n];
            for (int[] cand : cands) {
                if (chosen.size() >= want) break;
                int v = cand[0];
                boolean near = false;
                for (int o : chosen) {
                    if (Math.max(Math.abs(o / CL - v / CL), Math.abs(o % CL - v % CL)) < 7) near = true;
                }
                if (near) continue;
                // the way down: no pools, no climb over a saddle, at least six samples before it
                // meets the river or another stream (which it then joins)
                int[] path = trace(v, next);
                int len = 0;
                boolean ok = true;
                float cm = grid.at(v / CL, v % CL);
                for (int u : path) {
                    if (onRiver[u] || taken[u]) break;
                    float eu = grid.at(u / CL, u % CL);
                    if (fill[u] > eu + 1f || eu > cm + 6f) {
                        ok = false;
                        break;
                    }
                    cm = Math.min(cm, eu);
                    len++;
                }
                if (!ok || len < 6) continue;
                for (int k = 0; k < len; k++) taken[path[k]] = true;
                chosen.add(v);
                branches.add(new Branch(v, qs, grid.at(v / CL, v % CL), null));
            }
        }

        int[] trace(int start, int[] next) {
            int[] buf = new int[CL * CL];
            int n = 0, v = start;
            while (v >= 0 && n < buf.length) {
                buf[n++] = v;
                v = next[v];
            }
            return Arrays.copyOf(buf, n);
        }

        /** A polyline in local sample coordinates, with level and discharge per vertex. */
        final class Poly {
            float[] r = new float[64], c = new float[64], lv = new float[64], q = new float[64];
            boolean[] fix = new boolean[64];
            int n;
            int interiorStart, interiorEnd;
            int joins = -1;
            /** The crossing it comes in by (its first vertex lies on the cell's edge), or null. */
            Crossing entryC;
            /** The crossing it leaves by (its last vertex lies on the cell's edge), or null. */
            Crossing exitC;

            int size() {
                return n;
            }

            void add(float rr, float cc, float l, float qq, boolean f) {
                if (n == r.length) {
                    r = Arrays.copyOf(r, n * 2);
                    c = Arrays.copyOf(c, n * 2);
                    lv = Arrays.copyOf(lv, n * 2);
                    q = Arrays.copyOf(q, n * 2);
                    fix = Arrays.copyOf(fix, n * 2);
                }
                r[n] = rr;
                c[n] = cc;
                lv[n] = l;
                q[n] = qq;
                fix[n] = f;
                n++;
            }

            /**
             * Terrain version 3: makes the course leave (and reach) each crossing's straight
             * corridor along it. The interior's first stretch, about {@link #BEND_IN} samples, is
             * replaced by a curve that starts in the corridor's direction and bends towards the
             * course beyond, so there is no sharp corner where the corridor ends; the smoothing
             * then rounds where the curve meets the course.
             */
            void bendIn() {
                int a = interiorStart, b = interiorEnd;
                if (b - a < 3) return;
                if (exitC != null && b + 2 < n && fix[b + 1] && fix[b + 2]) bend(b, -1, b + 1, b + 2, a);
                if (entryC != null && a >= 2 && fix[a - 1] && fix[a - 2]) bend(interiorStart, 1, interiorStart - 1, interiorStart - 2, interiorEnd);
            }

            /**
             * Replaces the vertices after v (walking by step, +1 or -1) up to about BEND_IN samples
             * along by a quadratic curve from v, leaving it in the direction from vertex far to
             * near (the corridor, near being its inner end, v at it or on its line further in),
             * to the vertex there. Stops short of vertex limit (the interior's other end).
             */
            private void bend(int v, int step, int near, int far, int limit) {
                float dr = r[near] - r[far], dc = c[near] - c[far];
                float len = (float) Math.hypot(dr, dc);
                if (len < 1e-6f) return;
                dr /= len;
                dc /= len;
                // v lies at the corridor's end or on its line further in (the interior keeps a margin from the edge)
                float vr = r[v] - r[near], vc = c[v] - c[near];
                if (Math.abs(vr * dc - vc * dr) > 0.3f || vr * dr + vc * dc < -0.3f) return;
                float total = 0f;
                for (int k = Math.min(v, limit); k < Math.max(v, limit); k++) total += (float) Math.hypot(r[k + 1] - r[k], c[k + 1] - c[k]);
                float want = Math.min(BEND_IN, 0.4f * total);
                int k = v;
                float along = 0f;
                while (along < want && k + step != limit) {
                    along += (float) Math.hypot(r[k + step] - r[k], c[k + step] - c[k]);
                    k += step;
                }
                if (Math.abs(k - v) < 2) return;
                float er = r[k] - r[v], ec = c[k] - c[v];
                float chord = (float) Math.hypot(er, ec);
                if (chord < 1e-3f || (er * dr + ec * dc) / chord < -0.2f) return;   // the course turns back
                float l = 0.5f * chord;
                float cr = r[v] + dr * l, cc = c[v] + dc * l;
                int m = Math.abs(k - v);
                for (int j = 1; j < m; j++) {
                    int idx = v + j * step;
                    float t = j / (float) m, u = 1f - t;
                    r[idx] = u * u * r[v] + 2f * u * t * cr + t * t * r[k];
                    c[idx] = u * u * c[v] + 2f * u * t * cc + t * t * c[k];
                }
            }

            /** Rounds of corner cutting on the interior, keeping its end points and the corridors. */
            void smooth(int rounds) {
                for (int it = 0; it < rounds; it++) {
                    int a = interiorStart, b = interiorEnd;
                    if (b - a < 2) return;
                    Poly o = new Poly();
                    for (int k = 0; k < a; k++) o.add(r[k], c[k], lv[k], q[k], fix[k]);
                    o.interiorStart = o.size();
                    o.add(r[a], c[a], lv[a], q[a], fix[a]);
                    for (int k = a; k < b; k++) {
                        o.add(0.75f * r[k] + 0.25f * r[k + 1], 0.75f * c[k] + 0.25f * c[k + 1],
                                0.75f * lv[k] + 0.25f * lv[k + 1], 0.75f * q[k] + 0.25f * q[k + 1], false);
                        o.add(0.25f * r[k] + 0.75f * r[k + 1], 0.25f * c[k] + 0.75f * c[k + 1],
                                0.25f * lv[k] + 0.75f * lv[k + 1], 0.25f * q[k] + 0.75f * q[k + 1], false);
                    }
                    o.add(r[b], c[b], lv[b], q[b], fix[b]);
                    o.interiorEnd = o.size() - 1;
                    for (int k = b + 1; k < n; k++) o.add(r[k], c[k], lv[k], q[k], fix[k]);
                    copyFrom(o);
                }
            }

            private void copyFrom(Poly o) {
                r = o.r;
                c = o.c;
                lv = o.lv;
                q = o.q;
                fix = o.fix;
                n = o.n;
                interiorStart = o.interiorStart;
                interiorEnd = o.interiorEnd;
            }

            /**
             * Bends the interior side to side: amplitude about a channel width (at least 80 m, as
             * small streams wander across their valley floor too), wavelength about twelve widths
             * (as meanders scale with their river), less on steep ground, and never closer to the
             * cell's edges than the river's banks reach.
             */
            void meander() {
                int a = interiorStart, b = interiorEnd;
                if (b - a < 3) return;
                float qmax = 0f;
                for (int k = a; k <= b; k++) qmax = Math.max(qmax, q[k]);
                float widthM = HydroNetwork.width(qmax);
                float lambda = Math.max(300f, Math.min(4000f, 12f * widthM)) / SAMPLE_M;   // samples
                float[] s = new float[n];
                for (int k = 1; k < n; k++) s[k] = s[k - 1] + (float) Math.hypot(r[k] - r[k - 1], c[k] - c[k - 1]);
                float[] nr = r.clone(), nc = c.clone();
                float taper = 200f / SAMPLE_M;
                for (int k = a + 1; k < b; k++) {
                    float dr = r[k + 1] - r[k - 1], dc = c[k + 1] - c[k - 1];
                    float len = (float) Math.hypot(dr, dc);
                    if (len < 1e-6f) continue;
                    float ds = Math.max(1e-3f, s[k + 1] - s[k - 1]) * SAMPLE_M;
                    float slope = Math.abs(lv[k - 1] - lv[k + 1]) / ds;
                    float flat = Math.max(0.1f, Math.min(1f, 1f - slope / 0.008f));
                    float amp = Math.min(350f, Math.max(80f, 1.2f * widthM + 40f)) * flat / SAMPLE_M;
                    // stay clear of the cell edges by the river's reach
                    float hw = halfWidthM(q[k]);
                    float reach = (hw + bankM(hw)) / SAMPLE_M;
                    float edge = Math.min(Math.min(r[k], CL - r[k]), Math.min(c[k], CL - c[k]));
                    amp = Math.min(amp, Math.max(0f, edge - reach - 30f / SAMPLE_M));
                    float ends = Math.min(s[k] - s[a], s[b] - s[k]) / taper;
                    amp *= smoothstep(Math.max(0f, Math.min(1f, ends)));
                    float gi = (grid.ci * CL + r[k]) / lambda, gj = (grid.cj * CL + c[k]) / lambda;
                    float off = amp * meander.GetNoise(gi, gj);
                    nr[k] = r[k] + off * (-dc / len);
                    nc[k] = c[k] + off * (dr / len);
                }
                r = nr;
                c = nc;
            }

            /** Ends a tributary on the stream it joins. */
            void snapTo(Poly o) {
                float er = r[n - 1], ec = c[n - 1];
                float best = Float.MAX_VALUE, br = er, bc = ec, bl = lv[n - 1];
                for (int k = 0; k + 1 < o.n; k++) {
                    float ar = o.r[k], ac = o.c[k], dr = o.r[k + 1] - ar, dc = o.c[k + 1] - ac;
                    float l2 = dr * dr + dc * dc;
                    float t = l2 > 0 ? Math.max(0f, Math.min(1f, ((er - ar) * dr + (ec - ac) * dc) / l2)) : 0f;
                    float pr2 = ar + t * dr, pc2 = ac + t * dc;
                    float d = (pr2 - er) * (pr2 - er) + (pc2 - ec) * (pc2 - ec);
                    if (d < best) {
                        best = d;
                        br = pr2;
                        bc = pc2;
                        bl = o.lv[k] + t * (o.lv[k + 1] - o.lv[k]);
                    }
                }
                r[n - 1] = br;
                c[n - 1] = bc;
                lv[n - 1] = Math.min(lv[n - 1], bl);
                for (int k = n - 2; k >= 0 && lv[k] < lv[k + 1]; k--) lv[k] = lv[k + 1];
            }

            /**
             * Terrain version 4: ends a tributary where it first reaches the river it joins as both
             * now lie on the ground ({@link #place} moves each on its own): where its course first
             * crosses the river's centre line, or first comes within the river's half width of it.
             * The router's meeting point may by then lie across the river, and the course on to it
             * would cross the river and run into the far bank before turning back to it.
             * {@link #snapTo} then ends it on the river's centre line.
             */
            void endAtRiver(Poly o) {
                for (int k = interiorStart + 1; k < n; k++) {
                    float ar = r[k - 1], ac = c[k - 1], er = r[k] - ar, ec = c[k] - ac;
                    float cross = Float.MAX_VALUE, near = Float.MAX_VALUE, nearQ = 0f;
                    for (int m = 0; m + 1 < o.n; m++) {
                        float or = o.r[m], oc = o.c[m], dr = o.r[m + 1] - or, dc = o.c[m + 1] - oc;
                        // where this segment crosses the river's segment m, as a fraction along this one
                        float den = er * dc - ec * dr;
                        if (Math.abs(den) > 1e-9f) {
                            float u = ((or - ar) * dc - (oc - ac) * dr) / den;
                            float v = ((or - ar) * ec - (oc - ac) * er) / den;
                            if (u > 0f && u <= 1f && v >= 0f && v <= 1f) cross = Math.min(cross, u);
                        }
                        // vertex k's distance (samples) from the river's centre line, and its water there
                        float l2 = dr * dr + dc * dc;
                        float t = l2 > 0f ? Math.max(0f, Math.min(1f, ((r[k] - or) * dr + (c[k] - oc) * dc) / l2)) : 0f;
                        float pr = or + t * dr - r[k], pc = oc + t * dc - c[k];
                        float d = pr * pr + pc * pc;
                        if (d < near) {
                            near = d;
                            nearQ = o.q[m] + t * (o.q[m + 1] - o.q[m]);
                        }
                    }
                    if (cross <= 1f) {
                        // end where it crosses
                        r[k] = ar + cross * er;
                        c[k] = ac + cross * ec;
                        lv[k] = lv[k - 1] + cross * (lv[k] - lv[k - 1]);
                        q[k] = q[k - 1] + cross * (q[k] - q[k - 1]);
                    } else if ((float) Math.sqrt(near) * SAMPLE_M >= halfWidthM(nearQ)) {
                        continue;
                    }
                    n = k + 1;
                    interiorEnd = Math.min(interiorEnd, k);
                    return;
                }
            }

            /**
             * Terrain version 4: lowers this river where tributary t ends on it to no higher than
             * t's level there, so no tributary meets its river below the river's surface (a wall
             * of water at its mouth). {@link #endAtRiver} ends t where it first reaches the river,
             * which may be above a steep stretch or a fall that the router's meeting point lay
             * below. The river is lowered from a little above t's mouth (t's half width and 15 m)
             * on down to where it falls to that level anyway, so its fall moves up to the
             * confluence. It is never lowered below a lake on its way or below the crossing it
             * leaves the cell by (which the cell beside works out alike); there t may still meet it
             * below its surface.
             */
            void lowerFor(Poly t, List<Lake> lakes) {
                float er = t.r[t.n - 1], ec = t.c[t.n - 1], level = t.lv[t.n - 1];
                float[] along = new float[n];
                for (int k = 1; k < n; k++) along[k] = along[k - 1] + (float) Math.hypot(r[k] - r[k - 1], c[k] - c[k - 1]);
                // where t ends on this river: the nearest point of its centre line (samples along it)
                float best = Float.MAX_VALUE, at = 0f;
                for (int k = 0; k + 1 < n; k++) {
                    float ar = r[k], ac = c[k], dr = r[k + 1] - ar, dc = c[k + 1] - ac;
                    float l2 = dr * dr + dc * dc;
                    float u = l2 > 0f ? Math.max(0f, Math.min(1f, ((er - ar) * dr + (ec - ac) * dc) / l2)) : 0f;
                    float pr = ar + u * dr - er, pc = ac + u * dc - ec;
                    float d = pr * pr + pc * pc;
                    if (d < best) {
                        best = d;
                        at = along[k] + u * (along[k + 1] - along[k]);
                    }
                }
                // from the last vertex at or above the mouth's upstream edge, so the river beside
                // all of the mouth stands no higher than t
                float above = at - (halfWidthM(t.q[t.n - 1]) + 15f) / SAMPLE_M;
                int from = interiorStart;
                while (from + 1 < n && along[from + 1] <= above) from++;
                // not below a lake on its way nor the crossing it leaves by
                float low = level;
                for (int k = from; k < n && lv[k] > low; k++) {
                    if (fix[k]) {
                        low = lv[k];
                        break;
                    }
                    float ii = ni(k), jj = nj(k);
                    for (Lake lk : lakes) if (lk.level > low && lk.covers(ii, jj)) low = lk.level;
                }
                for (int k = from; k < n; k++) lv[k] = Math.min(lv[k], low);
            }

            // ---------------- terrain version 3: on the finished ground ----------------

            /** Native row of vertex k. */
            float ni(int k) {
                return (grid.ci * CL + r[k]) * LC;
            }

            /** Native column of vertex k. */
            float nj(int k) {
                return (grid.cj * CL + c[k]) * LC;
            }

            /** Lowest finished ground under the channel at vertex k (m). */
            float groundUnder(int k) {
                float hw = halfWidthM(q[k]);
                return grid.fine.minAround(ni(k), nj(k), Math.max(0.5f, 0.8f * hw / RES));
            }

            /** Room (samples) between vertex k and the cell's edges beyond what the river's channel and banks need. */
            float room(int k) {
                float hw = halfWidthM(q[k]);
                float reach = (hw + bankM(hw)) / SAMPLE_M;
                float edge = Math.min(Math.min(r[k], CL - r[k]), Math.min(c[k], CL - c[k]));
                return Math.max(0f, edge - reach - 30f / SAMPLE_M);
            }

            /**
             * Lays the interior on the valley floor of the finished ground: each vertex moves across
             * the river's way to the lowest ground within reach (moving costs 1.5 m of height per
             * 100 m, so the course keeps its line unless the floor is clearly lower), and the moves
             * are smoothed along the course so the river swings rather than steps. Where the floor
             * is flat the river meanders across it: about a channel width each way (at least 80 m),
             * at a wavelength of about fourteen widths, never sharper than a bend 0.15 wavelengths
             * deep. It never comes closer to the cell's edges than its banks reach.
             */
            void place() {
                FineGround fg = grid.fine;
                int a = interiorStart, b = interiorEnd;
                if (b - a < 3) return;
                float[] s = new float[n];
                for (int k = 1; k < n; k++) s[k] = s[k - 1] + (float) Math.hypot(r[k] - r[k - 1], c[k] - c[k - 1]);
                float qmax = 0f;
                for (int k = a; k <= b; k++) qmax = Math.max(qmax, q[k]);
                float widthM = HydroNetwork.width(qmax);
                float lambda = Math.max(600f, Math.min(4000f, 14f * widthM)) / SAMPLE_M;   // samples
                float amp = Math.min(Math.min(350f, Math.max(80f, 1.2f * widthM + 40f)) / SAMPLE_M, 0.15f * lambda);
                float[] off = new float[n], flat = new float[n], nr = new float[n], nc = new float[n], room = new float[n];
                float step = 15f / SAMPLE_M;
                for (int k = a + 1; k < b; k++) {
                    float dr = r[k + 1] - r[k - 1], dc = c[k + 1] - c[k - 1];
                    float len = (float) Math.hypot(dr, dc);
                    if (len < 1e-6f) continue;
                    nr[k] = -dc / len;
                    nc[k] = dr / len;
                    float hw = halfWidthM(q[k]);
                    room[k] = room(k);
                    float lim = Math.min(room[k], Math.min(300f, 3f * hw + 90f) / SAMPLE_M);
                    int steps = (int) Math.ceil(lim / step);
                    float foot = Math.max(0.5f, 0.8f * hw / RES);
                    float best = Float.MAX_VALUE, lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
                    for (int t = -steps; t <= steps; t++) {
                        float o = steps > 0 ? lim * t / steps : 0f;
                        float z = fg.minAround((grid.ci * CL + r[k] + o * nr[k]) * LC, (grid.cj * CL + c[k] + o * nc[k]) * LC, foot);
                        lo = Math.min(lo, z);
                        hi = Math.max(hi, z);
                        float cost = z + 0.015f * Math.abs(o) * SAMPLE_M;
                        if (cost < best) {
                            best = cost;
                            off[k] = o;
                        }
                    }
                    flat[k] = Math.max(0f, Math.min(1f, 1f - (hi - lo) / 6f));
                }
                for (int it = 0; it < 3; it++) {
                    float[] o2 = off.clone();
                    for (int k = a + 2; k < b - 1; k++) o2[k] = 0.25f * off[k - 1] + 0.5f * off[k] + 0.25f * off[k + 1];
                    off = o2;
                }
                float taper = 200f / SAMPLE_M;
                for (int k = a + 1; k < b; k++) {
                    float ends = Math.min(s[k] - s[a], s[b] - s[k]) / taper;
                    float w = smoothstep(Math.max(0f, Math.min(1f, ends)));
                    float gi = (grid.ci * CL + r[k]) / lambda, gj = (grid.cj * CL + c[k]) / lambda;
                    float o = off[k] + flat[k] * amp * meander.GetNoise(gi, gj);
                    o = Math.max(-room[k], Math.min(room[k], o)) * w;
                    r[k] += o * nr[k];
                    c[k] += o * nc[k];
                }
            }

            /**
             * Water levels on the finished ground: {@link #incision} below the lowest ground under the
             * channel, never rising downstream, never below a lake the river flows through nor the
             * level where it leaves the cell. On a cell's edge the level is the crossing's, worked
             * out alike by the cell beyond.
             */
            void groundLevels(List<Lake> lakes) {
                boolean in = entryC != null && fix[0], out = exitC != null && fix[n - 1];
                float cin = in ? crossingLevel(entryC.level, 0) : 0f;
                float cout = out ? crossingLevel(exitC.level, n - 1) : 0f;
                float[] floor = new float[n];
                for (int k = 0; k < n; k++) {
                    float f = out ? cout : -Float.MAX_VALUE;
                    float ii = ni(k), jj = nj(k);
                    for (Lake lk : lakes) if (lk.level > f && lk.covers(ii, jj)) f = lk.level;
                    floor[k] = f;
                }
                for (int k = n - 2; k >= 0; k--) floor[k] = Math.max(floor[k], floor[k + 1]);
                float prev = Float.MAX_VALUE;
                for (int k = 0; k < n; k++) {
                    float level;
                    if (k == 0 && in) level = cin;
                    else if (k == n - 1 && out) level = cout;
                    else level = Math.max(Math.min(prev, Math.min(lv[k], groundUnder(k) - incision(q[k]))), floor[k]);
                    lv[k] = level;
                    prev = level;
                }
            }

            /**
             * A crossing's level at its vertex k on the cell's edge: from the valley floor of the
             * finished ground around it (the crossing is placed on the low-frequency ground, which
             * may put it on the valley's side), never above its low-frequency level.
             */
            float crossingLevel(float lowfreq, int k) {
                float floorM = grid.fine.minAround(ni(k), nj(k), CROSSING_FLOOR_M / RES);
                float g = Math.min(groundUnder(k), floorM) - incision(q[k]);
                return Math.max(lowfreq - CROSSING_DROP_MAX, Math.min(lowfreq, g));
            }

            /**
             * Terrain version 3: the reach of this polyline into {@code out}. A river reaching the
             * sea runs on to where the finished ground drops below it; a large one there builds a
             * delta (see {@link #delta}), a smaller one widens into an estuary.
             */
            void toReaches(List<Reach> out) {
                FineGround fg = grid.fine;
                if (mode == SEA && joins < 0 && exitC == null) reachSea();
                if (WorldTerrain.riverHierarchy()) {
                    toReachesV4(out);
                    return;
                }
                int end = -1;
                for (int k = 0; k < n; k++) {
                    if (fg.at(ni(k), nj(k)) < 0f) {
                        end = k;
                        break;
                    }
                }
                boolean mouth = end >= 0;
                if (!mouth) end = n - 1;
                if (end < 1) return;
                if (mouth && q[end] >= DELTA_MIN_Q && hash01(Math.round(grid.ci * CL + r[end]), Math.round(grid.cj * CL + c[end]), 11) < 0.7f) {
                    delta(end, out);
                    return;
                }
                Reach rc = reachOf(end + 1, mouth, mouth, -1);
                if (rc != null) out.add(rc);
            }

            /**
             * Terrain version 4: where the course meets the open sea it ends there, with a delta or
             * an estuary; a patch of low ground below sea level on its way (a marsh, a lagoon, a
             * dip in the finished ground) does not end it, so a river is never cut off to resume
             * further on. A course ends in the sea only if it stays in the sea from there on, and
             * a tributary only where it joins its river at or beyond that river's mouth.
             */
            void toReachesV4(List<Reach> out) {
                mouthAt = -1;
                if (splitAtWater(out)) return;
                // the first vertex from which the course stays below sea level to its end
                int low = n;
                while (low > 0 && grid.fine.at(ni(low - 1), nj(low - 1)) < 0f) low--;
                if (low < n) {
                    // where the open sea begins, if the course gets there; else the low ground
                    int open = n;
                    while (open > low && openSea(open - 1)) open--;
                    // (a course leaving over the cell's edge goes on in the next cell: only the open
                    // sea ends it here, not low ground by the crossing)
                    int end = open < n ? open : exitC != null ? -1 : low;
                    if (joins >= 0 && !joinsInSea(owners.get(joins))) end = -1;
                    mouthAt = end;
                }
                int end = mouthAt;
                if (end == 0) return;   // all of it in the sea
                if (end < 0) {
                    // a river ending in a lake or on a salt pan sometimes spreads into an inland
                    // delta, braided threads fanning out over its last kilometres (rare)
                    if (mode == SINK && joins < 0 && n > 2 && q[n - 1] >= 15f
                            && hash01(Math.round(grid.ci * CL + r[n - 1]), Math.round(grid.cj * CL + c[n - 1]), 19) < 0.35f) {
                        inlandFan = 1f;
                    }
                    Reach rc = reachOf(n, false, false, -1);
                    if (rc != null) {
                        rc.junction = joins >= 0;
                        out.add(rc);
                    }
                    return;
                }
                if (q[end] >= DELTA_MIN_Q && joins < 0
                        && hash01(Math.round(grid.ci * CL + r[end]), Math.round(grid.cj * CL + c[end]), 11) < 0.7f) {
                    delta(end, out);
                    return;
                }
                Reach rc = reachOf(end + 1, true, true, -1);
                if (rc != null) out.add(rc);
            }

            /** Vertex where this course meets the sea (terrain version 4), or -1 if it does not. */
            int mouthAt = -1;
            /** How strongly the course spreads into an inland delta at its end, 0 to 1 (terrain version 4). */
            float inlandFan;
            /** The polylines of this tree, in order, to find the river a tributary joins. */
            List<Poly> owners = List.of();
            /** Whether the course ended where it ran into standing water (terrain version 4). */
            boolean endedInWater;
            /** What was cut out of the course where it ran into standing water (terrain version 4), or null. */
            WaterCut cut;

            /**
             * Terrain version 4: a river meeting standing water (a lake, or ground below sea level,
             * which the sea fills) runs into it where it first comes within
             * {@link #SHORE_CONTACT_M} of its channel's edge, and out of it where it last does,
             * instead of along the shore or through the water; a course ending in the water ends
             * where it first meets it, and so does a tributary meeting water its river runs into
             * (a lake has one outlet) or that would join its river there.
             * A river passing close for a short way, never into the water, goes on as before, and
             * so does one reaching the open sea by a coast, whose mouth (delta or estuary) is made
             * as before. The stretches into the water are emitted here as reaches ending in it;
             * this polyline keeps what follows the last outlet.
             *
             * @return whether nothing of the course is left to emit
             */
            boolean splitAtWater(List<Reach> out) {
                if (n < 2) return false;
                Water w = grid.water();
                if (joins >= 0) followIntoWater(owners.get(joins));
                int[] body = new int[n];
                float[] wi = new float[n], wj = new float[n];
                boolean[] wet = new boolean[n];
                boolean any = false;
                for (int k = 0; k < n; k++) {
                    // (the open sea by a coast is left to the river's mouth, delta or estuary, as before)
                    if (contact(w, k, body, wi, wj, wet) && grid.coast && grid.openSea(body[k])) body[k] = 0;
                    any |= body[k] != 0;
                }
                if (!any) return false;
                WaterCut wc = new WaterCut(n, r, c, lv, body, wi, wj, wet);
                int s = 0, from = 0;
                float[] lead = null;                  // where the piece leaves the water it starts in
                float leftLevel = Float.MAX_VALUE;    // that water's level
                while (true) {
                    int f = -1;
                    for (int k = from; k < n && f < 0; k++) if (body[k] != 0) f = k;
                    if (f < 0) break;
                    int b = body[f], l = f;
                    for (int k = n - 1; k > f && l == f; k--) if (body[k] == b) l = k;
                    // a course leaving over the cell's edge ends in the water only where its crossing
                    // stands in it (the cell beyond sees the same); else it comes out again and keeps
                    // the straight stretch to the crossing, which the cell beyond continues. A
                    // tributary ends in water its river runs into, which leaves by that river.
                    boolean ends = (l == n - 1 && (exitC == null || wet[n - 1]))
                            || (joins >= 0 && owners.get(joins).cut != null && owners.get(joins).cut.meets(b));
                    int corridor = exitC != null ? interiorEnd + 1 : n;
                    if (!ends && f >= corridor) {
                        for (int k = f; k < n; k++) if (body[k] == b) body[k] = 0;
                        continue;
                    }
                    if (!ends && l > corridor) {
                        int l2 = f;
                        for (int k = corridor; k > f && l2 == f; k--) if (body[k] == b) l2 = k;
                        l = l2;
                    }
                    if (!ends) {
                        // only passing close for a short way, never into the water: it goes on
                        boolean into = false;
                        float span = 0f;
                        for (int k = f; k <= l; k++) {
                            into |= body[k] == b && wet[k];
                            if (k > f) span += (float) Math.hypot(r[k] - r[k - 1], c[k] - c[k - 1]) * SAMPLE_M;
                        }
                        if (!into && span < 4f * (halfWidthM(q[f]) + SHORE_CONTACT_M)) {
                            for (int k = f; k <= l; k++) if (body[k] == b) body[k] = 0;
                            continue;
                        }
                    }
                    // into the water at f, ending in it
                    float lb = w.level[b - 1];
                    Poly head = piece(s, f, lead, leftLevel, wet[f] ? null : new float[]{wi[f], wj[f]}, lb);
                    Reach rc = head.reachOf(head.n, lb <= 0f, false, -1);
                    if (rc != null) out.add(rc);
                    if (ends) {
                        wc.endBody = b;
                        wc.endFrom = f;
                        cut = wc;
                        endedInWater = true;
                        return true;
                    }
                    // and out again where it last meets it
                    wc.drops.add(new int[]{f, l, b});
                    s = l;
                    lead = wet[l] ? null : new float[]{wi[l], wj[l]};
                    leftLevel = lb;
                    from = l + 1;
                }
                if (wc.drops.isEmpty()) return false;
                cut = wc;
                Poly rest = piece(s, n - 1, lead, leftLevel, null, -Float.MAX_VALUE);
                rest.interiorStart = lead != null || s > interiorStart ? 0 : interiorStart - s;
                rest.interiorEnd = Math.max(rest.interiorStart, Math.min(rest.n - 1, interiorEnd - s + (lead != null ? 1 : 0)));
                copyFrom(rest);
                entryC = null;
                return false;
            }

            /**
             * The vertices a..b as a polyline of their own, after a vertex {@code lead} (native
             * position) where it leaves water standing at {@code leftLevel}, and before one
             * {@code post} where it runs into water standing at {@code intoLevel} (either may be
             * null): its water no higher than the first and no lower than the second, except on a
             * crossing's corridor.
             */
            private Poly piece(int a, int b, float[] lead, float leftLevel, float[] post, float intoLevel) {
                Poly p = new Poly();
                if (lead != null) p.add(lead[0] / LC - grid.ci * CL, lead[1] / LC - grid.cj * CL, leftLevel, q[a], false);
                for (int k = a; k <= b; k++) {
                    float l = fix[k] ? lv[k] : Math.max(Math.min(lv[k], leftLevel), intoLevel);
                    p.add(r[k], c[k], l, q[k], fix[k]);
                }
                if (post != null) p.add(post[0] / LC - grid.ci * CL, post[1] / LC - grid.cj * CL, intoLevel, q[b], false);
                p.interiorStart = 0;
                p.interiorEnd = p.n - 1;
                return p;
            }

            /**
             * The body of standing water large enough to run into that comes nearest vertex k,
             * within {@link #SHORE_CONTACT_M} of its channel's edge, and stands no more than
             * {@link #SHORE_RISE_M} below the river's water there (a river passing higher up beside
             * it runs on), into {@code body[k]} (0 for none); where the river runs into it into
             * {@code (wi[k], wj[k])} (native pixel centre): the nearest point where the water is as
             * deep as the river and, in a lake, {@link #SHORE_SHALLOWS_M}, so that its channel
             * crosses the shallows at the shore, else the deepest point within reach; and whether
             * the vertex already stands there into {@code wet[k]}.
             */
            private boolean contact(Water w, int k, int[] body, float[] wi, float[] wj, boolean[] wet) {
                FineGround fg = w.fg;
                float i = ni(k), j = nj(k), hw = halfWidthM(q[k]);
                float rad = (hw + SHORE_CONTACT_M) / RES, big = 1.5f * hw / RES;
                // (a pond smaller than the river is just part of its way)
                int minSize = Math.max(WATER_MIN_PIXELS, Math.round((float) Math.PI * big * big));
                int bb = nearestWater(w, i, j, rad, minSize, 0, Float.MAX_VALUE, lv[k] - SHORE_RISE_M, k, wi, wj);
                body[k] = bb;
                if (bb == 0) return false;
                float level = w.level[bb - 1];
                float deep = level > 0f ? level - Math.max(HydroNetwork.depth(q[k]), SHORE_SHALLOWS_M) : 0f;
                float reach = rad + (2f * hw + 240f) / RES;
                if (nearestWater(w, i, j, reach, minSize, bb, deep, -Float.MAX_VALUE, k, wi, wj) == 0) {
                    // none so deep: the deepest within reach
                    int y0 = Math.max(0, (int) Math.floor(i - reach) - fg.i0), y1 = Math.min(fg.n - 1, (int) Math.floor(i + reach) - fg.i0);
                    int x0 = Math.max(0, (int) Math.floor(j - reach) - fg.j0), x1 = Math.min(fg.n - 1, (int) Math.floor(j + reach) - fg.j0);
                    deep = Float.MAX_VALUE;
                    for (int y = y0; y <= y1; y++) {
                        for (int x = x0; x <= x1; x++) {
                            int p = y * fg.n + x;
                            float dy = fg.i0 + y + 0.5f - i, dx = fg.j0 + x + 0.5f - j;
                            if (w.body[p] != bb || fg.g[p] >= deep || dy * dy + dx * dx > reach * reach) continue;
                            deep = fg.g[p];
                            wi[k] = fg.i0 + y + 0.5f;
                            wj[k] = fg.j0 + x + 0.5f;
                        }
                    }
                }
                int y = (int) Math.floor(i) - fg.i0, x = (int) Math.floor(j) - fg.j0;
                wet[k] = w.at(i, j, minSize) == bb && fg.g[y * fg.n + x] <= deep;
                return true;
            }

            /**
             * The body (of at least {@code minSize} pixels, its water standing at least at
             * {@code lowest}; only {@code only} unless 0) whose pixel centre lies nearest native
             * (i, j) within {@code rad} pixels, among pixels whose ground is at most {@code below};
             * that centre into {@code (wi[k], wj[k])}. 0 if none.
             */
            private int nearestWater(Water w, float i, float j, float rad, int minSize, int only, float below, float lowest,
                                     int k, float[] wi, float[] wj) {
                FineGround fg = w.fg;
                int y0 = Math.max(0, (int) Math.floor(i - rad) - fg.i0), y1 = Math.min(fg.n - 1, (int) Math.floor(i + rad) - fg.i0);
                int x0 = Math.max(0, (int) Math.floor(j - rad) - fg.j0), x1 = Math.min(fg.n - 1, (int) Math.floor(j + rad) - fg.j0);
                float best = rad * rad;
                int bb = 0;
                for (int y = y0; y <= y1; y++) {
                    for (int x = x0; x <= x1; x++) {
                        int p = y * fg.n + x, b = w.body[p];
                        if (b == 0 || w.size[b - 1] < minSize || only != 0 && b != only || fg.g[p] > below || w.level[b - 1] < lowest) continue;
                        float dy = fg.i0 + y + 0.5f - i, dx = fg.j0 + x + 0.5f - j, d2 = dy * dy + dx * dx;
                        if (d2 < best) {
                            best = d2;
                            bb = b;
                            wi[k] = fg.i0 + y + 0.5f;
                            wj[k] = fg.j0 + x + 0.5f;
                        }
                    }
                }
                return bb;
            }

            /**
             * Terrain version 4: a tributary ending on a stretch of its river that was cut out
             * where the river runs through standing water goes on along that river's way into the
             * water, rather than ending where the river no longer is. A tributary joining a river
             * that ended in the water below where that river's way last meets it (on the lower
             * course left out after the river ended) goes on along that lower course to its end
             * instead, where the river joined its own river.
             */
            private void followIntoWater(Poly o) {
                WaterCut oc = o.cut;
                if (oc == null) return;
                float er = r[n - 1], ec = c[n - 1], best = Float.MAX_VALUE;
                int seg = 0;
                for (int k = 0; k + 1 < oc.n; k++) {
                    float ar = oc.r[k], ac = oc.c[k], dr = oc.r[k + 1] - ar, dc = oc.c[k + 1] - ac;
                    float l2 = dr * dr + dc * dc;
                    float t = l2 > 0 ? Math.max(0f, Math.min(1f, ((er - ar) * dr + (ec - ac) * dc) / l2)) : 0f;
                    float d = (float) Math.hypot(ar + t * dr - er, ac + t * dc - ec);
                    if (d < best) {
                        best = d;
                        seg = k;
                    }
                }
                int b = 0;
                for (int[] d : oc.drops) if (seg >= d[0] && seg < d[1]) b = d[2];
                if (b == 0 && oc.endBody != 0 && seg >= oc.endFrom) b = oc.endBody;
                if (b == 0) return;
                int m = seg + 1;
                while (m < oc.n - 1 && oc.body[m] != b) m++;
                // (joining below the last vertex meeting the water, the scan runs on to the river's
                // end, which does not meet it: no point into the water was found there to run on to)
                boolean meets = oc.body[m] == b;
                float l = lv[n - 1], qq = q[n - 1];
                for (int k = seg + 1; k <= m; k++) {
                    l = Math.min(l, oc.lv[k]);
                    add(oc.r[k], oc.c[k], l, qq, false);
                }
                if (meets && !oc.wet[m]) add(oc.wi[m] / LC - grid.ci * CL, oc.wj[m] / LC - grid.cj * CL, l, qq, false);
                interiorEnd = n - 1;
            }

            /** Whether the open sea lies at vertex k: below sea level here and all around (150 m). */
            boolean openSea(int k) {
                FineGround fg = grid.fine;
                float i = ni(k), j = nj(k);
                return fg.at(i, j) < 0f && (grid.ground(r[k], c[k]) < 0f || fg.maxAround(i, j, 150f / RES) < 0f);
            }

            /** Whether this tributary's end lies on its river at or beyond that river's mouth. */
            boolean joinsInSea(Poly owner) {
                if (owner.mouthAt < 0) return false;
                float er = r[n - 1], ec = c[n - 1];
                for (int k = Math.max(0, owner.mouthAt - 1); k < owner.n; k++) {
                    if (Math.hypot(owner.r[k] - er, owner.c[k] - ec) < 1.5f) return true;
                }
                return false;
            }

            /**
             * Runs a river to the sea on its way's last bearing, where the low-frequency coast
             * it was routed to still lies on land in the finished ground; at most 1.5 km.
             */
            void reachSea() {
                FineGround fg = grid.fine;
                boolean v4 = WorldTerrain.riverHierarchy();
                if (n < 2 || (v4 ? openSea(n - 1) : fg.at(ni(n - 1), nj(n - 1)) < 0f)) return;
                float dr = r[n - 1] - r[Math.max(0, n - 4)], dc = c[n - 1] - c[Math.max(0, n - 4)];
                float len = (float) Math.hypot(dr, dc);
                if (len < 1e-6f) return;
                dr /= len;
                dc /= len;
                float step = 30f / SAMPLE_M, l0 = lv[n - 1], qq = q[n - 1];
                for (int t = 1; t <= 50; t++) {
                    float rr = r[n - 1] + dr * step, cc = c[n - 1] + dc * step;
                    add(rr, cc, Math.max(0f, l0 * (1f - t / 50f)), qq, false);
                    if (room(n - 1) <= 0f) {
                        n--;
                        return;
                    }
                    interiorEnd = n - 1;
                    if (v4 ? openSea(n - 1) : fg.at(ni(n - 1), nj(n - 1)) < 0f) return;
                }
            }

            /**
             * A delta: the river splits where it nears the sea into two or three distributaries
             * that fan out across the plain to their own mouths, and every mouth runs on into the
             * sea between low banks of its own sediment (a lobe), as the Mississippi's do. The
             * river keeps half its water; each distributary takes a quarter or less.
             */
            void delta(int end, List<Reach> out) {
                FineGround fg = grid.fine;
                float[] s = new float[n];
                for (int k = 1; k < n; k++) s[k] = s[k - 1] + (float) Math.hypot(r[k] - r[k - 1], c[k] - c[k - 1]) * SAMPLE_M;
                float widthM = HydroNetwork.width(q[end]);
                float apexDist = Math.max(1200f, Math.min(5000f, 18f * widthM));
                int ka = end;
                while (ka > interiorStart + 1 && s[end] - s[ka] < apexDist && !fix[ka - 1]) ka--;
                // the river past the apex keeps half its water
                float qMain = q[end];
                for (int k = ka; k < n; k++) {
                    float u = Math.max(0f, Math.min(1f, (s[k] - s[ka]) / 200f));
                    q[k] *= 1f - 0.5f * smoothstep(u);
                }
                lobe(end, 1f);
                Reach main = reachOf(n, true, false, end + 1);
                if (main != null) out.add(main);
                if (ka >= end - 1) return;
                // the bearing at the apex
                int k0 = Math.max(0, ka - 2), k1 = Math.min(end, ka + 2);
                float br = r[k1] - r[k0], bc = c[k1] - c[k0];
                float bl = (float) Math.hypot(br, bc);
                if (bl < 1e-6f) return;
                br /= bl;
                bc /= bl;
                int arms = hash01(Math.round(grid.ci * CL + r[ka]), Math.round(grid.cj * CL + c[ka]), 12) < 0.4f ? 1 : 2;
                for (int side = -1; side <= 1; side += 2) {
                    if (arms == 1 && side != (hash01(ka, end, 13) < 0.5f ? -1 : 1)) continue;
                    float ang = side * (float) Math.toRadians(26f + 16f * hash01(Math.round(r[ka] * 7), Math.round(c[ka] * 7), 14 + side));
                    float dr = br * (float) Math.cos(ang) - bc * (float) Math.sin(ang);
                    float dc = br * (float) Math.sin(ang) + bc * (float) Math.cos(ang);
                    Poly d = new Poly();
                    d.add(r[ka], c[ka], lv[ka], 0.25f * qMain, false);
                    float rr = r[ka], cc = c[ka], step = 30f / SAMPLE_M;
                    boolean sea = false;
                    for (int t = 0; t < (int) (3f * apexDist / 30f) && !sea; t++) {
                        // bend gradually down the slope of the plain
                        float gi = fg.at((grid.ci * CL + rr + 0.1f) * LC, (grid.cj * CL + cc) * LC)
                                - fg.at((grid.ci * CL + rr - 0.1f) * LC, (grid.cj * CL + cc) * LC);
                        float gj = fg.at((grid.ci * CL + rr) * LC, (grid.cj * CL + cc + 0.1f) * LC)
                                - fg.at((grid.ci * CL + rr) * LC, (grid.cj * CL + cc - 0.1f) * LC);
                        float gl = (float) Math.hypot(gi, gj);
                        if (gl > 1e-4f) {
                            dr = 0.88f * dr - 0.12f * gi / gl;
                            dc = 0.88f * dc - 0.12f * gj / gl;
                            float dl = (float) Math.hypot(dr, dc);
                            dr /= dl;
                            dc /= dl;
                        }
                        rr += dr * step;
                        cc += dc * step;
                        d.add(rr, cc, 0f, 0.25f * qMain, false);
                        if (d.room(d.n - 1) <= 0f || fg.at(d.ni(d.n - 1), d.nj(d.n - 1)) > lv[ka] + 2f) {
                            d = null;
                            break;
                        }
                        sea = WorldTerrain.riverHierarchy() ? d.openSea(d.n - 1) : fg.at(d.ni(d.n - 1), d.nj(d.n - 1)) < 0f;
                    }
                    if (d == null || !sea || d.n < 4) continue;
                    // its water falls evenly from the apex to the sea
                    int dm = d.n;
                    for (int k = 0; k < dm; k++) d.lv[k] = lv[ka] * (1f - k / (float) (dm - 1));
                    d.interiorStart = 0;
                    d.interiorEnd = dm - 1;
                    d.smooth(2);
                    int dEnd = d.n - 1;
                    d.lobe(dEnd, 0.6f);
                    Reach rc = d.reachOf(d.n, true, false, dEnd + 1);
                    if (rc != null) out.add(rc);
                }
            }

            /**
             * Runs the river on into the sea from its mouth at vertex {@code end} (dropping what
             * follows): straight on, wandering a little, about five widths times {@code size}
             * (250 m to 1.5 km), while the sea is shallow and the cell has room. Its water there is
             * the sea; the carver raises its banks into a lobe of land.
             */
            void lobe(int end, float size) {
                FineGround fg = grid.fine;
                n = end + 1;
                interiorEnd = Math.min(interiorEnd, n - 1);
                if (n < 2) return;
                float dr = r[end] - r[Math.max(0, end - 4)], dc = c[end] - c[Math.max(0, end - 4)];
                float len = (float) Math.hypot(dr, dc);
                if (len < 1e-6f) return;
                dr /= len;
                dc /= len;
                float widthM = HydroNetwork.width(q[end]);
                float length = size * Math.max(250f, Math.min(1500f, 5f * widthM));
                float step = 30f / SAMPLE_M;
                int steps = (int) (length / 30f);
                for (int t = 1; t <= steps; t++) {
                    float wob = 0.35f * meander.GetNoise((grid.ci * CL + r[n - 1]) * 3f, (grid.cj * CL + c[n - 1]) * 3f);
                    float wr = dr - wob * dc, wc = dc + wob * dr;
                    float wl = (float) Math.hypot(wr, wc);
                    add(r[n - 1] + wr / wl * step, c[n - 1] + wc / wl * step, 0f, q[end] * (1f - 0.4f * t / steps), false);
                    if (room(n - 1) <= 0f || fg.at(ni(n - 1), nj(n - 1)) < -25f) {
                        n--;
                        return;
                    }
                }
            }

            /**
             * The reach of vertices 0..m-1 with terrain version 3's hydraulic geometry, arc length,
             * curvature, braiding and room for bed detail.
             *
             * @param mouth   whether it ends in the sea (levels kept at or above sea level)
             * @param estuary whether the channel funnels out over its last kilometres
             * @param lobe    first vertex out in the sea (a delta lobe), or -1
             */
            Reach reachOf(int m, boolean mouth, boolean estuary, int lobe) {
                if (m < 2) return null;
                float[] oi = new float[m], oj = new float[m], ol = new float[m], hw = new float[m], dp = new float[m],
                        bk = new float[m], lim = new float[m], along = new float[m], curv = new float[m], braid = new float[m],
                        detail = new float[m];
                for (int k = 1; k < m; k++) along[k] = along[k - 1] + (float) Math.hypot(r[k] - r[k - 1], c[k] - c[k - 1]) * SAMPLE_M;
                // room for detail: none at the cell's edge, full 300 m in from it
                float lastFix = -Float.MAX_VALUE;
                for (int k = 0; k < m; k++) {
                    if (fix[k]) lastFix = along[k];
                    detail[k] = along[k] - lastFix;
                }
                lastFix = Float.MAX_VALUE;
                for (int k = m - 1; k >= 0; k--) {
                    if (fix[k]) lastFix = along[k];
                    detail[k] = smoothstep(Math.max(0f, Math.min(1f, Math.min(detail[k], lastFix - along[k]) / 300f)));
                }
                // curvature, smoothed over a few vertices
                float[] raw = new float[m];
                for (int k = 1; k + 1 < m; k++) {
                    float ai = r[k] - r[k - 1], aj = c[k] - c[k - 1], bi = r[k + 1] - r[k], bj = c[k + 1] - c[k];
                    float la = (float) Math.hypot(ai, aj), lb = (float) Math.hypot(bi, bj);
                    if (la < 1e-6f || lb < 1e-6f) continue;
                    float turn = (ai * bj - aj * bi) / (la * lb);
                    raw[k] = turn / (0.5f * (la + lb) * SAMPLE_M);
                }
                for (int k = 0; k < m; k++) {
                    float sum = 0f, wsum = 0f;
                    for (int d = -2; d <= 2; d++) {
                        int kk = k + d;
                        if (kk < 0 || kk >= m) continue;
                        float w = 3f - Math.abs(d);
                        sum += w * raw[kk];
                        wsum += w;
                    }
                    curv[k] = sum / wsum * detail[k];
                }
                boolean v4 = WorldTerrain.riverHierarchy();
                for (int k = 0; k < m; k++) {
                    oi[k] = ni(k);
                    oj[k] = nj(k);
                    // since terrain version 4 no river stands below the sea (over low ground on
                    // its way it is at sea level)
                    ol[k] = mouth || v4 ? Math.max(0f, lv[k]) : lv[k];
                    if (lobe >= 0 && k >= lobe) ol[k] = 0f;
                }
                // the levels before the fall to the sea, to judge how steep the river runs
                float[] olRun = ol.clone();
                if (v4 && mouth) {
                    // the water comes down smoothly to the sea over the last few widths, so the
                    // river meets the shore at sea level and needs no bank to hold it there
                    float endAlong = along[lobe >= 0 ? Math.min(lobe, m - 1) : m - 1];
                    for (int k = 0; k < m; k++) {
                        float span = Math.max(200f, 8f * halfWidthM(q[k]));
                        float u = (endAlong - along[k]) / span;
                        // (not on a crossing's corridor, which the cell beside carves at the crossing's level)
                        if (u < 1f) ol[k] = Math.min(ol[k], ol[k] - ol[k] * (1f - smoothstep(Math.max(0f, u))) * detail[k]);
                    }
                }
                for (int k = 0; k < m; k++) {
                    float h = halfWidthM(q[k]);
                    float d = HydroNetwork.depth(q[k]);
                    if (estuary) {
                        float e = Math.max(1000f, 8f * 2f * h);
                        float u = Math.max(0f, 1f - (along[m - 1] - along[k]) / e);
                        h *= 1f + 2f * u * u;
                    }
                    // braided where the river is steep for its size (Leopold and Wolman), in stretches
                    int k0 = k, k1 = k;
                    while (k0 > 0 && along[k] - along[k0] < 250f) k0--;
                    while (k1 < m - 1 && along[k1] - along[k] < 250f) k1++;
                    float slope = along[k1] > along[k0] ? Math.max(0f, olRun[k0] - olRun[k1]) / (along[k1] - along[k0]) : 0f;
                    float critical = 0.0125f * (float) Math.pow(Math.max(q[k], 1f), -0.44);
                    float zone = smoothstep(Math.max(0f, Math.min(1f,
                            (valueNoise(Math.round((grid.ci * CL + r[k]) / 4f), Math.round((grid.cj * CL + c[k]) / 4f)) + 0.1f) / 0.5f)));
                    float bd = smoothstep(Math.max(0f, Math.min(1f, (slope / critical - 1.5f) / 2.5f)))
                            * smoothstep(Math.max(0f, Math.min(1f, (q[k] - 15f) / 30f)))
                            * (1f - smoothstep(Math.max(0f, Math.min(1f, (slope - 0.02f) / 0.02f))))
                            * zone * detail[k];
                    if (lobe >= 0 && k >= lobe) bd = 0f;
                    if (inlandFan > 0f) {
                        float fan = Math.max(800f, 25f * halfWidthM(q[k]));
                        float u = 1f - (along[m - 1] - along[k]) / fan;
                        if (u > 0f) bd = Math.max(bd, inlandFan * smoothstep(Math.min(1f, u)) * detail[k]);
                    }
                    if (v4 && joins >= 0) {
                        // (terrain version 4) a tributary runs into its river in one channel: no
                        // braids over its last 250 m, where its fall takes in the step down to the
                        // river's level, fading in over the 250 m above
                        bd *= smoothstep(Math.max(0f, Math.min(1f, (along[m - 1] - along[k] - 250f) / 250f)));
                    }
                    braid[k] = bd;
                    h *= 1f + 1.5f * bd;
                    d *= 1f - 0.5f * bd;
                    if (lobe >= 0 && k >= lobe) {
                        float t = (k - lobe + 1f) / Math.max(1f, m - lobe);
                        h *= 1f - 0.4f * t;
                    }
                    hw[k] = h;
                    dp[k] = d;
                    bk[k] = bankM(h);
                    float edge = Math.min(Math.min(r[k], CL - r[k]), Math.min(c[k], CL - c[k])) * SAMPLE_M;
                    lim[k] = fix[k] ? (band(q[k]) - 0.5f) * SAMPLE_M - 20f : Math.max(0f, edge - 10f);
                }
                return new Reach(oi, oj, ol, hw, dp, bk, lim, mouth, along, curv, braid, detail);
            }

            Reach toReach() {
                // ends where it reaches the sea
                int end = n - 1;
                boolean mouth = false;
                for (int k = 0; k < n; k++) {
                    if (grid.ground(r[k], c[k]) < 0f) {
                        end = k;
                        mouth = true;
                        break;
                    }
                }
                if (end < 1) return null;
                int m = end + 1;
                float[] oi = new float[m], oj = new float[m], ol = new float[m], hw = new float[m], dp = new float[m],
                        bk = new float[m], lim = new float[m];
                float[] s = new float[m];
                for (int k = 1; k < m; k++) s[k] = s[k - 1] + (float) Math.hypot(r[k] - r[k - 1], c[k] - c[k - 1]) * SAMPLE_M;
                for (int k = 0; k < m; k++) {
                    oi[k] = (grid.ci * CL + r[k]) * LC;
                    oj[k] = (grid.cj * CL + c[k]) * LC;
                    ol[k] = mouth ? Math.max(0f, lv[k]) : lv[k];
                    float h = halfWidthM(q[k]);
                    if (mouth) {
                        // estuary: the channel funnels out over its last kilometres
                        float e = Math.max(1000f, 8f * 2f * h);
                        float u = Math.max(0f, 1f - (s[m - 1] - s[k]) / e);
                        h *= 1f + 2f * u * u;
                    }
                    hw[k] = h;
                    dp[k] = HydroNetwork.depth(q[k]);
                    bk[k] = bankM(h);
                    float edge = Math.min(Math.min(r[k], CL - r[k]), Math.min(c[k], CL - c[k])) * SAMPLE_M;
                    if (fix[k]) {
                        // corridor: the same on both sides of the crossing
                        lim[k] = (band(q[k]) - 0.5f) * SAMPLE_M - 20f;
                    } else {
                        lim[k] = Math.max(0f, edge - 10f);
                    }
                }
                return new Reach(oi, oj, ol, hw, dp, bk, lim, mouth);
            }
        }
    }

    /**
     * Terrain version 4: where a course runs into standing water, for the tributaries that join
     * it: its vertices (local sample coordinates) and levels as laid on the ground, the water each
     * vertex meets (see {@code Poly.splitAtWater}), the stretches cut out between running into a
     * body of water and out of it again ({from, to, body}), and the body it ends in.
     */
    private static final class WaterCut {
        final int n;
        final float[] r, c, lv, wi, wj;
        final int[] body;
        final boolean[] wet;
        final List<int[]> drops = new ArrayList<>();
        int endBody, endFrom = -1;

        WaterCut(int n, float[] r, float[] c, float[] lv, int[] body, float[] wi, float[] wj, boolean[] wet) {
            this.n = n;
            this.r = Arrays.copyOf(r, n);
            this.c = Arrays.copyOf(c, n);
            this.lv = Arrays.copyOf(lv, n);
            this.body = body;
            this.wi = wi;
            this.wj = wj;
            this.wet = wet;
        }

        /** Whether the course runs into body b of the cell's water. */
        boolean meets(int b) {
            if (endBody == b) return true;
            for (int[] d : drops) if (d[2] == b) return true;
            return false;
        }
    }

    private static final class Branch {
        final int start;
        final float q;
        final float startLevel;
        final Crossing entry;
        int[] path;

        Branch(int start, float q, float startLevel, Crossing entry) {
            this.start = start;
            this.q = q;
            this.startLevel = startLevel;
            this.entry = entry;
        }
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    private static String b2s(boolean entry) {
        return entry ? "entry" : "lake";
    }

    static float smoothstep(float x) {
        return x * x * (3f - 2f * x);
    }

    public static float smoothstepPublic(float x) {
        return smoothstep(x);
    }

    private static long sortable(float f) {
        int bits = Float.floatToIntBits(f);
        bits ^= (bits >> 31) & 0x7fffffff;
        return bits;
    }

    /** Smooth value noise in [-1, 1] over global sample coordinates, about four samples across. */
    private float valueNoise(int i, int j) {
        float x = i / 4f, y = j / 4f;
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = smoothstep(x - x0), fy = smoothstep(y - y0);
        float a = hash01(x0, y0, 3), b = hash01(x0 + 1, y0, 3), c = hash01(x0, y0 + 1, 3), d = hash01(x0 + 1, y0 + 1, 3);
        return (a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy) * 2f - 1f;
    }

    private float hash01(int a, int b, int salt) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L) ^ 0x7A3F1L;
        h = (h ^ (h >>> 30)) * 0xbf58476d1ce4e5b9L;
        h = (h ^ (h >>> 27)) * 0x94d049bb133111ebL;
        h ^= h >>> 31;
        return (h >>> 40) / (float) (1L << 24);
    }
}

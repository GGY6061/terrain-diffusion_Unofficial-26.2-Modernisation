package com.github.xandergos.terraindiffusionmc.hydro;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;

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
 * The level at a crossing is the ground there. Inside a cell the level follows the lowest
 * ground met so far and never drops below the level where the river leaves the cell: where the
 * valley floor dips below that sill, the river stands in a pool behind it.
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
 * <p>Coordinates are native pixels: {@code i} along Z (rows), {@code j} along X (columns).
 */
public final class RiverRouter {
    /** Supplies low-frequency elevation (m) for latent rows li0..li1 and columns lj0..lj1, row-major. */
    public interface Lowfreq {
        float[] get(int li0, int lj0, int li1, int lj1);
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
    /** Samples before the crossing over which the rapids of a gorge fall at the least. */
    static final int RAPIDS_MIN_SAMPLES = 3;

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
        /** Bounds of the vertices widened by their reach limit, native pixels. */
        public final float minI, minJ, maxI, maxJ;

        Reach(float[] i, float[] j, float[] level, float[] halfWidth, float[] depth, float[] bank, float[] reachLimit,
              boolean mouth) {
            this.n = i.length;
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

    /** The rivers of one coarse cell. */
    public static final class CellRivers {
        public final int ci, cj;
        public final List<Reach> reaches;
        /** Pools behind sills where the river leaves the cell higher than it entered (diagnostics). */
        public final float pondRise;
        /** Diagnostics: the crossings and trees of the cell. */
        public final StringBuilder notes = new StringBuilder();
        /** Where the cell's rivers leave it. */
        final ExitInfo info;
        /** Gorges cut through low ridges, and rivers turned from where the network sent them (diagnostics). */
        public int gorges, turns;

        CellRivers(int ci, int cj, List<Reach> reaches, float pondRise, ExitInfo info) {
            this.ci = ci;
            this.cj = cj;
            this.reaches = reaches;
            this.pondRise = pondRise;
            this.info = info;
        }

        public boolean isEmpty() {
            return reaches.isEmpty();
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

    public RiverRouter(HydroNetwork hydro, Lowfreq lowfreq, long seed) {
        this.hydro = hydro;
        this.lowfreq = lowfreq;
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
        if (!n.isRiver() || n.dir() < 0) return false;
        // follow n's river down until it is lower than x (it can then never reach x)
        HydroNetwork.Cell c = n;
        for (int step = 0; step < 256; step++) {
            if (c.ci() == x.ci() && c.cj() == x.cj()) return false;
            if (c.dir() < 0 || c.is(HydroNetwork.SEA) || c.level() < x.level() - 0.01f) return true;
            c = hydro.cell(c.receiverI(), c.receiverJ());
        }
        return false;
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
        for (int k = 0; k < 4; k++) mayTurnIn[k] = clean[k] && canTurn(at(h, SIDE_DI[k], SIDE_DJ[k]), self);

        boolean any = false;
        for (int k = 0; k < 4; k++) any |= in[k] != null || out[k] != null || (fin && mayTurnIn[k]);
        boolean source = self.isRiver() && !self.is(HydroNetwork.SEA);
        if (!any && !source) return new CellRivers(ci, cj, List.of(), 0f, NO_EXITS);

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
            if (!anyIn && !anyOut) return new CellRivers(ci, cj, List.of(), 0f, NO_EXITS);
        }

        int ownExit = -1;   // side, or -1 for none
        boolean ownSea = self.is(HydroNetwork.SEA);
        if (!ownSea && self.isRiver() && self.dir() >= 0) {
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
        }

        float[] g = ring(ci, cj);
        for (int side = 0; side < 4; side++) placeCrossings(ci, cj, g, side, in[side], out[side]);
        Grid grid = new Grid(g, interiorMargin(qMax), ci, cj);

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

        StringBuilder notes = new StringBuilder();
        List<Reach> reaches = new ArrayList<>();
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
            if (finalExit >= 0 && ex == null) continue;   // defensive: an exit without a step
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
            } else if (mode == Tree.EDGE && tree.pondDepth() > POND_MAX) {
                // a ridge bars the way the network sends this river: find the best way out
                float bestPond = tree.pondDepth();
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
                    float p = tree(grid, entries, c, mode, c.q, srcQ, headwater).pondDepth();
                    if (p < bestPond - 0.5f) {
                        bestPond = p;
                        best = c;
                    }
                }
                if (best != ex) {
                    Tree probe = tree(grid, entries, best, mode, best.q, srcQ, headwater);
                    if (bestPond <= POND_MAX || best.ground - gorgeNatural(probe) <= GORGE_MAX_CUT) {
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
                if (tree.pondDepth() > POND_MAX) {
                    // still barred: a low ridge is cut through in a gorge with rapids
                    Tree probe = tree(grid, entries, ex, mode, qOut, srcQ, headwater);
                    if (ex.ground - gorgeNatural(probe) <= GORGE_MAX_CUT) {
                        tree = tree(grid, entries, ex, mode, qOut, srcQ, headwater);
                        tree.gorge = true;
                        tree.setExit = true;
                        tree.route();
                        gorges++;
                        notes.append(String.format(" [gorge: exit %.0f -> %.0f]", ex.ground, ex.level));
                    }
                }
            }
            float pond = tree.build(reaches);
            if (pond == Float.POSITIVE_INFINITY) {
                // no way out but over a high ridge: the river ends in a lake in this basin, and the one
                // below rises again from springs near the crossing
                float qSink = 0f;
                for (Crossing e : entries) qSink += e.q;
                if (!entries.isEmpty()) {
                    new Tree(grid, entries, null, Tree.SINK, qSink * 0.5f, 0f).build(reaches);
                }
                Tree spring = new Tree(grid, List.of(), ex, Tree.EDGE, ex.q, ex.q);
                spring.springRange = new float[]{2.5f, 7f};
                spring.gorge = ex.level < ex.ground - 0.01f;
                spring.build(reaches);
                notes.append(" [ridge -> lake]");
                pond = 0f;
            }
            pondRise = Math.max(pondRise, pond);
            notes.append(String.format(" tree exit=%d mode=%d qOut=%.0f src=%.0f exitLvl=%s |", finalExit, mode, qOut, srcQ,
                    ex != null ? String.format("%.0f@k%d", ex.level, ex.k) : "-"));
            for (Crossing e : entries) notes.append(String.format(" in side %d k%d lvl %.0f q %.0f;", e.side, e.k, e.level, e.q));
        }
        if (!fin) for (int k = 0; k < 4; k++) info.out[k] = out[k];
        CellRivers res = new CellRivers(ci, cj, reaches, pondRise, info);
        res.gorges = gorges;
        res.turns = turns;
        res.notes.append(String.format("self river=%b sea=%b dir=%d q=%.0f lvl=%.0f p5=%.0f", self.isRiver(),
                self.is(HydroNetwork.SEA), self.dir(), self.discharge(), self.level(), self.p5())).append(notes);
        return res;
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

        /**
         * Cost of stepping onto a node: length times how far it sits above the valley floor, or, for
         * a river that must leave the cell at level {@code ref}, how far it strays from that level:
         * hollows below the exit would leave the river standing in a pond, so they cost more.
         */
        float cost(int r, int c, float len, float ref) {
            float e = at(r, c);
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

        // routing state: shortest valley-floor paths to the exit, and where the branches start
        float[] dist, plen;
        int[] next;
        List<Integer> targets;
        float exitLevel;
        List<Branch> branches;

        void route() {
            if (branches != null) return;
            int n = CL * CL;
            dist = new float[n];
            plen = new float[n];
            next = new int[n];
            Arrays.fill(dist, Float.MAX_VALUE);
            Arrays.fill(next, -1);
            PriorityQueue<long[]> pq = new PriorityQueue<>((x, y) -> Long.compare(x[0], y[0]));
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
                int t = argmin();
                targets.add(t);
                exitLevel = -Float.MAX_VALUE;   // a river ending in a basin only runs down
            }
            for (int t : targets) {
                dist[t] = 0f;
                plen[t] = 0f;
                pq.add(new long[]{0L, t});
            }
            while (!pq.isEmpty()) {
                long[] e = pq.poll();
                int u = (int) e[1];
                if (sortable(dist[u]) != e[0]) continue;
                int ur = u / CL, uc = u % CL;
                for (int d = 0; d < 8; d++) {
                    int vr = ur + HydroNetwork.DI[d], vc = uc + HydroNetwork.DJ[d];
                    if (!grid.allowed(vr, vc)) continue;
                    float len = (HydroNetwork.DI[d] != 0 && HydroNetwork.DJ[d] != 0) ? 1.4142f : 1f;
                    int v = vr * CL + vc;
                    float nd = dist[u] + grid.cost(vr, vc, len, mode == EDGE && !gorge ? exitLevel : grid.gMin);
                    if (nd < dist[v]) {
                        dist[v] = nd;
                        plen[v] = plen[u] + len;
                        next[v] = u;
                        pq.add(new long[]{sortable(nd), v});
                    }
                }
            }

            // branch starts: entry corridors, or a spring for a river rising in this cell
            branches = new ArrayList<>();
            for (Crossing c : entries) branches.add(new Branch(innerNode(c), c.q, c.level, c));
            if (sourceQ > 0f) {
                int s = spring(plen, exitLevel);
                branches.add(new Branch(s, 0.3f * sourceQ, grid.at(s / CL, s % CL), null));
            }
            if (!branches.isEmpty() && mode == EDGE && setExit) {
                // the level the water gets to at the exit, less the fall of the rapids through the gap
                exit.level = gorgeLevel(naturalLevel(), exit.ground);
                exitLevel = exit.level;
            }
        }

        /** Deepest pool the water would stand in behind the exit sill (m); 0 for a river that only runs down. */
        float pondDepth() {
            route();
            return mode == EDGE && !branches.isEmpty() ? probePond(branches, next, exitLevel) : 0f;
        }

        /** The lowest level the water has fallen to by the time it gets to the exit. */
        float naturalLevel() {
            route();
            float natural = Float.MAX_VALUE;
            for (Branch b : branches) natural = Math.min(natural, reachedLevel(b, next));
            return natural;
        }

        /** Builds the reaches of this tree; returns the largest rise of a pool behind a sill (m). */
        float build(List<Reach> outReaches) {
            route();
            int n = CL * CL;
            if (branches.isEmpty()) return 0f;
            if (mode == EDGE && probePond(branches, next, exitLevel) > POND_MAX) return Float.POSITIVE_INFINITY;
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
                    cm = Math.min(cm, grid.at(v / CL, v % CL));
                    lv[k] = Math.max(cm, exitLevel);
                    if (mode == EDGE) pond = Math.max(pond, exitLevel - cm);
                }
                if (mode == EDGE && gorge) rapids(b.path, lv, plen, exitLevel);
                for (int k = 0; k < pl; k++) lvl[b.path[k]] = Math.min(lvl[b.path[k]], lv[k]);
            }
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
                if (b.entry != null) {
                    float[] cor = corridor(b.entry);
                    p.add(cor[0], cor[1], b.entry.level, b.entry.q, true);
                    p.add(cor[2], cor[3], b.entry.level, b.entry.q, true);
                }
                p.interiorStart = p.size();
                for (int k = 0; k <= stop; k++) {
                    int v = b.path[k];
                    p.add(pr[v], pc[v], lvl[v], qn[v], false);
                }
                p.interiorEnd = p.size() - 1;
                if (joins) {
                    p.joins = owner[b.path[stop]];
                } else if (mode == EDGE) {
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

            for (Poly p : polys) p.smooth();
            for (Poly p : polys) p.meander();
            for (Poly p : polys) if (p.joins >= 0) p.snapTo(polys.get(p.joins));
            for (Poly p : polys) {
                Reach r = p.toReach();
                if (r != null) outReaches.add(r);
            }
            if (mode == SINK) {
                Reach lake = lake(targets.get(0), qOut);
                if (lake != null) outReaches.add(lake);
            }
            return pond;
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

            /** Two rounds of corner cutting on the interior, keeping its end points and the corridors. */
            void smooth() {
                for (int it = 0; it < 2; it++) {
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

package com.github.xandergos.terraindiffusionmc.pipeline;

import com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork;
import com.github.xandergos.terraindiffusionmc.hydro.RiverRouter;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.world.WorldTerrain;

import java.util.Arrays;

/**
 * Cuts the river courses of {@link RiverRouter} into a window of block elevations and gives the
 * water level of every channel pixel.
 *
 * <p>Across a channel the bed lies below the water level, and every channel column holds at
 * least one block of water whatever the block heights round to, so no column of ground is left
 * standing across a river where its level steps down a block. Beside it the banks rise from
 * just above the water, cutting whatever stands higher and building a bank wherever the ground
 * lies below the water, and blend back into the untouched terrain further out. Channels are at
 * least two blocks wide.
 *
 * <p>In worlds since terrain version 3 ({@link WorldTerrain#naturalRivers()}) the bed is shaped:
 * its deepest line swings towards the outer bank of a bend, where the bank is cut steep, while a
 * point bar slopes gently up to the inner bank and in tight bends stands out of the water; pools
 * deepen the bends and riffles shallow the stretches between; braided reaches spread wide and
 * shallow around bars; and the bed has a little texture of its own. Banks vary along the river,
 * from low beaches to steep cuts and, here and there, terraces. Where the ground lies below the
 * water the river builds a natural levee that slopes gently away instead of a wall, which out in
 * the sea becomes the lobe of land a delta's channel runs through.
 *
 * <p>A lake fills its basin: wherever the ground lies below its level, near the samples below that
 * level, water stands at the level over the untouched ground, and channel banks are not built.
 *
 * <p>A pixel is carved only by the rivers of its own coarse cell (see {@link RiverRouter}), so
 * the result is a function of the pixel alone, whichever tile computes it. The window passed in
 * should be one pixel wider than the tile on every side: the ground next to water is raised where
 * needed so the water cannot spill, which looks at neighbouring pixels.
 */
final class RiverCarver {
    static final short NO_WATER = Short.MIN_VALUE;
    /**
     * The current of a column without water that lies in a river's channel: a bar standing out
     * of the water, or the worn-down point where two rivers meet (terrain version 4).
     */
    static final short BAR = 1;
    /** Floats per confluence record (terrain version 4): native i, j, half width (m), cell i, cell j, reach. */
    private static final int JREC = 6;
    private static final float RES = WorldPipelineModelConfig.nativeResolution();
    private static final float BANK_SLOPE = 0.35f;
    /** Bed texture (about six blocks across), bank character (about 40), terraces (about 150), braid bars. */
    private static final FastNoiseLite BED = noise(0x5EB, 1f / 6f), BANK = noise(0xBA2C, 1f / 40f),
            TERRACE = noise(0x7E2A, 1f / 150f), BARS = noise(0xB2A1D, 1f);

    private RiverCarver() {
    }

    /** Water surface (m) per pixel ({@link #NO_WATER} where none) and the current: angle in the high byte, strength in the low. */
    record Result(short[] water, short[] flow) {
    }

    /** What the nearest channel says about each pixel. */
    private static final class Near {
        final float[] best, d, n, level, hw, depth, reach, di, dj, slope, along, curv, braid, detail;
        final int[] salt;
        /** The reach that gave the nearest channel, and the nearest channel of any other reach. */
        final int[] rid;
        final float[] best2, d2, hw2;
        /**
         * Whether the nearest point of the nearest channel, and of the nearest other channel, is
         * the end of a tributary where it meets its river (past its last vertex): the bank
         * across the river from a tributary's mouth is not the point between the two.
         */
        final boolean[] cap, cap2;
        /**
         * Terrain version 4 (null before): from the pixel to the nearest point of the nearest
         * channel's centre line, and of the nearest other channel's (native pixels); that other
         * channel's direction of flow there; and the reach it belongs to. They tell the point of
         * land between two rivers that meet from the banks beside them.
         */
        final float[] toI, toJ, toI2, toJ2, di2, dj2;
        final int[] rid2;

        Near(int size, boolean v4) {
            best = new float[size];
            Arrays.fill(best, Float.MAX_VALUE);
            d = new float[size];
            n = new float[size];
            level = new float[size];
            hw = new float[size];
            depth = new float[size];
            reach = new float[size];
            di = new float[size];
            dj = new float[size];
            slope = new float[size];
            along = new float[size];
            curv = new float[size];
            braid = new float[size];
            detail = new float[size];
            salt = new int[size];
            rid = new int[size];
            Arrays.fill(rid, -1);
            best2 = new float[size];
            Arrays.fill(best2, Float.MAX_VALUE);
            d2 = new float[size];
            hw2 = new float[size];
            cap = new boolean[size];
            cap2 = new boolean[size];
            toI = v4 ? new float[size] : null;
            toJ = v4 ? new float[size] : null;
            toI2 = v4 ? new float[size] : null;
            toJ2 = v4 ? new float[size] : null;
            di2 = v4 ? new float[size] : null;
            dj2 = v4 ? new float[size] : null;
            rid2 = v4 ? new int[size] : null;
            if (v4) Arrays.fill(rid2, -1);
        }

        boolean has(int p) {
            return best[p] != Float.MAX_VALUE;
        }
    }

    /**
     * Carves the rivers into {@code elev} (metres; H x W block pixels starting at block row i0 and
     * column j0) in place.
     *
     * @param router the world's river courses, or null for a world without rivers
     * @return water and current per pixel, or null when no river water lies in the window
     */
    static Result carve(float[] elev, int H, int W, int i0, int j0, int scale, RiverRouter router) {
        if (router == null) return null;
        boolean natural = WorldTerrain.naturalRivers();
        float bm = RES / scale;    // metres per block
        int ci0 = Math.floorDiv(Math.floorDiv(i0, scale), HydroNetwork.CELL);
        int ci1 = Math.floorDiv(Math.floorDiv(i0 + H - 1, scale), HydroNetwork.CELL);
        int cj0 = Math.floorDiv(Math.floorDiv(j0, scale), HydroNetwork.CELL);
        int cj1 = Math.floorDiv(Math.floorDiv(j0 + W - 1, scale), HydroNetwork.CELL);

        Near near = null;
        float[] lake = null;   // lake level over each pixel, NaN where none
        boolean v4 = WorldTerrain.riverHierarchy();
        int reachId = 0;
        // confluences (terrain version 4): native i, j, the joining river's half width (m), the
        // coarse cell (i, j) whose rivers meet there and the joining reach (its id below, -1 where
        // it lies outside the window); a pixel sees only its own cell's
        float[] junctions = new float[0];
        int nJunctions = 0;
        for (int ci = ci0; ci <= ci1; ci++) {
            for (int cj = cj0; cj <= cj1; cj++) {
                RiverRouter.CellRivers cr = router.cell(ci, cj);
                if (cr.isEmpty()) continue;
                // block pixels of this window inside this cell
                int cr0 = Math.max(0, ci * HydroNetwork.CELL * scale - i0);
                int cr1 = Math.min(H, (ci + 1) * HydroNetwork.CELL * scale - i0);
                int cc0 = Math.max(0, cj * HydroNetwork.CELL * scale - j0);
                int cc1 = Math.min(W, (cj + 1) * HydroNetwork.CELL * scale - j0);
                if (cr0 >= cr1 || cc0 >= cc1) continue;
                for (RiverRouter.Lake lk : cr.lakes) {
                    int lr0 = Math.max(cr0, (int) Math.floor(lk.minI * scale) - i0);
                    int lr1 = Math.min(cr1, (int) Math.ceil(lk.maxI * scale) - i0 + 1);
                    int lc0 = Math.max(cc0, (int) Math.floor(lk.minJ * scale) - j0);
                    int lc1 = Math.min(cc1, (int) Math.ceil(lk.maxJ * scale) - j0 + 1);
                    for (int y = lr0; y < lr1; y++) {
                        float pi = (i0 + y + 0.5f) / scale;
                        for (int x = lc0; x < lc1; x++) {
                            if (!lk.covers(pi, (j0 + x + 0.5f) / scale)) continue;
                            int p = y * W + x;
                            if (elev[p] >= lk.level) continue;
                            if (lake == null) {
                                lake = new float[H * W];
                                Arrays.fill(lake, Float.NaN);
                            }
                            // where two basins touch, the lower lake (its rim holds the higher)
                            if (Float.isNaN(lake[p]) || lk.level < lake[p]) lake[p] = lk.level;
                        }
                    }
                }
                for (RiverRouter.Reach r : cr.reaches) {
                    boolean inWindow = !(r.maxI * scale < i0 + cr0 || r.minI * scale > i0 + cr1 || r.maxJ * scale < j0 + cc0
                            || r.minJ * scale > j0 + cc1);
                    int id = inWindow ? reachId++ : -1;
                    if (v4 && r.junction && r.n > 1) {
                        if (nJunctions * JREC == junctions.length) junctions = Arrays.copyOf(junctions, Math.max(4 * JREC, junctions.length * 2));
                        junctions[nJunctions * JREC] = r.i[r.n - 1];
                        junctions[nJunctions * JREC + 1] = r.j[r.n - 1];
                        junctions[nJunctions * JREC + 2] = r.halfWidth[r.n - 1];
                        junctions[nJunctions * JREC + 3] = ci;
                        junctions[nJunctions * JREC + 4] = cj;
                        junctions[nJunctions * JREC + 5] = id;
                        nJunctions++;
                    }
                    if (!inWindow) continue;
                    int salt = Math.floorMod(Math.round(r.i[0] * 31f + r.j[0] * 17f), 9973);
                    for (int k = 0; k + 1 < r.n; k++) {
                        float ai = r.i[k], aj = r.j[k], bi = r.i[k + 1], bj = r.j[k + 1];
                        float lim = Math.max(r.reachLimit[k], r.reachLimit[k + 1]) / RES;   // native px
                        int rr0 = Math.max(cr0, (int) Math.floor((Math.min(ai, bi) - lim) * scale) - i0);
                        int rr1 = Math.min(cr1, (int) Math.ceil((Math.max(ai, bi) + lim) * scale) - i0 + 1);
                        int rc0 = Math.max(cc0, (int) Math.floor((Math.min(aj, bj) - lim) * scale) - j0);
                        int rc1 = Math.min(cc1, (int) Math.ceil((Math.max(aj, bj) + lim) * scale) - j0 + 1);
                        if (rr0 >= rr1 || rc0 >= rc1) continue;
                        if (near == null) near = new Near(H * W, v4);
                        float di = bi - ai, dj = bj - aj;
                        float l2 = di * di + dj * dj;
                        float segLen = (float) Math.sqrt(l2);
                        float ui = segLen > 0f ? di / segLen : 0f, uj = segLen > 0f ? dj / segLen : 0f;
                        float slope = segLen > 0f ? Math.max(0f, r.level[k] - r.level[k + 1]) / (segLen * RES) : 0f;
                        for (int y = rr0; y < rr1; y++) {
                            float pi = (i0 + y + 0.5f) / scale;
                            for (int x = rc0; x < rc1; x++) {
                                float pj = (j0 + x + 0.5f) / scale;
                                float t = l2 > 0f ? ((pi - ai) * di + (pj - aj) * dj) / l2 : 0f;
                                boolean capHere = r.junction && k == r.n - 2 && t >= 1f;
                                t = Math.max(0f, Math.min(1f, t));
                                float qi = ai + t * di - pi, qj = aj + t * dj - pj;
                                float d = (float) Math.sqrt(qi * qi + qj * qj) * RES;
                                float hw = Math.max(lerp(r.halfWidth[k], r.halfWidth[k + 1], t), bm);
                                float bank = Math.max(lerp(r.bank[k], r.bank[k + 1], t), 2.5f * bm);
                                float reach = Math.min(hw + bank, lerp(r.reachLimit[k], r.reachLimit[k + 1], t));
                                if (d >= reach) continue;
                                int p = y * W + x;
                                float key = d - hw;
                                if (near.rid[p] != id) {
                                    // keep the nearest channel of another reach (where rivers meet)
                                    float kOld = near.best[p];
                                    if (key < kOld) {
                                        if (near.rid[p] >= 0 && kOld < near.best2[p]) {
                                            near.best2[p] = kOld;
                                            near.d2[p] = near.d[p];
                                            near.hw2[p] = near.hw[p];
                                            near.cap2[p] = near.cap[p];
                                            if (v4) {
                                                near.toI2[p] = near.toI[p];
                                                near.toJ2[p] = near.toJ[p];
                                                near.di2[p] = near.di[p];
                                                near.dj2[p] = near.dj[p];
                                                near.rid2[p] = near.rid[p];
                                            }
                                        }
                                    } else {
                                        if (key < near.best2[p]) {
                                            near.best2[p] = key;
                                            near.d2[p] = d;
                                            near.hw2[p] = Math.min(hw, reach);
                                            near.cap2[p] = capHere;
                                            if (v4) {
                                                near.toI2[p] = qi;
                                                near.toJ2[p] = qj;
                                                near.di2[p] = ui;
                                                near.dj2[p] = uj;
                                                near.rid2[p] = id;
                                            }
                                        }
                                        continue;
                                    }
                                } else if (key >= near.best[p]) {
                                    continue;
                                }
                                near.rid[p] = id;
                                near.best[p] = key;
                                near.cap[p] = capHere;
                                near.d[p] = d;
                                // signed: the side where (p - a) x (b - a) is positive
                                near.n[p] = ((pi - ai) * dj - (pj - aj) * di) >= 0f ? d : -d;
                                near.level[p] = lerp(r.level[k], r.level[k + 1], t);
                                near.hw[p] = Math.min(hw, reach);
                                near.depth[p] = Math.max(lerp(r.depth[k], r.depth[k + 1], t), 1.05f * bm);
                                near.reach[p] = reach;
                                near.di[p] = ui;
                                near.dj[p] = uj;
                                near.slope[p] = slope;
                                near.along[p] = lerp(r.along[k], r.along[k + 1], t);
                                near.curv[p] = lerp(r.curvature[k], r.curvature[k + 1], t);
                                near.braid[p] = lerp(r.braid[k], r.braid[k + 1], t);
                                near.detail[p] = lerp(r.detail[k], r.detail[k + 1], t);
                                near.salt[p] = salt;
                                if (v4) {
                                    near.toI[p] = qi;
                                    near.toJ[p] = qj;
                                }
                            }
                        }
                    }
                }
            }
        }
        if (near == null && lake == null) return null;

        short[] water = new short[H * W];
        short[] flow = new short[H * W];
        Arrays.fill(water, NO_WATER);
        int sea = yOf((short) 0, scale);
        boolean anyWater = false;
        // terrain version 4: the ground before carving (the sea floor stays under the sea), and
        // the top of a sea floor block (the highest that still lies under the sea's water)
        float[] ground0 = v4 ? elev.clone() : null;
        float seaFloorTop = highestAtOrBelow(sea - 1, scale);
        float[] jtmp = new float[2];
        for (int p = 0; p < H * W; p++) {
            boolean river = near != null && near.has(p);
            if (lake != null && !Float.isNaN(lake[p])) {
                // in a lake: its water over the ground (and the bed of a channel through it), no banks
                float h = elev[p];
                if (river && near.d[p] < near.hw[p]) {
                    float u = near.d[p] / near.hw[p];
                    h = Math.min(h, Math.min(lake[p], near.level[p]) - Math.max(1.05f * bm, near.depth[p] * (1f - u * u)));
                }
                short ws = toShort(lake[p]);
                int yw = yOf(ws, scale);
                if (yw > sea && yOf(toShort(h), scale) < yw) {
                    water[p] = ws;
                    flow[p] = 0;   // still water
                    anyWater = true;
                }
                elev[p] = h;
                continue;
            }
            if (!river) continue;
            int y = p / W, x = p % W;
            float bx = j0 + x, bz = i0 + y;   // block position
            float ground = elev[p], d = near.d[p], L = near.level[p], hw = near.hw[p];
            int yw = yOf(toShort(L), scale);
            float h;
            float jd = Float.MAX_VALUE, junctionHalfWidth = 0f;
            if (v4 && nJunctions > 0) {
                nearestJunction(junctions, nJunctions, i0 + y, j0 + x, scale, jtmp,
                        Math.floorDiv(Math.floorDiv(i0 + y, scale), HydroNetwork.CELL),
                        Math.floorDiv(Math.floorDiv(j0 + x, scale), HydroNetwork.CELL));
                jd = jtmp[0];
                junctionHalfWidth = jtmp[1];
            }
            if (d < hw) {
                float depth = natural ? shapedDepth(near, p, bm, bx, bz) : bedDepth(near, p, bm);
                float u = d / hw;
                if (v4 && jd < Float.MAX_VALUE) {
                    // a scour pool where two rivers meet: their currents dig the bed deeper (none
                    // on a crossing's corridor, which the cell beside carves without it)
                    float rj = 2.5f * Math.max(hw, junctionHalfWidth) + 2f * bm;
                    float t = 1f - Math.min(1f, jd / rj);
                    if (t > 0f && depth > 0f) depth *= 1f + 0.6f * t * t * near.detail[p];
                }
                if (depth > 0f) {
                    h = Math.min(ground, L - depth);
                    // at least one block of water, however the heights round to blocks
                    h = Math.min(h, highestAtOrBelow(yw - 1, scale));
                    if (yw > sea && !(v4 && ground0[p] < 0f)) {
                        water[p] = toShort(L);
                        // current: along the channel, faster on steeper reaches and mid-stream
                        int angle = Math.floorMod(Math.round((float) Math.atan2(near.di[p], near.dj[p]) / (2f * (float) Math.PI) * 256f), 256);
                        float strength = Math.max(0.3f, Math.min(1f, 0.35f + near.slope[p] * 120f)) * (1f - 0.4f * u * u);
                        flow[p] = (short) ((angle << 8) | Math.max(1, Math.min(255, Math.round(strength * 255f))));
                        anyWater = true;
                    }
                } else {
                    // a bar standing out of the water: flush with it, or a block above
                    int top = Math.max(yw, yOf(toShort(L - depth), scale));
                    h = lowestAt(Math.min(top, yw + 1), scale);
                    if (v4) flow[p] = BAR;
                }
            } else {
                h = natural ? shapedBank(near, p, ground, bm, bx, bz) : classicBank(near, p, ground, bm);
                if (v4) {
                    // a river at the sea's level holds no water above it: its banks only cut
                    if (yw <= sea) h = Math.min(h, ground);
                    // the point of land between two rivers where they meet, worn down to a low bar
                    // (none by a cell's edge); never below the sea, which would flood it. The bar
                    // is where it is worn down most, tapering back from the tip of the point
                    float wgt = jd < Float.MAX_VALUE
                            ? pointOfLand(near, p, junctions, nJunctions, (i0 + y + 0.5f) / scale, (j0 + x + 0.5f) / scale, bm)
                            * near.detail[p] : 0f;
                    if (wgt > 0f) {
                        float bar = lowestAt(Math.max(yw, sea), scale);
                        float target = h + (bar - h) * wgt;
                        if (target < h) {
                            h = target;
                            if (wgt >= 0.5f && yOf(toShort(h), scale) <= yw + 1) flow[p] = BAR;
                        }
                    }
                }
            }
            // the sea floor stays under the sea: a river may deepen it, never raise it into land
            if (v4 && ground0[p] < 0f) {
                h = Math.min(h, Math.max(ground0[p], seaFloorTop));
                if (flow[p] == BAR) flow[p] = 0;
            }
            elev[p] = h;
        }
        if (!anyWater && !v4) return null;
        if (!anyWater) {
            boolean anyBar = false;
            for (short f : flow) anyBar |= f == BAR;
            if (!anyBar) return null;
        }

        // keep the water in: ground beside a channel reaches at least the water's surface
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int p = y * W + x;
                if (water[p] != NO_WATER) continue;
                // the sea is not walled off from a river (a lake is still held in)
                boolean lakesOnly = v4 && ground0[p] < 0f;
                int need = Integer.MIN_VALUE;
                if (y > 0 && holds(water, flow, p - W, lakesOnly)) need = Math.max(need, yOf(water[p - W], scale));
                if (y + 1 < H && holds(water, flow, p + W, lakesOnly)) need = Math.max(need, yOf(water[p + W], scale));
                if (x > 0 && holds(water, flow, p - 1, lakesOnly)) need = Math.max(need, yOf(water[p - 1], scale));
                if (x + 1 < W && holds(water, flow, p + 1, lakesOnly)) need = Math.max(need, yOf(water[p + 1], scale));
                if (need == Integer.MIN_VALUE) continue;
                if (yOf(toShort(elev[p]), scale) >= need) continue;
                elev[p] = Math.max(elev[p], lowestAt(need, scale));
            }
        }
        return new Result(water, flow);
    }

    /** Whether pixel {@code q} holds water a bank must keep in (only lake water, if {@code lakesOnly}). */
    private static boolean holds(short[] water, short[] flow, int q, boolean lakesOnly) {
        return water[q] != NO_WATER && (!lakesOnly || (flow[q] & 0xff) == 0);
    }

    /**
     * The distance (m) from block pixel (bi, bj) to the nearest confluence of coarse cell
     * (ci, cj) in {@code js} (records of {@link #JREC}: native i, j, half width, cell i, cell j,
     * reach) into {@code out[0]}, and the joining river's half width (m) into {@code out[1]}.
     */
    private static void nearestJunction(float[] js, int count, int bi, int bj, int scale, float[] out, int ci, int cj) {
        float pi = (bi + 0.5f) / scale, pj = (bj + 0.5f) / scale;
        float best = Float.MAX_VALUE, hw = 0f;
        for (int k = 0; k < count; k++) {
            if (js[JREC * k + 3] != ci || js[JREC * k + 4] != cj) continue;
            float di = js[JREC * k] - pi, dj = js[JREC * k + 1] - pj;
            float d = (float) Math.sqrt(di * di + dj * dj) * RES;
            if (d < best) {
                best = d;
                hw = js[JREC * k + 2];
            }
        }
        out[0] = best;
        out[1] = hw;
    }

    /**
     * Terrain version 4: how far (0 to 1) the ground at pixel p, outside its nearest channel,
     * is the point of land between a tributary and the river it joins, which their currents
     * wear down to a low bar. Only the point is:
     * <ul>
     *   <li>of the pixel's nearest channel and the nearest other channel, one is a tributary
     *       ending at a confluence in {@code js} (the nearer confluence, if both are);</li>
     *   <li>their nearest points lie on opposite sides of the pixel (in directions at least
     *       90 degrees apart, fully from 110 degrees), as between two arms converging at an acute
     *       angle, and not the same way, as on the bank across the river from the mouth;</li>
     *   <li>both flow towards the confluence there, so the banks of the river below it are left
     *       alone;</li>
     *   <li>the pixel lies close to both channels and within a few channel widths of the
     *       confluence (three times the sum of their half widths and six blocks): a bar that runs
     *       back from the tip of the point, flat by the water and rising into the banks.</li>
     * </ul>
     *
     * @param pi the pixel's native row
     * @param pj the pixel's native column
     */
    private static float pointOfLand(Near near, int p, float[] js, int count, float pi, float pj, float bm) {
        if (near.best2[p] == Float.MAX_VALUE || near.cap[p] || near.cap2[p]) return 0f;
        float hw = near.hw[p], hw2 = near.hw2[p];
        float out = near.d[p] - hw, out2 = near.d2[p] - hw2;
        if (out < 0f || out2 < 0f) return 0f;
        int rid = near.rid[p], rid2 = near.rid2[p];
        float ji = 0f, jj = 0f, jd = Float.MAX_VALUE;
        for (int k = 0; k < count; k++) {
            int id = (int) js[JREC * k + 5];
            if (id < 0 || (id != rid && id != rid2)) continue;
            float di = js[JREC * k] - pi, dj = js[JREC * k + 1] - pj;
            float d = (float) Math.sqrt(di * di + dj * dj) * RES;
            if (d < jd) {
                jd = d;
                ji = js[JREC * k];
                jj = js[JREC * k + 1];
            }
        }
        float reachJ = 3f * (hw + hw2) + 6f * bm;
        if (jd >= reachJ) return 0f;
        // both flow towards the confluence (a block's slack where the nearest point lies at it)
        float ti = near.toI[p], tj = near.toJ[p], ti2 = near.toI2[p], tj2 = near.toJ2[p];
        float slack = bm / RES;
        if (near.di[p] * (ji - pi - ti) + near.dj[p] * (jj - pj - tj) < -slack) return 0f;
        if (near.di2[p] * (ji - pi - ti2) + near.dj2[p] * (jj - pj - tj2) < -slack) return 0f;
        // on opposite sides of the pixel
        float l1 = (float) Math.sqrt(ti * ti + tj * tj), l2 = (float) Math.sqrt(ti2 * ti2 + tj2 * tj2);
        if (l1 < 1e-6f || l2 < 1e-6f) return 0f;
        float cos = (ti * ti2 + tj * tj2) / (l1 * l2);
        float apart = 1f - RiverRouter.smoothstepPublic(clamp01((cos + 0.34f) / 0.34f));
        // close to both: flat by the water, rising towards the edge of the point and away from
        // the confluence
        float span = Math.max(4f * bm, 1.2f * (hw + hw2));
        float a = 1f - RiverRouter.smoothstepPublic(clamp01(((out + out2) / span - 0.4f) / 0.6f));
        float b = 1f - RiverRouter.smoothstepPublic(clamp01((jd / reachJ - 0.5f) / 0.5f));
        return apart * a * b;
    }

    // ------------------------------------------------------------------
    // Terrain versions 1 and 2
    // ------------------------------------------------------------------

    /** A parabola below the water, at least one block deep. */
    private static float bedDepth(Near near, int p, float bm) {
        float u = near.d[p] / near.hw[p];
        return Math.max(1.05f * bm, near.depth[p] * (1f - u * u));
    }

    /** Banks rising at a fixed slope from a block above the water, at least that high close in. */
    private static float classicBank(Near near, int p, float ground, float bm) {
        float L = near.level[p], hw = near.hw[p], out = near.d[p] - hw;
        float u = out / Math.max(1e-3f, near.reach[p] - hw);
        float hb = Math.min(ground, L + 1.05f * bm + out * BANK_SLOPE);
        if (out < 2.5f * bm) hb = Math.max(hb, L + 1.05f * bm);
        float w = RiverRouter.smoothstepPublic(Math.max(0f, Math.min(1f, (u - 0.4f) / 0.6f)));
        return hb + (ground - hb) * w;
    }

    // ------------------------------------------------------------------
    // Terrain version 3
    // ------------------------------------------------------------------

    /**
     * Depth of the water (m) at a channel pixel; negative where a bar stands out of it.
     *
     * <ul>
     *   <li>Across the channel the deepest line moves towards the outer bank of a bend, by up to
     *       0.4 of the half width in the tightest; the outer side is a parabola, steep at the
     *       bank, and the inner side flattens into a long point bar.</li>
     *   <li>Along it, pools in bends and riffles between: about 0.65 to 1.6 times the depth,
     *       repeating every six channel widths.</li>
     *   <li>In tight bends of channels wider than five blocks the point bar rises out of the
     *       water near the inner bank.</li>
     *   <li>Braided reaches carry bars elongated down the river, with deeper threads between.</li>
     *   <li>The bed has a texture of about a third of a block.</li>
     * </ul>
     *
     * <p>Since terrain version 4 the bed texture never lifts the bed above the water (the water
     * stays at least half a block deep where the channel holds any), and braid bars ({@link
     * #braidBar}) are bars many blocks long and several wide, kept off a winding main thread that
     * always stays open, and only in channels more than eight blocks wide: a river is never
     * strewn with single blocks standing out of its water.
     */
    private static float shapedDepth(Near near, int p, float bm, float bx, float bz) {
        float hw = near.hw[p], detail = near.detail[p];
        float u = near.n[p] / hw;
        float b = Math.max(-1f, Math.min(1f, near.curv[p] * 4f * hw));   // bend tightness, signed to the outer bank
        float n0 = 0.4f * b;
        float x = u - n0;
        boolean outer = x * b >= 0f;
        float v = Math.min(1f, Math.abs(x) / (outer ? 1f - Math.abs(n0) : 1f + Math.abs(n0)));
        float prof = outer ? 1f - v * v : lerp(1f - v * v, 1f - v, Math.abs(b));
        float pool = 1f + detail * (0.22f * (float) Math.sin(2f * Math.PI * near.along[p] / (12f * hw))
                + 0.35f * (Math.abs(b) - 0.25f));
        pool = Math.max(0.65f, Math.min(1.6f, pool));
        float depth = near.depth[p] * pool * prof;
        boolean v4 = WorldTerrain.riverHierarchy();
        if (v4) {
            // (terrain version 4) the texture roughens the bed but never lifts it out of the
            // water: only the bars below do that, as whole shapes, so no lone blocks stand in the
            // channel and its edge is water to the bank
            depth = Math.max(depth + 0.35f * bm * BED.GetNoise(bx, bz), Math.max(Math.min(depth, 0.5f * bm), 0.05f * bm));
        } else {
            depth += 0.35f * bm * BED.GetNoise(bx, bz);
        }
        float braid = near.braid[p];
        if (braid > 0.02f && Math.abs(u) < 0.85f) {
            if (v4) {
                float bar = braidBar(near, p, u, hw, bm, braid);
                if (bar > 0f) return -0.1f * bm - bar * 1.6f * bm;
                depth *= 1f + 0.25f * braid;
            } else {
                float nb = 0.5f + 0.5f * BARS.GetNoise(near.along[p] / (2.2f * hw) + near.salt[p], near.n[p] / (0.35f * hw));
                float thr = 0.66f - 0.3f * braid;
                if (nb > thr) return -0.1f * bm - (nb - thr) / (1f - thr) * 1.6f * bm;
                depth *= 1f + 0.5f * braid * (thr - nb);
            }
        }
        if (!outer && Math.abs(b) > 0.3f && hw > 2.5f * bm) {
            float start = 1f - 0.5f * Math.abs(b);
            float e = RiverRouter.smoothstepPublic(Math.max(0f, Math.min(1f, (v - start) / (1f - start))));
            depth -= e * (depth + 0.5f * bm) * Math.min(1f, (hw / bm - 2.5f) / 3f) * detail;
        }
        return depth;
    }

    /**
     * Terrain version 4: how far a braid bar stands out of the water at a channel pixel, 0 where
     * none (then up to 1). Bars are whole shapes, a few across a wide channel and several widths
     * long, never narrower than about four blocks or shorter than about fifteen; a channel needs
     * a half width of four blocks to hold any. None stands on the main thread, which winds from
     * bank to bank down the reach, so the river always has an open way through its bars.
     */
    private static float braidBar(Near near, int p, float u, float hw, float bm, float braid) {
        float room = RiverRouter.smoothstepPublic(clamp01((hw / bm - 4f) / 4f));
        if (room <= 0f) return 0f;
        float along = near.along[p], salt = near.salt[p];
        float thread = 0.45f * BARS.GetNoise(along / Math.max(7f * hw, 60f * bm) + 0.37f * salt, 101.3f + 0.013f * salt);
        float keep = RiverRouter.smoothstepPublic(clamp01((Math.abs(u - thread) - 0.14f) / 0.12f));
        float nb = 0.5f + 0.5f * BARS.GetNoise(along / Math.max(3.5f * hw, 24f * bm) + salt,
                near.n[p] / Math.max(0.9f * hw, 6f * bm));
        float thr = 0.72f - 0.2f * braid;
        float e = (nb - thr) / (1f - thr) * keep * room;
        return e > 0.04f ? e : 0f;
    }

    private static float clamp01(float x) {
        return Math.max(0f, Math.min(1f, x));
    }

    /**
     * Ground (m) at a pixel beside a channel. Where the ground stands above the water the bank
     * rises from just above it (half a block to a block, varying along the river) at a slope
     * that varies too: steep where a bend cuts into it, gentle on the inner side; on some
     * stretches in flights of terraces. Where the ground lies below the water a natural levee
     * slopes away from the bank until it meets the ground.
     */
    private static float shapedBank(Near near, int p, float ground, float bm, float bx, float bz) {
        float L = near.level[p], hw = near.hw[p], out = near.d[p] - hw;
        float zone = Math.max(1e-3f, near.reach[p] - hw);
        float k = 0.5f + 0.5f * BANK.GetNoise(bx, bz);
        float b = Math.max(-1f, Math.min(1f, near.curv[p] * 4f * hw)) * near.detail[p];
        boolean outer = near.n[p] * b > 0f;
        float rim = L + bm * (0.55f + 0.5f * k);
        if (ground >= rim) {
            float slope = lerp(0.3f, 1.4f, k) * (outer ? 1f + 1.3f * Math.abs(b) : 1f - 0.6f * Math.abs(b));
            float hb = Math.min(ground, rim + out * slope);
            float tz = TERRACE.GetNoise(bx, bz);
            float step = 2.2f * bm;
            if (tz > 0.25f && hb - L > step) {
                // terraces: flat treads at steps of about two blocks, with short risers
                float s = (hb - L) / step;
                float fl = (float) Math.floor(s);
                float riser = RiverRouter.smoothstepPublic(Math.max(0f, Math.min(1f, (s - fl - 0.7f) / 0.3f)));
                float terraced = L + (fl + riser) * step;
                hb = Math.min(ground, lerp(hb, terraced, Math.min(1f, (tz - 0.25f) / 0.25f)));
            }
            float u = out / zone;
            float w = RiverRouter.smoothstepPublic(Math.max(0f, Math.min(1f, (u - 0.5f) / 0.5f)));
            return hb + (ground - hb) * w;
        }
        float sl = Math.max(0.08f, (rim - ground) / Math.max(bm, 0.85f * zone));
        return Math.max(ground, rim - out * sl);
    }

    // ------------------------------------------------------------------
    // Heights in blocks
    // ------------------------------------------------------------------

    private static int yOf(short metres, int scale) {
        return HeightConverter.convertToMinecraftHeight(metres, scale);
    }

    /** The highest whole-metre height whose block lies at or below {@code y}. */
    private static float highestAtOrBelow(int y, int scale) {
        int lo = -32000, hi = 32000;   // yOf(lo) <= y assumed; find the largest m with yOf(m) <= y
        if (yOf((short) lo, scale) > y) return lo;
        while (lo < hi) {
            int mid = (lo + hi + 1) >> 1;
            if (yOf((short) mid, scale) <= y) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    /** The lowest whole-metre height whose block lies at or above {@code y}. */
    private static float lowestAt(int y, int scale) {
        int lo = -32000, hi = 32000;
        if (yOf((short) hi, scale) < y) return hi;
        while (lo < hi) {
            int mid = (lo + hi) >> 1;
            if (yOf((short) mid, scale) >= y) hi = mid;
            else lo = mid + 1;
        }
        return lo;
    }

    /** The stored (integer metre) height of an elevation, as the heightmap keeps it. */
    private static short toShort(float m) {
        return (short) Math.max(-32768, Math.min(32767, (int) Math.floor(m)));
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static FastNoiseLite noise(int seed, float frequency) {
        FastNoiseLite f = new FastNoiseLite(seed);
        f.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        f.SetFrequency(frequency);
        return f;
    }
}

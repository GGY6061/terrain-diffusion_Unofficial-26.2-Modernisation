package com.github.xandergos.terraindiffusionmc.pipeline;

import com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork;
import com.github.xandergos.terraindiffusionmc.hydro.RiverRouter;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;

import java.util.Arrays;

/**
 * Cuts the river courses of {@link RiverRouter} into a window of block elevations and gives the
 * water level of every channel pixel.
 *
 * <p>Across a channel the bed is a parabola below the water level (at least one block deep at
 * any scale). Beside it the banks rise from just above the water at a gentle slope, cutting
 * whatever stands higher and building a low bank wherever the ground lies below the water, and
 * blend back into the untouched terrain further out. Channels are at least two blocks wide.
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
    private static final float RES = WorldPipelineModelConfig.nativeResolution();
    private static final float BANK_SLOPE = 0.35f;

    private RiverCarver() {
    }

    /** Water surface (m) per pixel ({@link #NO_WATER} where none) and the current: angle in the high byte, strength in the low. */
    record Result(short[] water, short[] flow) {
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
        float bm = RES / scale;    // metres per block
        int ci0 = Math.floorDiv(Math.floorDiv(i0, scale), HydroNetwork.CELL);
        int ci1 = Math.floorDiv(Math.floorDiv(i0 + H - 1, scale), HydroNetwork.CELL);
        int cj0 = Math.floorDiv(Math.floorDiv(j0, scale), HydroNetwork.CELL);
        int cj1 = Math.floorDiv(Math.floorDiv(j0 + W - 1, scale), HydroNetwork.CELL);

        float[] best = null, pd = null, pL = null, pHw = null, pDep = null, pR = null, pDi = null, pDj = null, pS = null;
        float[] lake = null;   // lake level over each pixel, NaN where none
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
                    if (r.maxI * scale < i0 + cr0 || r.minI * scale > i0 + cr1 || r.maxJ * scale < j0 + cc0
                            || r.minJ * scale > j0 + cc1) continue;
                    for (int k = 0; k + 1 < r.n; k++) {
                        float ai = r.i[k], aj = r.j[k], bi = r.i[k + 1], bj = r.j[k + 1];
                        float lim = Math.max(r.reachLimit[k], r.reachLimit[k + 1]) / RES;   // native px
                        int rr0 = Math.max(cr0, (int) Math.floor((Math.min(ai, bi) - lim) * scale) - i0);
                        int rr1 = Math.min(cr1, (int) Math.ceil((Math.max(ai, bi) + lim) * scale) - i0 + 1);
                        int rc0 = Math.max(cc0, (int) Math.floor((Math.min(aj, bj) - lim) * scale) - j0);
                        int rc1 = Math.min(cc1, (int) Math.ceil((Math.max(aj, bj) + lim) * scale) - j0 + 1);
                        if (rr0 >= rr1 || rc0 >= rc1) continue;
                        if (best == null) {
                            best = new float[H * W];
                            Arrays.fill(best, Float.MAX_VALUE);
                            pd = new float[H * W];
                            pL = new float[H * W];
                            pHw = new float[H * W];
                            pDep = new float[H * W];
                            pR = new float[H * W];
                            pDi = new float[H * W];
                            pDj = new float[H * W];
                            pS = new float[H * W];
                        }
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
                                t = Math.max(0f, Math.min(1f, t));
                                float qi = ai + t * di - pi, qj = aj + t * dj - pj;
                                float d = (float) Math.sqrt(qi * qi + qj * qj) * RES;
                                float hw = Math.max(lerp(r.halfWidth[k], r.halfWidth[k + 1], t), bm);
                                float bank = Math.max(lerp(r.bank[k], r.bank[k + 1], t), 2.5f * bm);
                                float reach = Math.min(hw + bank, lerp(r.reachLimit[k], r.reachLimit[k + 1], t));
                                if (d >= reach) continue;
                                int p = y * W + x;
                                float key = d - hw;
                                if (key >= best[p]) continue;
                                best[p] = key;
                                pd[p] = d;
                                pL[p] = lerp(r.level[k], r.level[k + 1], t);
                                pHw[p] = Math.min(hw, reach);
                                pDep[p] = Math.max(lerp(r.depth[k], r.depth[k + 1], t), 1.05f * bm);
                                pR[p] = reach;
                                pDi[p] = ui;
                                pDj[p] = uj;
                                pS[p] = slope;
                            }
                        }
                    }
                }
            }
        }
        if (best == null && lake == null) return null;

        short[] water = new short[H * W];
        short[] flow = new short[H * W];
        Arrays.fill(water, NO_WATER);
        int sea = HeightConverter.convertToMinecraftHeight((short) 0, scale);
        boolean anyWater = false;
        for (int p = 0; p < H * W; p++) {
            boolean river = best != null && best[p] != Float.MAX_VALUE;
            if (lake != null && !Float.isNaN(lake[p])) {
                // in a lake: its water over the ground (and the bed of a channel through it), no banks
                float h = elev[p];
                if (river && pd[p] < pHw[p]) {
                    float u = pd[p] / pHw[p];
                    h = Math.min(h, Math.min(lake[p], pL[p]) - Math.max(1.05f * bm, pDep[p] * (1f - u * u)));
                }
                short ws = toShort(lake[p]);
                int yw = HeightConverter.convertToMinecraftHeight(ws, scale);
                if (yw > sea && HeightConverter.convertToMinecraftHeight(toShort(h), scale) < yw) {
                    water[p] = ws;
                    flow[p] = 0;   // still water
                    anyWater = true;
                }
                elev[p] = h;
                continue;
            }
            if (!river) continue;
            float ground = elev[p], d = pd[p], L = pL[p], hw = pHw[p];
            float h;
            if (d < hw) {
                float u = d / hw;
                float bed = L - Math.max(1.05f * bm, pDep[p] * (1f - u * u));
                h = Math.min(ground, bed);
                short ws = toShort(L);
                int yw = HeightConverter.convertToMinecraftHeight(ws, scale);
                if (yw > sea && HeightConverter.convertToMinecraftHeight(toShort(h), scale) < yw) {
                    water[p] = ws;
                    // current: along the channel, faster on steeper reaches and mid-stream
                    int angle = Math.floorMod(Math.round((float) Math.atan2(pDi[p], pDj[p]) / (2f * (float) Math.PI) * 256f), 256);
                    float strength = Math.max(0.3f, Math.min(1f, 0.35f + pS[p] * 120f)) * (1f - 0.4f * u * u);
                    flow[p] = (short) ((angle << 8) | Math.max(1, Math.min(255, Math.round(strength * 255f))));
                    anyWater = true;
                }
            } else {
                float out = d - hw;
                float u = out / Math.max(1e-3f, pR[p] - hw);
                float hb = Math.min(ground, L + 1.05f * bm + out * BANK_SLOPE);
                if (out < 2.5f * bm) hb = Math.max(hb, L + 1.05f * bm);
                float w = RiverRouter.smoothstepPublic(Math.max(0f, Math.min(1f, (u - 0.4f) / 0.6f)));
                h = hb + (ground - hb) * w;
            }
            elev[p] = h;
        }
        if (!anyWater) return null;

        // keep the water in: ground beside a channel reaches at least the water's surface
        float res = bm;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int p = y * W + x;
                if (water[p] != NO_WATER) continue;
                int need = Integer.MIN_VALUE;
                if (y > 0 && water[p - W] != NO_WATER) need = Math.max(need, yOf(water[p - W], scale));
                if (y + 1 < H && water[p + W] != NO_WATER) need = Math.max(need, yOf(water[p + W], scale));
                if (x > 0 && water[p - 1] != NO_WATER) need = Math.max(need, yOf(water[p - 1], scale));
                if (x + 1 < W && water[p + 1] != NO_WATER) need = Math.max(need, yOf(water[p + 1], scale));
                if (need == Integer.MIN_VALUE) continue;
                if (HeightConverter.convertToMinecraftHeight(toShort(elev[p]), scale) >= need) continue;
                float m = (float) Math.ceil((need - sea) * res);
                for (int guard = 0; guard < 8 && HeightConverter.convertToMinecraftHeight(toShort(m), scale) < need; guard++) {
                    m += Math.max(1f, res * 0.5f);
                }
                elev[p] = Math.max(elev[p], m);
            }
        }
        return new Result(water, flow);
    }

    private static int yOf(short metres, int scale) {
        return HeightConverter.convertToMinecraftHeight(metres, scale);
    }

    /** The stored (integer metre) height of an elevation, as the heightmap keeps it. */
    private static short toShort(float m) {
        return (short) Math.max(-32768, Math.min(32767, (int) Math.floor(m)));
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}

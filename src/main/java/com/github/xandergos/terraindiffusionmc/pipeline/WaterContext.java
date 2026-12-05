package com.github.xandergos.terraindiffusionmc.pipeline;

import com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork;
import com.github.xandergos.terraindiffusionmc.hydro.RiverRouter;

import java.util.HashMap;
import java.util.Map;

/**
 * What the biome classifier needs to know about surface water near each pixel of a window: how
 * close the nearest river runs, and whether the pixel lies in a closed (endorheic) basin.
 *
 * <p>Both are pure functions of the pixel's position, so neighbouring tiles agree at their seams.
 *
 * @param riverside   per pixel, 1 in a river channel, falling to 0 at the outer edge of the strip a
 *                    river waters beside it (wider for bigger rivers); null when no river is near
 * @param basin       per pixel, how far (0..1) it lies inside closed basins, blended between the
 *                    centres of the drainage cells; null when none is near
 * @param basinFloor  per pixel, the floor (low elevation, m) of the closed basins it lies in
 */
public record WaterContext(float[] riverside, float[] basin, float[] basinFloor) {
    private static final float RES = WorldPipelineModelConfig.nativeResolution();
    /** Widest strip (m beyond the channel edge) a river waters. */
    static final float STRIP_MAX = 300f;

    /** Strip a river of half-width {@code hw} (m) waters beyond each bank (m). */
    static float strip(float hw) {
        return Math.max(60f, Math.min(STRIP_MAX, 1.5f * hw + 60f));
    }

    /**
     * Water context of H x W pixels starting at block row i0 and column j0 of a world at the given
     * scale. Call on the inference thread.
     *
     * @param rivers the world's river courses, or null for a world without rivers
     */
    static WaterContext compute(int H, int W, int i0, int j0, int scale, RiverRouter rivers, HydroNetwork hydro) {
        float[] riverside = rivers != null ? riverside(H, W, i0, j0, scale, rivers) : null;
        float[][] basin = hydro != null ? basins(H, W, i0, j0, scale, hydro) : null;
        return new WaterContext(riverside, basin != null ? basin[0] : null, basin != null ? basin[1] : null);
    }

    /** Nearness to the rivers of every cell within {@link #STRIP_MAX} of the window. */
    static float[] riverside(int H, int W, int i0, int j0, int scale, RiverRouter router) {
        float bm = RES / scale;                    // metres per pixel
        float padN = STRIP_MAX / RES + 1f;          // native px a strip may reach past a cell edge
        int ci0 = Math.floorDiv((int) Math.floor(i0 / (float) scale - padN), HydroNetwork.CELL);
        int ci1 = Math.floorDiv((int) Math.ceil((i0 + H) / (float) scale + padN), HydroNetwork.CELL);
        int cj0 = Math.floorDiv((int) Math.floor(j0 / (float) scale - padN), HydroNetwork.CELL);
        int cj1 = Math.floorDiv((int) Math.ceil((j0 + W) / (float) scale + padN), HydroNetwork.CELL);
        float[] s = null;
        for (int ci = ci0; ci <= ci1; ci++) {
            for (int cj = cj0; cj <= cj1; cj++) {
                RiverRouter.CellRivers cr = router.cell(ci, cj);
                for (RiverRouter.Reach r : cr.reaches) {
                    float reachN = (maxOf(r.halfWidth) + STRIP_MAX) / RES;
                    if ((r.maxI + reachN) * scale < i0 || (r.minI - reachN) * scale > i0 + H
                            || (r.maxJ + reachN) * scale < j0 || (r.minJ - reachN) * scale > j0 + W) continue;
                    for (int k = 0; k + 1 < r.n; k++) {
                        float ai = r.i[k], aj = r.j[k], bi = r.i[k + 1], bj = r.j[k + 1];
                        float hwMax = Math.max(r.halfWidth[k], r.halfWidth[k + 1]);
                        float lim = (hwMax + strip(hwMax)) / RES;   // native px
                        int y0 = Math.max(0, (int) Math.floor((Math.min(ai, bi) - lim) * scale) - i0);
                        int y1 = Math.min(H, (int) Math.ceil((Math.max(ai, bi) + lim) * scale) - i0 + 1);
                        int x0 = Math.max(0, (int) Math.floor((Math.min(aj, bj) - lim) * scale) - j0);
                        int x1 = Math.min(W, (int) Math.ceil((Math.max(aj, bj) + lim) * scale) - j0 + 1);
                        if (y0 >= y1 || x0 >= x1) continue;
                        float di = bi - ai, dj = bj - aj;
                        float l2 = di * di + dj * dj;
                        for (int y = y0; y < y1; y++) {
                            float pi = (i0 + y + 0.5f) / scale;
                            for (int x = x0; x < x1; x++) {
                                float pj = (j0 + x + 0.5f) / scale;
                                float t = l2 > 0f ? ((pi - ai) * di + (pj - aj) * dj) / l2 : 0f;
                                t = Math.max(0f, Math.min(1f, t));
                                float qi = ai + t * di - pi, qj = aj + t * dj - pj;
                                float d = (float) Math.sqrt(qi * qi + qj * qj) * RES;
                                float hw = Math.max(r.halfWidth[k] + (r.halfWidth[k + 1] - r.halfWidth[k]) * t, bm);
                                float out = d - hw;
                                float strip = strip(hw);
                                if (out >= strip) continue;
                                float v = out <= 0f ? 1f : 1f - out / strip;
                                if (s == null) s = new float[H * W];
                                int p = y * W + x;
                                if (v > s[p]) s[p] = v;
                            }
                        }
                    }
                }
            }
        }
        return s;
    }

    /**
     * Closed basins, blended bilinearly between drainage cell centres so their margins wander with
     * the ground rather than follow cell edges: {weight, floor}.
     */
    static float[][] basins(int H, int W, int i0, int j0, int scale, HydroNetwork hydro) {
        Map<Long, HydroNetwork.Cell> cells = new HashMap<>();
        float[] w = null, floor = null;
        for (int y = 0; y < H; y++) {
            float u = ((i0 + y + 0.5f) / scale) / HydroNetwork.CELL - 0.5f;
            int a0 = (int) Math.floor(u);
            float fa = u - a0;
            for (int x = 0; x < W; x++) {
                float v = ((j0 + x + 0.5f) / scale) / HydroNetwork.CELL - 0.5f;
                int b0 = (int) Math.floor(v);
                float fb = v - b0;
                float sw = 0f, sf = 0f;
                for (int da = 0; da <= 1; da++) {
                    for (int db = 0; db <= 1; db++) {
                        long key = ((long) (a0 + da) << 32) ^ ((b0 + db) & 0xffffffffL);
                        HydroNetwork.Cell c = cells.get(key);
                        if (c == null) {
                            c = hydro.cell(a0 + da, b0 + db);
                            cells.put(key, c);
                        }
                        if (!c.is(HydroNetwork.ENDORHEIC) || c.is(HydroNetwork.SEA)) continue;
                        float wt = (da == 0 ? 1f - fa : fa) * (db == 0 ? 1f - fb : fb);
                        sw += wt;
                        sf += wt * c.p5();
                    }
                }
                if (sw <= 0f) continue;
                if (w == null) {
                    w = new float[H * W];
                    floor = new float[H * W];
                }
                w[y * W + x] = sw;
                floor[y * W + x] = sf / sw;
            }
        }
        return w == null ? null : new float[][]{w, floor};
    }

    private static float maxOf(float[] a) {
        float m = 0f;
        for (float v : a) m = Math.max(m, v);
        return m;
    }
}

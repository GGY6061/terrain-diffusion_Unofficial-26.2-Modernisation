package com.github.xandergos.terraindiffusionmc.pipeline;

/**
 * Landform descriptors computed on the native-resolution elevation grid
 * (30 m pixels) with box filters:
 *
 * <ol start="0">
 *   <li>topographic position index at a small radius (ridge / hollow, metres),</li>
 *   <li>topographic position index at a large radius (valley floor / hill top, metres),</li>
 *   <li>local relief: elevation standard deviation within the large radius (metres),</li>
 *   <li>fraction of sea pixels (elevation &lt; 0) within the large radius.</li>
 * </ol>
 *
 * The output is laid out as (4, H, W) row-major, matching the input grid.
 * Pixels closer than the radius to the grid edge use a clipped window; callers
 * pad their request by {@link #PAD} so the cropped centre always has full windows.
 */
public final class LandformMetrics {
    /** Small TPI radius in native pixels (~180 m). */
    public static final int R_SMALL = 6;
    /** Large radius in native pixels (~960 m). */
    public static final int R_LARGE = 32;
    /** Padding (native pixels) a caller should add around the region of interest. */
    public static final int PAD = R_LARGE + 2;

    public static final int CHANNELS = 4;

    public static float[] compute(float[] elev, int H, int W) {
        int n = H * W;
        double[] sum = integral(elev, H, W, false, false);
        double[] sq = integral(elev, H, W, true, false);
        double[] seaCount = integral(elev, H, W, false, true);
        float[] out = new float[CHANNELS * n];
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                int idx = r * W + c;
                float e = elev[idx];
                double meanS = boxMean(sum, H, W, r, c, R_SMALL);
                double meanL = boxMean(sum, H, W, r, c, R_LARGE);
                double meanSqL = boxMean(sq, H, W, r, c, R_LARGE);
                double var = Math.max(0.0, meanSqL - meanL * meanL);
                out[idx] = (float) (e - meanS);
                out[n + idx] = (float) (e - meanL);
                out[2 * n + idx] = (float) Math.sqrt(var);
                out[3 * n + idx] = (float) boxMean(seaCount, H, W, r, c, R_LARGE);
            }
        }
        return out;
    }

    /** Summed-area table of size (H+1)*(W+1). */
    private static double[] integral(float[] a, int H, int W, boolean square, boolean seaIndicator) {
        int w1 = W + 1;
        double[] s = new double[(H + 1) * w1];
        for (int r = 0; r < H; r++) {
            double row = 0;
            for (int c = 0; c < W; c++) {
                double v = a[r * W + c];
                if (seaIndicator) v = v < 0 ? 1.0 : 0.0;
                else if (square) v = v * v;
                row += v;
                s[(r + 1) * w1 + c + 1] = s[r * w1 + c + 1] + row;
            }
        }
        return s;
    }

    private static double boxMean(double[] s, int H, int W, int r, int c, int rad) {
        int r0 = Math.max(0, r - rad), r1 = Math.min(H, r + rad + 1);
        int c0 = Math.max(0, c - rad), c1 = Math.min(W, c + rad + 1);
        int w1 = W + 1;
        double total = s[r1 * w1 + c1] - s[r0 * w1 + c1] - s[r1 * w1 + c0] + s[r0 * w1 + c0];
        return total / ((double) (r1 - r0) * (c1 - c0));
    }

    private LandformMetrics() {}
}

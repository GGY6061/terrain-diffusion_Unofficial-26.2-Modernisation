package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * L1 climate cells from the coarse terrain tensor (FINAL_ATMOSPHERE §7.3, §7.2, §5.10): regression of T on elevation
 * (T_sl, β), corrected seasonality → amplitude A, maritime index and coldest day, φ_eff, precipitation regime and peak
 * month, SST. Pure: the Minecraft side ({@code ClimateAtlas}, WP2) decodes {@code getPipelineCoarse} into a {@link Coarse}
 * window. Owner WP2: signatures frozen in B0, bodies are WP2's.
 */
public final class AtlasBuilder {
    private AtlasBuilder() {}

    /** A decoded coarse window, n×n cells, row-major (rows follow z), decoded as terrain_data.md §2.1. NaN = unknown. */
    public static final class Coarse {
        public final int n;
        public final double x0M, z0M, cellM;
        public final float[] elevM, p5M, tempC, tsdC, precipMm, cvPct, weight;

        public Coarse(int n, double x0M, double z0M, double cellM) {
            this.n = n;
            this.x0M = x0M;
            this.z0M = z0M;
            this.cellM = cellM;
            elevM = new float[n * n];
            p5M = new float[n * n];
            tempC = new float[n * n];
            tsdC = new float[n * n];
            precipMm = new float[n * n];
            cvPct = new float[n * n];
            weight = new float[n * n];
        }
    }

    /** Climate cells of the window's core ({@code margin} cells dropped on every side), row-major, (n − 2·margin)². */
    public static ClimateCell[] build(Coarse window, int margin) {
        throw new UnsupportedOperationException("WP2");
    }

    /** φ_eff = clamp(sqrt(max(0, 27.5 − (T_sl + 0.15·A))/0.0062), 3°, 72°) (§7.2). */
    public static float phiEff(double tSeaLevelC, double amplitudeK) {
        throw new UnsupportedOperationException("WP2");
    }

    /** Regime class of §5.10 ({@link ClimateCell#TROPICAL} … {@link ClimateCell#BLEND}). */
    public static int regime(double tMeanC, double pAnnualMm, double cvPct, double maritime, double amplitudeK) {
        throw new UnsupportedOperationException("WP2");
    }
}

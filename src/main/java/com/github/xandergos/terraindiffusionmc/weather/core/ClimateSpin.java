package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * Offline per-tile calibration (FINAL_ATMOSPHERE §5.10): Monte Carlo over 30-100 driver states per month through the
 * steady solves, giving ε per cell and month, the RH_crit offset for the wet-hour target and the climatological
 * modification means M̄* (N1 fix). Pure; seeded. Owner WP2: signatures frozen in B0, bodies are WP2's.
 */
public final class ClimateSpin {
    private ClimateSpin() {}

    /** Calibration of one tile: per month (index 0..11) a field in Grid2 order. */
    public static final class Result {
        public final Grid2 grid;
        public final float[][] eps = new float[12][], rhCritOffset = new float[12][], modMeanSK = new float[12][],
                modMeanQt = new float[12][], wetFraction = new float[12][], modelPrecipMm = new float[12][];

        public Result(Grid2 grid) {
            this.grid = grid;
            for (int m = 0; m < 12; m++) {
                eps[m] = grid.newField();
                rhCritOffset[m] = grid.newField();
                modMeanSK[m] = grid.newField();
                modMeanQt[m] = grid.newField();
                wetFraction[m] = grid.newField();
                modelPrecipMm[m] = grid.newField();
            }
        }
    }

    /** Wet-hour target f_wet = min(0.25, 0.012 + 0.075·(P/1000 mm)^0.8). */
    public static double wetHourTarget(double pAnnualMm) {
        throw new UnsupportedOperationException("WP2");
    }

    /** Calibrates the tile of {@code statics} against {@code climate} with {@code samplesPerMonth} driver states per month. */
    public static Result calibrate(RegionalKernel.Statics statics, ClimateSource climate, Driver driver, int samplesPerMonth,
                                   long seed) {
        throw new UnsupportedOperationException("WP2");
    }
}

package com.github.xandergos.terraindiffusionmc.weather.core;

import java.util.List;

/**
 * Convection (FINAL_ATMOSPHERE §5.6): CAPE/CIN of the BL parcel against the free-air profile, the trigger time, Lagrangian
 * {@link ConvCell}s (single, multicell, supercell) with children on gust fronts, intensity, hail and thunder, outflow
 * pools, lake- and sea-effect seeding and the Betts-Miller residual adjustment. Pure; seeded and deterministic.
 * Owner WP2: signatures frozen in B0, bodies are WP2's.
 */
public final class Convection {
    private Convection() {}

    /** One column for {@link #instability}. */
    public static final class Column {
        public float t2C, td2C, groundM;
        public float theta850K, gammaThetaKPerKm, zTropM, invBaseM, invDThetaK, rhFree;
    }

    /** Per-cell fields the cell step reads, in Grid2 order. A null array means 0. Nothing is modified. */
    public static final class Fields {
        public float[] capeJkg, cinJkg, wTrigMs, pwMm, freezingLevelM, groundM, shear06Ms;
        public float[] u850, v850, u500, v500;
    }

    /** out2 = {CAPE, CIN} in J/kg (CIN ≥ 0). */
    public static void instability(Column c, float[] out2) {
        throw new UnsupportedOperationException("WP2");
    }

    /** Initiation time τ_i = 600 s·exp(CIN/50)/(1 + (w_trig/0.3)²) in seconds; +∞ when CAPE ≤ 100 J/kg. */
    public static double triggerTime(double capeJkg, double cinJkg, double wTrigMs) {
        throw new UnsupportedOperationException("WP2");
    }

    /** Peak core rate R_peak = min(150, 8 + 0.035·CAPE·min(1, PW/35 mm)), mm/h. */
    public static float peakRate(double capeJkg, double pwMm) {
        throw new UnsupportedOperationException("WP2");
    }

    /** Hail: CAPE > 1200, freezing level < 4 km AGL, shear06 > 12 m/s and w_max = 0.5·sqrt(2·CAPE) > 20 m/s. */
    public static boolean hail(double capeJkg, double freezingLevelAglM, double shear06Ms) {
        throw new UnsupportedOperationException("WP2");
    }

    /** Thunder: cloud top above the −20 °C level and CAPE > 300 J/kg. */
    public static boolean thunder(double capeJkg, double cloudTopM, double minus20LevelM) {
        throw new UnsupportedOperationException("WP2");
    }

    /**
     * Advances the cells by dtSec (motion, life, outflow, children on gust fronts) and triggers new ones on the grid.
     *
     * @return a new immutable list; {@code cells} is not modified
     */
    public static List<ConvCell> step(Grid2 g, Fields f, List<ConvCell> cells, double tSec, double dtSec, long seed) {
        throw new UnsupportedOperationException("WP2");
    }
}

package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * Steady along-wind air-mass modification M* (FINAL_ATMOSPHERE §4.2): pseudo-time semi-Lagrangian sweeps of the
 * conserved S and QT along the BL wind, with sea/lake bulk fluxes, land relaxation, rain-out (latent foehn), isentropic
 * drawdown for Fr < 1 and blocking for Fr < 0.5. Pure. Owner WP2: signatures frozen in B0, bodies are WP2's.
 */
public final class Modification {
    private Modification() {}

    /** Per-cell inputs in Grid2 order. A null array means the documented default. Nothing is modified. */
    public static final class Input {
        public float[] sTargetK, qtTarget;      // inflow target S (K) and QT (kg/kg)
        public float[] uBl, vBl;                // BL wind, m/s
        public float[] blDepthM;                // mixing depth h, m (default 800)
        public float[] groundM;                 // cell-mean natural ground, m
        public float[] waterFraction;           // sea + lake fraction 0..1
        public float[] waterTempC;              // SST or LST, °C (NaN over land)
        public float[] landEqSK, landEqQt;      // land-surface equilibrium of the cell's daily mean
        public float[] rainOutMmH;              // precipitation removed from the column (orographic + frontal), mm/h
        public float[] nDry;                    // dry N for drawdown and blocking, s⁻¹ (default 0.01)
    }

    /** The modification departures M*_S (K) and M*_QT (kg/kg) in Grid2 order; also the warm start of the next solve. */
    public static final class Output {
        public final Grid2 grid;
        public final float[] modSK, modQt;

        public Output(Grid2 grid) {
            this.grid = grid;
            modSK = grid.newField();
            modQt = grid.newField();
        }
    }

    /** Solves M* over {@code g} with {@code sweeps} sweeps of {@code dTauS} pseudo-seconds (10-15 × 600 s), warm-started. */
    public static void solve(Grid2 g, Input in, int sweeps, double dTauS, Output out) {
        throw new UnsupportedOperationException("WP2");
    }
}

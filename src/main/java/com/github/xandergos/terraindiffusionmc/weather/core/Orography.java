package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * Orographic precipitation (FINAL_ATMOSPHERE §5.3): Smith-Barstad two-lag in real space as semi-Lagrangian pseudo-time
 * sweeps along the flow-level wind, with blocking ramp, seeder-feeder and snow spill-over; and the diagnostic capacity
 * form of {@code oro2.py} as a test oracle (O7). Pure. Owner WP2: signatures frozen in B0, bodies are WP2's.
 */
public final class Orography {
    private Orography() {}

    /** Per-cell inputs in Grid2 order. A null array means the documented default. Nothing is modified. */
    public static final class Input {
        public float[] groundM;          // cell-mean natural ground a.s.l. (h_eff is smoothed from it, σ 4.5 km)
        public float[] u, v;             // flow-level (BL-top) wind, m/s
        public float[] tCloudC;          // cloud-layer reference temperature for C_w, °C
        public float[] rhLift;           // saturation of the lifted air, 0..1
        public float[] nMoist;           // moist N, s⁻¹ (default 0.005)
        public float[] nDry;             // dry N for blocking, s⁻¹ (default 0.01)
        public float[] eps;              // precipitation efficiency ε (default 1)
        public float[] pAboveMmH;        // precipitation falling from above (seeder-feeder), mm/h (default 0)
        public float[] snowFraction;     // 0..1 share of snow (τ_f 1000 s rain .. 2500 s snow; default 0)
    }

    /** Results in Grid2 order; qc and qp also serve as the warm start of the next solve. */
    public static final class Output {
        public final Grid2 grid;
        public final float[] precipMmH, wOroMs, froude, qc, qp;

        public Output(Grid2 grid) {
            this.grid = grid;
            precipMmH = grid.newField();
            wOroMs = grid.newField();
            froude = grid.newField();
            qc = grid.newField();
            qp = grid.newField();
        }
    }

    /** Solves the steady orographic field over {@code g} with {@code sweeps} pseudo-time sweeps (Δτ 300 s), warm-started from out. */
    public static void solve(Grid2 g, Input in, int sweeps, Output out) {
        throw new UnsupportedOperationException("WP2");
    }

    /**
     * Test oracle: the diagnostic capacity form along a 1-D profile ({@code diag_proto/oro2.py run()}), η tied to Fr.
     *
     * @param xM             positions along the wind, m (increasing)
     * @param hM             ground at those positions, m
     * @param outPrecipMmH   precipitation at those positions, mm/h
     * @param outDryingFoehn {drying ratio, foehn warming K}
     */
    public static void capacityForm(double[] xM, double[] hM, double uMs, double t0C, double rh0, double[] outPrecipMmH,
                                    double[] outDryingFoehn) {
        throw new UnsupportedOperationException("WP2");
    }
}

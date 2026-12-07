package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * L3: one region's regional physics on 3 km cells (FINAL_ATMOSPHERE §4, §5, §7.5): targets and carried departures in
 * conserved S and QT, the steady solves ({@link Modification}, {@link Orography}), large-scale and frontal condensation,
 * rain-out, evaporation, {@link Convection}, precipitation type, force-restore SEB and BL, snow bands, soil bucket, lake
 * ice. It owns its arrays; {@link #publish} returns an immutable {@link RegionalView}. Pure (no Minecraft); one thread
 * at a time. Owner WP2: signatures frozen in B0, bodies are WP2's.
 */
public final class RegionalKernel {
    public static final double CELL_M = 3000.0, STEP_S = 5.0;

    /** Static per-cell inputs of a region in Grid2 order, filled by the caller (RegionalSim, or the harness). */
    public static final class Statics {
        public final Grid2 grid;
        public final float[] groundMeanM, groundP5M, groundMaxM, sigmaHM;   // natural ground statistics, m
        public final float[] seaFraction, lakeFraction, lakeDepthM;         // water; lake depth = fill depth, m
        public final float[] forestFraction, z0M, albedo;                   // surface

        public Statics(Grid2 grid) {
            this.grid = grid;
            groundMeanM = grid.newField();
            groundP5M = grid.newField();
            groundMaxM = grid.newField();
            sigmaHM = grid.newField();
            seaFraction = grid.newField();
            lakeFraction = grid.newField();
            lakeDepthM = grid.newField();
            forestFraction = grid.newField();
            z0M = grid.newField();
            albedo = grid.newField();
        }
    }

    private final Statics statics;
    private final ClimateSource climate;
    private final Driver driver;

    public RegionalKernel(Statics statics, ClimateSource climate, Driver driver) {
        this.statics = statics;
        this.climate = climate;
        this.driver = driver;
    }

    public Grid2 grid() { return statics.grid; }

    public Statics statics() { return statics; }

    public ClimateSource climate() { return climate; }

    public Driver driver() { return driver; }

    /** Initialises the state at weather time tSec and overworld clock {@code clock} (closed-form surface state, spin-up). */
    public void spinUp(double tSec, long clock) {
        throw new UnsupportedOperationException("WP2");
    }

    /** One step of dtSec (normally {@link #STEP_S}) to weather time tSec; {@code micro} supplies convergence and pools. */
    public void step(double tSec, long clock, double dtSec, MicroField micro) {
        throw new UnsupportedOperationException("WP2");
    }

    /** Clock jump: integrates the surface state (SWE, soil, ice, SST') over [fromSec, toSec] in ≤ 20 sub-steps, then re-spins. */
    public void catchUp(double fromSec, double toSec, long clockTo) {
        throw new UnsupportedOperationException("WP2");
    }

    /** An immutable view of the current state (source 2), stamped with {@code generation}. */
    public RegionalView publish(long generation) {
        throw new UnsupportedOperationException("WP2");
    }

    /** Copies a field ({@link FieldIds}, page or kernel id) into out (Grid2 order); false if the id is unknown. */
    public boolean field(short id, float[] out) {
        throw new UnsupportedOperationException("WP2");
    }
}

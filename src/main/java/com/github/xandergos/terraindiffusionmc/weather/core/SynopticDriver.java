package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * L2: the prescribed synoptic driver (FINAL_ATMOSPHERE §5.1): lows, highs and fronts as pure functions of (x, z, t)
 * from a seeded epoch lattice, translation ≤ 15 m/s, seasonal genesis and storm track, red-noise slow modes and the
 * Markov regime (X3), and {@code /weather} as a physical forcing. Thread-safe and deterministic.
 * Owner WP2: signatures frozen in B0, bodies are WP2's.
 */
public final class SynopticDriver implements Driver {
    private final long seed;
    private final ClimateSource climate;

    public SynopticDriver(long seed, ClimateSource climate) {
        this.seed = seed;
        this.climate = climate;
    }

    public long seed() { return seed; }

    public ClimateSource climate() { return climate; }

    @Override
    public void sample(double xM, double zM, double tSec, double doy, DriverSample out) {
        throw new UnsupportedOperationException("WP2");
    }

    @Override
    public void setForcing(int kind, double tStartSec, double tEndSec) {
        throw new UnsupportedOperationException("WP2");
    }

    @Override
    public long epoch() {
        throw new UnsupportedOperationException("WP2");
    }
}

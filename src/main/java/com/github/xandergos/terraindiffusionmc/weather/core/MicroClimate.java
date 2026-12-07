package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * L5 micro-climate per fine cell (FINAL_ATMOSPHERE §6.2-6.7): heat-deficit cold pools and thermal belts, slope and
 * valley winds, channelling, gap winds, downslope windstorms, sea/land/lake breezes and coastal DTR, aspect, canopy,
 * water, sub-cell snow, fog, blowing snow, rime and hoar, all zero-mean per L3 cell. Pure; the engine
 * ({@code MicroEngine}, WP3) owns the tiles and states. Owner WP3: signatures frozen in B0, bodies are WP3's.
 */
public final class MicroClimate {
    private MicroClimate() {}

    /** Prognostic state of one tile in its Grid2 order (heat deficits, labels with hysteresis, slew-limited dT2). */
    public static final class State {
        public final Grid2 grid;
        public final float[] heatDeficitJm2, poolDeltaK, dT2K, fog, snowFactor;
        public final byte[] label;       // 0 open, 1 pool, 2 belt (with hysteresis)
        public double weatherTime;

        public State(Grid2 grid) {
            this.grid = grid;
            heatDeficitJm2 = grid.newField();
            poolDeltaK = grid.newField();
            dT2K = grid.newField();
            fog = grid.newField();
            snowFactor = grid.newField();
            label = new byte[grid.size()];
        }
    }

    /** Advances a tile's state by dtSec of weather time to tSec, on the regional view and the overworld clock. */
    public static void step(TerrainIndices.Tile tile, State state, RegionalView regional, long clock, double tSec, double dtSec) {
        throw new UnsupportedOperationException("WP3");
    }

    /** The micro terms at (xM, zM) on top of the regional sample {@code r} (source 1); neutral outside the tile. */
    public static void sample(TerrainIndices.Tile tile, State state, RegionalSample r, long clock, double xM, double zM,
                              MicroSample out) {
        throw new UnsupportedOperationException("WP3");
    }
}

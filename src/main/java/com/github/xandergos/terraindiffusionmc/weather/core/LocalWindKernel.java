package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * The block-scale ring scan over NATURAL terrain (FINAL_ATMOSPHERE §3.2 items 4-5, §3.3): upwind horizon, Jackson-Hunt
 * speed-up from the block part, shelter, valley axis, block TPI, canopy top. Scales ≥ 8 blocks only; walls, roofs and
 * buildings are the sibling's (test W5). Pure; the Minecraft side ({@code LocalWind}, WP1) supplies the heights.
 * Owner WP1: signatures frozen in B0, bodies are WP1's.
 */
public final class LocalWindKernel {
    private LocalWindKernel() {}

    /** Natural ground of block columns: the tile heightmap, else MOTION_BLOCKING_NO_LEAVES (then {@link #natural()} false). */
    public interface Heights {
        /** Block y of the natural ground surface of column (bx, bz); NaN where unknown. */
        float groundY(int bx, int bz);

        /** True when the heights are natural terrain (tile heightmap), false for the live-heightmap fallback. */
        boolean natural();

        /** Block y of the canopy top over column (bx, bz); NaN where there is no canopy or it is unknown. */
        default float canopyTopY(int bx, int bz) { return Float.NaN; }
    }

    /**
     * Scans the rings around block position (bx, by, bz) for the open-air wind (windU, windV) and fills {@code out}
     * ({@code out.valid} false when too few heights are known).
     */
    public static void scan(Heights h, double bx, double by, double bz, float windU, float windV, double mpb, int seaLevelY,
                            PointTerrain out) {
        throw new UnsupportedOperationException("WP1");
    }
}

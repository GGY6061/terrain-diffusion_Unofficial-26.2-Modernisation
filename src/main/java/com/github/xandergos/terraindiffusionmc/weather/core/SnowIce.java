package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * How the L3 snow and ice state is applied to blocks (FINAL_ATMOSPHERE §7.5, §7.6): snow layers that follow the snow
 * depth, still-water ice, river ice. Pure rules; the world hooks ({@code WorldHooks}, WP1) apply them.
 * Owner WP1: signatures frozen in B0, bodies are WP1's.
 */
public final class SnowIce {
    private SnowIce() {}

    /**
     * Snow layers a column should carry: 0 below 2 cm of snow depth, else
     * {@code clamp(1 + floor(depthM / (mpb / 8)), 1, maxLayers)}.
     */
    public static int targetLayers(double snowDepthM, double mpb, int maxLayers) {
        throw new UnsupportedOperationException("WP1");
    }

    /**
     * Whether still water of a {@link WaterKind} (ordinal) is frozen: LAKE or SEA with ice ≥ 5 cm; RIVER only through
     * the river owner's flow-strength accessor ({@code riverStrength} NaN = no accessor: never).
     */
    public static boolean frozen(byte waterKind, double iceThicknessM, double riverStrength) {
        throw new UnsupportedOperationException("WP1");
    }

    /** Whether ice of this thickness bears a player (≥ 10 cm). */
    public static boolean standable(double iceThicknessM) {
        throw new UnsupportedOperationException("WP1");
    }
}

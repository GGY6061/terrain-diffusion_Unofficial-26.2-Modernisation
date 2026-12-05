package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;

/**
 * Converts pipeline elevation (metres) to Minecraft block Y.
 *
 * <p>Land is linear: one block per {@code 30 / scale} metres above sea level. The sea floor
 * is square-root compressed (11 km of ocean is about 100 blocks), whatever the scale.
 *
 * <p>Minecraft allows at most 4064 blocks of height and a top of Y 2031. Scales 1 to 6 keep
 * the vanilla sea level of 63. At scales 7 and 8, 10 km of relief is more than the 1968 blocks
 * above Y 63, so those worlds lower the sea level instead:
 * <pre>
 *   scale  m/block  sea level  build range       10 km peak at
 *   1-6    30..5    63         -64 .. up to 2031  (scale 6: 2063, softly capped)
 *   7      4.29     -320       -448 .. 2031       2013
 *   8      3.75     -656       -784 .. 2031       2010
 * </pre>
 * The bottom stays 128 blocks below sea level, as in vanilla, and absolute height anchors
 * (ores, caves, deepslate, ancient cities) are shifted by the same amount, see
 * {@link SeaLevelShift}.
 *
 * <p>Anything that would rise above the build limit is compressed smoothly into the top
 * {@value #SOFT_CAP_BAND} blocks instead of being cut off flat.
 */
public class HeightConverter {
    public static final int VANILLA_SEA_LEVEL = 63;
    private static final short MAX_PIPELINE_METERS = 10_000;
    /** Height of the band below the build limit into which higher terrain is compressed. */
    private static final int SOFT_CAP_BAND = 96;
    private static final int UNSET = Integer.MIN_VALUE;

    /** Sea level and highest buildable Y of the loaded world; UNSET outside a world. */
    private static volatile int worldSeaLevel = UNSET;
    private static volatile int worldMaxY = UNSET;

    /** Default sea level of a world created at the given scale. */
    public static int defaultSeaLevelForScale(int configuredScale) {
        return switch (WorldScaleManager.clampScale(configuredScale)) {
            case 7 -> -320;
            case 8 -> -656;
            default -> VANILLA_SEA_LEVEL;
        };
    }

    /** Default highest buildable Y of a world created at the given scale (from its dimension type). */
    public static int defaultMaxYForScale(int configuredScale) {
        return switch (WorldScaleManager.clampScale(configuredScale)) {
            case 1 -> 399;
            case 2 -> 735;
            case 3 -> 1071;
            case 4 -> 1407;
            case 5 -> 1743;
            default -> 2031;
        };
    }

    /** Called when the overworld loads, with the generator's real sea level and build limit. */
    public static void setWorldLimits(int seaLevel, int maxY) {
        worldSeaLevel = seaLevel;
        worldMaxY = maxY;
    }

    public static void clearWorldLimits() {
        worldSeaLevel = UNSET;
        worldMaxY = UNSET;
    }

    /** Sea level used for the current world (or the scale default outside a world). */
    public static int seaLevel() {
        int s = worldSeaLevel;
        return s != UNSET ? s : defaultSeaLevelForScale(WorldScaleManager.getCurrentScale());
    }

    private static int seaLevelFor(int configuredScale) {
        int s = worldSeaLevel;
        return s != UNSET && configuredScale == WorldScaleManager.getCurrentScale()
                ? s : defaultSeaLevelForScale(configuredScale);
    }

    private static int maxYFor(int configuredScale) {
        int m = worldMaxY;
        return m != UNSET && configuredScale == WorldScaleManager.getCurrentScale()
                ? m : defaultMaxYForScale(configuredScale);
    }

    private static float getResolutionForScale(int configuredScale) {
        return WorldPipelineModelConfig.nativeResolution() / WorldScaleManager.clampScale(configuredScale);
    }

    public static int convertToMinecraftHeight(short meters) {
        return convertToMinecraftHeight(meters, WorldScaleManager.getCurrentScale());
    }

    public static int convertToMinecraftHeight(short meters, int configuredScale) {
        int baseY;
        float resolution = getResolutionForScale(configuredScale);

        if (meters >= 0) {
            baseY = (int) (meters / resolution);
        } else {
            baseY = (int) (-Math.sqrt(Math.abs(meters) + 10) + Math.sqrt(10.0)) - 1;
        }

        int sea = seaLevelFor(configuredScale);
        int y = baseY + sea;
        int maxY = maxYFor(configuredScale);
        int knee = maxY - SOFT_CAP_BAND;
        // only worlds whose full 10 km range does not fit are compressed; others stay exactly linear
        if (y > knee && sea + (int) (MAX_PIPELINE_METERS / resolution) > maxY) {
            // smooth, monotonic roll-off: peaks approach the build limit but never pass it
            y = knee + (int) Math.floor((SOFT_CAP_BAND - 4) * Math.tanh((y - knee) / (double) (SOFT_CAP_BAND - 4)));
        }
        return y;
    }

    /**
     * Returns the highest generated block Y expected from pipeline output for a given scale.
     */
    public static int getMaxGeneratedYForScale(int configuredScale) {
        return convertToMinecraftHeight(MAX_PIPELINE_METERS, configuredScale);
    }
}

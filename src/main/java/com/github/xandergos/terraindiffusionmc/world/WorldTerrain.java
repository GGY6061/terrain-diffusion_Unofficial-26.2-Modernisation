package com.github.xandergos.terraindiffusionmc.world;

/**
 * How a world turns the model's 30 m elevation into blocks, fixed when the world is created and
 * kept in {@link WorldScaleSettingsState}, so chunks generated later always join the ones already
 * there.
 *
 * <ul>
 *   <li>{@link #BILINEAR} (1): bilinear upsampling. Level lines bend at every model pixel edge, so
 *   coastlines and lake shores show steps one model pixel long (the scale in blocks). Worlds made
 *   before version 2 keep it.</li>
 *   <li>{@link #BICUBIC} (2): Catmull-Rom upsampling, smooth across model pixels: coastlines are
 *   smooth curves. New worlds get it.</li>
 * </ul>
 */
public final class WorldTerrain {
    public static final int BILINEAR = 1, BICUBIC = 2;
    public static final int CURRENT = BICUBIC;

    private static volatile int version = CURRENT;

    private WorldTerrain() {
    }

    public static int version() {
        return version;
    }

    /** Whether elevation is upsampled smoothly (bicubic) in the current world. */
    public static boolean smoothUpsampling() {
        return version >= BICUBIC;
    }

    /**
     * Sets the current world's terrain version.
     *
     * @return true if it changed (terrain caches must then be dropped)
     */
    public static boolean set(int v) {
        int next = Math.max(BILINEAR, Math.min(CURRENT, v));
        boolean changed = next != version;
        version = next;
        return changed;
    }
}

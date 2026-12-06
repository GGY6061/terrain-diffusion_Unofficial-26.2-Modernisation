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
 *   smooth curves.</li>
 *   <li>{@link #NATURAL_RIVERS} (3): bicubic, and rivers as made since then: smooth bends, cut a
 *   little into their valley floor, deeper and wider downstream, with shaped beds (pools, point
 *   bars, braided reaches), natural banks and deltas, and nearly all reaching the sea. Worlds made
 *   before keep their rivers, so new chunks join the old.</li>
 *   <li>{@link #RIVER_HIERARCHY} (4): as 3, and a fuller river network: rivers begin further up
 *   their valleys and small streams run down side valleys into them, so streams feed tributaries
 *   that feed wide main rivers; channels are wider, and the largest rivers hundreds of metres
 *   across; a river carries the water of its whole basin up to 4000 km upstream, however many
 *   drainage regions the basin spans (before, water from beyond one region's window, a few
 *   hundred km away, was lost; see {@code HydroNetwork}); a river runs on across low marshy
 *   ground to the open sea instead of stopping at the first patch below sea level; where a
 *   ridge bars its only way on it cuts a gorge through it (a water gap) rather than ending in a
 *   lake and rising again beyond; the sea floor is never raised into land by a river's banks;
 *   where two rivers meet the point between them is worn down to a bar and the bed below is
 *   scoured deeper; beds and banks are dressed by current, depth and climate (see
 *   {@code RiverbedFeature}), and no trees grow in the channel. New worlds get it.</li>
 * </ul>
 */
public final class WorldTerrain {
    public static final int BILINEAR = 1, BICUBIC = 2, NATURAL_RIVERS = 3, RIVER_HIERARCHY = 4;
    public static final int CURRENT = RIVER_HIERARCHY;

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

    /** Whether rivers are made the way worlds since terrain version 3 make them. */
    public static boolean naturalRivers() {
        return version >= NATURAL_RIVERS;
    }

    /** Whether rivers are made the way worlds since terrain version 4 make them. */
    public static boolean riverHierarchy() {
        return version >= RIVER_HIERARCHY;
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

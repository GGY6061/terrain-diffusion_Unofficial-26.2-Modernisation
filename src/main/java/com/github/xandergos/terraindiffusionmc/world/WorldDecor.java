package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;

/**
 * Which generation of ground decorations and tree shapes a world uses, fixed when the world is created
 * and kept in {@link WorldScaleSettingsState} (like {@link WorldTerrain}), so chunks generated later
 * in a world made before keep looking like the chunks already there.
 *
 * <ul>
 *   <li>{@link #CLASSIC} (0): worlds made before: no ground decorations, the old palm and bald cypress
 *   shapes, no columnar cypresses or beach palms.</li>
 *   <li>{@link #DECOR_V1} (1): pebbles, rocks, boulders, sticks, pinecones, shells, driftwood and bones
 *   on the ground and river beds (unless switched off with the {@code groundDecorations} config key),
 *   palms with fronds, columnar and bald cypresses. New worlds get it.</li>
 * </ul>
 */
public final class WorldDecor {
    public static final int CLASSIC = 0, DECOR_V1 = 1;
    public static final int CURRENT = DECOR_V1;

    private static volatile int version = CURRENT;

    private WorldDecor() {
    }

    public static int version() {
        return version;
    }

    /** Whether trees take the shapes made since decor version 1 (palms with fronds, cypresses). */
    public static boolean newTrees() {
        return version >= DECOR_V1;
    }

    /** Whether ground decorations are placed in chunks generated now. */
    public static boolean groundDecorations() {
        return version >= DECOR_V1 && TerrainDiffusionConfig.groundDecorations();
    }

    public static void set(int v) {
        version = Math.max(CLASSIC, Math.min(CURRENT, v));
    }
}

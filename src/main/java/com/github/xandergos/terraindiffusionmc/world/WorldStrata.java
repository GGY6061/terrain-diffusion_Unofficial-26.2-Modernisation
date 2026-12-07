package com.github.xandergos.terraindiffusionmc.world;

/**
 * Which generation of bedrock geology (rock layers, see
 * {@link com.github.xandergos.terraindiffusionmc.worldgen.Geology}) a world uses, fixed when the world
 * is created and kept in {@link WorldScaleSettingsState} (like {@link WorldDecor}), so chunks generated
 * later in a world made before keep matching the chunks already there.
 *
 * <ul>
 *   <li>{@link #CLASSIC} (0): worlds made before: layered cover almost everywhere, beds that follow
 *   the smoothed elevation, the same stripes on every cliff and scree slope.</li>
 *   <li>{@link #FOLDED} (1): beds tilted and folded (regional dips, fold belts, a small wobble);
 *   crystalline cores (gneiss, granite domes) in about half of the high ranges and in shields; massive
 *   lobed volcanic piles; full banding only on steep faces, plainer weathered rock on moderate
 *   slopes and fewer outcrops in scree. New worlds get it.</li>
 * </ul>
 */
public final class WorldStrata {
    public static final int CLASSIC = 0, FOLDED = 1;
    public static final int CURRENT = FOLDED;

    private static volatile int version = CURRENT;

    private WorldStrata() {
    }

    public static int version() {
        return version;
    }

    /** Whether chunks generated now use the folded strata and rock characters of version 1. */
    public static boolean folded() {
        return version >= FOLDED;
    }

    public static void set(int v) {
        version = Math.max(CLASSIC, Math.min(CURRENT, v));
    }
}

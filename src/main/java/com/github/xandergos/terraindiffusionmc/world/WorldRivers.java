package com.github.xandergos.terraindiffusionmc.world;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Per-world switch for rivers and lakes.
 *
 * <p>Off, no river or lake is carved and no river water is placed, so there is no current
 * either, and the classifier puts no riverside forest along them. Closed basins keep their
 * salt flats, which follow the climate, not the rivers. The choice is made on the
 * world-creation screen, persisted in {@link WorldScaleSettingsState} and applied when the
 * server starts. Worlds made before the switch existed have rivers.
 */
public final class WorldRivers {
    private static volatile boolean enabled = true;
    private static final AtomicReference<Boolean> PENDING = new AtomicReference<>();

    private WorldRivers() {
    }

    /** Whether the current world has rivers and lakes. */
    public static boolean enabled() {
        return enabled;
    }

    /**
     * Sets whether the current world has rivers.
     *
     * @return true if that changed (terrain caches must then be dropped)
     */
    public static boolean set(boolean on) {
        boolean changed = on != enabled;
        enabled = on;
        return changed;
    }

    // ---- world-creation handoff (client and integrated server share the JVM) ----

    public static void setPending(boolean on) {
        PENDING.set(on);
    }

    /** The choice made on the creation screen, or null when it was never confirmed. */
    public static Boolean peekPending() {
        return PENDING.get();
    }

    /** The pending choice, or on when none was made. */
    public static boolean pendingOrDefault() {
        Boolean p = PENDING.get();
        return p == null || p;
    }

    /** Returns and clears the pending choice; null when nothing was chosen. */
    public static Boolean consumePending() {
        return PENDING.getAndSet(null);
    }
}

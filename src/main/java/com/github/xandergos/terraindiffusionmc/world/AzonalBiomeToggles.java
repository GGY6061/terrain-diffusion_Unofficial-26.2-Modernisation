package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.worldgen.TDBiome;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Per-world switches for the azonal and geological biomes.
 *
 * <p>A disabled biome is never returned by the classifier: the pixel falls through to the
 * next rule (tree line, then the zonal climate biome), so the land underneath is still
 * classified sensibly. The choice is made on the world-creation screen, persisted in
 * {@link WorldScaleSettingsState} and applied when the overworld loads.
 */
public final class AzonalBiomeToggles {
    /** The biomes the world-creation screen offers to switch off, in display order. */
    public static final List<TDBiome> TOGGLEABLE = List.of(
            TDBiome.GEOTHERMAL_FIELDS,
            TDBiome.BASALT_PLAINS,
            TDBiome.LAVA_TUBES,
            TDBiome.RIPARIAN_FOREST,
            TDBiome.ALLUVIAL_FAN,
            TDBiome.BADLANDS,
            TDBiome.SLOT_CANYONS,
            TDBiome.KARST_STONE_FOREST,
            TDBiome.SALT_FLATS,
            TDBiome.INSELBERGS);

    private static volatile boolean[] disabled = new boolean[TDBiome.values().length];
    /** Bumped on every change; part of the terrain cache key, since tiles carry biome ids. */
    private static volatile int version;
    private static final AtomicReference<Set<TDBiome>> PENDING = new AtomicReference<>();

    private AzonalBiomeToggles() {
    }

    /** Changes whenever the set of disabled biomes changes. */
    public static int version() {
        return version;
    }

    /** Whether the classifier may produce this biome in the current world. */
    public static boolean enabled(TDBiome biome) {
        return !disabled[biome.ordinal()];
    }

    /** The biomes switched off in the current world. */
    public static Set<TDBiome> disabledSet() {
        EnumSet<TDBiome> out = EnumSet.noneOf(TDBiome.class);
        boolean[] d = disabled;
        for (TDBiome b : TDBiome.values()) if (d[b.ordinal()]) out.add(b);
        return out;
    }

    /**
     * Sets the biomes switched off for the current world. Only toggleable biomes are taken.
     *
     * @return true if the set changed (classifier caches must then be dropped)
     */
    public static boolean setDisabled(Collection<TDBiome> biomes) {
        boolean[] next = new boolean[TDBiome.values().length];
        for (TDBiome b : biomes) if (TOGGLEABLE.contains(b)) next[b.ordinal()] = true;
        boolean changed = !java.util.Arrays.equals(next, disabled);
        disabled = next;
        if (changed) version++;
        return changed;
    }

    // ---- world-creation handoff (client and integrated server share the JVM) ----

    public static void setPending(Collection<TDBiome> biomes) {
        EnumSet<TDBiome> s = EnumSet.noneOf(TDBiome.class);
        for (TDBiome b : biomes) if (TOGGLEABLE.contains(b)) s.add(b);
        PENDING.set(s);
    }

    /** The pending selection, or an empty set when the screen was never confirmed. */
    public static Set<TDBiome> getPendingOrEmpty() {
        Set<TDBiome> s = PENDING.get();
        EnumSet<TDBiome> out = EnumSet.noneOf(TDBiome.class);
        if (s != null) out.addAll(s);
        return out;
    }

    /** Returns and clears the pending selection; null when nothing was chosen. */
    public static Set<TDBiome> consumePending() {
        return PENDING.getAndSet(null);
    }

    // ---- persistence helpers ----

    public static List<String> toKeys(Collection<TDBiome> biomes) {
        List<String> out = new ArrayList<>();
        for (TDBiome b : biomes) out.add(b.path);
        return out;
    }

    public static Set<TDBiome> fromKeys(Collection<String> keys) {
        EnumSet<TDBiome> out = EnumSet.noneOf(TDBiome.class);
        for (String k : keys) {
            for (TDBiome b : TOGGLEABLE) {
                if (b.path.equals(k)) out.add(b);
            }
        }
        return out;
    }
}

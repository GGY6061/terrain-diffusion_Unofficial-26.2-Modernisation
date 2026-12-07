package com.github.xandergos.terraindiffusionmc.world;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Per-world continent size: how large the land masses are.
 *
 * <p>The coarse model draws land where the synthetic elevation hint says so. A lower hint
 * frequency gives larger land masses, and a stronger hint (higher conditioning SNR) makes the
 * model follow it more closely, so the land stays whole instead of breaking into islands.
 * The climate hint is stretched too (less than the land), so climate zones grow with the
 * continents. The model was trained with conditioning SNRs from e^-5 to e^5, so every value
 * here is well inside what it knows.
 *
 * <p>The values are multipliers on {@code world_pipeline_config.json}; {@link #DEFAULT} multiplies
 * by exactly 1, so it is the original Terrain Diffusion terrain, bit for bit. The choice is made
 * on the world-creation screen, saved in {@link WorldScaleSettingsState} ({@code continent_size})
 * and applied when the server starts. Worlds made before the option existed are {@link #DEFAULT}.
 */
public enum ContinentSize {
    /** Smaller land: many islands and small land masses. */
    ARCHIPELAGO("archipelago", 1.6f, 1.0f, 1.0f, 0f, false),
    /** The original Terrain Diffusion terrain. */
    DEFAULT("default", 1.0f, 1.0f, 1.0f, 0f, false),
    /** Larger land masses, broader climate zones. */
    CONTINENTAL("continental", 0.5f, 2.0f, 0.7f, 0f, false),
    /** Very large land masses, very broad climate zones. */
    SUPERCONTINENT("supercontinent", 0.25f, 2.4f, 0.5f, 0f, false),
    /**
     * Earth-like: separate continents 5,000-10,000 km across in a wide ocean, about 29% land.
     * The land hint is a field of separate continents ({@code ContinentField}) instead of noise,
     * moved down by {@link #seaShift} so the land share falls to Earth's. Its SNR is lower than
     * Supercontinent's: under a stronger hint the model raises scattered islands and shallows all
     * over the wide oceans of this field (measured: x2.4 put land on 4% of hinted deep ocean, x1.6
     * on 0.4%).
     */
    EARTH("earth", 1.0f, 1.6f, 0.35f, 0.16f, true);

    /** Saved name, also the suffix of the language keys. */
    public final String id;
    /** Multiplier on the land (elevation) hint frequency. */
    public final float elevationFrequency;
    /** Multiplier on the land hint's conditioning SNR. */
    public final float elevationSnr;
    /** Multiplier on the climate hints' frequency (temperature, precipitation and their seasonality). */
    public final float climateFrequency;
    /**
     * Share of the land hint moved below sea level (see {@code SyntheticMapFactory}); 0 keeps the
     * hint's real land share (~42% before the model).
     */
    public final float seaShift;
    /**
     * Whether the land hint is a field of separate continents (cells with ocean between them,
     * a few joined) instead of noise; {@link #elevationFrequency} is then unused.
     */
    public final boolean continentCells;

    ContinentSize(String id, float elevationFrequency, float elevationSnr, float climateFrequency, float seaShift,
                  boolean continentCells) {
        this.id = id;
        this.elevationFrequency = elevationFrequency;
        this.elevationSnr = elevationSnr;
        this.climateFrequency = climateFrequency;
        this.seaShift = seaShift;
        this.continentCells = continentCells;
    }

    /** The hint frequency multipliers of the five conditioning channels, starting from the configured ones. */
    public float[] frequencyMult(float[] configured) {
        float[] f = configured.clone();
        f[0] *= elevationFrequency;
        for (int ch = 1; ch < f.length; ch++) f[ch] *= climateFrequency;
        return f;
    }

    /** The conditioning SNRs of the five channels, starting from the configured ones. */
    public float[] condSnr(float[] configured) {
        float[] s = configured.clone();
        s[0] *= elevationSnr;
        return s;
    }

    /** The size saved under {@code id}, or null when the id is not one of these. */
    public static ContinentSize byIdOrNull(String id) {
        for (ContinentSize c : values()) if (c.id.equals(id)) return c;
        return null;
    }

    /** The size saved under {@code id}; {@link #DEFAULT} (with a warning) for anything unknown. */
    public static ContinentSize byId(String id) {
        ContinentSize c = byIdOrNull(id);
        if (c != null) return c;
        org.slf4j.LoggerFactory.getLogger("terrain-diffusion-mc").warn(
                "Terrain Diffusion: unknown continent size '{}' in the world settings; generating with '{}'. "
                        + "The saved value is kept.", id, DEFAULT.id);
        return DEFAULT;
    }

    // ---- the current world's size ----

    private static volatile ContinentSize current = DEFAULT;
    private static final AtomicReference<ContinentSize> PENDING = new AtomicReference<>();

    /** The current world's continent size. */
    public static ContinentSize current() {
        return current;
    }

    /** Sets the current world's continent size; true if that changed. */
    public static boolean set(ContinentSize size) {
        boolean changed = size != current;
        current = size;
        return changed;
    }

    // ---- world-creation handoff (client and integrated server share the JVM) ----

    public static void setPending(ContinentSize size) {
        PENDING.set(size);
    }

    /** The choice made on the creation screen, or {@link #DEFAULT} when none was made. */
    public static ContinentSize pendingOrDefault() {
        ContinentSize p = PENDING.get();
        return p != null ? p : DEFAULT;
    }

    /** Forgets the pending choice (a fresh world-creation screen starts from {@link #DEFAULT}). */
    public static void clearPending() {
        PENDING.set(null);
    }

    /** Returns and clears the pending choice; null when nothing was chosen. */
    public static ContinentSize consumePending() {
        return PENDING.getAndSet(null);
    }
}

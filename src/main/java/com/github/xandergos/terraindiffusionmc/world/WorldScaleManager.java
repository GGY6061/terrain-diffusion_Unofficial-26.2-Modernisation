package com.github.xandergos.terraindiffusionmc.world;

import net.minecraft.server.level.ServerLevel;

/**
 * Runtime access for world-scoped terrain scale.
 */
public final class WorldScaleManager {
    public static final int DEFAULT_SCALE = 2;
    private static final int MIN_SCALE = 1;
    /** Highest scale offered on the world-creation screen; 8 is experimental. */
    public static final int MAX_SCALE = 8;
    /** Scales above this lower the sea level and need their own dimension type and noise settings. */
    public static final int MAX_STANDARD_SCALE = 6;
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("terrain-diffusion-mc");

    private static volatile int currentScale = DEFAULT_SCALE;

    private WorldScaleManager() {
    }

    /**
     * Loads or creates per-world scale settings and sets the active runtime value.
     *
     * <p>If the world has no explicit stored scale yet, this applies pending
     * world-creation selection when present, otherwise falls back to {@value #DEFAULT_SCALE}.
     *
     * <p>26.1 migration: {@code ServerWorld} → {@link ServerLevel},
     * {@code getPersistentStateManager().getOrCreate(TYPE)} →
     * {@code getDataStorage().computeIfAbsent(TYPE)} ({@code DimensionDataStorage}
     * was renamed to {@code SavedDataStorage} and exposed on both the server and
     * the level).
     */
    public static void initializeForWorld(ServerLevel serverWorld) {
        WorldScaleSettingsState worldScaleSettingsState = serverWorld.getDataStorage()
                .computeIfAbsent(WorldScaleSettingsState.TYPE);

        if (!worldScaleSettingsState.hasExplicitScale()) {
            Integer pendingScale = WorldScaleSelectionState.consumePendingScale();
            Integer typeScale = scaleFromDimensionType(serverWorld);
            int resolvedScale = pendingScale != null ? pendingScale : typeScale != null ? typeScale : DEFAULT_SCALE;
            worldScaleSettingsState.setScale(resolvedScale);
            // a new world: take the biome switches chosen on the creation screen
            java.util.Set<com.github.xandergos.terraindiffusionmc.worldgen.TDBiome> pendingDisabled =
                    AzonalBiomeToggles.consumePending();
            if (pendingDisabled != null) {
                worldScaleSettingsState.setDisabledBiomes(AzonalBiomeToggles.toKeys(pendingDisabled));
            }
        } else {
            AzonalBiomeToggles.consumePending();
        }

        currentScale = clampScale(worldScaleSettingsState.getScale());
        int seaLevel = serverWorld.getChunkSource().getGenerator().getSeaLevel();
        HeightConverter.setWorldLimits(seaLevel, serverWorld.getMaxY());
        if (seaLevel > HeightConverter.defaultSeaLevelForScale(currentScale)) {
            LOGGER.warn("Terrain Diffusion: scale {} expects sea level {} but this world's generator uses {}; "
                            + "the highest peaks will be compressed under the build limit (Y {}).",
                    currentScale, HeightConverter.defaultSeaLevelForScale(currentScale), seaLevel, serverWorld.getMaxY());
        }
        if (AzonalBiomeToggles.setDisabled(AzonalBiomeToggles.fromKeys(worldScaleSettingsState.getDisabledBiomes()))) {
            com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider.clearCache();
        }
    }

    /**
     * The scale named by the overworld's dimension type ({@code terrain_diffusion_scale_N}),
     * used when no scale was stored or chosen (e.g. a world made by a dedicated server).
     */
    private static Integer scaleFromDimensionType(ServerLevel serverWorld) {
        return serverWorld.dimensionTypeRegistration().unwrapKey().map(key -> {
            String path = key.identifier().getPath();
            if (!"terrain-diffusion-mc".equals(key.identifier().getNamespace())
                    || !path.startsWith("terrain_diffusion_scale_")) {
                return null;
            }
            try {
                return clampScale(Integer.parseInt(path.substring("terrain_diffusion_scale_".length())));
            } catch (NumberFormatException e) {
                return null;
            }
        }).orElse(null);
    }

    /**
     * Returns the currently active world scale.
     */
    public static int getCurrentScale() {
        return currentScale;
    }

    /**
     * Updates world scale for the currently loaded world and persists it immediately.
     */
    public static void setCurrentScale(ServerLevel serverWorld, int configuredScale) {
        int clampedScale = clampScale(configuredScale);
        WorldScaleSettingsState worldScaleSettingsState = serverWorld.getDataStorage()
                .computeIfAbsent(WorldScaleSettingsState.TYPE);
        worldScaleSettingsState.setScale(clampedScale);
        currentScale = clampedScale;
    }

    /**
     * Clamps world scale to supported runtime bounds.
     */
    public static int clampScale(int configuredScale) {
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, configuredScale));
    }
}

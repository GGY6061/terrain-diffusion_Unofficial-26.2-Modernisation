package com.github.xandergos.terraindiffusionmc.world;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.SavedDataStorage;

import java.nio.file.Files;
import java.nio.file.Path;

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
    /** Whether the world being started had no saved chunks (set in {@link #prepareForServer}). */
    private static volatile boolean startingNewWorld = true;
    /** The continent size {@link #prepareForServer} built the terrain with, to spot a later change. */
    private static volatile ContinentSize preparedContinents = ContinentSize.DEFAULT;

    private WorldScaleManager() {
    }

    /**
     * Called when a server starts, before any level exists. Vanilla begins its stronghold
     * search (which asks the biome source, and so the terrain) while the overworld is still
     * being built, before {@link #initializeForWorld} runs. Taking the scale from the overworld's
     * dimension type and the seed from the world settings here means even those first lookups
     * see this world's terrain, not the previous world's or the defaults.
     */
    public static void prepareForServer(MinecraftServer server) {
        HeightConverter.clearWorldLimits();
        RiverWater.setActive(false);
        var settings = server.getWorldGenSettings();
        Integer typeScale = settings.dimensions().get(LevelStem.OVERWORLD)
                .map(LevelStem::type)
                .flatMap(Holder::unwrapKey)
                .map(WorldScaleManager::scaleFromKey)
                .orElse(null);
        // the creation screen's choices belong to a world being created, never to one already played
        startingNewWorld = !hasOverworldChunks(server);
        Integer pending = startingNewWorld ? WorldScaleSelectionState.peekPendingScale() : null;
        currentScale = typeScale != null ? typeScale : pending != null ? pending : DEFAULT_SCALE;
        // the world's switches too, so those first lookups see this world's biomes and rivers
        WorldScaleSettingsState saved = readSavedSettings(server);
        if (saved != null && saved.hasExplicitScale()) {
            AzonalBiomeToggles.setDisabled(AzonalBiomeToggles.fromKeys(saved.getDisabledBiomes()));
            WorldRivers.set(saved.hasRivers());
            WorldTerrain.set(saved.getTerrainVersion());
            WorldDecor.set(saved.getDecorVersion());
            WorldStrata.set(saved.getStrataVersion());
            ContinentSize.set(saved.getContinentSize());
            WorldCalendar.apply(saved.getCalendarOffsetDays());
        } else if (startingNewWorld) {   // a new world: what the creation screen chose, and today's terrain
            AzonalBiomeToggles.setDisabled(AzonalBiomeToggles.getPendingOrEmpty());
            WorldRivers.set(WorldRivers.pendingOrDefault());
            WorldTerrain.set(WorldTerrain.CURRENT);
            WorldDecor.set(WorldDecor.CURRENT);
            WorldStrata.set(WorldStrata.CURRENT);
            ContinentSize.set(ContinentSize.pendingOrDefault());
            WorldCalendar.apply(WorldCalendar.offsetForStartMonth(WorldCalendar.pendingStartMonthOrDefault()));
        } else {   // a played world without saved settings: the defaults
            AzonalBiomeToggles.setDisabled(java.util.Set.of());
            WorldRivers.set(true);
            WorldTerrain.set(WorldTerrain.CURRENT);
            WorldDecor.set(WorldDecor.CURRENT);
            // its chunks already show the classic rock layers: keep them seamless
            WorldStrata.set(WorldStrata.CLASSIC);
            ContinentSize.set(ContinentSize.DEFAULT);
            WorldCalendar.apply(0L);
        }
        preparedContinents = ContinentSize.current();
        com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider.init(settings.options().seed());
    }

    /**
     * Whether the overworld of the world being started already has saved chunks, i.e. it has
     * been played before (a world just made on the creation screen has none yet).
     */
    private static boolean hasOverworldChunks(MinecraftServer server) {
        try {
            Path root = server.getWorldPath(LevelResource.ROOT).normalize();
            Path region = DimensionType.getStorageFolder(Level.OVERWORLD, root).resolve("region");
            if (!Files.isDirectory(region)) return false;
            try (var files = Files.list(region)) {
                return files.findAny().isPresent();
            }
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * The settings saved with the world being started, read before its overworld exists (from
     * the overworld's data folder, where {@link #initializeForWorld} keeps them); null for a new
     * world or when they cannot be read.
     */
    private static WorldScaleSettingsState readSavedSettings(MinecraftServer server) {
        try {
            Path root = server.getWorldPath(LevelResource.ROOT).normalize();
            Path data = DimensionType.getStorageFolder(Level.OVERWORLD, root).resolve("data");
            if (!Files.isDirectory(data)) return null;
            return new SavedDataStorage(data, server.getFixerUpper(), server.registryAccess())
                    .get(WorldScaleSettingsState.TYPE);
        } catch (Exception e) {
            LOGGER.warn("Terrain Diffusion: world settings not readable before the overworld loads; "
                    + "the first terrain lookups (strongholds, spawn) may use the defaults", e);
            return null;
        }
    }

    /** Forgets the per-world limits when a server stops, so nothing carries over to the next world. */
    public static void resetAfterServer() {
        HeightConverter.clearWorldLimits();
        RiverWater.setActive(false);
        // the explorer, used with no world open, shows the original continents
        ContinentSize.set(ContinentSize.DEFAULT);
        WorldCalendar.apply(0L);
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

        if (!worldScaleSettingsState.hasExplicitScale() && !startingNewWorld) {
            // a played world without saved settings: the creation screen's choices are not its own
            WorldScaleSelectionState.consumePendingScale();
            AzonalBiomeToggles.consumePending();
            WorldRivers.consumePending();
            ContinentSize.consumePending();
            WorldCalendar.consumePending();
            Integer typeScale = scaleFromDimensionType(serverWorld);
            worldScaleSettingsState.setScale(typeScale != null ? typeScale : DEFAULT_SCALE);
            worldScaleSettingsState.setTerrainVersion(WorldTerrain.CURRENT);
            worldScaleSettingsState.setDecorVersion(WorldDecor.CURRENT);
            worldScaleSettingsState.setStrataVersion(WorldStrata.CLASSIC);
        } else if (!worldScaleSettingsState.hasExplicitScale()) {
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
            Boolean pendingRivers = WorldRivers.consumePending();
            if (pendingRivers != null) worldScaleSettingsState.setRivers(pendingRivers);
            worldScaleSettingsState.setTerrainVersion(WorldTerrain.CURRENT);
            worldScaleSettingsState.setDecorVersion(WorldDecor.CURRENT);
            worldScaleSettingsState.setStrataVersion(WorldStrata.CURRENT);
            ContinentSize pendingContinents = ContinentSize.consumePending();
            if (pendingContinents != null) worldScaleSettingsState.setContinentSize(pendingContinents);
            Integer pendingStartMonth = WorldCalendar.consumePending();
            if (pendingStartMonth != null) {
                worldScaleSettingsState.setCalendarOffsetDays(WorldCalendar.offsetForStartMonth(pendingStartMonth));
            }
        } else {
            AzonalBiomeToggles.consumePending();
            WorldRivers.consumePending();
            ContinentSize.consumePending();
            WorldCalendar.consumePending();
        }

        int stored = clampScale(worldScaleSettingsState.getScale());
        if (stored != currentScale) {
            LOGGER.info("Terrain Diffusion: world scale {} (server start assumed {})", stored, currentScale);
        }
        currentScale = stored;
        int seaLevel = serverWorld.getChunkSource().getGenerator().getSeaLevel();
        HeightConverter.setWorldLimits(seaLevel, serverWorld.getMaxY());
        RiverWater.setActive(SeaLevelShift.isOurs(serverWorld.getChunkSource().getGenerator()));
        if (seaLevel > HeightConverter.defaultSeaLevelForScale(currentScale)) {
            LOGGER.warn("Terrain Diffusion: scale {} expects sea level {} but this world's generator uses {}; "
                            + "the highest peaks will be compressed under the build limit (Y {}).",
                    currentScale, HeightConverter.defaultSeaLevelForScale(currentScale), seaLevel, serverWorld.getMaxY());
        }
        boolean biomesChanged = AzonalBiomeToggles.setDisabled(
                AzonalBiomeToggles.fromKeys(worldScaleSettingsState.getDisabledBiomes()));
        boolean riversChanged = WorldRivers.set(worldScaleSettingsState.hasRivers());
        boolean terrainChanged = WorldTerrain.set(worldScaleSettingsState.getTerrainVersion());
        WorldDecor.set(worldScaleSettingsState.getDecorVersion());
        WorldStrata.set(worldScaleSettingsState.getStrataVersion());
        // a changed continent size rebuilds the pipeline in LocalTerrainProvider.init, which follows
        ContinentSize.set(worldScaleSettingsState.getContinentSize());
        WorldCalendar.apply(worldScaleSettingsState.getCalendarOffsetDays());
        if (ContinentSize.current() != preparedContinents) {
            LOGGER.warn("Terrain Diffusion: continent size {} differs from the {} assumed at server start; "
                            + "lookups made before the overworld loaded (strongholds, spawn) used the wrong land",
                    ContinentSize.current().id, preparedContinents.id);
        }
        if (biomesChanged || riversChanged || terrainChanged) {
            com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider.clearCache();
        }
        LOGGER.info("Terrain Diffusion: rivers and lakes {}, terrain version {}, decor version {} (ground decorations {}), "
                        + "strata version {}, continents {}, calendar offset {} days (today {})",
                WorldRivers.enabled() ? "on" : "off", WorldTerrain.version(), WorldDecor.version(),
                WorldDecor.groundDecorations() ? "on" : "off", WorldStrata.version(), ContinentSize.current().id,
                worldScaleSettingsState.getCalendarOffsetDays(),
                com.github.xandergos.terraindiffusionmc.weather.Season.format(
                        com.github.xandergos.terraindiffusionmc.weather.Season.dayIndex(serverWorld.getOverworldClockTime())));
    }

    /**
     * The scale named by the overworld's dimension type ({@code terrain_diffusion_scale_N}),
     * used when no scale was stored or chosen (e.g. a world made by a dedicated server).
     */
    private static Integer scaleFromDimensionType(ServerLevel serverWorld) {
        return serverWorld.dimensionTypeRegistration().unwrapKey().map(WorldScaleManager::scaleFromKey).orElse(null);
    }

    /** N for {@code terrain-diffusion-mc:terrain_diffusion_scale_N}, else null. */
    private static Integer scaleFromKey(ResourceKey<DimensionType> key) {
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

package com.github.xandergos.terraindiffusionmc.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Persisted per-world settings for terrain diffusion.
 *
 * <p>This is stored in the world save via Minecraft's saved-data manager.
 *
 * <p>26.1 migration: {@code PersistentState} → {@link SavedData},
 * {@code PersistentStateType} → {@link SavedDataType}. The type now takes an
 * {@link Identifier} (resolved against the data folder, allowing subdirectories)
 * and a {@link MapCodec} rather than a {@code Codec}. {@code markDirty()} is
 * renamed to {@code setDirty()}.
 */
public final class WorldScaleSettingsState extends SavedData {
    // 26.2: SavedDataType takes a Codec<T> (not MapCodec<T>). SavedData is serialized
    // as a single NBT compound, so a plain Codec is correct here.
    private static final Codec<WorldScaleSettingsState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("scale", WorldScaleManager.DEFAULT_SCALE).forGetter(WorldScaleSettingsState::getScale),
            Codec.BOOL.optionalFieldOf("explicit_scale", false).forGetter(WorldScaleSettingsState::hasExplicitScale),
            Codec.STRING.listOf().optionalFieldOf("disabled_biomes", List.of()).forGetter(WorldScaleSettingsState::getDisabledBiomes),
            // worlds saved before the switch existed have rivers
            Codec.BOOL.optionalFieldOf("rivers", true).forGetter(WorldScaleSettingsState::hasRivers),
            // worlds saved before versions existed keep the terrain they were made with
            Codec.INT.optionalFieldOf("terrain_version", WorldTerrain.BILINEAR).forGetter(WorldScaleSettingsState::getTerrainVersion),
            // and their decorations and tree shapes (none of the ground decorations)
            Codec.INT.optionalFieldOf("decor_version", WorldDecor.CLASSIC).forGetter(WorldScaleSettingsState::getDecorVersion),
            // and their rock layers (classic strata)
            Codec.INT.optionalFieldOf("strata_version", WorldStrata.CLASSIC).forGetter(WorldScaleSettingsState::getStrataVersion),
            // and the continents they were made with (the option did not exist: the original ones)
            Codec.STRING.optionalFieldOf("continent_size", ContinentSize.DEFAULT.id)
                    .forGetter(WorldScaleSettingsState::getContinentSizeId),
            // and the calendar of the clock (1 January on day 0): the option did not exist
            Codec.LONG.optionalFieldOf("calendar_offset_days", 0L)
                    .forGetter(WorldScaleSettingsState::getCalendarOffsetDays)
    ).apply(instance, WorldScaleSettingsState::new));

    private int scale;
    private boolean explicitScale;
    private List<String> disabledBiomes;
    private boolean rivers;
    private int terrainVersion;
    private int decorVersion;
    private int strataVersion;
    /** The saved id as read, so an id this version does not know (a newer preset) is written back unchanged. */
    private String continentSizeId;
    private ContinentSize continentSize;
    /** Days added to the clock's day count for the calendar (see {@code Season}): the start month and /td-date. */
    private long calendarOffsetDays;

    private WorldScaleSettingsState(int configuredScale, boolean hasExplicitScale, List<String> disabledBiomes,
                                    boolean rivers, int terrainVersion, int decorVersion, int strataVersion,
                                    String continentSize, long calendarOffsetDays) {
        this.scale = WorldScaleManager.clampScale(configuredScale);
        this.explicitScale = hasExplicitScale;
        this.disabledBiomes = new ArrayList<>(disabledBiomes);
        this.rivers = rivers;
        this.terrainVersion = terrainVersion;
        this.decorVersion = decorVersion;
        this.strataVersion = strataVersion;
        this.continentSizeId = continentSize;
        this.continentSize = ContinentSize.byId(continentSize);
        this.calendarOffsetDays = calendarOffsetDays;
    }

    /**
     * Creates a default state for worlds that do not yet have saved terrain diffusion settings.
     */
    public static WorldScaleSettingsState createDefault() {
        return new WorldScaleSettingsState(WorldScaleManager.DEFAULT_SCALE, false, List.of(), true, WorldTerrain.BILINEAR,
                WorldDecor.CLASSIC, WorldStrata.CLASSIC, ContinentSize.DEFAULT.id, 0L);
    }

    /**
     * Type descriptor used by the saved-data manager.
     *
     * <p>The identifier resolves against the world's {@code data/} folder, so this
     * state is stored at {@code data/terrain-diffusion-mc/terrain_diffusion_world_settings.dat}.
     */
    public static final SavedDataType<WorldScaleSettingsState> TYPE =
            new SavedDataType<>(
                    Identifier.fromNamespaceAndPath("terrain-diffusion-mc", "terrain_diffusion_world_settings"),
                    WorldScaleSettingsState::createDefault,
                    CODEC,
                    null);

    /**
     * Returns the currently persisted world scale.
     */
    public int getScale() {
        return scale;
    }

    /**
     * Returns whether this world has an explicitly chosen scale.
     */
    public boolean hasExplicitScale() {
        return explicitScale;
    }

    /**
     * Applies a new persisted world scale and marks the state dirty.
     */
    public void setScale(int configuredScale) {
        this.scale = WorldScaleManager.clampScale(configuredScale);
        this.explicitScale = true;
        setDirty();
    }

    /**
     * Returns the keys (biome paths) of the azonal biomes switched off in this world.
     */
    public List<String> getDisabledBiomes() {
        return disabledBiomes;
    }

    /**
     * Stores the azonal biomes switched off in this world and marks the state dirty.
     */
    public void setDisabledBiomes(List<String> keys) {
        this.disabledBiomes = new ArrayList<>(keys);
        setDirty();
    }

    /** Whether this world has rivers and lakes. */
    public boolean hasRivers() {
        return rivers;
    }

    /** Stores whether this world has rivers and marks the state dirty. */
    public void setRivers(boolean on) {
        this.rivers = on;
        setDirty();
    }

    /** How this world's terrain is built from the model's output (see {@link WorldTerrain}). */
    public int getTerrainVersion() {
        return terrainVersion;
    }

    /** Stores this world's terrain version and marks the state dirty. */
    public void setTerrainVersion(int version) {
        this.terrainVersion = version;
        setDirty();
    }

    public int getDecorVersion() {
        return decorVersion;
    }

    /** Stores this world's decor version and marks the state dirty. */
    public void setDecorVersion(int version) {
        this.decorVersion = version;
        setDirty();
    }

    /** Which rock layers this world generates (see {@link WorldStrata}). */
    public int getStrataVersion() {
        return strataVersion;
    }

    /** Stores this world's strata version and marks the state dirty. */
    public void setStrataVersion(int version) {
        this.strataVersion = version;
        setDirty();
    }

    /** How large this world's land masses are (see {@link ContinentSize}). */
    public ContinentSize getContinentSize() {
        return continentSize;
    }

    /** The saved continent size id (possibly one this version does not know). */
    public String getContinentSizeId() {
        return continentSizeId;
    }

    /** Stores this world's continent size and marks the state dirty. */
    public void setContinentSize(ContinentSize size) {
        this.continentSize = size;
        this.continentSizeId = size.id;
        setDirty();
    }

    /** Days the calendar is ahead of the clock's day count (0: day 0 of the clock is 1 January, Year 1). */
    public long getCalendarOffsetDays() {
        return calendarOffsetDays;
    }

    /** Stores this world's calendar offset and marks the state dirty. */
    public void setCalendarOffsetDays(long days) {
        this.calendarOffsetDays = days;
        setDirty();
    }
}

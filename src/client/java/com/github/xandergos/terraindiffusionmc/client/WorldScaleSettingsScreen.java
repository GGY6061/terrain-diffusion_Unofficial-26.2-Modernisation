package com.github.xandergos.terraindiffusionmc.client;

import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;
import com.github.xandergos.terraindiffusionmc.world.AzonalBiomeToggles;
import com.github.xandergos.terraindiffusionmc.world.ContinentSize;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.weather.Season;
import com.github.xandergos.terraindiffusionmc.world.WorldCalendar;
import com.github.xandergos.terraindiffusionmc.world.WorldRivers;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleManager;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleSelectionState;
import com.github.xandergos.terraindiffusionmc.worldgen.TDBiome;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldDimensions;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * World creation settings for Terrain Diffusion: the terrain scale, rivers on or off, the
 * continent size, the start month of the calendar and switches for the azonal and geological biomes.
 *
 * <p>Scales 1 to 6 only swap the overworld dimension type (its height). Scales 7 and 8 lower
 * the sea level to fit 10 km of relief under the Y 2031 limit, so they also swap the
 * generator's noise settings ({@code terrain_diffusion_scale_7/8}).
 *
 * <p>26.2 API: {@code CreateWorldScreen.getUiState().updateDimensions(...)} edits the
 * {@code WorldDimensions}; {@code LevelStem(type, generator)}; {@code Minecraft.gui.setScreen}.
 */
public final class WorldScaleSettingsScreen extends Screen {
    private static final String MOD_ID = "terrain-diffusion-mc";
    private static final int TEXT_FIELD_WIDTH = 80;
    private static final int ROW_HEIGHT = 20;
    private static final int ROW_STEP = 22;
    private static final int TOGGLE_WIDTH = 150;
    private static final int BUTTON_WIDTH = 100;

    private static final int RIVERS_GAP = 8;
    private static final java.util.List<Integer> MONTHS =
            java.util.stream.IntStream.range(0, 12).boxed().toList();

    private static final Component SCALE_HELP = Component.literal("World scale: 1-6, or 7 and 8 (taller, experimental)");
    private static final Component LABEL_TEXT = Component.literal("World Scale");
    private static final Component RIVERS_LABEL = Component.literal("Rivers & lakes");
    private static final Component RIVERS_HELP = Component.literal(
            "Rivers carved along the valleys down to the sea, lakes in closed hollows, flowing water and "
                    + "riverside forest. Off: no rivers or lakes, only the sea.");
    private static final Component BIOMES_HEADER = Component.literal("Azonal & geological biomes");
    private static final Component ERROR_TEXT = Component.literal("Scale must be an integer between 1 and "
            + WorldScaleManager.MAX_SCALE).withStyle(ChatFormatting.RED);

    private final Screen parentScreen;
    private final Set<TDBiome> disabled;
    private boolean rivers;
    private ContinentSize continents;
    private int startMonth;
    private EditBox scaleTextField;
    private StringWidget infoTextWidget;

    public WorldScaleSettingsScreen(Screen parentScreen) {
        super(Component.translatable("terrain-diffusion-mc.world_settings.title"));
        this.parentScreen = parentScreen;
        this.disabled = EnumSet.noneOf(TDBiome.class);
        this.disabled.addAll(AzonalBiomeToggles.getPendingOrEmpty());
        this.rivers = WorldRivers.pendingOrDefault();
        this.continents = ContinentSize.pendingOrDefault();
        this.startMonth = WorldCalendar.pendingStartMonthOrDefault();
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        // fits a 240-pixel-high screen (GUI scale 3 at 720p)
        int top = Math.max(24, this.height / 2 - 114);

        addCenteredText(this.title, centerX, Math.max(6, top - 18), 0xFFFFFF);
        addCenteredText(SCALE_HELP, centerX, top, 0xAAAAAA);

        // the scale and the rivers switch share a row; the continent size and the start month the next one,
        // in the columns of the biome switches below
        int rowLeft = centerX - (TEXT_FIELD_WIDTH + RIVERS_GAP + TOGGLE_WIDTH) / 2;
        scaleTextField = new EditBox(this.font, rowLeft, top + 12, TEXT_FIELD_WIDTH, ROW_HEIGHT, LABEL_TEXT);
        scaleTextField.setValue(String.valueOf(WorldScaleSelectionState.getPendingScaleOrDefault()));
        this.addRenderableWidget(scaleTextField);
        this.setInitialFocus(scaleTextField);

        infoTextWidget = new StringWidget(0, top + 58, this.width, 9, Component.empty(), this.font);
        this.addRenderableWidget(infoTextWidget);
        scaleTextField.setResponder(this::updateInfo);

        CycleButton<Boolean> riversToggle = CycleButton.onOffBuilder(rivers)
                .create(rowLeft + TEXT_FIELD_WIDTH + RIVERS_GAP, top + 12, TOGGLE_WIDTH, ROW_HEIGHT, RIVERS_LABEL,
                        (button, on) -> rivers = on);
        riversToggle.setTooltip(Tooltip.create(RIVERS_HELP));
        this.addRenderableWidget(riversToggle);

        CycleButton<ContinentSize> continentsButton = CycleButton
                .builder((ContinentSize c) -> Component.translatable(MOD_ID + ".world_settings.continents." + c.id),
                        continents)
                .withValues(ContinentSize.values())
                .withTooltip(c -> Tooltip.create(
                        Component.translatable(MOD_ID + ".world_settings.continents." + c.id + ".tooltip")))
                .create(centerX - TOGGLE_WIDTH - 4, top + 34, TOGGLE_WIDTH, ROW_HEIGHT,
                        Component.translatable(MOD_ID + ".world_settings.continents"),
                        (button, c) -> continents = c);
        this.addRenderableWidget(continentsButton);

        CycleButton<Integer> monthButton = CycleButton
                .builder((Integer m) -> Component.translatable(MOD_ID + ".month." + Season.monthName(m)), startMonth)
                .withValues(MONTHS)
                .withTooltip(m -> Tooltip.create(Component.translatable(MOD_ID + ".world_settings.start_month.tooltip")))
                .create(centerX + 4, top + 34, TOGGLE_WIDTH, ROW_HEIGHT,
                        Component.translatable(MOD_ID + ".world_settings.start_month"),
                        (button, m) -> startMonth = m);
        this.addRenderableWidget(monthButton);

        addCenteredText(BIOMES_HEADER, centerX, top + 70, 0xFFFFFF);
        int rowY = top + 82;
        int leftX = centerX - TOGGLE_WIDTH - 4;
        for (int i = 0; i < AzonalBiomeToggles.TOGGLEABLE.size(); i++) {
            TDBiome biome = AzonalBiomeToggles.TOGGLEABLE.get(i);
            int x = (i % 2 == 0) ? leftX : centerX + 4;
            int y = rowY + (i / 2) * ROW_STEP;
            CycleButton<Boolean> toggle = CycleButton.onOffBuilder(!disabled.contains(biome))
                    .create(x, y, TOGGLE_WIDTH, ROW_HEIGHT, Component.literal(biome.displayName),
                            (button, on) -> {
                                if (on) disabled.remove(biome); else disabled.add(biome);
                            });
            toggle.setTooltip(Tooltip.create(Component.literal(
                    "Off: land that would be " + biome.displayName
                            + " gets the surrounding climate biome instead.")));
            this.addRenderableWidget(toggle);
        }
        int afterToggles = rowY + ((AzonalBiomeToggles.TOGGLEABLE.size() + 1) / 2) * ROW_STEP;

        int buttonY = Math.min(this.height - ROW_HEIGHT - 4, afterToggles + 4);
        this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onDonePressed())
                .bounds(centerX - BUTTON_WIDTH - 4, buttonY, BUTTON_WIDTH, ROW_HEIGHT)
                .build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(centerX + 4, buttonY, BUTTON_WIDTH, ROW_HEIGHT)
                .build());

        updateInfo(scaleTextField.getValue());
    }

    /** One line describing the chosen scale (metres per block and the build range), or what is wrong with it. */
    private void updateInfo(String raw) {
        Component info;
        try {
            int scale = Integer.parseInt(raw.trim());
            if (scale < 1 || scale > WorldScaleManager.MAX_SCALE) {
                info = Component.empty();
            } else {
                float mPerBlock = WorldPipelineModelConfig.nativeResolution() / scale;
                int sea = HeightConverter.defaultSeaLevelForScale(scale);
                int minY = scale > WorldScaleManager.MAX_STANDARD_SCALE ? sea - 128 : -64;
                String text = String.format("%.2f m per block, sea level Y %d, world Y %d to %d",
                        mPerBlock, sea, minY, HeightConverter.defaultMaxYForScale(scale));
                MutableComponent c = Component.literal(text).withStyle(ChatFormatting.GRAY);
                if (scale == 8) {
                    c.append(Component.literal("  (experimental)").withStyle(ChatFormatting.GOLD));
                }
                info = c;
            }
        } catch (NumberFormatException e) {
            info = Component.empty();
        }
        setCentered(infoTextWidget, info);
    }

    /** StringWidget draws from its left edge, so dynamic lines are re-centred on every change. */
    private void setCentered(StringWidget widget, Component text) {
        widget.setMessage(text);
        int textWidth = this.font.width(text);
        widget.setWidth(Math.max(1, textWidth));
        widget.setX(this.width / 2 - textWidth / 2);
    }

    private void addCenteredText(Component text, int centerX, int y, int color) {
        int textWidth = this.font.width(text);
        MutableComponent coloredText = text.copy().withStyle(style -> style.withColor(color));
        StringWidget widget = new StringWidget(centerX - textWidth / 2, y, textWidth, 9, coloredText, this.font);
        this.addRenderableWidget(widget);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parentScreen);
        }
    }

    private void onDonePressed() {
        String rawScaleValue = scaleTextField.getValue().trim();
        int selectedScale;
        try {
            selectedScale = Integer.parseInt(rawScaleValue);
        } catch (NumberFormatException exception) {
            setCentered(infoTextWidget, ERROR_TEXT);
            return;
        }
        if (selectedScale < 1 || selectedScale > WorldScaleManager.MAX_SCALE) {
            setCentered(infoTextWidget, ERROR_TEXT);
            return;
        }
        applyWorldHeightForScale(selectedScale);
        WorldScaleSelectionState.setPendingScale(selectedScale);
        AzonalBiomeToggles.setPending(disabled);
        WorldRivers.setPending(rivers);
        ContinentSize.setPending(continents);
        WorldCalendar.setPendingStartMonth(startMonth);
        onClose();
    }

    /**
     * Applies the dimension type (and, for scales 7 and 8, the noise settings) of the chosen scale.
     */
    private void applyWorldHeightForScale(int selectedScale) {
        if (!(parentScreen instanceof CreateWorldScreen createWorldScreen)) {
            return;
        }

        createWorldScreen.getUiState().updateDimensions((registryAccess, selectedDimensions) -> {
            WorldDimensions updatedDimensions = updateOverworld(
                    registryAccess.lookup(Registries.DIMENSION_TYPE).orElseThrow(),
                    registryAccess.lookup(Registries.NOISE_SETTINGS).orElseThrow(),
                    selectedDimensions, selectedScale);
            return updatedDimensions == null ? selectedDimensions : updatedDimensions;
        });
    }

    /**
     * Replaces the overworld's dimension type with the scale's, and its generator settings with
     * the scale's (shared settings for 1-6, lowered sea level for 7 and 8).
     */
    private WorldDimensions updateOverworld(
            HolderGetter<DimensionType> dimensionTypeLookup,
            HolderGetter<NoiseGeneratorSettings> noiseSettingsLookup,
            WorldDimensions selectedDimensions,
            int selectedScale
    ) {
        LevelStem overworldOptions = selectedDimensions.get(LevelStem.OVERWORLD).orElse(null);
        if (overworldOptions == null) {
            return null;
        }

        ResourceKey<DimensionType> dimensionTypeKey = ResourceKey.create(
                Registries.DIMENSION_TYPE,
                Identifier.fromNamespaceAndPath(MOD_ID, "terrain_diffusion_scale_" + selectedScale));
        Holder<DimensionType> selectedDimensionTypeEntry = dimensionTypeLookup.get(dimensionTypeKey).orElse(null);
        if (selectedDimensionTypeEntry == null) {
            return null;
        }

        ChunkGenerator generator = overworldOptions.generator();
        if (generator instanceof NoiseBasedChunkGenerator noiseGenerator) {
            String settingsPath = selectedScale > WorldScaleManager.MAX_STANDARD_SCALE
                    ? "terrain_diffusion_scale_" + selectedScale : "terrain_diffusion";
            ResourceKey<NoiseGeneratorSettings> settingsKey = ResourceKey.create(
                    Registries.NOISE_SETTINGS, Identifier.fromNamespaceAndPath(MOD_ID, settingsPath));
            Holder<NoiseGeneratorSettings> settings = noiseSettingsLookup.get(settingsKey).orElse(null);
            if (settings == null) {
                return null;
            }
            if (!noiseGenerator.generatorSettings().is(settingsKey)) {
                generator = new NoiseBasedChunkGenerator(noiseGenerator.getBiomeSource(), settings);
            }
        }

        LevelStem updatedOverworldOptions = new LevelStem(selectedDimensionTypeEntry, generator);

        Map<ResourceKey<LevelStem>, LevelStem> updatedDimensionMap =
                new HashMap<>(selectedDimensions.dimensions());
        updatedDimensionMap.put(LevelStem.OVERWORLD, updatedOverworldOptions);
        return new WorldDimensions(updatedDimensionMap);
    }
}

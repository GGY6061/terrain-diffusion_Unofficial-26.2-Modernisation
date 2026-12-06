package com.github.xandergos.terraindiffusionmc.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Terrain Diffusion's settings for this game: the weather display and the wind sounds. Opened from Mod Menu (when
 * installed) or with its key (Options, Controls, Key Binds, Terrain Diffusion). Changes are saved
 * at once.
 */
public final class TerrainDiffusionSettingsScreen extends Screen {
    private static final int W = 220, H = 20, STEP = 24;

    private final Screen parent;

    public TerrainDiffusionSettingsScreen(Screen parent) {
        super(Component.translatable("terrain-diffusion-mc.settings.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = this.width / 2 - W / 2;
        int y = Math.max(30, this.height / 2 - 5 * STEP / 2 - 10);
        int titleW = this.font.width(this.title);
        this.addRenderableWidget(new StringWidget(this.width / 2 - titleW / 2, y - 20, titleW, 9, this.title, this.font));

        CycleButton<Boolean> display = CycleButton.onOffBuilder(ClientSettings.weatherDisplay())
                .create(x, y, W, H, Component.translatable("terrain-diffusion-mc.settings.weather_display"),
                        (b, on) -> ClientSettings.setWeatherDisplay(on));
        display.setTooltip(Tooltip.create(Component.translatable("terrain-diffusion-mc.settings.weather_display.tooltip")));
        this.addRenderableWidget(display);

        this.addRenderableWidget(CycleButton.<ClientSettings.TemperatureUnit>builder(
                        u -> Component.literal(u.label), ClientSettings.temperatureUnit())
                .withValues(ClientSettings.TemperatureUnit.values())
                .create(x, y + STEP, W, H, Component.translatable("terrain-diffusion-mc.settings.temperature_unit"),
                        (b, u) -> ClientSettings.setTemperatureUnit(u)));

        CycleButton<ClientSettings.WindUnit> wind = CycleButton.<ClientSettings.WindUnit>builder(
                        u -> Component.literal(u.label), ClientSettings.windUnit())
                .withValues(ClientSettings.WindUnit.values())
                .create(x, y + 2 * STEP, W, H, Component.translatable("terrain-diffusion-mc.settings.wind_unit"),
                        (b, u) -> ClientSettings.setWindUnit(u));
        this.addRenderableWidget(wind);

        CycleButton<ClientSettings.ArrowMode> arrow = CycleButton.<ClientSettings.ArrowMode>builder(
                        m -> Component.literal(m.label), ClientSettings.arrowMode())
                .withValues(ClientSettings.ArrowMode.values())
                .create(x, y + 3 * STEP, W, H, Component.translatable("terrain-diffusion-mc.settings.wind_arrow"),
                        (b, m) -> ClientSettings.setArrowMode(m));
        arrow.setTooltip(Tooltip.create(Component.translatable("terrain-diffusion-mc.settings.wind_arrow.tooltip")));
        this.addRenderableWidget(arrow);

        CycleButton<Boolean> sounds = CycleButton.onOffBuilder(ClientSettings.windSounds())
                .create(x, y + 4 * STEP, W, H, Component.translatable("terrain-diffusion-mc.settings.wind_sounds"),
                        (b, on) -> ClientSettings.setWindSounds(on));
        sounds.setTooltip(Tooltip.create(Component.translatable("terrain-diffusion-mc.settings.wind_sounds.tooltip")));
        this.addRenderableWidget(sounds);

        this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(this.width / 2 - 100, Math.min(this.height - 28, y + 5 * STEP + 8), 200, H)
                .build());
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
    }
}

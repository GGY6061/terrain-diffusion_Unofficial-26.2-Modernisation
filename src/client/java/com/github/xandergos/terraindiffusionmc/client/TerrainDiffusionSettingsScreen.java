package com.github.xandergos.terraindiffusionmc.client;

import com.mojang.serialization.Codec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import com.github.xandergos.terraindiffusionmc.client.shader.ShaderPackSetup;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Terrain Diffusion's settings for this game: the weather display, the wind sounds and the weather
 * in shader packs, in a scrolling list like the game's own option screens. Opened from Mod Menu (when installed) or with
 * its key (Options, Controls, Key Binds, Terrain Diffusion). Changes take effect and are saved at
 * once.
 */
public final class TerrainDiffusionSettingsScreen extends OptionsSubScreen {
    private static final String K = "terrain-diffusion-mc.settings.";

    public TerrainDiffusionSettingsScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable(K + "title"));
    }

    @Override
    protected void addOptions() {
        this.list.addHeader(Component.translatable(K + "section.display"));
        this.list.addBig(toggle("weather_display", ClientSettings.weatherDisplay(), ClientSettings::setWeatherDisplay));
        this.list.addSmall(
                choice("hud_position", ClientSettings.HudPosition.values(), ClientSettings.hudPosition(),
                        p -> p.label, ClientSettings::setHudPosition),
                percent("hud_scale", 50, 200, 25, ClientSettings.hudScale(), ClientSettings::setHudScale),
                percent("hud_background", 0, 100, 5, ClientSettings.hudBackground(), ClientSettings::setHudBackground),
                choice("wind_arrow", ClientSettings.ArrowMode.values(), ClientSettings.arrowMode(),
                        m -> m.label, ClientSettings::setArrowMode),
                choice("temperature_unit", ClientSettings.TemperatureUnit.values(), ClientSettings.temperatureUnit(),
                        u -> u.label, ClientSettings::setTemperatureUnit),
                choice("wind_unit", ClientSettings.WindUnit.values(), ClientSettings.windUnit(),
                        u -> u.label, ClientSettings::setWindUnit),
                toggle("hud_thermometer", ClientSettings.hudThermometer(), ClientSettings::setHudThermometer),
                toggle("hud_humidity", ClientSettings.hudHumidity(), ClientSettings::setHudHumidity),
                toggle("hud_gusts", ClientSettings.hudGusts(), ClientSettings::setHudGusts));

        this.list.addHeader(Component.translatable(K + "section.sounds"));
        this.list.addBig(toggle("wind_sounds", ClientSettings.windSounds(), ClientSettings::setWindSounds));
        this.list.addSmall(
                percent("wind_volume", 0, 200, 5, ClientSettings.windVolume(), ClientSettings::setWindVolume),
                toggle("gust_swells", ClientSettings.gustSwells(), ClientSettings::setGustSwells),
                percent("foliage_volume", 0, 200, 5, ClientSettings.foliageVolume(), ClientSettings::setFoliageVolume),
                percent("sand_volume", 0, 200, 5, ClientSettings.sandVolume(), ClientSettings::setSandVolume));

        this.list.addHeader(Component.translatable(K + "section.shaders"));
        this.list.addBig(toggle("shader_weather", ClientSettings.shaderWeather(), ClientSettings::setShaderWeather));
        Button install = Button.builder(Component.translatable(K + "install_packs"),
                        b -> ShaderPackSetup.runInBackground(true))
                .tooltip(Tooltip.create(Component.translatable(K + "install_packs.tooltip")))
                .build();
        this.list.addSmall(toggle("auto_patch_photon", ClientSettings.autoPatchPhoton(), ClientSettings::setAutoPatchPhoton)
                .createButton(Minecraft.getInstance().options), install);
    }

    /** An on/off button; its tooltip is the translation of the key plus ".tooltip", if any. */
    private static OptionInstance<Boolean> toggle(String key, boolean value, Consumer<Boolean> set) {
        return OptionInstance.createBoolean(K + key, tooltip(key), value, set::accept);
    }

    /** A button cycling through the values of an enum. */
    private static <E extends Enum<E>> OptionInstance<E> choice(String key, E[] values, E value,
                                                                Function<E, String> label, Consumer<E> set) {
        Codec<E> codec = Codec.STRING.xmap(s -> Arrays.stream(values).filter(e -> e.name().equals(s)).findFirst()
                .orElse(value), Enum::name);
        return new OptionInstance<>(K + key, tooltip(key),
                (caption, e) -> Component.literal(label.apply(e)),   // the button puts the caption before it
                new OptionInstance.Enum<>(Arrays.asList(values), codec), value, set::accept);
    }

    /** A slider in percent, from lo to hi in steps of step. */
    private static OptionInstance<Integer> percent(String key, int lo, int hi, int step, int value, IntConsumer set) {
        return new OptionInstance<>(K + key, tooltip(key),
                (caption, v) -> Options.genericValueLabel(caption, Component.literal(v * step + "%")),
                new OptionInstance.IntRange(lo / step, hi / step), Math.round(value / (float) step),
                v -> set.accept(v * step));
    }

    private static <T> OptionInstance.TooltipSupplier<T> tooltip(String key) {
        String k = K + key + ".tooltip";
        return net.minecraft.locale.Language.getInstance().has(k)
                ? OptionInstance.cachedConstantTooltip(Component.translatable(k))
                : OptionInstance.noTooltip();
    }
}

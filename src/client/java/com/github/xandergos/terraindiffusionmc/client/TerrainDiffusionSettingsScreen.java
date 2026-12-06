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
 * Terrain Diffusion's settings for this game, on pages like the game's own options: a first page
 * with a button for each kind (the weather display, the calendar, the wind sounds, the clouds and
 * shader packs, the map), each opening its page of options in a scrolling list. Opened from Mod
 * Menu (when installed) or with its key (Options, Controls, Key Binds, Terrain Diffusion). Changes
 * take effect and are saved at once.
 */
public final class TerrainDiffusionSettingsScreen extends OptionsSubScreen {
    private static final String K = "terrain-diffusion-mc.settings.";

    /** The pages: the first lists the others. */
    public enum Page { MAIN, DISPLAY, CALENDAR, SOUNDS, CLOUDS, MAP }

    private final Page page;

    public TerrainDiffusionSettingsScreen(Screen parent) {
        this(parent, Page.MAIN);
    }

    public TerrainDiffusionSettingsScreen(Screen parent, Page page) {
        super(parent, Minecraft.getInstance().options, Component.translatable(page == Page.MAIN
                ? K + "title" : K + "title." + page.name().toLowerCase(java.util.Locale.ROOT)));
        this.page = page;
    }

    @Override
    protected void addOptions() {
        switch (page) {
            case MAIN -> {
                for (Page p : Page.values()) {
                    if (p == Page.MAIN) continue;
                    String key = K + "page." + p.name().toLowerCase(java.util.Locale.ROOT);
                    Button b = Button.builder(Component.translatable(key),
                                    x -> Minecraft.getInstance().gui.setScreen(new TerrainDiffusionSettingsScreen(this, p)))
                            .tooltip(Tooltip.create(Component.translatable(key + ".tooltip")))
                            .build();
                    this.list.addBig(b);
                }
            }
            case DISPLAY -> {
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
            }
            case CALENDAR -> {
                this.list.addBig(toggle("calendar", ClientSettings.calendar(), ClientSettings::setCalendar));
                this.list.addSmall(choice("calendar_position", ClientSettings.CalendarPosition.values(),
                        ClientSettings.calendarPosition(), TerrainDiffusionSettingsScreen::words,
                        ClientSettings::setCalendarPosition));
            }
            case SOUNDS -> {
                this.list.addBig(toggle("wind_sounds", ClientSettings.windSounds(), ClientSettings::setWindSounds));
                this.list.addSmall(
                        percent("wind_volume", 0, 200, 5, ClientSettings.windVolume(), ClientSettings::setWindVolume),
                        toggle("gust_swells", ClientSettings.gustSwells(), ClientSettings::setGustSwells),
                        percent("foliage_volume", 0, 200, 5, ClientSettings.foliageVolume(), ClientSettings::setFoliageVolume),
                        percent("sand_volume", 0, 200, 5, ClientSettings.sandVolume(), ClientSettings::setSandVolume));
            }
            case CLOUDS -> {
                this.list.addBig(toggle("shader_weather", ClientSettings.shaderWeather(), ClientSettings::setShaderWeather));
                this.list.addHeader(Component.translatable(K + "section.clouds"));
                this.list.addSmall(
                        choice("cloud_quality", ClientSettings.CloudQuality.values(), ClientSettings.cloudQuality(),
                                TerrainDiffusionSettingsScreen::words, ClientSettings::setCloudQuality),
                        cloudDistance(),
                        toggle("cloud_shadows", ClientSettings.cloudShadows(), ClientSettings::setCloudShadows),
                        toggle("cloud_replace_pack", ClientSettings.cloudReplacePack(), ClientSettings::setCloudReplacePack));
                this.list.addHeader(Component.translatable(K + "section.packs"));
                Button install = Button.builder(Component.translatable(K + "install_packs"),
                                b -> ShaderPackSetup.runInBackground(true))
                        .tooltip(Tooltip.create(Component.translatable(K + "install_packs.tooltip")))
                        .build();
                this.list.addSmall(toggle("auto_patch_photon", ClientSettings.autoPatchPhoton(), ClientSettings::setAutoPatchPhoton)
                        .createButton(Minecraft.getInstance().options), install);
            }
            case MAP -> this.list.addSmall(
                    choice("map_fill", ClientSettings.MapFill.values(), ClientSettings.mapFill(),
                            TerrainDiffusionSettingsScreen::words, ClientSettings::setMapFill),
                    toggle("map_wind", ClientSettings.mapWind(), ClientSettings::setMapWind),
                    percent("map_opacity", 10, 100, 5, ClientSettings.mapOpacity(), ClientSettings::setMapOpacity));
        }
    }

    /** How far clouds are drawn: to the horizon's haze, or 10 to 300 km. */
    private static OptionInstance<Integer> cloudDistance() {
        return new OptionInstance<>(K + "cloud_distance", tooltip("cloud_distance"),
                (caption, v) -> Options.genericValueLabel(caption, v == 0
                        ? Component.translatable(K + "cloud_distance.horizon") : Component.literal(v * 10 + " km")),
                new OptionInstance.IntRange(0, 30), Math.round(ClientSettings.cloudDistanceKm() / 10f),
                v -> ClientSettings.setCloudDistanceKm(v * 10));
    }

    /** An enum constant as words: TOP_LEFT is "Top left". */
    private static String words(Enum<?> e) {
        String s = e.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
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

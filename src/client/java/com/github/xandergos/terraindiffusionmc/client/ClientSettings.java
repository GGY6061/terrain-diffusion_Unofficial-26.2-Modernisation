package com.github.xandergos.terraindiffusionmc.client;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/**
 * This game's own settings for Terrain Diffusion (the weather display and the wind sounds), kept in
 * {@code config/terrain-diffusion-mc-client.properties}.
 */
public final class ClientSettings {
    private static final Logger LOG = LoggerFactory.getLogger(ClientSettings.class);
    private static final String FILE_NAME = "terrain-diffusion-mc-client.properties";

    public enum TemperatureUnit {
        CELSIUS("°C"), FAHRENHEIT("°F");

        public final String label;

        TemperatureUnit(String label) {
            this.label = label;
        }

        public float convert(float celsius) {
            return this == CELSIUS ? celsius : celsius * 9f / 5f + 32f;
        }
    }

    public enum WindUnit {
        KMH("km/h", 3.6f), MS("m/s", 1f), MPH("mph", 2.23694f), KNOTS("knots", 1.94384f), BEAUFORT("Beaufort", 1f);

        public final String label;
        private final float perMs;

        WindUnit(String label, float perMs) {
            this.label = label;
            this.perMs = perMs;
        }

        /** A wind speed (m/s) in this unit, as shown: "14 km/h", "3.5 m/s", "Bft 4". */
        public String format(float ms) {
            if (this == BEAUFORT) return "Bft " + beaufort(ms);
            float v = ms * perMs;
            String unit = this == KNOTS ? "kn" : label;
            if (this == MS && v < 10f) return String.format(Locale.ROOT, "%.1f %s", v, unit);
            return Math.round(v) + " " + unit;
        }

        /** Beaufort number of a wind speed (m/s). */
        public static int beaufort(float ms) {
            float[] upper = {0.5f, 1.5f, 3.3f, 5.5f, 7.9f, 10.7f, 13.8f, 17.1f, 20.7f, 24.4f, 28.4f, 32.6f};
            for (int b = 0; b < upper.length; b++) if (ms < upper[b]) return b;
            return 12;
        }
    }

    /** Where the weather display sits. */
    public enum HudPosition {
        LEFT_OF_HOTBAR("Left of hotbar"), RIGHT_OF_HOTBAR("Right of hotbar"), TOP_LEFT("Top left"),
        TOP_RIGHT("Top right"), BOTTOM_LEFT("Bottom left"), BOTTOM_RIGHT("Bottom right");

        public final String label;

        HudPosition(String label) {
            this.label = label;
        }
    }

    public enum ArrowMode {
        VIEW("Follows view"), NORTH("North up");

        public final String label;

        ArrowMode(String label) {
            this.label = label;
        }
    }

    private static boolean weatherDisplay = true;
    private static boolean windSounds = true;
    private static TemperatureUnit temperatureUnit = TemperatureUnit.CELSIUS;
    private static WindUnit windUnit = WindUnit.KMH;
    private static ArrowMode arrowMode = ArrowMode.VIEW;
    private static HudPosition hudPosition = HudPosition.LEFT_OF_HOTBAR;
    /** Size of the weather display, percent of the GUI scale (50 to 200). */
    private static int hudScale = 100;
    /** Opacity of the display's dark backdrop, percent (0 to 100). */
    private static int hudBackground = 35;
    private static boolean hudThermometer = true, hudHumidity = true, hudGusts = true;
    /** Loudness of the wind itself, of the leaves and grass, and of blowing sand or snow, percent (0 to 200). */
    private static int windVolume = 100, foliageVolume = 100, sandVolume = 100;
    private static boolean gustSwells = true;
    /** Whether the regional weather is sent to shader packs (Iris), and Photon packs patched to draw it. */
    private static boolean shaderWeather = true, autoPatchPhoton = true;
    /** The world scale and sea level Photon was last patched for. */
    private static float packScale = 5f;
    private static int packSeaLevel = 63;
    /** Weather layers on the map (JourneyMap): one colour fill (or none) and the wind arrows. */
    private static MapFill mapFill = MapFill.NONE;
    private static boolean mapWind;
    private static int mapOpacity = 55;

    /** The colour fill of the weather on the map. */
    public enum MapFill { NONE, TEMPERATURE, PRECIPITATION }

    /**
     * How carefully the regional clouds are drawn: raymarch steps through the cloud, steps
     * towards the sun for its light, and how fine the billows are.
     */
    public enum CloudQuality {
        LOW(32, 3, 0.5f), MEDIUM(48, 4, 0.75f), HIGH(72, 6, 1f), ULTRA(112, 8, 1f);

        public final int steps, lightSteps;
        public final float detail;

        CloudQuality(int steps, int lightSteps, float detail) {
            this.steps = steps;
            this.lightSteps = lightSteps;
            this.detail = detail;
        }
    }

    /** Where the calendar stands on the screen. */
    public enum CalendarPosition { TOP_LEFT, TOP_RIGHT }

    private static CloudQuality cloudQuality = CloudQuality.HIGH;
    private static boolean cloudShadows = true;
    /** In a patched Photon, the weather's clouds replace Photon's own while the weather is on. */
    private static boolean cloudReplacePack = true;
    /** How far clouds are drawn (km); 0: to the haze at the horizon. */
    private static int cloudDistanceKm = 0;
    private static boolean calendar = true;
    private static CalendarPosition calendarPosition = CalendarPosition.TOP_LEFT;

    public static CloudQuality cloudQuality() {
        return cloudQuality;
    }

    public static void setCloudQuality(CloudQuality q) {
        cloudQuality = q;
        save();
    }

    public static boolean cloudShadows() {
        return cloudShadows;
    }

    public static void setCloudShadows(boolean on) {
        cloudShadows = on;
        save();
    }

    public static boolean cloudReplacePack() {
        return cloudReplacePack;
    }

    public static void setCloudReplacePack(boolean on) {
        cloudReplacePack = on;
        save();
    }

    public static int cloudDistanceKm() {
        return cloudDistanceKm;
    }

    public static void setCloudDistanceKm(int km) {
        cloudDistanceKm = clamp(km, 0, 300);
        save();
    }

    public static boolean calendar() {
        return calendar;
    }

    public static void setCalendar(boolean on) {
        calendar = on;
        save();
    }

    public static CalendarPosition calendarPosition() {
        return calendarPosition;
    }

    public static void setCalendarPosition(CalendarPosition p) {
        calendarPosition = p;
        save();
    }

    private ClientSettings() {
    }

    public static boolean weatherDisplay() {
        return weatherDisplay;
    }

    /** Whether the wind is heard (its volume follows the Weather sound slider). */
    public static boolean windSounds() {
        return windSounds;
    }

    public static TemperatureUnit temperatureUnit() {
        return temperatureUnit;
    }

    public static WindUnit windUnit() {
        return windUnit;
    }

    public static ArrowMode arrowMode() {
        return arrowMode;
    }

    public static HudPosition hudPosition() {
        return hudPosition;
    }

    public static int hudScale() {
        return hudScale;
    }

    public static int hudBackground() {
        return hudBackground;
    }

    public static boolean hudThermometer() {
        return hudThermometer;
    }

    public static boolean hudHumidity() {
        return hudHumidity;
    }

    public static boolean hudGusts() {
        return hudGusts;
    }

    public static int windVolume() {
        return windVolume;
    }

    public static int foliageVolume() {
        return foliageVolume;
    }

    public static int sandVolume() {
        return sandVolume;
    }

    /** Whether the onset of a gust is heard as a swell over the steady wind. */
    public static boolean gustSwells() {
        return gustSwells;
    }

    public static void setHudPosition(HudPosition p) {
        hudPosition = p;
        save();
    }

    public static void setHudScale(int percent) {
        hudScale = clamp(percent, 50, 200);
        save();
    }

    public static void setHudBackground(int percent) {
        hudBackground = clamp(percent, 0, 100);
        save();
    }

    public static void setHudThermometer(boolean on) {
        hudThermometer = on;
        save();
    }

    public static void setHudHumidity(boolean on) {
        hudHumidity = on;
        save();
    }

    public static void setHudGusts(boolean on) {
        hudGusts = on;
        save();
    }

    public static void setWindVolume(int percent) {
        windVolume = clamp(percent, 0, 200);
        save();
    }

    public static void setFoliageVolume(int percent) {
        foliageVolume = clamp(percent, 0, 200);
        save();
    }

    public static void setSandVolume(int percent) {
        sandVolume = clamp(percent, 0, 200);
        save();
    }

    public static void setGustSwells(boolean on) {
        gustSwells = on;
        save();
    }

    /** Whether shader packs get the regional weather (clouds, storms and rain shafts to the horizon). */
    public static boolean shaderWeather() {
        return shaderWeather;
    }

    public static void setShaderWeather(boolean on) {
        shaderWeather = on;
        save();
    }

    /** Whether Photon packs in the shaderpacks folder get a patched copy that draws the regional weather. */
    public static boolean autoPatchPhoton() {
        return autoPatchPhoton;
    }

    public static void setAutoPatchPhoton(boolean on) {
        autoPatchPhoton = on;
        save();
    }

    /** Metres per block of the last world played with a shader pack (Photon's cloud scale). */
    public static float packScale() {
        return packScale;
    }

    public static int packSeaLevel() {
        return packSeaLevel;
    }

    public static void setPackWorld(float metresPerBlock, int seaLevel) {
        packScale = Math.max(0.5f, Math.min(60f, metresPerBlock));
        packSeaLevel = seaLevel;
        save();
    }

    public static MapFill mapFill() {
        return mapFill;
    }

    public static void setMapFill(MapFill fill) {
        mapFill = fill;
        save();
    }

    public static boolean mapWind() {
        return mapWind;
    }

    public static void setMapWind(boolean on) {
        mapWind = on;
        save();
    }

    /** How opaque the colour fill is on the map, in percent. */
    public static int mapOpacity() {
        return mapOpacity;
    }

    public static void setMapOpacity(int percent) {
        mapOpacity = clamp(percent, 10, 100);
        save();
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static void setWeatherDisplay(boolean on) {
        weatherDisplay = on;
        save();
    }

    public static void setWindSounds(boolean on) {
        windSounds = on;
        save();
    }

    public static void setTemperatureUnit(TemperatureUnit unit) {
        temperatureUnit = unit;
        save();
    }

    public static void setWindUnit(WindUnit unit) {
        windUnit = unit;
        save();
    }

    public static void setArrowMode(ArrowMode mode) {
        arrowMode = mode;
        save();
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    public static void load() {
        Path p = file();
        if (!Files.isRegularFile(p)) return;
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(p)) {
            props.load(in);
        } catch (IOException e) {
            LOG.warn("Could not read {}", p, e);
            return;
        }
        weatherDisplay = !"false".equalsIgnoreCase(props.getProperty("weather_display", "true").trim());
        windSounds = !"false".equalsIgnoreCase(props.getProperty("wind_sounds", "true").trim());
        temperatureUnit = parse(TemperatureUnit.class, props.getProperty("temperature_unit"), TemperatureUnit.CELSIUS);
        windUnit = parse(WindUnit.class, props.getProperty("wind_unit"), WindUnit.KMH);
        arrowMode = parse(ArrowMode.class, props.getProperty("wind_arrow"), ArrowMode.VIEW);
        hudPosition = parse(HudPosition.class, props.getProperty("hud_position"), HudPosition.LEFT_OF_HOTBAR);
        hudScale = number(props, "hud_scale", 100, 50, 200);
        hudBackground = number(props, "hud_background", 35, 0, 100);
        hudThermometer = flag(props, "hud_thermometer");
        hudHumidity = flag(props, "hud_humidity");
        hudGusts = flag(props, "hud_gusts");
        windVolume = number(props, "wind_volume", 100, 0, 200);
        foliageVolume = number(props, "foliage_volume", 100, 0, 200);
        sandVolume = number(props, "sand_volume", 100, 0, 200);
        gustSwells = flag(props, "gust_swells");
        shaderWeather = flag(props, "shader_weather");
        autoPatchPhoton = flag(props, "auto_patch_photon");
        mapFill = parse(MapFill.class, props.getProperty("map_fill"), MapFill.NONE);
        mapWind = "true".equalsIgnoreCase(props.getProperty("map_wind", "false").trim());
        mapOpacity = number(props, "map_opacity", 55, 10, 100);
        cloudQuality = parse(CloudQuality.class, props.getProperty("cloud_quality"), CloudQuality.HIGH);
        cloudShadows = flag(props, "cloud_shadows");
        cloudReplacePack = flag(props, "cloud_replace_pack");
        cloudDistanceKm = number(props, "cloud_distance_km", 0, 0, 300);
        calendar = flag(props, "calendar");
        calendarPosition = parse(CalendarPosition.class, props.getProperty("calendar_position"), CalendarPosition.TOP_LEFT);
        try {
            packScale = Math.max(0.5f, Math.min(60f, Float.parseFloat(props.getProperty("pack_scale", "5").trim())));
            packSeaLevel = Integer.parseInt(props.getProperty("pack_sea_level", "63").trim());
        } catch (NumberFormatException e) {
            packScale = 5f;
            packSeaLevel = 63;
        }
    }

    private static boolean flag(Properties props, String key) {
        return !"false".equalsIgnoreCase(props.getProperty(key, "true").trim());
    }

    private static int number(Properties props, String key, int fallback, int lo, int hi) {
        String raw = props.getProperty(key);
        if (raw == null) return fallback;
        try {
            return clamp(Integer.parseInt(raw.trim()), lo, hi);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, E fallback) {
        if (raw == null) return fallback;
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static void save() {
        Properties props = new Properties();
        props.setProperty("weather_display", Boolean.toString(weatherDisplay));
        props.setProperty("wind_sounds", Boolean.toString(windSounds));
        props.setProperty("temperature_unit", temperatureUnit.name().toLowerCase(Locale.ROOT));
        props.setProperty("wind_unit", windUnit.name().toLowerCase(Locale.ROOT));
        props.setProperty("wind_arrow", arrowMode.name().toLowerCase(Locale.ROOT));
        props.setProperty("hud_position", hudPosition.name().toLowerCase(Locale.ROOT));
        props.setProperty("hud_scale", Integer.toString(hudScale));
        props.setProperty("hud_background", Integer.toString(hudBackground));
        props.setProperty("hud_thermometer", Boolean.toString(hudThermometer));
        props.setProperty("hud_humidity", Boolean.toString(hudHumidity));
        props.setProperty("hud_gusts", Boolean.toString(hudGusts));
        props.setProperty("wind_volume", Integer.toString(windVolume));
        props.setProperty("foliage_volume", Integer.toString(foliageVolume));
        props.setProperty("sand_volume", Integer.toString(sandVolume));
        props.setProperty("gust_swells", Boolean.toString(gustSwells));
        props.setProperty("shader_weather", Boolean.toString(shaderWeather));
        props.setProperty("auto_patch_photon", Boolean.toString(autoPatchPhoton));
        props.setProperty("pack_scale", Float.toString(packScale));
        props.setProperty("pack_sea_level", Integer.toString(packSeaLevel));
        props.setProperty("map_fill", mapFill.name().toLowerCase(Locale.ROOT));
        props.setProperty("map_wind", Boolean.toString(mapWind));
        props.setProperty("map_opacity", Integer.toString(mapOpacity));
        props.setProperty("cloud_quality", cloudQuality.name().toLowerCase(Locale.ROOT));
        props.setProperty("cloud_shadows", Boolean.toString(cloudShadows));
        props.setProperty("cloud_replace_pack", Boolean.toString(cloudReplacePack));
        props.setProperty("cloud_distance_km", Integer.toString(cloudDistanceKm));
        props.setProperty("calendar", Boolean.toString(calendar));
        props.setProperty("calendar_position", calendarPosition.name().toLowerCase(Locale.ROOT));
        Path p = file();
        try {
            Files.createDirectories(p.getParent());
            try (OutputStream out = Files.newOutputStream(p)) {
                props.store(out, "Terrain Diffusion: settings of this game (weather display, wind sounds). "
                        + "temperature_unit: celsius|fahrenheit; wind_unit: kmh|ms|mph|knots|beaufort; wind_arrow: view|north; "
                        + "hud_position: left_of_hotbar|right_of_hotbar|top_left|top_right|bottom_left|bottom_right; "
                        + "hud_scale 50-200, hud_background 0-100, *_volume 0-200 (percent); "
                        + "map_fill: none|temperature|precipitation; map_opacity 10-100 (percent); "
                        + "cloud_quality: low|medium|high|ultra; cloud_distance_km 0 (to the horizon) or 10-300; "
                        + "calendar_position: top_left|top_right");
            }
        } catch (IOException e) {
            LOG.warn("Could not write {}", p, e);
        }
    }
}

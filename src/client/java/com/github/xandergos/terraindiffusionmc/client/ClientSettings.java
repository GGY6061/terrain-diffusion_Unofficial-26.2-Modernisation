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

    public enum ArrowMode {
        VIEW("Relative to view"), NORTH("North up");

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
        Path p = file();
        try {
            Files.createDirectories(p.getParent());
            try (OutputStream out = Files.newOutputStream(p)) {
                props.store(out, "Terrain Diffusion: settings of this game (weather display, wind sounds). "
                        + "temperature_unit: celsius|fahrenheit; wind_unit: kmh|ms|mph|knots|beaufort; wind_arrow: view|north");
            }
        } catch (IOException e) {
            LOG.warn("Could not write {}", p, e);
        }
    }
}

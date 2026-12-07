package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;

/**
 * The weather flags of FINAL_ATMOSPHERE §10.7, read through {@link TerrainDiffusionConfig}
 * ({@code config/terrain-diffusion-mc.properties}). Each call reads the current value. Frozen (B0): a default changes
 * only through a CC (WP2 flips {@code weather.physics} after its gate, WP3 {@code weather.micro} after its gate).
 */
public final class WeatherConfig {
    private WeatherConfig() {}

    public enum Physics { LEGACY, PHYSICAL }

    public enum Micro { OFF, DIAGNOSTIC }

    /** {@code weather.regional} (existing): regional weather instead of vanilla's world-wide cycle. Default true. */
    public static boolean regional() {
        return TerrainDiffusionConfig.regionalWeather();
    }

    /** {@code weather.physics = legacy | physical}. Default legacy. */
    public static Physics physics() {
        return "physical".equals(TerrainDiffusionConfig.readString("weather.physics", "legacy")) ? Physics.PHYSICAL : Physics.LEGACY;
    }

    /** {@code weather.micro = off | diagnostic}. Default off until the WP3 gate. */
    public static Micro micro() {
        return "diagnostic".equals(TerrainDiffusionConfig.readString("weather.micro", "off")) ? Micro.DIAGNOSTIC : Micro.OFF;
    }

    /** {@code weather.fine}: reserved for the Phase 4 fine nest; only {@code off} exists. */
    public static String fine() {
        return TerrainDiffusionConfig.readString("weather.fine", "off");
    }

    /** {@code weather.sim.radiusKm}: radius of the regional sim around player groups, km. Default 300, clamped to 50..600. */
    public static double simRadiusKm() {
        double r = TerrainDiffusionConfig.readDouble("weather.sim.radiusKm", 300.0);
        return Double.isNaN(r) ? 300.0 : Math.max(50.0, Math.min(600.0, r));
    }

    /** {@code weather.calibration = offline | off}. Default offline. */
    public static boolean calibrationOffline() {
        return !"off".equals(TerrainDiffusionConfig.readString("weather.calibration", "offline"));
    }

    /** {@code weather.debug.perf}: stage timers ({@code WeatherPerf}) logged. Default false. */
    public static boolean debugPerf() {
        return TerrainDiffusionConfig.readBoolean("weather.debug.perf", false);
    }
}

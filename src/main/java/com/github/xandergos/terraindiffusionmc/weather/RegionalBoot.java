package com.github.xandergos.terraindiffusionmc.weather;

/**
 * WP2: registers the climate atlas, the driver and the regional engine in {@link WeatherRuntime} when
 * {@code weather.physics=physical}. Empty in B0.
 */
public final class RegionalBoot {
    private RegionalBoot() {}

    /** Called once by {@link WeatherBootstrap#init()}. */
    public static void init() {
    }
}

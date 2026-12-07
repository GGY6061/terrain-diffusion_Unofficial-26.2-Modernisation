package com.github.xandergos.terraindiffusionmc.weather;

/**
 * Starts the weather work packages in a fixed order, once, at the end of {@code TerrainDiffusionMc.onInitialize}.
 * Each owner installs its implementations into {@link WeatherRuntime} from its own {@code init()}; in the B0 base every
 * {@code init()} is empty, so nothing changes. Frozen (B0). The client side starts from
 * {@code TerrainDiffusionMcClient} through {@code WeatherClientNet.init()} (WP3).
 */
public final class WeatherBootstrap {
    private WeatherBootstrap() {}

    private static boolean done;

    public static synchronized void init() {
        if (done) return;
        done = true;
        WeatherCommands.init();   // WP1: /td-weather sub-commands, clock, legacy engine, world hooks
        RegionalBoot.init();      // WP2: atlas, driver and regional engine when weather.physics=physical
        WeatherNet.init();        // WP3: payload registrations, micro engine, pages
    }
}

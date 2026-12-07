package com.github.xandergos.terraindiffusionmc.client;

/**
 * WP3: receivers of the new weather payloads, the {@code td-weather-client} decode executor, the swap of decoded pages
 * on the client thread and {@code WeatherRuntime.setClient(...)}. Empty in B0.
 */
public final class WeatherClientNet {
    private WeatherClientNet() {}

    /** Called once from {@code TerrainDiffusionMcClient.onInitializeClient}, after the weather receiver. */
    public static void init() {
    }
}

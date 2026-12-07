package com.github.xandergos.terraindiffusionmc.weather.core;

import java.util.List;

/**
 * L6 point diagnosis (FINAL_ATMOSPHERE §3.2, §4.3, §5.7, §7.2): free-air and BL profiles, natural-terrain speed-up and
 * shelter, micro terms, gust intensity, precipitation type, sun and beam. The server ({@code WeatherService.air}) and the
 * client ({@code ClientWeather.air}) run the same code over their views. Pure, allocation-free, any thread.
 * Owner WP1: signatures frozen in B0, bodies are WP1's.
 */
public final class AirModel {
    private AirModel() {}

    /**
     * Full diagnosis at a point.
     *
     * @param r          L3 sample at (xM, zM); never null (Stubs.REGIONAL outside coverage)
     * @param m          L5 sample at (xM, zM); never null (Stubs.neutral when no micro field)
     * @param t          block-scale natural terrain from the ring scan ({@link LocalWindKernel}); {@code t.valid} false if none
     * @param sun        the sun now at the point ({@link SunModel#at})
     * @param cells      convective cells within 20 km (RegionalView.cells), possibly empty
     * @param xM         world metres (block × mpb), +x east
     * @param zM         world metres, +z south
     * @param heightAslM height of the point above sea level, m
     * @param mpb        metres per block (block y outputs are {@code seaLevelY + height/mpb})
     * @param seaLevelY  block y of the sea surface
     * @param out        filled with every field except yearPhase, source and generation (set by the caller)
     */
    public static void diagnose(RegionalSample r, MicroSample m, PointTerrain t, SunState sun, List<ConvCell> cells,
                                double xM, double zM, double heightAslM, double mpb, int seaLevelY, AirOut out) {
        throw new UnsupportedOperationException("WP1");
    }

    /**
     * {@code airLite}: temperature, humidity, precipitation rate and type only (mobs, crops, BiomeMixin). No ring scan,
     * no cells; ≤ 10 µs. Wind, gust, cloud and sun fields of {@code out} are left as they are.
     *
     * @param groundAslM natural ground at the point, m a.s.l.; NaN to use the micro or regional ground
     */
    public static void diagnoseLite(RegionalSample r, MicroSample m, SunState sun, double xM, double zM, double heightAslM,
                                    double groundAslM, double mpb, int seaLevelY, AirOut out) {
        throw new UnsupportedOperationException("WP1");
    }
}

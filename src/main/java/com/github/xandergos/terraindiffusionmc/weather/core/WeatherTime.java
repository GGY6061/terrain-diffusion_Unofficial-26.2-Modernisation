package com.github.xandergos.terraindiffusionmc.weather.core;
/** Monotonic weather time and the overworld clock, published by WeatherClock (WP1); Stubs.TIME until then. */
public interface WeatherTime {
    double seconds();     // game seconds since world start, monotonic (sleep and /time jumps included as forward steps)
    long clock();         // getOverworldClockTime() at the last server tick
    long generation();    // bumps on clock jumps, /weather forcing changes and rebuilds
}

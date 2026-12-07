package com.github.xandergos.terraindiffusionmc.weather.core;
public interface RegionalView {
    int source();                       // 2 physical, 3 legacy, 4 stub
    long generation();
    double weatherTime();               // weather seconds of this view
    boolean covers(double xM, double zM);
    /** Any thread; allocation-free; never blocks. Outside coverage: climatology values with source 4. */
    void sample(double xM, double zM, RegionalSample out);
    /** Immutable list, possibly empty. */
    java.util.List<ConvCell> cells(double xM, double zM, double radiusM);
}

package com.github.xandergos.terraindiffusionmc.weather.core;
public interface MicroField {
    int source();                       // 0 fine nest, 1 diagnostic, 4 stub
    long generation();
    boolean covers(double xM, double zM);
    void sample(double xM, double zM, MicroSample out);   // any thread; neutral values (source 4) outside coverage
    byte waterKind(int bx, int bz);     // WaterKind ordinal per 4×4 blocks; LAND if unknown
}

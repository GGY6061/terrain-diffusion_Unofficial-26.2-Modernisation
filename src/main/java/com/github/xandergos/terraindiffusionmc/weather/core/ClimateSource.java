package com.github.xandergos.terraindiffusionmc.weather.core;
public interface ClimateSource {
    ClimateCell cell(double xM, double zM);     // never null; non-blocking (nearest ready cell, else Stubs.CELL)
    boolean ready(double xM, double zM);
    boolean calibrated(double xM, double zM);
    float eps(double xM, double zM, int month);              // 1 until calibrated
    float rhCritOffset(double xM, double zM, int month);     // 0 until calibrated
    float modMean(double xM, double zM, int month, int variable /*0 S (K), 1 QT (kg/kg)*/);   // M̄*; 0 until calibrated
}

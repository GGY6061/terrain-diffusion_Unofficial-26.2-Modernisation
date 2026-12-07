package com.github.xandergos.terraindiffusionmc.weather.core;
public interface Driver {
    int FORCING_NONE = 0, FORCING_CLEAR = 1, FORCING_RAIN = 2, FORCING_THUNDER = 3;
    /** Pure and thread-safe: the same (x, z, t, doy, forcing epoch) gives the same output. doy = Season.doyContinuous. */
    void sample(double xM, double zM, double tSec, double doy, DriverSample out);
    void setForcing(int kind, double tStartSec, double tEndSec);   // ramps 60 s in, 300 s out
    long epoch();
}

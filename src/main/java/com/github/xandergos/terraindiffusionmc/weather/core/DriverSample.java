package com.github.xandergos.terraindiffusionmc.weather.core;
/** What the driver prescribes at a point (mutable scratch, one per thread). */
public final class DriverSample {
    public float pAnomHpa;
    public float u850, v850, u500, v500, u250, v250;     // m/s free-air winds (geostrophic + seasonal thermal wind)
    public float theta850K, gammaThetaKPerKm, zTropM, zJetM, invBaseM, invDThetaK;
    public float theta850AnomK;                            // sector anomaly included in theta850K
    public float rhFree, rhBlTarget;                       // 0..1
    public float wLsMs, wFrontMs;                          // m/s (+ up)
    public float frontDistKm; public int frontType;        // signed (+ ahead); 0 none 1 warm 2 cold 3 occluded 4 stationary
    public float frontNormalX, frontNormalZ, ncfr;         // ncfr 0..1
    public float steerU, steerV;                           // system translation, ≤ 15 m/s
    public float lifePhase, slowModeTK, slowModeP;         // slow modes: K, fraction
    public int regime;                                     // 0 zonal 1 blocked 2 trough 3 ridge
    public float forcing;                                  // /weather forcing weight 0..1
}

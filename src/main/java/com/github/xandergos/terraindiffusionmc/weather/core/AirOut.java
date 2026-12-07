package com.github.xandergos.terraindiffusionmc.weather.core;
/** Everything AirModel produces (names = Air and AirDetail components). Callers set yearPhase, source, generation. */
public final class AirOut {
    public float tempC, humidity, windU, windV, gustiness, cloudCover, lowCloud, precipRate; public int precipType;
    public float sunAltitudeDeg, directBeam, diffuse, yearPhase;
    public float dewPointC, wetBulbC, pressureHpa, tFreeC, tDailyMeanC, tClimC;
    public int blTopY, cloudBaseY, cloudTopY, freezingLevelY, snowLevelY, fogTopY;
    public float fog, visibilityM, midCloud, highCloud, capCloud, thunder, thunderDistanceM; public boolean freezingRain, graupel;
    public float snowFraction, accumMmPerGameSecond, freeU, freeV, lowCloudU, lowCloudV, gustPeakFactor, blowingSnow;
    public float snowDepthM, sweMm, soilWetness, recentRainMm; public byte waterKind; public boolean waterFrozen;
    public float waterTempC, iceThicknessM, waveHs, wavePeriodS, swellHs, swellPeriodS, swellDirDeg;
    public float poolDeltaK, microDeltaK, sunAzimuthDeg; public boolean terrainShaded, belowGround;
    public float rimeMmH; public boolean hoar; public int source; public long generation;
}

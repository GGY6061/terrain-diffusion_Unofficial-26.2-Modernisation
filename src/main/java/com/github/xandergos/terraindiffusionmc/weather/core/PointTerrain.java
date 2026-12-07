package com.github.xandergos.terraindiffusionmc.weather.core;
/** Block-scale natural terrain around a point (LocalWind ring scan, WP1; client heightmap on the client). */
public final class PointTerrain {
    public boolean valid, naturalSource;              // naturalSource false = MOTION_BLOCKING_NO_LEAVES fallback
    public double groundY, groundAslM;                // natural ground at the point (block y; metres a.s.l.)
    public float aboveGroundM, ringSpeedUpDS, ringShelter = 1f, upwindHorizonDeg;
    public float channelAxisX, channelAxisZ, channelWeight, tpiBlockM, canopyTopY = Float.NaN;
    public final float[] horizonDeg = new float[8];
}

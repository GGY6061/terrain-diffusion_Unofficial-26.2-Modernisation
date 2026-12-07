package com.github.xandergos.terraindiffusionmc.weather.core;
/** The micro-climate layer's contribution (fine cells ~240 m). Deltas are zero-mean per L3 cell. Mutable scratch. */
public final class MicroSample {
    public int source; public long generation;                     // 0 fine nest, 1 diagnostic, 4 stub
    public float groundM, tpiM, fillDepthM, svf, canopyM, z0M, albedo;
    public final float[] horizonDeg = new float[8];               // N, NE, E, SE, S, SW, W, NW (N = −z)
    public float dT2K, poolDeltaK, poolTopM, dRh;                 // poolTopM NaN when no pool
    public float du10, dv10;                                       // thermal winds (katabatic, valley, breezes), m/s
    public float channelAxisX, channelAxisZ, channelWeight, speedUpDS, shelter = 1f, gapFactor = 1f;
    public float fog, fogTopM, seaFog, seaFogTopM, cumulusLine, convergence;
    public float snowFactor = 1f, blowingSnow, rimeMmH; public boolean hoar;
    public byte waterKind; public float coastDistM, coastNx, coastNz, lakeSurfaceC;
    public float waveHs, wavePeriodS, swellHs, swellPeriodS, swellDirDeg, fetchM; public boolean onshore;
}

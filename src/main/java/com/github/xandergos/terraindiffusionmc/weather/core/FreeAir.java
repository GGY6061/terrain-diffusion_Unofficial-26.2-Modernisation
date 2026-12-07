package com.github.xandergos.terraindiffusionmc.weather.core;

/** Free-atmosphere profiles from the driver's level values (section 3.1, 4.3). */
public final class FreeAir {
    private FreeAir() {}
    public static final double Z850 = 1500.0, Z500 = 5500.0;
    public static double zTrop(double phiEffDeg) { return 16000.0 - 110.0 * phiEffDeg; }
    public static double zJet(double phiEffDeg) { return 0.92 * zTrop(phiEffDeg); }
    public static void wind(float u850, float v850, float u500, float v500, float u250, float v250, double zJetM, double zM, float[] outUV) {
        double u, v;
        if (zM <= Z850) { u = u850; v = v850; }
        else if (zM <= Z500) { double f = (zM - Z850) / (Z500 - Z850); u = u850 + f * (u500 - u850); v = v850 + f * (v500 - v850); }
        else if (zM <= zJetM) { double f = (zM - Z500) / Math.max(1.0, zJetM - Z500); u = u500 + f * (u250 - u500); v = v500 + f * (v250 - v500); }
        else { double s = Math.max(0.4, 1 - (zM - zJetM) / 6000.0); u = u250 * s; v = v250 * s; }
        outUV[0] = (float) u; outUV[1] = (float) v;
    }
    /** Free-air temperature °C at zM from θ850 (K) and dθ/dz (K/km); isothermal above the tropopause. */
    public static double temperatureC(double theta850K, double gammaThetaKPerKm, double zTropM, double zM) {
        double z = Math.min(zM, zTropM);
        double theta = theta850K + gammaThetaKPerKm * (z - Z850) / 1000.0;
        double t850 = Thermo.tFromTheta(theta850K, 850.0), t = t850, p = 850.0;
        for (int i = 0; i < 2; i++) { p = Thermo.pressureHypso(850.0, z - Z850, 0.5 * (t850 + t)); t = Thermo.tFromTheta(theta, p); }
        return t - Thermo.T0;
    }
    /** Pressure (hPa) at zM consistent with temperatureC. */
    public static double pressureHpa(double theta850K, double gammaThetaKPerKm, double zTropM, double zM) {
        double tz = temperatureC(theta850K, gammaThetaKPerKm, zTropM, Math.min(zM, zTropM)) + Thermo.T0;
        double t850 = Thermo.tFromTheta(theta850K, 850.0);
        double p = Thermo.pressureHypso(850.0, Math.min(zM, zTropM) - Z850, 0.5 * (t850 + tz));
        return zM > zTropM ? Thermo.pressureHypso(p, zM - zTropM, tz) : p;
    }
}

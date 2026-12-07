package com.github.xandergos.terraindiffusionmc.weather.core;

import com.github.xandergos.terraindiffusionmc.weather.Season;

/** Climate normals of one 3 km cell (ClimateAtlas, WP2). lapse = β (K/km, ≤ 0); peakMonth −1 = flat. */
public record ClimateCell(float tSeaLevelC, float lapseKPerKm, float amplitudeK, float coldestDoy,
                          float pAnnualMm, float cvPct, int peakMonth, int regime,
                          float sstMeanC, float sstAmplitudeK, float maritime, float distSeaKm,
                          float phiEffDeg, float aridity, float groundMeanM, float groundP5M, boolean sea) {
    public static final int TROPICAL = 0, MONSOON = 1, MEDITERRANEAN = 2, MARITIME = 3, CONTINENTAL = 4, BLEND = 5;
    public static final float SST_COLDEST_DOY = 60f;
    /** Daily-mean climatological temperature at height zM a.s.l. (near the surface). */
    public float tClim(double doy, double zM) {
        return (float) (tSeaLevelC + lapseKPerKm * zM / 1000.0 + amplitudeK * Season.annualShape(doy, coldestDoy));
    }
    public float amplitudeFree(double zM) { return (float) (amplitudeK * Math.max(0.4, 0.7 - 0.025 * zM / 1000.0)); }
    /** Free-air climatology for zM ≥ 1500 m: 6.5 K/km above the 1.5 km level, amplitude A_free(z) (X2). */
    public float tFreeClim(double doy, double zM) {
        double t850 = tSeaLevelC + lapseKPerKm * 1.5;
        return (float) (t850 - 6.5 * (zM - 1500.0) / 1000.0 + amplitudeFree(zM) * Season.annualShape(doy, coldestDoy));
    }
    public float sst(double doy) { return (float) Math.max(-1.8, sstMeanC + sstAmplitudeK * Season.annualShape(doy, SST_COLDEST_DOY)); }
    public float pShare(int month) { return PShare.share(cvPct, peakMonth, month); }
    public float pMonthMm(int month) { return pAnnualMm * pShare(month); }
}

final class PShare {
    private PShare() {}
    private static final double[] KAPPA = new double[301];
    static { for (int i = 0; i <= 300; i++) KAPPA[i] = solve(i / 100.0); }
    static float share(float cvPct, int peakMonth, int month) {
        if (peakMonth < 0 || cvPct <= 0) return 1f / 12f;
        double cv = cvPct / 100.0, d = 2 * Math.PI * (month - peakMonth) / 12.0;
        if (cv <= 0.67) { double c = Math.min(0.95, Math.sqrt(2) * cv); return (float) ((1 + c * Math.cos(d)) / 12.0); }
        double k = KAPPA[(int) Math.min(300, Math.round(cv * 100))], sum = 0;
        for (int m = 0; m < 12; m++) sum += Math.exp(k * Math.cos(2 * Math.PI * m / 12.0));
        return (float) (Math.exp(k * Math.cos(d)) / sum);
    }
    private static double cvOf(double k) {
        double[] s = new double[12]; double sum = 0;
        for (int m = 0; m < 12; m++) { s[m] = Math.exp(k * Math.cos(2 * Math.PI * m / 12.0)); sum += s[m]; }
        double mean = sum / 12, var = 0; for (double x : s) var += (x - mean) * (x - mean);
        return Math.sqrt(var / 12) / mean;
    }
    private static double solve(double cv) {
        double lo = 0, hi = 50;
        for (int it = 0; it < 60; it++) { double mid = 0.5 * (lo + hi); if (cvOf(mid) < cv) lo = mid; else hi = mid; }
        return 0.5 * (lo + hi);
    }
}

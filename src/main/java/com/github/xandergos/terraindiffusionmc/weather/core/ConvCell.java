package com.github.xandergos.terraindiffusionmc.weather.core;
/** A Lagrangian convective cell (W1 clock). kind 0 single, 1 multicell, 2 supercell. Times in game seconds. */
public record ConvCell(long id, float xM, float zM, float radiusM, float coreRadiusM, float age, float life, float peakMmH,
                       float topM, float vxMs, float vzMs, int kind, boolean thunder, boolean hail,
                       float outflowK, float gustFrontRadiusM, float gustFrontMs) {
    /** 0..1: growth 25 %, mature 40 %, decay 35 % down to a 20 % stratiform remnant. */
    public float phase() {
        float p = age / Math.max(1f, life);
        if (p < 0.25f) return p / 0.25f;
        if (p < 0.65f) return 1f;
        return Math.max(0.2f, 1f - 0.8f * (p - 0.65f) / 0.35f);
    }
    public float rateAt(double px, double pz) {
        double dx = px - xM, dz = pz - zM, r2 = (dx * dx + dz * dz) / (coreRadiusM * (double) coreRadiusM);
        return r2 > 9 ? 0f : (float) (peakMmH * phase() * Math.exp(-r2));
    }
    public float accumClock() { return kind == 0 ? 12f : kind == 1 ? 8f : 6f; }
}

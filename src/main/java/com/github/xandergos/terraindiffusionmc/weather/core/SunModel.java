package com.github.xandergos.terraindiffusionmc.weather.core;

import com.github.xandergos.terraindiffusionmc.weather.Season;

/** Physical sun on the fixed vanilla clock: sunrise 06:00 and sunset 18:00, altitude and energy from φ_eff and the date. */
public final class SunModel {
    private SunModel() {}
    public static SunState at(long clock, double phiEffDeg, double observerZM) {
        double doy = Season.doyContinuous(clock), h = Season.hourOfDay(clock);
        double decDeg = Season.declinationDeg(doy), dec = Math.toRadians(decDeg);
        double phi = Math.toRadians(Math.max(0.0, Math.min(66.0, phiEffDeg)));
        double h0 = Math.acos(Math.max(-1.0, Math.min(1.0, -Math.tan(phi) * Math.tan(dec))));
        double dayLen = 24.0 * h0 / Math.PI;
        double omega;                                                                   // hour angle, + afternoon
        if (h >= 6.0 && h < 18.0) omega = h0 * (h - 12.0) / 6.0;
        else { double hn = h >= 18.0 ? h - 18.0 : h + 6.0; omega = h0 + (2 * Math.PI - 2 * h0) * hn / 12.0; }
        double sinAlt = Math.sin(phi) * Math.sin(dec) + Math.cos(phi) * Math.cos(dec) * Math.cos(omega);
        sinAlt = Math.max(-1, Math.min(1, sinAlt));
        double east = -Math.cos(dec) * Math.sin(omega);
        double north = Math.cos(phi) * Math.sin(dec) - Math.sin(phi) * Math.cos(dec) * Math.cos(omega);
        double altDeg = Math.toDegrees(Math.asin(sinAlt));
        double az = (Math.toDegrees(Math.atan2(east, north)) + 360.0) % 360.0;
        double dni = 0, glob = 0;
        if (sinAlt > 0) {
            double am = 1.0 / (sinAlt + 0.50572 * Math.pow(altDeg + 6.07995, -1.6364));      // Kasten & Young 1989
            double hk = Math.max(0, Math.min(5.0, observerZM / 1000.0));                     // Laue 1970
            dni = 1353.0 * ((1 - 0.14 * hk) * Math.pow(0.7, Math.pow(am, 0.678)) + 0.14 * hk); // Meinel & Meinel 1976
            glob = dni * sinAlt / 0.9;                                                         // clear diffuse = 10 % of global
        }
        return new SunState(altDeg, az, east, sinAlt, -north, dni, glob, dayLen, dayLen / 12.0, (24.0 - dayLen) / 12.0, h, decDeg);
    }
    public static double totalCover(double low, double mid, double high) { return 1 - (1 - low) * (1 - mid) * (1 - high); }
    public static double radiativeCover(double low, double mid, double high) { return 1 - (1 - low) * (1 - 0.6 * mid) * (1 - 0.3 * high); }
    public static double globalFactor(double n) { return 1 - 0.75 * Math.pow(Math.max(0, Math.min(1, n)), 3.4); }   // Kasten & Czeplak
    public static double beamTransmission(double low, double mid, double high) { return (1 - low) * (1 - 0.8 * mid) * (1 - 0.35 * high); }
    /** out2 = {directBeam W/m² normal to the beam, diffuse W/m² horizontal}; low includes fog. */
    public static void irradiance(SunState s, double low, double mid, double high, boolean terrainShaded, double[] out2) {
        if (!s.up()) { out2[0] = 0; out2[1] = 0; return; }
        double glob = s.globalClear() * globalFactor(radiativeCover(low, mid, high));
        double beamSky = s.dniClear() * beamTransmission(low, mid, high);
        out2[0] = terrainShaded ? 0 : beamSky;
        out2[1] = Math.max(0, glob - beamSky * s.sinAltitude());
    }
}

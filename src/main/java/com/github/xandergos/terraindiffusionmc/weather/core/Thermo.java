package com.github.xandergos.terraindiffusionmc.weather.core;

/** Moist thermodynamics shared by sim, point diagnosis, client and harness. SI units unless the name says otherwise. */
public final class Thermo {
    private Thermo() {}
    public static final double G = 9.80665, CP = 1004.0, RD = 287.04, RV = 461.5, LV = 2.501e6, T0 = 273.15;
    public static final double EPS = RD / RV, KAPPA = RD / CP, L_OVER_CP = LV / CP;     // 2491 K per kg/kg
    /** The single rain/snow threshold of the mod (wet-bulb, °C) and the logistic scale (K). */
    public static final double TW50 = 0.75, TW_SCALE = 0.5;
    /** Bourgouin (2000) areas in K·m (J/kg × T/g): partial melt, complete melt, refreezing = A0 + slope·A_melt. */
    public static final double MELT_PARTIAL = 56.0, MELT_COMPLETE = 370.0, REFREEZE_A0 = 1390.0, REFREEZE_SLOPE = 0.66;
    public static final int NONE = 0, RAIN = 1, SNOW = 2, SLEET_FREEZING = 3, HAIL = 4;        // Air.precipType

    public static double esatW(double tC) { return 6.112 * Math.exp(17.67 * tC / (tC + 243.5)); }     // hPa, Bolton 1980
    public static double esatI(double tC) { return 6.1115 * Math.exp(22.452 * tC / (tC + 272.55)); }  // hPa, over ice
    public static double qFromE(double eHpa, double pHpa) { return EPS * eHpa / (pHpa - (1 - EPS) * eHpa); }
    public static double eFromQ(double q, double pHpa) { return q * pHpa / (EPS + (1 - EPS) * q); }
    public static double qsat(double tC, double pHpa) { return qFromE(esatW(tC), pHpa); }
    public static double rh(double q, double tC, double pHpa) { return Math.max(0, Math.min(1, eFromQ(q, pHpa) / esatW(tC))); }
    public static double qFromRh(double rh, double tC, double pHpa) { return qFromE(Math.max(0, rh) * esatW(tC), pHpa); }
    /** ICAO standard pressure at zM a.s.l., hPa. */
    public static double pressure(double zM) {
        if (zM <= 11000) return 1013.25 * Math.pow(Math.max(1e-6, 1 - 2.25577e-5 * zM), 5.25588);
        return 226.32 * Math.exp(-(zM - 11000) / 6341.6);
    }
    public static double pressureHypso(double p0Hpa, double dzM, double tMeanK) { return p0Hpa * Math.exp(-G * dzM / (RD * tMeanK)); }
    public static double theta(double tK, double pHpa) { return tK * Math.pow(1000.0 / pHpa, KAPPA); }
    public static double tFromTheta(double thetaK, double pHpa) { return thetaK * Math.pow(pHpa / 1000.0, KAPPA); }
    public static double dewPointFromE(double eHpa) { double l = Math.log(Math.max(1e-9, eHpa) / 6.112); return 243.5 * l / (17.67 - l); }
    public static double dewPoint(double tC, double rh) { return dewPointFromE(Math.max(1e-4, rh) * esatW(tC)); }
    /** Wet-bulb °C: Newton solve of the psychrometric equation (valid −60..+50 °C). */
    public static double wetBulb(double tC, double rh, double pHpa) {
        double e = Math.max(1e-4, Math.min(1, rh)) * esatW(tC);
        double tw = tC - (tC - dewPointFromE(e)) / 3.0;
        for (int i = 0; i < 5; i++) {
            double gp = 6.6e-4 * (1 + 0.00115 * tw) * pHpa;
            double es = esatW(tw);
            double f = es - gp * (tC - tw) - e;
            double df = es * 17.67 * 243.5 / ((tw + 243.5) * (tw + 243.5)) + gp - 6.6e-4 * 0.00115 * pHpa * (tC - tw);
            tw -= f / df;
        }
        return Math.min(tw, tC);
    }
    public static double lclHeight(double tC, double tdC) { return Math.max(0, 125.0 * (tC - tdC)); }             // m (Espy)
    /** Saturated adiabatic lapse rate, K/m. */
    public static double moistLapse(double tC, double pHpa) {
        double tK = tC + T0, qs = qsat(tC, pHpa);
        return G * (1 + LV * qs / (RD * tK)) / (CP + LV * LV * qs * EPS / (RD * tK * tK));
    }
    /** Smith-Barstad uplift sensitivity C_w = ρ_s Γ_m / γ, kg/m³ (γ = environmental lapse, K/m, e.g. 0.0065). */
    public static double upliftSensitivity(double tRefC, double pHpa, double gammaEnvKPerM) {
        double rhoS = esatW(tRefC) * 100.0 / (RV * (tRefC + T0));
        return rhoS * moistLapse(tRefC, pHpa) / gammaEnvKPerM;
    }
    public static double vapourScaleHeight(double tRefC, double gammaEnvKPerM) { double tK = tRefC + T0; return RV * tK * tK / (LV * gammaEnvKPerM); }
    /** From conserved S = θ + (L/cp)·q_v (K) and QT (kg/kg) at p: out3 = {T °C, q_v, q_c}. */
    public static void fromConserved(double sK, double qt, double pHpa, double[] out3) {
        double pi = Math.pow(pHpa / 1000.0, KAPPA);
        double tC = (sK - L_OVER_CP * qt) * pi - T0;
        double qs = qsat(tC, pHpa);
        if (qt <= qs) { out3[0] = tC; out3[1] = qt; out3[2] = 0; return; }
        for (int i = 0; i < 3; i++) {
            qs = qsat(tC, pHpa);
            double f = (tC + T0) / pi + L_OVER_CP * qs - sK;
            double df = 1.0 / pi + L_OVER_CP * qs * 17.67 * 243.5 / ((tC + 243.5) * (tC + 243.5));
            tC -= f / df;
        }
        qs = qsat(tC, pHpa);
        out3[0] = tC; out3[1] = Math.min(qt, qs); out3[2] = Math.max(0, qt - qs);
    }
    public static double snowProbability(double twC) { return 1.0 / (1.0 + Math.exp((twC - TW50) / TW_SCALE)); }
    /** Air.precipType at the ground; warmNoseKm = melting area aloft, coldLayerKm = refreezing area below it (K·m). */
    public static int precipType(double rateMmH, double twSfcC, double tSfcC, double warmNoseKm, double coldLayerKm, boolean hail) {
        if (!(rateMmH > 0)) return NONE;
        if (hail) return HAIL;
        double p = snowProbability(twSfcC);
        if (warmNoseKm >= MELT_COMPLETE) {
            if (coldLayerKm >= REFREEZE_A0 + REFREEZE_SLOPE * warmNoseKm) return SLEET_FREEZING;      // ice pellets
            return tSfcC <= 0 ? SLEET_FREEZING : RAIN;                                                // freezing rain : rain
        }
        if (warmNoseKm >= MELT_PARTIAL) return (tSfcC <= 0 || p >= 0.7) ? SLEET_FREEZING : RAIN;
        return p >= 0.7 ? SNOW : p <= 0.3 ? RAIN : SLEET_FREEZING;
    }
    public static boolean freezingRain(double tSfcC, double warmNoseKm, double coldLayerKm) {
        return tSfcC <= 0 && warmNoseKm >= MELT_COMPLETE && coldLayerKm < REFREEZE_A0 + REFREEZE_SLOPE * warmNoseKm;
    }
    /** Vanilla Biome#getTemperature for mod biomes: exactly 0.15 at Tw = TW50 (snow below, rain above). */
    public static float mcTemperature(double twC) { return (float) (0.15 + 0.045 * (twC - TW50)); }
}

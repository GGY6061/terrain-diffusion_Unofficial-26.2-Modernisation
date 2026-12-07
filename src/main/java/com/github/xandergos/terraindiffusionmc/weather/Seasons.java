package com.github.xandergos.terraindiffusionmc.weather;

/**
 * The seasons of the current (legacy) weather model: a yearly cycle of temperature, rain and
 * sunshine at every place, from the climate the terrain model gives each 7.7 km cell. Pure Java,
 * stateless apart from one scale setting, safe from any thread.
 *
 * <p><b>One hemisphere.</b> The world has no latitude: everywhere January is midwinter and July
 * midsummer, as the calendar says. How strong the seasons are comes from the climate itself:
 * <ul>
 *   <li><b>Temperature.</b> The terrain model's {@code tempStd} channel is WorldClim's BIO4, the
 *   standard deviation of the 12 monthly mean temperatures (x100). For a sine-shaped year the
 *   half-range of the daily mean is about 1.43 BIO4/100: some 13 K in a continental interior,
 *   9 K around the Mediterranean, 7 K on an oceanic coast, under 1 K in the tropics. It already
 *   holds the damping by the sea and the distance from the equator. The coldest day comes 27 days
 *   after the winter solstice in continental climates, up to 37 days in maritime and tropical ones;
 *   the sea surface follows 15 days later still with 0.85 of its own amplitude.</li>
 *   <li><b>Rain.</b> The {@code precipStd} channel is BIO15, the coefficient of variation (%) of
 *   the monthly totals: how seasonal the rain is, not when it falls. When it falls comes from the
 *   other channels: winter rain where it is warm-temperate, sub-humid and not too continental
 *   (Mediterranean), summer rain where it is warm and strongly seasonal (monsoon, savanna) and
 *   where the year is continental (summer showers), late autumn rain elsewhere (oceanic). The
 *   regimes blend smoothly, and the factor has a yearly mean of exactly 1, so the annual totals of
 *   the climate stay as they were.</li>
 *   <li><b>Sun.</b> An effective latitude, from the sea-level temperature and the amplitude, makes
 *   summer days hotter and winter days flatter (the day-night swing), and places the sun.
 *   Vanilla's day length is unchanged.</li>
 * </ul>
 */
public final class Seasons {
    private Seasons() {}

    /** Scale of the temperature seasons (config {@code weather.seasons.scale}, 0..2; 1 = the climate's own). */
    private static volatile float scale = 1f;

    /** Fallback amplitude (K) where the climate is not known, and fallback BIO15 (%). */
    static final float DEFAULT_AMPLITUDE = 8f, DEFAULT_CV = 40f;

    public static void setScale(double s) {
        scale = Double.isNaN(s) ? 1f : (float) Math.max(0.0, Math.min(2.0, s));
    }

    public static float scale() {
        return scale;
    }

    static float sm(float x, float a, float b) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }

    // ------------------------------------------------------------------
    // Temperature
    // ------------------------------------------------------------------

    /** Half-range (K) of the daily mean temperature over the year, from BIO4 (SD of the monthly means x100). */
    public static float amplitude(float tStd) {
        return Math.min(30f, climateAmplitude(tStd) * scale);
    }

    /** The climate's own amplitude (K), without the config scale: for telling climates apart. */
    public static float climateAmplitude(float tStd) {
        if (Float.isNaN(tStd)) return DEFAULT_AMPLITUDE;
        return Math.max(0.2f, Math.min(30f, 1.431f * tStd / 100f));
    }

    /** Day of the year (0 = 1 Jan) of the coldest day: 27 days after the winter solstice inland, 37 by the sea. */
    public static float coldestDoy(float a) {
        return (355f + 27f + 10f * (1f - sm(a, 4f, 10f))) % 365f;
    }

    /**
     * The day's mean temperature against the annual mean (degC) on land, day of the year doy (NaN: no seasons),
     * BIO4 tStd (NaN where unknown). Mean 0 over the year.
     */
    public static float tempOffset(double doy, float tStd) {
        if (Double.isNaN(doy)) return 0f;
        float ac = climateAmplitude(tStd), a = Math.min(30f, ac * scale);
        return a <= 0f ? 0f : (float) (a * Season.annualShape(doy, coldestDoy(ac)));
    }

    /** The same at the sea surface: 0.85 of the sea cell's own amplitude, 15 days later than the land. */
    public static float seaOffset(double doy, float tStd) {
        if (Double.isNaN(doy)) return 0f;
        float ac = climateAmplitude(tStd), a = Math.min(30f, ac * scale);
        return a <= 0f ? 0f : (float) (0.85f * a * Season.annualShape(doy, (coldestDoy(ac) + 15f) % 365f));
    }

    /** Sea-level equivalent of a mean annual temperature at a ground elevation (m). */
    public static float t0(float t, float elev) {
        return t + 0.0065f * Math.max(0f, Float.isNaN(elev) ? 0f : elev);
    }

    /**
     * Effective latitude (degrees, 0..70) of a place, for the sun only: from its sea-level mean temperature and its
     * seasonal amplitude (the amplitude before the config scale is the better guide, but either is fine).
     */
    public static float phiEff(float t0, float a) {
        float pt = 62f - 1.9f * t0, pa = (float) (66.0 * (1.0 - Math.exp(-a / 9.0)));
        return Math.max(0f, Math.min(70f, 0.5f * pt + 0.5f * pa));
    }

    /** Factor on the day-night swing: longer days and a higher sun in summer, up to +-30% far from the equator. */
    public static float sunFactor(double doy, float phi) {
        if (Double.isNaN(doy)) return 1f;
        return (float) (1.0 + 0.3 * sm(phi, 0f, 60f) * Math.cos(2 * Math.PI * (doy - 172.0) / Season.DAYS_PER_YEAR));
    }

    // ------------------------------------------------------------------
    // Precipitation
    // ------------------------------------------------------------------

    /** Wettest day of each regime: Mediterranean mid-December, monsoon 20 July, continental 5 July, oceanic 10 November. */
    static final float PEAK_MED = 349f, PEAK_MON = 200f, PEAK_CONT = 186f, PEAK_MAR = 314f;
    /** kappa of exp(kappa cos) whose 12 monthly totals have a CV of i/100, and that shape's yearly mean. */
    private static final double[] KAPPA = new double[301], NORM = new double[301];

    static {
        for (int i = 0; i <= 300; i++) {
            double cv = i / 100.0, lo = 0, hi = 30;
            for (int it = 0; it < 60; it++) {
                double mid = 0.5 * (lo + hi);
                if (cvOf(mid) < cv) lo = mid;
                else hi = mid;
            }
            KAPPA[i] = 0.5 * (lo + hi);
            double s = 0;
            for (int d = 0; d < 365; d++) s += Math.exp(KAPPA[i] * Math.cos(2 * Math.PI * (d + 0.5) / 365.0));
            NORM[i] = s / 365.0;
        }
    }

    /** CV of the 12 monthly totals (per day of month) of exp(k cos) over the year. */
    private static double cvOf(double k) {
        double[] m = new double[12];
        for (int d = 0; d < 365; d++) m[Season.monthOfDoy(d)] += Math.exp(k * Math.cos(2 * Math.PI * (d + 0.5) / 365.0));
        double sum = 0;
        for (int i = 0; i < 12; i++) {
            m[i] = m[i] / Season.monthLength(i);
            sum += m[i];
        }
        double mean = sum / 12, var = 0;
        for (double x : m) var += (x - mean) * (x - mean);
        return Math.sqrt(var / 12) / mean;
    }

    /**
     * The rain regime of a place, packed as {@code phase + 1000 * round(cvEff * 100)}: the wettest day of the year
     * (0..365) and the effective CV of the monthly totals (mixed regimes cancel to a flatter year).
     *
     * @param t0    sea-level equivalent mean temperature (degC)
     * @param a     temperature amplitude (K) at scale 1
     * @param p     annual precipitation (mm)
     * @param t     mean temperature at the ground (degC)
     * @param cvPct BIO15 (%), NaN where unknown
     */
    public static float regime(float t0, float a, float p, float t, float cvPct) {
        float cv = Float.isNaN(cvPct) ? DEFAULT_CV / 100f : Math.max(0f, Math.min(2.5f, cvPct / 100f));
        float hi = p / Math.max(60f, 350f + 45f * t);   // humidity index P/PET (HydroNetwork's PET)
        float wMed = sm(t0, 11f, 14f) * (1f - sm(t0, 21f, 24f)) * (1f - sm(hi, 0.75f, 1.0f)) * (1f - sm(a, 13f, 16f))
                * sm(cv, 0.25f, 0.45f);
        float wMon = sm(t0, 18f, 23f) * sm(cv, 0.4f, 0.8f) * (1f - wMed);
        float wCont = sm(a, 8f, 12f) * (1f - wMed) * (1f - wMon);
        float wMar = Math.max(0f, 1f - wMed - wMon - wCont);
        double c = wMed * cosD(PEAK_MED) + wMon * cosD(PEAK_MON) + wCont * cosD(PEAK_CONT) + wMar * cosD(PEAK_MAR);
        double s = wMed * sinD(PEAK_MED) + wMon * sinD(PEAK_MON) + wCont * sinD(PEAK_CONT) + wMar * sinD(PEAK_MAR);
        double mag = Math.min(1.0, Math.hypot(c, s));
        double ph = Math.atan2(s, c) * 365.0 / (2 * Math.PI);
        if (ph < 0) ph += 365;
        int cvi = (int) Math.round(Math.min(3.0, cv * mag) * 100.0);
        return (float) (Math.min(364.9, ph) + 1000.0 * cvi);
    }

    public static float regimePhase(float regime) {
        return regime % 1000f;
    }

    public static float regimeCv(float regime) {
        return (float) Math.floor(regime / 1000f) / 100f;
    }

    private static double cosD(float doy) {
        return Math.cos(2 * Math.PI * doy / 365.0);
    }

    private static double sinD(float doy) {
        return Math.sin(2 * Math.PI * doy / 365.0);
    }

    /** Seasonal factor on the share of the time it rains, day of the year doy: yearly mean 1. */
    public static float precipFactor(double doy, float regime) {
        if (Double.isNaN(doy)) return 1f;
        int i = Math.max(0, Math.min(300, (int) Math.floor(regime / 1000f)));
        float phase = regime - 1000f * i;
        return (float) (Math.exp(KAPPA[i] * Math.cos(2 * Math.PI * (doy - phase) / 365.0)) / NORM[i]);
    }
}

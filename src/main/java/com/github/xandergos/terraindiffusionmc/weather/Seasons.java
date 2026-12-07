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
 *   half-range of the daily mean is about 1.43 BIO4/100, corrected for the terrain model's bias
 *   ({@link #climateAmplitude}): some 13 K in a continental interior, 9-10 K around the Mediterranean
 *   and in hot deserts, 8 K on a wet temperate coast, about 1 K in the wet tropics. The coldest day
 *   comes 27 days after the winter solstice in continental climates, up to 37 days in maritime and
 *   tropical ones; the sea surface has its own, smaller cycle from its warmth, coldest in early March.</li>
 *   <li><b>Rain.</b> The {@code precipStd} channel is BIO15, the coefficient of variation (%) of
 *   the monthly totals: how seasonal the rain is, not when it falls. When it falls comes from the
 *   other channels: winter rain where it is strongly seasonal, warm-temperate, sub-humid and not too
 *   continental (Mediterranean), spring rain in warm deserts, summer rain where it is warm, humid enough
 *   and strongly seasonal (monsoon, savanna) and where the year is continental (summer showers), late
 *   autumn rain elsewhere (oceanic). The regimes blend smoothly; the factor has a yearly mean of 1 and
 *   {@link #rainFraction} keeps the year's mean share of rainy time, so the annual totals of the climate
 *   stay about as they were.</li>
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

    /** Humidity index P/PET of a climate: annual precipitation (mm) over HydroNetwork's PET at mean temperature t. */
    public static float humidityIndex(float p, float t) {
        return p / Math.max(60f, 350f + 45f * t);
    }

    /**
     * The climate's own half-range (K) of the daily mean temperature over the year, before the config scale: from
     * BIO4 tStd (SD of the monthly means x100, NaN where unknown) with the terrain model's bias taken out. The model's
     * SD falls about 0.33 K per K of mean temperature whatever the rain (14 K below -10 degC, 7.6 at 10-15, 4.7-5.0
     * above 26): about right in cold and temperate climates, 3-4 K too high in the wet tropics (Earth 0.5-2) and too
     * low in hot deserts (Earth 5-8). So:
     * <ul>
     *   <li>warm and humid (sea-level mean 20-25 degC and up, P/PET 0.7-1.4 and up): down to 0.15 of it, so
     *   rainforests stay nearly flat and monsoon coasts keep a few K;</li>
     *   <li>hot and arid (P/PET under 0.25-0.5): up to 1.4x, but never a warmest month's mean above 38 degC
     *   (Earth's hottest);</li>
     *   <li>wet temperate (P/PET 0.8-1.5, mean 4-8 degC and up, not warm): down to 0.65x, Earth's oceanic climates.</li>
     * </ul>
     *
     * @param t    mean annual temperature at the ground (degC), NaN: 10
     * @param p    annual precipitation (mm), NaN: 700
     * @param elev ground elevation (m), NaN: 0
     */
    public static float climateAmplitude(float tStd, float t, float p, float elev) {
        if (Float.isNaN(t)) t = 10f;
        if (Float.isNaN(p)) p = 700f;
        float raw = Float.isNaN(tStd) ? DEFAULT_AMPLITUDE : 1.431f * Math.max(0f, tStd) / 100f;
        float warm = sm(t0(t, elev), 20f, 25f), hi = humidityIndex(p, t);
        float a = raw * (1f - 0.85f * warm * sm(hi, 0.7f, 1.4f))
                * (1f - 0.35f * sm(hi, 0.8f, 1.5f) * sm(t, 4f, 8f) * (1f - warm));
        float boost = 1f + 0.4f * warm * (1f - sm(hi, 0.25f, 0.5f));
        if (boost > 1f) a = Math.max(a, Math.min(a * boost, 38f - t));
        return Math.max(0.2f, Math.min(30f, a));
    }

    /** Day of the year (0 = 1 Jan) of the coldest day: 27 days after the winter solstice inland, 37 by the sea. */
    public static float coldestDoy(float a) {
        return (355f + 27f + 10f * (1f - sm(a, 4f, 10f))) % 365f;
    }

    /**
     * The day's mean temperature against the annual mean (degC) on land, day of the year doy (NaN: no seasons), for a
     * climate amplitude ac ({@link #climateAmplitude}, before the config scale). Mean 0 over the year.
     */
    public static float tempOffset(double doy, float ac) {
        if (Double.isNaN(doy)) return 0f;
        float a = Math.min(30f, ac * scale);
        return a <= 0f ? 0f : (float) (a * Season.annualShape(doy, coldestDoy(ac)));
    }

    /** Coldest day of the sea surface: 3 March (warmest early September), some 40 days after the land. */
    static final float SEA_COLDEST_DOY = 62f;

    /**
     * The same at the sea surface, from the sea's own mean temperature tSea (degC). The terrain model's seasonality is
     * a land climate's and means nothing over the sea, so the sea's half-range comes from its warmth alone: 0.7 K in
     * the tropics, about 4 K at 18 degC, at most 5.5 K (Earth's mid-latitude and enclosed seas 3-6 K).
     */
    public static float seaOffset(double doy, float tSea) {
        if (Double.isNaN(doy)) return 0f;
        float a = Math.max(0.7f, Math.min(5.5f, 0.45f * (27f - (Float.isNaN(tSea) ? 15f : tSea)))) * scale;
        return a <= 0f ? 0f : (float) (a * Season.annualShape(doy, SEA_COLDEST_DOY));
    }

    /** Sea-level equivalent of a mean annual temperature at a ground elevation (m). */
    public static float t0(float t, float elev) {
        return t + 0.0065f * Math.max(0f, Float.isNaN(elev) ? 0f : elev);
    }

    /**
     * Effective latitude (degrees, 0..70) of a place, for the sun only: from its sea-level mean temperature and its
     * seasonal amplitude ({@link #climateAmplitude}).
     */
    public static float phiEff(float t0, float a) {
        float pt = 62f - 1.9f * t0, pa = (float) (66.0 * (1.0 - Math.exp(-a / 9.0)));
        return Math.max(0f, Math.min(70f, 0.5f * pt + 0.5f * pa));
    }

    /** cos of the season: 1 at the summer solstice (21 June), -1 at the winter solstice. */
    private static double summer(double doy) {
        return Math.cos(2 * Math.PI * (doy - 172.0) / Season.DAYS_PER_YEAR);
    }

    /**
     * Factor on the day-night swing: longer days and a higher sun in summer, up to +30% far from the equator; short
     * winter days with a low sun take up to 70% of it away from 50-70 degrees (the polar night has almost none).
     */
    public static float sunFactor(double doy, float phi) {
        if (Double.isNaN(doy)) return 1f;
        double c = summer(doy);
        return (float) (1.0 + 0.3 * sm(phi, 0f, 60f) * c - 0.4 * sm(phi, 30f, 65f) * Math.max(0.0, -c));
    }

    /**
     * Factor on the warm and cold spells: away from the tropics winter weather swings about twice as far as summer
     * weather (x1.4 in midwinter, x0.6 in midsummer from 60 degrees); and a hot summer's upside is damped, so the
     * hottest climates do not reach beyond Earth's record heat.
     *
     * @param spell the spell (K) before the factor
     * @param mean  the day's mean temperature without the spell (degC)
     */
    public static float spell(double doy, float phi, float spell, float mean) {
        if (Double.isNaN(doy)) return spell;
        float s = (float) (spell * (1.0 - 0.4 * sm(phi, 30f, 60f) * summer(doy)));
        return s > 0f ? s * (1f - 0.5f * sm(mean, 28f, 36f)) : s;
    }

    // ------------------------------------------------------------------
    // Precipitation
    // ------------------------------------------------------------------

    /**
     * Wettest day of each regime: Mediterranean mid-December, monsoon 20 July, continental 5 July, oceanic 10 November,
     * warm desert mid-March (late winter and spring storms).
     */
    static final float PEAK_MED = 349f, PEAK_MON = 200f, PEAK_CONT = 186f, PEAK_MAR = 314f, PEAK_ARID = 75f;
    /** kappa of exp(kappa cos) whose 12 monthly totals have a CV of i/100, and that shape's yearly mean. */
    private static final double[] KAPPA = new double[301], NORM = new double[301];

    /** Lowest share of the time it rains in a dry season, and the highest without seasons (and in a mean season). */
    static final float FRAC_FLOOR = 0.002f, FRAC_CAP = 0.7f;
    /** Steps of the table of gains: the share of the time it rains without seasons, FRAC_CAP (j/steps)^2. */
    private static final int GAIN_STEPS = 35;
    /**
     * GAIN[i][j]: the factor on the seasonal share that keeps the year's mean of the clamped share
     * ({@link #rainFraction}) at the share without seasons, FRAC_CAP (j / GAIN_STEPS)^2, for the shape of CV i/100. Where
     * the wet season saturates (a monsoon) the dry season takes the rest; where the floor adds rain (a desert's dry
     * season) the wet season gives it back.
     */
    private static final float[][] GAIN = new float[301][GAIN_STEPS + 1];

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
        final int days = 73;   // every fifth day: the shapes are smooth
        double[] e = new double[days];
        for (int i = 0; i <= 300; i++) {
            for (int d = 0; d < days; d++) e[d] = Math.exp(KAPPA[i] * Math.cos(2 * Math.PI * (d + 0.5) / days)) / NORM[i];
            for (int j = 1; j <= GAIN_STEPS; j++) {
                double q = j / (double) GAIN_STEPS, f = FRAC_CAP * q * q, glo = 0.05, ghi = 60;
                for (int it = 0; it < 40; it++) {
                    double g = Math.sqrt(glo * ghi), mean = 0;
                    for (int d = 0; d < days; d++) mean += clampFrac(g * f * e[d], e[d]);
                    if (mean / days < f) glo = g;
                    else ghi = g;
                }
                GAIN[i][j] = (float) Math.sqrt(glo * ghi);
            }
            GAIN[i][0] = GAIN[i][1];
        }
    }

    /** Highest share of the time it rains for a seasonal factor sP: a monsoon's wet season may rain most of the time. */
    private static double capOf(double sP) {
        double t = Math.max(0.0, Math.min(1.0, sP - 1.0));
        return FRAC_CAP + 0.15 * t * t * (3 - 2 * t);
    }

    private static double clampFrac(double v, double sP) {
        return Math.max(FRAC_FLOOR, Math.min(capOf(sP), v));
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
     * @param a     temperature amplitude (K) at scale 1 ({@link #climateAmplitude})
     * @param p     annual precipitation (mm)
     * @param t     mean temperature at the ground (degC)
     * @param cvPct BIO15 (%), NaN where unknown
     */
    public static float regime(float t0, float a, float p, float t, float cvPct) {
        float cv = Float.isNaN(cvPct) ? DEFAULT_CV / 100f : Math.max(0f, Math.min(2.5f, cvPct / 100f));
        float hi = humidityIndex(p, t);
        // Mediterranean: the classifier's rule (strongly seasonal rain, warm-temperate, sub-humid), hot ones included
        float wMed = sm(t0, 11f, 14f) * (1f - sm(t0, 23f, 26f)) * (1f - sm(hi, 0.75f, 1.0f)) * (1f - sm(a, 13f, 16f))
                * sm(cv, 0.45f, 0.65f);
        // warm deserts: what little rain there is comes with the late-winter and spring storms
        float wArid = (1f - wMed) * (1f - sm(hi, 0.15f, 0.35f)) * sm(t0, 14f, 20f);
        // monsoon and savanna: warm, strongly seasonal and humid enough for a wet season
        float wMon = sm(t0, 18f, 23f) * sm(cv, 0.4f, 0.8f) * sm(hi, 0.2f, 0.45f) * (1f - wMed) * (1f - wArid);
        float wCont = sm(a, 8f, 12f) * (1f - wMed) * (1f - wMon) * (1f - wArid);
        float wMar = Math.max(0f, 1f - wMed - wArid - wMon - wCont);
        double c = wMed * cosD(PEAK_MED) + wArid * cosD(PEAK_ARID) + wMon * cosD(PEAK_MON) + wCont * cosD(PEAK_CONT)
                + wMar * cosD(PEAK_MAR);
        double s = wMed * sinD(PEAK_MED) + wArid * sinD(PEAK_ARID) + wMon * sinD(PEAK_MON) + wCont * sinD(PEAK_CONT)
                + wMar * sinD(PEAK_MAR);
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

    /**
     * The share of the time it rains on day doy, from the share without seasons (frac, clamped to the floor and
     * {@link #FRAC_CAP} as without seasons), the seasonal factor sP ({@link #precipFactor}) and the regime: the factor
     * moves the rain within the year, a monsoon's wet season may rain up to 85% of the time, a dry season down to
     * {@link #FRAC_FLOOR}, and the gain table keeps the year's mean at frac, so the annual totals stay the climate's.
     */
    public static float rainFraction(float frac, float sP, float regime) {
        int i = Math.max(0, Math.min(300, (int) Math.floor(regime / 1000f)));
        float x = (float) Math.sqrt(Math.max(0f, Math.min(1f, frac / FRAC_CAP))) * GAIN_STEPS;
        int j = Math.min(GAIN_STEPS - 1, (int) x);
        float w = x - j, g = GAIN[i][j] + (GAIN[i][j + 1] - GAIN[i][j]) * w;
        return (float) clampFrac(g * frac * sP, sP);
    }
}

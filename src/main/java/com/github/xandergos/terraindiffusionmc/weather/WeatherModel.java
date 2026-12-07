package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;

import java.util.Arrays;
import java.util.Random;

/**
 * Regional weather: a function of place (world metres) and game time, the same for every caller,
 * so neighbouring places and every player agree and nothing needs saving.
 *
 * <ul>
 *   <li><b>Moving systems.</b> A moisture field of large systems (~500 km) and rain bands
 *   (~60 km) drifts with a steering wind that changes direction and speed every game day and a
 *   half, and evolves as it goes. Rain falls where the field is low enough for the place's
 *   climate: the share of the time it rains follows the annual precipitation of the place.</li>
 *   <li><b>Orography.</b> Air forced up a slope rains more, and the lee of a high range lies in
 *   a rain shadow, depending on today's wind, not only on the climate average.</li>
 *   <li><b>Temperature.</b> The seasons ({@link Seasons}: the climate's own yearly cycle), warm
 *   and cold spells (a few degrees either way), cooling under rain, and a day-night swing, wide in
 *   dry climates and in summer, damped by cloud, shift the snow line up and down.</li>
 *   <li><b>Seasonal rain.</b> The share of the time it rains follows the climate's rain season:
 *   dry summers and wet winters around the Mediterranean, a summer monsoon in the seasonal tropics,
 *   summer showers inland; the year's total stays the climate's.</li>
 *   <li><b>Humidity.</b> Moist air near the rain bands and in wet climates, dry air in the fair
 *   weather between them and in deserts.</li>
 *   <li><b>Thunder.</b> Convective cells in heavy rain, where it is warm and wet.</li>
 *   <li><b>Wind.</b> The steering wind plus the circulation around lows and highs.</li>
 *   <li><b>Cloud types.</b> Low cloud heaped (cumulus, towers) or layered (stratocumulus,
 *   stratus, nimbostratus) by the sun's heating, the stability of the air and steady frontal
 *   rain; fair-weather cumulus on sunny afternoons; a middle layer (altostratus in the shield
 *   ahead of the rain, altocumulus patches) and a high one (cirrus and cirrostratus further
 *   ahead still, streaks along the jet); wave clouds (lenticular) in the lee of high ranges in
 *   a strong wind.</li>
 * </ul>
 */
public final class WeatherModel {
    /**
     * Weather at a place and moment. Temperatures in degC, wind in m/s (x east, z south).
     *
     * @param tempAnomaly departure from the climate's mean temperature, the day-night swing included
     * @param diurnal     the day-night part of {@code tempAnomaly}
     * @param humidity    relative humidity (0..1) the air would have at the day's mean temperature
     * @param form        the low cloud's form: 0 heaped (cumulus, towers) .. 0.5 lumpy layer
     *                    (stratocumulus) .. 1 smooth layer (stratus, nimbostratus)
     * @param mid         cover of the middle layer (altocumulus; altostratus where thick)
     * @param high        cover of the high layer (cirrus; cirrostratus where thick)
     * @param lens        how likely wave clouds (lenticular) stand here, 0..1
     * @param streets     how much the heaped cloud is organised in rolls along the wind (cloud
     *                    streets), 0..1 ({@link WeatherSim})
     * @param open        open-cell convection: rings of cumulus around clear middles, 0..1
     * @param waves       trapped lee waves in the low cloud: bands across the wind, 0..1
     */
    public record Sample(float rain, float thunder, float cloud, float tempAnomaly, float diurnal, float humidity,
                         float windU, float windV, float form, float mid, float high, float lens,
                         float streets, float open, float waves) {
        public static final Sample CLEAR = new Sample(0f, 0f, 0f, 0f, 0f, 0.6f, 0f, 0f, 0.2f, 0f, 0f, 0f, 0f, 0f, 0f);

        public Sample with(float rain, float thunder, float cloud) {
            return new Sample(rain, thunder, cloud, tempAnomaly, diurnal, humidity, windU, windV, form, mid, high, lens,
                    streets, open, waves);
        }

        public Sample withLayers(float form, float mid, float high, float lens) {
            return new Sample(rain, thunder, cloud, tempAnomaly, diurnal, humidity, windU, windV, form, mid, high, lens,
                    streets, open, waves);
        }
    }

    /**
     * What the large-scale weather does at a place (the moving systems, the sun, the climate),
     * for {@link WeatherSim}, which carries the air and its cloud from place to place.
     *
     * @param sample   the weather this model alone gives the place
     * @param synoptic cloud of the moving systems alone (their rain bands and shields), 0..1
     * @param fairCu   fair-weather cumulus the sun's heating would raise here, 0..1
     * @param heating  how strongly the sun heats the ground now, 0..1
     * @param advU     how fast the air carries the weather, world metres per game second (x)
     * @param advV     the same towards +z
     * @param season   the season's part of {@code sample.tempAnomaly}: the day's mean against the annual mean on
     *                 land (degC, {@link Seasons#tempOffset})
     * @param seaSeason the same for the sea surface ({@link Seasons#seaOffset})
     */
    public record Forcing(Sample sample, float synoptic, float fairCu, float heating, float advU, float advV,
                          float season, float seaSeason) {
    }

    /** What the weather knows of a place: its climate and the lie of the land. NaN where unknown. */
    public interface Climate {
        /** Mean annual precipitation (mm) at world metres (x, z). */
        float precipitation(double x, double z);

        /** Mean annual temperature (degC). */
        float temperature(double x, double z);

        /** Ground elevation (m), on a scale of kilometres. */
        float elevation(double x, double z);

        /** Temperature seasonality: WorldClim BIO4, the SD of the 12 monthly means x100 ({@link Seasons}). */
        default float temperatureStd(double x, double z) {
            return Float.NaN;
        }

        /** Precipitation seasonality: WorldClim BIO15, the CV (%) of the 12 monthly totals ({@link Seasons}). */
        default float precipitationCv(double x, double z) {
            return Float.NaN;
        }
    }

    static final float SYNOPTIC_M = 500_000f, MESO_M = 90_000f, CELL_M = 9_000f, WARM_M = 900_000f;
    static final float SYNOPTIC_S = 3_600f, MESO_S = 1_500f, CELL_S = 300f, WARM_S = 6_000f;
    /** Patches of altocumulus and of fair-weather cumulus; streaks of jet-stream cirrus. */
    static final float PATCH_M = 45_000f, PATCH_S = 2_400f, JET_M = 160_000f, JET_S = 5_000f;
    /**
     * Width of the moisture band over which the systems' cloud goes from clear to overcast. It was
     * 0.15: the cover then went from under 0.1 to over 0.9 across a median 14 km and in a median
     * 2.4 minutes of play, and lay between them only 17% of the time (the sky either sunny or
     * overcast). At 0.4: 76 km, 8 minutes, 44% of the time, about as often as partly cloudy skies
     * are seen; the mean cover is unchanged.
     */
    static final float CLOUD_BAND = 0.4f;
    /** Cooling (degC) of the air under the heaviest rain, before the extra cooling of dry air ({@link WeatherService}). */
    static final float RAIN_COOLING = 2.5f;
    /** Seconds between changes of the steering wind. */
    static final float EPOCH_S = 1_800f;
    /** How fast the weather moves over the ground (world metres per game second). */
    static final float SPEED_MIN = 40f, SPEED_MAX = 120f;

    private final long seed;
    private final FastNoiseLite synoptic, meso, cell, warm, patches;
    /** Thresholds of the moisture field for rain fractions 0, 0.005, ..., 1. */
    private final float[] quantiles = new float[201];

    // steering displacement, kept for the last time asked
    private double dispT = Double.NaN, dispX, dispZ;
    private long sumEpoch = 0;
    private double sumX = 0, sumZ = 0;

    public WeatherModel(long seed) {
        this.seed = seed;
        synoptic = noise(seed ^ 0x51A7L, 2);
        meso = noise(seed ^ 0x3E50L, 2);
        cell = noise(seed ^ 0xCE11L, 2);
        warm = noise(seed ^ 0x7A3AL, 2);
        patches = noise(seed ^ 0xA1C0L, 2);
        // the distribution of the moisture field, for climate-true rain fractions
        Random r = new Random(seed ^ 0x9E3779B9L);
        int n = 40_000;
        float[] v = new float[n];
        for (int i = 0; i < n; i++) {
            float sx = r.nextFloat() * 1000f, sz = r.nextFloat() * 1000f, st = r.nextFloat() * 1000f;
            v[i] = moisture(sx, sz, st, sx * 7.3f, sz * 7.3f, st * 3.1f);
        }
        Arrays.sort(v);
        for (int k = 0; k <= 200; k++) quantiles[k] = v[Math.min(n - 1, (int) ((long) k * n / 200))];
    }

    private static FastNoiseLite noise(long seed, int octaves) {
        FastNoiseLite f = new FastNoiseLite((int) (seed ^ (seed >>> 32)));
        f.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        f.SetFractalType(FastNoiseLite.FractalType.FBm);
        f.SetFractalOctaves(octaves);
        f.SetFrequency(1f);
        return f;
    }

    private float moisture(float sx, float sz, float st, float mx, float mz, float mt) {
        return 0.68f * synoptic.GetNoise(sx, sz, st) + 0.32f * meso.GetNoise(mx, mz, mt);
    }

    /** Moisture threshold below which it rains a share {@code f} of the time. */
    private float threshold(float f) {
        float k = Math.max(0f, Math.min(200f, f * 200f));
        int k0 = (int) Math.floor(k);
        int k1 = Math.min(200, k0 + 1);
        return quantiles[k0] + (quantiles[k1] - quantiles[k0]) * (k - k0);
    }

    // ------------------------------------------------------------------
    // Steering wind
    // ------------------------------------------------------------------

    private double hash(long k, int salt) {
        long h = seed ^ (k * 0x9E3779B97F4A7C15L) ^ (salt * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 30)) * 0xbf58476d1ce4e5b9L;
        h = (h ^ (h >>> 27)) * 0x94d049bb133111ebL;
        h ^= h >>> 31;
        return (h >>> 11) / (double) (1L << 53);
    }

    /** Steering velocity at the start of epoch k (world m/s): mostly westerly, now and then not. */
    private double[] steer(long k) {
        double ang = (hash(k, 1) - 0.5) * 2.4;          // within ~70 degrees of eastward
        if (hash(k, 2) < 0.15) ang += Math.PI * (0.5 + hash(k, 3));   // a blocking spell from elsewhere
        double sp = SPEED_MIN + (SPEED_MAX - SPEED_MIN) * hash(k, 4);
        return new double[]{sp * Math.cos(ang), sp * Math.sin(ang)};
    }

    /** How far the weather has moved by game second t: the integral of the steering wind. */
    private synchronized double[] displacement(double t) {
        if (t == dispT) return new double[]{dispX, dispZ};
        long k = (long) Math.floor(t / EPOCH_S);
        if (k < sumEpoch) {
            sumEpoch = 0;
            sumX = sumZ = 0;
        }
        while (sumEpoch < k) {   // whole epochs: the mean of their end velocities
            double[] a = steer(sumEpoch), b = steer(sumEpoch + 1);
            sumX += EPOCH_S * 0.5 * (a[0] + b[0]);
            sumZ += EPOCH_S * 0.5 * (a[1] + b[1]);
            sumEpoch++;
        }
        double dt = t - k * (double) EPOCH_S;
        double[] a = steer(k), b = steer(k + 1);
        double f = dt * dt / (2.0 * EPOCH_S);
        dispX = sumX + dt * a[0] + f * (b[0] - a[0]);
        dispZ = sumZ + dt * a[1] + f * (b[1] - a[1]);
        dispT = t;
        return new double[]{dispX, dispZ};
    }

    /** Steering velocity at game second t (world m/s). */
    public double[] steering(double t) {
        long k = (long) Math.floor(t / EPOCH_S);
        double s = (t - k * (double) EPOCH_S) / EPOCH_S;
        double[] a = steer(k), b = steer(k + 1);
        return new double[]{a[0] + (b[0] - a[0]) * s, a[1] + (b[1] - a[1]) * s};
    }

    // ------------------------------------------------------------------
    // Sampling
    // ------------------------------------------------------------------

    /**
     * The weather at world metres (x, z) at game second t.
     *
     * @param day phase of the day-night swing: 1 at the warmest hour (early afternoon), -1 at the
     *            coldest (before dawn)
     * @param doy day of the year from the overworld clock ({@link Season#doyContinuous}); NaN for no seasons
     */
    public Sample sample(double x, double z, double t, Climate climate, float day, double doy) {
        double[] u = steering(t);
        double us = Math.hypot(u[0], u[1]);
        double ux = u[0] / Math.max(1e-6, us), uz = u[1] / Math.max(1e-6, us);

        float precip = climate.precipitation(x, z);
        float temp = climate.temperature(x, z);
        float lift = 0f, ridge = Float.NaN;
        float h = climate.elevation(x, z);
        if (!Float.isNaN(h)) {
            float ahead = climate.elevation(x + ux * 4000, z + uz * 4000);
            float behind = climate.elevation(x - ux * 4000, z - uz * 4000);
            if (!Float.isNaN(ahead) && !Float.isNaN(behind)) lift = (ahead - behind) / 8000f;
            float up1 = climate.elevation(x - ux * 15000, z - uz * 15000);
            float up2 = climate.elevation(x - ux * 35000, z - uz * 35000);
            ridge = Math.max(Float.isNaN(up1) ? h : up1, Float.isNaN(up2) ? h : up2);
        }
        return forcing(x, z, t, precip, temp, h, lift, ridge, day, climate.temperatureStd(x, z),
                climate.precipitationCv(x, z), doy).sample();
    }

    /**
     * The large-scale weather at world metres (x, z) at game second t, from what is known of the
     * place: its climate (NaN where unknown), its ground elevation h (m, NaN where unknown), the
     * slope of the ground along the steering wind (lift, metres per metre, uphill positive) and
     * the highest ground upwind (ridge, m), with the climate's seasonality (BIO4 tStd and BIO15 pCv, NaN where
     * unknown) on day of the year doy (NaN: no seasons).
     */
    public Forcing forcing(double x, double z, double t, float precip, float temp, float h, float lift, float ridge,
                           float day, float tStd, float pCv, double doy) {
        double[] d = displacement(t);
        double[] u = steering(t);
        double us = Math.hypot(u[0], u[1]);
        double ux = u[0] / Math.max(1e-6, us), uz = u[1] / Math.max(1e-6, us);
        if (Float.isNaN(precip)) precip = 700f;
        if (Float.isNaN(temp)) temp = 10f;
        if (Float.isNaN(lift)) lift = 0f;
        float shadow = Float.isNaN(h) || Float.isNaN(ridge) ? 0f : Math.max(0f, Math.min(0.7f, (ridge - h - 300f) / 1500f));

        // the season (Seasons): the day's mean against the year's, the share of the year's rain that falls now
        // (sP, mean 1 over the year) and the sun's strength
        float season = 0f, seaSeason = 0f, sP = 1f, sun = 1f, phi = 45f, regime = 0f;
        if (!Double.isNaN(doy)) {
            float ac = Seasons.climateAmplitude(tStd, temp, precip, h), t0 = Seasons.t0(temp, h);
            season = Seasons.tempOffset(doy, ac);
            seaSeason = Seasons.seaOffset(doy, temp);
            regime = Seasons.regime(t0, ac, precip, temp, pCv);
            sP = Seasons.precipFactor(doy, regime);
            phi = Seasons.phiEff(t0, ac);
            sun = Seasons.sunFactor(doy, phi);
        }
        float pEff = precip * sP;   // this season's rain, as an annual rate

        // the share of the time it rains here: the climate, then today's wind over the ground
        float frac = Math.max(0.02f, Math.min(0.45f, 0.02f + 0.16f * precip / 800f));
        frac *= Math.max(0.5f, Math.min(2f, 1f + 40f * lift)) * (1f - shadow);
        frac = Math.max(0.005f, Math.min(Seasons.FRAC_CAP, frac));
        // the season moves it within the year and keeps the year's mean (a monsoon's wet season may rain most of the time)
        if (!Double.isNaN(doy)) frac = Seasons.rainFraction(frac, sP, regime);

        // the moisture field, carried along by the steering wind
        double ax = x - d[0], az = z - d[1];
        float sx = (float) (ax / SYNOPTIC_M), sz = (float) (az / SYNOPTIC_M), st = (float) (t / SYNOPTIC_S);
        float mx = (float) (ax / MESO_M), mz = (float) (az / MESO_M), mt = (float) (t / MESO_S);
        float m = moisture(sx, sz, st, mx, mz, mt);

        float rain = (float) Math.pow(clamp01((threshold(frac) - m) / 0.10f), 0.8);
        // the systems' cloud: overcast in their cores, broken over a wide fringe (tens of km, several
        // minutes of play), clear beyond; half cover where the old, narrower ramp had it, so the mean
        // cover stays as it was
        float cloud = clamp01(0.5f + (threshold(Math.min(0.85f, 2.2f * frac + 0.1f)) - 0.075f - m) / CLOUD_BAND);
        cloud = Math.max(cloud, rain);
        float synoptic = cloud;

        // warm and cold spells, rain-cooled air, and the day-night swing: wide where the air is dry
        // (deserts: about 8.5 degC either way under a clear sky, rainforest 3.5), damped by cloud, wider under
        // the long days of summer; a dry season dries the air like a desert's, a wet one keeps the climate's
        float spell = Seasons.spell(doy, phi,
                6f * warm.GetNoise((float) (ax / WARM_M), (float) (az / WARM_M), (float) (t / WARM_S)), temp + season);
        float aridity = clamp01((1200f - Math.min(precip, pEff)) / 1000f);
        float diurnal = (3.5f + 5f * aridity) * sun * day * (1f - 0.7f * cloud);
        float anomaly = spell + season - RAIN_COOLING * rain + diurnal;

        // humidity at the day's mean temperature: the climate's own, moister near rain and cloud,
        // drier in the fair weather far from the rain bands
        float rhBase = Math.max(0.3f, Math.min(0.8f, 0.30f + 0.5f * pEff / (pEff + 600f)));
        float dryAir = clamp01((m - threshold(Math.min(0.95f, 3f * frac + 0.2f))) / 0.3f);
        float humidity = rhBase + (0.95f - rhBase) * Math.max(rain, 0.7f * cloud) - 0.3f * rhBase * dryAir;
        humidity = Math.max(0.12f, Math.min(0.97f, humidity));

        // thunderstorms: convective cells in heavy rain where it is warm and wet
        float c = cell.GetNoise((float) (ax / CELL_M), (float) (az / CELL_M), (float) (t / CELL_S));
        float unstable = clamp01((temp + anomaly - 10f) / 12f) * Math.max(0.3f, Math.min(1f, pEff / 1200f))
                * (1f + Math.max(0f, 20f * lift));
        float thunder = clamp01((rain - 0.4f) / 0.3f) * clamp01(c / 0.35f) * Math.min(1f, unstable);

        // wind: the steering flow plus the turn around lows (rain) and highs (fair weather)
        float e = 0.02f;
        float gx = (moisture(sx + e * MESO_M / SYNOPTIC_M, sz, st, mx + e, mz, mt) - m) / e;
        float gz = (moisture(sx, sz + e * MESO_M / SYNOPTIC_M, st, mx, mz + e, mt) - m) / e;
        float speed = (float) (2.5 + 5.0 * (us - SPEED_MIN) / (SPEED_MAX - SPEED_MIN));
        // squalls: the rain bands and storm outflows blow harder
        float push = 3f * rain + 4f * thunder;
        float wu = (float) (ux * speed) - 4f * gz + push * (float) ux;
        float wv = (float) (uz * speed) + 4f * gx + push * (float) uz;

        // --- cloud types ---
        float air = temp + anomaly;
        // the sun warming the ground: bubbles of rising air on a sunny afternoon (not in the cold,
        // not in very dry air, where the bubbles never reach their condensation level)
        float heating = clamp01(day) * clamp01((air + 2f) / 18f);
        float pm = patches.GetNoise((float) (ax / PATCH_M), (float) (az / PATCH_M), (float) (t / PATCH_S));
        float fairCu = heating * clamp01((humidity - 0.28f) / 0.35f) * (0.18f + 0.22f * clamp01(pm + 0.5f))
                * (1f - 0.8f * shadow);
        cloud = Math.max(cloud, fairCu);
        // the low cloud's form: steady rain from a front lifts a whole layer (nimbostratus); damp,
        // still air at night and in the morning, and cool air, spread it into stratocumulus and
        // stratus; the sun's heating and storms heap it up
        float frontal = clamp01((rain - 0.12f) / 0.4f) * (1f - clamp01(thunder * 3f));
        float layered = clamp01(cloud * 1.3f - 0.35f) * (1f - 0.75f * heating);
        float stratus = clamp01((humidity - 0.86f) / 0.08f) * clamp01(0.4f - day) * (1f - rain);
        float coolSea = clamp01((12f - air) / 14f) * clamp01(cloud * 2f - 0.4f) * (1f - heating);
        float form = Math.max(0.08f + 0.47f * Math.max(layered, coolSea), Math.max(0.92f * frontal, 0.96f * stratus));
        form *= 1f - clamp01(thunder * 2.5f);
        // the middle layer: altostratus in the shield ahead of (and over) the rain, altocumulus in
        // patches where the air aloft is moist enough. The shield and the high layer's veil reach
        // about as far beyond the rain as the low cloud's fringe: they once spread over the place
        // for 3.2 and 4.5 times its share of rain (in a climate of 700 mm or more, a veil of
        // cirrostratus over 94% of the time and a clear sky under 1%); now the systems' high cloud
        // covers savanna (900 mm) about 40% of the time, and its sky is clear about 10%, a desert's
        // (250 mm) a third
        float shield = clamp01((threshold(Math.min(0.9f, 1.8f * frac + 0.12f)) - m) / 0.18f);
        float ac = clamp01((pm - 0.15f) / 0.4f) * clamp01((humidity - 0.35f) / 0.35f) * 0.6f;
        float mid = Math.max(shield * (0.55f + 0.45f * clamp01(rain * 2f)), ac);
        // the high layer: cirrus and cirrostratus further ahead still, and streaks along the jet
        float far = clamp01((threshold(Math.min(0.92f, 1.8f * frac + 0.15f)) - m) / 0.25f);
        float jet = patches.GetNoise((float) (ax / JET_M) + 31.7f, (float) (az / JET_M), (float) (t / JET_S));
        float high = Math.max(far * 0.9f, clamp01((jet - 0.05f) / 0.45f) * 0.65f);
        // wave clouds: in the lee of a high range, in a strong wind, with moist air aloft
        float lens = 0f;
        if (!Float.isNaN(ridge) && !Float.isNaN(h)) {
            lens = clamp01((ridge - 900f) / 1300f) * clamp01((ridge - h + 150f) / 700f)
                    * clamp01((speed - 3.5f) / 3.5f) * clamp01((humidity - 0.3f) / 0.3f)
                    * (1f - clamp01(rain * 2f)) * (1f - thunder);
        }
        // the air carries the weather at the steering speed, turning with the local wind
        double carry = us / speed;
        return new Forcing(new Sample(rain, thunder, cloud, anomaly, diurnal, humidity, wu, wv, form, mid, high, lens,
                0f, 0f, 0f), synoptic, fairCu, heating, (float) (wu * carry), (float) (wv * carry), season, seaSeason);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}

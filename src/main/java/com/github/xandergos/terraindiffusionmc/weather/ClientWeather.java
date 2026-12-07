package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.weather.core.AirOut;
import com.github.xandergos.terraindiffusionmc.weather.core.Thermo;

/**
 * The weather around this game's player, as the server last reported it, eased so changes come
 * on gradually. Read by the rendering hooks (sky, rain and snow, clouds) and the weather display;
 * kept in common code so the shared mixins can reach it, but written only on the client.
 *
 * <p>The server gives the mean wind where the player stands and how gusty it is there; the
 * gusts and lulls themselves, and the wind's veering about its mean, are made here, each game
 * its own, from noise on three time scales (about 20, 6 and 2 seconds).
 */
public final class ClientWeather {
    /** Ticks without a report after which the server is taken not to run regional weather. */
    private static final int STALE_TICKS = 100;

    private static volatile Thread clientThread;
    private static int sinceReport = Integer.MAX_VALUE;
    private static float targetRain, targetThunder, targetCloud, targetShift, targetU, targetV;
    private static float rain, oRain, thunder, oThunder, cloud, shift, windU, windV;
    private static float targetLocalU, targetLocalV, targetGust, targetTemp, targetHumidity, targetElevation;
    private static float localU, localV, gustiness, temperature, humidity, elevation;
    /** The wind now, gusts included (m/s, x east, z south), and the strongest of the last ten seconds. */
    private static float gustU, gustV, oGustU, oGustV, peak;
    private static final float[] RECENT = new float[200];
    private static int recentAt;
    private static long ticks;
    private static final FastNoiseLite STRENGTH = noise(0x6057), VEER = noise(0x7EE2);
    /** How far the clouds have drifted with the wind (blocks), and last tick's value. */
    private static double cloudX, cloudZ, oCloudX, oCloudZ;
    /**
     * Water on the ground around the player (mm): the film that wets every surface, and the water
     * standing in hollows (puddles). Filled by the rain that falls here, emptied by evaporation
     * (sun, wind, dry and warm air) and, for puddles, by soaking away.
     */
    private static float film, puddle;

    private ClientWeather() {
    }

    /** Called once on the client thread at start-up. */
    public static void setClientThread(Thread t) {
        clientThread = t;
    }

    public static boolean onClientThread() {
        return Thread.currentThread() == clientThread;
    }

    /** True while the server keeps reporting regional weather. */
    public static boolean active() {
        return sinceReport < STALE_TICKS;
    }

    public static void receive(WeatherPayload p) {
        targetRain = p.rain();
        targetThunder = p.thunder();
        targetCloud = p.cloud();
        targetShift = p.tempShift();
        targetU = p.windU();
        targetV = p.windV();
        targetLocalU = p.localU();
        targetLocalV = p.localV();
        targetGust = p.gustiness();
        targetTemp = p.temperature();
        targetHumidity = p.humidity();
        targetElevation = p.elevation();
        if (!active()) {   // first report: start where the weather is, not from nothing
            rain = oRain = targetRain;
            thunder = oThunder = targetThunder;
            cloud = targetCloud;
            shift = targetShift;
            windU = targetU;
            windV = targetV;
            localU = targetLocalU;
            localV = targetLocalV;
            gustiness = targetGust;
            temperature = targetTemp;
            humidity = targetHumidity;
            elevation = targetElevation;
            java.util.Arrays.fill(RECENT, 0f);
        }
        sinceReport = 0;
    }

    /** Cloud drift per tick (blocks) per m/s of wind: 10 m/s moves the clouds about 1 block a second. */
    private static final double DRIFT = 0.005;

    /**
     * Called every client tick.
     *
     * @param clock the overworld clock ({@code getOverworldClockTime()}; 0 is 06:00), for the sun that dries the ground
     */
    public static void tick(long clock) {
        if (sinceReport < Integer.MAX_VALUE) sinceReport++;
        oRain = rain;
        oThunder = thunder;
        rain = approach(rain, targetRain, 0.01f);
        thunder = approach(thunder, targetThunder, 0.01f);
        cloud = approach(cloud, targetCloud, 0.005f);
        shift += (targetShift - shift) * 0.02f;
        windU += (targetU - windU) * 0.02f;
        windV += (targetV - windV) * 0.02f;
        // walking into the lee of a wall or out onto a ridge changes the wind within a second or two
        localU += (targetLocalU - localU) * 0.08f;
        localV += (targetLocalV - localV) * 0.08f;
        gustiness += (targetGust - gustiness) * 0.05f;
        temperature += (targetTemp - temperature) * 0.03f;
        humidity += (targetHumidity - humidity) * 0.03f;
        elevation += (targetElevation - elevation) * 0.05f;
        ticks++;
        gusts();
        // clouds drift with the wind
        oCloudX = cloudX;
        oCloudZ = cloudZ;
        if (active()) {
            cloudX += windU * DRIFT;
            cloudZ += windV * DRIFT;
        }
        groundWater(clock);
    }

    /** Rain level (the server's, 0..1) at and below which nothing falls: {@link WeatherService#RAIN_VISIBLE}. */
    private static final float VISIBLE = WeatherService.RAIN_VISIBLE;

    /**
     * The rain level as rendering sees it: 0 while nothing falls (the weather's rain level is a
     * smooth field whose edge and tail, below {@link #VISIBLE}, bring no rain), rising to 1 with
     * the heaviest rain. Vanilla's sky and rain, and shader packs' {@code rainStrength} and
     * {@code wetness}, read this.
     */
    public static float shownRain(float partialTick) {
        return shown(rain(partialTick));
    }

    /** Whether rain or snow falls where the player is (the client's {@code Level.isRaining()}). */
    public static boolean raining() {
        return rain > VISIBLE;
    }

    private static float shown(float r) {
        return r <= VISIBLE ? 0f : Math.min(1f, (r - VISIBLE) / (1f - VISIBLE));
    }

    /** Game hours per tick: a day of 24000 ticks is 24 hours (the calendar's time, FINAL_ATMOSPHERE §9.2). */
    private static final float HOURS_PER_TICK = 24f / 24000f;
    /**
     * Water wet surfaces hold, with the top of the soil that darkens with it (mm), and the most
     * that stands in a hollow (mm).
     */
    private static final float FILM_MM = 1.5f, PUDDLE_MM = 8f;
    /** Hollows gather the runoff of the ground around them: water in a puddle per mm of rain once surfaces are wet. */
    private static final float RUNOFF = 2.5f;
    /**
     * Water soaking into the ground (mm per game hour), on top of evaporation: from the puddles,
     * and from the wet film into the soil below (so wet ground dries even on a still, humid night).
     */
    private static final float SOAK_MM_H = 1.0f, FILM_SOAK_MM_H = 0.15f;
    /**
     * Shown rain level ({@link #shownRain}) from which rain wets the ground: the rain is drawn with
     * this much opacity and more, below it hardly at all (0.1 of the level is a rain level of
     * about 0.24, against the threshold of rain {@link #VISIBLE}).
     */
    private static final float WET_SHOWN = 0.1f;

    /**
     * Steps the water on the ground by one tick: rain (as mm per game hour, 8·rain² as in
     * {@link #legacyDetail}) wets surfaces in a few seconds and fills hollows; once it stops,
     * evaporation dries them at a rate from the sun on the ground (its height and the cloud),
     * the wind and how dry the air is, in the spirit of Penman's equation: about 0.7 mm per hour
     * at a sunny, breezy noon, 0.15 under a grey sky, a few hundredths on a still, humid night.
     * Water also soaks into the ground. Once nothing falls, in sun and wind wet ground dries in
     * about a minute and a half of play and puddles in four; under a grey sky in three and six; on
     * a still, humid night in eight and seven. Nothing dries in a frost, and puddles do not show
     * while frozen (see {@link #puddles()}).
     */
    private static void groundWater(long clock) {
        if (!active()) {
            film = puddle = 0f;
            return;
        }
        float h = HOURS_PER_TICK;
        boolean snow = legacyPrecipType() == Thermo.SNOW;
        // only rain that can be seen wets the ground: the first tenth of the shown rain level (just
        // above the threshold of rain, at the tail of a shower or under an overcast's drizzle) is
        // drawn too faintly to see, and there the ground dries as after the rain
        float r = shown(rain) >= WET_SHOWN && !snow ? rain : 0f;
        if (r > 0f) {
            float mmH = 8f * r * r;
            // even a drizzle wets surfaces within a few game minutes; what they do not hold runs into the hollows
            float wetted = Math.min(FILM_MM, film + Math.max(mmH, 2f) * h) - film;
            film += wetted;
            puddle = Math.min(PUDDLE_MM, puddle + Math.max(0f, mmH * h - wetted) * RUNOFF);
            return;
        }
        // sun on the ground: its height (0 at 06:00 and 18:00, 1 at noon), thinned by the cloud
        float sunHeight = (float) Math.max(0.0, Math.sin(2.0 * Math.PI * Math.floorMod(clock, 24000L) / 24000.0));
        float c = Math.max(0f, Math.min(1f, cloud));
        float sun = sunHeight * (1f - 0.75f * (float) Math.pow(c, 3.4));
        float t = temperature, rh = Math.max(0f, Math.min(1f, humidity));
        float vpd = (float) (6.112 * Math.exp(17.62 * t / (243.12 + t))) * (1f - rh);   // hPa
        float wind = (float) Math.hypot(localU, localV);
        float evap = 0.45f * sun + 0.008f * (1f + 0.5f * wind) * vpd;   // mm per game hour
        evap *= Math.max(0f, Math.min(1f, (t + 2f) / 4f));              // frozen: no drying
        evap = Math.max(evap, t > 0f ? 0.01f : 0f);
        film = Math.max(0f, film - (evap + (t > 0f ? FILM_SOAK_MM_H : 0f)) * h);
        puddle = Math.max(0f, puddle - (evap + (t > 0f ? SOAK_MM_H : 0f)) * h);
    }

    /** How wet the ground's surfaces are where the player is, 0 (dry) to 1 (soaked). */
    public static float groundWet() {
        return active() ? film / FILM_MM : 0f;
    }

    /** How full the hollows are, 0 (no puddles) to 1 (the most that stands); 0 while frozen. */
    public static float puddles() {
        if (!active()) return 0f;
        float thaw = Math.max(0f, Math.min(1f, (temperature + 1f) / 2f));
        return Math.min(1f, puddle / PUDDLE_MM) * thaw;
    }

    /**
     * This tick's wind: the mean, scaled by gusts and lulls and turned a little either way. The
     * spread is about the gustiness times the mean; gusts are sharper than lulls (peaks of about
     * 1.3 times the mean in the open, 1.7 times among trees and buildings); light winds wander
     * most in direction.
     */
    private static void gusts() {
        float t = ticks / 20f;
        float n = 0.55f * STRENGTH.GetNoise(t / 20f, 0f) + 0.30f * STRENGTH.GetNoise(t / 6f, 50f)
                + 0.15f * STRENGTH.GetNoise(t / 2f, 100f);
        float g = gustiness;
        float up = Math.max(0f, n);
        float factor = Math.max(0.05f, 1f + 2.3f * g * n + 2.6f * g * up * up);
        float mean = (float) Math.hypot(localU, localV);
        float veer = (1.6f * g + 1.2f / (1f + mean))
                * (0.7f * VEER.GetNoise(t / 8f, 0f) + 0.3f * VEER.GetNoise(t / 3f, 50f));
        float cos = (float) Math.cos(veer), sin = (float) Math.sin(veer);
        oGustU = gustU;
        oGustV = gustV;
        gustU = (localU * cos - localV * sin) * factor;
        gustV = (localU * sin + localV * cos) * factor;
        RECENT[recentAt] = (float) Math.hypot(gustU, gustV);
        recentAt = (recentAt + 1) % RECENT.length;
        float p = 0f;
        for (float v : RECENT) p = Math.max(p, v);
        peak = p;
    }

    private static FastNoiseLite noise(int seed) {
        FastNoiseLite f = new FastNoiseLite(seed);
        f.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        f.SetFrequency(1f);
        return f;
    }

    /** Forgets everything (on leaving a world). */
    public static void reset() {
        sinceReport = Integer.MAX_VALUE;
        rain = oRain = thunder = oThunder = cloud = shift = windU = windV = 0f;
        targetRain = targetThunder = targetCloud = targetShift = targetU = targetV = 0f;
        targetLocalU = targetLocalV = targetGust = targetTemp = targetHumidity = targetElevation = 0f;
        localU = localV = gustiness = temperature = humidity = elevation = 0f;
        gustU = gustV = oGustU = oGustV = peak = 0f;
        java.util.Arrays.fill(RECENT, 0f);
        cloudX = cloudZ = oCloudX = oCloudZ = 0;
        film = puddle = 0f;
    }

    /** Air temperature where the player stands (degC). */
    public static float temperature() {
        return temperature;
    }

    /** Relative humidity where the player stands (0..1). */
    public static float humidity() {
        return humidity;
    }

    /** The wind now, gusts included, towards +x (east), m/s. */
    public static float gustU(float partialTick) {
        return oGustU + (gustU - oGustU) * partialTick;
    }

    /** The wind now, gusts included, towards +z (south), m/s. */
    public static float gustV(float partialTick) {
        return oGustV + (gustV - oGustV) * partialTick;
    }

    /** The mean wind where the player stands (m/s). */
    public static float meanWindSpeed() {
        return (float) Math.hypot(localU, localV);
    }

    /** The mean wind where the player stands towards +x (east), m/s. */
    public static float localWindU() {
        return localU;
    }

    /** The mean wind where the player stands towards +z (south), m/s. */
    public static float localWindV() {
        return localV;
    }

    /** Spread of gusts and lulls relative to the mean wind where the player stands. */
    public static float gustiness() {
        return gustiness;
    }

    /** Height of the player's eye above sea level (m), as the server last reported it. */
    public static float elevation() {
        return elevation;
    }

    /** The strongest gust of the last ten seconds (m/s). */
    public static float peakGust() {
        return peak;
    }

    public static float rain(float partialTick) {
        return oRain + (rain - oRain) * partialTick;
    }

    public static float thunder(float partialTick) {
        return oThunder + (thunder - oThunder) * partialTick;
    }

    public static float cloud() {
        return cloud;
    }

    /** Shift of the Minecraft temperature around the player (moves the snow line). */
    public static float temperatureShift() {
        return active() ? shift : 0f;
    }

    /**
     * Minecraft biome temperature of the mod's biomes around the player while the server reports regional weather:
     * the air temperature where the player stands ({@link WeatherService#mcOfCelsius}), so the rain or snow drawn
     * matches the weather display; NaN otherwise (keep vanilla's).
     */
    public static float mcTemperature() {
        return active() ? WeatherService.mcOfCelsius(temperature) : Float.NaN;
    }

    public static float windU() {
        return windU;
    }

    public static float windV() {
        return windV;
    }

    public static double cloudX(float partialTick) {
        return oCloudX + (cloudX - oCloudX) * partialTick;
    }

    public static double cloudZ(float partialTick) {
        return oCloudZ + (cloudZ - oCloudZ) * partialTick;
    }

    // ------------------------------------------------------------------
    // The atmosphere contract, client data side (FINAL_ATMOSPHERE §9.2). Signatures frozen in B0; WP3 owns the bodies.
    // The B0 bodies are LEGACY: the weather where the player stands as the server last reported it (the position
    // arguments are not used yet), the same numbers the HUD, the sounds and the cloud renderer read today.
    // ------------------------------------------------------------------

    public static final int CLOUD_LOW = 0, CLOUD_MID = 1, CLOUD_HIGH = 2, CLOUD_VANILLA = 3, CLOUD_CB = 4;

    public record Wind(float u, float v, float gustiness) {}

    public record Sea(float hsWind, float tpWind, float hsSwell, float tpSwell, float swellDirX, float swellDirZ,
                      float fetchM, boolean onshore, byte waterKind) {}

    /** Open-air state at a point (client thread; same record and semantics as the server's); never null. B0: at the player. */
    public static WeatherService.Air air(double x, double y, double z) {
        return legacyDetail().air();
    }

    /** Same point with everything known. B0: at the player; fields today's weather does not have are NaN, 0 or MIN_VALUE. */
    public static WeatherService.AirDetail airDetail(double x, double y, double z) {
        return legacyDetail();
    }

    /** Open-air U, V and I. B0: the mean wind and gustiness at the player (today's {@link #localWindU}, {@link #localWindV}). */
    public static Wind windAt(double x, double y, double z) {
        return new Wind(localU, localV, gustiness);
    }

    /** Allocation-free {@link #windAt(double, double, double)}: outUVI = {U, V, I}. */
    public static void windAt(double x, double y, double z, float[] outUVI) {
        outUVI[0] = localU;
        outUVI[1] = localV;
        outUVI[2] = gustiness;
    }

    /** Instantaneous gust-field speed, m/s. B0: today's gusting wind at the player, |({@link #gustU}, {@link #gustV})|. */
    public static float gustAt(double x, double y, double z, float partialTick) {
        return (float) Math.hypot(gustU(partialTick), gustV(partialTick));
    }

    /** The HUD wind, m/s. B0: what the HUD shows today, the gusting wind at the player this tick. */
    public static float hudWind() {
        return (float) Math.hypot(gustU, gustV);
    }

    /** The HUD gust, m/s. B0: what the HUD shows today, the strongest gust of the last ten seconds (at least the wind). */
    public static float hudGust() {
        return Math.max(peak, hudWind());
    }

    /** Cloud offset of a layer in blocks (axis 0 = x, 1 = z). B0: today's single drift ({@link #cloudX}, {@link #cloudZ}). */
    public static double cloudOffset(int layer, float partialTick, int axis) {
        return axis == 0 ? cloudX(partialTick) : cloudZ(partialTick);
    }

    /** Wind that moves a cloud layer, m/s (axis 0 = x, 1 = z). B0: today's regional wind, the same for every layer. */
    public static float cloudWind(int layer, int axis) {
        return axis == 0 ? windU : windV;
    }

    /** Precipitation type at a point (Air.precipType). B0: the wet-bulb rule at the player (see {@link #legacyDetail}). */
    public static int precipTypeAt(double x, double y, double z) {
        return legacyPrecipType();
    }

    /** Biome#getTemperature for mod biomes, the server's mapping. B0: the client hooks (none installed: NaN = keep vanilla's). */
    public static float mcTemperatureAt(int x, int y, int z) {
        return WeatherRuntime.client().mcTemperature(x, y, z);
    }

    /** WaterKind ordinal of a block column. B0: LAND (today's weather knows no water kinds). */
    public static byte waterKindAt(int x, int z) {
        return 0;
    }

    /** Sea state at a column. B0: calm, unknown fetch, LAND (today's weather has no sea state). */
    public static Sea seaAt(double x, double z) {
        return new Sea(0f, 0f, 0f, 0f, 0f, 0f, Float.NaN, false, (byte) 0);
    }

    /** Generation of the client's weather data. B0: 0 (no pages yet). */
    public static long generation() {
        return 0L;
    }

    /**
     * The weather at the player as the contract's records (source 3; 4 while the server reports nothing):
     * precipRate = 8·rain² mm/h (the inverse of §9.2's rain = sqrt(P/8 mm/h)); cloud cover = today's sky cover.
     */
    private static WeatherService.AirDetail legacyDetail() {
        AirOut o = new AirOut();
        double pHpa = Thermo.pressure(elevation);
        o.tempC = temperature;
        o.humidity = humidity;
        o.windU = localU;
        o.windV = localV;
        o.gustiness = gustiness;
        o.cloudCover = cloud;
        o.lowCloud = cloud;
        o.precipRate = 8f * rain * rain;
        o.precipType = legacyPrecipType();
        o.sunAltitudeDeg = o.directBeam = o.diffuse = o.yearPhase = Float.NaN;   // no clock on the client data side yet
        o.sunAzimuthDeg = Float.NaN;
        o.dewPointC = (float) Thermo.dewPoint(temperature, humidity);
        o.wetBulbC = (float) Thermo.wetBulb(temperature, humidity, pHpa);
        o.pressureHpa = (float) pHpa;
        o.tFreeC = o.tDailyMeanC = o.tClimC = Float.NaN;
        o.blTopY = o.cloudBaseY = o.cloudTopY = o.freezingLevelY = o.snowLevelY = o.fogTopY = Integer.MIN_VALUE;
        o.visibilityM = o.midCloud = o.highCloud = Float.NaN;
        o.thunder = thunder;
        o.thunderDistanceM = Float.NaN;
        o.snowFraction = o.precipType == Thermo.SNOW ? 1f : 0f;
        o.accumMmPerGameSecond = o.precipRate * 72f / 3600f;
        o.freeU = o.lowCloudU = windU;
        o.freeV = o.lowCloudV = windV;
        o.gustPeakFactor = 1f + 2.5f * gustiness;
        o.soilWetness = o.recentRainMm = o.waterTempC = Float.NaN;
        o.source = active() ? 3 : 4;
        o.generation = 0L;
        return WeatherService.AirDetail.of(o);
    }

    /** Rain or snow at the player by the shared wet-bulb rule (vanilla decides it from the biome, which common code cannot see). */
    private static int legacyPrecipType() {
        if (!(rain > 0f)) return Thermo.NONE;
        double tw = Thermo.wetBulb(temperature, humidity, Thermo.pressure(elevation));
        return Thermo.precipType(8.0 * rain * rain, tw, temperature, 0, 0, false);
    }

    private static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }
}

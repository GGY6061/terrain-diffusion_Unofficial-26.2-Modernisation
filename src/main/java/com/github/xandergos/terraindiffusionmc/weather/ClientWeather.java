package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;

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

    /** Called every client tick. */
    public static void tick() {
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

    private static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }
}

package com.github.xandergos.terraindiffusionmc.weather;

/**
 * The weather around this game's player, as the server last reported it, eased so changes come
 * on gradually. Read by the rendering hooks (sky, rain and snow, clouds); kept in common code so
 * the shared mixins can reach it, but written only on the client.
 */
public final class ClientWeather {
    /** Ticks without a report after which the server is taken not to run regional weather. */
    private static final int STALE_TICKS = 100;

    private static volatile Thread clientThread;
    private static int sinceReport = Integer.MAX_VALUE;
    private static float targetRain, targetThunder, targetCloud, targetShift, targetU, targetV;
    private static float rain, oRain, thunder, oThunder, cloud, shift, windU, windV;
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
        if (!active()) {   // first report: start where the weather is, not from nothing
            rain = oRain = targetRain;
            thunder = oThunder = targetThunder;
            cloud = targetCloud;
            shift = targetShift;
            windU = targetU;
            windV = targetV;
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
        // clouds drift with the wind
        oCloudX = cloudX;
        oCloudZ = cloudZ;
        if (active()) {
            cloudX += windU * DRIFT;
            cloudZ += windV * DRIFT;
        }
    }

    /** Forgets everything (on leaving a world). */
    public static void reset() {
        sinceReport = Integer.MAX_VALUE;
        rain = oRain = thunder = oThunder = cloud = shift = windU = windV = 0f;
        targetRain = targetThunder = targetCloud = targetShift = targetU = targetV = 0f;
        cloudX = cloudZ = oCloudX = oCloudZ = 0;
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

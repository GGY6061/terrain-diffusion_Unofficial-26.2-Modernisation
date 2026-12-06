package com.github.xandergos.terraindiffusionmc.client;

/**
 * How loud, and at what pitch, each wind sound plays for the wind and surroundings of the
 * moment. Pure arithmetic, kept apart from {@link WindSoundHandler} so it can be checked without
 * a game.
 *
 * <p>Calm air and light air (under about 2 m/s, Beaufort 0 to 1) make no sound of their own:
 * leaves begin to rustle at about 1.5 m/s, the wind itself becomes audible from about 2 m/s,
 * grass from about 3 m/s, and sand only moves (and hisses) from about 6 m/s, and not when wet.
 * The four layers of the wind are crossfaded on a logarithmic scale of speed, at equal power,
 * centred on 3.5, 7, 13 and 22 m/s. Overall loudness grows with the logarithm of the speed.
 *
 * <p>Shelter muffles: in a building or a narrow canyon the bright layers give way to the low
 * roar of the breeze layer, everything is quieter and pitched lower; deep in rock, far from any
 * opening, nothing is heard.
 */
public final class WindMix {
    public static final int BREEZE = 0, MODERATE = 1, STRONG = 2, GALE = 3, LEAVES = 4, GRASS = 5, SAND = 6, LAYERS = 7;

    /** Centres of the wind layers (m/s). */
    private static final float[] CENTRE = {3.5f, 7f, 13f, 22f};
    private static final float[] LOG_CENTRE = new float[4];
    /** Loudness of each layer at full weight (the files are all mixed to the same level). */
    private static final float[] GAIN = {0.50f, 0.50f, 0.52f, 0.56f, 0.42f, 0.34f, 0.40f};
    private static final float GUST_GAIN = 0.55f;
    /** Below this (m/s) the wind is silent. */
    public static final float SILENT_BELOW = 2f;

    static {
        for (int k = 0; k < 4; k++) LOG_CENTRE[k] = log2(CENTRE[k]);
    }

    private WindMix() {
    }

    /** What the listener hears through: shelter and the land around. */
    public record Place(
            /* 0 enclosed on all sides and above, 1 in the open */ float open,
            /* 0 deep in rock, far from any opening, 1 near the outside */ float connected,
            /* loudness of the wind for the height and the kind of land, about 0.8 to 1.4 */ float exposure,
            /* share of leaves, grass and loose sand or dry snow around, 0..1 */ float leaves, float grass, float sand,
            /* rain on the ground, 0..1 (wet sand does not blow) */ float wet,
            /* head under water */ boolean underwater) {
    }

    /**
     * Volumes and pitches of the {@link #LAYERS} loops for a wind speed (m/s, gusts included).
     *
     * @param vol   out: volume of each loop, 0..1
     * @param pitch out: pitch of each loop
     */
    public static void layers(float speed, Place p, float[] vol, float[] pitch) {
        java.util.Arrays.fill(vol, 0f);
        java.util.Arrays.fill(pitch, 1f);
        if (p.underwater() || !(speed > 0f)) return;
        float shelter = 1f - clamp01(p.open());
        float through = clamp01(p.connected()) * (0.12f + 0.88f * (float) Math.pow(clamp01(p.open()), 0.8));
        float muffledPitch = 1f - 0.18f * shelter;
        float expo = Math.max(0.6f, Math.min(1.6f, p.exposure()));

        // the wind itself
        float loud = loudness(speed) * expo;
        if (loud > 0f) {
            // exposed ground reaches the howling layers sooner
            float x = log2(speed * (float) Math.sqrt(expo));
            float[] w = new float[4];
            weights(x, w);
            // muffled: the bright layers hand much of their weight to the low roar
            float moved = 0f;
            for (int k = MODERATE; k <= GALE; k++) {
                float keep = 1f - (k == GALE ? 0.5f : 0.8f) * shelter;
                moved += w[k] * (1f - keep);
                w[k] *= keep;
            }
            w[BREEZE] = (float) Math.sqrt(w[BREEZE] * w[BREEZE] + moved * moved);
            for (int k = 0; k < 4; k++) {
                vol[k] = clamp01(GAIN[k] * loud * w[k] * through);
                float within = Math.max(-1f, Math.min(1.5f, x - LOG_CENTRE[k]));
                pitch[k] = clampPitch((1f + 0.12f * within + 0.05f * (expo - 1f)) * muffledPitch);
            }
        }

        // what the wind moves; heard less through walls than the wind's own roar
        float near = clamp01(p.connected()) * (0.1f + 0.9f * clamp01(p.open()));
        float leaf = smoothstep(1.5f, 3.5f, speed) * (0.35f + 0.65f * clamp01((speed - 3.5f) / 14f));
        vol[LEAVES] = clamp01(GAIN[LEAVES] * clamp01(p.leaves()) * leaf * near);
        pitch[LEAVES] = clampPitch((0.92f + 0.012f * Math.min(speed, 25f)) * (1f - 0.1f * shelter));
        float blade = smoothstep(3f, 6f, speed) * (0.3f + 0.7f * clamp01((speed - 6f) / 14f));
        vol[GRASS] = clamp01(GAIN[GRASS] * clamp01(p.grass()) * blade * near);
        pitch[GRASS] = clampPitch((0.94f + 0.01f * Math.min(speed, 25f)) * (1f - 0.1f * shelter));
        float drift = smoothstep(6f, 9f, speed) * (0.35f + 0.65f * clamp01((speed - 9f) / 14f));
        float dry = 1f - clamp01(1.5f * p.wet());
        vol[SAND] = clamp01(GAIN[SAND] * clamp01(p.sand()) * drift * dry * near);
        pitch[SAND] = clampPitch((0.9f + 0.01f * Math.min(speed, 30f)) * (1f - 0.1f * shelter));
    }

    /**
     * Volume of a gust's swell, from how far the wind now stands above its mean (0 while there
     * is no gust).
     */
    public static float gust(float speed, float mean, Place p) {
        if (p.underwater()) return 0f;
        float excess = (speed - mean) / Math.max(mean, 2f);
        if (excess <= 0f) return 0f;
        float through = clamp01(p.connected()) * (0.12f + 0.88f * (float) Math.pow(clamp01(p.open()), 0.8));
        float expo = Math.max(0.6f, Math.min(1.6f, p.exposure()));
        return clamp01(GUST_GAIN * clamp01(excess / 0.5f) * (float) Math.pow(loudness(speed), 0.7) * expo * through);
    }

    /** Pitch of a gust's swell at a wind speed (m/s). */
    public static float gustPitch(float speed, Place p) {
        float s = clamp01(log2(Math.max(speed, 1f) / 4f) / 2.5f);
        return clampPitch((0.9f + 0.15f * s) * (1f - 0.18f * (1f - clamp01(p.open()))));
    }

    /**
     * Loudness of the wind (0..1) at a speed (m/s): none below {@link #SILENT_BELOW}, then
     * growing with the logarithm of the speed, full at 28 m/s.
     */
    public static float loudness(float speed) {
        if (speed <= SILENT_BELOW) return 0f;
        float l = clamp01((float) (Math.log(speed / SILENT_BELOW) / Math.log(14.0)));
        return (float) Math.pow(l, 1.3) * smoothstep(SILENT_BELOW, 3.5f, speed);
    }

    /** Equal-power crossfade of the four wind layers at log2 speed x. */
    private static void weights(float x, float[] w) {
        java.util.Arrays.fill(w, 0f);
        if (x <= LOG_CENTRE[0]) {
            w[0] = 1f;
            return;
        }
        for (int k = 0; k < 3; k++) {
            if (x <= LOG_CENTRE[k + 1]) {
                float t = (x - LOG_CENTRE[k]) / (LOG_CENTRE[k + 1] - LOG_CENTRE[k]);
                w[k] = (float) Math.cos(t * Math.PI / 2);
                w[k + 1] = (float) Math.sin(t * Math.PI / 2);
                return;
            }
        }
        w[3] = 1f;
    }

    private static float log2(float v) {
        return (float) (Math.log(v) / Math.log(2));
    }

    static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static float clampPitch(float p) {
        return Math.max(0.5f, Math.min(2f, p));
    }

    static float smoothstep(float a, float b, float v) {
        float t = clamp01((v - a) / (b - a));
        return t * t * (3f - 2f * t);
    }
}

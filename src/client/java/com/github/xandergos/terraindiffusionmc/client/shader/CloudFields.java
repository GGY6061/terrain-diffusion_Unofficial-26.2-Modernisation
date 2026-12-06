package com.github.xandergos.terraindiffusionmc.client.shader;

/**
 * Cloud fields that need the whole grid rather than one cell: the anvils of thunderstorms, blown
 * downwind from the storm tops by the wind at the tropopause and fanning out as they go. Pure
 * Java (no game classes), so it can be tested on its own.
 */
public final class CloudFields {
    /** How far an anvil reaches downwind of its storm (metres). */
    static final float ANVIL_REACH_M = 26_000f;

    private CloudFields() {
    }

    /**
     * The anvil cover of every cell, 0..1.
     *
     * @param tops       G of the weather texture (cloud tops, 0 base .. 1 tropopause), {@code n * n}
     * @param cover      R of the weather texture (cloud cover and storm intensity)
     * @param n          cells per side
     * @param upperX     wind at the cloud tops, any length (x east)
     * @param upperZ     the same (z south)
     * @param cellMetres width of a cell
     * @param out        {@code n * n} values
     */
    public static void anvils(float[] tops, float[] cover, int n, float upperX, float upperZ, float cellMetres, float[] out) {
        java.util.Arrays.fill(out, 0f);
        float len = (float) Math.hypot(upperX, upperZ);
        float dx = len > 1e-3f ? upperX / len : 0.8f, dz = len > 1e-3f ? upperZ / len : 0.6f;
        int steps = Math.max(1, Math.min(64, Math.round(ANVIL_REACH_M / cellMetres)));
        boolean any = false;
        // each storm cell spreads its anvil downwind, in a fan that widens and thins as it goes
        // (a few hundred storm cells at most, so splatting them is cheap)
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                float v = smoothstep(0.5f, 0.85f, tops[j * n + i]) * cover[j * n + i];
                if (v < 0.01f) continue;
                any = true;
                for (int s = 0; s <= steps; s++) {
                    float f = s / (float) steps;
                    float fade = v * (1f - 0.6f * f);
                    float cx = i + dx * s, cz = j + dz * s;
                    float half = 0.35f * s + 0.5f;
                    int w = (int) Math.ceil(half);
                    for (int k = -w; k <= w; k++) {
                        float lat = Math.abs(k) / half;
                        if (lat > 1f) continue;
                        int x = Math.round(cx - dz * k), z = Math.round(cz + dx * k);
                        if (x < 0 || z < 0 || x >= n || z >= n) continue;
                        float val = fade * (1f - 0.25f * lat * lat);
                        int o = z * n + x;
                        if (val > out[o]) out[o] = val;
                    }
                }
            }
        }
        if (!any) return;
        blur(out, n);
        blur(out, n);
    }

    private static void blur(float[] f, int n) {
        float[] t = f.clone();
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                float sum = 0f, w = 0f;
                for (int y = -1; y <= 1; y++) {
                    for (int x = -1; x <= 1; x++) {
                        int ii = i + x, jj = j + y;
                        if (ii < 0 || jj < 0 || ii >= n || jj >= n) continue;
                        float k = (x == 0 ? 2f : 1f) * (y == 0 ? 2f : 1f);
                        sum += t[jj * n + ii] * k;
                        w += k;
                    }
                }
                f[j * n + i] = sum / w;
            }
        }
    }

    static float smoothstep(float a, float b, float x) {
        float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return t * t * (3f - 2f * t);
    }
}

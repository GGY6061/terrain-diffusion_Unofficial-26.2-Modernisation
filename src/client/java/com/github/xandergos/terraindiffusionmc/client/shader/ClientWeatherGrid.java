package com.github.xandergos.terraindiffusionmc.client.shader;

import com.github.xandergos.terraindiffusionmc.weather.WeatherGridPayload;

import java.util.Random;

/**
 * The regional weather around the player as shader packs see it: the last grid the server sent
 * ({@link WeatherGridPayload}), carried along with the wind between grids and blended smoothly
 * into the next one, turned into the four channels of {@code uWeatherGridTex}. Also makes the
 * lightning flashes of distant thunderstorms. Client thread only.
 *
 * <p>Channels, one texel per cell, cell centres at {@code (i + 0.5) / size}:
 * <ul>
 *   <li>R: cloud density and storm intensity, 0..1;</li>
 *   <li>G: height of the cloud tops, 0 at the cloud base and 1 at the tropopause (anvils);</li>
 *   <li>B: rain or snow reaching the ground (rain shafts), 0..1;</li>
 *   <li>A: air temperature at the ground, {@code (degC + 40) / 80}; below 0.5 it freezes.</li>
 * </ul>
 *
 * <p>And the cloud layers, {@code uCloudLayersTex}, twice as wide: on the left R the low cloud's
 * form (0 heaped .. 1 layered), G the middle layer's cover, B the high layer's, A wave clouds;
 * on the right R the anvils, spread downwind from the storm tops ({@link CloudFields#anvils}).
 */
final class ClientWeatherGrid {
    /** Ticks over which a new grid replaces the old one. */
    private static final int BLEND_TICKS = 40;

    /** One grid as the server sent it, with its derived channels. */
    private static final class Grid {
        final long time;
        final int originX, originZ, cell, size;
        final float driftX, driftZ, metresPerBlock;
        final int seaLevel;
        final float[] cloud, rain, thunder, celsius, form, mid, high, lens;
        /** The anvils, worked out once for the heights they were made for. */
        float[] anvil;
        float anvilBase = Float.NaN, anvilTropo = Float.NaN;

        Grid(WeatherGridPayload p) {
            time = p.gameTime();
            originX = p.originX();
            originZ = p.originZ();
            cell = p.cellBlocks();
            size = p.size();
            driftX = p.driftX();
            driftZ = p.driftZ();
            metresPerBlock = p.metresPerBlock();
            seaLevel = p.seaLevel();
            int n = size * size;
            cloud = new float[n];
            rain = new float[n];
            thunder = new float[n];
            celsius = new float[n];
            form = new float[n];
            mid = new float[n];
            high = new float[n];
            lens = new float[n];
            for (int k = 0; k < n; k++) {
                form[k] = WeatherGridPayload.unit(p.form()[k]);
                mid[k] = WeatherGridPayload.unit(p.mid()[k]);
                high[k] = WeatherGridPayload.unit(p.high()[k]);
                lens[k] = WeatherGridPayload.unit(p.lens()[k]);
                cloud[k] = WeatherGridPayload.unit(p.cloud()[k]);
                rain[k] = WeatherGridPayload.unit(p.rain()[k]);
                thunder[k] = WeatherGridPayload.unit(p.thunder()[k]);
                celsius[k] = WeatherGridPayload.celsius(p.temperature()[k]);
            }
        }

        /** West edge of the grid at {@code t} (ticks), carried along with the weather. */
        double originX(double t) {
            return originX + driftX * (t - time);
        }

        double originZ(double t) {
            return originZ + driftZ * (t - time);
        }

        float worldSize() {
            return (float) cell * size;
        }
    }

    private Grid grid, previous;
    /** Ticks since {@link #grid} arrived. */
    private int age;
    /** The texture's contents (RGBA per texel, rows along z), and whether they changed since the last upload. */
    private float[] texels = new float[0], layers = new float[0];
    private boolean dirty;
    /** Height of the cloud base and of the tropopause above sea level (m), set by the bridge each tick. */
    private float baseMetres = 1200f, tropoMetres = 11000f;

    private final Random random = new Random();
    /** The flash now: where (blocks), when it began (ticks), and its strokes (offset in ticks and strength). */
    private double flashX, flashY, flashZ;
    private long flashStart = Long.MIN_VALUE / 2;
    private final float[] strokeAt = new float[4], strokeAmp = new float[4];
    private int strokes;

    boolean present() {
        return grid != null;
    }

    void clear() {
        grid = previous = null;
        texels = new float[0];
        layers = new float[0];
        dirty = false;
        strokes = 0;
    }

    void receive(WeatherGridPayload payload) {
        Grid g = new Grid(payload);
        // the old grid fades out only if one is already on screen and the player did not move far
        previous = grid != null && grid.cell == g.cell ? grid : null;
        grid = g;
        age = 0;
        if (texels.length != g.size * g.size * 4) texels = new float[g.size * g.size * 4];
        if (layers.length != g.size * g.size * 8) layers = new float[g.size * g.size * 8];
        rebuild(0);
    }

    int size() {
        return grid == null ? 0 : grid.size;
    }

    float worldSize() {
        return grid == null ? 0f : grid.worldSize();
    }

    float originX(double t) {
        return grid == null ? 0f : (float) grid.originX(t);
    }

    float originZ(double t) {
        return grid == null ? 0f : (float) grid.originZ(t);
    }

    float metresPerBlock() {
        return grid == null ? Float.NaN : grid.metresPerBlock;
    }

    /** How fast the weather moves (blocks per tick, x and z). */
    float[] drift() {
        return grid == null ? new float[2] : new float[]{grid.driftX, grid.driftZ};
    }

    int seaLevel() {
        return grid == null ? Integer.MIN_VALUE : grid.seaLevel;
    }

    /** R and G of the texture at block (x, z) at time t (ticks), 0 outside. */
    float[] here(double x, double z, double t) {
        float[] out = new float[2];
        Grid g = grid;
        if (g == null || texels.length < g.size * g.size * 4) return out;
        double fx = (x - g.originX(t)) / g.cell - 0.5, fz = (z - g.originZ(t)) / g.cell - 0.5;
        int n = g.size;
        int i0 = (int) Math.floor(fx), j0 = (int) Math.floor(fz);
        float ax = (float) (fx - i0), az = (float) (fz - j0);
        int i1 = Math.min(n - 1, Math.max(0, i0 + 1)), j1 = Math.min(n - 1, Math.max(0, j0 + 1));
        i0 = Math.min(n - 1, Math.max(0, i0));
        j0 = Math.min(n - 1, Math.max(0, j0));
        for (int c = 0; c < 2; c++) {
            float a = texels[(j0 * n + i0) * 4 + c], b = texels[(j0 * n + i1) * 4 + c];
            float d = texels[(j1 * n + i0) * 4 + c], e = texels[(j1 * n + i1) * 4 + c];
            float top = a + (b - a) * ax, bottom = d + (e - d) * ax;
            out[c] = top + (bottom - top) * az;
        }
        return out;
    }

    float[] texels() {
        return texels;
    }

    /** The cloud layers' texels: {@code 2 * size} wide, {@code size} high (see the class comment). */
    float[] layers() {
        return layers;
    }

    /** Whether the texels changed since this was last asked. */
    boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    /** The heights the G channel spans; when they move the channel is recomputed. */
    void setHeights(float base, float tropo) {
        if (Math.abs(base - baseMetres) < 25f && Math.abs(tropo - tropoMetres) < 100f) return;
        baseMetres = base;
        tropoMetres = tropo;
        if (grid != null) rebuild(Math.min(1f, age / (float) BLEND_TICKS));
    }

    /** Once a tick: blends towards the newest grid and makes lightning. */
    void tick(long gameTime) {
        if (grid == null) return;
        if (previous != null) {
            age++;
            float w = Math.min(1f, age / (float) BLEND_TICKS);
            rebuild(w);
            if (w >= 1f) previous = null;
        }
        lightning(gameTime);
    }

    /**
     * Fills the texels from the newest grid, mixed with the previous one (carried to where its
     * weather is now) by {@code 1 - w}.
     */
    private void rebuild(float w) {
        Grid g = grid;
        int n = g.size;
        double t = g.time + age;
        double ox = g.originX(t), oz = g.originZ(t);
        float[] ga = anvils(g), pa = previous != null && w < 1f ? anvils(previous) : null;
        float[] px = new float[9];
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int k = j * n + i;
                float c = g.cloud[k], r = g.rain[k], th = g.thunder[k], tc = g.celsius[k];
                float fo = g.form[k], mi = g.mid[k], hi = g.high[k], le = g.lens[k], an = ga[k];
                if (pa != null) {
                    double x = ox + (i + 0.5) * g.cell, z = oz + (j + 0.5) * g.cell;
                    if (sample(previous, pa, x, z, t, px)) {
                        c = px[0] + (c - px[0]) * w;
                        r = px[1] + (r - px[1]) * w;
                        th = px[2] + (th - px[2]) * w;
                        tc = px[3] + (tc - px[3]) * w;
                        fo = px[4] + (fo - px[4]) * w;
                        mi = px[5] + (mi - px[5]) * w;
                        hi = px[6] + (hi - px[6]) * w;
                        le = px[7] + (le - px[7]) * w;
                        an = px[8] + (an - px[8]) * w;
                    }
                }
                int o = k * 4;
                texels[o] = density(c, r, th);
                texels[o + 1] = tops(c, r, th, fo);
                texels[o + 2] = Math.min(1f, Math.max(r, 0.85f * th) * (c > 0.05f ? 1f : 0f));
                texels[o + 3] = clamp01((tc + 40f) / 80f);
                int lo = (j * 2 * n + i) * 4, ro = (j * 2 * n + n + i) * 4;
                layers[lo] = fo;
                layers[lo + 1] = mi;
                layers[lo + 2] = hi;
                layers[lo + 3] = le;
                layers[ro] = an;
            }
        }
        dirty = true;
    }

    /** The anvils of a grid's storms, blown downwind by the wind aloft (the way the weather moves). */
    private float[] anvils(Grid g) {
        if (g.anvil != null && g.anvilBase == baseMetres && g.anvilTropo == tropoMetres) return g.anvil;
        int n = g.size;
        float[] tops = new float[n * n], cover = new float[n * n];
        for (int k = 0; k < n * n; k++) {
            tops[k] = tops(g.cloud[k], g.rain[k], g.thunder[k], g.form[k]);
            cover[k] = density(g.cloud[k], g.rain[k], g.thunder[k]);
        }
        float[] out = new float[n * n];
        CloudFields.anvils(tops, cover, n, g.driftX, g.driftZ, g.cell * g.metresPerBlock, out);
        g.anvil = out;
        g.anvilBase = baseMetres;
        g.anvilTropo = tropoMetres;
        return out;
    }

    /** R: how thick the cloud is, storms the thickest. */
    static float density(float cloud, float rain, float thunder) {
        return clamp01(cloud * (0.75f + 0.25f * rain) + 0.35f * thunder);
    }

    /**
     * G: how high the cloud reaches, as a fraction of the way from the base to the tropopause.
     * Fair-weather cumulus stay shallow and heaps grow taller with more cover and showers;
     * layers (stratocumulus, stratus) stay thin; rain clouds (nimbostratus) reach a few
     * kilometres; thunderstorms tower to the tropopause and spread into anvils.
     */
    float tops(float cloud, float rain, float thunder, float form) {
        if (cloud < 0.02f) return 0f;
        float span = Math.max(500f, tropoMetres - baseMetres);
        float heaped = 350f + 1800f * cloud + 4500f * rain * cloud;
        float layered = 300f + 500f * cloud + 3200f * rain * cloud;
        float depth = heaped + (layered - heaped) * smoothstep(0.3f, 0.85f, form);
        float storm = smoothstep(0.12f, 0.55f, thunder);
        depth += (span - depth) * storm;
        return clamp01(depth / span);
    }

    /** Bilinear sample of a grid's raw fields (and its anvils) at block (x, z) at time t; false outside it. */
    private static boolean sample(Grid g, float[] anvil, double x, double z, double t, float[] out) {
        double fx = (x - g.originX(t)) / g.cell - 0.5, fz = (z - g.originZ(t)) / g.cell - 0.5;
        if (fx < -0.5 || fz < -0.5 || fx > g.size - 0.5 || fz > g.size - 0.5) return false;
        int i0 = (int) Math.floor(fx), j0 = (int) Math.floor(fz);
        float ax = (float) (fx - i0), az = (float) (fz - j0);
        int n = g.size;
        int i1 = Math.min(n - 1, Math.max(0, i0 + 1)), j1 = Math.min(n - 1, Math.max(0, j0 + 1));
        i0 = Math.min(n - 1, Math.max(0, i0));
        j0 = Math.min(n - 1, Math.max(0, j0));
        int a = j0 * n + i0, b = j0 * n + i1, c = j1 * n + i0, d = j1 * n + i1;
        out[0] = bilerp(g.cloud, a, b, c, d, ax, az);
        out[1] = bilerp(g.rain, a, b, c, d, ax, az);
        out[2] = bilerp(g.thunder, a, b, c, d, ax, az);
        out[3] = bilerp(g.celsius, a, b, c, d, ax, az);
        out[4] = bilerp(g.form, a, b, c, d, ax, az);
        out[5] = bilerp(g.mid, a, b, c, d, ax, az);
        out[6] = bilerp(g.high, a, b, c, d, ax, az);
        out[7] = bilerp(g.lens, a, b, c, d, ax, az);
        out[8] = bilerp(anvil, a, b, c, d, ax, az);
        return true;
    }

    private static float bilerp(float[] f, int a, int b, int c, int d, float ax, float az) {
        float top = f[a] + (f[b] - f[a]) * ax, bottom = f[c] + (f[d] - f[c]) * ax;
        return top + (bottom - top) * az;
    }

    // --- lightning ------------------------------------------------------------------------------

    /** Lightning in the thunderstorms of the grid: now and then a flash in a cell, weighted by thunder² and area. */
    private void lightning(long gameTime) {
        if (gameTime - flashStart < 14) return;   // one flash at a time
        Grid g = grid;
        float total = 0f;
        for (float th : g.thunder) if (th > 0.25f) total += th * th;
        // flashes per tick: about 2e-4 per km² of thunderstorm (a few a minute from one storm cell)
        float cellKm = g.cell * g.metresPerBlock / 1000f;
        if (total <= 0f || random.nextFloat() >= Math.min(0.35f, total * cellKm * cellKm * 2e-4f)) return;
        float pick = random.nextFloat() * total;
        int k = 0;
        for (; k < g.thunder.length; k++) {
            float th = g.thunder[k];
            if (th > 0.25f && (pick -= th * th) <= 0f) break;
        }
        if (k >= g.thunder.length) return;
        int i = k % g.size, j = k / g.size;
        double t = gameTime;
        double x = g.originX(t) + (i + random.nextDouble()) * g.cell;
        double z = g.originZ(t) + (j + random.nextDouble()) * g.cell;
        float top = baseMetres + (tropoMetres - baseMetres) * tops(g.cloud[k], g.rain[k], g.thunder[k], g.form[k]);
        float y = baseMetres + (top - baseMetres) * (0.25f + 0.45f * random.nextFloat());
        flash(x, g.seaLevel + y / g.metresPerBlock, z, gameTime);
    }

    /** A flash at (x, y, z) in blocks: one to four strokes over about half a second. */
    void flash(double x, double y, double z, long gameTime) {
        flashX = x;
        flashY = y;
        flashZ = z;
        flashStart = gameTime;
        strokes = 1 + random.nextInt(4);
        float at = 0f;
        for (int s = 0; s < strokes; s++) {
            strokeAt[s] = at;
            strokeAmp[s] = s == 0 ? 1f : 0.45f + 0.5f * random.nextFloat();
            at += 1.5f + 3f * random.nextFloat();
        }
    }

    /** How bright the flash is at {@code t} (ticks, fractional), 0..1. */
    float flashIntensity(double t) {
        double since = t - flashStart;
        if (since < 0 || since > 20) return 0f;
        float v = 0f;
        for (int s = 0; s < strokes; s++) {
            double d = since - strokeAt[s];
            if (d >= 0) v = Math.max(v, strokeAmp[s] * (float) Math.exp(-d / 1.2));
        }
        return clamp01(v);
    }

    double flashX() {
        return flashX;
    }

    double flashY() {
        return flashY;
    }

    double flashZ() {
        return flashZ;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static float smoothstep(float a, float b, float x) {
        float t = clamp01((x - a) / (b - a));
        return t * t * (3f - 2f * t);
    }
}

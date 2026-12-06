package com.github.xandergos.terraindiffusionmc.client.map;

import com.github.xandergos.terraindiffusionmc.client.ClientSettings;
import com.github.xandergos.terraindiffusionmc.client.ClientSettings.MapFill;
import com.github.xandergos.terraindiffusionmc.weather.WeatherGridPayload;

import java.util.Locale;

/**
 * The regional weather as layers on a map: a colour fill (temperature, or rain and snow) and wind
 * arrows, drawn into an image over a stretch of the world, and the weather at one place for a
 * readout under the mouse. Uses the same grids the shader packs get ({@link WeatherGridPayload}):
 * the fine one near the player, the coarse far one beyond it. Knows nothing of any map mod: the
 * JourneyMap plugin asks it for images.
 */
public final class WeatherMapLayers {
    /** Whether a map mod that can show the layers is installed and set up. */
    private static volatile boolean available;
    private static volatile WeatherGridPayload grid, far;
    private static volatile Runnable listener = () -> { };

    private WeatherMapLayers() {
    }

    /** Called by a map plugin once it is ready; {@code onGrid} runs on the client thread for each new grid. */
    public static void setAvailable(Runnable onGrid) {
        listener = onGrid;
        available = true;
    }

    /** Whether the grid is wanted for the map: a map mod shows it and a layer is switched on. */
    public static boolean wanted() {
        return available && (ClientSettings.mapFill() != MapFill.NONE || ClientSettings.mapWind());
    }

    public static void receive(WeatherGridPayload payload) {
        if (payload.page() == WeatherGridPayload.FAR) far = payload;
        else grid = payload;
        listener.run();
    }

    public static void clear() {
        grid = null;
        far = null;
        listener.run();
    }

    public static boolean hasGrid() {
        return grid != null || far != null;
    }

    /** The weather at one place. Temperature in degC, wind in m/s (u towards east, v towards south), the rest 0..1. */
    public record Sample(float cloud, float rain, float thunder, float celsius, float windU, float windV) {
        public float windSpeed() {
            return (float) Math.hypot(windU, windV);
        }

        public boolean snow() {
            return celsius < 0.5f;
        }
    }

    /** The square the grids cover (block x, z of the north-west corner, side in blocks) at game time t, or null. */
    public static double[] bounds(double t) {
        WeatherGridPayload g = far != null ? far : grid;
        if (g == null) return null;
        double dt = t - g.gameTime();
        return new double[]{g.originX() + g.driftX() * dt, g.originZ() + g.driftZ() * dt, (double) g.cellBlocks() * g.size()};
    }

    /** The weather at block (x, z) at game time t: the near grid's where it reaches, else the far one's; null outside both. */
    public static Sample sample(double x, double z, double t) {
        WeatherGridPayload g = grid, f = far;
        Sample s = g == null ? null : sample(g, x, z, t);
        return s != null || f == null ? s : sample(f, x, z, t);
    }

    private static Sample sample(WeatherGridPayload g, double x, double z, double t) {
        double dt = t - g.gameTime();
        double fx = (x - g.originX() - g.driftX() * dt) / g.cellBlocks() - 0.5;
        double fz = (z - g.originZ() - g.driftZ() * dt) / g.cellBlocks() - 0.5;
        int n = g.size();
        if (fx < -0.5 || fz < -0.5 || fx > n - 0.5 || fz > n - 0.5) return null;
        int i0 = (int) Math.floor(fx), j0 = (int) Math.floor(fz);
        float ax = (float) (fx - i0), az = (float) (fz - j0);
        int i1 = clamp(i0 + 1, n), j1 = clamp(j0 + 1, n);
        i0 = clamp(i0, n);
        j0 = clamp(j0, n);
        int a = j0 * n + i0, b = j0 * n + i1, c = j1 * n + i0, d = j1 * n + i1;
        return new Sample(
                lerpUnit(g.cloud(), a, b, c, d, ax, az),
                lerpUnit(g.rain(), a, b, c, d, ax, az),
                lerpUnit(g.thunder(), a, b, c, d, ax, az),
                lerp(WeatherGridPayload.celsius(g.temperature()[a]), WeatherGridPayload.celsius(g.temperature()[b]),
                        WeatherGridPayload.celsius(g.temperature()[c]), WeatherGridPayload.celsius(g.temperature()[d]), ax, az),
                lerp(WeatherGridPayload.wind(g.windU()[a]), WeatherGridPayload.wind(g.windU()[b]),
                        WeatherGridPayload.wind(g.windU()[c]), WeatherGridPayload.wind(g.windU()[d]), ax, az),
                lerp(WeatherGridPayload.wind(g.windV()[a]), WeatherGridPayload.wind(g.windV()[b]),
                        WeatherGridPayload.wind(g.windV()[c]), WeatherGridPayload.wind(g.windV()[d]), ax, az));
    }

    // --- the image ------------------------------------------------------------------------------

    /**
     * The layers as ARGB pixels (rows north to south) over blocks [minX, maxX) x [minZ, maxZ) at
     * game time t, width x height pixels. Wind arrows stand every {@code arrowSpacing} pixels.
     * Transparent where there is nothing to show or no weather. Safe to call off the client thread.
     */
    public static int[] image(MapFill fill, boolean wind, double minX, double minZ, double maxX, double maxZ,
                              int width, int height, double t, float opacity, float arrowSpacing) {
        int[] px = new int[width * height];
        if (!hasGrid()) return px;
        double bx = (maxX - minX) / width, bz = (maxZ - minZ) / height;
        double[] box = bounds(t);
        double edge = box[2] * 0.03;
        if (fill != MapFill.NONE) {
            for (int y = 0; y < height; y++) {
                double z = minZ + (y + 0.5) * bz;
                for (int x = 0; x < width; x++) {
                    double wx = minX + (x + 0.5) * bx;
                    Sample s = sample(wx, z, t);
                    if (s == null) continue;
                    double inset = Math.min(Math.min(wx - box[0], box[0] + box[2] - wx), Math.min(z - box[1], box[1] + box[2] - z));
                    float fade = (float) Math.max(0, Math.min(1, inset / edge));
                    int c = fill == MapFill.TEMPERATURE ? temperatureColor(s.celsius()) : precipitationColor(s);
                    px[y * width + x] = scaleAlpha(c, opacity * fade);
                }
            }
        }
        if (wind && arrowSpacing >= 6f) arrows(px, width, height, minX, minZ, bx, bz, t, arrowSpacing);
        return px;
    }

    private static void arrows(int[] px, int width, int height, double minX, double minZ,
                               double bx, double bz, double t, float spacing) {
        // arrows on a lattice fixed to the world, so they do not crawl when the view moves
        double sx = spacing * bx, sz = spacing * bz;
        long i0 = (long) Math.floor(minX / sx), j0 = (long) Math.floor(minZ / sz);
        long i1 = (long) Math.ceil((minX + width * bx) / sx), j1 = (long) Math.ceil((minZ + height * bz) / sz);
        for (long j = j0; j <= j1; j++) {
            for (long i = i0; i <= i1; i++) {
                double wx = (i + 0.5) * sx, wz = (j + 0.5) * sz;
                Sample s = sample(wx, wz, t);
                if (s == null) continue;
                float cx = (float) ((wx - minX) / bx), cy = (float) ((wz - minZ) / bz);
                arrow(px, width, height, cx, cy, s.windU(), s.windV(), s.windSpeed(), spacing);
            }
        }
    }

    /** One arrow pointing where the wind blows, longer and redder in stronger wind; a ring when calm. */
    private static void arrow(int[] px, int width, int height, float cx, float cy, float u, float v, float speed, float spacing) {
        int color = windColor(speed);
        float half = Math.max(0.8f, spacing * 0.045f);
        if (speed < 0.7f) {
            float r = spacing * 0.12f;
            stamp(px, width, height, cx - r - 3, cy - r - 3, cx + r + 3, cy + r + 3, color, half, (x, y) -> Math.abs((float) Math.hypot(x - cx, y - cy) - r));
            return;
        }
        float len = spacing * (0.3f + 0.55f * Math.min(1f, speed / 22f));
        float l = (float) Math.hypot(u, v);
        float dx = u / l, dy = v / l;
        float x0 = cx - dx * len * 0.5f, y0 = cy - dy * len * 0.5f, x1 = cx + dx * len * 0.5f, y1 = cy + dy * len * 0.5f;
        float head = Math.max(3f, len * 0.35f);
        // the two barbs of the head, 28 degrees off the shaft
        float c = 0.883f, s = 0.469f;
        float hx1 = x1 - head * (dx * c - dy * s), hy1 = y1 - head * (dy * c + dx * s);
        float hx2 = x1 - head * (dx * c + dy * s), hy2 = y1 - head * (dy * c - dx * s);
        float pad = half + 3;
        stamp(px, width, height, Math.min(Math.min(x0, x1), Math.min(hx1, hx2)) - pad, Math.min(Math.min(y0, y1), Math.min(hy1, hy2)) - pad,
                Math.max(Math.max(x0, x1), Math.max(hx1, hx2)) + pad, Math.max(Math.max(y0, y1), Math.max(hy1, hy2)) + pad,
                color, half, (x, y) -> Math.min(segment(x, y, x0, y0, x1, y1), Math.min(segment(x, y, x1, y1, hx1, hy1), segment(x, y, x1, y1, hx2, hy2))));
    }

    private interface Distance {
        float at(float x, float y);
    }

    /** Draws a shape given by its distance function: a line of half-width {@code half} with a dark rim. */
    private static void stamp(int[] px, int width, int height, float ax, float ay, float bx, float by, int color, float half, Distance shape) {
        int x0 = Math.max(0, (int) Math.floor(ax)), y0 = Math.max(0, (int) Math.floor(ay));
        int x1 = Math.min(width - 1, (int) Math.ceil(bx)), y1 = Math.min(height - 1, (int) Math.ceil(by));
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                float d = shape.at(x + 0.5f, y + 0.5f);
                float rim = clamp01(half + 1.6f - d);
                if (rim <= 0f) continue;
                float core = clamp01(half + 0.5f - d);
                int k = y * width + x;
                px[k] = over(px[k], 0x202020, rim * 0.75f);
                px[k] = over(px[k], color, core);
            }
        }
    }

    private static float segment(float x, float y, float ax, float ay, float bx, float by) {
        float vx = bx - ax, vy = by - ay;
        float h = clamp01(((x - ax) * vx + (y - ay) * vy) / Math.max(1e-6f, vx * vx + vy * vy));
        return (float) Math.hypot(x - ax - vx * h, y - ay - vy * h);
    }

    /** Lays a colour (RGB) with coverage a over an ARGB pixel. */
    private static int over(int dst, int rgb, float a) {
        if (a <= 0f) return dst;
        float da = (dst >>> 24) / 255f;
        float oa = a + da * (1 - a);
        if (oa <= 0f) return 0;
        int r = Math.round((((rgb >> 16) & 255) * a + ((dst >> 16) & 255) * da * (1 - a)) / oa);
        int g = Math.round((((rgb >> 8) & 255) * a + ((dst >> 8) & 255) * da * (1 - a)) / oa);
        int b = Math.round(((rgb & 255) * a + (dst & 255) * da * (1 - a)) / oa);
        return Math.round(oa * 255) << 24 | r << 16 | g << 8 | b;
    }

    // --- colours --------------------------------------------------------------------------------

    private static final float[] TEMP_AT = {-30, -15, -5, 0, 5, 12, 20, 27, 34, 42};
    private static final int[] TEMP_RGB = {0x7b2fa8, 0x3b4cc0, 0x4f8fe0, 0x8fd0f5, 0x7fd4a4, 0x8fd060,
            0xf0e04a, 0xf6a23a, 0xe2522b, 0x9e1a1a};

    /** Temperature colour (RGB, opaque). */
    public static int temperatureColor(float celsius) {
        return 0xff000000 | ramp(TEMP_AT, TEMP_RGB, celsius);
    }

    private static final float[] RAIN_AT = {0.04f, 0.12f, 0.25f, 0.4f, 0.6f, 0.8f};
    private static final int[] RAIN_RGB = {0x7fd8ff, 0x3fbf5f, 0x1f9a2f, 0xf0dc32, 0xf08c1e, 0xdc1e1e};
    private static final int[] SNOW_RGB = {0xe8f2ff, 0xc8dcff, 0xa0bcff, 0x8098f8, 0x6c70e8, 0x6a4cd0};

    /** Precipitation colour (ARGB): radar colours for rain, pale blues for snow, transparent when dry. */
    public static int precipitationColor(Sample s) {
        float r = s.rain();
        if (r < 0.03f) return 0;
        int rgb = ramp(RAIN_AT, s.snow() ? SNOW_RGB : RAIN_RGB, r);
        if (s.thunder() > 0.3f && !s.snow()) rgb = mixRgb(rgb, 0xc83cc8, Math.min(1f, (s.thunder() - 0.3f) * 1.6f));
        float a = clamp01((r - 0.03f) / 0.08f);
        return Math.round(a * 255) << 24 | rgb;
    }

    /** Arrow colour (RGB) by wind speed (m/s): white in a breeze, through yellow and orange to red in a gale. */
    public static int windColor(float speed) {
        return ramp(new float[]{0, 6, 11, 17, 25}, new int[]{0xffffff, 0xffffff, 0xfff07a, 0xffa23c, 0xff4a3a}, speed);
    }

    private static int ramp(float[] at, int[] rgb, float v) {
        if (v <= at[0]) return rgb[0];
        for (int k = 1; k < at.length; k++) {
            if (v <= at[k]) return mixRgb(rgb[k - 1], rgb[k], (v - at[k - 1]) / (at[k] - at[k - 1]));
        }
        return rgb[rgb.length - 1];
    }

    private static int mixRgb(int a, int b, float f) {
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * f);
        int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * f);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * f);
        return r << 16 | g << 8 | bl;
    }

    private static int scaleAlpha(int argb, float f) {
        return Math.round((argb >>> 24) * clamp01(f)) << 24 | (argb & 0xffffff);
    }

    // --- legend and readout ---------------------------------------------------------------------

    /** Stops of the legend for a fill: value labels and colours (ARGB). */
    public static String[] legendLabels(MapFill fill) {
        if (fill == MapFill.TEMPERATURE) {
            ClientSettings.TemperatureUnit unit = ClientSettings.temperatureUnit();
            String[] out = new String[TEMP_AT.length];
            for (int k = 0; k < out.length; k++) out[k] = Math.round(unit.convert(TEMP_AT[k])) + "";
            return out;
        }
        return new String[]{"light", "", "moderate", "", "heavy", "storm"};
    }

    /** The legend's colour (ARGB) at fraction f along its bar, the stops evenly spaced. */
    public static int legendColor(MapFill fill, boolean snow, float f) {
        int[] rgb = fill == MapFill.TEMPERATURE ? TEMP_RGB : (snow ? SNOW_RGB : RAIN_RGB);
        float p = clamp01(f) * (rgb.length - 1);
        int k = Math.min((int) p, rgb.length - 2);
        return 0xff000000 | mixRgb(rgb[k], rgb[k + 1], p - k);
    }

    private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    /** Lines describing the weather at a place, in the player's units. */
    public static String[] describe(Sample s) {
        ClientSettings.TemperatureUnit tu = ClientSettings.temperatureUnit();
        String temp = String.format(Locale.ROOT, "%.1f%s", tu.convert(s.celsius()), tu.label);
        float speed = s.windSpeed();
        String wind = speed < 0.7f ? "Calm" : "Wind " + ClientSettings.windUnit().format(speed) + " from " + compassFrom(s.windU(), s.windV());
        String sky;
        if (s.rain() >= 0.03f && s.thunder() > 0.3f && !s.snow()) {
            sky = "Thunderstorm";
        } else if (s.rain() >= 0.03f) {
            String kind = s.snow() ? "snow" : "rain";
            sky = s.rain() < 0.15f ? "Light " + kind : (s.rain() < 0.45f ? (s.snow() ? "Snow" : "Rain") : "Heavy " + kind);
        } else {
            sky = s.cloud() < 0.15f ? "Clear" : (s.cloud() < 0.5f ? "Partly cloudy" : (s.cloud() < 0.8f ? "Cloudy" : "Overcast"));
        }
        return new String[]{temp, wind, sky};
    }

    /** The compass point the wind comes from (u towards east, v towards south). */
    static String compassFrom(float u, float v) {
        // the wind comes from the opposite side: -u, -v; bearing clockwise from north (-z)
        double bearing = Math.toDegrees(Math.atan2(-u, v));
        int k = (int) Math.floorMod(Math.round(bearing / 45.0), 8);
        return COMPASS[k];
    }

    // --- small helpers --------------------------------------------------------------------------

    private static int clamp(int i, int n) {
        return Math.max(0, Math.min(n - 1, i));
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float lerpUnit(byte[] f, int a, int b, int c, int d, float ax, float az) {
        return lerp(WeatherGridPayload.unit(f[a]), WeatherGridPayload.unit(f[b]), WeatherGridPayload.unit(f[c]), WeatherGridPayload.unit(f[d]), ax, az);
    }

    private static float lerp(float a, float b, float c, float d, float ax, float az) {
        float top = a + (b - a) * ax, bottom = c + (d - c) * ax;
        return top + (bottom - top) * az;
    }
}

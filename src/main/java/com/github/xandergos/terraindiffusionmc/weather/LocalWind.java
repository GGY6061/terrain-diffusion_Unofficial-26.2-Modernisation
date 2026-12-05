package com.github.xandergos.terraindiffusionmc.weather;

/**
 * The wind where a player stands: the regional flow of {@link WeatherModel} as the land around
 * bends, slows and speeds it, and how gusty it is there.
 *
 * <ul>
 *   <li><b>Shelter.</b> Hills, walls and trees on the side the wind comes from slow it: the higher
 *   they rise above the eye for their distance, the stiller the air. Out of their lee, and on
 *   crests and cliff tops with nothing higher upwind, it blows harder than in the open.</li>
 *   <li><b>Channelling.</b> Where the land is open only along a line, as in a valley, a street or
 *   a forest aisle, the wind turns to blow along it, towards the end nearest its own direction.</li>
 *   <li><b>Height.</b> Wind strengthens with height above the surrounding tops and with altitude:
 *   summits and high plateaus are windy.</li>
 *   <li><b>Roofs.</b> Under a roof only what reaches through openings is left: sky light at the
 *   eye stands in for how open the place is (a tree canopy, a porch, a closed room, a cave).</li>
 *   <li><b>Gusts.</b> How unsteady the wind is grows over rough ground (trees, buildings, broken
 *   terrain), in the lee of obstacles, under afternoon heating, in rain and above all in
 *   thunderstorms; it is calmer on still clear nights. The client turns it into gusts and lulls.</li>
 * </ul>
 *
 * <p>Everything is measured in blocks around the player, out to 192 blocks.
 */
public final class LocalWind {
    /** What the wind needs to know of the surroundings, in blocks. */
    public interface Surroundings {
        /**
         * Y of the first free block above column (x, z), counting terrain, water, trees and
         * buildings; NaN where it is not known (not loaded).
         */
        float top(int x, int z);

        /** Sky light (0..15) at block (x, y, z). */
        int skyLight(int x, int y, int z);
    }

    /**
     * @param u          mean wind towards +x (east), m/s
     * @param v          mean wind towards +z (south), m/s
     * @param gustiness  turbulence intensity: the spread of gusts and lulls relative to the mean (0.06..0.6)
     * @param roofed     something stands overhead
     * @param enclosed   roofed with no sky light reaching the eye (a closed room or a cave)
     * @param surfaceY   Y of the first free block above the player's column (NaN if unknown)
     */
    public record Result(float u, float v, float gustiness, boolean roofed, boolean enclosed, float surfaceY) {
    }

    static final int DIRS = 16;
    private static final int[] RINGS = {2, 3, 5, 8, 12, 16, 24, 32, 48, 64, 96, 128, 192};
    /** Rings that describe the immediate surroundings (roughness, height above the tops). */
    private static final int NEAR = 16;

    private static final double[] COS = new double[DIRS], SIN = new double[DIRS];

    static {
        for (int k = 0; k < DIRS; k++) {
            COS[k] = Math.cos(2 * Math.PI * k / DIRS);
            SIN[k] = Math.sin(2 * Math.PI * k / DIRS);
        }
    }

    private LocalWind() {
    }

    /**
     * The wind at an eye position.
     *
     * @param regU      regional wind towards +x (m/s)
     * @param regV      regional wind towards +z (m/s)
     * @param day       phase of the day-night swing (1 warmest hour, -1 coldest)
     * @param altitudeM height of the eye above sea level (world metres, 0 at or below the sea)
     */
    public static Result compute(Surroundings s, double ex, double ey, double ez, float regU, float regV,
                                 float rain, float thunder, float cloud, float day, float altitudeM) {
        // the horizon in each direction: the steepest rise of the tops seen from the eye
        // and, close by, the mean of the tops and how broken they are: the departure of each from the
        // line through its neighbours on the ray (trees and walls stand out, a smooth slope does not)
        double[] horizon = new double[DIRS];
        float[] hs = new float[RINGS.length];
        double sum = 0, rough = 0;
        int n = 0, nr = 0;
        for (int k = 0; k < DIRS; k++) {
            double best = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < RINGS.length; i++) {
                int d = RINGS[i];
                float h = s.top((int) Math.floor(ex + COS[k] * d), (int) Math.floor(ez + SIN[k] * d));
                hs[i] = h;
                if (Float.isNaN(h)) continue;
                best = Math.max(best, Math.atan2(h - ey, d));
                if (d <= NEAR) {
                    sum += h;
                    n++;
                }
            }
            horizon[k] = best == Double.NEGATIVE_INFINITY ? 0 : best;
            for (int i = 1; i + 1 < RINGS.length && RINGS[i + 1] <= NEAR; i++) {
                if (Float.isNaN(hs[i - 1]) || Float.isNaN(hs[i]) || Float.isNaN(hs[i + 1])) continue;
                double f = (RINGS[i] - RINGS[i - 1]) / (double) (RINGS[i + 1] - RINGS[i - 1]);
                rough += Math.abs(hs[i] - (hs[i - 1] + (hs[i + 1] - hs[i - 1]) * f));
                nr++;
            }
        }
        double meanNear = n > 0 ? sum / n : ey - 1.6;
        double broken = nr > 0 ? rough / nr : 0;   // blocks

        int bx = (int) Math.floor(ex), bz = (int) Math.floor(ez), by = (int) Math.floor(ey);
        float surface = s.top(bx, bz);
        boolean roofed = !Float.isNaN(surface) && surface > ey;
        int sky = roofed ? s.skyLight(bx, by, bz) : 15;
        boolean enclosed = roofed && sky == 0;

        double speed0 = Math.hypot(regU, regV);
        double to = speed0 > 1e-4 ? Math.atan2(regV, regU) : 0;

        // channelling: the flow follows the lines open at both ends, nearest its own direction first
        double[] line = new double[DIRS];
        for (int k = 0; k < DIRS; k++) {
            line[k] = openness(horizon[k]) * openness(horizon[(k + DIRS / 2) % DIRS]);
        }
        double cx = 0, cz = 0;
        for (int k = 0; k < DIRS; k++) {
            double a = Math.max(0, Math.cos(2 * Math.PI * k / DIRS - to) + 0.35);
            double w = a * a * line[k] * line[k];
            cx += w * COS[k];
            cz += w * SIN[k];
        }
        double local = Math.hypot(cx, cz) > 1e-4 ? Math.atan2(cz, cx) : to;

        // shelter (or exposure) from what lies upwind, along the local and the regional flow
        double upwind = 0.6 * upwindHorizon(horizon, local) + 0.4 * upwindHorizon(horizon, to);
        // behind a low rise (10 degrees) about 0.7 of the open wind, a wall close by (25) 0.3,
        // a forest interior (35 and more) about a tenth; crests up to 1.6 times
        double exposure = upwind >= 0
                ? Math.pow(Math.max(0.2, 1 - upwind / 0.75), 1.4)
                : Math.min(1.6, 1 - 1.5 * upwind);

        double above = ey - meanNear;   // height above the surrounding tops
        double fHeight = above > 2 ? Math.min(1.6, 1 + 0.22 * Math.log(1 + (above - 2) / 6)) : 1;
        double fAltitude = 1 + Math.min(1.2, Math.max(0f, altitudeM) / 2500.0);
        double fRoof = roofed ? (sky / 15.0) * (sky / 15.0) : 1;
        double speed = Math.min(45, speed0 * fAltitude * exposure * fHeight * fRoof);

        // how unsteady it is
        double lee = clamp01(upwind / 0.3);
        double gust = 0.10 + 0.20 * clamp01(broken / 3) + 0.15 * lee + 0.12 * Math.max(0, day) * (1 - cloud)
                + 0.25 * thunder + 0.08 * rain;
        if (day < -0.3f && cloud < 0.5f) gust *= 0.8;   // still, clear nights
        gust = Math.max(0.06, Math.min(0.6, gust));

        return new Result((float) (speed * Math.cos(local)), (float) (speed * Math.sin(local)), (float) gust,
                roofed, enclosed, surface);
    }

    /** How open a direction is (1 flat or falling away, 0 walled off) from its horizon angle. */
    private static double openness(double horizon) {
        return clamp01(1 - Math.max(0, horizon) / 0.6);
    }

    /** Mean horizon over the sector the wind comes from (about 45 degrees either side). */
    private static double upwindHorizon(double[] horizon, double towards) {
        double from = towards + Math.PI, s = 0, w = 0;
        for (int k = 0; k < DIRS; k++) {
            double c = Math.max(0, Math.cos(2 * Math.PI * k / DIRS - from));
            double a = c * c * c * c;
            s += a * horizon[k];
            w += a;
        }
        return w > 0 ? s / w : 0;
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}

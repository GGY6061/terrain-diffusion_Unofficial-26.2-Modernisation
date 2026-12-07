package com.github.xandergos.terraindiffusionmc.pipeline;

/**
 * A land-hint field of separate continents, for the Earth continent size.
 *
 * <p>Plain low-frequency noise joins its high ground into one network, so large land masses
 * come out as a single connected land. Here the plane is cut into jittered Voronoi cells about
 * {@link #SPACING} coarse cells apart (~8,800 km). Most cells hold one continent: a domain-warped
 * ellipse of its own size, aspect and direction; some hold only ocean. A band along every cell
 * border is pushed down into ocean, so neighbouring continents stay apart. A few neighbouring pairs
 * are merged instead: their border band is dropped and an isthmus of random width joins them
 * (like the Americas, or Africa and Eurasia). Noise on top gives the coasts and the inland relief.
 *
 * <p>The value is only an ordering, like a noise value: {@code SyntheticMapFactory} maps its
 * percentiles to the real elevation distribution, so the land share is set there, not here.
 * Coordinates are coarse cells (7.68 km at 30 m native resolution). The field is shifted so the
 * world origin lies near the centre of a continent: with ~70% ocean and continents thousands of
 * km apart, the spawn search around the origin would otherwise often find no land in reach.
 */
final class ContinentField {
    /** Distance between continent cell sites, in coarse cells. */
    static final float SPACING = 1150f;
    private static final float JITTER = 0.30f;
    /** Share of cells with no continent. */
    private static final float EMPTY_CHANCE = 0.10f;
    /** Chance that two neighbouring continents are joined. */
    private static final float MERGE_CHANCE = 0.05f;
    /** Mean continent radius, in spacings. */
    private static final float RADIUS = 0.33f;
    /** Width of the ocean band pushed down along unmerged borders, in spacings. */
    private static final float BORDER_BAND = 0.09f;
    private static final float CAP_LAND = 0.35f;
    private static final float CAP_SEA = 1.0f;
    private static final float DETAIL_AMP = 0.33f;
    private static final float WARP_AMP = 0.26f;
    /** Satellite islands per cell. */
    private static final int ISLANDS = 3;
    /** Field value the ocean band along a border pulls down to: open ocean, not the deepest. */
    private static final float BAND_FLOOR = -0.55f;

    private final long seed;
    private final FastNoiseLite warpX;
    private final FastNoiseLite warpY;
    private final FastNoiseLite detail;
    /** Shift of the field so that the world origin (the spawn search's centre) lies in a continent's heart. */
    private final float originX, originY;

    ContinentField(long worldSeed) {
        this.seed = worldSeed * 0x9E3779B97F4A7C15L + 0x5DEECE66DL;
        warpX = fbm((int) (worldSeed ^ 0x2545F491L), 1.2f / SPACING, 3);
        warpY = fbm((int) (worldSeed ^ 0x6C8E9CF5L), 1.2f / SPACING, 3);
        detail = fbm((int) (worldSeed ^ 0x1B873593L), 5f / SPACING, 6);
        // the nearest cell with a continent; then the point whose warped position is its site
        long gi = 0, gj = 0;
        for (int k = 0; k < 8 && empty(gi, gj); k++) gi++;
        float tx = siteX(gi, gj), ty = siteY(gi, gj);
        float px = tx, py = ty;
        for (int it = 0; it < 6; it++) {
            px = tx - WARP_AMP * SPACING * warpX.GetNoise(px, py);
            py = ty - WARP_AMP * SPACING * warpY.GetNoise(px, py);
        }
        originX = px;
        originY = py;
    }

    private static FastNoiseLite fbm(int seed, float frequency, int octaves) {
        FastNoiseLite n = new FastNoiseLite(seed);
        n.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
        n.SetFrequency(frequency);
        n.SetFractalType(FastNoiseLite.FractalType.FBm);
        n.SetFractalOctaves(octaves);
        n.SetFractalLacunarity(2.0f);
        n.SetFractalGain(0.5f);
        return n;
    }

    // ---- per-cell random values ----

    private long hash(long gi, long gj, long salt) {
        long h = seed ^ (gi * 0xD6E8FEB86659FD93L) ^ (gj * 0xA0761D6478BD642FL) ^ (salt * 0xE7037ED1A0B428DBL);
        h ^= h >>> 32; h *= 0xD6E8FEB86659FD93L;
        h ^= h >>> 32; h *= 0xD6E8FEB86659FD93L;
        h ^= h >>> 32;
        return h;
    }

    private float rand(long gi, long gj, long salt) {
        return (hash(gi, gj, salt) >>> 40) / (float) (1L << 24);
    }

    private float siteX(long gi, long gj) { return (gi + 0.5f + JITTER * (2 * rand(gi, gj, 1) - 1)) * SPACING; }

    private float siteY(long gi, long gj) { return (gj + 0.5f + JITTER * (2 * rand(gi, gj, 2) - 1)) * SPACING; }

    private boolean empty(long gi, long gj) { return rand(gi, gj, 3) < EMPTY_CHANCE; }

    /** Whether the continents of two different cells are joined (symmetric). */
    private boolean merged(long ai, long aj, long bi, long bj) {
        if (Math.abs(ai - bi) + Math.abs(aj - bj) != 1) return false;
        if (empty(ai, aj) || empty(bi, bj)) return false;
        boolean aFirst = ai < bi || (ai == bi && aj < bj);
        long pi = aFirst ? ai : bi, pj = aFirst ? aj : bj, qi = aFirst ? bi : ai, qj = aFirst ? bj : aj;
        return rand(pi * 31 + qi, pj * 37 + qj, 4) < MERGE_CHANCE;
    }

    /**
     * The land of one cell: 1 at a continent's centre, 0 on its rim, negative outside. A continent
     * is a main ellipse with two lobes (peninsulas, sub-continents) and a few satellite islands
     * off its coast; an empty cell holds only a few islands.
     */
    private float blob(long gi, long gj, float x, float y) {
        float cx = siteX(gi, gj), cy = siteY(gi, gj);
        float r = RADIUS * SPACING * (0.7f + 0.6f * rand(gi, gj, 5));
        float best = Float.NEGATIVE_INFINITY;
        boolean none = empty(gi, gj);
        if (!none) {
            float aspect = 1f + 1.2f * rand(gi, gj, 6);
            float angle = (float) Math.PI * rand(gi, gj, 7);
            best = ellipse(x - cx, y - cy, r, aspect, angle);
            for (int k = 0; k < 2; k++) {
                float dir = 6.2832f * rand(gi, gj, 10 + k);
                float off = r * (0.45f + 0.35f * rand(gi, gj, 12 + k));
                float lr = r * (0.35f + 0.30f * rand(gi, gj, 14 + k));
                best = Math.max(best, ellipse(x - cx - off * (float) Math.cos(dir), y - cy - off * (float) Math.sin(dir),
                        lr, 1f + 1.5f * rand(gi, gj, 16 + k), (float) Math.PI * rand(gi, gj, 18 + k)));
            }
        }
        for (int k = 0; k < ISLANDS; k++) {
            float dir = 6.2832f * rand(gi, gj, 20 + k);
            float off = none ? SPACING * 0.3f * rand(gi, gj, 30 + k) : r * (1.05f + 0.5f * rand(gi, gj, 30 + k));
            float ir = r * (0.05f + 0.15f * rand(gi, gj, 40 + k)) * (none ? 0.7f : 1f);
            best = Math.max(best, ellipse(x - cx - off * (float) Math.cos(dir), y - cy - off * (float) Math.sin(dir),
                    ir, 1f + 2f * rand(gi, gj, 50 + k), (float) Math.PI * rand(gi, gj, 60 + k)));
        }
        return best;
    }

    /** 1 at the centre of an ellipse of mean radius r, 0 on its rim; scaled by r, so smaller ones fall off faster. */
    private static float ellipse(float dx, float dy, float r, float aspect, float angle) {
        float ca = (float) Math.cos(angle), sa = (float) Math.sin(angle);
        float sq = (float) Math.sqrt(aspect);
        float u = (dx * ca + dy * sa) / sq;
        float v = (-dx * sa + dy * ca) * sq;
        return 1f - (float) Math.sqrt(u * u + v * v) / r;
    }

    /** Isthmus between two merged continents: 1 on the line between their sites, 0 at its random half-width. */
    private float bridge(long ai, long aj, long bi, long bj, float x, float y) {
        float ax = siteX(ai, aj), ay = siteY(ai, aj), bx = siteX(bi, bj), by = siteY(bi, bj);
        boolean aFirst = ai < bi || (ai == bi && aj < bj);
        float width = SPACING * (0.02f + 0.10f * (aFirst ? rand(ai * 31 + bi, aj * 37 + bj, 8) : rand(bi * 31 + ai, bj * 37 + aj, 8)));
        float ex = bx - ax, ey = by - ay;
        float t = Math.max(0f, Math.min(1f, ((x - ax) * ex + (y - ay) * ey) / (ex * ex + ey * ey)));
        float px = ax + t * ex - x, py = ay + t * ey - y;
        return 1f - (float) Math.sqrt(px * px + py * py) / width;
    }

    /** The field at a point (x = column, y = row, in coarse cells). */
    float get(float x, float y) {
        x += originX;
        y += originY;
        float wx = x + WARP_AMP * SPACING * warpX.GetNoise(x, y);
        float wy = y + WARP_AMP * SPACING * warpY.GetNoise(x, y);
        long ci = (long) Math.floor(wx / SPACING), cj = (long) Math.floor(wy / SPACING);

        // nearest site (owner cell) among the 5x5 around the point
        long oi = 0, oj = 0;
        float best = Float.MAX_VALUE;
        float[] sx = new float[25], sy = new float[25];
        for (int a = 0; a < 5; a++)
            for (int b = 0; b < 5; b++) {
                long gi = ci + a - 2, gj = cj + b - 2;
                float px = siteX(gi, gj), py = siteY(gi, gj);
                sx[a * 5 + b] = px; sy[a * 5 + b] = py;
                float d = (px - wx) * (px - wx) + (py - wy) * (py - wy);
                if (d < best) { best = d; oi = gi; oj = gj; }
            }
        float ox = siteX(oi, oj), oy = siteY(oi, oj);
        float dOwner = best;

        // land of the owner and of continents merged with it; distance to the nearest unmerged border
        float c = blob(oi, oj, wx, wy);
        float border = Float.MAX_VALUE;
        for (int a = 0; a < 5; a++)
            for (int b = 0; b < 5; b++) {
                long gi = ci + a - 2, gj = cj + b - 2;
                if (gi == oi && gj == oj) continue;
                float px = sx[a * 5 + b], py = sy[a * 5 + b];
                if (merged(oi, oj, gi, gj)) {
                    c = Math.max(c, blob(gi, gj, wx, wy));
                    continue;
                }
                float dOther = (px - wx) * (px - wx) + (py - wy) * (py - wy);
                float sep = (float) Math.sqrt((px - ox) * (px - ox) + (py - oy) * (py - oy));
                border = Math.min(border, (dOther - dOwner) / (2f * sep));
            }

        // isthmuses of merged pairs near the point; they cross any border band
        float bridge = Float.NEGATIVE_INFINITY;
        for (long gi = ci - 1; gi <= ci + 1; gi++)
            for (long gj = cj - 1; gj <= cj + 1; gj++) {
                if (merged(gi, gj, gi + 1, gj)) bridge = Math.max(bridge, bridge(gi, gj, gi + 1, gj, wx, wy));
                if (merged(gi, gj, gi, gj + 1)) bridge = Math.max(bridge, bridge(gi, gj, gi, gj + 1, wx, wy));
            }

        float d = DETAIL_AMP * detail.GetNoise(x, y);
        float value = shape(c) + d;
        float band = Math.max(0f, 1f - border / (BORDER_BAND * SPACING));
        band = band * (2f - band);
        value -= band * Math.max(0f, value - BAND_FLOOR);
        return Math.max(value, shape(bridge) + d);
    }

    /** Flattens a continent's interior (so the noise sets the inland relief) and the far ocean. */
    private static float shape(float c) {
        if (c == Float.NEGATIVE_INFINITY) return -CAP_SEA;
        return c > 0 ? CAP_LAND * (float) Math.tanh(c / CAP_LAND) : CAP_SEA * (float) Math.tanh(c / CAP_SEA);
    }
}

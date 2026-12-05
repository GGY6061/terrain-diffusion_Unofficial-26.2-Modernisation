package com.github.xandergos.terraindiffusionmc.pipeline;

import com.github.xandergos.terraindiffusionmc.world.AzonalBiomeToggles;
import com.github.xandergos.terraindiffusionmc.worldgen.TDBiome;

import static com.github.xandergos.terraindiffusionmc.worldgen.TDBiome.*;

/**
 * Assigns the Terrain Diffusion biome set from the diffusion model's climate
 * channels and the generated landform.
 *
 * <p>Inputs per pixel:
 * <ul>
 *   <li>elevation (m) and slope (m/m),</li>
 *   <li>climate: mean annual temperature (°C, already lapse-adjusted for altitude),
 *       temperature seasonality (std of monthly means x100), annual precipitation (mm)
 *       and precipitation seasonality (coefficient of variation, %),</li>
 *   <li>landform: topographic position at two scales (elevation minus the local
 *       mean, m), local relief (elevation std, m) and the fraction of sea within
 *       about a kilometre.</li>
 * </ul>
 *
 * <p>The decision order is: sea → perennial ice → coast → azonal landforms and
 * wetlands → tree line (tundra / alpine) → zonal vegetation by aridity and
 * temperature. Aridity uses the Köppen threshold {@code Pth = 20·T + 140}; the
 * Mediterranean (summer-dry) signature is inferred from high precipitation
 * seasonality with mild winters. Geological provinces (volcanic, sandstone,
 * limestone, granite, soft sediments) and floristic realms come from cellular
 * noise sized in real metres, so their extent does not depend on world scale.
 */
public final class BiomeClassifier {

    // ------------------------------------------------------------------
    // Tunable thresholds (metres, °C, mm, ratios)
    // ------------------------------------------------------------------
    static final float TREELINE_TMAX = 10.0f;     // warmest-month mean at the tree line
    static final float ECOTONE_TMAX = 12.5f;      // forest-tundra / subalpine band
    static final float ICE_TMAX = -0.5f;          // warmest month below this: perennial ice
    static final float DESERT_RATIO = 0.5f;       // P / Pth
    static final float STEPPE_RATIO = 1.0f;
    static final float SEMIHUMID_RATIO = 1.6f;
    static final float WETLAND_SCORE = 0.65f;
    static final float ALPINE_ELEV = 1400f;

    private static final FastNoiseLite TEMP_NOISE = fbm(12345, 3);
    private static final FastNoiseLite MOIST_NOISE = fbm(23456, 3);
    private static final FastNoiseLite PATCH_NOISE = fbm(34567, 2);
    private static final FastNoiseLite DETAIL_NOISE = fbm(45678, 2);
    private static final FastNoiseLite PROVINCE = cellular(56789);
    private static final FastNoiseLite PROVINCE_WARP = fbm(67890, 2);
    private static final FastNoiseLite REALM = cellular(78901);
    private static final FastNoiseLite VOLCANIC_DETAIL = fbm(89012, 3);
    private static final FastNoiseLite SEASON_NOISE = fbm(90123, 3);
    private static final FastNoiseLite CONTACT_WARP = fbm(11223, 3);
    private static final FastNoiseLite VARIANT_NOISE = fbm(24680, 3);

    private static FastNoiseLite fbm(int seed, int octaves) {
        FastNoiseLite n = new FastNoiseLite(seed);
        n.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        n.SetFrequency(1f);
        n.SetFractalType(FastNoiseLite.FractalType.FBm);
        n.SetFractalOctaves(octaves);
        n.SetFractalLacunarity(2f);
        n.SetFractalGain(0.5f);
        return n;
    }

    private static FastNoiseLite cellular(int seed) {
        FastNoiseLite n = new FastNoiseLite(seed);
        n.SetNoiseType(FastNoiseLite.NoiseType.Cellular);
        n.SetFrequency(1f);
        n.SetCellularDistanceFunction(FastNoiseLite.CellularDistanceFunction.EuclideanSq);
        n.SetCellularReturnType(FastNoiseLite.CellularReturnType.CellValue);
        n.SetCellularJitter(0.9f);
        return n;
    }

    /** Geological province of a location. */
    /** Geological provinces (~22 km cells); also drive the strata and ores ({@code worldgen/Geology}). */
    public enum Province { ORDINARY, VOLCANIC, SANDSTONE, LIMESTONE, GRANITE, SOFT_SEDIMENT }

    /** Floristic realm used to pick the regional flavour of Mediterranean scrub and temperate rainforest. */
    enum Realm { HOLARCTIC, CAPE, AUSTRALASIAN }

    /**
     * Classify biomes for a grid of pixels.
     *
     * @param elev       elevation in metres, (H, W) row-major
     * @param climate    climate (>=4, H, W): temp °C, temp std x100, precip mm, precip CV %; may be null
     * @param terrain    landform (4, H, W): TPI small, TPI large, relief, sea fraction; may be null
     * @param i0         world row (block Z) of the first pixel
     * @param j0         world column (block X) of the first pixel
     * @param elevPadded elevation with 1-pixel padding, (H+2, W+2) row-major
     * @param pixelSizeM size of one pixel in metres
     */
    public static short[] classify(float[] elev, float[] climate, float[] terrain, int i0, int j0,
                                   float[] elevPadded, int H, int W, float pixelSizeM) {
        return classify(elev, climate, terrain, i0, j0, elevPadded, H, W, pixelSizeM, null);
    }

    /**
     * Classify biomes for a grid of pixels, with the rivers and closed basins around them.
     *
     * @param water surface water near each pixel (see {@link WaterContext}); may be null
     */
    public static short[] classify(float[] elev, float[] climate, float[] terrain, int i0, int j0,
                                   float[] elevPadded, int H, int W, float pixelSizeM, WaterContext water) {
        int n = H * W;
        short[] out = new short[n];
        if (climate == null || climate.length < 4 * n) {
            java.util.Arrays.fill(out, TEMPERATE_DECIDUOUS_FOREST.id());
            return out;
        }
        float[] slope = computeSlopeRatio(elevPadded, H, W, pixelSizeM);
        Pixel p = new Pixel();
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                int idx = r * W + c;
                double mx = (double) (j0 + c) * pixelSizeM;   // world position in metres
                double mz = (double) (i0 + r) * pixelSizeM;
                p.set(elev[idx], slope[idx], climate, terrain, idx, n, mx, mz, pixelSizeM);
                p.water(water, idx);
                out[idx] = classifyPixel(p).id();
            }
        }
        return despeckle(out, H, W);
    }

    /**
     * Absorbs isolated specks (a pixel sharing its biome with at most 4 of its 5x5 neighbourhood)
     * into the dominant surrounding biome. Biomes are sampled once per 4x4 blocks in game, so a
     * one-block speck would otherwise become a stray biome cell. Narrow strips (beaches, riparian
     * corridors two or more pixels wide) keep enough neighbours to survive.
     */
    static short[] despeckle(short[] ids, int H, int W) {
        if (H < 5 || W < 5) return ids;
        short[] out = ids.clone();
        int[] count = new int[TDBiome.count() + 2];
        short[] touched = new short[25];
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                int nt = 0;
                for (int dr = -2; dr <= 2; dr++) {
                    int rr = Math.max(0, Math.min(H - 1, r + dr));
                    for (int dc = -2; dc <= 2; dc++) {
                        int cc = Math.max(0, Math.min(W - 1, c + dc));
                        short id = ids[rr * W + cc];
                        if (count[id]++ == 0) touched[nt++] = id;
                    }
                }
                short own = ids[r * W + c];
                if (count[own] <= 4) {
                    short best = own;
                    int bestCount = 0;
                    for (int k = 0; k < nt; k++) {
                        if (count[touched[k]] > bestCount) { bestCount = count[touched[k]]; best = touched[k]; }
                    }
                    if (bestCount >= 10) out[r * W + c] = best;
                }
                for (int k = 0; k < nt; k++) count[touched[k]] = 0;
            }
        }
        return out;
    }

    /** Backwards-compatible entry without landform input. */
    public static short[] classify(float[] elev, float[] climate, int i0, int j0,
                                   float[] elevPadded, int H, int W, float pixelSizeM) {
        return classify(elev, climate, null, i0, j0, elevPadded, H, W, pixelSizeM);
    }

    // ------------------------------------------------------------------
    // Per-pixel state
    // ------------------------------------------------------------------

    static final class Pixel {
        float elev, slope, t, tStd, tMax, tMin, p, pCv, pth, dry;
        float tpiS, tpiL, relief, sea;
        float patch, detail;
        double mx, mz;
        float pixelSizeM;
        Province province;
        Realm realm;
        float volcanic;
        /** Nearness to a river (1 in the channel, 0 beyond the strip it waters). */
        float river;
        /** How far (0..1) the pixel lies inside closed basins, and their floor (m). */
        float basin, basinFloor;

        void water(WaterContext w, int idx) {
            river = w != null && w.riverside() != null ? w.riverside()[idx] : 0f;
            basin = w != null && w.basin() != null ? w.basin()[idx] : 0f;
            basinFloor = basin > 0f ? w.basinFloor()[idx] : 0f;
        }

        void set(float elev, float slope, float[] climate, float[] terrain, int idx, int n,
                 double mx, double mz, float pixelSizeM) {
            this.elev = elev;
            this.slope = slope;
            this.mx = mx;
            this.mz = mz;
            this.pixelSizeM = pixelSizeM;
            // climate, gently perturbed so zone borders are irregular rather than iso-lines
            float tNoise = TEMP_NOISE.GetNoise((float) (mx / 9000.0), (float) (mz / 9000.0));
            float mNoise = MOIST_NOISE.GetNoise((float) (mx / 7000.0), (float) (mz / 7000.0));
            this.t = climate[idx] + 0.8f * tNoise;
            this.p = Math.max(0f, climate[2 * n + idx]) * (1f + 0.12f * mNoise);
            // The seasonality channels are very smooth (bilinear from ~8 km cells), so a threshold on
            // them would draw long straight borders along the interpolation creases: roughen them.
            float sNoise = SEASON_NOISE.GetNoise((float) (mx / 1800.0), (float) (mz / 1800.0));
            this.pCv = climate[3 * n + idx] + 4f * sNoise;
            this.pth = 20f * Math.max(t, 0f) + 140f;
            this.dry = p / pth;
            this.tStd = correctedSeasonality(Math.max(0f, climate[n + idx] / 100f), t, dry) - 0.3f * sNoise;
            float amp = 1.414f * tStd;
            this.tMax = t + amp;
            this.tMin = t - amp;
            if (terrain != null && terrain.length >= 4 * n) {
                this.tpiS = terrain[idx];
                this.tpiL = terrain[n + idx];
                this.relief = terrain[2 * n + idx];
                this.sea = terrain[3 * n + idx];
            } else {
                this.tpiS = 0f; this.tpiL = 0f; this.relief = 0f; this.sea = elev < 0f ? 1f : 0f;
            }
            this.patch = PATCH_NOISE.GetNoise((float) (mx / 2500.0), (float) (mz / 2500.0));
            this.detail = DETAIL_NOISE.GetNoise((float) (mx / 700.0), (float) (mz / 700.0));
            this.province = province(mx, mz);
            this.realm = realm(mx, mz);
            this.volcanic = volcanicIntensity(mx, mz);
        }

        /**
         * Mediterranean climate signature: mild, frost-free winters, moderate seasonality and
         * strongly seasonal rain of moderate total. (The model gives no rain timing, so
         * monsoon climates are kept out by the frost-free/moderate-total limits only.)
         */
        boolean mediterranean() {
            return t >= 11f && t <= 21f && tMin > 1f && tStd >= 2.5f && tStd <= 7f
                    && pCv >= 65f && p > 250f && p < 1100f;
        }

        boolean tropical() {
            return t >= 19f && tMin >= 14f;
        }

        boolean montane() {
            return elev > ALPINE_ELEV || (elev > 800f && relief > 160f);
        }

        boolean coastalAir() {
            return sea > 0.002f;
        }
    }

    /**
     * The model's temperature seasonality (SD of monthly means) sits near 6 °C across all hot
     * climates, wet or dry, where real values run from ~0.5 °C in the wet tropics to 5-7 °C in
     * hot deserts. Remove that warm-climate bias (none at or below 2 °C, up to 4.5 °C in hot
     * humid climates, less where it is arid) so tropical, oceanic and Mediterranean climates
     * are recognised. Calibrated against the model's land distribution.
     */
    static float correctedSeasonality(float sdRaw, float t, float dry) {
        float bias = Math.min(4.5f, Math.max(0f, 0.25f * (t - 2f)));
        if (dry < 0.5f) bias *= 0.3f;
        else if (dry < 1.0f) bias *= 0.7f;
        return Math.max(0.4f, sdRaw - bias);
    }

    /** Province at world position (metres). Pure function of position. */
    public static Province province(double mx, double mz) {
        float wx = (float) (mx / 1000.0), wz = (float) (mz / 1000.0);
        // Voronoi cells give straight contacts: warp them at regional (18 km) and outcrop (1.5 km)
        // scale, independently in x and z, so geological borders wander like real ones.
        float ux = wx + 6f * PROVINCE_WARP.GetNoise(wx / 18f, wz / 18f)
                + 0.6f * CONTACT_WARP.GetNoise(wx / 1.5f, wz / 1.5f);
        float uz = wz + 6f * PROVINCE_WARP.GetNoise(wx / 18f + 71.3f, wz / 18f - 37.9f)
                + 0.6f * CONTACT_WARP.GetNoise(wx / 1.5f - 53.1f, wz / 1.5f + 91.7f);
        float v = PROVINCE.GetNoise(ux / 22f, uz / 22f);   // ~22 km cells
        if (v < -0.90f) return Province.VOLCANIC;
        if (v < -0.62f) return Province.SANDSTONE;
        if (v < -0.36f) return Province.LIMESTONE;
        if (v < -0.12f) return Province.GRANITE;
        if (v < 0.06f) return Province.SOFT_SEDIMENT;
        return Province.ORDINARY;
    }

    /** Volcanic activity (-1..1) at world position (metres); geothermal above ~0.55. */
    public static float volcanicIntensity(double mx, double mz) {
        return VOLCANIC_DETAIL.GetNoise((float) (mx / 3000.0), (float) (mz / 3000.0));
    }

    static Realm realm(double mx, double mz) {
        float v = REALM.GetNoise((float) (mx / 600000.0), (float) (mz / 600000.0));   // ~600 km cells
        if (v < -0.4f) return Realm.CAPE;
        if (v < 0.1f) return Realm.AUSTRALASIAN;
        return Realm.HOLARCTIC;
    }

    // ------------------------------------------------------------------
    // Decision tree
    // ------------------------------------------------------------------

    static TDBiome classifyPixel(Pixel x) {
        TDBiome b = baseBiome(x);
        return variant(b, x);
    }

    static TDBiome baseBiome(Pixel x) {
        if (x.elev < 0f) return sea(x);

        // perennial ice
        if (x.tMax < ICE_TMAX) {
            if (x.slope > 0.6f || (x.tpiS > 60f && x.slope > 0.3f)) return NUNATAKS;
            if (x.montane() && x.t > -14f) return ALPINE_GLACIER;
            return ICE_SHEET;
        }

        TDBiome coast = coast(x);
        if (coast != null) return coast;

        TDBiome azonal = azonal(x);
        if (azonal != null) return azonal;

        // tree line
        if (x.tMax < TREELINE_TMAX) return treeless(x);
        if (x.tMax < ECOTONE_TMAX) {
            if (x.montane()) {
                if (x.slope > 0.75f) return ALPINE_SCREE;
                if (x.dry < 0.8f) return ALPINE_STEPPE;
                return x.patch + 0.25f * x.detail > 0.1f ? SUBALPINE_MEADOW : SUBALPINE_FOREST;
            }
            if (x.dry < 0.6f) return COLD_STEPPE;
            return FOREST_TUNDRA;
        }
        // open lichen woodland between the forest-tundra and the closed continental taiga
        if (x.tMax < 14.2f + 0.6f * x.patch && !x.montane() && x.tStd > 7f && x.dry >= 0.8f && x.dry < 3.0f)
            return LICHEN_WOODLAND;
        return zonal(x);
    }

    // ------------------------------------------------------------------
    // Regional variants
    // ------------------------------------------------------------------

    /** The variant of each original biome (indexed by ordinal), or null. */
    private static final TDBiome[] VARIANT_OF = new TDBiome[TDBiome.values().length];

    static {
        for (TDBiome t : TDBiome.values()) if (t.isVariant()) VARIANT_OF[t.base().ordinal()] = t;
    }

    /**
     * Noise level a variant must clear before its landform/substrate bias: with no bias a
     * variant covers about a third of its parent. Calibrated on the noise distribution.
     */
    static final float VARIANT_THRESHOLD = 0.176f;

    private static float r(float v, float lo, float hi) {
        return Math.max(0f, Math.min(1f, (v - lo) / (hi - lo)));
    }

    private static float inv(float v, float lo, float hi) {
        return 1f - r(v, lo, hi);
    }

    private static boolean prov(Pixel x, Province a) {
        return x.province == a;
    }

    private static boolean prov(Pixel x, Province a, Province b) {
        return x.province == a || x.province == b;
    }

    /** Variant patch noise, decorrelated per parent so neighbouring biomes' variants don't line up. */
    static float variantNoise(Pixel x, TDBiome parent) {
        int o = parent.ordinal();
        return VARIANT_NOISE.GetNoise((float) (x.mx / 3000.0 + 31.7 * o), (float) (x.mz / 3000.0 - 17.3 * o));
    }

    /**
     * Replaces a biome by its regional variant where the variant's patch noise, raised or lowered
     * by the landform, substrate or climate it favours, clears {@link #VARIANT_THRESHOLD}.
     */
    static TDBiome variant(TDBiome b, Pixel x) {
        TDBiome v = VARIANT_OF[b.ordinal()];
        if (v == null) return b;
        float bias = variantBias(b, x);
        if (bias == Float.NEGATIVE_INFINITY) return b;
        return variantNoise(x, b) + bias > VARIANT_THRESHOLD ? v : b;
    }

    /** How strongly the place favours the variant (0 = neutral); -infinity where it cannot occur. */
    static float variantBias(TDBiome b, Pixel x) {
        final float NO = Float.NEGATIVE_INFINITY;
        return switch (b) {
            // Mediterranean & shrublands
            case DESERT_CHAPARRAL -> 0.3f * r(x.elev, 700, 1500) - 0.15f;                  // Joshua trees: high desert
            case COASTAL_SAGE_SCRUB -> 0.3f * r(x.t, 14, 19) - 0.15f;                       // succulent scrub: warmest coast
            case CHAMISE_CHAPARRAL -> 0.25f * inv(x.slope, 0.08f, 0.3f) - 0.1f + 0.1f * r(x.dry, 0.9f, 1.4f); // oak woodland: valleys, foothills
            case MARITIME_CHAPARRAL -> 0.1f * r(x.dry, 1f, 1.5f);                          // closed-cone pines: foggier
            case MONTANE_CHAPARRAL -> 0.35f * r(x.elev, 1800, 2800) - 0.2f + (prov(x, Province.LIMESTONE) ? 0.15f : 0f); // bristlecones: high, on dolomite
            case FYNBOS -> (prov(x, Province.SOFT_SEDIMENT, Province.ORDINARY) ? 0.15f : -0.15f) + 0.15f * inv(x.dry, 0.8f, 1.4f); // renosterveld: shale, drier
            case MALLEE -> (prov(x, Province.SANDSTONE, Province.GRANITE) ? 0.2f : -0.05f) + 0.1f * r(x.dry, 0.7f, 1.2f); // kwongan: sandplains
            // temperate rainforests
            case PERHUMID_RAINFOREST -> 0.3f * r(-x.tpiL, 0, 12) - 0.1f * r(x.slope, 0.1f, 0.3f); // maple flats: valley floors
            case REDWOOD_RAINFOREST -> 0.25f * r(-x.tpiL, 0, 20) - 0.1f * r(x.slope, 0.15f, 0.4f) - 0.05f;  // old growth: alluvial flats
            case BOREAL_RAINFOREST -> 0.35f * r(x.elev, 400, 1100) - 0.2f + 0.1f * r(x.tpiS, 0, 6);         // hemlock parkland: high ground
            case VALDIVIAN_RAINFOREST -> 0.25f * r(x.t, 11, 15) - 0.1f + 0.1f * r(x.tpiS, 0, 6);            // kauri: warmer ridges
            case CLOUD_FOREST -> 0.3f * r(x.tpiS, 0, 8) + 0.2f * r(x.elev, 2200, 3200) - 0.2f;              // elfin forest: exposed crests
            // steppes
            case COLD_STEPPE -> 0.3f * r(-x.tpiL, 0, 15) * inv(x.slope, 0.03f, 0.08f) - 0.1f + 0.1f * inv(x.dry, 0.6f, 0.9f); // saline: basin floors
            case SHORTGRASS_PRAIRIE -> prov(x, Province.SANDSTONE, Province.SOFT_SEDIMENT) ? 0.2f : -0.1f;  // sandhills: on sand
            case WARM_STEPPE -> 0.2f * inv(x.dry, 0.6f, 0.9f) - 0.1f + (x.realm == Realm.CAPE ? 0.15f : 0f); // succulent karoo
            case ALPINE_STEPPE -> 0.25f * r(x.dry, 0.5f, 0.9f) - 0.1f - 0.15f * r(x.slope, 0.1f, 0.3f);     // kobresia: moister, gentle
            case SHRUB_STEPPE -> (prov(x, Province.VOLCANIC) ? 0.3f : 0f) + 0.1f * r(x.tpiS, 0, 5) - 0.05f; // scabland: basalt
            // deserts
            case HOT_DESERT -> 0.25f * r(x.relief, 30, 150) + 0.1f * r(x.elev, 300, 1200) - 0.15f;          // hamada: plateaus
            case COLD_DESERT -> 0.3f * r(-x.tpiL, 0, 12) * inv(x.slope, 0.02f, 0.06f) - 0.1f;               // takyr: clay pans
            case COASTAL_DESERT -> 0.35f * r(x.elev, 150, 600) - 0.15f * r(x.elev, 1000, 1500) - 0.15f;     // lomas: fog belt
            case POLAR_DESERT -> 0.25f * inv(x.slope, 0.02f, 0.08f) - 0.1f;                                  // patterned ground: flats
            case PUNA_DESERT -> 0.35f * r(-x.tpiL, 0, 15) * inv(x.slope, 0.02f, 0.07f) - 0.15f + 0.1f * r(x.dry, 0.4f, 0.8f); // bofedal: wet hollows
            // forests
            case TROPICAL_RAINFOREST -> prov(x, Province.SANDSTONE) ? 0.15f : -0.15f;                         // kerangas: white sands
            case MONSOON_FOREST -> 0.15f * r(x.slope, 0.05f, 0.25f) - 0.05f;                                  // bamboo: slopes
            case TEMPERATE_DECIDUOUS_FOREST -> 0.15f * r(x.dry, 1.6f, 3f) + 0.1f * r(x.elev, 300, 900) - 0.1f; // beech: wetter uplands
            case BOREAL_FOREST -> 0.15f * inv(x.dry, 1f, 2.5f) - 0.12f;                                       // burned: drier taiga
            case SUBTROPICAL_EVERGREEN_FOREST -> 0.25f * inv(x.slope, 0.03f, 0.12f)
                    + (prov(x, Province.SANDSTONE, Province.SOFT_SEDIMENT) ? 0.1f : -0.05f) - 0.1f + 0.1f * inv(x.elev, 100, 400); // longleaf: sandy lowlands
            // plains
            case TALLGRASS_PRAIRIE -> 0.3f * r(x.relief, 20, 80) + (prov(x, Province.LIMESTONE) ? 0.15f : 0f) - 0.15f; // flint hills
            case WET_MEADOW, FLOODED_SAVANNA, FRESHWATER_MARSH, FEN, SLOT_CANYONS, HEMIBOREAL_FOREST -> 0f;
            case HEATHLAND -> (prov(x, Province.SANDSTONE, Province.SOFT_SEDIMENT) ? 0.2f : -0.05f) + 0.1f * inv(x.dry, 1.8f, 3f); // sand heath
            case FLOODED_GRASSLAND -> 0.2f * r(x.tpiS, -1, 4) + 0.15f * r(x.t, 15, 20) - 0.15f;              // palmares: rises, warm
            case SUBALPINE_MEADOW -> 0.45f * r(x.slope, 0.25f, 0.6f) - 0.25f;                                 // avalanche tracks: steep
            // tundras
            case HIGH_ARCTIC_TUNDRA -> 0.3f * r(-x.tpiL, 0, 10) * inv(x.slope, 0.02f, 0.06f) - 0.1f;        // wet sedge: lowlands
            case SHRUB_TUNDRA -> 0.15f * inv(x.slope, 0.03f, 0.1f) - 0.05f;                                   // tussock: gentle
            case ALPINE_TUNDRA -> 0.3f * r(x.tpiS, 0, 8) + 0.15f * inv(x.tMax, 4, 9) - 0.15f;                // fellfield: ridges, cold
            case FOREST_TUNDRA -> 0.3f * inv(x.slope, 0.02f, 0.06f) * r(-x.tpiL, -5, 10) - 0.12f;            // palsa: flat peatlands
            // savannas
            case OPEN_SAVANNA -> 0.2f * inv(x.dry, 1f, 1.4f) + 0.1f * r(x.t, 22, 27) - 0.12f;               // baobabs: dry, hot
            case WOODED_SAVANNA -> 0.2f * r(x.t, 21, 26) + 0.15f * inv(x.elev, 400, 1000) - 0.15f;           // mopane: hot lowlands
            case THORN_SAVANNA -> 0.1f * r(x.t, 20, 26) - 0.05f;                                              // spiny thicket
            case MONTANE_SAVANNA -> 0.4f * r(x.elev, 2600, 3600) - 0.25f;                                     // afroalpine: highest
            // wetlands
            case MANGROVE_FOREST -> 0.25f * inv(x.sea, 0.02f, 0.2f) - 0.1f;                                   // nipa: estuaries
            case PEAT_BOG -> 0.2f * r(x.tStd, 6, 12) - 0.1f;                                                  // aapa mires: continental
            case DEEPWATER_SWAMP -> x.tropical() ? NO : 0.25f * r(x.tpiS, -2, 3) - 0.1f;                     // bottomland: low rises
            // polar
            case ICE_SHEET -> 0.15f * r(x.slope, 0.02f, 0.1f) - 0.1f;                                         // blue ice: wind-scoured slopes
            case ICE_SHELF -> 0.3f * r(x.t, -18, -8) - 0.15f;                                                 // melt ponds: mildest shelves
            case PACK_ICE -> 0.3f * inv(x.t, -14, -6) - 0.15f;                                                // multiyear ice: coldest
            case NUNATAKS -> 0.25f * inv(x.slope, 0.4f, 0.9f) - 0.1f;                                         // dry valleys: floors
            // azonal
            case GEOTHERMAL_FIELDS -> -0.05f;
            case BASALT_PLAINS -> 0.3f * r(x.dry, 1.2f, 2.5f) - 0.15f;                                        // mossy lava: wet climates
            case LAVA_TUBES -> 0.25f * r(x.dry, 1f, 2f) - 0.15f;                                              // kipuka: wet climates
            case RIPARIAN_FOREST -> x.t > 17f && x.dry < 0.8f ? 0.15f : NO;                                  // palm oasis: hot deserts only
            case ALLUVIAL_FAN -> x.t > 14f ? 0.1f : NO;                                                       // cactus bajada: warm deserts
            case BADLANDS -> 0.15f * inv(x.slope, 0.15f, 0.5f) - 0.05f;                                       // painted hills: rounded
            case KARST_STONE_FOREST -> 0.3f * inv(x.slope, 0.03f, 0.12f) - 0.1f;                              // pavement: flat
            case SALT_FLATS -> 0.3f * r(x.tpiL, -14, -6) - 0.15f;                                             // gypsum dunes: basin margins
            case INSELBERGS -> prov(x, Province.GRANITE) ? 0.15f : -0.05f;                                    // balancing rocks
            // transitional
            case CORAL_REEF -> 0.2f * r(x.elev, -40, -10) - 0.1f;                                             // lagoon: shallow
            case TROPICAL_SEA -> x.elev > -45f ? 0.25f * r(x.elev, -40, -10) : NO;                            // seagrass: shallows
            case TEMPERATE_SEA -> x.elev > -60f ? 0.2f * r(x.elev, -50, -15) - 0.05f : NO;                    // kelp: rocky shallows
            case COLD_SEA -> 0.35f * inv(x.t, 4, 9) - 0.2f;                                                   // icebergs: coldest
            case POLAR_SEA -> 0.15f * r(x.elev, -200, -20) - 0.1f;                                            // polynya: shelf waters
            case SANDY_BEACH -> 0.15f * inv(x.slope, 0.02f, 0.08f) - 0.05f;                                   // dunes: flat coasts
            case SHINGLE_BEACH -> prov(x, Province.VOLCANIC) || x.volcanic > 0.3f ? 0.5f : -0.25f;            // black sand: volcanic
            case SEA_CLIFFS -> prov(x, Province.LIMESTONE) ? 0.4f : -0.15f;                                   // chalk
            case ALPINE_SCREE -> 0.25f * inv(x.slope, 0.5f, 0.9f) + 0.1f * inv(x.t, -6, 2) - 0.12f;          // rock glacier: cold cirques
            case ALPINE_GLACIER -> 0.3f * r(-x.tpiL, 0, 40) + 0.1f * r(x.t, -8, -2) - 0.15f;                 // debris cover: valley tongues
            case SUBALPINE_FOREST -> 0.2f * r(x.tStd, 5, 9) + 0.1f * inv(x.dry, 1.2f, 2.5f) - 0.12f;         // larch-arolla: continental
            case MONTANE_CONIFER_FOREST -> 0.15f * r(x.dry, 1f, 2f) + 0.1f * r(-x.tpiS, -2, 6) - 0.2f;       // sequoias: moist draws
            case MEDITERRANEAN_WOODLAND -> 0.25f * inv(x.slope, 0.05f, 0.18f) - 0.1f;                         // dehesa: rolling plains
            case PINYON_JUNIPER_WOODLAND -> 0.2f * r(x.elev, 1800, 2500) + 0.1f * r(x.dry, 0.8f, 1f) - 0.15f; // gambel oak: higher
            case MIXED_GRASS_PRAIRIE -> 0.25f * inv(x.relief, 10, 40) - 0.1f;                                 // potholes: flat glacial plain
            case SALT_MARSH -> 0.2f * inv(x.elev, 2, 10) - 0.05f;                                             // mudflats: lowest
            case OAK_SAVANNA -> prov(x, Province.SANDSTONE, Province.GRANITE) ? 0.2f : -0.08f;                // barrens: sandy
            case ASPEN_PARKLAND -> 0.25f * r(x.dry, 1.2f, 1.7f) - 0.12f;                                      // aspen groves: moister
            case LICHEN_WOODLAND -> 0.3f * inv(x.slope, 0.02f, 0.07f) * r(-x.tpiL, -5, 10) - 0.12f;          // muskeg: flat hollows
            case EUCALYPT_FOREST -> 0.3f * inv(x.dry, 1.3f, 2f) - 0.12f;                                      // grassy woodland: drier
            default -> NO;
        };
    }

    static TDBiome sea(Pixel x) {
        if (x.t < -12f && x.elev > -700f) return ICE_SHELF;
        if (x.t < -4f) return PACK_ICE;
        if (x.t < 3f) return POLAR_SEA;
        if (x.t < 11f) return COLD_SEA;
        if (x.t < 20f) return TEMPERATE_SEA;
        if (x.elev > -70f && x.t >= 22f && x.patch + 0.4f * x.detail > -0.05f) return CORAL_REEF;
        return TROPICAL_SEA;
    }

    static TDBiome coast(Pixel x) {
        if (!x.coastalAir()) return null;
        float beachElev = Math.max(4f, Math.min(24f, 0.7f * x.pixelSizeM));
        if (x.slope > 0.4f && x.elev < 160f && x.sea > 0.03f) return SEA_CLIFFS;
        if (x.elev < beachElev * 1.6f && x.slope < 0.05f) {
            // sheltered tidal flats: mangroves (frost-free) and salt marsh
            boolean sheltered = x.detail + 0.6f * x.patch > 0.05f;
            if (x.tMin > 13f && x.t >= 20f && x.p > 700f && sheltered) return MANGROVE_FOREST;
            if (x.t >= 3f && x.t < 21f && x.dry > 0.7f && sheltered && x.slope < 0.025f) return SALT_MARSH;
        }
        if (x.elev < beachElev && x.slope < 0.12f) {
            if (x.t < -6f) return null;    // frozen coasts take the land biome
            boolean shingle = x.t < 8f || x.province == Province.GRANITE || (x.relief > 80f && x.detail > 0.25f);
            return shingle ? SHINGLE_BEACH : SANDY_BEACH;
        }
        return null;
    }

    /** Whether a toggleable azonal biome is switched on for this world. */
    private static boolean on(TDBiome b) {
        return AzonalBiomeToggles.enabled(b);
    }

    static TDBiome azonal(Pixel x) {
        boolean flat = x.slope < 0.03f;
        // flat over ~1 km, not just at this pixel: wetlands follow valley floors and basins
        boolean lowland = x.relief < 20f && x.slope < 0.06f && x.tpiL < 3f;
        boolean veryFlat = x.slope < 0.012f;

        // ---- volcanic provinces ----
        if (x.province == Province.VOLCANIC && x.tMax > 6f) {
            if (x.volcanic > 0.55f && x.slope < 0.25f && on(GEOTHERMAL_FIELDS)) return GEOTHERMAL_FIELDS;
            if (x.slope < 0.12f && x.volcanic > 0.15f && x.volcanic <= 0.55f && x.dry < 3.5f && on(LAVA_TUBES)) return LAVA_TUBES;
            if (x.slope < 0.3f && x.dry < 3.0f && on(BASALT_PLAINS)) return BASALT_PLAINS;
        }

        // ---- arid landforms ----
        // the floor of a closed basin in dry country: what the rivers bring in dries out to salt
        if (x.basin > 0.5f + 0.2f * x.detail && x.dry < 0.6f && x.slope < 0.02f && x.elev < x.basinFloor + 40f
                && x.tMax > 5f && on(SALT_FLATS)) return SALT_FLATS;
        // gallery forest along rivers through country too dry for forest of its own
        if (x.river + 0.25f * x.detail > 0.3f && x.dry < 1.3f && x.t > 2f && x.slope < 0.15f
                && x.tMax >= TREELINE_TMAX && on(RIPARIAN_FOREST)) return RIPARIAN_FOREST;
        if (x.dry < 0.45f && veryFlat && x.tpiL < -6f && x.tMax > 8f && on(SALT_FLATS)) return SALT_FLATS;
        if (x.dry < 0.6f && x.slope >= 0.02f && x.slope < 0.12f && x.relief > 110f && x.tpiL > -60f && x.tpiL < 15f
                && x.tMax > 12f && on(ALLUVIAL_FAN)) return ALLUVIAL_FAN;

        // ---- sandstone and soft-sediment country ----
        if (x.province == Province.SANDSTONE && x.dry < 0.85f && x.t > 4f && x.elev > 600f && x.slope < 0.3f
                && x.patch + 0.3f * x.detail > -0.1f && on(SLOT_CANYONS)) return SLOT_CANYONS;
        // badlands: dissected soft rock in dry country - gullied hills, not whole mountain ranges
        if ((x.province == Province.SOFT_SEDIMENT || x.province == Province.SANDSTONE)
                && x.dry < 0.7f && x.t > 6f && x.slope > 0.12f && x.slope < 0.9f
                && x.elev < 2200f && x.relief > 25f && x.relief < 260f
                && x.patch + 0.4f * x.detail > 0f && on(BADLANDS)) return BADLANDS;

        // ---- inselbergs: isolated steep domes rising from plains ----
        if (x.tpiL > 70f && x.slope > 0.22f && x.t > 11f && x.dry < 1.8f && x.relief < 260f
                && (x.province == Province.GRANITE || x.province == Province.SANDSTONE || x.detail > 0.35f))
            if (on(INSELBERGS)) return INSELBERGS;

        // ---- limestone karst: stone forests and towers on plateaus and lowlands, not whole ranges ----
        if (x.province == Province.LIMESTONE && x.dry > 1.1f && x.t > 9f && x.tMax > 16f
                && x.elev < 2400f && x.relief < 220f
                && (x.tpiS > 4f || x.slope > 0.06f) && on(KARST_STONE_FOREST)) return KARST_STONE_FOREST;

        // ---- wetlands in flat depressions and valley floors (never on gentle hillsides) ----
        if (lowland && x.tMax >= TREELINE_TMAX) {
            // wetness saturates: beyond ~2.2x the dry threshold, topography decides what floods
            float wet = (Math.min(x.dry, 2.2f) - 1.2f) * 0.6f - 0.025f * x.tpiL - 0.02f * x.tpiS + 0.35f * x.patch
                    + (x.coastalAir() ? 0.25f : 0f) - 0.02f * x.relief;
            if (wet > WETLAND_SCORE) return wetland(x, wet);
        }

        // ---- riparian gallery forest in dry-land valley bottoms ----
        if (x.dry >= 0.3f && x.dry < 1.1f && x.t > 4f && x.tpiL < -25f && x.tpiS < -4f && x.slope < 0.08f
                && x.relief > 35f && on(RIPARIAN_FOREST)) return RIPARIAN_FOREST;
        return null;
    }

    static TDBiome wetland(Pixel x, float wet) {
        boolean seasonal = x.pCv > 60f;
        if (x.t < 4f || x.tMax < 15f) {
            return x.province == Province.LIMESTONE || x.detail > 0.35f ? FEN : PEAT_BOG;
        }
        if (x.t < 12f) {
            if (x.province == Province.LIMESTONE || x.detail > 0.3f) return FEN;
            if (wet < WETLAND_SCORE + 0.3f) return WET_MEADOW;
            return x.dry > 2.2f && x.tStd < 6f ? PEAT_BOG : FRESHWATER_MARSH;
        }
        if (x.tropical()) {
            if (seasonal) return x.t > 22f ? FLOODED_SAVANNA : FLOODED_GRASSLAND;
            return DEEPWATER_SWAMP;
        }
        if (x.t >= 15f && x.p > 1100f && wet > WETLAND_SCORE + 0.25f) return DEEPWATER_SWAMP;
        if (x.dry < 1.8f) return FLOODED_GRASSLAND;
        if (wet < WETLAND_SCORE + 0.2f) return WET_MEADOW;
        return FRESHWATER_MARSH;
    }

    static TDBiome treeless(Pixel x) {
        boolean alpine = x.montane() || x.tStd < 4f;
        if (alpine) {
            if (x.slope > 0.7f) return ALPINE_SCREE;
            if (x.elev > 3000f && x.t > 0f && x.t + 0.0062f * x.elev > 22f) {   // tropical high Andes / Altiplano
                if (x.dry < 0.9f) return PUNA_DESERT;
                return ALPINE_TUNDRA;
            }
            if (x.dry < 0.75f) return x.dry < 0.35f && x.elev > 3000f ? PUNA_DESERT : ALPINE_STEPPE;
            if (x.tMax < 3f) return x.slope > 0.35f ? ALPINE_SCREE : ALPINE_TUNDRA;
            return ALPINE_TUNDRA;
        }
        if (x.p < 250f && x.tMax < 6f) return POLAR_DESERT;
        if (x.tMax < 5f) return HIGH_ARCTIC_TUNDRA;
        if (x.dry < 0.5f) return x.t < -8f ? POLAR_DESERT : COLD_STEPPE;
        return SHRUB_TUNDRA;
    }

    static TDBiome zonal(Pixel x) {
        if (x.dry < DESERT_RATIO) return desert(x);
        if (x.dry < STEPPE_RATIO) return semiArid(x);
        if (x.dry < SEMIHUMID_RATIO) return semiHumid(x);
        return humid(x);
    }

    static TDBiome desert(Pixel x) {
        if (x.elev > 3000f && x.t < 14f) return PUNA_DESERT;                 // high plateau deserts
        if (x.t < -2f && x.tMax < 8f) return POLAR_DESERT;                  // no warm month
        boolean coastalFog = x.coastalAir() || (x.tStd < 4f && x.t > 12f && x.t < 24f && x.elev < 500f);
        if (coastalFog && x.t > 8f) return COASTAL_DESERT;
        if (x.tMin < 2f || x.t < 15f) return COLD_DESERT;
        return HOT_DESERT;
    }

    static TDBiome semiArid(Pixel x) {
        if (x.mediterranean()) {
            switch (x.realm) {
                case CAPE: return FYNBOS;
                case AUSTRALASIAN: return MALLEE;
                default:
                    if (x.coastalAir() || x.tStd < 4f) return COASTAL_SAGE_SCRUB;
                    if (x.t > 17f || x.dry < 0.7f) return DESERT_CHAPARRAL;
                    return x.elev > 1300f ? MONTANE_CHAPARRAL : CHAMISE_CHAPARRAL;
            }
        }
        if (x.tropical()) return THORN_SAVANNA;
        if (x.elev > 2600f || (x.montane() && x.t < 5f)) return ALPINE_STEPPE;
        if (x.t >= 16f) return x.realm == Realm.AUSTRALASIAN && x.t < 20f ? MALLEE : WARM_STEPPE;
        if (x.elev > 1300f && x.elev < 2700f && x.t > 5f && x.t < 14f && x.dry > 0.7f && x.relief > 50f)
            return PINYON_JUNIPER_WOODLAND;
        if (x.t > 4f && x.t < 12f && x.tMin < -3f && x.pCv < 45f) return SHRUB_STEPPE;
        if (x.t >= 7f && x.tStd > 6f) return SHORTGRASS_PRAIRIE;
        return COLD_STEPPE;
    }

    static TDBiome semiHumid(Pixel x) {
        if (x.mediterranean()) {
            switch (x.realm) {
                case CAPE: return FYNBOS;
                case AUSTRALASIAN: return x.dry < 1.25f ? MALLEE : MEDITERRANEAN_WOODLAND;
                default:
                    if (x.elev > 1300f) return MONTANE_CHAPARRAL;
                    if ((x.coastalAir() || x.tStd < 4f) && x.t < 17f) return MARITIME_CHAPARRAL;
                    return x.patch > 0.05f ? CHAMISE_CHAPARRAL : MEDITERRANEAN_WOODLAND;
            }
        }
        if (x.tropical()) {
            if (x.elev > 1500f) return MONTANE_SAVANNA;
            return x.dry < 1.25f ? OPEN_SAVANNA : WOODED_SAVANNA;
        }
        // dry sclerophyll gum forest in the frost-light warm-temperate Australasian realm
        if (eucalypt(x) && x.dry >= 1.3f) return EUCALYPT_FOREST;
        float edge = 1.48f + 0.08f * x.patch;   // wet side of the prairie, where trees come back
        if (x.t >= 15f) {
            if (x.tMin > 6f) return x.dry < 1.3f ? OPEN_SAVANNA : WOODED_SAVANNA;
            if (x.dry >= edge) return OAK_SAVANNA;   // cross timbers / post-oak savanna
            return x.dry < 1.3f ? MIXED_GRASS_PRAIRIE : TALLGRASS_PRAIRIE;
        }
        if (x.montane()) return montaneForest(x);
        if (x.t >= 3f) {
            if (x.tStd > 7f) {
                // prairie-forest border: oak savanna on the warm side, aspen parkland on the cold side
                if (x.dry >= edge) return x.t < 5.5f ? ASPEN_PARKLAND : OAK_SAVANNA;
                if (x.t < 4.5f && x.dry >= 1.15f) return ASPEN_PARKLAND;
                return x.dry < 1.3f ? MIXED_GRASS_PRAIRIE : TALLGRASS_PRAIRIE;
            }
            return x.t >= 7f ? TEMPERATE_DECIDUOUS_FOREST : HEMIBOREAL_FOREST;
        }
        // dry continental edge of the taiga: aspen and birch groves in grassland (forest-steppe)
        if (x.tStd > 7f && x.dry < 1.35f + 0.08f * x.patch) return ASPEN_PARKLAND;
        return BOREAL_FOREST;
    }

    /** Warm-temperate, nearly frost-free country of the Australasian realm, where gums replace oaks and laurels. */
    static boolean eucalypt(Pixel x) {
        return x.realm == Realm.AUSTRALASIAN && x.t >= 11f && x.tMin > 1f && !x.tropical();
    }

    /** Mountain forest below the subalpine belt: pine/fir in temperate ranges, larch-spruce taiga in cold ones. */
    static TDBiome montaneForest(Pixel x) {
        if (x.tMax < 15f) return SUBALPINE_FOREST;
        return x.t < 1f ? BOREAL_FOREST : MONTANE_CONIFER_FOREST;
    }

    static TDBiome humid(Pixel x) {
        if (x.tropical()) {
            if (x.montane() && x.dry > 2.0f && x.t < 23f) return CLOUD_FOREST;
            // monsoon (dry deciduous) forest needs a real dry season
            if (x.pCv > 70f || (x.dry < 2.3f && x.pCv > 45f)) return MONSOON_FOREST;
            // moderately wet, evenly rainy tropical margins: subtropical moist forest, not rainforest
            if (x.dry < 2.3f) return x.t < 23f ? SUBTROPICAL_EVERGREEN_FOREST : MONSOON_FOREST;
            return TROPICAL_RAINFOREST;
        }
        if (x.t >= 14f) {
            if (x.montane() && x.dry > 2.5f) return CLOUD_FOREST;
            if (x.dry > 3.0f && x.tStd < 5f && x.t < 17f) return VALDIVIAN_RAINFOREST;
            if (x.mediterranean()) return MEDITERRANEAN_WOODLAND;
            // wet sclerophyll gum forest; the wettest gullies keep subtropical rainforest
            if (eucalypt(x) && x.dry < 2.8f) return EUCALYPT_FOREST;
            // laurel / evergreen oak forest needs mild winters; hot-summer continental climates
            // with frosty winters carry deciduous hardwoods instead
            if (x.tMin < 2f) {
                if (x.montane()) return MONTANE_CONIFER_FOREST;
                if (x.tStd > 6f && x.dry < 1.75f + 0.08f * x.patch) return OAK_SAVANNA;
                return TEMPERATE_DECIDUOUS_FOREST;
            }
            return SUBTROPICAL_EVERGREEN_FOREST;
        }
        if (x.t >= 4f) {
            if (x.dry > 3.5f && x.tStd < 5.5f) {
                if (x.realm != Realm.HOLARCTIC && x.t >= 8f) return VALDIVIAN_RAINFOREST;
                if (x.t >= 9f && x.tStd < 4.5f && x.pCv > 50f) return REDWOOD_RAINFOREST;
                return PERHUMID_RAINFOREST;
            }
            if (x.mediterranean() && x.t >= 10f) {
                return x.coastalAir() && x.tStd < 4.5f ? REDWOOD_RAINFOREST : MEDITERRANEAN_WOODLAND;
            }
            if (x.tStd < 5.5f && x.tMax < 16.5f && x.dry > 1.8f && x.elev > 150f && x.elev < 1100f
                    && x.tpiS > -2f && x.patch > -0.15f) return HEATHLAND;
            if (eucalypt(x) && x.tMax >= 15f) return EUCALYPT_FOREST;
            if (x.montane()) return montaneForest(x);
            // forest side of the prairie border
            if (x.tStd > 7f && x.dry < 1.75f + 0.08f * x.patch) return x.t < 5.5f ? ASPEN_PARKLAND : OAK_SAVANNA;
            return x.t >= 7f ? TEMPERATE_DECIDUOUS_FOREST : HEMIBOREAL_FOREST;
        }
        if (x.dry > 3.0f && x.tStd < 7f) return BOREAL_RAINFOREST;
        if (x.montane()) return SUBALPINE_FOREST;
        if (x.tStd > 7f && x.dry < 1.7f + 0.08f * x.patch) return ASPEN_PARKLAND;
        if (x.tMax >= 17f && x.t >= 1.5f) return HEMIBOREAL_FOREST;
        return BOREAL_FOREST;
    }

    // ------------------------------------------------------------------

    static float[] computeSlopeRatio(float[] elevPadded, int H, int W, float pixelSizeM) {
        float[] slope = new float[H * W];
        int pw = W + 2;
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                int b = r * pw + c;
                float a00 = elevPadded[b], a01 = elevPadded[b + 1], a02 = elevPadded[b + 2];
                float a10 = elevPadded[b + pw], a12 = elevPadded[b + pw + 2];
                float a20 = elevPadded[b + 2 * pw], a21 = elevPadded[b + 2 * pw + 1], a22 = elevPadded[b + 2 * pw + 2];
                float dx = ((a02 + 2 * a12 + a22) - (a00 + 2 * a10 + a20)) / 8f;
                float dy = ((a20 + 2 * a21 + a22) - (a00 + 2 * a01 + a02)) / 8f;
                slope[r * W + c] = (float) Math.sqrt(dx * dx + dy * dy) / pixelSizeM;
            }
        }
        return slope;
    }

    private BiomeClassifier() {}
}

package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.pipeline.BiomeClassifier.Province;
import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.worldgen.Geology.Column;
import com.github.xandergos.terraindiffusionmc.worldgen.Geology.Ore;
import com.github.xandergos.terraindiffusionmc.worldgen.Geology.OreSpec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

import static com.github.xandergos.terraindiffusionmc.worldgen.Geology.hash;
import static com.github.xandergos.terraindiffusionmc.worldgen.Geology.mix;
import static com.github.xandergos.terraindiffusionmc.worldgen.Geology.pocket;
import static com.github.xandergos.terraindiffusionmc.worldgen.Geology.u01;
import static com.github.xandergos.terraindiffusionmc.worldgen.Geology.value2;

/**
 * Strata version 1 ({@link com.github.xandergos.terraindiffusionmc.world.WorldStrata#FOLDED}) of the
 * {@link Geology}: how the beds bend and which rock shows where. Everything is a pure function of the
 * position, the seed and the column's terrain tile, so it is chunk-local and seamless.
 *
 * <h2>Folds and tilt</h2>
 * The beds' reference level follows 35% of the ~1 km mean elevation (classic: 60%) plus the classic
 * gentle folds, a regional dip that tilts panels by a few degrees over ~5 km, fold trains across the
 * foliation strike in fold belts (wavelength ~1.1 km, up to ~40 degrees on the limbs), and a
 * sub-block wobble (2D per column, a triangle wave per block) so bed boundaries are not ruler-flat.
 *
 * <h2>Rock character</h2>
 * A crystalline index from a ~40 km orogenic-belt noise and the 1 km mean elevation (1300 to 2700 m),
 * and the granite province (shields), lifts the basement top up to ~400 m above the mean ground, so
 * about half of the high ranges have cores of foliated gneiss and schist (steep lenticular streaks)
 * and granite, granodiorite or diorite domes (blotchy, cut by sparse near-vertical joints, no
 * horizontal features); the rest stay folded sedimentary mountains. Volcanic provinces are thick lobed
 * basalt and andesite units with tuff and red flow tops only as lenses.
 *
 * <h2>Where the beds show</h2>
 * Layered cover shows its full banding only on slopes past ~45 degrees (jittered). Moderately steep rock
 * and the top three blocks off those faces show each formation in its main rock only (a weathered face);
 * scree outcrops cover 12-35% of the scree band (30-50% in crystalline and volcanic country), and
 * gentle ground in crystalline and volcanic country has rare rock patches (tors).
 */
final class StrataStyle {
    private StrataStyle() {
    }

    private static BlockState s(net.minecraft.world.level.block.Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState STONE = s(Blocks.STONE), ANDESITE = s(Blocks.ANDESITE), DIORITE = s(Blocks.DIORITE),
            GRANITE = s(Blocks.GRANITE), TUFF = s(Blocks.TUFF), CALCITE = s(Blocks.CALCITE),
            RED_T = s(Blocks.DYED_TERRACOTTA.red()),
            DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);

    private static final FastNoiseLite OROGEN = Geology.noise(81818, 2);   // orogenic belts, ~40 km
    private static final FastNoiseLite DIP = Geology.noise(82828, 2);      // regional dip panels, ~5 km
    private static final FastNoiseLite PHASE = Geology.noise(83838, 1);    // fold-train phase, ~3 km
    private static final FastNoiseLite WOB = Geology.noise(84848, 1);      // bed wobble, ~28 blocks
    private static final FastNoiseLite OUT = Geology.noise(85858, 2);      // outcrop patches, ~10 blocks

    /** Fold-belt amplitude (m), wavelength (m) and the regional dip amplitudes (m). */
    static final float BELT_AMP = 160f, BELT_WAVE = 1100f, DIP_PLATFORM = 70f, DIP_BELT = 140f;
    /** Wobble of bed boundaries, in blocks: per column and per block. */
    static final float WOBBLE_2D = 0.8f, WOBBLE_3D = 0.45f;
    /** Basement top in fully crystalline country, metres above the ~1 km mean elevation. */
    static final float CORE_LIFT = 400f;

    /** Sorted samples of the outcrop noise, to turn a value into its percentile. */
    private static final float[] OUT_SAMPLES = sampleOutcropNoise();

    private static float[] sampleOutcropNoise() {
        float[] v = new float[8192];
        long h = 0x9E3779B97F4A7C15L;
        for (int i = 0; i < v.length; i++) {
            h = mix(h + i);
            float x = (h & 0xFFFFF) / 37f, z = ((h >>> 20) & 0xFFFFF) / 37f;
            v[i] = OUT.GetNoise(x, z);
        }
        Arrays.sort(v);
        return v;
    }

    static float smooth01(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /** Triangle wave of period 1 in -1..1. */
    static double tri(double t) {
        double f = t - Math.floor(t);
        return 4.0 * Math.abs(f - 0.5) - 1.0;
    }

    /**
     * Fills the strata-version-1 fields of a column being built and returns its structural datum
     * (m): {@code base} (uplift and the classic folds) plus dip, fold-belt folds and the wobble.
     */
    static float setUp(Column c, Province province, float surfaceM, float regionalM, float slope, float base) {
        double mx = c.x * (double) c.res, mz = c.z * (double) c.res;
        Geology.Sequence seq = c.seq;
        boolean oceanic = seq.oceanic();
        c.surfaceY = HeightConverter.convertToMinecraftHeight(
                (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(surfaceM))));
        c.slope = slope;

        float orogen = 0.5f + 0.5f * OROGEN.GetNoise((float) (mx / 38000.0), (float) (mz / 38000.0));
        float k = 0f;
        if (!oceanic && province != Province.VOLCANIC) {
            float high = smooth01((regionalM - 1300f) / 1400f);
            float shield = province == Province.GRANITE ? 0.70f + 0.25f * orogen : 0f;
            k = Math.max(shield, high * smooth01((orogen - 0.30f) / 0.35f));
        }
        float belt = oceanic ? 0f : smooth01((regionalM - 400f) / 1200f) * (1f - k) * (0.35f + 0.65f * orogen);
        c.crystal = k;
        c.foldBelt = belt;

        float dip = (DIP_PLATFORM + (DIP_BELT - DIP_PLATFORM) * belt)
                * DIP.GetNoise((float) (mx / 5200.0), (float) (mz / 5200.0));
        float phase = PHASE.GetNoise((float) (mx / 3000.0), (float) (mz / 3000.0));
        float folds = belt * BELT_AMP * (float) Math.sin(2.0 * Math.PI * (c.across / BELT_WAVE) + 2.0 * phase);
        c.wobble = WOB.GetNoise(c.x / 28f, c.z / 28f);
        float datum = base + dip + folds + WOBBLE_2D * c.res * c.wobble;

        // crystalline cores: the basement top rises towards CORE_LIFT above the mean ground
        double coverBase = datum - seq.cover();
        float contact = value2(c.seed, (float) (mx / 600.0), (float) (mz / 600.0), 81);
        double core = regionalM + CORE_LIFT + 120.0 * contact;
        double w = smooth01((k - 0.1f) / 0.6f);
        c.basementTop = Math.max(coverBase, coverBase + (core - coverBase) * w);
        c.plutonTop = Double.NEGATIVE_INFINITY;
        if (!oceanic) {
            float pn = Geology.PLUTON.GetNoise((float) (mx / 2600.0), (float) (mz / 2600.0))
                    - (seq.plutonThreshold() - 0.25f * k);
            if (pn > 0f) {
                double roof = c.basementTop - 500.0 + 1700.0 * Math.sqrt(pn);
                double capLow = datum - 0.35 * seq.cover(), capHigh = regionalM + 600.0;
                double cap = capLow + (capHigh - capLow) * smooth01((k - 0.2f) / 0.3f);
                c.plutonTop = Math.min(roof, cap);
            }
        }

        c.massive = seq == Geology.VOLCANIC_V1_SEQ;
        if (c.massive) {
            c.lobe = 0.35f * 140f * (value2(c.seed, (float) (mx / 250.0), (float) (mz / 250.0), 91)
                    + 0.5f * value2(c.seed, (float) (mx / 90.0), (float) (mz / 90.0), 92));
        }
        c.bandSlope = 1.0f + 0.15f * TDSurfaceRules.SlopeRuleSource.edgeNoise(c.x, c.z);
        c.outcrop = percentile(OUT.GetNoise(c.x / 10f, c.z / 10f));
        float fam = 0.5f + 0.5f * value2(c.seed, (float) (mx / 6000.0), (float) (mz / 6000.0), 77);
        c.plutonFamily = fam < 0.55f ? 0 : fam < 0.78f ? 1 : 2;
        return datum;
    }

    private static float percentile(float v) {
        int i = Arrays.binarySearch(OUT_SAMPLES, v);
        if (i < 0) i = -i - 1;
        return i / (float) OUT_SAMPLES.length;
    }

    private static final int DEEP = 0, PLUTON = 1, BASEMENT = 2, COVER = 3;

    /** Rock at height y for a surface-rule role ({@link Column#ROLE_BODY} ...); null for no rock. */
    static BlockState blockAt(Column c, int y, int role) {
        boolean deep = y < c.deepTop || (y < c.deepTop + 8 && u01(hash(c.seed, c.x, y, c.z, 5)) * 8f > (y - c.deepTop));
        double mid = (y - c.sea + 0.5) * c.res;
        int kind = deep || c.inPipe ? DEEP : mid < c.plutonTop ? PLUTON : mid < c.basementTop ? BASEMENT : COVER;
        boolean layered = kind == COVER && !c.massive && !c.seq.oceanic();

        if (role == Column.ROLE_TOR) {
            if (layered || kind == DEEP || c.outcrop < 0.98f) return null;
        } else if (role == Column.ROLE_OUTCROP) {
            float t = smooth01((c.slope - 0.45f) / 0.45f);
            float share = layered ? 0.12f + 0.23f * t : 0.30f + 0.20f * t;
            if (c.outcrop < 1f - share) return null;
        }

        if (c.inPipe) {
            float depthFactor = (float) Math.max(0.3, Math.min(2.0, (c.sea - y) / 64.0 + 0.6));
            if (pocket(c.seed, c.x, y, c.z, 401, 0.006f * depthFactor)) return Ore.DIAMOND.in(deep);
            return deep ? DEEPSLATE : TUFF;
        }
        switch (kind) {
            case DEEP:
                return c.deepCrust(y);
            case PLUTON:
                return pluton(c, y);
            case BASEMENT:
                return c.seq.oceanic() ? c.basement(y, mid, mid - c.datum) : metamorphic(c, y, mid);
            default:
                boolean weathered = layered && c.slope < c.bandSlope
                        && (role == Column.ROLE_CLIFF || role == Column.ROLE_OUTCROP || c.surfaceY - y <= 3);
                double L = mid - c.datum - WOBBLE_3D * c.res * tri(y / 13.0 + 2.0 * c.wobble);
                return c.cover(y, L, weathered);
        }
    }

    /** Smooth 3D value noise (-1..1) on a grid of {@code h} blocks across and {@code v} blocks high. */
    static float mottle(Column c, int y, float h, float v, int salt) {
        float fx = c.x / h, fy = y / v, fz = c.z / h;
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy), z0 = (int) Math.floor(fz);
        float tx = fx - x0, ty = fy - y0, tz = fz - z0;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        tz = tz * tz * (3 - 2 * tz);
        float a = lerp2(c.seed, x0, y0, z0, salt, tx, tz);
        float b = lerp2(c.seed, x0, y0 + 1, z0, salt, tx, tz);
        return (a + (b - a) * ty) * 2f - 1f;
    }

    private static float lerp2(long seed, int x0, int y, int z0, int salt, float tx, float tz) {
        float a = u01(hash(seed, x0, y, z0, salt)), b = u01(hash(seed, x0 + 1, y, z0, salt));
        float c = u01(hash(seed, x0, y, z0 + 1, salt)), d = u01(hash(seed, x0 + 1, y, z0 + 1, salt));
        return a + (b - a) * tx + (c - a) * tz + (a - b - c + d) * tx * tz;
    }

    /**
     * Plutonic rock: granite, granodiorite or diorite in blotches, cut by two sparse sets of
     * near-vertical joints (darker andesite or tuff); no horizontal features.
     */
    static BlockState pluton(Column c, int y) {
        if (pocket(c.seed, c.x, y, c.z, 320, 0.0007f)) return Ore.GOLD.stone;
        if (pocket(c.seed, c.x, y, c.z, 321, 0.0012f)) return Ore.COPPER.stone;
        if (pocket(c.seed, c.x, y, c.z, 322, 0.0015f)) return Ore.IRON.stone;
        double a = c.across / c.res + 0.12 * y;
        double b = (0.966 * c.along + 0.259 * c.across) / c.res - 0.10 * y;
        if (joint(c, a, 13.0, y, 701) || joint(c, b, 17.0, y, 702)) return c.plutonFamily == 2 ? TUFF : ANDESITE;
        // blotches about 7 blocks across, their edges frayed by a per-block dither
        float m = mottle(c, y, 7f, 6f, 703) + 0.3f * (u01(hash(c.seed, c.x, y, c.z, 704)) - 0.5f);
        return switch (c.plutonFamily) {
            case 0 -> m > 0.55f ? DIORITE : m < -0.6f ? ANDESITE : GRANITE;
            case 1 -> m > 0.3f ? DIORITE : m < -0.6f ? ANDESITE : GRANITE;
            default -> m < -0.4f ? ANDESITE : m > 0.65f ? GRANITE : DIORITE;
        };
    }

    /** A one-block joint every {@code spacing} blocks of coordinate {@code j}, present along part of its trace. */
    private static boolean joint(Column c, double j, double spacing, int y, int salt) {
        double k = Math.floor(j / spacing);
        if (j - k * spacing >= 1.0) return false;
        return value2(c.seed, (float) (c.along / c.res / 40.0), y / 40f, salt + (int) k * 13) > 0.25f;
    }

    /**
     * Metamorphic basement: steep (~70 degrees) foliation in narrow lenticular streaks of schist and
     * gneiss, with banded iron formations, quartz-calcite veins (more in crystalline cores) and ores.
     */
    static BlockState metamorphic(Column c, int y, double e) {
        Geology.Sequence seq = c.seq;
        double g = c.along * 0.94 + e * 0.34;
        double bandW = Math.max(30.0, 1.5 * c.res);
        double gb = g / bandW + 0.35 * value2(c.seed, (float) (c.along / 200.0), (float) (e / 120.0), 65);
        int band = (int) Math.floor(gb);
        long bh = hash(c.seed, band, 0, 0, 61);

        if (u01(bh) < seq.bifChance()) {
            double inBand = gb - band;
            if (inBand > 0.2 && inBand < 0.8) {
                if (u01(hash(c.seed, c.x, y, c.z, 62)) < 0.28f) return Ore.IRON.stone;
                return (Math.floorMod(y, 2) == 0) ? RED_T : DEEPSLATE;
            }
        }
        float veins = Math.min(1f, seq.veinChance() + 0.2f * c.crystal);
        if (veins > 0f) {
            double v = c.across + 0.3 * e;
            double spacing = 180.0;
            double rel = v - Math.floor(v / spacing) * spacing;
            if (rel < Math.max(c.res * 0.999, 1.0)) {
                int vi = (int) Math.floor(v / spacing);
                if (u01(hash(c.seed, vi, 0, 0, 63)) < veins
                        && Geology.PRESENCE.GetNoise((float) (c.x * c.res / 400.0) + vi, (float) (e / 400.0)) > -0.1f) {
                    return u01(hash(c.seed, c.x, y, c.z, 64)) < 0.07f ? Ore.GOLD.stone : CALCITE;
                }
            }
        }
        if (e > 1500.0 && pocket(c.seed, c.x, y, c.z, 500, 0.0006f)) return Ore.EMERALD.stone;
        for (OreSpec os : seq.basementOres()) {
            if (pocket(c.seed, c.x, y, c.z, 300 + os.ore().ordinal() * 11, os.density())) return os.ore().stone;
        }
        float t = u01(bh);
        if (t < 0.22f) return DEEPSLATE;
        if (t < 0.37f) return TUFF;
        if (t < 0.57f) return ANDESITE;
        if (t < 0.72f) return STONE;
        if (t < 0.90f) return GRANITE;
        return DIORITE;
    }
}

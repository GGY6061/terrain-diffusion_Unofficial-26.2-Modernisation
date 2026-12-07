package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.pipeline.BiomeClassifier;
import com.github.xandergos.terraindiffusionmc.pipeline.BiomeClassifier.Province;
import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleManager;
import com.github.xandergos.terraindiffusionmc.world.WorldStrata;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bedrock geology of Terrain Diffusion worlds: rock layers and the ores they carry.
 *
 * <h2>Structure</h2>
 * Every column belongs to one of the classifier's geological provinces (about 22 km across,
 * see {@link BiomeClassifier#province}). A province has a <em>cover</em> of sedimentary or
 * volcanic formations over a crystalline <em>basement</em>. All thicknesses are real metres
 * and are converted with the world scale, so a 150 m limestone is 10 blocks thick at scale 2
 * and 30 at scale 6, and the same layer sits at the same real elevation at every scale.
 * <ul>
 *   <li>Formations repeat with depth as a stacked sequence (as basins do), fold gently over
 *       kilometres, and are lifted under high ground (60% of the ~1 km mean elevation), so
 *       mountain cores expose deeper formations and the basement.</li>
 *   <li>Within a formation, metre-scale beds alternate between its main and secondary rock and
 *       pinch out laterally; thin marker beds (coal seams, ironstone, chert, red interbeds)
 *       recur at their own spacing and come and go along strike.</li>
 *   <li>The basement is foliated gneiss and schist (granite, diorite, andesite, deepslate) in
 *       steeply dipping bands whose strike wanders, cut by granite plutons, quartz veins and
 *       banded iron formations.</li>
 *   <li>The lower crust keeps vanilla's deepslate, starting 63 blocks below sea level, with
 *       the usual deep ores.</li>
 * </ul>
 *
 * <h2>Ores</h2>
 * Ores follow their host rocks, as in nature, instead of vanilla's uniform height bands:
 * coal in coal measures (seams that crop out along valley sides and mountain flanks);
 * iron in ironstone beds, limestones and banded iron formations; copper in red beds and
 * volcanic andesite (porphyry); redstone (as cinnabar) in volcanic tuff and breccia; lapis
 * in marble; gold in quartz veins of the basement; diamonds in kimberlite pipes of old
 * shields and in the deep crust; emeralds in basement pegmatites above 1500 m. Every region
 * keeps the deep-crust ores, so no region is without iron, gold, redstone or diamonds.
 *
 * <h2>Strata version 1</h2>
 * Worlds made with {@link WorldStrata#FOLDED} (see {@link StrataStyle}) tilt and fold the beds,
 * lift a crystalline basement (gneiss and granite domes) into the cores of about half the high
 * ranges and the shields, build volcanic provinces from thick lobed flows instead of thin stripes,
 * and show the full banding only on steep faces. The classic geology above is kept unchanged for
 * worlds made before, so their new chunks match the old ones.
 */
public final class Geology {
    private Geology() {
    }

    // ------------------------------------------------------------------
    // Ores
    // ------------------------------------------------------------------

    enum Ore {
        COAL(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
        IRON(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
        COPPER(Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
        GOLD(Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE),
        REDSTONE(Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
        LAPIS(Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
        DIAMOND(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
        EMERALD(Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE);

        final BlockState stone, deep;

        Ore(Block stone, Block deep) {
            this.stone = stone.defaultBlockState();
            this.deep = deep.defaultBlockState();
        }

        BlockState in(boolean deepHost) {
            return deepHost ? deep : stone;
        }
    }

    /** Ore disseminated in pockets through a host: {@code density} is the fraction of host blocks. */
    record OreSpec(Ore ore, float density) {
    }

    /**
     * A recurring thin bed: one every {@code spacing} m, {@code thick} m thick, present along
     * {@code presence} of its extent. A bed thinner than a block is drawn one block thick and
     * spaced out by the same factor, so it keeps its real share of the rock at every scale
     * (a 2 m coal seam every 40 m is 5% of the measures whether blocks are 15 m or 4 m).
     * {@code ore} beds are seams: {@code mix} of their blocks are ore, the rest host rock.
     */
    record Bed(BlockState state, Ore ore, float spacing, float thick, float presence, float mix) {
        static Bed rock(BlockState s, float spacing, float thick, float presence) {
            return new Bed(s, null, spacing, thick, presence, 1f);
        }

        static Bed seam(Ore ore, BlockState host, float spacing, float thick, float presence, float mix) {
            return new Bed(host, ore, spacing, thick, presence, mix);
        }
    }

    record Formation(String name, float thick, BlockState main, BlockState alt, float altFrac, Bed[] beds,
                     OreSpec[] ores) {
    }

    /** Province column: repeating cover formations over a basement. */
    record Sequence(float cover, float foldAmp, Formation[] formations, float period, OreSpec[] basementOres,
                    float plutonThreshold, float bifChance, float veinChance, float pipeChance, boolean oceanic) {
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState STONE = s(Blocks.STONE), ANDESITE = s(Blocks.ANDESITE), DIORITE = s(Blocks.DIORITE),
            GRANITE = s(Blocks.GRANITE), TUFF = s(Blocks.TUFF), CALCITE = s(Blocks.CALCITE),
            DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
            SANDSTONE = s(Blocks.SANDSTONE), SMOOTH_SANDSTONE = s(Blocks.SMOOTH_SANDSTONE),
            RED_SANDSTONE = s(Blocks.RED_SANDSTONE), SMOOTH_RED_SANDSTONE = s(Blocks.SMOOTH_RED_SANDSTONE),
            TERRACOTTA = s(Blocks.TERRACOTTA), RED_T = s(Blocks.DYED_TERRACOTTA.red()), ORANGE_T = s(Blocks.DYED_TERRACOTTA.orange()),
            BROWN_T = s(Blocks.DYED_TERRACOTTA.brown()), GRAY_T = s(Blocks.DYED_TERRACOTTA.gray()),
            LIGHT_GRAY_T = s(Blocks.DYED_TERRACOTTA.lightGray()), WHITE_T = s(Blocks.DYED_TERRACOTTA.white()),
            GREEN_T = s(Blocks.DYED_TERRACOTTA.green()), PACKED_MUD = s(Blocks.PACKED_MUD), CLAY = s(Blocks.CLAY),
            BASALT = Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
            SMOOTH_BASALT = s(Blocks.SMOOTH_BASALT), BLACKSTONE = s(Blocks.BLACKSTONE),
            POLISHED_DIORITE = s(Blocks.POLISHED_DIORITE);

    private static Formation f(String name, float thick, BlockState main, BlockState alt, float altFrac,
                               Bed[] beds, OreSpec... ores) {
        return new Formation(name, thick, main, alt, altFrac, beds, ores);
    }

    private static Bed[] beds(Bed... b) {
        return b;
    }

    private static OreSpec o(Ore ore, float percent) {
        return new OreSpec(ore, percent / 100f);
    }

    private static Sequence seq(float cover, float foldAmp, Formation[] fs, OreSpec[] basementOres,
                                float pluton, float bif, float vein, float pipe, boolean oceanic) {
        float p = 0f;
        for (Formation x : fs) p += x.thick;
        return new Sequence(cover, foldAmp, fs, p, basementOres, pluton, bif, vein, pipe, oceanic);
    }

    private static final OreSpec[] BASEMENT_ORES = {o(Ore.IRON, 0.35f), o(Ore.GOLD, 0.045f), o(Ore.COPPER, 0.12f),
            o(Ore.REDSTONE, 0.06f), o(Ore.LAPIS, 0.02f)};

    /** Colorado-Plateau style: flat-lying, strongly coloured sandstones, shales and limestones. */
    private static final Sequence SANDSTONE_SEQ = seq(2600f, 40f, new Formation[]{
            f("cap limestone", 70, DIORITE, CALCITE, 0.35f, beds()),
            f("white sandstone", 110, SANDSTONE, SMOOTH_SANDSTONE, 0.3f, beds()),
            f("red shale", 80, RED_T, TERRACOTTA, 0.3f, beds()),
            f("red sandstone", 220, RED_SANDSTONE, SMOOTH_RED_SANDSTONE, 0.25f,
                    beds(Bed.rock(ORANGE_T, 30, 3, 0.7f)), o(Ore.COPPER, 0.25f)),
            f("grey limestone", 150, STONE, ANDESITE, 0.3f, beds(), o(Ore.IRON, 0.3f)),
            f("green shale", 90, TUFF, GREEN_T, 0.25f, beds(), o(Ore.IRON, 0.15f)),
            f("coal shale", 160, LIGHT_GRAY_T, GRAY_T, 0.3f,
                    beds(Bed.seam(Ore.COAL, GRAY_T, 45, 2.5f, 0.6f, 0.7f))),
            f("brown sandstone", 70, BROWN_T, SANDSTONE, 0.4f, beds()),
    }, BASEMENT_ORES, 0.35f, 0.02f, 0.25f, 0f, false);

    /** Carbonate platform (karst country): thick limestones, dolomite, marl, marble at depth. */
    private static final Sequence LIMESTONE_SEQ = seq(2000f, 160f, new Formation[]{
            f("massive limestone", 220, STONE, DIORITE, 0.2f, beds(Bed.rock(TUFF, 35, 1, 0.5f)), o(Ore.IRON, 0.15f)),
            f("chalk", 90, CALCITE, DIORITE, 0.25f, beds()),
            f("marl", 40, WHITE_T, LIGHT_GRAY_T, 0.4f, beds()),
            f("dolomite", 150, ANDESITE, STONE, 0.3f, beds(), o(Ore.IRON, 0.4f)),
            f("shale", 45, GRAY_T, TUFF, 0.2f, beds(Bed.seam(Ore.COAL, GRAY_T, 45, 1.5f, 0.3f, 0.8f))),
            f("marble", 60, CALCITE, POLISHED_DIORITE, 0.2f, beds(), o(Ore.LAPIS, 0.5f)),
    }, BASEMENT_ORES, 0.35f, 0.02f, 0.25f, 0f, false);

    /** Foreland/coal basin: mudstones, red beds and cyclic coal measures with ironstone. */
    private static final Sequence SOFT_SEQ = seq(3000f, 120f, new Formation[]{
            f("mudstone", 70, PACKED_MUD, BROWN_T, 0.3f, beds()),
            f("red beds", 160, RED_T, RED_SANDSTONE, 0.35f, beds(), o(Ore.COPPER, 0.15f)),
            f("coal measures", 480, GRAY_T, SANDSTONE, 0.25f, beds(
                    Bed.seam(Ore.COAL, GRAY_T, 40, 2f, 0.65f, 0.75f),
                    Bed.seam(Ore.IRON, BROWN_T, 65, 1.5f, 0.45f, 0.35f))),
            f("limestone", 110, STONE, ANDESITE, 0.2f, beds(), o(Ore.IRON, 0.25f)),
            f("siltstone", 140, BROWN_T, LIGHT_GRAY_T, 0.3f, beds(), o(Ore.IRON, 0.3f)),
    }, BASEMENT_ORES, 0.35f, 0.02f, 0.25f, 0f, false);

    /** Volcanic pile: basalt and andesite flows, tuff and breccia; porphyry copper, cinnabar. */
    private static final Sequence VOLCANIC_SEQ = seq(1600f, 25f, new Formation[]{
            f("basalt flow", 35, BASALT, SMOOTH_BASALT, 0.15f, beds(), o(Ore.IRON, 0.15f)),
            f("tuff", 14, TUFF, TUFF, 0f, beds(), o(Ore.REDSTONE, 0.8f)),
            f("basalt flow", 50, BASALT, SMOOTH_BASALT, 0.12f, beds(), o(Ore.IRON, 0.15f)),
            f("flow top", 5, RED_T, BLACKSTONE, 0.3f, beds()),
            f("andesite", 40, ANDESITE, TUFF, 0.2f, beds(), o(Ore.COPPER, 0.7f), o(Ore.GOLD, 0.05f)),
            f("breccia", 20, BLACKSTONE, TUFF, 0.3f, beds(), o(Ore.REDSTONE, 0.3f)),
    }, new OreSpec[]{o(Ore.COPPER, 0.4f), o(Ore.GOLD, 0.08f), o(Ore.IRON, 0.2f), o(Ore.REDSTONE, 0.15f)},
            0.5f, 0f, 0.15f, 0f, false);

    /**
     * Strata version 1 volcanic pile: thick, lobed basalt and andesite units without stripes; tuff
     * and red flow tops only as lenses. Its formations keep the names they have in {@link #VOLCANIC_SEQ}.
     */
    static final Sequence VOLCANIC_V1_SEQ = seq(1600f, 25f, new Formation[]{
            f("basalt flow", 160, BASALT, SMOOTH_BASALT, 0.15f,
                    beds(Bed.seam(Ore.REDSTONE, TUFF, 150, 10, 0.3f, 0.03f)), o(Ore.IRON, 0.15f)),
            f("andesite", 120, ANDESITE, TUFF, 0.15f, beds(), o(Ore.COPPER, 0.7f), o(Ore.GOLD, 0.05f)),
            f("basalt flow", 200, BASALT, SMOOTH_BASALT, 0.12f, beds(Bed.rock(RED_T, 90, 5, 0.2f)),
                    o(Ore.IRON, 0.15f)),
            f("breccia", 60, BLACKSTONE, TUFF, 0.3f, beds(), o(Ore.REDSTONE, 0.3f)),
    }, VOLCANIC_SEQ.basementOres, 0.5f, 0f, 0.15f, 0f, false);

    /** Crystalline shield: thin cover over gneiss, plutons, quartz-gold veins, BIF, kimberlites. */
    private static final Sequence GRANITE_SEQ = seq(120f, 60f, new Formation[]{
            f("arkose", 60, GRANITE, ANDESITE, 0.4f, beds()),
            f("shale", 60, STONE, TUFF, 0.2f, beds()),
    }, new OreSpec[]{o(Ore.IRON, 0.35f), o(Ore.GOLD, 0.1f), o(Ore.COPPER, 0.08f), o(Ore.REDSTONE, 0.05f),
            o(Ore.LAPIS, 0.03f)}, 0.1f, 0.05f, 0.5f, 0.3f, false);

    /** Ordinary continental platform: grey shales, sandstones and limestones over basement. */
    private static final Sequence ORDINARY_SEQ = seq(1300f, 220f, new Formation[]{
            f("shale", 110, STONE, TUFF, 0.2f, beds(Bed.seam(Ore.COAL, TUFF, 25, 1.2f, 0.45f, 0.75f)),
                    o(Ore.IRON, 0.15f), o(Ore.COAL, 0.4f)),
            f("sandstone", 70, ANDESITE, STONE, 0.3f, beds(), o(Ore.COPPER, 0.2f)),
            f("limestone", 100, STONE, DIORITE, 0.3f, beds(), o(Ore.IRON, 0.5f)),
            f("mudstone", 60, TUFF, STONE, 0.4f, beds(), o(Ore.IRON, 0.2f)),
            f("arkose", 30, GRANITE, ANDESITE, 0.5f, beds()),
    }, BASEMENT_ORES, 0.3f, 0.02f, 0.25f, 0.12f, false);

    /** Ocean floor: pelagic clay over basaltic crust. */
    private static final Sequence OCEANIC_SEQ = seq(220f, 20f, new Formation[]{
            f("pelagic clay", 220, CLAY, PACKED_MUD, 0.3f, beds()),
    }, new OreSpec[]{o(Ore.COPPER, 0.2f), o(Ore.GOLD, 0.03f), o(Ore.IRON, 0.15f)}, 1.1f, 0f, 0f, 0f, true);

    /** Deep crust (deepslate) everywhere: the familiar deep ores. */
    private static final OreSpec[] DEEP_ORES = {o(Ore.IRON, 0.25f), o(Ore.REDSTONE, 0.3f), o(Ore.GOLD, 0.1f),
            o(Ore.LAPIS, 0.06f), o(Ore.DIAMOND, 0.035f)};

    private static Sequence sequenceFor(Province p) {
        return switch (p) {
            case SANDSTONE -> SANDSTONE_SEQ;
            case LIMESTONE -> LIMESTONE_SEQ;
            case SOFT_SEDIMENT -> SOFT_SEQ;
            case VOLCANIC -> VOLCANIC_SEQ;
            case GRANITE -> GRANITE_SEQ;
            default -> ORDINARY_SEQ;
        };
    }

    // ------------------------------------------------------------------
    // Noise
    // ------------------------------------------------------------------

    static FastNoiseLite noise(int seed, int octaves) {
        FastNoiseLite n = new FastNoiseLite(seed);
        n.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        n.SetFrequency(1f);
        if (octaves > 1) {
            n.SetFractalType(FastNoiseLite.FractalType.FBm);
            n.SetFractalOctaves(octaves);
        }
        return n;
    }

    private static final FastNoiseLite FOLD = noise(31337, 3);
    private static final FastNoiseLite STRIKE = noise(42424, 2);   // domain warp of the foliation
    static final FastNoiseLite PLUTON = noise(51515, 3);
    private static final FastNoiseLite FOLIATION_WARP = noise(60606, 2);
    static final FastNoiseLite PRESENCE = noise(70717, 2);

    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    static long hash(long seed, int a, int b, int c, int salt) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL) ^ (c * 0x165667B19E3779F9L)
                ^ ((long) salt * 0x27D4EB2F165667C5L);
        return mix(h);
    }

    static float u01(long h) {
        return (h >>> 40) / (float) (1L << 24);
    }

    /** Smooth 2D value noise (bilinear, -1..1) for lateral pinch-outs. */
    static float value2(long seed, float x, float z, int salt) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        float fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        float a = u01(hash(seed, x0, 0, z0, salt)), b = u01(hash(seed, x0 + 1, 0, z0, salt));
        float c = u01(hash(seed, x0, 0, z0 + 1, salt)), d = u01(hash(seed, x0 + 1, 0, z0 + 1, salt));
        float v = a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
        return v * 2f - 1f;
    }

    /**
     * Ore pockets: each 6x4x6-block cell holds at most one ragged blob of radius 1-2.6
     * (about 20 blocks); the chance of a blob is set so ore makes up {@code density} of the host.
     */
    static boolean pocket(long seed, int x, int y, int z, int salt, float density) {
        final int cs = 6, cy = 4;
        int cx = Math.floorDiv(x, cs), cyy = Math.floorDiv(y, cy), cz = Math.floorDiv(z, cs);
        long h = hash(seed, cx, cyy, cz, salt);
        float chance = density * (cs * cy * cs) / 20f;
        if (u01(h) >= chance) return false;
        long h2 = mix(h + 1);
        float px = cx * cs + 1.5f + u01(h2) * (cs - 3);
        float pz = cz * cs + 1.5f + u01(mix(h2 + 2)) * (cs - 3);
        float py = cyy * cy + 1f + u01(mix(h2 + 3)) * (cy - 2);
        float r = 1.0f + 1.6f * u01(mix(h2 + 4));
        float dx = x + 0.5f - px, dy = (y + 0.5f - py) * 1.4f, dz = z + 0.5f - pz;
        if (dx * dx + dy * dy + dz * dz > r * r) return false;
        return u01(hash(seed, x, y, z, salt + 7)) < 0.78f;
    }

    // ------------------------------------------------------------------
    // Columns
    // ------------------------------------------------------------------

    /** Geology of one block column; build once per column, then query each height. */
    public static final class Column {
        final long seed;
        final int x, z;
        final float res;
        final int sea;
        final Sequence seq;
        final float datum;
        /** Coordinates along and across the (warped) regional foliation, metres. */
        final double along, across;
        /** Structural elevation (m) of the roof of a granite pluton under this column; -inf if none. */
        final float plutonRoof;
        final boolean inPipe;
        final int deepTop;
        /** Strata version 1 (see {@link StrataStyle}); the fields below are only set for it. */
        final boolean folded;
        /** Tiles the column was built from ({@link LocalTerrainProvider#cacheStamp()}). */
        final long stamp;
        /** Ground level (block y) and slope (rise over run) of the terrain heightmap here. */
        int surfaceY;
        float slope;
        /** Crystalline index 0..1 and fold-belt intensity 0..1. */
        float crystal, foldBelt;
        /** Bed wobble noise -1..1 (block scale). */
        float wobble;
        /** Elevations (m) of the top of the basement and of the roof of a pluton. */
        double basementTop, plutonTop;
        /** Volcanic pile of thick lobed units, and the lateral shift (m) of its unit boundaries. */
        boolean massive;
        float lobe;
        /** Slope from which the beds show fully; outcrop noise as a percentile 0..1. */
        float bandSlope, outcrop;
        /** Pluton rock family: 0 granite, 1 granodiorite, 2 diorite. */
        int plutonFamily;

        public Column(int x, int z) {
            this.x = x;
            this.z = z;
            this.seed = LocalTerrainProvider.getSeed() * 0x5DEECE66DL + 0x2545F491L;
            this.res = WorldPipelineModelConfig.nativeResolution() / WorldScaleManager.getCurrentScale();
            this.sea = HeightConverter.seaLevel();
            double mx = x * (double) res, mz = z * (double) res;

            this.folded = WorldStrata.folded();
            this.stamp = LocalTerrainProvider.cacheStamp();
            float surfaceM = 0f, regionalM = 0f, slopeHere = 0f;
            LocalTerrainProvider provider = LocalTerrainProvider.getInstance();
            if (provider != null) {
                int tile = TerrainDiffusionConfig.tileSize();
                int shift = Integer.numberOfTrailingZeros(tile);
                int bx = (x >> shift) << shift, bz = (z >> shift) << shift;
                LocalTerrainProvider.HeightmapData d = provider.fetchHeightmap(bz, bx, bz + tile, bx + tile);
                if (d != null && d.heightmap != null) {
                    int lx = Math.max(0, Math.min(d.width - 1, x - bx));
                    int lz = Math.max(0, Math.min(d.height - 1, z - bz));
                    surfaceM = d.heightmap[lz][lx];
                    regionalM = d.regional != null ? d.regional[lz][lx] : surfaceM;
                    if (folded) slopeHere = TDSurfaceRules.SlopeRuleSource.slopeIn(d, lx, lz);
                }
            }

            Province province = BiomeClassifier.province(mx, mz);
            Sequence sq = regionalM < -900f ? OCEANIC_SEQ : sequenceFor(province);
            if (folded && sq == VOLCANIC_SEQ) sq = VOLCANIC_V1_SEQ;
            this.seq = sq;

            float uplift = (folded ? 0.35f : 0.6f) * Math.max(0f, regionalM);
            float fold = seq.foldAmp * (FOLD.GetNoise((float) (mx / 9000.0), (float) (mz / 9000.0))
                    + 0.35f * FOLD.GetNoise((float) (mx / 2200.0) + 13.1f, (float) (mz / 2200.0) - 7.7f));

            // Foliation: a fixed regional strike, bent by a smooth domain warp so it wanders and
            // folds (strike swings by tens of degrees, band spacing varies) without the band
            // phase blowing up far from the origin.
            double strike0 = Math.PI * u01(hash(seed, 0, 0, 0, 4242));
            double c0 = Math.cos(strike0), s0 = Math.sin(strike0);
            double wx = 2600.0 * STRIKE.GetNoise((float) (mx / 7000.0), (float) (mz / 7000.0));
            double wz = 2600.0 * STRIKE.GetNoise((float) (mx / 7000.0) + 57.3f, (float) (mz / 7000.0) - 31.9f);
            double px = mx + wx, pz = mz + wz;
            this.along = px * c0 + pz * s0
                    + 60.0 * FOLIATION_WARP.GetNoise((float) (mx / 900.0), (float) (mz / 900.0));
            this.across = -px * s0 + pz * c0;
            this.datum = folded ? StrataStyle.setUp(this, province, surfaceM, regionalM, slopeHere, uplift + fold)
                    : uplift + fold;
            // plutons are domes: the roof rises steeply from the margin (where the noise crosses
            // the threshold) and may intrude the lower part of the cover
            float pn = PLUTON.GetNoise((float) (mx / 2600.0), (float) (mz / 2600.0)) - seq.plutonThreshold;
            this.plutonRoof = !folded && pn > 0f && !seq.oceanic
                    ? Math.min(-seq.cover - 500f + 1700f * (float) Math.sqrt(pn), -0.35f * seq.cover)
                    : Float.NEGATIVE_INFINITY;

            // kimberlite pipes: one candidate per 1.5 km cell, 4-8 blocks across
            boolean pipe = false;
            if (seq.pipeChance > 0f) {
                int cellM = 1500;
                int pcx = (int) Math.floor(mx / cellM), pcz = (int) Math.floor(mz / cellM);
                for (int ox = -1; ox <= 1 && !pipe; ox++) {
                    for (int oz = -1; oz <= 1 && !pipe; oz++) {
                        long h = hash(seed, pcx + ox, 77, pcz + oz, 991);
                        if (u01(h) >= seq.pipeChance) continue;
                        double cxm = (pcx + ox + 0.15 + 0.7 * u01(mix(h + 1))) * cellM;
                        double czm = (pcz + oz + 0.15 + 0.7 * u01(mix(h + 2))) * cellM;
                        float radius = 2f + 2f * u01(mix(h + 3));   // blocks
                        double dx = (mx - cxm) / res, dz = (mz - czm) / res;
                        pipe = dx * dx + dz * dz < radius * radius;
                    }
                }
            }
            this.inPipe = pipe;
            this.deepTop = sea - 63;
        }

        /** Elevation (m, relative to sea level) of the base of the cover, i.e. the top of the basement. */
        public double coverBaseElevation() {
            return folded ? basementTop : datum - seq.cover;
        }

        /** Surface-rule roles of the strata rule (see {@link TDSurfaceRules.StrataRuleSource}). */
        public static final int ROLE_BODY = 0, ROLE_UNDER = 1, ROLE_CLIFF = 2, ROLE_OUTCROP = 3, ROLE_TOR = 4;

        /**
         * Rock at height y for a surface-rule role. Classic worlds give {@link #blockAt(int)} for
         * every role but {@code tor} (none); strata version 1 may give none for an outcrop or tor
         * (the ground keeps its loose cover there) and plainer weathered rock off the steep faces.
         */
        public BlockState blockAt(int y, int role) {
            if (!folded) return role == ROLE_TOR ? null : blockAt(y);
            return StrataStyle.blockAt(this, y, role);
        }

        /** Rock (or ore) at height y in this column. */
        public BlockState blockAt(int y) {
            if (folded) return StrataStyle.blockAt(this, y, ROLE_BODY);
            boolean deep = y < deepTop || (y < deepTop + 8 && u01(hash(seed, x, y, z, 5)) * 8f > (y - deepTop));
            double eBottom = (y - sea) * (double) res;
            double mid = eBottom + 0.5 * res;

            if (inPipe) {
                // kimberlite: diamonds richer with depth
                float depthFactor = (float) Math.max(0.3, Math.min(2.0, (sea - y) / 64.0 + 0.6));
                if (pocket(seed, x, y, z, 401, 0.006f * depthFactor)) return Ore.DIAMOND.in(deep);
                return deep ? DEEPSLATE : TUFF;
            }
            if (deep) return deepCrust(y);

            double L = mid - datum;               // structural elevation (m)
            if (L < plutonRoof) return plutonRock(y);
            if (L < -seq.cover) return basement(y, mid, L);
            return cover(y, L);
        }

        private BlockState cover(int y, double L) {
            return cover(y, L, false);
        }

        /**
         * Cover rock at structural elevation L. {@code weathered} (strata version 1, off the steep
         * faces) draws each formation in its main rock only, without the bed sets and rock marker
         * beds; seams and ore pockets stay. Massive volcanic units mottle instead of striping.
         */
        BlockState cover(int y, double L, boolean weathered) {
            double depth = massive ? lobe - L : -L;   // metres below the structural datum (>= -inf)
            double u = depth - Math.floor(depth / seq.period) * seq.period;   // 0..period within one cycle
            Formation[] fs = seq.formations;
            int fi = 0;
            double top = 0;
            while (fi < fs.length - 1 && u >= top + fs[fi].thick) {
                top += fs[fi].thick;
                fi++;
            }
            Formation f = fs[fi];
            double o = u - top;                   // metres below the formation top
            int cycle = (int) Math.floor(depth / seq.period);

            for (int b = 0; b < f.beds.length; b++) {
                Bed bed = f.beds[b];
                int salt = 1000 + fi * 37 + b * 7 + cycle * 101;
                if (weathered && bed.ore == null) continue;
                int k = bedIndex(o, bed, u01(hash(seed, cycle, fi, b, 1013)));
                if (k == Integer.MIN_VALUE) continue;
                float pres = PRESENCE.GetNoise((float) (x * res / 700.0) + k * 13.37f + salt * 0.01f,
                        (float) (z * res / 700.0) - k * 7.11f);
                if (pres * 0.5f + 0.5f > bed.presence) continue;
                if (bed.ore != null) {
                    return u01(hash(seed, x, y, z, salt)) < bed.mix ? bed.ore.stone : bed.state;
                }
                return bed.state;
            }

            for (int i = 0; i < f.ores.length; i++) {
                OreSpec os = f.ores[i];
                if (pocket(seed, x, y, z, 200 + os.ore.ordinal() * 13 + fi, os.density)) return os.ore.stone;
            }

            if (f.altFrac <= 0f || weathered) return f.main;
            if (massive) return StrataStyle.mottle(this, y, 6f, 4f, 93 + fi) > 0.5f ? f.alt : f.main;
            // bed sets (at least two blocks) alternate between main and secondary rock; their
            // boundaries undulate and pinch out over a few hundred metres
            double bedT = Math.max(2.0 * res, 6.0);
            double wave = (folded ? 0.8 : 0.55) * value2(seed, (float) (x * res / 320.0), (float) (z * res / 320.0), fi * 31 + cycle * 7);
            int bedNo = (int) Math.floor(o / bedT + wave) + cycle * 1000;
            float lateral = value2(seed, (float) (x * res / 260.0), (float) (z * res / 260.0), bedNo);
            float v = u01(hash(seed, bedNo, fi, 17, 3)) + 0.25f * lateral;
            return v < f.altFrac ? f.alt : f.main;
        }

        /**
         * Index of the bed containing this block's middle ({@code o} metres below the formation
         * top), or MIN_VALUE. {@code phase01} places the first bed within one spacing of the top,
         * so a formation thinner than the spacing still holds a bed in that share of cycles.
         */
        private int bedIndex(double o, Bed bed, float phase01) {
            double t = Math.max(bed.thick, res);
            double spacing = Math.max(bed.spacing * (t / bed.thick), 3.0 * res);
            double rel = o - phase01 * spacing;
            if (rel < 0) return Integer.MIN_VALUE;
            int k = (int) Math.floor(rel / spacing);
            return rel - k * spacing < t ? k : Integer.MIN_VALUE;
        }

        BlockState basement(int y, double e, double L) {
            if (seq.oceanic) {
                int band = (int) Math.floor((L + 10000) / Math.max(res, 12.0));
                for (OreSpec os : seq.basementOres) {
                    if (pocket(seed, x, y, z, 300 + os.ore.ordinal() * 11, os.density)) return os.ore.stone;
                }
                return (band & 3) == 0 ? SMOOTH_BASALT : BASALT;
            }
            double mx = x * (double) res, mz = z * (double) res;
            // steeply dipping foliation (about 57 degrees) along a wandering strike
            double g = along * 0.84 + e * 0.54;
            double bandW = Math.max(55.0, 3.5 * res);   // at least ~4 blocks across
            double gb = g / bandW;
            int band = (int) Math.floor(gb);
            long bh = hash(seed, band, 0, 0, 61);

            // banded iron formation: jasper and dark iron-rich laminae in the middle of a band
            if (u01(bh) < seq.bifChance) {
                double inBand = gb - band;
                if (inBand > 0.2 && inBand < 0.8) {
                    if (u01(hash(seed, x, y, z, 62)) < 0.28f) return Ore.IRON.stone;
                    return (Math.floorMod(y, 2) == 0) ? RED_T : DEEPSLATE;
                }
            }

            // quartz veins with gold, across the foliation
            if (seq.veinChance > 0f) {
                double v = across + 0.3 * e;
                double spacing = 180.0;
                double rel = v - Math.floor(v / spacing) * spacing;
                if (rel < Math.max(res * 0.999, 1.0)) {
                    int vi = (int) Math.floor(v / spacing);
                    if (u01(hash(seed, vi, 0, 0, 63)) < seq.veinChance
                            && PRESENCE.GetNoise((float) (mx / 400.0) + vi, (float) (e / 400.0)) > -0.1f) {
                        return u01(hash(seed, x, y, z, 64)) < 0.07f ? Ore.GOLD.stone : CALCITE;
                    }
                }
            }

            // pegmatite pockets with emerald in high mountains
            if (e > 1500.0 && pocket(seed, x, y, z, 500, 0.0006f)) return Ore.EMERALD.stone;

            for (OreSpec os : seq.basementOres) {
                if (pocket(seed, x, y, z, 300 + os.ore.ordinal() * 11, os.density)) return os.ore.stone;
            }
            // gneiss and schist: pink granitic, grey and dark bands; bright diorite is kept rare
            float t = u01(bh);
            if (t < 0.30f) return GRANITE;
            if (t < 0.58f) return ANDESITE;
            if (t < 0.72f) return STONE;
            if (t < 0.84f) return DEEPSLATE;
            return DIORITE;
        }

        BlockState plutonRock(int y) {
            // granite with gold-quartz and copper pockets, and the odd dark diorite enclave
            if (pocket(seed, x, y, z, 320, 0.0007f)) return Ore.GOLD.stone;
            if (pocket(seed, x, y, z, 321, 0.0012f)) return Ore.COPPER.stone;
            if (pocket(seed, x, y, z, 322, 0.0015f)) return Ore.IRON.stone;
            return value2(seed, x / 7f, z / 7f, Math.floorDiv(y, 6)) > 0.8f ? DIORITE : GRANITE;
        }

        BlockState deepCrust(int y) {
            for (OreSpec os : DEEP_ORES) {
                if (pocket(seed, x, y, z, 600 + os.ore.ordinal() * 17, os.density)) return os.ore.deep;
            }
            // occasional tuff lenses, as in vanilla's deep layer
            if (value2(seed, x / 9f, z / 9f, Math.floorDiv(y, 5)) > 0.72f) return TUFF;
            return DEEPSLATE;
        }
    }
}

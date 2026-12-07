package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider.HeightmapData;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import com.mojang.serialization.Codec;
import java.util.Optional;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Transverse sand dunes heaped on top of the terrain: a long, gentle windward
 * slope and a short, steeper slip face, with sinuous crests. The crest direction
 * swings slowly across the world, and patches of the biome are left as bare
 * interdune flats ({@code coverage}). Dune height fades towards the biome edge and
 * towards water (the sea, rivers, lakes and the biome's own interdune pools), so
 * dunes run down to the shore instead of standing over it as a wall.
 *
 * <p>The relief is a pure function of the position ({@link Relief}), so dunes continue
 * seamlessly across chunk borders whatever order the chunks are decorated in. Its
 * phase gradient is bounded everywhere: the crest direction wanders by a smooth domain
 * warp of the position, never by rotating the world coordinates through a varying angle
 * (that makes the phase change by hundreds of blocks per block far from the origin,
 * which broke every dune field into one-block pillars and pits). This is not gated by the
 * terrain version: the old relief was only whole within a few hundred blocks of the origin,
 * so chunks generated from now on get the new dunes in every world; chunks already
 * generated keep what they have.
 */
public class DunesFeature extends Feature<DunesFeature.Config> {

    /** The interdune pools of the same biome ({@link SurfacePoolsFeature}), which dunes keep clear of. */
    public record Lakes(float threshold, float scale) {
        public static final Codec<Lakes> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("threshold").forGetter(Lakes::threshold),
                Codec.FLOAT.optionalFieldOf("scale", 0.035f).forGetter(Lakes::scale)
        ).apply(i, Lakes::new));
    }

    public record Config(ResourceKey<Biome> biome, int maxHeight, float wavelength, float coverage, BlockState block,
                         Optional<BlockState> top, Optional<Lakes> lakes)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(Config::biome),
                Codec.intRange(1, 32).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.floatRange(4f, 1024f).optionalFieldOf("wavelength", 48f).forGetter(Config::wavelength),
                Codec.floatRange(0f, 1f).optionalFieldOf("coverage", 0.6f).forGetter(Config::coverage),
                BlockState.CODEC.fieldOf("block").forGetter(Config::block),
                // optional surface block for stabilised (vegetated) dunes, e.g. grass over sand
                BlockState.CODEC.optionalFieldOf("top").forGetter(Config::top),
                // optional interdune pools of the biome, to keep the dunes clear of
                Lakes.CODEC.optionalFieldOf("lakes").forGetter(Config::lakes)
        ).apply(i, Config::new));
    }

    private static final int EDGE_RADIUS = 16;

    /**
     * The dune relief of one biome in one world, a pure function of the column.
     * Deep inside the biome and far from water, {@link #height} is the number of
     * blocks heaped on the ground (before rounding).
     */
    public static final class Relief {
        /** Size (blocks) of the features of the crest-direction drift. */
        private static final float DRIFT_SCALE = 3000f;
        /** Amplitude (blocks) of the drift warp: the crest direction swings by some 20 degrees. */
        private static final double DRIFT = 330.0;

        private final FastNoiseLite drift, warp, field;
        private final double c0, s0, wl;
        private final float maxHeight, coverage;

        public Relief(long seed, ResourceKey<Biome> biome, int maxHeight, float wavelength, float coverage) {
            int salt = biome.identifier().hashCode();
            this.drift = ColumnFeatureUtil.simplex(seed, salt + 11, 1);
            this.warp = ColumnFeatureUtil.simplex(seed, salt + 12, 2);
            this.field = ColumnFeatureUtil.simplex(seed, salt + 13, 3);
            double baseAngle = (seed & 0xffff) / 65536.0 * Math.PI * 2.0;
            this.c0 = Math.cos(baseAngle);
            this.s0 = Math.sin(baseAngle);
            this.wl = wavelength;
            this.maxHeight = maxHeight;
            this.coverage = coverage;
        }

        public float height(int x, int z) {
            // dune field mask: bare flats between dune fields
            float f = field.GetNoise((float) (x / (wl * 6.0)), (float) (z / (wl * 6.0))) * 0.5f + 0.5f;
            float lo = 1f - coverage;
            float mask = ColumnFeatureUtil.smoothstep(lo - 0.12f, lo + 0.12f, f);
            if (mask <= 0f) return 0f;

            // a fixed prevailing direction, bent by a smooth domain warp: the crest direction
            // wanders and the spacing varies, but the phase gradient stays near 1/wavelength
            // everywhere, however far from the origin
            float dx = x / DRIFT_SCALE, dz = z / DRIFT_SCALE;
            double px = x + DRIFT * drift.GetNoise(dx, dz);
            double pz = z + DRIFT * drift.GetNoise(dx + 57.3f, dz - 31.9f);
            double along = px * c0 + pz * s0;
            double across = -px * s0 + pz * c0;
            // sinuous crests
            double w = warp.GetNoise((float) (across / (wl * 2.2)), (float) (along / (wl * 3.0))) * wl * 0.45;
            double phase = (along + w) / wl;
            phase -= Math.floor(phase);
            // asymmetric profile: windward 0..0.72 rising, slip face 0.72..1 falling
            float ph = (float) phase;
            float prof = ph < 0.72f ? ph / 0.72f : (1f - ph) / 0.28f;
            prof = prof * prof * (3f - 2f * prof);
            // crest height varies along the crest line
            float crest = 0.65f + 0.35f * field.GetNoise((float) (across / (wl * 1.5)) + 100f, (float) (along / (wl * 1.5)));
            return maxHeight * prof * crest * mask;
        }
    }

    /** A plant with nothing to stand on or bump into: grass, flowers, dead bushes, saplings. */
    private static boolean loose(WorldGenLevel level, BlockPos pos, BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && s.getCollisionShape(level, pos).isEmpty()
                && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS);
    }

    /** Puts a lifted plant back on the dune's surface, if it can grow there. */
    private static void replant(WorldGenLevel level, BlockPos pos, BlockState plant) {
        if (!level.getBlockState(pos).isAir() || !plant.canSurvive(level, pos)) return;
        if (plant.hasProperty(DoublePlantBlock.HALF)) {
            BlockPos up = pos.above();
            if (!level.getBlockState(up).isAir()) return;
            level.setBlock(pos, plant.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER), 2);
            level.setBlock(up, plant.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), 2);
        } else {
            level.setBlock(pos, plant, 2);
        }
    }

    public DunesFeature() {
        super(Config.CODEC);
    }

    /** How far (blocks) dunes of a given height take to fade out towards water. */
    static int shoreRadius(int maxHeight) {
        return Math.max(4, Math.min(16, 2 * maxHeight));
    }

    /**
     * Water around the chunk, as the terrain makes it (so the answer does not depend on which
     * neighbouring chunks are already decorated): the sea, rivers and lakes from the terrain
     * tiles, and the biome's interdune pools from their own noise.
     *
     * @return water flags for the window {@code [cx - r, cx + 16 + r) x [cz - r, cz + 16 + r)}
     */
    private static boolean[] water(WorldGenLevel level, boolean ours, Config cfg, int cx, int cz, int r) {
        int n = 16 + 2 * r;
        boolean[] wet = new boolean[n * n];
        int sea = level.getSeaLevel();
        LocalTerrainProvider provider = ours ? LocalTerrainProvider.getInstance() : null;
        int size = TerrainDiffusionConfig.tileSize(), shift = Integer.numberOfTrailingZeros(size);
        int tx = Integer.MIN_VALUE, tz = Integer.MIN_VALUE;
        HeightmapData tile = null;
        FastNoiseLite pools = cfg.lakes().isPresent()
                ? ColumnFeatureUtil.simplex(level.getSeed(), cfg.biome().identifier().hashCode(), 3) : null;
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int x = cx - r + i, z = cz - r + j;
                boolean w = false;
                if (provider != null) {
                    int bx = (x >> shift) << shift, bz = (z >> shift) << shift;
                    if (bx != tx || bz != tz) {
                        tx = bx;
                        tz = bz;
                        tile = provider.fetchHeightmap(bz, bx, bz + size, bx + size);
                    }
                    if (tile != null && tile.heightmap != null) {
                        int lx = x - bx, lz = z - bz;
                        w = HeightConverter.convertToMinecraftHeight(tile.heightmap[lz][lx]) - 1 < sea
                                || (tile.water != null && tile.water[lz][lx] != HeightmapData.NO_WATER);
                    }
                } else {
                    w = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1 < sea;
                }
                if (!w && pools != null) {
                    Lakes l = cfg.lakes().get();
                    w = pools.GetNoise(x * l.scale(), z * l.scale()) > l.threshold();
                }
                wet[j * n + i] = w;
            }
        }
        return wet;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config cfg = ctx.config();
        WorldGenLevel level = ctx.level();
        int cx = ctx.origin().getX() & ~15, cz = ctx.origin().getZ() & ~15;
        ColumnFeatureUtil.BiomeGrid grid = new ColumnFeatureUtil.BiomeGrid(level, new BlockPos(cx, 0, cz), cfg.biome(), EDGE_RADIUS);
        if (!grid.any) return false;

        Relief relief = new Relief(level.getSeed(), cfg.biome(), cfg.maxHeight(), cfg.wavelength(), cfg.coverage());
        int r = shoreRadius(cfg.maxHeight()), n = 16 + 2 * r;
        boolean[] wet = water(level, SeaLevelShift.isOurs(ctx.chunkGenerator()), cfg, cx, cz, r);

        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = cx + dx, z = cz + dz;
                if (!grid.inside(x, z)) continue;
                float edge = ColumnFeatureUtil.smoothstep(0.35f, 0.95f, grid.edgeFactor(x, z, EDGE_RADIUS));
                if (edge <= 0f) continue;
                float h = relief.height(x, z) * edge;
                if (h < 0.5f) continue;

                // fade out towards water: distance to the nearest wet column, up to r
                int d2 = (r + 1) * (r + 1);
                for (int j = -r; j <= r && d2 > 0; j++) {
                    int row = (dz + r + j) * n + dx + r;
                    for (int i = -r; i <= r; i++) {
                        int q = i * i + j * j;
                        if (q < d2 && wet[row + i]) d2 = q;
                    }
                }
                float shore = ColumnFeatureUtil.smoothstep(1f, r, (float) Math.sqrt(d2));
                int add = Math.round(h * shore);
                if (add <= 0) continue;

                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (top < level.getSeaLevel()) continue;
                p.set(x, top, z);
                BlockState ground = level.getBlockState(p);
                if (!ground.isSolidRender()) continue;
                // A plant may already stand here: the patches of a neighbouring chunk decorated
                // earlier spill over the border. Lift it onto the dune rather than leave it at the
                // bottom of a one-block pit through the sand.
                p.set(x, top + 1, z);
                BlockState plant = level.getBlockState(p);
                if (!plant.isAir()) {
                    if (!loose(level, p, plant)) continue;
                    for (int k = 1; k <= 2; k++) {
                        p.set(x, top + k, z);
                        if (!loose(level, p, level.getBlockState(p))) break;
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                } else {
                    plant = null;
                }
                int last = 0;
                for (int k = 1; k <= add; k++) {
                    p.set(x, top + k, z);
                    if (!level.getBlockState(p).isAir()) break;
                    level.setBlock(p, cfg.block(), 2);
                    last = k;
                }
                if (last > 0 && cfg.top().isPresent()) {
                    p.set(x, top + last, z);
                    level.setBlock(p, cfg.top().get(), 2);
                }
                if (plant != null) replant(level, p.set(x, top + last + 1, z), plant);
                placed = true;
            }
        }
        return placed;
    }
}

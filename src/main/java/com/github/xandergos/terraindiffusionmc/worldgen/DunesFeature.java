package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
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
 * slope and a short, steep slip face, with sinuous crests. The wind direction
 * drifts slowly across the world, and patches of the biome are left as bare
 * interdune flats ({@code coverage}). Dune height fades towards the biome edge.
 */
public class DunesFeature extends Feature<DunesFeature.Config> {

    public record Config(ResourceKey<Biome> biome, int maxHeight, float wavelength, float coverage, BlockState block,
                         Optional<BlockState> top)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(Config::biome),
                Codec.intRange(1, 32).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.floatRange(4f, 1024f).optionalFieldOf("wavelength", 48f).forGetter(Config::wavelength),
                Codec.floatRange(0f, 1f).optionalFieldOf("coverage", 0.6f).forGetter(Config::coverage),
                BlockState.CODEC.fieldOf("block").forGetter(Config::block),
                // optional surface block for stabilised (vegetated) dunes, e.g. grass over sand
                BlockState.CODEC.optionalFieldOf("top").forGetter(Config::top)
        ).apply(i, Config::new));
    }

    private static final int EDGE_RADIUS = 16;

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

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config cfg = ctx.config();
        WorldGenLevel level = ctx.level();
        int cx = ctx.origin().getX() & ~15, cz = ctx.origin().getZ() & ~15;
        ColumnFeatureUtil.BiomeGrid grid = new ColumnFeatureUtil.BiomeGrid(level, new BlockPos(cx, 0, cz), cfg.biome(), EDGE_RADIUS);
        if (!grid.any) return false;

        int salt = cfg.biome().identifier().hashCode();
        FastNoiseLite wind = ColumnFeatureUtil.simplex(level.getSeed(), salt + 11, 1);
        FastNoiseLite warp = ColumnFeatureUtil.simplex(level.getSeed(), salt + 12, 2);
        FastNoiseLite field = ColumnFeatureUtil.simplex(level.getSeed(), salt + 13, 3);
        float baseAngle = (float) ((level.getSeed() & 0xffff) / 65536.0 * Math.PI * 2.0);
        float wl = cfg.wavelength();

        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = cx + dx, z = cz + dz;
                if (!grid.inside(x, z)) continue;
                float edge = ColumnFeatureUtil.smoothstep(0.35f, 0.95f, grid.edgeFactor(x, z, EDGE_RADIUS));
                if (edge <= 0f) continue;

                // dune field mask: bare flats between dune fields
                float f = field.GetNoise(x / (wl * 6f), z / (wl * 6f)) * 0.5f + 0.5f;
                float lo = 1f - cfg.coverage();
                float mask = ColumnFeatureUtil.smoothstep(lo - 0.12f, lo + 0.12f, f);
                if (mask <= 0f) continue;

                // slowly drifting wind direction, crest-normal coordinate with sinuous warping
                float a = baseAngle + 0.7f * wind.GetNoise(x / 2500f, z / 2500f);
                float ux = (float) Math.cos(a), uz = (float) Math.sin(a);
                float along = x * ux + z * uz;
                float across = -x * uz + z * ux;
                float w = warp.GetNoise(across / (wl * 2.2f), along / (wl * 3f)) * wl * 0.45f;
                float phase = (along + w) / wl;
                phase -= (float) Math.floor(phase);
                // asymmetric profile: windward 0..0.72 rising, slip face 0.72..1 falling
                float prof = phase < 0.72f ? phase / 0.72f : (1f - phase) / 0.28f;
                prof = prof * prof * (3f - 2f * prof);
                // crest height varies along the crest line
                float crest = 0.65f + 0.35f * field.GetNoise(across / (wl * 1.5f) + 100f, along / (wl * 1.5f));

                int add = Math.round(cfg.maxHeight() * prof * crest * mask * edge);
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

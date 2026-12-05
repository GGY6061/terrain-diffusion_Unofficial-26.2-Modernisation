package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.Optional;

/**
 * Shallow pools, bog pools, flood sheets and meandering creeks sunk one or two
 * blocks into flat ground. A column only becomes water when the blocks around
 * and under the water are solid (or water), so the water is always contained
 * and never spills down a slope or into a cave. With {@code ridged=true} the noise is folded into narrow
 * winding channels (tidal creeks, braided backwaters).
 */
public class SurfacePoolsFeature extends Feature<SurfacePoolsFeature.Config> {

    public record Config(ResourceKey<Biome> biome, float threshold, float scale, int depth, boolean ridged,
                         BlockState fluid, BlockStateProvider bed, Optional<BlockStateProvider> edge,
                         Optional<BlockStateProvider> surfacePlant, float surfacePlantChance)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(Config::biome),
                Codec.FLOAT.fieldOf("threshold").forGetter(Config::threshold),
                Codec.FLOAT.optionalFieldOf("scale", 0.035f).forGetter(Config::scale),
                Codec.intRange(1, 4).optionalFieldOf("depth", 1).forGetter(Config::depth),
                Codec.BOOL.optionalFieldOf("ridged", false).forGetter(Config::ridged),
                BlockState.CODEC.fieldOf("fluid").forGetter(Config::fluid),
                BlockStateProvider.CODEC.fieldOf("bed").forGetter(Config::bed),
                BlockStateProvider.CODEC.optionalFieldOf("edge").forGetter(Config::edge),
                BlockStateProvider.CODEC.optionalFieldOf("surface_plant").forGetter(Config::surfacePlant),
                Codec.FLOAT.optionalFieldOf("surface_plant_chance", 0f).forGetter(Config::surfacePlantChance)
        ).apply(i, Config::new));
    }

    public SurfacePoolsFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config cfg = ctx.config();
        WorldGenLevel level = ctx.level();
        BlockPos origin = ctx.origin();
        int cx = origin.getX() & ~15, cz = origin.getZ() & ~15;
        ColumnFeatureUtil.BiomeGrid grid = new ColumnFeatureUtil.BiomeGrid(level, new BlockPos(cx, 0, cz), cfg.biome(), 4);
        if (!grid.any) return false;

        FastNoiseLite noise = ColumnFeatureUtil.simplex(level.getSeed(), cfg.biome().identifier().hashCode(), 3);
        // pool mask for the chunk plus a one-block border (needed for edges)
        int S = 18;
        boolean[] pool = new boolean[S * S];
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        int[] top = new int[S * S];
        for (int dz = -1; dz <= 16; dz++) {
            for (int dx = -1; dx <= 16; dx++) {
                int x = cx + dx, z = cz + dz;
                int k = (dz + 1) * S + (dx + 1);
                int h = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                top[k] = h;
                if (!grid.inside(x, z)) continue;
                float n = noise.GetNoise(x * cfg.scale(), z * cfg.scale());
                float v = cfg.ridged() ? 1f - 12f * Math.abs(n) : n;
                if (v <= cfg.threshold()) continue;
                if (!contained(level, probe, x, z, h, cfg.depth())) continue;
                pool[k] = true;
            }
        }

        RandomSource random = ctx.random();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int k = (dz + 1) * S + (dx + 1);
                int x = cx + dx, z = cz + dz;
                int h = top[k];
                if (pool[k]) {
                    for (int d = 0; d < cfg.depth(); d++) {
                        p.set(x, h - d, z);
                        level.setBlock(p, cfg.fluid(), 2);
                    }
                    p.set(x, h - cfg.depth(), z);
                    BlockState below = level.getBlockState(p);
                    if (!below.isAir() && below.getFluidState().isEmpty()) {
                        level.setBlock(p, cfg.bed().getState(level, random, p), 2);
                    }
                    // clear plants that were standing on the replaced block
                    p.set(x, h + 1, z);
                    BlockState above = level.getBlockState(p);
                    if (!above.isAir() && above.canBeReplaced()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    if (cfg.surfacePlant().isPresent() && random.nextFloat() < cfg.surfacePlantChance()) {
                        p.set(x, h + 1, z);
                        if (level.getBlockState(p).isAir()) {
                            level.setBlock(p, cfg.surfacePlant().get().getState(level, random, p), 2);
                        }
                    }
                    placed = true;
                } else if (cfg.edge().isPresent() && grid.inside(x, z)) {
                    boolean nearPool = pool[k - 1] || pool[k + 1] || pool[k - S] || pool[k + S];
                    if (nearPool) {
                        p.set(x, h, z);
                        BlockState st = level.getBlockState(p);
                        if (!st.isAir() && st.getFluidState().isEmpty() && st.isSolidRender()) {
                            level.setBlock(p, cfg.edge().get().getState(level, random, p), 2);
                        }
                    }
                }
            }
        }
        return placed;
    }

    /**
     * True when water from {@code h - depth + 1} up to {@code h} stays put: the
     * column's own top block is solid ground (not leaves of an overhanging
     * canopy), the block under the water is solid, and every side neighbour
     * at those levels is solid or already water.
     */
    private static boolean contained(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int h, int depth) {
        if (!solid(level.getBlockState(p.set(x, h, z)))) return false;
        if (!holds(level.getBlockState(p.set(x, h - depth, z)))) return false;
        for (int d = 0; d < depth; d++) {
            int y = h - d;
            if (!holds(level.getBlockState(p.set(x + 1, y, z)))
                    || !holds(level.getBlockState(p.set(x - 1, y, z)))
                    || !holds(level.getBlockState(p.set(x, y, z + 1)))
                    || !holds(level.getBlockState(p.set(x, y, z - 1)))) return false;
        }
        return true;
    }

    private static boolean solid(BlockState st) {
        return st.blocksMotion() && !st.is(BlockTags.LEAVES) && st.getFluidState().isEmpty();
    }

    private static boolean holds(BlockState st) {
        return solid(st) || st.getFluidState().is(FluidTags.WATER);
    }
}

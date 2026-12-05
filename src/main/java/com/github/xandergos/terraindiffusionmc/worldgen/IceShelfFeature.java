package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A floating ice shelf: a flat slab of glacier ice over the sea with a few
 * blocks of freeboard and a deeper keel (roughly 1:2 above/below at Minecraft
 * scale), snow on top, blue ice at the base, shallow crevasse lines across the
 * surface, and a sheer ice front where the biome meets open water.
 */
public class IceShelfFeature extends Feature<IceShelfFeature.Config> {

    public record Config(ResourceKey<Biome> biome, BlockState top, BlockState body, BlockState base,
                         int minAbove, int maxAbove, int below) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(Config::biome),
                BlockState.CODEC.fieldOf("top").forGetter(Config::top),
                BlockState.CODEC.fieldOf("body").forGetter(Config::body),
                BlockState.CODEC.fieldOf("base").forGetter(Config::base),
                Codec.intRange(0, 32).optionalFieldOf("min_above", 2).forGetter(Config::minAbove),
                Codec.intRange(0, 32).optionalFieldOf("max_above", 6).forGetter(Config::maxAbove),
                Codec.intRange(1, 64).optionalFieldOf("below", 6).forGetter(Config::below)
        ).apply(i, Config::new));
    }

    public IceShelfFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config cfg = ctx.config();
        WorldGenLevel level = ctx.level();
        int cx = ctx.origin().getX() & ~15, cz = ctx.origin().getZ() & ~15;
        ColumnFeatureUtil.BiomeGrid grid = new ColumnFeatureUtil.BiomeGrid(level, new BlockPos(cx, 0, cz), cfg.biome(), 8);
        if (!grid.any) return false;

        int salt = cfg.biome().identifier().hashCode();
        FastNoiseLite thick = ColumnFeatureUtil.simplex(level.getSeed(), salt + 21, 3);
        FastNoiseLite crev = ColumnFeatureUtil.simplex(level.getSeed(), salt + 22, 1);
        int sea = level.getSeaLevel();
        int range = Math.max(0, cfg.maxAbove() - cfg.minAbove());

        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = cx + dx, z = cz + dz;
                if (!grid.inside(x, z)) continue;
                int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (floor >= sea) continue;  // grounded / land: leave to the surface rules

                float t = thick.GetNoise(x / 220f, z / 220f) * 0.5f + 0.5f;
                // thinning towards the seaward front
                float e = ColumnFeatureUtil.smoothstep(0.2f, 0.8f, grid.edgeFactor(x, z, 8));
                int above = cfg.minAbove() + Math.round(range * t * (0.5f + 0.5f * e));
                int below = Math.max(1, Math.round(cfg.below() * (above + 1f) / (cfg.maxAbove() + 1f)));

                // crevasses: thin ridged lines cutting 1-3 blocks into the top
                float c = 1f - Math.abs(crev.GetNoise(x / 90f, z / 30f)) * 18f;
                int cut = c > 0 ? 1 + Math.round(2 * c) : 0;

                int yTop = sea + above;
                int ySurf = cut > 0 ? Math.max(sea, yTop - cut) : yTop;
                int yBase = Math.max(floor + 1, sea - below);
                for (int y = yBase; y <= ySurf; y++) {
                    p.set(x, y, z);
                    BlockState cur = level.getBlockState(p);
                    if (!cur.isAir() && cur.getFluidState().isEmpty()) continue;
                    BlockState st;
                    if (y == ySurf && cut == 0 && y > sea) st = cfg.top();       // snow cover
                    else if (y < yBase + 2) st = cfg.base();                     // blue basal ice
                    else st = cfg.body();                                        // glacier ice (bare in crevasses)
                    level.setBlock(p, st, 2);
                    placed = true;
                }
            }
        }
        return placed;
    }
}

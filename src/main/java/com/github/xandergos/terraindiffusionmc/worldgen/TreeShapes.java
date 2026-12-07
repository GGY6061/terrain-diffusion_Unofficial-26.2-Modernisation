package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.world.WorldDecor;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Shared work of the hand-built tree features ({@link PalmFeature}, {@link CypressFeature}): collecting
 * the blocks of a tree before anything is placed (so a tree that does not fit is not placed at all),
 * leaf distances that let the crown decay like a vanilla tree's when its trunk is cut, the site rules
 * shared with vanilla trees ({@link TreeSite}), and the
 * gate that places the tree's previous form in worlds made before decor version 1.
 */
final class TreeShapes {
    static final TagKey<Block> SOIL = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath("terrain-diffusion-mc", "tree_soil"));
    static final Codec<List<ResourceKey<Biome>>> BIOMES = ResourceKey.codec(Registries.BIOME).listOf();

    private TreeShapes() {
    }

    /** Whether a tree block may go here (air, plants, leaves, snow; water only if {@code water}). */
    static boolean replaceable(BlockState s, boolean water) {
        if (s.isAir() || s.is(BlockTags.LEAVES) || s.is(BlockTags.REPLACEABLE_BY_TREES)) return !s.is(Blocks.WATER) || water;
        return water && s.is(Blocks.WATER);
    }

    /**
     * For old worlds: places the legacy configured feature exactly as the placed feature did before this
     * feature replaced it (the same random source, the same soil test), or nothing.
     *
     * @return null when the new tree should be built
     */
    static Boolean legacy(FeaturePlaceContext<?> ctx, Optional<Holder<ConfiguredFeature<?, ?>>> legacy) {
        if (WorldDecor.newTrees()) return null;
        if (legacy.isEmpty()) return false;
        return legacy.get().value().place(ctx.level(), ctx.chunkGenerator(), ctx.random(), ctx.origin());
    }

    /**
     * Whether the tree may stand here: not in a river's channel or on its bars, not on steep or rocky
     * ground ({@link TreeSite}, as TreeFeatureMixin for vanilla trees).
     */
    static boolean siteOk(FeaturePlaceContext<?> ctx) {
        return !TreeSite.blocked(ctx.level(), ctx.chunkGenerator(), ctx.origin());
    }

    /** Whether one of the biomes lies within {@code radius} blocks (biome source only, no chunk read). */
    static boolean near(WorldGenLevel level, BlockPos o, List<ResourceKey<Biome>> biomes, int radius) {
        int qy = QuartPos.fromBlock(o.getY());
        for (int r = 0; r <= radius; r += Math.max(4, radius / 3)) {
            for (int a = 0; a < (r == 0 ? 1 : 8); a++) {
                double ang = a * Math.PI / 4;
                int x = o.getX() + (int) Math.round(r * Math.cos(ang)), z = o.getZ() + (int) Math.round(r * Math.sin(ang));
                Holder<Biome> h = level.getUncachedNoiseBiome(QuartPos.fromBlock(x), qy, QuartPos.fromBlock(z));
                for (ResourceKey<Biome> k : biomes) if (h.is(k)) return true;
            }
        }
        return false;
    }

    /**
     * The horizontal direction (dx, dz) towards the nearest open water at the ground's level within
     * {@code range} blocks, or null.
     */
    static int[] towardsWater(WorldGenLevel level, BlockPos o, int range) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int d = 2; d <= range; d++) {
            for (int a = 0; a < 8; a++) {
                int dx = a == 0 || a == 1 || a == 7 ? 1 : a == 3 || a == 4 || a == 5 ? -1 : 0;
                int dz = a == 1 || a == 2 || a == 3 ? 1 : a == 5 || a == 6 || a == 7 ? -1 : 0;
                for (int dy = -2; dy <= 0; dy++) {
                    if (level.getBlockState(p.set(o.getX() + dx * d, o.getY() + dy, o.getZ() + dz * d)).is(Blocks.WATER)) {
                        return new int[]{dx, dz};
                    }
                }
            }
        }
        return null;
    }

    /** Blocks of one tree, gathered first and placed together. */
    static final class Build {
        final Map<BlockPos, BlockState> logs = new HashMap<>();
        final Map<BlockPos, BlockState> leaves = new HashMap<>();
        final Map<BlockPos, BlockState> extra = new HashMap<>();
        final WorldGenLevel level;
        final boolean water;

        Build(WorldGenLevel level, boolean water) {
            this.level = level;
            this.water = water;
        }

        boolean log(BlockPos p, BlockState s) {
            p = p.immutable();
            leaves.remove(p);
            if (!logs.containsKey(p) && !replaceable(level.getBlockState(p), water)) return false;
            logs.put(p, s);
            return true;
        }

        void leaf(BlockPos p, BlockState s) {
            p = p.immutable();
            if (logs.containsKey(p) || leaves.containsKey(p)) return;
            if (!replaceable(level.getBlockState(p), false)) return;
            leaves.put(p, s);
        }

        void extra(BlockPos p, BlockState s) {
            p = p.immutable();
            if (logs.containsKey(p) || leaves.containsKey(p) || !level.getBlockState(p).isAir()) return;
            extra.put(p, s);
        }

        /** Places everything; leaves get their real distance to a log (none beyond decay range). */
        void place() {
            for (Map.Entry<BlockPos, BlockState> e : logs.entrySet()) level.setBlock(e.getKey(), e.getValue(), 19);
            Map<BlockPos, Integer> dist = new HashMap<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            for (BlockPos p : logs.keySet()) {
                dist.put(p, 0);
                queue.add(p);
            }
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                int d = dist.get(p);
                if (d >= LeavesBlock.DECAY_DISTANCE) continue;
                for (Direction dir : Direction.values()) {
                    BlockPos n = p.relative(dir);
                    if (leaves.containsKey(n) && !dist.containsKey(n)) {
                        dist.put(n, d + 1);
                        queue.add(n);
                    }
                }
            }
            for (Map.Entry<BlockPos, BlockState> e : leaves.entrySet()) {
                BlockState s = e.getValue();
                Integer d = dist.get(e.getKey());
                if (s.hasProperty(LeavesBlock.DISTANCE)) {
                    // beyond decay range a leaf would have to be persistent and would float on when the
                    // trunk is cut: such leaves are left out (the shapes keep them rare: frond tips)
                    if (d == null || d >= LeavesBlock.DECAY_DISTANCE) continue;
                    s = s.setValue(LeavesBlock.DISTANCE, d).setValue(LeavesBlock.PERSISTENT, false);
                }
                if (s.hasProperty(LeavesBlock.WATERLOGGED)) s = s.setValue(LeavesBlock.WATERLOGGED, false);
                level.setBlock(e.getKey(), s, 19);
            }
            for (Map.Entry<BlockPos, BlockState> e : extra.entrySet()) level.setBlock(e.getKey(), e.getValue(), 19);
        }
    }
}

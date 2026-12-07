package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.world.RiverWater;
import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Where no tree may stand in a Terrain Diffusion world: in a river's channel or on its bars, on ground
 * steeper than {@link #MAX_SLOPE} (about 42 degrees), or where at least {@link #MAX_ROCK} of the 24
 * columns within two blocks are bare rock.
 *
 * <p>Steep slopes show their bare rock (the {@code slope} surface rule), but the small steps of soil left
 * between the rock are still grass, and trees took root on them all over cliffs and mountainsides. Used by
 * {@code TreeFeatureMixin} for vanilla-type trees and by the hand-built trees ({@link TreeShapes#siteOk}).
 */
public final class TreeSite {
    /** Rise over run above which no tree stands. */
    private static final float MAX_SLOPE = 0.9f;
    /** Rocky columns around a tree (of 24) from which it is not placed. */
    private static final int MAX_ROCK = 4;

    private TreeSite() {
    }

    /** Whether a tree rooted at {@code origin} must not be placed. */
    public static boolean blocked(WorldGenLevel level, ChunkGenerator generator, BlockPos origin) {
        if (!SeaLevelShift.isOurs(generator)) return false;
        if (RiverWater.inChannel(origin.getX(), origin.getZ())) return true;
        if (TDSurfaceRules.SlopeRuleSource.slopeAt(origin.getX(), origin.getZ()) >= MAX_SLOPE) return true;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int rock = 0;
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (dx == 0 && dz == 0) continue;
                int x = origin.getX() + dx, z = origin.getZ() + dz;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (isRock(level.getBlockState(p.set(x, top, z))) && ++rock >= MAX_ROCK) return true;
            }
        }
        return false;
    }

    /** Bare rock as the slope rule lays it (not gravel, sand or boulders, which trees grow beside). */
    private static boolean isRock(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA)
                || s.is(Blocks.CALCITE) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT)
                || s.is(Blocks.BLACKSTONE) || s.is(Blocks.COBBLESTONE)
                || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(Blocks.SMOOTH_SANDSTONE) || s.is(Blocks.SMOOTH_RED_SANDSTONE)
                || s.is(Blocks.PACKED_ICE) || s.is(Blocks.BLUE_ICE);
    }
}

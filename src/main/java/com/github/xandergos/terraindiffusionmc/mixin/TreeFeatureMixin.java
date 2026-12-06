package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import com.github.xandergos.terraindiffusionmc.worldgen.TDSurfaceRules;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No trees on steep, rocky ground in Terrain Diffusion worlds, nor in river channels and on
 * their bars.
 *
 * <p>Steep slopes show their bare rock (the {@code slope} surface rule), but the small steps of
 * soil left between the rock are still grass, and trees took root on them all over cliffs and
 * mountainsides. Here a tree is not placed where the ground is steeper than
 * {@link #MAX_SLOPE} (about 42 degrees), or where at least {@link #MAX_ROCK} of the 24 columns
 * around it within two blocks are bare rock.
 */
@Mixin(TreeFeature.class)
public class TreeFeatureMixin {
    /** Rise over run above which no tree stands. */
    private static final float MAX_SLOPE = 0.9f;
    /** Rocky columns around a tree (of 24) from which it is not placed. */
    private static final int MAX_ROCK = 4;

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void terrainDiffusionMc$notOnRock(FeaturePlaceContext<TreeConfiguration> context,
                                              CallbackInfoReturnable<Boolean> cir) {
        if (!SeaLevelShift.isOurs(context.chunkGenerator())) return;
        BlockPos origin = context.origin();
        // nor on a river's bars or in its channel
        if (com.github.xandergos.terraindiffusionmc.world.RiverWater.inChannel(origin.getX(), origin.getZ())) {
            cir.setReturnValue(false);
            return;
        }
        if (TDSurfaceRules.SlopeRuleSource.slopeAt(origin.getX(), origin.getZ()) >= MAX_SLOPE) {
            cir.setReturnValue(false);
            return;
        }
        WorldGenLevel level = context.level();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int rock = 0;
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (dx == 0 && dz == 0) continue;
                int x = origin.getX() + dx, z = origin.getZ() + dz;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (isRock(level.getBlockState(p.set(x, top, z))) && ++rock >= MAX_ROCK) {
                    cir.setReturnValue(false);
                    return;
                }
            }
        }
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

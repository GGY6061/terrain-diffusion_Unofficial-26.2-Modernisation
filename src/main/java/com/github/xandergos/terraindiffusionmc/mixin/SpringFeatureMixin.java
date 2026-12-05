package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.CaveRoof;
import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.SpringFeature;
import net.minecraft.world.level.levelgen.feature.configurations.SpringConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No water or lava springs out of hillsides and cliffs in Terrain Diffusion worlds.
 *
 * <p>Vanilla's springs fill a block of rock wall that has one open side, at any height. On this
 * terrain's tall cliffs and steep mountainsides that open side is very often the outside air, so
 * a single source block pours down the slope and floods it. Here a spring is placed only when its
 * opening lies well underground: in a cave at least {@link CaveRoof#ROOF} blocks below the surface
 * of its column, as caves themselves are kept.
 */
@Mixin(SpringFeature.class)
public class SpringFeatureMixin {
    private static final Direction[] OPENINGS = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH, Direction.DOWN};

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void terrainDiffusionMc$onlyUnderground(FeaturePlaceContext<SpringConfiguration> context,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (!SeaLevelShift.isOurs(context.chunkGenerator())) return;
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        for (Direction d : OPENINGS) {
            BlockPos open = origin.relative(d);
            if (!level.isEmptyBlock(open)) continue;
            // the first free block above the column's top: at or below the opening means open sky
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, open.getX(), open.getZ());
            if (open.getY() >= surface - CaveRoof.ROOF) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}

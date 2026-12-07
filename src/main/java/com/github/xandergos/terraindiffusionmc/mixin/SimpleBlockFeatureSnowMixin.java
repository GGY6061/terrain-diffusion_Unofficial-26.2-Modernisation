package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import com.github.xandergos.terraindiffusionmc.worldgen.SnowSlope;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Scattered snow layers ({@code plant/snow_layer} in the {@code snow_patch} features) are not placed on
 * steep ground in Terrain Diffusion worlds ({@link SnowSlope}). The block state is drawn before this check,
 * so the feature's randomness is unchanged. Verified against 26.2: {@code SimpleBlockFeature.place} calls
 * {@code BlockState.canSurvive(LevelReader, BlockPos)} once.
 */
@Mixin(SimpleBlockFeature.class)
public class SimpleBlockFeatureSnowMixin {
    @Redirect(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;canSurvive(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean terrainDiffusion$noSnowOnSteep(BlockState state, LevelReader level, BlockPos pos,
                                                   FeaturePlaceContext<SimpleBlockConfiguration> context) {
        if (!state.canSurvive(level, pos)) return false;
        return !(state.is(Blocks.SNOW) && SeaLevelShift.isOurs(context.chunkGenerator())
                && SnowSlope.tooSteepTerrain(pos.getX(), pos.getZ()));
    }
}

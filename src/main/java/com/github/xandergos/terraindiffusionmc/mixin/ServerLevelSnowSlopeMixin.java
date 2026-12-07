package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.worldgen.SnowSlope;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Falling snow does not settle on steep ground in Terrain Diffusion worlds ({@link SnowSlope}): no new
 * snow layer there and existing layers do not grow. Water still freezes and cauldrons still fill.
 * Verified against 26.2: {@code ServerLevel.tickPrecipitation(BlockPos)} calls
 * {@code Biome.shouldSnow(LevelReader, BlockPos)} once.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelSnowSlopeMixin {
    @Redirect(method = "tickPrecipitation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean terrainDiffusion$noSnowOnSteep(Biome biome, LevelReader level, BlockPos pos) {
        if (!biome.shouldSnow(level, pos)) return false;
        return !SnowSlope.tooSteepInWorld((ServerLevel) (Object) this, pos);
    }
}

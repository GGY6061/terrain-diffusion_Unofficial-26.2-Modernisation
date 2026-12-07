package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import com.github.xandergos.terraindiffusionmc.worldgen.SnowSlope;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * {@code freeze_top_layer} lays no snow on steep ground in Terrain Diffusion worlds ({@link SnowSlope}); the
 * ground below then also stays un-snowy. Water still freezes. Reads only the column's own slope (from the
 * Terrain Diffusion heightmap, not the chunk), so it is chunk-local. Verified against 26.2:
 * {@code SnowAndFreezeFeature.place(FeaturePlaceContext)} calls {@code Biome.shouldSnow(LevelReader, BlockPos)} once.
 */
@Mixin(SnowAndFreezeFeature.class)
public class SnowAndFreezeFeatureMixin {
    @Redirect(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean terrainDiffusion$noSnowOnSteep(Biome biome, LevelReader level, BlockPos pos,
                                                   FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!biome.shouldSnow(level, pos)) return false;
        return !(SeaLevelShift.isOurs(context.chunkGenerator()) && SnowSlope.tooSteepTerrain(pos.getX(), pos.getZ()));
    }
}

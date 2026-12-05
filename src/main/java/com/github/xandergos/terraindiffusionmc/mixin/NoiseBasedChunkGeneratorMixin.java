package com.github.xandergos.terraindiffusionmc.mixin;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla fills every open space below {@code min(-54, seaLevel)} with lava. With the sea
 * lowered below Y -54 (Terrain Diffusion scales 7 and 8) that would turn the deep ocean into
 * lava. For such settings, water fills up to the sea level and lava only the bottom 10
 * blocks of the world, as vanilla does relative to its own floor.
 */
@Mixin(NoiseBasedChunkGenerator.class)
public class NoiseBasedChunkGeneratorMixin {
    @Inject(method = "createFluidPicker", at = @At("HEAD"), cancellable = true)
    private static void terrainDiffusionMc$lowSeaFluids(NoiseGeneratorSettings settings,
                                                        CallbackInfoReturnable<Aquifer.FluidPicker> cir) {
        int sea = settings.seaLevel();
        if (sea >= -54) {
            return;
        }
        int lavaLevel = settings.noiseSettings().minY() + 10;
        Aquifer.FluidStatus lava = new Aquifer.FluidStatus(lavaLevel, Blocks.LAVA.defaultBlockState());
        Aquifer.FluidStatus water = new Aquifer.FluidStatus(sea, settings.defaultFluid());
        cir.setReturnValue((x, y, z) -> y < lavaLevel ? lava : water);
    }
}

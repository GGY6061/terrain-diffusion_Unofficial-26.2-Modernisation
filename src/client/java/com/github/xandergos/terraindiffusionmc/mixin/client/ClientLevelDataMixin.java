package com.github.xandergos.terraindiffusionmc.mixin.client;

import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The sky below the horizon turns dark when the camera is under Y 63, which assumes a sea
 * level of 63. In Terrain Diffusion worlds at scale 7 or 8 the sea is lower, so the horizon
 * follows it; otherwise standing on a lowland would show a black lower sky.
 */
@Mixin(ClientLevel.ClientLevelData.class)
public class ClientLevelDataMixin {
    @Inject(method = "getHorizonHeight", at = @At("RETURN"), cancellable = true)
    private void terrainDiffusionMc$horizonAtSeaLevel(LevelHeightAccessor level, CallbackInfoReturnable<Double> cir) {
        if (!(level instanceof ClientLevel clientLevel) || cir.getReturnValueD() != 63.0) {
            return;
        }
        clientLevel.dimensionTypeRegistration().unwrapKey().ifPresent(key -> {
            String path = key.identifier().getPath();
            if ("terrain-diffusion-mc".equals(key.identifier().getNamespace())
                    && path.startsWith("terrain_diffusion_scale_")) {
                try {
                    int scale = Integer.parseInt(path.substring("terrain_diffusion_scale_".length()));
                    cir.setReturnValue((double) HeightConverter.defaultSeaLevelForScale(scale));
                } catch (NumberFormatException ignored) {
                    // not a numbered scale type
                }
            }
        });
    }
}

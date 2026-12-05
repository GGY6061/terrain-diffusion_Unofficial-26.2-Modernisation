package com.github.xandergos.terraindiffusionmc.mixin.client;

import com.github.xandergos.terraindiffusionmc.weather.ClientWeather;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Under regional weather the clouds drift with the wind where the player is, instead of always
 * westward. Verified against 26.2: {@code public void render(int, CloudStatus, float, int, Vec3,
 * long, float)}, which offsets the camera position by the game time to scroll the cloud layer.
 */
@Mixin(CloudRenderer.class)
public abstract class CloudRendererMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true)
    private Vec3 terrainDiffusion$windDrift(Vec3 camera) {
        if (!ClientWeather.active()) return camera;
        // the cloud layer is read at camera + offset: moving it with the wind moves the offset against it
        return camera.add(-ClientWeather.cloudX(1f), 0, -ClientWeather.cloudZ(1f));
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true)
    private long terrainDiffusion$noFixedDrift(long gameTime) {
        return ClientWeather.active() ? 0L : gameTime;
    }
}

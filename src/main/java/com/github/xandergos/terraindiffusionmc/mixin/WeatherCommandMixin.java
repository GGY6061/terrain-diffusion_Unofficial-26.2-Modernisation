package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.weather.WeatherService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets {@code /weather clear|rain|thunder} override the regional weather everywhere for the
 * command's duration. Verified against 26.2: {@code public void setWeatherParameters(int, int,
 * boolean, boolean)} on {@link MinecraftServer}, called by the weather command.
 */
@Mixin(MinecraftServer.class)
public abstract class WeatherCommandMixin {
    @Inject(method = "setWeatherParameters", at = @At("HEAD"))
    private void terrainDiffusion$override(int clearTime, int rainTime, boolean raining, boolean thundering,
                                           CallbackInfo ci) {
        ServerLevel overworld = ((MinecraftServer) (Object) this).overworld();
        if (overworld != null && WeatherService.governs(overworld)) {
            WeatherService.override(clearTime, rainTime, raining, thundering, overworld.getGameTime());
        }
    }
}

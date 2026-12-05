package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.weather.WeatherService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Regional weather on the server: snow settles and lightning strikes where the weather of that
 * place calls for it, and vanilla's world-wide weather cycle is set aside (a {@code /weather}
 * command still applies everywhere for its duration). Verified against 26.2:
 * {@code public void tickPrecipitation(BlockPos)}, {@code public void tickThunder(LevelChunk)} and
 * {@code private void advanceWeatherCycle()}.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelWeatherMixin {
    @Redirect(method = "tickPrecipitation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;isRaining()Z"))
    private boolean terrainDiffusion$snowHere(ServerLevel self, BlockPos pos) {
        if (WeatherService.governs(self)) return WeatherService.rainingAt(self, pos);
        return self.isRaining();
    }

    @Redirect(method = "tickThunder", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;isRaining()Z"))
    private boolean terrainDiffusion$stormRain(ServerLevel self, LevelChunk chunk) {
        if (WeatherService.governs(self)) return stormOver(self, chunk);
        return self.isRaining();
    }

    @Redirect(method = "tickThunder", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;isThundering()Z"))
    private boolean terrainDiffusion$storm(ServerLevel self, LevelChunk chunk) {
        if (WeatherService.governs(self)) return stormOver(self, chunk);
        return self.isThundering();
    }

    private static boolean stormOver(ServerLevel level, LevelChunk chunk) {
        ChunkPos p = chunk.getPos();
        return WeatherService.thunderAt(level, p.getMinBlockX() + 8, p.getMinBlockZ() + 8);
    }

    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void terrainDiffusion$regionalWeather(CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (!WeatherService.governs(self)) return;
        self.setRainLevel(WeatherService.worldwideRain(self.getGameTime()));
        self.setThunderLevel(WeatherService.worldwideThunder(self.getGameTime()));
        ci.cancel();
    }
}

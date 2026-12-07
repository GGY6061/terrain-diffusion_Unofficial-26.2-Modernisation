package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.weather.ClientWeather;
import com.github.xandergos.terraindiffusionmc.weather.WeatherService;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Regional weather in a Terrain Diffusion overworld: whether it rains at a place is asked of the
 * weather there, and the client's sky, rain and thunder follow the weather around the player.
 * The client's rain level is 0 wherever nothing falls ({@link ClientWeather#shownRain}): shader
 * packs dry the ground from it (Iris' {@code wetness}), so a faint tail of the weather's rain
 * field must not read as rain.
 * Verified against 26.2: {@code public float getRainLevel(float)}, {@code getThunderLevel(float)}
 * and {@code public Biome.Precipitation precipitationAt(BlockPos)}, which begins with
 * {@code isRaining()}.
 */
@Mixin(Level.class)
public abstract class LevelWeatherMixin {
    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void terrainDiffusion$localRain(float partialTick, CallbackInfoReturnable<Float> cir) {
        Level self = (Level) (Object) this;
        if (self.isClientSide() && ClientWeather.active() && self.dimension() == Level.OVERWORLD) {
            cir.setReturnValue(ClientWeather.shownRain(partialTick));
        }
    }

    /** The client's "is it raining here": the same threshold the server uses for rain at a place. */
    @Inject(method = "isRaining", at = @At("HEAD"), cancellable = true)
    private void terrainDiffusion$rainingHereClient(CallbackInfoReturnable<Boolean> cir) {
        Level self = (Level) (Object) this;
        if (self.isClientSide() && ClientWeather.active() && self.dimension() == Level.OVERWORLD) {
            cir.setReturnValue(ClientWeather.raining());
        }
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void terrainDiffusion$localThunder(float partialTick, CallbackInfoReturnable<Float> cir) {
        Level self = (Level) (Object) this;
        if (self.isClientSide() && ClientWeather.active() && self.dimension() == Level.OVERWORLD) {
            cir.setReturnValue(ClientWeather.thunder(partialTick) * ClientWeather.shownRain(partialTick));
        }
    }

    @Redirect(method = "precipitationAt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;isRaining()Z"))
    private boolean terrainDiffusion$rainingHere(Level self, BlockPos pos) {
        if (WeatherService.governs(self)) return WeatherService.rainingAt(self, pos);
        return self.isRaining();
    }
}

package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.weather.ClientWeather;
import com.github.xandergos.terraindiffusionmc.weather.WeatherService;
import com.github.xandergos.terraindiffusionmc.worldgen.TDBiomeMembership;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Altitude and precipitation tweaks for tall Terrain Diffusion worlds.
 *
 * <ul>
 *   <li>For the mod's own biomes, vanilla's altitude cooling is switched off:
 *   the classifier already picks alpine, subalpine and glacier biomes from
 *   elevation and a real lapse rate, so cooling a second time would bury
 *   temperate valleys and mid slopes in snow. Snow, ice and rain then follow
 *   the biome's own temperature (including the {@code frozen} modifier).</li>
 *   <li>For every other biome the old behaviour stays: biomes with a base
 *   temperature of at least 0.15 get rain rather than altitude snow.</li>
 *   <li>Regional weather (see {@code WeatherService}) shifts the temperature of the mod's
 *   biomes, so the snow line rises in warm spells and falls in cold ones.</li>
 * </ul>
 * Verified against 26.2: {@code private float getHeightAdjustedTemperature(BlockPos, int)},
 * {@code private float getTemperature(BlockPos, int)}
 * and {@code public Biome.Precipitation getPrecipitationAt(BlockPos, int)}.
 */
@Mixin(Biome.class)
public abstract class BiomeMixin {
    private static final int LOW_ALTITUDE_Y = -2048;

    @Shadow
    public abstract float getBaseTemperature();

    @Shadow
    public abstract boolean hasPrecipitation();

    /**
     * For the mod's biomes, evaluate the temperature as if at a low altitude:
     * the temperature modifier (frozen oceans) still applies, the lapse rate does not.
     */
    @ModifyVariable(method = "getHeightAdjustedTemperature", at = @At("HEAD"), argsOnly = true)
    private BlockPos terrainDiffusion$noAltitudeCooling(BlockPos pos) {
        if (TDBiomeMembership.contains((Biome) (Object) this)) {
            return new BlockPos(pos.getX(), LOW_ALTITUDE_Y, pos.getZ());
        }
        return pos;
    }

    /**
     * Today's weather moves the snow line of the mod's biomes: warm and cold spells, rain-cooled
     * air and the day-night swing shift the temperature (on the server for snow cover and ice,
     * on the client for whether the player sees rain or snow; never during world generation).
     * Added after the per-position cache, so cached values stay the climate's own.
     */
    @Inject(method = "getTemperature", at = @At("RETURN"), cancellable = true)
    private void terrainDiffusion$weather(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
        float shift;
        if (WeatherService.onServerThread()) shift = WeatherService.temperatureShift(pos);
        else if (ClientWeather.onClientThread()) shift = ClientWeather.temperatureShift();
        else return;
        if (shift != 0f && TDBiomeMembership.contains((Biome) (Object) this)) {
            cir.setReturnValue(cir.getReturnValueF() + shift);
        }
    }

    @Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true)
    private void preventHighAltitudeSnow(BlockPos pos, int seaLevel, CallbackInfoReturnable<Biome.Precipitation> cir) {
        if (!this.hasPrecipitation()) {
            cir.setReturnValue(Biome.Precipitation.NONE);
            return;
        }
        if (TDBiomeMembership.contains((Biome) (Object) this)) {
            return;  // vanilla now sees the un-cooled temperature, so let it decide rain vs snow
        }
        // Base temperature >= 0.15 means this is NOT a snowy biome.
        if (this.getBaseTemperature() >= 0.15F) {
            cir.setReturnValue(Biome.Precipitation.RAIN);
        }
    }
}

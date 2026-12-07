package com.github.xandergos.terraindiffusionmc.mixin;

import com.github.xandergos.terraindiffusionmc.weather.ClientWeather;
import com.github.xandergos.terraindiffusionmc.weather.WeatherService;
import com.github.xandergos.terraindiffusionmc.worldgen.TDBiomeMembership;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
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
 *   <li>While regional weather (see {@code WeatherService}) runs, the mod's biomes take their
 *   temperature from the real air temperature with the season: snow falls and water freezes at
 *   about 1 degC and below, so winters bring snow where they are cold and the snow line agrees with
 *   the weather display. Permanent ice and sea ice are never warmer than the air. Still water freezes
 *   only on cold days (a day's mean of -2 degC or a hard frost).</li>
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
     * Today's weather and season set the snow line of the mod's biomes (on the server for snow
     * cover and ice, from the air temperature at the block; on the client for whether the player
     * sees rain or snow, from the temperature where the player stands; never during world
     * generation). Added after the per-position cache, so cached values stay the climate's own.
     */
    @Inject(method = "getTemperature", at = @At("RETURN"), cancellable = true)
    private void terrainDiffusion$weather(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
        boolean server = WeatherService.onServerThread();
        if (!server && !ClientWeather.onClientThread()) return;
        Biome self = (Biome) (Object) this;
        if (!TDBiomeMembership.contains(self)) return;
        float vanilla = cir.getReturnValueF();
        float value;
        if (server) {
            value = WeatherService.weatherMcTemperature(self, pos, vanilla);
        } else {
            value = WeatherService.combineMc(self, ClientWeather.mcTemperature(), vanilla, ClientWeather.temperatureShift());
        }
        if (value != vanilla) cir.setReturnValue(value);
    }

    /**
     * Lakes and rivers of the mod's biomes freeze only on a cold day (mean at or below -2 degC) or in a hard frost
     * ({@link WeatherService#mayFreezeAt}); a frosty night in a mild winter lets snow fall but leaves the water open.
     * Vanilla's own test (air below the snow line) still applies after this.
     */
    @Inject(method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At("HEAD"), cancellable = true)
    private void terrainDiffusion$freezeOnColdDays(LevelReader level, BlockPos pos, boolean checkNeighbors,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (!WeatherService.onServerThread()) return;
        Biome self = (Biome) (Object) this;
        if (!TDBiomeMembership.contains(self) || self.getBaseTemperature() <= 0f || TDBiomeMembership.isSeaIce(self)) return;
        if (!WeatherService.mayFreezeAt(pos)) cir.setReturnValue(false);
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

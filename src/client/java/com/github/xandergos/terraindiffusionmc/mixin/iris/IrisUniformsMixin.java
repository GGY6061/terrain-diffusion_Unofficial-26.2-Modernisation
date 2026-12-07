package com.github.xandergos.terraindiffusionmc.mixin.iris;

import com.github.xandergos.terraindiffusionmc.client.shader.WeatherShaderBridge;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.uniform.DynamicUniformHolder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.uniforms.CommonUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives every program of a shader pack the regional weather's uniforms (see
 * {@link WeatherShaderBridge}). Iris adds a uniform only to programs that declare it.
 */
@Mixin(value = CommonUniforms.class, remap = false)
public abstract class IrisUniformsMixin {
    @Inject(method = "addDynamicUniforms", at = @At("TAIL"), remap = false)
    private static void terrainDiffusion$weatherUniforms(DynamicUniformHolder uniforms, FogMode fogMode, CallbackInfo ci) {
        UniformUpdateFrequency f = UniformUpdateFrequency.PER_FRAME;
        uniforms.uniform2f(f, "uWeatherGridOriginXZ", WeatherShaderBridge::gridOrigin)
                .uniform1f(f, "uWeatherGridWorldSize", WeatherShaderBridge::gridWorldSize)
                .uniform2f(f, "uWeatherFarOriginXZ", WeatherShaderBridge::farOrigin)
                .uniform1f(f, "uWeatherFarWorldSize", WeatherShaderBridge::farWorldSize)
                .uniform1f(f, "uWorldScaleMetersPerBlock", WeatherShaderBridge::metresPerBlock)
                .uniform1f(f, "uCloudBaseAltitudeY", WeatherShaderBridge::baseAltitudeY)
                .uniform1f(f, "uCloudTopAltitudeY", WeatherShaderBridge::topAltitudeY)
                .uniform1f(f, "uSeaLevelY", WeatherShaderBridge::seaLevelY)
                .uniform1f(f, "uDhRenderDistanceBlocks", WeatherShaderBridge::renderDistance)
                .uniform2f(f, "uWindVector", WeatherShaderBridge::windVector)
                .uniform1f(f, "uWindGust", WeatherShaderBridge::windGust)
                .uniform3f(f, "uLightningFlashPos", WeatherShaderBridge::flashPosition)
                .uniform1f(f, "uLightningFlashIntensity", WeatherShaderBridge::flashIntensity)
                .uniform1f(f, "uWeatherActive", WeatherShaderBridge::weatherActive)
                .uniform4f(f, "uWeatherHere", WeatherShaderBridge::here)
                .uniform2f(f, "uGroundWater", WeatherShaderBridge::groundWater)
                .uniform2f(f, "uCloudDriftXZ", WeatherShaderBridge::cloudDrift)
                .uniform2f(f, "uCloudDriftVel", WeatherShaderBridge::cloudDriftVelocity)
                .uniform2f(f, "uWindOffsetXZ", WeatherShaderBridge::windOffset)
                .uniform1f(f, "uWindPhase", WeatherShaderBridge::windPhase)
                .uniform2f(f, "uCloudUpperWind", WeatherShaderBridge::cloudUpperWind)
                .uniform4f(f, "uCloudQuality", WeatherShaderBridge::cloudQuality)
                .uniform4f(f, "uCloudOptions", WeatherShaderBridge::cloudOptions);
    }
}

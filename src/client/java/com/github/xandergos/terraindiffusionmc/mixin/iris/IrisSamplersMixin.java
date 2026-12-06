package com.github.xandergos.terraindiffusionmc.mixin.iris;

import com.github.xandergos.terraindiffusionmc.client.shader.WeatherShaderBridge;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.gl.texture.TextureAccess;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.samplers.IrisSamplers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives every program of a shader pack that declares it the regional weather texture
 * {@code uWeatherGridTex} (see {@link WeatherShaderBridge}), bound by its GL name each time the
 * program is used, so a new grid needs no reload.
 */
@Mixin(value = IrisSamplers.class, remap = false)
public abstract class IrisSamplersMixin {
    @Inject(method = "addCustomTextures", at = @At("HEAD"), remap = false)
    private static void terrainDiffusion$weatherTexture(SamplerHolder samplers,
                                                        Object2ObjectMap<String, TextureAccess> irisCustomTextures,
                                                        CallbackInfo ci) {
        // hasSampler: whether the program declares the uniform (Iris then gives it a texture unit;
        // an unbound sampler would read unit 0, the scene or the block atlas)
        if (samplers.hasSampler("uWeatherGridTex")) {
            samplers.addDynamicSampler(TextureType.TEXTURE_2D, WeatherShaderBridge::textureId,
                    () -> GlSampler.LINEAR, "uWeatherGridTex");
        }
    }
}

package com.github.xandergos.terraindiffusionmc.mixin;

import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;

/**
 * WP1 (FINAL_ATMOSPHERE §7.6, gap d): will wrap FireBlock's two direct {@code ServerLevel.isRaining()} calls to
 * {@code WeatherService.rainingAt(level, pos)}. Empty in B0: it changes nothing.
 */
@Mixin(FireBlock.class)
public abstract class FireBlockWeatherMixin {
}

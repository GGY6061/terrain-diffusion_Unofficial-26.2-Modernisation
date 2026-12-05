package com.github.xandergos.terraindiffusionmc.world;

import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/**
 * Vertical offset that keeps vanilla's absolute heights in step with a lowered sea level.
 *
 * <p>Scales 7 and 8 lower the sea level (see {@link HeightConverter}). Vanilla places much
 * of the underground at absolute heights: ore bands, caves and canyons, deepslate, geodes,
 * dungeons, ancient cities and trial chambers. In a Terrain Diffusion world whose sea level
 * is {@code S}, every absolute anchor is moved by {@code S - 63}, so each of these keeps
 * its usual depth below sea level. For sea level 63 (scales 1 to 6) the shift is zero and
 * nothing changes. Other worlds and dimensions are never shifted.
 */
public final class SeaLevelShift {
    public static final String MOD_ID = "terrain-diffusion-mc";

    private SeaLevelShift() {
    }

    /** True for a Terrain Diffusion chunk generator. */
    public static boolean isOurs(ChunkGenerator generator) {
        return generator instanceof NoiseBasedChunkGenerator noise && noise.generatorSettings().unwrapKey()
                .map(k -> MOD_ID.equals(k.identifier().getNamespace()))
                .orElse(false);
    }

    /** Shift for a chunk generator, or 0 when it is not a Terrain Diffusion generator. */
    public static int forGenerator(ChunkGenerator generator) {
        if (!(generator instanceof NoiseBasedChunkGenerator noise)) return 0;
        return forSettings(noise.generatorSettings());
    }

    public static int forSettings(Holder<NoiseGeneratorSettings> settings) {
        boolean ours = settings.unwrapKey()
                .map(k -> MOD_ID.equals(k.identifier().getNamespace()))
                .orElse(false);
        if (!ours) return 0;
        return settings.value().seaLevel() - HeightConverter.VANILLA_SEA_LEVEL;
    }

    /** Implemented on {@code WorldGenerationContext} by mixin. */
    public interface Carrier {
        int terrainDiffusionMc$anchorShift();

        /** True when the context belongs to a Terrain Diffusion generator. */
        boolean terrainDiffusionMc$isTerrainDiffusion();
    }
}

package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider.HeightmapData;
import com.github.xandergos.terraindiffusionmc.worldgen.TDBiome;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

import java.util.Arrays;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Biome source backed by the Terrain Diffusion elevation+climate heightmap.
 *
 * <p>26.2 confirmed signatures (via mcsrc.dev decompiled source):
 * <ul>
 *   <li>{@code protected abstract MapCodec<? extends BiomeSource> codec()}</li>
 *   <li>{@code protected abstract Stream<Holder<Biome>> collectPossibleBiomes()}
 *       — replaces Yarn {@code biomeStream()}.</li>
 *   <li>{@code public abstract Holder<Biome> getNoiseBiome(int, int, int, Climate.Sampler)}
 *       — replaces Yarn {@code getBiome(int, int, int, MultiNoiseSampler)}.</li>
 *   <li>{@code findBiomeHorizontal(...)} is concrete (not abstract), so the old
 *       {@code locateBiome} overrides are removed.</li>
 * </ul>
 * The codec uses {@link RegistryOps#retrieveGetter} — {@code RegistryOps} moved
 * from {@code net.minecraft.core} to {@code net.minecraft.resources} in 26.x.
 */
public class TerrainDiffusionBiomeSource extends BiomeSource {
    public static final MapCodec<TerrainDiffusionBiomeSource> CODEC = RecordCodecBuilder.mapCodec((instance) ->
            instance.group(
                    RegistryOps.retrieveGetter(Registries.BIOME)
            ).apply(instance, instance.stable(TerrainDiffusionBiomeSource::new)));

    private final HolderGetter<Biome> biomeLookup;
    /** Indexed by {@link TDBiome#id()}; slot 0 is the fallback. */
    private Holder<Biome>[] byId = null;

    public TerrainDiffusionBiomeSource(HolderGetter<Biome> biomeLookup) {
        this.biomeLookup = biomeLookup;
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @SuppressWarnings("unchecked")
    private Holder<Biome>[] requireBiomes() {
        Holder<Biome>[] table = byId;
        if (table == null) {
            table = (Holder<Biome>[]) new Holder[TDBiome.count() + 1];
            for (TDBiome b : TDBiome.values()) {
                Holder<Biome> h = this.biomeLookup.getOrThrow(b.key);
                table[b.id()] = h;
            }
            table[0] = table[TDBiome.TEMPERATE_DECIDUOUS_FOREST.id()];
            byId = table;
        }
        return table;
    }

    /**
     * Returns the stream of all biomes this source can emit. Required by
     * {@link BiomeSource#collectPossibleBiomes()} (replaces the old Yarn
     * {@code biomeStream()}).
     */
    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        Holder<Biome>[] table = requireBiomes();
        return Arrays.stream(table, 1, table.length);
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler noise) {
        Holder<Biome>[] table = requireBiomes();

        // x, y, z are in quart coordinates (block / 4); sample the centre of the 4x4 cell.
        int blockX = (x << 2) + 2;
        int blockZ = (z << 2) + 2;

        int tileSize = TerrainDiffusionConfig.tileSize();
        int tileShift = Integer.numberOfTrailingZeros(tileSize);

        int tileX = blockX >> tileShift;
        int tileZ = blockZ >> tileShift;

        int blockStartX = tileX << tileShift;
        int blockStartZ = tileZ << tileShift;
        int blockEndX = blockStartX + tileSize;
        int blockEndZ = blockStartZ + tileSize;

        HeightmapData data = LocalTerrainProvider.getInstance().fetchHeightmap(blockStartZ, blockStartX, blockEndZ, blockEndX);
        if (data != null && data.biomeIds != null) {
            int localX = Math.max(0, Math.min(data.width  - 1, blockX - blockStartX));
            int localZ = Math.max(0, Math.min(data.height - 1, blockZ - blockStartZ));
            int id = data.biomeIds[localZ][localX];
            if (id > 0 && id < table.length && table[id] != null) return table[id];
        }

        return table[0];
    }

    /**
     * Biome location is not supported by this source (the terrain is generated
     * from a diffusion model, not searchable noise). {@code findBiomeHorizontal}
     * in the base class handles the {@code /locate biome} flow and will simply
     * find nothing — which is acceptable.
     */
    @SuppressWarnings("unused")
    private Pair<BlockPos, Holder<Biome>> locateBiomeDisabled(BlockPos origin, int radius, int horizontalBlockCheckInterval, int verticalBlockCheckInterval, Predicate<Holder<Biome>> predicate, Climate.Sampler noiseSampler, LevelReader world) {
        return null;
    }

    @SuppressWarnings("unused")
    private Pair<BlockPos, Holder<Biome>> locateBiomeDisabled(int x, int y, int z, int radius, int blockCheckInterval, Predicate<Holder<Biome>> predicate, RandomSource random, boolean bl, Climate.Sampler noiseSampler) {
        return null;
    }
}

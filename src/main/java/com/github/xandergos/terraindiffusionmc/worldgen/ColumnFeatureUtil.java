package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;

/**
 * Helpers shared by the per-chunk column features. These features are placed
 * once per chunk (no placement modifiers) and decide per column whether the
 * column belongs to their biome, so their shapes continue seamlessly across
 * chunk borders.
 */
final class ColumnFeatureUtil {
    private ColumnFeatureUtil() {}

    static FastNoiseLite simplex(long worldSeed, int salt, int octaves) {
        FastNoiseLite n = new FastNoiseLite((int) (worldSeed ^ (worldSeed >>> 32)) * 31 + salt);
        n.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        n.SetFrequency(1f);
        if (octaves > 1) {
            n.SetFractalType(FastNoiseLite.FractalType.FBm);
            n.SetFractalOctaves(octaves);
            n.SetFractalGain(0.5f);
            n.SetFractalLacunarity(2f);
        }
        return n;
    }

    /**
     * Biome membership sampled on the 4-block (quart) biome grid covering the chunk and a margin.
     * The biome is always computed directly from the biome source, which needs no chunk and gives
     * exactly what the chunks store (nothing rewrites their biomes). Reading the stored biomes of
     * neighbouring chunks is not safe: chunk systems such as C2ME may not have a neighbour ready
     * at the feature step even inside vanilla's dependency radius, and the read then throws
     * "Requested chunk unavailable during world generation". Never goes through the fuzzy-zoomed
     * {@code getBiome} on the level, for the same reason (see {@link #biomeAt}).
     * {@link #inside(int, int)} answers for any block column of the chunk,
     * {@link #edgeFactor(int, int, int)} gives the fraction of grid samples
     * within a radius that are in the biome (1 deep inside, ~0.5 on the border).
     */
    static final class BiomeGrid {
        static final int STEP = 4;
        final int x0, z0, margin, size;
        final boolean[] in;
        final boolean any;

        BiomeGrid(WorldGenLevel level, BlockPos chunkOrigin, ResourceKey<Biome> biome, int marginBlocks) {
            this.margin = ((marginBlocks + STEP - 1) / STEP) * STEP;
            this.x0 = chunkOrigin.getX() - margin;
            this.z0 = chunkOrigin.getZ() - margin;
            this.size = (16 + 2 * margin) / STEP;
            this.in = new boolean[size * size];
            boolean found = false;
            int qy = QuartPos.fromBlock(level.getSeaLevel());
            int qx0 = QuartPos.fromBlock(x0), qz0 = QuartPos.fromBlock(z0);
            for (int gz = 0; gz < size; gz++) {
                for (int gx = 0; gx < size; gx++) {
                    int qx = qx0 + gx, qz = qz0 + gz;
                    Holder<Biome> h = level.getUncachedNoiseBiome(qx, qy, qz);
                    boolean b = h.is(biome);
                    in[gz * size + gx] = b;
                    found |= b;
                }
            }
            this.any = found;
        }

        boolean inside(int bx, int bz) {
            int gx = Math.floorDiv(bx - x0, STEP), gz = Math.floorDiv(bz - z0, STEP);
            if (gx < 0 || gz < 0 || gx >= size || gz >= size) return false;
            return in[gz * size + gx];
        }

        float edgeFactor(int bx, int bz, int radiusBlocks) {
            int r = Math.max(1, radiusBlocks / STEP);
            int cx = Math.floorDiv(bx - x0, STEP), cz = Math.floorDiv(bz - z0, STEP);
            int total = 0, hit = 0;
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (dx * dx + dz * dz > r * r) continue;
                    int gx = cx + dx, gz = cz + dz;
                    if (gx < 0 || gz < 0 || gx >= size || gz >= size) continue;
                    total++;
                    if (in[gz * size + gx]) hit++;
                }
            }
            return total == 0 ? 0f : (float) hit / total;
        }
    }

    /**
     * The biome at a block, fuzzy-zoomed exactly as {@code level.getBiome} does it, but computed
     * from the biome source so that no chunk is read (safe at any position during generation).
     */
    static Holder<Biome> biomeAt(WorldGenLevel level, BlockPos pos) {
        return level.getBiomeManager().withDifferentSource(level::getUncachedNoiseBiome).getBiome(pos);
    }

    static float smoothstep(float e0, float e1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }
}

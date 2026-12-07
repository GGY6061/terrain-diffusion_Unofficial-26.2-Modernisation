package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;

/**
 * Holder for Terrain Diffusion's surface rules ({@code slope} and {@code strata}). It extends {@link SurfaceRules} only so the
 * nested rule can name vanilla's protected {@code Context} and {@code SurfaceRule} types.
 */
public final class TDSurfaceRules extends SurfaceRules {
    private TDSurfaceRules() {
    }

    /**
     * Surface rule {@code terrain-diffusion-mc:strata}: the bedrock geology of {@link Geology}
     * (rock layers and ores) at every block it is asked about. Used for the whole underground
     * and, through the slope rule, for cliffs and rock outcrops.
     */
    public record StrataRuleSource() implements SurfaceRules.RuleSource {
        public static final StrataRuleSource INSTANCE = new StrataRuleSource();
        public static final MapCodec<StrataRuleSource> CODEC = MapCodec.unit(INSTANCE);

        @Override
        public MapCodec<? extends SurfaceRules.RuleSource> codec() {
            return CODEC;
        }

        @Override
        public SurfaceRule apply(Context context) {
            return new StrataRule();
        }
    }

    /** Compiled per chunk; rebuilds the geological column when the column changes. */
    private static final class StrataRule implements SurfaceRule {
        private Geology.Column column;

        @Override
        public BlockState tryApply(int x, int y, int z) {
            Geology.Column c = column;
            if (c == null || c.x != x || c.z != z) {
                c = new Geology.Column(x, z);
                column = c;
            }
            return c.blockAt(y);
        }
    }

    /**
     * Surface rule {@code terrain-diffusion-mc:slope}: runs {@code then_run} only where the ground
     * is at least {@code min_slope} steep (and below {@code max_slope}), as rise over run in blocks
     * (1.0 = 45 degrees). Blocks are the same size in metres both ways, so this is the true
     * slope angle at every world scale.
     *
     * <p>Unlike vanilla's {@code minecraft:steep} (only north- and east-facing drops of 4 blocks
     * over 2, inside one chunk), the slope here is the full gradient of the Terrain Diffusion
     * heightmap: symmetric, measured over 4 blocks, and seamless across chunk borders.
     *
     * <p>{@code jitter} moves both limits by up to that much with a shared ~16-block noise, so
     * soil, scree and bare rock meet along ragged natural edges instead of contour lines.
     * Because the noise is shared, a scree band and a rock band using the same jitter tile
     * exactly.
     */
    public record SlopeRuleSource(float minSlope, float maxSlope, float jitter, SurfaceRules.RuleSource thenRun)
            implements SurfaceRules.RuleSource {

        public static final MapCodec<SlopeRuleSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.FLOAT.fieldOf("min_slope").forGetter(SlopeRuleSource::minSlope),
                Codec.FLOAT.optionalFieldOf("max_slope", Float.POSITIVE_INFINITY).forGetter(SlopeRuleSource::maxSlope),
                Codec.FLOAT.optionalFieldOf("jitter", 0f).forGetter(SlopeRuleSource::jitter),
                SurfaceRules.RuleSource.CODEC.fieldOf("then_run").forGetter(SlopeRuleSource::thenRun)
        ).apply(i, SlopeRuleSource::new));

        private static final FastNoiseLite EDGE_NOISE = createEdgeNoise();

        private static FastNoiseLite createEdgeNoise() {
            FastNoiseLite n = new FastNoiseLite(70707);
            n.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
            n.SetFractalType(FastNoiseLite.FractalType.FBm);
            n.SetFractalOctaves(2);
            n.SetFrequency(1f / 16f);
            return n;
        }

        /** The smooth noise (in -1..1) that shifts slope thresholds along a boundary, as {@code jitter} uses it. */
        public static float edgeNoise(int x, int z) {
            return EDGE_NOISE.GetNoise((float) x, (float) z);
        }

        @Override
        public MapCodec<? extends SurfaceRules.RuleSource> codec() {
            return CODEC;
        }

        @Override
        public SurfaceRule apply(Context context) {
            return new Rule(this, thenRun.apply(context));
        }

        /** Compiled per chunk; caches the slope of the current column. */
        private static final class Rule implements SurfaceRule {
            private final SlopeRuleSource source;
            private final SurfaceRule inner;
            private int lastX = Integer.MIN_VALUE;
            private int lastZ = Integer.MIN_VALUE;
            private boolean lastInRange;

            Rule(SlopeRuleSource source, SurfaceRule inner) {
                this.source = source;
                this.inner = inner;
            }

            @Override
            public BlockState tryApply(int x, int y, int z) {
                if (x != lastX || z != lastZ) {
                    lastX = x;
                    lastZ = z;
                    float slope = slopeAt(x, z);
                    float shift = source.jitter == 0f ? 0f : source.jitter * edgeNoise(x, z);
                    lastInRange = slope >= source.minSlope + shift && slope < source.maxSlope + shift;
                }
                return lastInRange ? inner.tryApply(x, y, z) : null;
            }
        }

        /**
         * Gradient magnitude of the generated surface at (x, z), in blocks per block, from central
         * differences 2 blocks either side (one-sided at the edge of a heightmap tile).
         */
        public static float slopeAt(int x, int z) {
            LocalTerrainProvider provider = LocalTerrainProvider.getInstance();
            if (provider == null) {
                return 0f;
            }
            int tileSize = TerrainDiffusionConfig.tileSize();
            int tileShift = Integer.numberOfTrailingZeros(tileSize);
            int bx = (x >> tileShift) << tileShift;
            int bz = (z >> tileShift) << tileShift;
            LocalTerrainProvider.HeightmapData d = provider.fetchHeightmap(bz, bx, bz + tileSize, bx + tileSize);
            if (d == null || d.heightmap == null) {
                return 0f;
            }
            int lx = Math.max(0, Math.min(d.width - 1, x - bx));
            int lz = Math.max(0, Math.min(d.height - 1, z - bz));
            int x0 = Math.max(0, lx - 2), x1 = Math.min(d.width - 1, lx + 2);
            int z0 = Math.max(0, lz - 2), z1 = Math.min(d.height - 1, lz + 2);
            float gx = x1 > x0
                    ? (y(d, lz, x1) - y(d, lz, x0)) / (float) (x1 - x0) : 0f;
            float gz = z1 > z0
                    ? (y(d, z1, lx) - y(d, z0, lx)) / (float) (z1 - z0) : 0f;
            return (float) Math.sqrt(gx * gx + gz * gz);
        }

        private static int y(LocalTerrainProvider.HeightmapData d, int row, int col) {
            return HeightConverter.convertToMinecraftHeight(d.heightmap[row][col]);
        }
    }
}

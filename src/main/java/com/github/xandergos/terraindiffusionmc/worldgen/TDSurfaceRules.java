package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.world.WorldStrata;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;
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
     * Where a strata rule sits in the biome's ground, as its optional {@code role} field says.
     * Classic worlds draw the same rock for every role but {@code tor} (nothing); worlds with
     * strata version 1 show the full banding only on steep faces (see {@link Geology.Column#blockAt(int, int)}).
     */
    public enum StrataRole implements StringRepresentable {
        /** Everything below the ground layers (the default). */
        BODY("body", Geology.Column.ROLE_BODY),
        /** The layer under scree and bare rock. */
        UNDER("under", Geology.Column.ROLE_UNDER),
        /** The top block of bare rock slopes and cliffs. */
        CLIFF("cliff", Geology.Column.ROLE_CLIFF),
        /** Rock showing through scree; may give nothing (then the next entry, loose talus). */
        OUTCROP("outcrop", Geology.Column.ROLE_OUTCROP),
        /** Rare rock patches on gentle ground in crystalline and volcanic country; nothing elsewhere. */
        TOR("tor", Geology.Column.ROLE_TOR);

        public static final Codec<StrataRole> CODEC = StringRepresentable.fromEnum(StrataRole::values);

        private final String id;
        final int code;

        StrataRole(String id, int code) {
            this.id = id;
            this.code = code;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    /**
     * Surface rule {@code terrain-diffusion-mc:strata}: the bedrock geology of {@link Geology}
     * (rock layers and ores) at every block it is asked about. Used for the whole underground
     * and, through the slope rule, for cliffs and rock outcrops; {@code role} says which.
     */
    public record StrataRuleSource(StrataRole role) implements SurfaceRules.RuleSource {
        public static final StrataRuleSource INSTANCE = new StrataRuleSource(StrataRole.BODY);
        public static final MapCodec<StrataRuleSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                StrataRole.CODEC.optionalFieldOf("role", StrataRole.BODY).forGetter(StrataRuleSource::role)
        ).apply(i, StrataRuleSource::new));

        @Override
        public MapCodec<? extends SurfaceRules.RuleSource> codec() {
            return CODEC;
        }

        @Override
        public SurfaceRule apply(Context context) {
            // classic worlds have no tors: skip the rule (and the slope test around it) entirely
            if (role == StrataRole.TOR && !WorldStrata.folded()) return NONE;
            return new StrataRule(role.code);
        }

        /** A compiled rule that never places anything. */
        static final SurfaceRule NONE = (x, y, z) -> null;
    }

    /**
     * The geological column at (x, z), shared by every strata rule on this thread: the surface
     * rule holds hundreds of them and a cliff or scree column asks several, so it is built once.
     */
    static Geology.Column sharedColumn(int x, int z) {
        Geology.Column[] slot = SHARED_COLUMN.get();
        Geology.Column c = slot[0];
        if (c == null || c.x != x || c.z != z || c.stamp != LocalTerrainProvider.cacheStamp()
                || c.folded != WorldStrata.folded() || c.sea != HeightConverter.seaLevel()) {
            c = new Geology.Column(x, z);
            slot[0] = c;
        }
        return c;
    }

    private static final ThreadLocal<Geology.Column[]> SHARED_COLUMN = ThreadLocal.withInitial(() -> new Geology.Column[1]);

    /** Compiled per chunk; takes the geological column when the column changes. */
    private static final class StrataRule implements SurfaceRule {
        private final int role;
        private Geology.Column column;

        StrataRule(int role) {
            this.role = role;
        }

        @Override
        public BlockState tryApply(int x, int y, int z) {
            Geology.Column c = column;
            if (c == null || c.x != x || c.z != z) {
                c = sharedColumn(x, z);
                column = c;
            }
            return c.blockAt(y, role);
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
            SurfaceRule inner = thenRun.apply(context);
            return inner == StrataRuleSource.NONE ? inner : new Rule(this, inner);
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
            return slopeIn(d, lx, lz);
        }

        /** {@link #slopeAt} for the column at (lx, lz) of a heightmap tile already fetched. */
        public static float slopeIn(LocalTerrainProvider.HeightmapData d, int lx, int lz) {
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

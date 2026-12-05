package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.List;

/**
 * Narrow channels cut along the zero line of a noise field.
 *
 * <ul>
 *   <li>{@code slot_canyon}: a sinuous slot a few blocks wide and tens of blocks
 *   deep cut down from the surface, with walls that sway with height (the
 *   swirling, wind-and-flood-scoured walls of sandstone slots), banded wall
 *   rock and a sandy floor.</li>
 *   <li>{@code lava_tube}: a buried tunnel with a flat floor and a vaulted roof
 *   a few blocks under the surface, lined with basalt; in places the roof has
 *   collapsed into a skylight pit, and rare sections still hold lava.</li>
 * </ul>
 * Depth and size fade out towards the biome edge.
 */
public class ChannelsFeature extends Feature<ChannelsFeature.Config> {

    public enum Mode implements StringRepresentable {
        SLOT_CANYON("slot_canyon"), LAVA_TUBE("lava_tube");
        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);
        private final String name;
        Mode(String name) { this.name = name; }
        @Override public String getSerializedName() { return name; }
    }

    public record Config(ResourceKey<Biome> biome, Mode mode, float scale, float width, int minDepth, int maxDepth,
                         int height, float skylight, BlockState wall, BlockState floor, float lavaChance,
                         List<BlockState> bands, float bandThickness) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(Config::biome),
                Mode.CODEC.fieldOf("mode").forGetter(Config::mode),
                Codec.FLOAT.fieldOf("scale").forGetter(Config::scale),
                Codec.FLOAT.fieldOf("width").forGetter(Config::width),
                Codec.intRange(1, 60).fieldOf("min_depth").forGetter(Config::minDepth),
                Codec.intRange(1, 60).fieldOf("max_depth").forGetter(Config::maxDepth),
                Codec.intRange(2, 16).optionalFieldOf("height", 4).forGetter(Config::height),
                Codec.FLOAT.optionalFieldOf("skylight", 2f).forGetter(Config::skylight),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("floor").forGetter(Config::floor),
                Codec.floatRange(0f, 1f).optionalFieldOf("lava_chance", 0f).forGetter(Config::lavaChance),
                BlockState.CODEC.listOf().optionalFieldOf("bands", List.of()).forGetter(Config::bands),
                Codec.floatRange(0.5f, 16f).optionalFieldOf("band_thickness", 2f).forGetter(Config::bandThickness)
        ).apply(i, Config::new));
    }

    private static final int S = 18;          // chunk plus a one-block ring
    private static final int MAX_SPAN = 63;   // carve range per column (bit mask)
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public ChannelsFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config cfg = ctx.config();
        WorldGenLevel level = ctx.level();
        int cx = ctx.origin().getX() & ~15, cz = ctx.origin().getZ() & ~15;
        int edgeR = cfg.mode() == Mode.SLOT_CANYON ? 24 : 12;
        ColumnFeatureUtil.BiomeGrid grid = new ColumnFeatureUtil.BiomeGrid(level, new BlockPos(cx, 0, cz), cfg.biome(), edgeR);
        if (!grid.any) return false;

        long seed = level.getSeed();
        int salt = cfg.biome().identifier().hashCode();
        FastNoiseLite path = ColumnFeatureUtil.simplex(seed, salt + 31, 2);
        FastNoiseLite depthN = ColumnFeatureUtil.simplex(seed, salt + 32, 2);
        FastNoiseLite sway = ColumnFeatureUtil.simplex(seed, salt + 33, 2);
        FastNoiseLite aux = ColumnFeatureUtil.simplex(seed, salt + 34, 1);
        int sea = level.getSeaLevel();

        int[] lo = new int[S * S];
        long[] mask = new long[S * S];
        int[] surf = new int[S * S];
        boolean[] skylit = new boolean[S * S];
        boolean[] lava = new boolean[S * S];
        boolean any = false;

        for (int dz = -1; dz <= 16; dz++) {
            for (int dx = -1; dx <= 16; dx++) {
                int k = (dz + 1) * S + (dx + 1);
                int x = cx + dx, z = cz + dz;
                if (!grid.inside(x, z)) continue;
                float edge = ColumnFeatureUtil.smoothstep(0.3f, 0.9f, grid.edgeFactor(x, z, edgeR));
                if (edge <= 0f) continue;
                int h = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                int hw = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                if (hw > h) continue;  // under water
                surf[k] = h;
                float dn = depthN.GetNoise(x / 350f, z / 350f) * 0.5f + 0.5f;
                int depth = Math.round((cfg.minDepth() + (cfg.maxDepth() - cfg.minDepth()) * dn) * edge);

                if (cfg.mode() == Mode.SLOT_CANYON) {
                    float n0 = path.GetNoise(x * cfg.scale(), z * cfg.scale());
                    if (Math.abs(n0) > cfg.width() * 4f) continue;      // far from any slot
                    int floorY = Math.max(h - depth, sea + 2);
                    if (h - floorY < 3) continue;
                    int top = Math.min(h, floorY + MAX_SPAN);
                    float vshape = aux.GetNoise(x / 150f, z / 150f) * 0.4f;
                    long m = 0;
                    for (int y = floorY + 1; y <= top; y++) {
                        float frac = (y - floorY) / (float) (h - floorY);
                        float ox = 2.6f * sway.GetNoise(x * 0.02f, y * 0.11f + 40f, z * 0.02f);
                        float oz = 2.6f * sway.GetNoise(x * 0.02f + 70f, y * 0.11f, z * 0.02f);
                        float n = path.GetNoise((x + ox) * cfg.scale(), (z + oz) * cfg.scale());
                        float wmul = 1f + vshape * (2f * frac - 1f);
                        // the slot pinches shut towards its ends (edge) and at the very floor
                        float w = cfg.width() * wmul * (0.55f + 0.45f * edge) * (y == floorY + 1 ? 0.8f : 1f);
                        if (Math.abs(n) < w) m |= 1L << (y - floorY - 1);
                    }
                    if (m == 0) continue;
                    lo[k] = floorY + 1;
                    mask[k] = m;
                    any = true;
                } else {
                    float n = path.GetNoise(x * cfg.scale(), z * cfg.scale());
                    float t = Math.abs(n) / cfg.width();
                    if (t >= 1f) continue;
                    int height = Math.round(cfg.height() * (float) Math.sqrt(1f - t * t) * (0.4f + 0.6f * edge));
                    if (height < 2) continue;
                    int d = Math.max(depth, cfg.height() / 2 + 3);
                    int floorY = h - d - cfg.height() / 2;
                    int roofY = floorY + height;
                    if (roofY > h - 2) roofY = h - 2;
                    if (roofY <= floorY) continue;
                    boolean sky = t < 0.75f && h > sea + 1
                            && aux.GetNoise(x / 45f, z / 45f) > cfg.skylight();
                    int top = sky ? h : roofY;
                    if (top - floorY > MAX_SPAN) top = floorY + MAX_SPAN;
                    long m = 0;
                    for (int y = floorY + 1; y <= top; y++) m |= 1L << (y - floorY - 1);
                    lo[k] = floorY + 1;
                    mask[k] = m;
                    skylit[k] = sky;
                    lava[k] = t < 0.45f && cfg.lavaChance() > 0f
                            && depthN.GetNoise(x / 70f + 500f, z / 70f) * 0.5f + 0.5f > 1f - cfg.lavaChance() * 2f;
                    any = true;
                }
            }
        }
        if (!any) return false;

        FastNoiseLite bandWarp = cfg.bands().isEmpty() ? null : aux;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int k = (dz + 1) * S + (dx + 1);
                int x = cx + dx, z = cz + dz;
                long m = mask[k];

                // 1) carve this column
                if (m != 0) {
                    int base = lo[k];
                    for (int b = 0; b < MAX_SPAN; b++) {
                        if ((m & (1L << b)) == 0) continue;
                        p.set(x, base + b, z);
                        level.setBlock(p, AIR, 2);
                    }
                    // floor under the lowest open cell
                    int lowest = base + Long.numberOfTrailingZeros(m);
                    p.set(x, lowest - 1, z);
                    if (cfg.mode() == Mode.LAVA_TUBE && lava[k]) {
                        level.setBlock(p, Blocks.LAVA.defaultBlockState(), 2);
                        p.set(x, lowest - 2, z);
                        level.setBlock(p, cfg.floor(), 2);
                    } else if (lowest == base) {   // no sand on overhanging ledges
                        level.setBlock(p, cfg.floor(), 2);
                        if (cfg.mode() == Mode.SLOT_CANYON) {
                            p.set(x, lowest - 2, z);
                            level.setBlock(p, cfg.floor(), 2);
                        }
                    }
                    // lava tube roof lining
                    if (cfg.mode() == Mode.LAVA_TUBE && !skylit[k]) {
                        int highest = base + 63 - Long.numberOfLeadingZeros(m);
                        p.set(x, highest + 1, z);
                        BlockState st = level.getBlockState(p);
                        if (!st.isAir() && st.getFluidState().isEmpty()) level.setBlock(p, cfg.wall(), 2);
                    }
                    placed = true;
                }

                // 2) line solid cells that face a carved neighbour
                int yMin = Integer.MAX_VALUE, yMax = Integer.MIN_VALUE;
                int[] nk = {k - 1, k + 1, k - S, k + S};
                for (int q : nk) {
                    if (mask[q] == 0) continue;
                    yMin = Math.min(yMin, lo[q]);
                    yMax = Math.max(yMax, lo[q] + 63 - Long.numberOfLeadingZeros(mask[q]));
                }
                if (yMin > yMax) continue;
                for (int y = yMin; y <= yMax; y++) {
                    if (carved(lo, mask, k, y)) continue;
                    boolean faces = false;
                    for (int q : nk) if (carved(lo, mask, q, y)) { faces = true; break; }
                    if (!faces) continue;
                    p.set(x, y, z);
                    BlockState st = level.getBlockState(p);
                    if (st.isAir() || !st.getFluidState().isEmpty()) continue;
                    level.setBlock(p, wallState(cfg, bandWarp, x, y, z), 2);
                }
            }
        }
        return placed;
    }

    private static boolean carved(int[] lo, long[] mask, int k, int y) {
        long m = mask[k];
        if (m == 0) return false;
        int b = y - lo[k];
        return b >= 0 && b < MAX_SPAN && (m & (1L << b)) != 0;
    }

    private static BlockState wallState(Config cfg, FastNoiseLite warp, int x, int y, int z) {
        List<BlockState> bands = cfg.bands();
        if (bands.isEmpty() || warp == null) return cfg.wall();
        // gently dipping, cross-bedded laminae
        float yy = y + 2.5f * warp.GetNoise(x * 0.03f, z * 0.03f) + 0.04f * x;
        int idx = Math.floorMod((int) Math.floor(yy / cfg.bandThickness()), bands.size());
        return bands.get(idx);
    }
}

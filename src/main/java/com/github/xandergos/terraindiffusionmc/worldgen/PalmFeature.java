package com.github.xandergos.terraindiffusionmc.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.List;
import java.util.Optional;

/**
 * Palms built from vanilla logs and leaves, so a resource pack restyles them: a slender trunk without
 * branches, bending as it rises, and a crown of long fronds that arch out from the top and droop at
 * their tips.
 *
 * <ul>
 *   <li>{@code coconut}: tall, leaning trunk (towards open water when there is some close by), 8-10
 *   long drooping fronds, coconuts (cocoa pods) under the crown.</li>
 *   <li>{@code date}: straighter, stouter-looking trunk, a dense crown of stiff arching fronds over a
 *   ring of old fronds hanging down, clusters of dates (cocoa pods).</li>
 *   <li>{@code fan}: straight trunk with a compact round head of many short fronds (cabbage palm /
 *   carandá / Washingtonia).</li>
 * </ul>
 *
 * <p>Optional siting rules: a list of biomes one of which must lie within {@code near_radius} blocks
 * (beach palms only next to tropical country or seas), and water within {@code near_water} blocks
 * (date palms along desert rivers and coasts). In worlds made before decor version 1 the
 * {@code legacy} feature is placed instead (or nothing).
 */
public class PalmFeature extends Feature<PalmFeature.Config> {
    public enum Style implements StringRepresentable {
        COCONUT("coconut"), DATE("date"), FAN("fan");
        final String id;

        Style(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }

        static final Codec<Style> CODEC = StringRepresentable.fromEnum(Style::values);
    }

    public record Config(Style style, BlockState trunk, Optional<BlockState> wood, BlockState leaves, IntProvider height,
                         float lean, float fruit,
                         Optional<List<ResourceKey<Biome>>> nearBiomes, int nearRadius, int nearWater,
                         Optional<Holder<ConfiguredFeature<?, ?>>> legacy) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Style.CODEC.fieldOf("style").forGetter(Config::style),
                BlockState.CODEC.fieldOf("trunk").forGetter(Config::trunk),
                BlockState.CODEC.optionalFieldOf("wood").forGetter(Config::wood),
                BlockState.CODEC.fieldOf("leaves").forGetter(Config::leaves),
                net.minecraft.util.valueproviders.IntProviders.POSITIVE_CODEC.fieldOf("height").forGetter(Config::height),
                Codec.FLOAT.optionalFieldOf("lean", 0f).forGetter(Config::lean),
                Codec.FLOAT.optionalFieldOf("fruit", 0f).forGetter(Config::fruit),
                TreeShapes.BIOMES.optionalFieldOf("near_biomes").forGetter(Config::nearBiomes),
                Codec.INT.optionalFieldOf("near_radius", 32).forGetter(Config::nearRadius),
                Codec.INT.optionalFieldOf("near_water", 0).forGetter(Config::nearWater),
                ConfiguredFeature.CODEC.optionalFieldOf("legacy").forGetter(Config::legacy)
        ).apply(i, Config::new));
    }

    public PalmFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config c = ctx.config();
        Boolean old = TreeShapes.legacy(ctx, c.legacy);
        if (old != null) return old;
        if (!TreeShapes.siteOk(ctx)) return false;
        WorldGenLevel level = ctx.level();
        BlockPos o = ctx.origin();
        RandomSource rnd = ctx.random();
        if (!level.getBlockState(o.below()).is(TreeShapes.SOIL)) return false;
        if (c.nearBiomes.isPresent() && !TreeShapes.near(level, o, c.nearBiomes.get(), c.nearRadius)) return false;
        int[] toWater = c.nearWater > 0 || c.style == Style.COCONUT ? TreeShapes.towardsWater(level, o, Math.max(c.nearWater, 10)) : null;
        if (c.nearWater > 0 && toWater == null) return false;

        int h = Math.max(4, c.height.sample(rnd));
        // lean direction: towards the water for coconut palms, else random
        int ldx, ldz;
        if (toWater != null && c.style == Style.COCONUT && rnd.nextFloat() < 0.8f) {
            ldx = toWater[0];
            ldz = toWater[1];
        } else {
            int a = rnd.nextInt(8);
            ldx = a == 0 || a == 1 || a == 7 ? 1 : a == 3 || a == 4 || a == 5 ? -1 : 0;
            ldz = a == 1 || a == 2 || a == 3 ? 1 : a == 5 || a == 6 || a == 7 ? -1 : 0;
        }
        float lean = c.lean * (0.4f + 0.6f * rnd.nextFloat());
        BlockState wood = c.wood.orElse(c.trunk);

        TreeShapes.Build b = new TreeShapes.Build(level, false);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int px = 0, pz = 0;
        for (int i = 0; i < h; i++) {
            float t = (float) i / (h - 1);
            float off = lean * t * t;                 // bends more towards the top
            int ox = Math.round(off * ldx), oz = Math.round(off * ldz);
            // keep the trunk joined: step sideways one axis at a time at the height of the change, with a
            // block of wood (bark on every face, so no end grain shows on the side of the trunk)
            while (px != ox || pz != oz) {
                if (px != ox) px += Integer.signum(ox - px);
                else pz += Integer.signum(oz - pz);
                if (!b.log(p.set(o.getX() + px, o.getY() + i - 1, o.getZ() + pz), wood)) return false;
            }
            if (!b.log(p.set(o.getX() + px, o.getY() + i, o.getZ() + pz), c.trunk)) return false;
        }
        BlockPos top = new BlockPos(o.getX() + px, o.getY() + h - 1, o.getZ() + pz);
        crown(b, c, wood, top, rnd);
        // fruit: cocoa pods on the trunk just under the crown (coconuts, dates)
        if (c.fruit > 0f && c.trunk.is(BlockTags.JUNGLE_LOGS)) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (rnd.nextFloat() >= c.fruit) continue;
                BlockPos fp = top.below().relative(d);
                if (b.logs.containsKey(fp) || b.leaves.containsKey(fp)) continue;
                b.extra(fp, Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.FACING, d.getOpposite())
                        .setValue(CocoaBlock.AGE, 1 + rnd.nextInt(2)));
            }
        }
        b.place();
        return true;
    }

    /**
     * Fronds radiating from the top of the trunk, each a face-connected chain of leaves. Long fronds
     * (coconut, date) start from a short woody frond base, which keeps their tips within leaf decay range
     * of wood, so the whole crown decays when the tree is cut down; the few tips still beyond it are left
     * out.
     */
    private static void crown(TreeShapes.Build b, Config c, BlockState wood, BlockPos top, RandomSource rnd) {
        BlockState leaf = c.leaves;
        boolean bases = c.style != Style.FAN;
        if (bases) b.log(top.above(), wood);   // the crown shaft, hidden among the frond bases
        else b.leaf(top.above(), leaf);
        int fronds;
        int[][] profile;   // (horizontal distance, height) along one frond
        switch (c.style) {
            case COCONUT -> {
                fronds = 8 + rnd.nextInt(3);
                profile = new int[][]{{1, 1}, {2, 1}, {3, 0}, {4, -1}, {5, -2}};
            }
            case DATE -> {
                fronds = 10 + rnd.nextInt(3);
                profile = new int[][]{{1, 1}, {2, 2}, {3, 2}, {4, 1}};
            }
            default -> {
                fronds = 12;
                profile = new int[][]{{1, 1}, {2, 1}, {3, 0}};
                // a dense round head
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++)
                        for (int dy = 0; dy <= 1; dy++) b.leaf(top.offset(dx, dy, dz), leaf);
            }
        }
        double phase = rnd.nextDouble() * Math.PI * 2;
        for (int f = 0; f < fronds; f++) {
            double ang = phase + f * Math.PI * 2 / fronds + (rnd.nextDouble() - 0.5) * 0.35;
            int len = profile.length - (rnd.nextFloat() < 0.3f ? 1 : 0);
            frond(b, leaf, bases ? wood : null, top, ang, profile, len);
        }
        if (c.style == Style.DATE) {
            // the ring of old fronds hanging down under the crown
            int[][] hang = {{1, 0}, {2, -1}, {2, -2}, {3, -3}};
            for (int f = 0; f < 8; f++) {
                if (rnd.nextFloat() < 0.25f) continue;
                frond(b, leaf, wood, top, phase + (f + 0.5) * Math.PI / 4, hang, hang.length - rnd.nextInt(2));
            }
        }
    }

    /** One frond along {@code profile}; with {@code base}, its first step out from the crown is wood. */
    private static void frond(TreeShapes.Build b, BlockState leaf, BlockState base, BlockPos top, double ang,
                              int[][] profile, int len) {
        double ca = Math.cos(ang), sa = Math.sin(ang);
        int cx = 0, cy = 1, cz = 0;   // starts at the crown block above the trunk top
        for (int k = 0; k < len; k++) {
            int tx = (int) Math.round(profile[k][0] * ca), tz = (int) Math.round(profile[k][0] * sa), ty = profile[k][1] + 1;
            // walk one axis at a time so each leaf touches the one before (leaf distance runs along the frond)
            while (cx != tx || cz != tz || cy != ty) {
                if (cy < ty) cy++;
                else if (cx != tx) cx += Integer.signum(tx - cx);
                else if (cz != tz) cz += Integer.signum(tz - cz);
                else cy--;
                if (base != null && k == 0 && (cx != 0 || cz != 0)) b.log(top.offset(cx, cy, cz), base);
                else b.leaf(top.offset(cx, cy, cz), leaf);
            }
        }
    }
}

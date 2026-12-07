package com.github.xandergos.terraindiffusionmc.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.Optional;

/**
 * Cypresses built from vanilla logs, wood and leaves.
 *
 * <ul>
 *   <li>{@code columnar}: the Mediterranean (Italian) cypress, a dense, narrow dark-green flame
 *   one to three blocks wide that reaches nearly to the ground and ends in a pointed tip.</li>
 *   <li>{@code bald}: the bald cypress of warm swamps and river backwaters: a trunk flaring into a
 *   buttressed base, a flat-topped open crown of a few spreading limbs with pads of foliage, hanging
 *   moss, and "knees" standing out of the water or mud around it. It may root in water up to
 *   {@code max_water} blocks deep.</li>
 * </ul>
 * In worlds made before decor version 1 the {@code legacy} feature is placed instead (or nothing).
 */
public class CypressFeature extends Feature<CypressFeature.Config> {
    public enum Style implements StringRepresentable {
        COLUMNAR("columnar"), BALD("bald");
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

    public record Config(Style style, BlockState trunk, BlockState wood, BlockState leaves, IntProvider height,
                         float moss, int maxWater, Optional<Holder<ConfiguredFeature<?, ?>>> legacy)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Style.CODEC.fieldOf("style").forGetter(Config::style),
                BlockState.CODEC.fieldOf("trunk").forGetter(Config::trunk),
                BlockState.CODEC.fieldOf("wood").forGetter(Config::wood),
                BlockState.CODEC.fieldOf("leaves").forGetter(Config::leaves),
                net.minecraft.util.valueproviders.IntProviders.POSITIVE_CODEC.fieldOf("height").forGetter(Config::height),
                Codec.FLOAT.optionalFieldOf("moss", 0f).forGetter(Config::moss),
                Codec.INT.optionalFieldOf("max_water", 0).forGetter(Config::maxWater),
                ConfiguredFeature.CODEC.optionalFieldOf("legacy").forGetter(Config::legacy)
        ).apply(i, Config::new));
    }

    public CypressFeature() {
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
        if (!level.getBlockState(o.below()).is(TreeShapes.SOIL)) return false;
        int depth = 0;
        while (depth <= c.maxWater && level.getBlockState(o.above(depth)).is(Blocks.WATER)) depth++;
        if (depth > c.maxWater) return false;
        RandomSource rnd = ctx.random();
        int h = Math.max(5, c.height.sample(rnd)) + depth;
        TreeShapes.Build b = new TreeShapes.Build(level, depth > 0 || c.style == Style.BALD);
        boolean ok = c.style == Style.COLUMNAR ? columnar(b, c, o, h, rnd) : bald(b, c, o, h, depth, rnd);
        if (!ok) return false;
        b.place();
        return true;
    }

    /**
     * The Mediterranean (pencil) cypress: a slender flame one block wide at the foot and the tip, a plus
     * shape over most of its height, and a few fuller rows about a third of the way up.
     */
    private static boolean columnar(TreeShapes.Build b, Config c, BlockPos o, int h, RandomSource rnd) {
        for (int i = 0; i < h; i++) if (!b.log(o.above(i), c.trunk)) return false;
        BlockState leaf = c.leaves;
        int base = 1 + rnd.nextInt(2);
        int topY = h + 1;   // leaves rise one block over the trunk, and a tip above that
        for (int y = base; y <= topY; y++) {
            float f = (float) (y - base) / (topY - base);
            BlockPos at = o.above(y);
            b.leaf(at, leaf);
            if (y >= h || f < 0.06f) continue;   // the foot and the tip: one block wide
            for (Direction d : Direction.Plane.HORIZONTAL) {
                // the upper part tapers: a side now and then left out
                if (f > 0.8f && rnd.nextFloat() < 0.35f) continue;
                b.leaf(at.relative(d), leaf);
            }
            if (f > 0.22f && f < 0.42f) {   // the fuller rows: corners filled in here and there
                for (int dx = -1; dx <= 1; dx += 2)
                    for (int dz = -1; dz <= 1; dz += 2)
                        if (rnd.nextFloat() < 0.5f) b.leaf(at.offset(dx, 0, dz), leaf);
            }
        }
        b.leaf(o.above(topY + 1), leaf);
        return true;
    }

    private static boolean bald(TreeShapes.Build b, Config c, BlockPos o, int h, int depth, RandomSource rnd) {
        BlockState wood = c.wood, leaf = c.leaves;
        for (int i = 0; i < h; i++) if (!b.log(o.above(i), c.trunk)) return false;
        // buttressed base: a flare of bark two blocks high (three in deeper water), widest at the bottom
        int flare = 2 + (depth >= 2 ? 1 : 0);
        for (int y = 0; y < flare; y++) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (y == flare - 1 && rnd.nextFloat() < 0.5f) continue;
                b.log(o.above(y).relative(d), wood);
            }
            if (y == 0) {
                for (int dx = -1; dx <= 1; dx += 2)
                    for (int dz = -1; dz <= 1; dz += 2)
                        if (rnd.nextFloat() < 0.6f) b.log(o.offset(dx, 0, dz), wood);
            }
        }
        // knees around the tree, standing on the floor and rising out of the water or the mud
        int knees = 2 + rnd.nextInt(4);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < knees; k++) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            int r = 2 + rnd.nextInt(3);
            int kx = o.getX() + (int) Math.round(r * Math.cos(ang)), kz = o.getZ() + (int) Math.round(r * Math.sin(ang));
            int y = o.getY() + 2;
            while (y > o.getY() - 3 && TreeShapes.replaceable(b.level.getBlockState(p.set(kx, y - 1, kz)), true)) y--;
            if (!b.level.getBlockState(p.set(kx, y - 1, kz)).is(TreeShapes.SOIL)) continue;
            // the knee stands one or two blocks out of the water (or the mud); none in water over 3 deep
            int water = 0;
            while (water < 4 && b.level.getBlockState(p.set(kx, y + water, kz)).is(Blocks.WATER)) water++;
            if (water > 3) continue;
            int kh = water + 1 + (rnd.nextFloat() < 0.4f ? 1 : 0);
            for (int i = 0; i < kh; i++) if (!b.log(p.set(kx, y + i, kz), wood)) break;
        }
        // flat-topped crown: limbs spreading from the upper third, each ending in a pad of foliage
        int top = h - 1;
        BlockPos crown = o.above(top);
        pad(b, leaf, crown.above(), 2 + rnd.nextInt(2), rnd);
        int limbs = 3 + rnd.nextInt(3);
        double phase = rnd.nextDouble() * Math.PI * 2;
        for (int l = 0; l < limbs; l++) {
            double ang = phase + l * Math.PI * 2 / limbs + (rnd.nextDouble() - 0.5) * 0.6;
            int len = 2 + rnd.nextInt(3);
            int y0 = top - 1 - rnd.nextInt(Math.max(1, h / 4));
            int ex = (int) Math.round(len * Math.cos(ang)), ez = (int) Math.round(len * Math.sin(ang));
            Direction.Axis axis = Math.abs(ex) >= Math.abs(ez) ? Direction.Axis.X : Direction.Axis.Z;
            BlockState limb = c.trunk.hasProperty(RotatedPillarBlock.AXIS) ? c.trunk.setValue(RotatedPillarBlock.AXIS, axis) : c.trunk;
            int cx = 0, cz = 0, cy = y0;
            while (cx != ex || cz != ez) {
                if (Math.abs(ex - cx) >= Math.abs(ez - cz)) cx += Integer.signum(ex - cx);
                else cz += Integer.signum(ez - cz);
                if (!b.log(o.offset(cx, cy, cz), limb)) break;
                if (rnd.nextFloat() < 0.35f) cy++;
            }
            pad(b, leaf, o.offset(cx, cy + 1, cz), 2, rnd);
        }
        // hanging moss under the crown
        if (c.moss > 0f) {
            for (BlockPos lp : b.leaves.keySet().toArray(new BlockPos[0])) {
                if (rnd.nextFloat() >= c.moss) continue;
                BlockPos below = lp.below();
                if (b.leaves.containsKey(below) || b.logs.containsKey(below)) continue;
                int len = 1 + rnd.nextInt(3);
                for (int i = 0; i < len; i++) {
                    BlockPos mp = below.below(i);
                    if (!b.level.getBlockState(mp).isAir() || b.logs.containsKey(mp) || b.leaves.containsKey(mp)) break;
                    boolean tip = i == len - 1 || !b.level.getBlockState(mp.below()).isAir();
                    b.extra(mp, Blocks.PALE_HANGING_MOSS.defaultBlockState().setValue(HangingMossBlock.TIP, tip));
                    if (tip) break;
                }
            }
        }
        return true;
    }

    /** A flat, ragged pad of foliage: a disc one block thick with a smaller one above. */
    private static void pad(TreeShapes.Build b, BlockState leaf, BlockPos c, int r, RandomSource rnd) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > r * r + 1) continue;
                if (d2 >= r * r - 1 && rnd.nextFloat() < 0.35f) continue;
                b.leaf(c.offset(dx, -1, dz), leaf);
                if (d2 <= (r - 1) * (r - 1)) b.leaf(c.offset(dx, 0, dz), leaf);
            }
        }
    }
}

package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.pipeline.FastNoiseLite;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider.HeightmapData;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import com.github.xandergos.terraindiffusionmc.world.WorldTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The beds and banks of rivers as running water leaves them (terrain version 4), in every biome
 * of a Terrain Diffusion world.
 *
 * <p>A river sorts what it carries by how fast it runs: the deep, fast thread of the channel is
 * scoured to cobbles and bare rock, the middle depths are gravel and coarse, worn ground, and the
 * shallow, slow margins and inner bends (the point bars the carver shapes) gather sand, mud and
 * clay. Bars standing out of the water are gravel where the river runs fast and sand where it is
 * slow. The ground a block or two above the water is damp: mud, coarse dirt, moss and mossy
 * stones rather than grass right to the edge. The water depth and current of every column come
 * with the terrain tile (see {@code RiverCarver}), so the materials follow the river's own
 * shape, not noise; noise only breaks each material into patches.
 *
 * <p>On top of that: rock clusters stand in the faster water and on the banks, with a pocket of
 * gravel or sand dropped in the slack water just downstream; driftwood lies half buried on bars
 * and banks; seagrass, lily pads and (in warm water) sea pickles grow in the slow shallows, while
 * the fast centre stays bare; sugar cane, ferns and moss carpet grow on the damp banks; waterlogged
 * slabs and stairs soften the step from the shallows to the bank and round the boulders.
 *
 * <p>The surrounding country shows: hot, dry rivers run between sand and coarse dirt and carry no
 * moss; rivers of wet, warm country are muddy, mossy and full of plants; cold rivers are gravel
 * and cobbles with little growing in them.
 *
 * <p>The work goes in three passes over the chunk: the ground, then rocks and driftwood, then
 * plants, so nothing placed later breaks what was placed before. Whether a rock or a log lies at
 * a spot, and how it lies, depends only on the terrain tile and the position, so one that
 * straddles two chunks is placed alike from both.
 */
public class RiverbedFeature extends Feature<NoneFeatureConfiguration> {
    /** How far (blocks) from the water its banks are damp. */
    private static final int SHORE = 3;
    /** How far (blocks) outside the chunk a rock or log may start and still reach into it. */
    private static final int MARGIN = 6;
    private static final FastNoiseLite PATCH = noise(0x8EDB, 1f / 7f), ZONE = noise(0x20E5, 1f / 23f);

    /** The character of the country a river runs through. */
    private enum Climate { ARID, COLD, TEMPERATE, WET }

    public RiverbedFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    /** The chunk and the ring of columns round it, from the terrain tiles. */
    private static final class Window {
        final int n = 16 + 2 * MARGIN, x0, z0;
        /** Top water block, {@link Integer#MIN_VALUE} where there is no river or lake water. */
        final int[] wTop = new int[n * n];
        /** Current: angle in the high byte, strength in the low; 0 in a lake. */
        final int[] flow = new int[n * n];
        /** A bar standing out of the water (terrain version 4). */
        final boolean[] bar = new boolean[n * n];
        /** Top solid block of the terrain as generated. */
        final int[] ground = new int[n * n];

        Window(int cx, int cz) {
            x0 = cx - MARGIN;
            z0 = cz - MARGIN;
        }

        int k(int x, int z) {
            return (z - z0) * n + (x - x0);
        }

        boolean inside(int x, int z) {
            return x >= x0 && z >= z0 && x < x0 + n && z < z0 + n;
        }

        boolean water(int x, int z) {
            return inside(x, z) && wTop[k(x, z)] != Integer.MIN_VALUE;
        }
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!WorldTerrain.riverHierarchy() || !SeaLevelShift.isOurs(ctx.chunkGenerator())) return false;
        LocalTerrainProvider provider = LocalTerrainProvider.getInstance();
        if (provider == null) return false;
        WorldGenLevel level = ctx.level();
        int cx = ctx.origin().getX() & ~15, cz = ctx.origin().getZ() & ~15;

        Window win = new Window(cx, cz);
        boolean any = false;
        Tiles tiles = new Tiles(provider);
        for (int z = win.z0; z < win.z0 + win.n; z++) {
            for (int x = win.x0; x < win.x0 + win.n; x++) {
                int k = win.k(x, z);
                win.wTop[k] = Integer.MIN_VALUE;
                HeightmapData d = tiles.get(x, z);
                if (d == null) continue;
                int lx = x - tiles.x0, lz = z - tiles.z0;
                win.ground[k] = HeightConverter.convertToMinecraftHeight(d.heightmap[lz][lx]) - 1;
                if (d.water == null) continue;
                short w = d.water[lz][lx];
                int f = d.flow != null ? d.flow[lz][lx] & 0xffff : 0;
                if (w != HeightmapData.NO_WATER) {
                    win.wTop[k] = HeightConverter.convertToMinecraftHeight(w) - 1;
                    win.flow[k] = f;
                    any = true;
                } else if (f == 1) {   // RiverCarver.BAR
                    win.bar[k] = true;
                    any = true;
                }
            }
        }
        if (!any) return false;

        long seed = level.getSeed();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] tops = new int[256];
        Climate[] climate = new Climate[256];
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = cx + dx, z = cz + dz;
                tops[dz * 16 + dx] = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                climate[dz * 16 + dx] = climate(level, pos, x, win.ground[win.k(x, z)], z);
            }
        }
        Chunk ch = new Chunk(level, cx, cz, tops, seed);

        // 1. the ground: bed, bars and damp banks
        boolean placed = false;
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = cx + dx, z = cz + dz, k = win.k(x, z);
                int top = tops[dz * 16 + dx];
                Climate cl = climate[dz * 16 + dx];
                if (win.wTop[k] != Integer.MIN_VALUE) {
                    placed |= bedGround(level, pos, x, z, top, win.wTop[k], win.flow[k], cl);
                } else if (win.bar[k]) {
                    placed |= barGround(level, pos, x, z, top, nearestFlow(win, x, z), cl);
                } else {
                    int[] near = nearestWater(win, x, z);
                    if (near != null) placed |= shoreGround(level, pos, x, z, top, near[0], near[2], cl, seed);
                }
            }
        }

        // 2. rocks and driftwood, from wherever they start, in the chunk only
        for (int z = cz - MARGIN; z < cz + 16 + MARGIN; z++) {
            for (int x = cx - MARGIN; x < cx + 16 + MARGIN; x++) {
                placed |= clutter(ch, win, x, z, pos);
            }
        }

        // 3. plants and soft steps, where the water and the air are still free
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = cx + dx, z = cz + dz, k = win.k(x, z);
                int top = tops[dz * 16 + dx];
                Climate cl = climate[dz * 16 + dx];
                if (win.wTop[k] != Integer.MIN_VALUE) {
                    bedPlants(level, pos, x, z, top, win.wTop[k], win.flow[k], cl, seed, win);
                } else if (!win.bar[k]) {
                    int[] near = nearestWater(win, x, z);
                    if (near != null) shorePlants(level, pos, x, z, top, near[0], near[2], cl, seed);
                }
            }
        }
        return placed;
    }

    /** The chunk being decorated: its columns' tops and where writes may go. */
    private record Chunk(WorldGenLevel level, int cx, int cz, int[] tops, long seed) {
        boolean contains(int x, int z) {
            return x >= cx && z >= cz && x < cx + 16 && z < cz + 16;
        }

        int top(int x, int z) {
            return tops[(z - cz) * 16 + x - cx];
        }
    }

    // ------------------------------------------------------------------
    // Pass 1: the ground
    // ------------------------------------------------------------------

    /** Whether water this deep and fast scours its bed to cobbles and rock. */
    private static boolean fast(int depth, float speed) {
        return speed >= 0.75f || (depth >= 3 && speed >= 0.45f);
    }

    /** A column under river or lake water: its bed by depth and current. */
    private boolean bedGround(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int top, int wl, int f, Climate cl) {
        int depth = wl - top;   // blocks of water over the bed
        if (depth < 1) return false;
        float speed = (f & 0xff) / 255f;   // 0 in a lake
        float p = PATCH.GetNoise(x, z), zone = ZONE.GetNoise(x, z);
        boolean fast = fast(depth, speed);
        boolean mid = !fast && (depth >= 2 || speed >= 0.5f);
        BlockState bedState = fast ? scour(cl, p, zone) : mid ? middle(cl, p, zone, depth) : fine(cl, p, zone);
        if (!soft(level.getBlockState(pos.set(x, top, z)))) return false;
        level.setBlock(pos, bedState, 2);
        if (soft(level.getBlockState(pos.set(x, top - 1, z)))) level.setBlock(pos, under(bedState), 2);
        return true;
    }

    /** A bar standing out of the water: gravel by fast water, sand or silt by slow. */
    private boolean barGround(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int top, int f, Climate cl) {
        if (!soft(level.getBlockState(pos.set(x, top, z)))) return false;
        float speed = (f & 0xff) / 255f, p = PATCH.GetNoise(x, z), zone = ZONE.GetNoise(x, z);
        BlockState s = speed >= 0.5f || cl == Climate.COLD ? (p > 0.45f ? Blocks.SAND.defaultBlockState() : Blocks.GRAVEL.defaultBlockState())
                : fine(cl, p, zone);
        level.setBlock(pos, s, 2);
        if (soft(level.getBlockState(pos.set(x, top - 1, z)))) level.setBlock(pos, under(s), 2);
        return true;
    }

    /** Ground beside the water: damp, mossy where the country is wet. */
    private boolean shoreGround(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int top, int wl, int dist,
                                Climate cl, long seed) {
        int above = top - wl;   // blocks above the water's surface
        if (above < 0 || above > 2) return false;
        if (!shoreSoil(level.getBlockState(pos.set(x, top, z)))) return false;
        float chance = (dist == 1 ? 0.9f : dist == 2 ? 0.6f : 0.3f) * (above == 2 ? 0.6f : 1f);
        if (hash(seed, x, z, 6) >= chance) return false;
        level.setBlock(pos, dampGround(cl, PATCH.GetNoise(x, z), ZONE.GetNoise(x, z)), 2);
        return true;
    }

    // ------------------------------------------------------------------
    // Pass 2: rocks and driftwood
    // ------------------------------------------------------------------

    /**
     * The rock cluster or drift log starting at column (x, z), if any, decided from the terrain
     * tile alone; the parts of it inside the chunk are placed.
     */
    private boolean clutter(Chunk ch, Window win, int x, int z, BlockPos.MutableBlockPos pos) {
        if (!win.inside(x, z)) return false;
        int k = win.k(x, z);
        long seed = ch.seed();
        int ground = win.ground[k];
        if (win.wTop[k] != Integer.MIN_VALUE) {
            int wl = win.wTop[k], depth = wl - ground, f = win.flow[k];
            float speed = (f & 0xff) / 255f;
            if (depth < 1 || !(fast(depth, speed) || speed >= 0.45f) || hash(seed, x, z, 1) >= 0.006f) return false;
            Climate cl = climateAt(ch, win, x, z, pos);
            boolean any = boulder(ch, win, pos, x, z, wl, cl, true);
            any |= pocket(ch, win, pos, x, z, f, cl);
            return any;
        }
        if (win.bar[k]) {
            if (hash(seed, x, z, 5) >= 0.008f) return false;
            return driftwood(ch, pos, x, z, climateAt(ch, win, x, z, pos));
        }
        // the bank: the nearest water within the damp strip
        int[] near = nearestWater(win, x, z);
        if (near == null) return false;
        int above = ground - near[0];
        if (above < 0 || above > 2) return false;
        if (hash(seed, x, z, 7) < 0.003f) return boulder(ch, win, pos, x, z, near[0], climateAt(ch, win, x, z, pos), false);
        if (near[2] <= 2 && hash(seed, x, z, 8) < 0.0035f) return driftwood(ch, pos, x, z, climateAt(ch, win, x, z, pos));
        return false;
    }

    /** A cluster of rocks a few blocks across, standing out of the bed or the bank. */
    private boolean boulder(Chunk ch, Window win, BlockPos.MutableBlockPos pos, int x, int z, int wl, Climate cl, boolean inWater) {
        WorldGenLevel level = ch.level();
        long seed = ch.seed();
        boolean any = false;
        int size = hash(seed, x, z, 11) < 0.4f ? 1 : 2;
        for (int oz = -1; oz <= 1; oz++) {
            for (int ox = -1; ox <= 1; ox++) {
                int bx = x + ox, bz = z + oz;
                if (!ch.contains(bx, bz)) continue;
                boolean centre = ox == 0 && oz == 0;
                float hh = hash(seed, bx, bz, 12);
                int t = ch.top(bx, bz);
                if (!centre && (Math.abs(ox) + Math.abs(oz) == 2 || hh < 0.35f)) {
                    // the edge of the cluster: a stair or slab in the water, or nothing
                    if (inWater && hh < 0.6f) {
                        pos.set(bx, t + 1, bz);
                        if (isWater(level.getBlockState(pos))) {
                            Direction face = Math.abs(ox) >= Math.abs(oz) ? (ox > 0 ? Direction.WEST : Direction.EAST)
                                    : (oz > 0 ? Direction.NORTH : Direction.SOUTH);
                            BlockState st = hh < 0.3f ? waterlogged(stairs(cl, hh).setValue(StairBlock.FACING, face))
                                    : waterlogged(slab(cl, hh));
                            level.setBlock(pos, st, 2);
                            any = true;
                        }
                    }
                    continue;
                }
                int height = centre ? size : 1;
                if (inWater) height = Math.min(height + (wl - t > 2 ? 1 : 0), Math.max(1, wl - t + 1));
                for (int i = 1; i <= height; i++) {
                    pos.set(bx, t + i, bz);
                    BlockState here = level.getBlockState(pos);
                    if (!here.isAir() && !isWater(here) && !here.canBeReplaced()) break;
                    level.setBlock(pos, rock(cl, hash(seed, bx, bz, 13 + i)), 2);
                    any = true;
                }
            }
        }
        return any;
    }

    /** Gravel or sand dropped in the slack water a few blocks downstream of a boulder. */
    private boolean pocket(Chunk ch, Window win, BlockPos.MutableBlockPos pos, int x, int z, int f, Climate cl) {
        WorldGenLevel level = ch.level();
        boolean any = false;
        double angle = (f >>> 8) / 256.0 * 2.0 * Math.PI;
        float ux = (float) Math.cos(angle), uz = (float) Math.sin(angle);
        BlockState s = cl == Climate.ARID || cl == Climate.WET ? Blocks.SAND.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
        for (int d = 2; d <= 4; d++) {
            for (int side = -1; side <= 1; side++) {
                int bx = Math.round(x + ux * d - uz * side * 0.8f), bz = Math.round(z + uz * d + ux * side * 0.8f);
                if (!ch.contains(bx, bz) || !win.water(bx, bz)) continue;
                pos.set(bx, ch.top(bx, bz), bz);
                if (soft(level.getBlockState(pos))) {
                    level.setBlock(pos, s, 2);
                    any = true;
                }
            }
        }
        return any;
    }

    /** A drift log, three to five blocks long, half buried at one end. */
    private boolean driftwood(Chunk ch, BlockPos.MutableBlockPos pos, int x, int z, Climate cl) {
        WorldGenLevel level = ch.level();
        long seed = ch.seed();
        boolean any = false;
        boolean alongX = hash(seed, x, z, 20) < 0.5f;
        int len = 3 + (int) (hash(seed, x, z, 21) * 2.99f);
        // a diagonal log: a step to the side halfway along
        int jog = hash(seed, x, z, 22) < 0.5f ? 1 : -1;
        Block wood = cl == Climate.COLD || (cl == Climate.TEMPERATE && hash(seed, x, z, 23) < 0.4f)
                ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.STRIPPED_OAK_LOG;
        BlockState log = wood.defaultBlockState().setValue(RotatedPillarBlock.AXIS, alongX ? Direction.Axis.X : Direction.Axis.Z);
        for (int i = 0; i < len; i++) {
            int side = i >= len / 2 + 1 ? jog : 0;
            int bx = alongX ? x + i : x + side, bz = alongX ? z + side : z + i;
            if (!ch.contains(bx, bz)) continue;
            int t = ch.top(bx, bz);
            pos.set(bx, i == 0 ? t : t + 1, bz);   // the first end buried in the sediment
            BlockState here = level.getBlockState(pos);
            if (i == 0 ? !soft(here) : (!here.isAir() && !isWater(here) && !here.canBeReplaced())) continue;
            level.setBlock(pos, log, 2);
            any = true;
        }
        return any;
    }

    // ------------------------------------------------------------------
    // Pass 3: plants
    // ------------------------------------------------------------------

    /** Water plants on the slow margins, and soft steps up to the bank; the fast centre stays bare. */
    private void bedPlants(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int top, int wl, int f,
                           Climate cl, long seed, Window win) {
        int depth = wl - top;
        if (depth < 1) return;
        float speed = (f & 0xff) / 255f;
        if (fast(depth, speed) || speed >= 0.45f) return;
        float p = PATCH.GetNoise(x, z), zone = ZONE.GetNoise(x, z);
        boolean warm = cl == Climate.WET || (cl == Climate.TEMPERATE && zone > -0.4f);
        float h2 = hash(seed, x, z, 2), h3 = hash(seed, x, z, 3);
        pos.set(x, top + 1, z);
        if (!isWater(level.getBlockState(pos))) return;
        if (depth == 1 && besideLand(win, x, z) && h2 < 0.3f) {
            level.setBlock(pos, waterlogged(slab(cl, p)), 2);
            return;
        }
        float grass = cl == Climate.WET ? 0.32f : cl == Climate.TEMPERATE ? 0.22f : cl == Climate.COLD ? 0.07f : 0.05f;
        if (speed < 0.5f && h2 < grass) {
            if (depth >= 2 && h3 < 0.35f && isWater(level.getBlockState(pos.set(x, top + 2, z)))) {
                BlockState lower = Blocks.TALL_SEAGRASS.defaultBlockState().setValue(TallSeagrassBlock.HALF, DoubleBlockHalf.LOWER);
                if (lower.canSurvive(level, pos.set(x, top + 1, z))) {
                    level.setBlock(pos, lower, 2);
                    level.setBlock(pos.set(x, top + 2, z), Blocks.TALL_SEAGRASS.defaultBlockState().setValue(TallSeagrassBlock.HALF, DoubleBlockHalf.UPPER), 2);
                }
            } else {
                place(level, pos.set(x, top + 1, z), Blocks.SEAGRASS.defaultBlockState());
            }
        } else if (cl == Climate.WET && speed < 0.4f && depth <= 3 && h2 < grass + 0.012f) {
            int pickles = 1 + (int) (h3 * 3.99f);
            place(level, pos.set(x, top + 1, z), Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, pickles));
        }
        // lily pads on the slow shallows
        if (warm && speed < 0.35f && depth <= 2 && hash(seed, x, z, 4) < 0.045f
                && level.getBlockState(pos.set(x, wl + 1, z)).isAir()) {
            place(level, pos, Blocks.LILY_PAD.defaultBlockState());
        }
    }

    /** Plants on the damp bank: moss carpet, sugar cane at the water's edge, ferns. */
    private void shorePlants(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int top, int wl, int dist,
                             Climate cl, long seed) {
        int above = top - wl;
        if (above < 0 || above > 2) return;
        BlockState ground = level.getBlockState(pos.set(x, top, z));
        pos.set(x, top + 1, z);
        if (!level.getBlockState(pos).isAir()) return;
        float h2 = hash(seed, x, z, 9), zone = ZONE.GetNoise(x, z);
        if (ground.is(Blocks.MOSS_BLOCK) && h2 < 0.4f) {
            place(level, pos, Blocks.MOSS_CARPET.defaultBlockState());
        } else if (dist == 1 && above == 0 && cl != Climate.COLD && (cl != Climate.ARID || zone > 0.2f) && h2 < 0.09f) {
            // sugar cane on the very edge of the water
            int height = 1 + (int) (hash(seed, x, z, 10) * 2.99f);
            for (int i = 0; i < height; i++) {
                if (!level.getBlockState(pos.set(x, top + 1 + i, z)).isAir()) break;
                if (!place(level, pos, Blocks.SUGAR_CANE.defaultBlockState())) break;
            }
        } else if ((cl == Climate.TEMPERATE || cl == Climate.WET) && h2 < 0.12f) {
            place(level, pos, Blocks.FERN.defaultBlockState());
        }
    }

    // ------------------------------------------------------------------
    // Materials
    // ------------------------------------------------------------------

    /** Deep, fast water: scoured cobbles and bare rock. */
    private static BlockState scour(Climate cl, float p, float zone) {
        float v = 0.5f + 0.5f * p;
        if (cl == Climate.WET || (cl == Climate.TEMPERATE && zone > 0f)) {
            if (v < 0.3f) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            if (v < 0.6f) return Blocks.COBBLESTONE.defaultBlockState();
            if (v < 0.8f) return Blocks.TUFF.defaultBlockState();
            return Blocks.ANDESITE.defaultBlockState();
        }
        if (v < 0.45f) return Blocks.COBBLESTONE.defaultBlockState();
        if (v < 0.7f) return Blocks.ANDESITE.defaultBlockState();
        if (v < 0.88f) return Blocks.TUFF.defaultBlockState();
        return Blocks.GRAVEL.defaultBlockState();
    }

    /** Middle depths: pebbles and worn ground. */
    private static BlockState middle(Climate cl, float p, float zone, int depth) {
        float v = 0.5f + 0.5f * p;
        if (cl == Climate.ARID) return v < 0.6f ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
        if (cl == Climate.COLD) return v < 0.8f ? Blocks.GRAVEL.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
        if (v < 0.55f) return Blocks.GRAVEL.defaultBlockState();
        if (v < 0.82f) return Blocks.COARSE_DIRT.defaultBlockState();
        return depth <= 2 && cl == Climate.WET ? Blocks.ROOTED_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
    }

    /** Shallow, slow water and inner bends: fine sediment. */
    private static BlockState fine(Climate cl, float p, float zone) {
        float v = 0.5f + 0.5f * p;
        switch (cl) {
            case ARID:
                return zone > 0.35f ? Blocks.RED_SAND.defaultBlockState() : Blocks.SAND.defaultBlockState();
            case COLD:
                return v < 0.55f ? Blocks.GRAVEL.defaultBlockState() : Blocks.SAND.defaultBlockState();
            case WET:
                if (v < 0.45f) return Blocks.MUD.defaultBlockState();
                if (v < 0.75f) return Blocks.CLAY.defaultBlockState();
                return Blocks.PACKED_MUD.defaultBlockState();
            default:
                if (zone < -0.2f) return v < 0.6f ? Blocks.SAND.defaultBlockState() : Blocks.CLAY.defaultBlockState();
                if (v < 0.4f) return Blocks.SAND.defaultBlockState();
                if (v < 0.7f) return Blocks.MUD.defaultBlockState();
                return Blocks.CLAY.defaultBlockState();
        }
    }

    /** Damp ground a block or two above the water. */
    private static BlockState dampGround(Climate cl, float p, float zone) {
        float v = 0.5f + 0.5f * p;
        switch (cl) {
            case ARID:
                return v < 0.6f ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.SAND.defaultBlockState();
            case COLD:
                if (v < 0.5f) return Blocks.COARSE_DIRT.defaultBlockState();
                if (v < 0.8f) return Blocks.GRAVEL.defaultBlockState();
                return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            case WET:
                if (v < 0.4f) return Blocks.MUD.defaultBlockState();
                if (v < 0.7f) return Blocks.MOSS_BLOCK.defaultBlockState();
                if (v < 0.88f) return Blocks.ROOTED_DIRT.defaultBlockState();
                return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            default:
                if (v < 0.35f) return Blocks.MUD.defaultBlockState();
                if (v < 0.65f) return Blocks.COARSE_DIRT.defaultBlockState();
                if (v < 0.9f) return Blocks.MOSS_BLOCK.defaultBlockState();
                return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        }
    }

    private static BlockState rock(Climate cl, float h) {
        if ((cl == Climate.WET || cl == Climate.TEMPERATE) && h < 0.3f) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        if (h < 0.6f) return Blocks.COBBLESTONE.defaultBlockState();
        if (h < 0.8f) return Blocks.ANDESITE.defaultBlockState();
        return Blocks.TUFF.defaultBlockState();
    }

    private static BlockState slab(Climate cl, float p) {
        float v = 0.5f + 0.5f * p;
        Block b = cl == Climate.WET ? (v < 0.5f ? Blocks.MUD_BRICK_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB)
                : cl == Climate.TEMPERATE ? (v < 0.5f ? Blocks.MOSSY_COBBLESTONE_SLAB : Blocks.COBBLESTONE_SLAB)
                : (v < 0.5f ? Blocks.ANDESITE_SLAB : Blocks.COBBLESTONE_SLAB);
        return b.defaultBlockState();
    }

    private static BlockState stairs(Climate cl, float p) {
        Block b = cl == Climate.WET || cl == Climate.TEMPERATE ? (p < 0.15f ? Blocks.MOSSY_COBBLESTONE_STAIRS : Blocks.COBBLESTONE_STAIRS)
                : (p < 0.15f ? Blocks.ANDESITE_STAIRS : Blocks.COBBLESTONE_STAIRS);
        return b.defaultBlockState();
    }

    /** What lies under a bed material. */
    private static BlockState under(BlockState top) {
        if (top.is(Blocks.SAND) || top.is(Blocks.RED_SAND) || top.is(Blocks.GRAVEL) || top.is(Blocks.CLAY) || top.is(Blocks.MUD))
            return top;
        if (top.is(Blocks.PACKED_MUD) || top.is(Blocks.ROOTED_DIRT)) return Blocks.MUD.defaultBlockState();
        return Blocks.GRAVEL.defaultBlockState();
    }

    private static BlockState waterlogged(BlockState s) {
        return s.hasProperty(BlockStateProperties.WATERLOGGED) ? s.setValue(BlockStateProperties.WATERLOGGED, true) : s;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static final String[] WET = {"swamp", "marsh", "fen", "bog", "mire", "muskeg", "mangrove", "rainforest",
            "cloud_forest", "riparian", "alder_carr", "bottomland", "flooded", "reed_bed", "wet_", "monsoon", "nipa",
            "bofedal", "potholes", "tidal", "bamboo", "tussock_sedge"};
    private static final String[] DRY = {"desert", "dune", "hamada", "salt_flat", "takyr", "badlands", "bajada",
            "slickrock", "painted_hills", "gypsum", "succulent", "karoo", "spiny_thicket", "saline", "thorn_savanna",
            "joshua", "alluvial_fan", "lomas", "inselberg", "balancing_rocks", "slot_canyon", "mallee", "chaparral",
            "steppe", "dry_valley"};

    /**
     * The country's character from its biome alone (not from blocks, which the feature may
     * already have changed in a neighbouring chunk): its warmth, whether it is dry, and the
     * kind of country its name says it is.
     */
    private static Climate climate(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        Holder<Biome> h = ColumnFeatureUtil.biomeAt(level, pos.set(x, y, z));   // never reads a chunk
        Biome b = h.value();
        float t = b.getBaseTemperature();
        String name = h.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
        if (t < 0.25f || name.contains("tundra") || name.contains("glacier") || name.contains("ice")
                || name.contains("polar") || name.contains("arctic") || name.contains("alpine")) return Climate.COLD;
        for (String w : WET) if (name.contains(w)) return Climate.WET;
        if (!b.hasPrecipitation()) return Climate.ARID;
        for (String w : DRY) if (name.contains(w)) return Climate.ARID;
        if (t >= 0.95f) return Climate.WET;
        return Climate.TEMPERATE;
    }

    /** {@link #climate} at a column of the window, inside the chunk or out. */
    private static Climate climateAt(Chunk ch, Window win, int x, int z, BlockPos.MutableBlockPos pos) {
        return climate(ch.level(), pos, x, win.ground[win.k(x, z)], z);
    }

    /** Natural ground a river may change: soil, sediment and rock, not ice, wood or anything built. */
    private static boolean soft(BlockState s) {
        return s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY)
                || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.PACKED_MUD)
                || s.is(BlockTags.TERRACOTTA);
    }

    /** Soil a bank may be made damp in (grass, dirt, mud, moss, sand, gravel; not bare rock or snow). */
    private static boolean shoreSoil(BlockState s) {
        return s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL);
    }

    private static boolean isWater(BlockState s) {
        return s.is(Blocks.WATER) && s.getFluidState().isSource();
    }

    /** Whether a water column has a dry column beside it. */
    private static boolean besideLand(Window win, int x, int z) {
        return !win.water(x - 1, z) || !win.water(x + 1, z) || !win.water(x, z - 1) || !win.water(x, z + 1);
    }

    /**
     * The nearest water to column (x, z) within the damp strip: its top water block, its current
     * and the distance (blocks, chessboard); null if there is none.
     */
    private static int[] nearestWater(Window win, int x, int z) {
        int best = Integer.MAX_VALUE, wl = 0, wf = 0;
        for (int oz = -SHORE; oz <= SHORE; oz++) {
            for (int ox = -SHORE; ox <= SHORE; ox++) {
                int xx = x + ox, zz = z + oz;
                if (!win.water(xx, zz)) continue;
                int dd = Math.max(Math.abs(ox), Math.abs(oz));
                if (dd < best) {
                    best = dd;
                    wl = win.wTop[win.k(xx, zz)];
                    wf = win.flow[win.k(xx, zz)];
                }
            }
        }
        return best == Integer.MAX_VALUE ? null : new int[]{wl, wf, best};
    }

    /** The current of the nearest water column within the damp strip (0 if none). */
    private static int nearestFlow(Window win, int x, int z) {
        int best = Integer.MAX_VALUE, f = 0;
        for (int oz = -SHORE; oz <= SHORE; oz++) {
            for (int ox = -SHORE; ox <= SHORE; ox++) {
                if (!win.water(x + ox, z + oz)) continue;
                int d = ox * ox + oz * oz;
                if (d < best) {
                    best = d;
                    f = win.flow[win.k(x + ox, z + oz)];
                }
            }
        }
        return f;
    }

    /** Places a plant if it can grow there. */
    private static boolean place(WorldGenLevel level, BlockPos pos, BlockState s) {
        if (!s.canSurvive(level, pos)) return false;
        level.setBlock(pos, s, 2);
        return true;
    }

    private static float hash(long seed, int x, int z, int salt) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L);
        h = (h ^ (h >>> 30)) * 0xbf58476d1ce4e5b9L;
        h = (h ^ (h >>> 27)) * 0x94d049bb133111ebL;
        h ^= h >>> 31;
        return (h >>> 40) / (float) (1L << 24);
    }

    private static FastNoiseLite noise(int seed, float frequency) {
        FastNoiseLite f = new FastNoiseLite(seed);
        f.SetNoiseType(FastNoiseLite.NoiseType.OpenSimplex2);
        f.SetFrequency(frequency);
        return f;
    }

    /** The terrain tile holding a column, kept while the columns asked for stay in it. */
    private static final class Tiles {
        final LocalTerrainProvider provider;
        final int size = TerrainDiffusionConfig.tileSize(), shift = Integer.numberOfTrailingZeros(size);
        int x0 = Integer.MIN_VALUE, z0 = Integer.MIN_VALUE;
        HeightmapData data;

        Tiles(LocalTerrainProvider provider) {
            this.provider = provider;
        }

        HeightmapData get(int x, int z) {
            int bx = (x >> shift) << shift, bz = (z >> shift) << shift;
            if (bx != x0 || bz != z0) {
                x0 = bx;
                z0 = bz;
                data = provider.fetchHeightmap(bz, bx, bz + size, bx + size);
            }
            return data;
        }
    }
}

package com.github.xandergos.terraindiffusionmc.worldgen;

import com.github.xandergos.terraindiffusionmc.world.SeaLevelShift;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Snow does not lie on steep ground in Terrain Diffusion worlds: past about 39 degrees (rise over run
 * {@link #SHED_SLOPE}, the slope at which the cold biomes' surface rules lay bare rock) it slides off,
 * so cliffs and steep mountainsides stay bare rock instead of being draped in snow layers.
 *
 * <p>The boundary wanders by {@link #JITTER} with the same edge noise as the {@code slope} surface rule,
 * so the snow edge follows the rock edge. Snow blocks and powder snow as ground cover are already kept off
 * steep ground by the surface rules (their snowy tops only apply below the biome's scree slope); this class
 * covers snow layers: vanilla {@code freeze_top_layer} and the mod's {@code snow_patch} features during
 * world generation (slope of the Terrain Diffusion heightmap, exactly as the surface rules see it), and
 * snowfall during play (slope of the world's own heightmap, so terrain the player changed counts).
 */
public final class SnowSlope {
    /** Rise over run from which no snow lies (39 degrees). */
    public static final float SHED_SLOPE = 0.8f;
    /** How far the threshold wanders along the boundary (as the surface rules' slope jitter). */
    public static final float JITTER = 0.12f;
    /** Horizontal distance of the height samples either side, as {@code slopeAt} uses. */
    private static final int REACH = 2;

    private SnowSlope() {
    }

    private static boolean sheds(float slope, int x, int z) {
        return slope >= SHED_SLOPE + JITTER * TDSurfaceRules.SlopeRuleSource.edgeNoise(x, z);
    }

    /** World generation: whether the generated terrain at column (x, z) is too steep to hold snow. */
    public static boolean tooSteepTerrain(int x, int z) {
        return sheds(TDSurfaceRules.SlopeRuleSource.slopeAt(x, z), x, z);
    }

    /**
     * During play: whether snow falling at {@code pos} (the first free block above the motion-blocking
     * surface) lands on ground too steep to hold it. Only applies in Terrain Diffusion dimensions.
     * Snow on leaves (tree crowns) is left alone, tree trunks next to the column are not taken for
     * terrain, and only chunks already loaded are read (never loads or generates one).
     */
    public static boolean tooSteepInWorld(ServerLevel level, BlockPos pos) {
        if (!SeaLevelShift.isOurs(level.getChunkSource().getGenerator())) return false;
        int x = pos.getX(), z = pos.getZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int c = ground(level, x, z, p);
        // ground() is the top terrain block; anything higher (leaves, a roof over air) is not this slope
        if (c == Integer.MIN_VALUE || pos.getY() > c + 2) return false;
        float gx = axis(c, ground(level, x + REACH, z, p), ground(level, x - REACH, z, p));
        float gz = axis(c, ground(level, x, z + REACH, p), ground(level, x, z - REACH, p));
        return sheds((float) Math.sqrt(gx * gx + gz * gz), x, z);
    }

    /** Height gradient along one axis: central difference, one-sided when a sample is missing. */
    private static float axis(int c, int plus, int minus) {
        boolean hp = plus != Integer.MIN_VALUE, hm = minus != Integer.MIN_VALUE;
        if (hp && hm) return (plus - minus) / (2f * REACH);
        if (hp) return (plus - c) / (float) REACH;
        if (hm) return (c - minus) / (float) REACH;
        return 0f;
    }

    /** Y of the top terrain block of a loaded column, or MIN_VALUE when not loaded or a tree trunk. */
    private static int ground(ServerLevel level, int x, int z, BlockPos.MutableBlockPos p) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return Integer.MIN_VALUE;
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
        if (chunk.getBlockState(p.set(x, y, z)).is(BlockTags.LOGS)) return Integer.MIN_VALUE;
        return y;
    }
}

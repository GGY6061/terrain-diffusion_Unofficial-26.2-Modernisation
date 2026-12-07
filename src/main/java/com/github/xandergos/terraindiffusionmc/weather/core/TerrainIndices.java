package com.github.xandergos.terraindiffusionmc.weather.core;

/**
 * L4 MicroTerrain indices on fine cells (FINAL_ATMOSPHERE §6.1): TPI1/TPI5, priority-flood fill depth with flow
 * accumulation and saddles, slope and aspect, 8 horizons and SVF, valley axis/depth/TAF, coast and lake distance with the
 * outward normal, fetch in 16 directions, surface z0/canopy/albedo, water kind. Pure: the Minecraft side
 * ({@code MicroTerrain}, WP3) fills an {@link Input} from tile heightmaps or the coarse ground.
 * Owner WP3: signatures frozen in B0, bodies are WP3's.
 */
public final class TerrainIndices {
    private TerrainIndices() {}

    /** Fine cell size in blocks: the power of two nearest 240 m/mpb, clamped to 16..64 (64 at scale 8). */
    public static int cellBlocks(double mpb) {
        throw new UnsupportedOperationException("WP3");
    }

    /** Fine ground around a tile: {@code grid} covers the tile plus a halo of ≥ 5 km (horizons, TPI5). Grid2 order. */
    public static final class Input {
        public Grid2 grid;
        public float[] groundM;          // natural ground a.s.l., m
        public byte[] waterKind;         // majority WaterKind ordinal per fine cell
        public float[] canopyM;          // canopy height, m (null = 0)
        public float[] forestFraction;   // 0..1 (null = 0)
        public boolean coarseSource;     // true when the ground is the coarse bicubic fallback
    }

    /** The indices of one tile in its own Grid2 order. */
    public static final class Tile {
        public final Grid2 grid;
        public final float[] groundM, tpi1M, tpi5M, fillDepthM, flowAccumulation, slope, aspectDeg, svf;
        public final float[] valleyAxisX, valleyAxisZ, valleyDepthM, taf;
        public final float[] coastDistM, coastNx, coastNz, lakeDistM, z0M, canopyM, albedo;
        public final byte[] horizonDeg;  // 8 per cell (N, NE, E, SE, S, SW, W, NW), degrees 0..90
        public final byte[] fetchLog;    // 16 per cell, log-coded fetch over water
        public final byte[] waterKind;   // per fine cell
        public final boolean[] saddle;   // gap points between basins
        public boolean coarseSource;

        public Tile(Grid2 grid) {
            this.grid = grid;
            int n = grid.size();
            groundM = grid.newField();
            tpi1M = grid.newField();
            tpi5M = grid.newField();
            fillDepthM = grid.newField();
            flowAccumulation = grid.newField();
            slope = grid.newField();
            aspectDeg = grid.newField();
            svf = grid.newField();
            valleyAxisX = grid.newField();
            valleyAxisZ = grid.newField();
            valleyDepthM = grid.newField();
            taf = grid.newField();
            coastDistM = grid.newField();
            coastNx = grid.newField();
            coastNz = grid.newField();
            lakeDistM = grid.newField();
            z0M = grid.newField();
            canopyM = grid.newField();
            albedo = grid.newField();
            horizonDeg = new byte[8 * n];
            fetchLog = new byte[16 * n];
            waterKind = new byte[n];
            saddle = new boolean[n];
        }
    }

    /** Computes every index of {@code out.grid} from {@code in} (1-3 ms per 32×32 tile). */
    public static void build(Input in, Tile out) {
        throw new UnsupportedOperationException("WP3");
    }
}

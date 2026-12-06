package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider.HeightmapData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.phys.Vec3;

/**
 * River water in the world: the fluid the generator fills river channels with, and the current
 * that carries swimmers, boats, items and mobs downstream.
 *
 * <p>The water level and current of every column come with the terrain tile (see
 * {@code RiverCarver}). The generator's fluid picker fills a river column with water from just
 * below its bed up to the river's surface; everywhere else the usual sea and deep-lava rules
 * apply. The current is applied after vanilla's own water push, only in Terrain Diffusion
 * worlds whose server runs in this game (a dedicated server, or single player), and only from
 * tiles already generated.
 */
public final class RiverWater {
    /** Set while this game runs a Terrain Diffusion world. */
    private static volatile boolean active;

    /** Push per tick at full strength (vanilla flowing water pushes 0.014). */
    private static final double PUSH_MIN = 0.008, PUSH_MAX = 0.022;

    private RiverWater() {
    }

    public static void setActive(boolean on) {
        active = on;
    }

    /** Whether this game runs a Terrain Diffusion world. */
    public static boolean isActive() {
        return active;
    }

    /** True for noise settings whose terrain comes from Terrain Diffusion. */
    public static boolean isTerrainDiffusion(NoiseGeneratorSettings settings) {
        DensityFunction f = settings.noiseRouter().finalDensity();
        if (f instanceof TerrainDiffusionDensityFunction) return true;
        boolean[] found = {false};
        try {
            f.mapAll(d -> {
                if (d instanceof TerrainDiffusionDensityFunction) found[0] = true;
                return d;
            });
        } catch (RuntimeException ignored) {
            return false;
        }
        return found[0];
    }

    // ------------------------------------------------------------------
    // Fluid picker
    // ------------------------------------------------------------------

    private static final class LastTile {
        int x0 = Integer.MIN_VALUE, z0 = Integer.MIN_VALUE;
        long stamp;
        HeightmapData data;
    }

    private static final ThreadLocal<LastTile> LAST = ThreadLocal.withInitial(LastTile::new);
    private static final ThreadLocal<LastTile> LAST_CHANNEL = ThreadLocal.withInitial(LastTile::new);

    private static HeightmapData tile(int x, int z, LastTile t, boolean generate) {
        int size = TerrainDiffusionConfig.tileSize();
        int shift = Integer.numberOfTrailingZeros(size);
        int x0 = (x >> shift) << shift, z0 = (z >> shift) << shift;
        long stamp = LocalTerrainProvider.cacheStamp();
        if (t.x0 == x0 && t.z0 == z0 && t.stamp == stamp && t.data != null) return t.data;
        HeightmapData d = generate
                ? LocalTerrainProvider.getInstance().fetchHeightmap(z0, x0, z0 + size, x0 + size)
                : LocalTerrainProvider.peekTile(x, z);
        t.x0 = x0;
        t.z0 = z0;
        t.stamp = stamp;
        t.data = d;
        return d;
    }

    /** Wraps a generator's fluid picker so river channels fill with water up to the river's surface. */
    public static Aquifer.FluidPicker wrap(Aquifer.FluidPicker base, BlockState water) {
        return (x, y, z) -> {
            LastTile t = LAST.get();
            HeightmapData d = tile(x, z, t, true);
            if (d != null && d.water != null) {
                int lx = x - t.x0, lz = z - t.z0;
                short w = d.water[lz][lx];
                if (w != HeightmapData.NO_WATER) {
                    int level = HeightConverter.convertToMinecraftHeight(w);
                    int ground = HeightConverter.convertToMinecraftHeight(d.heightmap[lz][lx]);
                    // only the channel itself: caves far below the bed keep the usual fluids
                    if (y < level && y >= ground - 2) return new Aquifer.FluidStatus(level, water);
                }
            }
            return base.computeFluid(x, y, z);
        };
    }

    /**
     * Whether column (x, z) lies in a river's channel, in a world since terrain version 4: under
     * running water or on a bar standing out of it (not in a lake, whose shallows keep their
     * trees). Always false in older worlds.
     */
    public static boolean inChannel(int x, int z) {
        if (!WorldTerrain.riverHierarchy()) return false;
        LastTile t = LAST_CHANNEL.get();
        HeightmapData d = tile(x, z, t, true);
        if (d == null || d.water == null || d.flow == null) return false;
        int lx = x - t.x0, lz = z - t.z0;
        int f = d.flow[lz][lx] & 0xffff;
        if (d.water[lz][lx] != HeightmapData.NO_WATER) return (f & 0xff) != 0;   // still water: a lake
        return f == 1;   // RiverCarver.BAR
    }

    // ------------------------------------------------------------------
    // Current
    // ------------------------------------------------------------------

    private static final ThreadLocal<LastTile> LAST_ENTITY = ThreadLocal.withInitial(LastTile::new);

    /** Called after vanilla's water push of an entity that is in water and pushed by fluids. */
    public static void applyCurrent(Entity e) {
        if (!active || e.level().dimension() != Level.OVERWORLD) return;
        int x = (int) Math.floor(e.getX()), z = (int) Math.floor(e.getZ());
        LastTile t = LAST_ENTITY.get();
        HeightmapData d = tile(x, z, t, false);
        if (d == null || d.water == null || d.flow == null) return;
        int lx = x - t.x0, lz = z - t.z0;
        short w = d.water[lz][lx];
        if (w == HeightmapData.NO_WATER) return;
        // only near the river's surface, not in a cave pool beneath it
        int level = HeightConverter.convertToMinecraftHeight(w);
        if (e.getY() > level + 1 || e.getY() < HeightConverter.convertToMinecraftHeight(d.heightmap[lz][lx]) - 3) return;
        int f = d.flow[lz][lx] & 0xffff;
        if ((f & 0xff) == 0) return;   // still water (a lake)
        double angle = (f >>> 8) / 256.0 * 2.0 * Math.PI;
        double strength = (f & 0xff) / 255.0;
        double push = PUSH_MIN + (PUSH_MAX - PUSH_MIN) * strength;
        // after rain upstream the river runs faster
        push *= 1.0 + 0.6 * com.github.xandergos.terraindiffusionmc.weather.WeatherService.recentRain(e.level(), e.getX(), e.getZ());
        Vec3 v = e.getDeltaMovement();
        e.setDeltaMovement(v.x + Math.cos(angle) * push, v.y, v.z + Math.sin(angle) * push);
    }
}

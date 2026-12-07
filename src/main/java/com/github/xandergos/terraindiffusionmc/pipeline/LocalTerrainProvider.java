package com.github.xandergos.terraindiffusionmc.pipeline;

import com.github.xandergos.terraindiffusionmc.infinitetensor.FloatTensor;
import com.github.xandergos.terraindiffusionmc.world.ContinentSize;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Comparator;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Provides terrain heightmap and biome data from the local WorldPipeline.
 *
 * <p>When scale=1 the pipeline is sampled at native model resolution directly.
 * When scale>1 the pipeline is sampled at native resolution and the result is
 * bilinearly upsampled, giving 1 block = nativeResolution/scale.
 */
public final class LocalTerrainProvider {
    private static final Logger LOG = LoggerFactory.getLogger(LocalTerrainProvider.class);

    private static final float NATIVE_RESOLUTION = WorldPipelineModelConfig.nativeResolution();

    private static final FastNoiseLite ELEV_NOISE_COARSE = makeFnl(99999, 1f/24f, 3, 2f, 0.5f);
    private static final FastNoiseLite ELEV_NOISE_FINE   = makeFnl(88888, 1f/6f,  2, 2f, 0.6f);

    private static FastNoiseLite makeFnl(int seed, float freq, int oct, float lac, float gain) {
        FastNoiseLite fnl = new FastNoiseLite(seed);
        fnl.SetNoiseType(FastNoiseLite.NoiseType.Perlin);
        fnl.SetFrequency(freq);
        fnl.SetFractalType(FastNoiseLite.FractalType.FBm);
        fnl.SetFractalOctaves(oct);
        fnl.SetFractalLacunarity(lac);
        fnl.SetFractalGain(gain);
        return fnl;
    }

    public static final class HeightmapData {
        public final short[][] heightmap;
        public final short[][] biomeIds;
        /** Mean elevation (m) within ~1 km, for geology: how far the strata are uplifted. May be null. */
        public final short[][] regional;
        /** River water surface (m) per column, {@link #NO_WATER} where there is none; null when the tile has no river. */
        public final short[][] water;
        /** River current per column (angle in the high byte, 256 steps from +X towards +Z; strength in the low byte), or null. */
        public final short[][] flow;
        public final int width;
        public final int height;

        public static final short NO_WATER = RiverCarver.NO_WATER;

        public HeightmapData(short[][] heightmap, short[][] biomeIds, int width, int height) {
            this(heightmap, biomeIds, null, null, width, height);
        }

        public HeightmapData(short[][] heightmap, short[][] biomeIds, short[][] regional, int width, int height) {
            this(heightmap, biomeIds, regional, null, width, height);
        }

        public HeightmapData(short[][] heightmap, short[][] biomeIds, short[][] regional, short[][] water,
                             int width, int height) {
            this(heightmap, biomeIds, regional, water, null, width, height);
        }

        public HeightmapData(short[][] heightmap, short[][] biomeIds, short[][] regional, short[][] water,
                             short[][] flow, int width, int height) {
            this.heightmap = heightmap;
            this.biomeIds  = biomeIds;
            this.regional  = regional;
            this.water     = water;
            this.flow      = flow;
            this.width     = width;
            this.height    = height;
        }
    }

    /**
     * A tile is a function of its block window, the world scale and the seed. All three are in
     * the key, so a tile made before the world's scale and seed were known (vanilla starts its
     * stronghold search while the level is still loading) can never be served afterwards.
     */
    private static record CacheKey(int i1, int j1, int i2, int j2, int scale, long seed, int options) {}
    private static record CacheEntry(HeightmapData data, AtomicLong lastAccessed) {}

    private static final int MAX_CACHE_SIZE = 64;
    private static final int MAX_CACHE_SIZE_HEADROOM = 8;
    private static final Map<CacheKey, CacheEntry> CACHE = new ConcurrentHashMap<>();
    private static final AtomicLong CACHE_CLOCK = new AtomicLong();
    private static final Map<CacheKey, Future<HeightmapData>> PENDING = new ConcurrentHashMap<>();
    /** Single thread for pipeline.get() so MemoryTileStore is not accessed concurrently. */
    private static final ExecutorService INFERENCE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "terrain-diffusion-inference");
        t.setDaemon(true);
        return t;
    });

    private static volatile LocalTerrainProvider INSTANCE;
    private static long instanceSeed;
    /** The continent size the pipeline is built for; part of every tile's cache key, like the seed. */
    private static volatile ContinentSize instanceContinents = ContinentSize.DEFAULT;

    private final WorldPipeline pipeline;

    private static final Object INIT_LOCK = new Object();

    private LocalTerrainProvider(long seed, ContinentSize continents, PipelineModels models) {
        this.pipeline = new WorldPipeline(seed, continents, models);
    }

    /**
     * Seed is 64-bit world seed; the continent size is the current world's ({@link ContinentSize#current()}).
     * Creates provider once; later worlds only update seed and continent size and clear caches (lightweight).
     * They are switched on the inference thread, between tiles, never under a tile being computed.
     */
    public static synchronized void init(long seed) {
        PipelineModels.awaitLoad();
        PipelineModels models = PipelineModels.getInstance();
        if (models == null) throw new IllegalStateException("PipelineModels failed to load");
        ContinentSize continents = ContinentSize.current();
        if (INSTANCE == null) {
            INSTANCE = new LocalTerrainProvider(seed, continents, models);
            instanceSeed = seed;
            instanceContinents = continents;
        } else if (instanceSeed != seed || instanceContinents != continents) {
            LocalTerrainProvider provider = INSTANCE;
            try {
                submitToInferenceThread(() -> {
                    provider.pipeline.setWorld(seed, continents);
                    return null;
                });
            } catch (Exception e) {
                throw new RuntimeException("Failed to switch the terrain seed", e);
            }
            instanceSeed = seed;
            instanceContinents = continents;
            CACHE.clear();
            PENDING.clear();
        }
    }

    public static LocalTerrainProvider getInstance() {
        if (INSTANCE != null) return INSTANCE;

        synchronized(INIT_LOCK) {
            if (INSTANCE != null) return INSTANCE;
            PipelineModels.awaitLoad();
            PipelineModels models = PipelineModels.getInstance();
            if (models == null) throw new IllegalStateException("PipelineModels failed to load");
            INSTANCE = new LocalTerrainProvider(0L, ContinentSize.current(), models);
            instanceSeed = 0L;
            instanceContinents = ContinentSize.current();
        }

        return INSTANCE;
    }

    public static void clearCache() {
        CACHE.clear();
        PENDING.clear();
    }

    // =========================================================================
    // Explorer API — all pipeline calls routed through INFERENCE_EXECUTOR
    // =========================================================================

    /** Returns the current world seed used by the pipeline. */
    public static long getSeed() {
        return instanceSeed;
    }

    /** Returns the continent size the pipeline is built for. */
    public static ContinentSize getContinentSize() {
        return instanceContinents;
    }

    /**
     * Run elevation and climate inference on the inference thread.
     *
     * @return float[2]: [0] = elev (H*W), [1] = climate (5*H*W, or null)
     */
    public static float[][] getPipelineData(int i1, int j1, int i2, int j2, boolean withClimate) throws Exception {
        return submitToInferenceThread(() -> getInstance().pipeline.get(i1, j1, i2, j2, withClimate));
    }

    /**
     * Fetch a coarse tensor slice on the inference thread.
     * Coordinates are in coarse index units (1 unit = 256 native pixels).
     *
     * @return FloatTensor with shape [7, ci1-ci0, cj1-cj0]
     */
    public static FloatTensor getPipelineCoarse(int ci0, int cj0, int ci1, int cj1) throws Exception {
        return submitToInferenceThread(() -> getInstance().pipeline.getCoarseSlice(ci0, cj0, ci1, cj1));
    }

    /**
     * Change the world seed used by the pipeline and clear all caches.
     * Note: this also affects terrain generation for new Minecraft chunks.
     */
    public static void changeSeedFromExplorer(long newSeed) throws Exception {
        submitToInferenceThread(() -> {
            LocalTerrainProvider provider = getInstance();
            // the open world's continent size (Default with no world open)
            ContinentSize continents = ContinentSize.current();
            provider.pipeline.setWorld(newSeed, continents);
            instanceSeed = newSeed;
            instanceContinents = continents;
            CACHE.clear();
            PENDING.clear();
            return null;
        });
    }

    /**
     * Hydrology of a block of coarse cells (rows ci0..ci1, columns cj0..cj1), solved on the
     * inference thread. For the explorer and tools; terrain generation calls the network directly.
     */
    public static com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork.Cell[] getHydroCells(
            int ci0, int cj0, int ci1, int cj1) throws Exception {
        return submitToInferenceThread(() -> {
            var net = getInstance().pipeline.hydro();
            var out = new com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork.Cell[(ci1 - ci0) * (cj1 - cj0)];
            for (int i = ci0; i < ci1; i++)
                for (int j = cj0; j < cj1; j++)
                    out[(i - ci0) * (cj1 - cj0) + (j - cj0)] = net.cell(i, j);
            return out;
        });
    }

    /** River courses of a block of coarse cells (rows ci0..ci1, columns cj0..cj1), for the explorer and tools. */
    public static com.github.xandergos.terraindiffusionmc.hydro.RiverRouter.CellRivers[] getRiverCells(
            int ci0, int cj0, int ci1, int cj1) throws Exception {
        return submitToInferenceThread(() -> {
            var router = getInstance().pipeline.rivers();
            var out = new com.github.xandergos.terraindiffusionmc.hydro.RiverRouter.CellRivers[(ci1 - ci0) * (cj1 - cj0)];
            for (int i = ci0; i < ci1; i++)
                for (int j = cj0; j < cj1; j++)
                    out[(i - ci0) * (cj1 - cj0) + (j - cj0)] = router.cell(i, j);
            return out;
        });
    }

    /**
     * Elevation (m), mean temperature (degC), annual precipitation (mm), temperature seasonality
     * (BIO4) and precipitation seasonality (BIO15, %) of coarse cell (ci, cj) where the drainage
     * network has already been solved there, else null. Never computes; safe
     * from any thread.
     */
    public static float[] peekClimate(int ci, int cj) {
        LocalTerrainProvider p = INSTANCE;
        if (p == null) return null;
        var h = p.pipeline.hydro();
        return h != null ? h.peekClimate(ci, cj) : null;
    }

    /** Regions of the drainage network asked for by {@link #requestClimate} and not solved yet. */
    private static final java.util.Set<Long> CLIMATE_REQUESTS = ConcurrentHashMap.newKeySet();
    /** At most this many such regions queued at once, so they never hold up the terrain for long. */
    private static final int MAX_CLIMATE_REQUESTS = 2;

    /**
     * Has the drainage network's region holding coarse cell (ci, cj) solved on the inference thread,
     * so {@link #peekClimate} answers there afterwards. The terrain solves regions only where it makes
     * new ground: in a world loaded where all the ground is made already, the weather would otherwise
     * never know the climate. Returns at once; safe from any thread.
     */
    public static void requestClimate(int ci, int cj) {
        LocalTerrainProvider p = INSTANCE;
        if (p == null || p.pipeline.hydro() == null) return;
        long key = com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork.regionKey(ci, cj);
        if (CLIMATE_REQUESTS.size() >= MAX_CLIMATE_REQUESTS || !CLIMATE_REQUESTS.add(key)) return;
        try {
            INFERENCE_EXECUTOR.execute(() -> {
                try {
                    var h = p.pipeline.hydro();
                    if (h != null && h.peekClimate(ci, cj) == null) h.solveRegion(ci, cj);
                } catch (Throwable e) {
                    LOG.warn("Could not solve the climate around coarse cell ({}, {})", ci, cj, e);
                } finally {
                    CLIMATE_REQUESTS.remove(key);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            CLIMATE_REQUESTS.remove(key);
        }
    }

    /** Low-frequency elevation (m) at latent resolution, for the explorer and tools. */
    public static float[] getLowfreq(int li0, int lj0, int li1, int lj1) throws Exception {
        return submitToInferenceThread(() -> getInstance().pipeline.getLowfreqElevation(li0, lj0, li1, lj1));
    }

    /** Change to a random new seed; returns the new seed value. */
    public static long generateRandomSeedFromExplorer() throws Exception {
        long newSeed = new Random().nextLong();
        changeSeedFromExplorer(newSeed);
        return newSeed;
    }

    /**
     * The cached tile holding block column (x, z), or null when it has not been generated: never
     * starts generation, so it is safe on the client and in entity ticks.
     */
    public static HeightmapData peekTile(int x, int z) {
        int tileSize = com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig.tileSize();
        int shift = Integer.numberOfTrailingZeros(tileSize);
        int x0 = (x >> shift) << shift, z0 = (z >> shift) << shift;
        CacheEntry e = CACHE.get(new CacheKey(z0, x0, z0 + tileSize, x0 + tileSize, WorldScaleManager.getCurrentScale(),
                instanceSeed, worldOptions()));
        return e != null ? e.data : null;
    }

    /**
     * Changes whenever the tiles served for a block position may change (scale, seed or biome
     * toggles), so callers may keep the last tile they fetched while it stays the same.
     */
    public static long cacheStamp() {
        return instanceSeed * 31L + WorldScaleManager.getCurrentScale() * 1_000_003L + worldOptions();
    }

    /**
     * The world's settings that change its tiles (biomes switched off, rivers on or off, terrain
     * version, continent size), as one number: part of every tile's cache key.
     */
    private static int worldOptions() {
        return ((com.github.xandergos.terraindiffusionmc.world.AzonalBiomeToggles.version() * 2
                + (com.github.xandergos.terraindiffusionmc.world.WorldRivers.enabled() ? 1 : 0)) * 8
                + com.github.xandergos.terraindiffusionmc.world.WorldTerrain.version()) * 8
                + instanceContinents.ordinal();
    }

    /** This world's river courses, or null when the world has no rivers. Inference thread only. */
    private com.github.xandergos.terraindiffusionmc.hydro.RiverRouter rivers() {
        return com.github.xandergos.terraindiffusionmc.world.WorldRivers.enabled() ? pipeline.rivers() : null;
    }

    private static <T> T submitToInferenceThread(Callable<T> task) throws Exception {
        return INFERENCE_EXECUTOR.submit(task).get();
    }

    /**
     * Fetch heightmap for a block-coordinate region (i=Z, j=X).
     * Coordinates are in block space; scale from config determines blocks per native pixel.
     * Blocks the calling thread until the tile is ready (one tile can take 10–30+ seconds).
     * If the caller is the server or a chunk worker, the game will stall until this returns.
     */
    public HeightmapData fetchHeightmap(int i1, int j1, int i2, int j2) {
        CacheKey key = new CacheKey(i1, j1, i2, j2, WorldScaleManager.getCurrentScale(), instanceSeed,
                worldOptions());
        CacheEntry cached = CACHE.get(key);
        if (cached != null) {
            cached.lastAccessed.set(CACHE_CLOCK.incrementAndGet());
            return cached.data;
        }

        return this.genHeightmap(key, i1, j1, i2, j2);
    }

    private HeightmapData genHeightmap(CacheKey key, int i1, int j1, int i2, int j2) {
        int scale = key.scale();
        FutureTask<HeightmapData> task = new FutureTask<>(() -> {
            // the seed may have been switched since this tile was asked for: then it belongs to
            // no world any more, so it is computed for the caller but not kept
            boolean current = pipeline.getSeed() == key.seed()
                    && pipeline.getContinentSize() == instanceContinents
                    && worldOptions() == key.options();
            long computedWindowCountBefore = pipeline.getTotalComputedWindowCount();
            HeightmapData data = scale <= 1
                    ? handle1x(i1, j1, i2, j2)
                    : handleUpsampled(i1, j1, i2, j2, scale);
            long computedWindowCountAfter = pipeline.getTotalComputedWindowCount();

            long newlyComputedWindowCount = computedWindowCountAfter - computedWindowCountBefore;
            int regionWidth = j2 - j1;
            int regionHeight = i2 - i1;
            LOG.info(
                    "Terrain Diffusion ({}) finished generating region {}x{} ({} newly computed windows)",
                    OnnxModel.getResolvedInferenceProvider(), regionWidth, regionHeight, newlyComputedWindowCount);
            if (current) {
                CACHE.put(key, new CacheEntry(data, new AtomicLong(CACHE_CLOCK.incrementAndGet())));
                evictLruTo(MAX_CACHE_SIZE);
            }
            PENDING.remove(key);
            return data;
        });
        Future<HeightmapData> existing = PENDING.putIfAbsent(key, task);
        FutureTask<HeightmapData> toRun = (existing == null) ? task : (FutureTask<HeightmapData>) existing;
        if (existing == null) {
            int regionWidth = j2 - j1;
            int regionHeight = i2 - i1;
            LOG.info(
                    "Terrain Diffusion ({}) uncached region requested: ({}, {})-({}, {}) size {}x{}",
                    OnnxModel.getResolvedInferenceProvider(), j1, i1, j2, i2, regionWidth, regionHeight);
            INFERENCE_EXECUTOR.submit(toRun);
        }
        try {
            return toRun.get();
        } catch (Exception e) {
            PENDING.remove(key);
            throw new RuntimeException("Terrain tile failed: " + key, e);
        }
    }

    private static void evictLruTo(int maxSize) {
        int headroomHalf = MAX_CACHE_SIZE_HEADROOM / 2;
        if (CACHE.size() > maxSize + headroomHalf) {
            CACHE.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> e.getValue().lastAccessed.get()))
                .limit(MAX_CACHE_SIZE_HEADROOM)
                .map(Map.Entry::getKey)
                .forEach(CACHE::remove);
        }
    }

    // =========================================================================
    // Scale == 1: block coords == native pixel coords
    // =========================================================================

    private HeightmapData handle1x(int i1, int j1, int i2, int j2) {
        NativeBiomes nb = classifyNative(i1, j1, i2, j2);
        int H = i2 - i1, W = j2 - j1;
        // rivers are cut into a window one pixel wider, so the banks beside every channel are known
        float[] big = nb.elevPadded().clone();
        RiverCarver.Result rivers = RiverCarver.carve(big, H + 2, W + 2, i1 - 1, j1 - 1, 1, rivers());
        return buildHeightmapData(cropInner(big, H, W), nb.biomes(), nb.regional(), rivers, H, W);
    }

    /** Elevation (m) and biome ids of a window at native model resolution; elevPadded has one more pixel per side. */
    public record NativeBiomes(float[] elev, short[] biomes, float[] regional, int height, int width,
                               float[] elevPadded) {}

    /**
     * Classifies a window of native pixels (i = Z, j = X) exactly as a scale-1 world would, for the
     * explorer's biome map. Runs on the inference thread.
     */
    public static NativeBiomes getPipelineBiomes(int i1, int j1, int i2, int j2) throws Exception {
        return submitToInferenceThread(() -> getInstance().classifyNative(i1, j1, i2, j2));
    }

    /**
     * Rivers and lakes of a window of native pixels (i = Z, j = X), carved as a scale-1 world
     * would carve them, for the explorer's map.
     *
     * @param elev elevation (m) with the channels and lake beds cut in
     * @param kind per pixel 0 dry, 1 river, 2 lake; null when no water lies in the window or the
     *             world has no rivers
     */
    public record NativeWater(float[] elev, byte[] kind, int height, int width) {
        public static final byte RIVER = 1, LAKE = 2;
    }

    /** See {@link NativeWater}. Runs on the inference thread. */
    public static NativeWater getPipelineWater(int i1, int j1, int i2, int j2) throws Exception {
        return submitToInferenceThread(() -> getInstance().waterNative(i1, j1, i2, j2));
    }

    private NativeWater waterNative(int i1, int j1, int i2, int j2) {
        int H = i2 - i1, W = j2 - j1;
        // one pixel wider, as for a tile, so the banks beside every channel are known
        float[] big = pipeline.get(i1 - 1, j1 - 1, i2 + 1, j2 + 1, false)[0].clone();
        RiverCarver.Result r = RiverCarver.carve(big, H + 2, W + 2, i1 - 1, j1 - 1, 1, rivers());
        float[] elev = cropInner(big, H, W);
        byte[] kind = null;
        if (r != null) {
            kind = new byte[H * W];
            short[] wf = cropInner(r.water(), H, W), ff = cropInner(r.flow(), H, W);
            for (int p = 0; p < H * W; p++) {
                if (wf[p] != RiverCarver.NO_WATER) kind[p] = (ff[p] & 0xff) == 0 ? NativeWater.LAKE : NativeWater.RIVER;
            }
        }
        return new NativeWater(elev, kind, H, W);
    }

    private NativeBiomes classifyNative(int i1, int j1, int i2, int j2) {
        int H = i2 - i1, W = j2 - j1;

        // Landform metrics need a wide elevation window; the slope stencil needs 1 pixel.
        int P = LandformMetrics.PAD;
        int bH = H + 2 * P, bW = W + 2 * P;
        float[] elevBig = pipeline.get(i1 - P, j1 - P, i2 + P, j2 + P, false)[0];
        float[] terrain = cropChannels(LandformMetrics.compute(elevBig, bH, bW), LandformMetrics.CHANNELS,
                bH, bW, P, P, H, W);
        float[] elevPadded = cropChannels(elevBig, 1, bH, bW, P - 1, P - 1, H + 2, W + 2);

        float[][] out = pipeline.get(i1, j1, i2, j2, true);
        float[] elevFlat = out[0];
        float[] climate  = out[1];

        WaterContext water = WaterContext.compute(H, W, i1, j1, 1, rivers(), pipeline.hydro());
        short[] biomeFlat = BiomeClassifier.classify(elevFlat, climate, terrain, i1, j1, elevPadded, H, W, NATIVE_RESOLUTION, water);
        return new NativeBiomes(elevFlat, biomeFlat, regionalElevation(elevFlat, terrain, H * W), H, W, elevPadded);
    }

    // =========================================================================
    // Scale > 1: pipeline at native res → bilinear upsample to block res
    // =========================================================================

    private HeightmapData handleUpsampled(int i1, int j1, int i2, int j2, int scale) {
        int H = i2 - i1, W = j2 - j1;
        float pixelSizeM = NATIVE_RESOLUTION / scale;

        // Convert block coords to native pixel coords
        int i1n = Math.floorDiv(i1, scale);
        int j1n = Math.floorDiv(j1, scale);
        int i2n = -Math.floorDiv(-i2, scale);
        int j2n = -Math.floorDiv(-j2, scale);

        // Native padding: 1 for the slope stencil and banks, 2 for bicubic (1 for bilinear), and 2
        // more for the coastline blur, with one to spare. Every upsampled value reads only native
        // pixels near it, so the padding changes nothing but which pixels are fetched.
        int pad = 6;
        int i1p = i1n - pad, j1p = j1n - pad;
        int i2p = i2n + pad, j2p = j2n + pad;
        int nH = i2p - i1p, nW = j2p - j1p;

        float[][] out = pipeline.get(i1p, j1p, i2p, j2p, true);
        float[] elevNativeFlat    = out[0];
        float[] climateNativeFlat = out[1];

        // Upsample elevation: (nH, nW) → (nH*scale, nW*scale); smooth (bicubic) in worlds made
        // since terrain version 2, bilinear in older ones so their new chunks still join the old
        float[][] elevNative2D = to2D(elevNativeFlat, nH, nW);
        float[][] elevUp = com.github.xandergos.terraindiffusionmc.world.WorldTerrain.smoothUpsampling()
                ? LaplacianUtils.bicubicResize(elevNative2D, nH * scale, nW * scale)
                : LaplacianUtils.bilinearResize(elevNative2D, nH * scale, nW * scale);
        if (com.github.xandergos.terraindiffusionmc.world.WorldTerrain.smoothUpsampling()) {
            smoothCoastline(elevUp, elevNative2D, nH, nW, scale);
        }

        // Crop offsets in the upsampled array
        int padUp   = pad * scale;
        int offsetI = i1 - i1n * scale;
        int offsetJ = j1 - j1n * scale;
        int cropI1  = padUp + offsetI;
        int cropJ1  = padUp + offsetJ;

        float[] elevSmooth = cropFlat(elevUp, cropI1,     cropJ1,     H,   W,   nH * scale, nW * scale);
        float[] elevPadded = cropFlat(elevUp, cropI1 - 1, cropJ1 - 1, H+2, W+2, nH * scale, nW * scale);

        // Upsample climate (4, nH, nW) → (4, H, W)
        float[] climate = upsampleClimate(climateNativeFlat, nH, nW, cropI1, cropJ1, H, W, scale, nH * scale, nW * scale);

        // final elevation one pixel wider than the tile, for the river banks
        float[] elevSmoothBig = cropFlat(elevUp, cropI1 - 1, cropJ1 - 1, H + 2, W + 2, nH * scale, nW * scale);
        float[] elevPaddedBig = cropFlat(elevUp, cropI1 - 2, cropJ1 - 2, H + 4, W + 4, nH * scale, nW * scale);
        float[] elevOutBig = addElevationNoise(elevSmoothBig, elevPaddedBig, i1 - 1, j1 - 1, H + 2, W + 2, pixelSizeM);
        RiverCarver.Result rivers = RiverCarver.carve(elevOutBig, H + 2, W + 2, i1 - 1, j1 - 1, scale, rivers());
        float[] elevOut = cropInner(elevOutBig, H, W);

        // Landform metrics on a wider native window, cropped to the 2-pixel window above and upsampled alike.
        int P = LandformMetrics.PAD;
        int bH = (i2n - i1n) + 2 * P, bW = (j2n - j1n) + 2 * P;
        float[] elevBig = pipeline.get(i1n - P, j1n - P, i2n + P, j2n + P, false)[0];
        float[] landBig = LandformMetrics.compute(elevBig, bH, bW);
        float[] landNative = cropChannels(landBig, LandformMetrics.CHANNELS, bH, bW, P - pad, P - pad, nH, nW);
        float[] terrain = upsampleChannels(landNative, LandformMetrics.CHANNELS, nH, nW, cropI1, cropJ1, H, W,
                nH * scale, nW * scale);

        WaterContext water = WaterContext.compute(H, W, i1, j1, scale, rivers(), pipeline.hydro());
        short[] biomeFlat = BiomeClassifier.classify(elevSmooth, climate, terrain, i1, j1, elevPadded, H, W, pixelSizeM, water);
        return buildHeightmapData(elevOut, biomeFlat, regionalElevation(elevSmooth, terrain, H * W), rivers, H, W);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    /**
     * Elevations beyond this many metres from sea level count alike when the shore is smoothed,
     * so a cliff does not pull the smoothed shoreline out to sea (nor a deep trench pull it inland).
     */
    private static final float COAST_CAP = 8f;

    /** Gaussian weights (sigma 0.8 px) at offsets -2..2: about one model pixel of blur. */
    private static final float[] COAST_BLUR = coastBlur();

    private static float[] coastBlur() {
        float[] k = new float[5];
        float sum = 0f;
        for (int i = 0; i < 5; i++) sum += k[i] = (float) Math.exp(-0.5 * (i - 2) * (i - 2) / (0.8 * 0.8));
        for (int i = 0; i < 5; i++) k[i] /= sum;
        return k;
    }

    /**
     * Smooth coastlines (terrain version 2). The model draws a shore as a sharp land-sea edge
     * sampled every 30 m, so whatever the interpolation the shoreline keeps one step per model
     * pixel: from above, a staircase of steps {@code scale} blocks long. Here the side of the
     * shore a block lies on is taken from the model elevation, capped at {@link #COAST_CAP} metres
     * either side of the sea and blurred by about one pixel, whose zero line is a smooth curve
     * through the middle of the staircase. Blocks on the wrong side of that curve (within about a model
     * pixel of the shore) are brought to just above or just below the sea; every other height,
     * coastal cliffs included, stays as it was.
     *
     * @param up  upsampled elevation (m), changed in place
     * @param nat the native elevation it was upsampled from
     */
    private static void smoothCoastline(float[][] up, float[][] nat, int nH, int nW, int scale) {
        boolean land = false, sea = false;
        for (float[] row : nat) {
            for (float v : row) {
                if (v >= 0f) land = true; else sea = true;
            }
        }
        if (!land || !sea) return;   // no shore in this window
        float[][] tmp = new float[nH][nW], blurred = new float[nH][nW];
        for (int r = 0; r < nH; r++) {
            for (int c = 0; c < nW; c++) {
                float v = 0f;
                for (int k = 0; k < 5; k++) {
                    float e = nat[r][Math.max(0, Math.min(nW - 1, c + k - 2))];
                    v += COAST_BLUR[k] * Math.max(-COAST_CAP, Math.min(COAST_CAP, e));
                }
                tmp[r][c] = v;
            }
        }
        for (int r = 0; r < nH; r++) {
            for (int c = 0; c < nW; c++) {
                float v = 0f;
                for (int k = 0; k < 5; k++) v += COAST_BLUR[k] * tmp[Math.max(0, Math.min(nH - 1, r + k - 2))][c];
                blurred[r][c] = v;
            }
        }
        float[][] side = LaplacianUtils.bicubicResize(blurred, up.length, up[0].length);
        for (int r = 0; r < up.length; r++) {
            for (int c = 0; c < up[0].length; c++) {
                float e = up[r][c], s = side[r][c];
                if (s >= 0f && e < 0f) up[r][c] = 0f;          // land by the smooth shore: just above the sea
                else if (s < 0f && e >= 0f) up[r][c] = -1f;    // sea by the smooth shore
            }
        }
    }

    private float[] addElevationNoise(float[] elevSmooth, float[] elevPadded,
                                       int i1, int j1, int H, int W, float pixelSizeM) {
        float[] slopeGradient = sobelGradient(elevPadded, H + 2, W + 2, H, W);
        float[] elevOut = elevSmooth.clone();
        float normFactor = 40f * pixelSizeM / NATIVE_RESOLUTION;
        float ampC = 100f * pixelSizeM / NATIVE_RESOLUTION;
        float ampF = 70f  * pixelSizeM / NATIVE_RESOLUTION;
        boolean smooth = com.github.xandergos.terraindiffusionmc.world.WorldTerrain.smoothUpsampling();

        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                int idx = r * W + c;
                float e = elevSmooth[idx];
                if (e < 0f) continue;

                float grad = slopeGradient[idx];
                float sf = Math.min(1f, grad / normFactor);
                sf = sf * sf * (float) Math.sqrt(sf);

                float nx = j1 + c, ny = i1 + r;
                elevOut[idx] = e
                        + ELEV_NOISE_COARSE.GetNoise(nx, ny) * ampC * sf
                        + ELEV_NOISE_FINE.GetNoise(nx, ny)   * ampF * sf;
                // in smooth-coast worlds the roughening never sinks land under the sea
                if (smooth) elevOut[idx] = Math.max(0f, elevOut[idx]);
            }
        }
        return elevOut;
    }

    private static float[] sobelGradient(float[] padded, int pH, int pW, int H, int W) {
        final float[] SOBEL_X = {-1,0,1, -2,0,2, -1,0,1};
        final float[] SOBEL_Y = {-1,-2,-1, 0,0,0, 1,2,1};
        float[] result = new float[H * W];
        for (int r = 0; r < H; r++) {
            for (int c = 0; c < W; c++) {
                float dx = 0, dy = 0;
                for (int k = 0; k < 9; k++) {
                    float v = padded[(r + k/3) * pW + (c + k%3)];
                    dx += v * SOBEL_X[k];
                    dy += v * SOBEL_Y[k];
                }
                dx /= 8f; dy /= 8f;
                result[r * W + c] = (float) Math.sqrt(dx * dx + dy * dy);
            }
        }
        return result;
    }

    private static float[] upsampleClimate(float[] climNative, int nH, int nW,
                                            int cropI1, int cropJ1, int H, int W,
                                            int scale, int upH, int upW) {
        if (climNative == null) return null;
        return upsampleChannels(climNative, 4, nH, nW, cropI1, cropJ1, H, W, upH, upW);
    }

    /** Bilinearly upsample the first {@code channels} planes of a (C, nH, nW) array and crop to (channels, H, W). */
    private static float[] upsampleChannels(float[] climNative, int channels, int nH, int nW,
                                            int cropI1, int cropJ1, int H, int W, int upH, int upW) {
        float[] result = new float[channels * H * W];
        for (int ch = 0; ch < channels; ch++) {
            float[][] chNative = new float[nH][nW];
            for (int r = 0; r < nH; r++)
                System.arraycopy(climNative, ch * nH * nW + r * nW, chNative[r], 0, nW);
            float[][] chUp = LaplacianUtils.bilinearResize(chNative, upH, upW);
            for (int r = 0; r < H; r++)
                for (int c = 0; c < W; c++)
                    result[ch * H * W + r * W + c] = chUp[cropI1 + r][cropJ1 + c];
        }
        return result;
    }

    /** Crop a (C, srcH, srcW) row-major array to (C, H, W) starting at (r0, c0). */
    private static float[] cropChannels(float[] src, int channels, int srcH, int srcW, int r0, int c0, int H, int W) {
        float[] out = new float[channels * H * W];
        for (int ch = 0; ch < channels; ch++) {
            int so = ch * srcH * srcW, oo = ch * H * W;
            for (int r = 0; r < H; r++)
                System.arraycopy(src, so + (r0 + r) * srcW + c0, out, oo + r * W, W);
        }
        return out;
    }

    private static float[] cropFlat(float[][] src, int r0, int c0, int H, int W, int srcH, int srcW) {
        float[] out = new float[H * W];
        for (int r = 0; r < H; r++) {
            int sr = Math.max(0, Math.min(srcH - 1, r0 + r));
            for (int c = 0; c < W; c++)
                out[r * W + c] = src[sr][Math.max(0, Math.min(srcW - 1, c0 + c))];
        }
        return out;
    }

    private static float[][] to2D(float[] flat, int H, int W) {
        float[][] a = new float[H][W];
        for (int r = 0; r < H; r++) System.arraycopy(flat, r * W, a[r], 0, W);
        return a;
    }

    /** Elevation minus the 1 km topographic position index: the mean elevation within ~1 km. */
    private static float[] regionalElevation(float[] elev, float[] terrain, int n) {
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = elev[i] - terrain[n + i];
        return out;
    }

    /** The (H, W) interior of an (H + 2, W + 2) array. */
    private static float[] cropInner(float[] big, int H, int W) {
        float[] out = new float[H * W];
        for (int r = 0; r < H; r++) System.arraycopy(big, (r + 1) * (W + 2) + 1, out, r * W, W);
        return out;
    }

    private static short[] cropInner(short[] big, int H, int W) {
        short[] out = new short[H * W];
        for (int r = 0; r < H; r++) System.arraycopy(big, (r + 1) * (W + 2) + 1, out, r * W, W);
        return out;
    }

    private static HeightmapData buildHeightmapData(float[] elevFlat, short[] biomeFlat, float[] regionalFlat,
                                                    RiverCarver.Result rivers, int H, int W) {
        short[][] water = null, flow = null;
        if (rivers != null) {
            short[] wf = cropInner(rivers.water(), H, W), ff = cropInner(rivers.flow(), H, W);
            water = new short[H][W];
            flow = new short[H][W];
            for (int r = 0; r < H; r++) {
                System.arraycopy(wf, r * W, water[r], 0, W);
                System.arraycopy(ff, r * W, flow[r], 0, W);
            }
        }
        short[][] heightmap = new short[H][W];
        short[][] biomeIds  = new short[H][W];
        short[][] regional  = new short[H][W];
        for (int r = 0; r < H; r++)
            for (int c = 0; c < W; c++) {
                float e = elevFlat[r * W + c];
                heightmap[r][c] = (short) Math.max(-32768, Math.min(32767, (int) Math.floor(e)));
                biomeIds[r][c]  = biomeFlat[r * W + c];
                regional[r][c]  = (short) Math.max(-32768, Math.min(32767, Math.round(regionalFlat[r * W + c])));
            }
        return new HeightmapData(heightmap, biomeIds, regional, water, flow, W, H);
    }
}

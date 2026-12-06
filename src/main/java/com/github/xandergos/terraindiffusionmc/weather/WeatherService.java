package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs the regional weather of a Terrain Diffusion overworld on the server: answers where it
 * rains, snows and thunders for the game's own checks (snow cover, lightning, mobs and blocks in
 * the rain), and tells every player the weather where they stand, for the sky, the rain or snow
 * they see, the clouds and the weather display: the temperature and humidity at their altitude
 * and the wind as the land around them shapes it ({@link LocalWind}).
 *
 * <p>Vanilla's single world-wide weather cycle is set aside while this runs. The {@code /weather}
 * command still works: it puts every place under clear sky, rain or thunder for its duration.
 */
public final class WeatherService {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(WeatherService.class);
    private static final float RES = WorldPipelineModelConfig.nativeResolution();
    /** Degrees C to Minecraft biome temperature (0.15 is the snow line, ~0.045 per degree). */
    public static final float MC_PER_DEGREE = 0.045f;
    /** Ticks between weather updates sent to players. */
    private static final int SEND_EVERY = 20;
    /** Ticks a cached sample stays valid, and its cell size in blocks. */
    private static final int CACHE_TICKS = 40, CACHE_BLOCKS = 64;

    private static volatile boolean active;
    private static volatile WeatherModel model;
    /** The weather carried by the wind around the players ({@link WeatherSim}), stepped on the grid worker. */
    private static volatile WeatherSim sim;
    private static final java.util.concurrent.atomic.AtomicBoolean SIM_BUSY = new java.util.concurrent.atomic.AtomicBoolean();
    /** Ticks between steps of the simulation. */
    private static final int SIM_EVERY = 100;
    private static volatile Thread serverThread;
    /** A {@code /weather} command in force: 0 none, 1 clear, 2 rain, 3 thunder, until a game tick. */
    private static volatile int overrideKind;
    private static volatile long overrideUntil;
    private static final ConcurrentHashMap<Long, Cached> CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Cached> RECENT = new ConcurrentHashMap<>();

    private record Cached(long tick, WeatherModel.Sample s) {
    }

    private WeatherService() {
    }

    /** Starts the weather for a Terrain Diffusion overworld with the given seed (on the server thread). */
    public static void start(long seed) {
        if (!TerrainDiffusionConfig.regionalWeather()) {
            stop();
            return;
        }
        model = new WeatherModel(seed);
        sim = new WeatherSim(model, GROUND);
        serverThread = Thread.currentThread();
        overrideKind = 0;
        CACHE.clear();
        RECENT.clear();
        active = true;
    }

    public static void stop() {
        active = false;
        model = null;
        sim = null;
        serverThread = null;
        overrideKind = 0;
        CACHE.clear();
        RECENT.clear();
    }

    /** Whether this level's weather is regional (the server's Terrain Diffusion overworld). */
    public static boolean governs(Level level) {
        return active && !level.isClientSide() && level.dimension() == Level.OVERWORLD;
    }

    /** True on the server thread while regional weather runs. */
    public static boolean onServerThread() {
        return active && Thread.currentThread() == serverThread;
    }

    /** Records a {@code /weather} command: clear, rain or thunder everywhere for a while. */
    public static void override(int clearTicks, int rainTicks, boolean raining, boolean thundering, long now) {
        if (clearTicks > 0) {
            overrideKind = 1;
            overrideUntil = now + clearTicks;
        } else if (raining) {
            overrideKind = thundering ? 3 : 2;
            overrideUntil = now + Math.max(1, rainTicks);
        } else {
            overrideKind = 0;
        }
        CACHE.clear();
        RECENT.clear();
    }

    /** The world-wide rain level: only a {@code /weather} command in force sets one. */
    public static float worldwideRain(long tick) {
        return overrideKind >= 2 && tick < overrideUntil ? 1f : 0f;
    }

    /** The world-wide thunder level: only {@code /weather thunder} in force sets one. */
    public static float worldwideThunder(long tick) {
        return overrideKind == 3 && tick < overrideUntil ? 1f : 0f;
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    /** The weather at block (x, z) of the overworld now. */
    public static WeatherModel.Sample at(Level level, double bx, double bz) {
        WeatherModel m = model;
        if (m == null) return WeatherModel.Sample.CLEAR;
        long tick = level.getGameTime();
        long key = (((long) Math.floorDiv((int) Math.floor(bx), CACHE_BLOCKS)) << 32)
                ^ (Math.floorDiv((int) Math.floor(bz), CACHE_BLOCKS) & 0xffffffffL);
        Cached c = CACHE.get(key);
        if (c != null && tick - c.tick() >= 0 && tick - c.tick() < CACHE_TICKS) return c.s();
        WeatherModel.Sample s = applyOverride(compute(m, level, bx, bz, tick), tick);
        if (CACHE.size() > 4096) CACHE.clear();
        CACHE.put(key, new Cached(tick, s));
        return s;
    }

    private static WeatherModel.Sample compute(WeatherModel m, Level level, double bx, double bz, long tick) {
        double mpb = RES / WorldScaleManager.getCurrentScale();   // world metres per block
        WeatherSim s = sim;
        WeatherModel.Sample carried = s == null ? null : s.sample(bx * mpb, bz * mpb);
        return carried != null ? carried : m.sample(bx * mpb, bz * mpb, tick / 20.0, CLIMATE, dayPhase(level));
    }

    // ------------------------------------------------------------------
    // For the weather grid (WeatherGridService), from any thread
    // ------------------------------------------------------------------

    /** Whether regional weather runs (a Terrain Diffusion overworld). */
    public static boolean isActive() {
        return active && model != null;
    }

    /** World metres per block (horizontal and vertical) at the current world scale. */
    public static double metresPerBlock() {
        return RES / WorldScaleManager.getCurrentScale();
    }

    /**
     * The weather at block (x, z) at a game tick, {@code /weather} included, uncached: for the
     * weather grid's worker thread.
     *
     * @param day phase of the day-night swing ({@link #dayPhase})
     */
    public static WeatherModel.Sample sampleAt(double bx, double bz, long tick, float day) {
        WeatherModel m = model;
        if (m == null) return WeatherModel.Sample.CLEAR;
        double mpb = metresPerBlock();
        WeatherSim s = sim;
        WeatherModel.Sample carried = s == null ? null : s.sample(bx * mpb, bz * mpb);
        return applyOverride(carried != null ? carried : m.sample(bx * mpb, bz * mpb, tick / 20.0, CLIMATE, day), tick);
    }

    /** Air temperature (degC) at the mean ground of block (x, z) for a weather sample there. */
    public static float groundTemperature(double bx, double bz, WeatherModel.Sample s) {
        double mpb = metresPerBlock();
        float t = CLIMATE.temperature(bx * mpb, bz * mpb);
        return (Float.isNaN(t) ? 10f : t) + s.tempAnomaly();
    }

    /** How fast the weather moves over the ground at a game tick, blocks per tick (x, z). */
    public static float[] driftBlocksPerTick(long tick) {
        WeatherModel m = model;
        if (m == null) return new float[]{0f, 0f};
        double[] u = m.steering(tick / 20.0);
        double k = 1.0 / (metresPerBlock() * 20.0);
        return new float[]{(float) (u[0] * k), (float) (u[1] * k)};
    }

    /** Phase of the day-night swing: 1 at 14:00 (the warmest hour), -1 at 02:00. */
    public static float dayPhase(Level level) {
        long day = Math.floorMod(level.getOverworldClockTime(), 24000L);   // 0 is 06:00
        return (float) Math.sin(2.0 * Math.PI * (day - 2000) / 24000.0);
    }

    private static WeatherModel.Sample applyOverride(WeatherModel.Sample s, long tick) {
        int kind = overrideKind;
        if (kind == 0 || tick >= overrideUntil) return s;
        return switch (kind) {
            case 1 -> s.with(0f, 0f, Math.min(s.cloud(), 0.3f))
                    .withLayers(Math.min(s.form(), 0.3f), s.mid() * 0.3f, s.high() * 0.6f, s.lens());
            case 2 -> s.with(Math.max(s.rain(), 0.8f), s.thunder(), 1f)
                    .withLayers(s.thunder() > 0.3f ? 0f : 0.92f, Math.max(s.mid(), 0.85f), Math.max(s.high(), 0.7f), 0f);
            default -> s.with(1f, Math.max(s.thunder(), 0.8f), 1f)
                    .withLayers(0f, Math.max(s.mid(), 0.5f), Math.max(s.high(), 0.6f), 0f);
        };
    }

    /** Whether it rains (or snows) over block column (x, z). */
    public static boolean rainingAt(Level level, BlockPos pos) {
        return at(level, pos.getX() + 0.5, pos.getZ() + 0.5).rain() > 0.15f;
    }

    /** Whether a thunderstorm stands over block column (x, z). */
    public static boolean thunderAt(Level level, int bx, int bz) {
        return at(level, bx + 0.5, bz + 0.5).thunder() > 0.3f;
    }

    /**
     * Shift of the Minecraft temperature at a block from today's weather (warm and cold spells
     * move the snow line), for the server thread only; zero elsewhere (world generation).
     */
    public static float temperatureShift(BlockPos pos) {
        MinecraftServer s = SERVER;
        if (!onServerThread() || s == null) return 0f;
        ServerLevel level = s.overworld();
        if (level == null) return 0f;
        return at(level, pos.getX() + 0.5, pos.getZ() + 0.5).tempAnomaly() * MC_PER_DEGREE;
    }

    /** Rain over the last ten minutes at a block (0..1), for how full and fast rivers run. */
    public static float recentRain(Level level, double bx, double bz) {
        WeatherModel m = model;
        if (m == null) return 0f;
        long tick = level.getGameTime();
        long bucket = tick / 200;
        long key = (((long) Math.floorDiv((int) Math.floor(bx), 256)) << 32) ^ (Math.floorDiv((int) Math.floor(bz), 256) & 0xffffffffL);
        Cached c = RECENT.get(key);
        if (c != null && c.tick() / 200 == bucket) return c.s().rain();
        double mpb = RES / WorldScaleManager.getCurrentScale();
        float sum = 0f;
        for (int k = 0; k < 4; k++) {
            sum += m.sample(bx * mpb, bz * mpb, (tick - k * 4000L) / 20.0, CLIMATE, 0f).rain();
        }
        WeatherModel.Sample s = applyOverride(WeatherModel.Sample.CLEAR.with(sum / 4f, 0f, 0f), tick);
        if (RECENT.size() > 1024) RECENT.clear();
        RECENT.put(key, new Cached(tick, s));
        return s.rain();
    }

    // ------------------------------------------------------------------
    // Where a player stands
    // ------------------------------------------------------------------

    /**
     * The weather at an eye position, as the player there feels it.
     *
     * @param weather     the regional weather of the place
     * @param wind        the local wind
     * @param temperature air temperature (degC) at the eye's altitude
     * @param humidity    relative humidity (0..1)
     * @param elevation   height of the eye above sea level (m), underground or not
     */
    public record Local(WeatherModel.Sample weather, LocalWind.Result wind, float temperature, float humidity,
                        float elevation) {
    }

    /** The weather at eye position (x, eyeY, z) of the overworld now (server thread). */
    public static Local local(ServerLevel level, double x, double eyeY, double z) {
        WeatherModel.Sample s = at(level, x, z);
        double mpb = RES / WorldScaleManager.getCurrentScale();
        int seaY = HeightConverter.seaLevel();
        float day = dayPhase(level);
        float altitude = (float) (Math.max(0, eyeY - seaY) * mpb);
        float eyeAltitude = altitude;
        LocalWind.Result w = LocalWind.compute(surroundings(level), x, eyeY, z, s.windU(), s.windV(),
                s.rain(), s.thunder(), s.cloud(), day, altitude);

        // deep under rock the air keeps the mean temperature of the surface above, day and night
        boolean underground = w.enclosed() && !Float.isNaN(w.surfaceY()) && w.surfaceY() > eyeY + 4;
        if (underground) altitude = (float) (Math.max(0, w.surfaceY() - seaY) * mpb);

        float precip = CLIMATE.precipitation(x * mpb, z * mpb);
        float temp = CLIMATE.temperature(x * mpb, z * mpb);
        float elev = CLIMATE.elevation(x * mpb, z * mpb);
        if (Float.isNaN(precip)) precip = 700f;
        if (Float.isNaN(temp)) temp = 10f;
        if (Float.isNaN(elev)) elev = altitude;
        // the climate is given at the mean ground of its 8 km cell: the lapse rate (as the terrain
        // model's, steeper in dry air) carries it to the eye
        float lapse = Math.max(-9.8f, Math.min(-4f, -6.5f + 0.0015f * precip)) / 1000f;
        float base = temp + lapse * (altitude - elev);
        float spell = s.tempAnomaly() - s.diurnal();
        float mean = base + (underground ? 0.3f * spell : spell);
        float now = mean + (underground ? 0f : s.diurnal());

        // the day's moisture held fixed (its dew point), relative humidity follows the temperature:
        // high at dawn, lowest in the afternoon, saturated in rain
        float rh = underground ? Math.max(s.humidity(), 0.8f)
                : (float) Math.min(1.0, saturation(dewPoint(mean, s.humidity())) / saturation(now));
        if (!w.roofed() && s.rain() > 0.15f) rh = Math.max(rh, 0.88f + 0.1f * s.rain());
        rh = Math.max(0.05f, Math.min(1f, rh));
        return new Local(s, w, now, rh, eyeAltitude);
    }

    /** Saturation vapour pressure (hPa) at a temperature (degC), Magnus formula. */
    private static double saturation(double t) {
        return 6.112 * Math.exp(17.62 * t / (243.12 + t));
    }

    private static double dewPoint(double t, double rh) {
        double g = Math.log(Math.max(0.01, rh)) + 17.62 * t / (243.12 + t);
        return 243.12 * g / (17.62 - g);
    }

    /** The blocks around a player as {@link LocalWind} sees them: loaded chunks, else the terrain model's tiles. */
    private static LocalWind.Surroundings surroundings(ServerLevel level) {
        int scale = WorldScaleManager.getCurrentScale();
        int seaY = HeightConverter.seaLevel();
        return new LocalWind.Surroundings() {
            @Override
            public float top(int x, int z) {
                if (level.hasChunk(x >> 4, z >> 4)) return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                var tile = LocalTerrainProvider.peekTile(x, z);
                if (tile == null) return Float.NaN;
                int r = Math.floorMod(z, tile.height), c = Math.floorMod(x, tile.width);
                return Math.max(HeightConverter.convertToMinecraftHeight(tile.heightmap[r][c], scale) + 1, seaY);
            }

            @Override
            public int skyLight(int x, int y, int z) {
                return level.getBrightness(LightLayer.SKY, new BlockPos(x, y, z));
            }
        };
    }

    // ------------------------------------------------------------------
    // Ticking
    // ------------------------------------------------------------------

    private static volatile MinecraftServer SERVER;

    public static void setServer(MinecraftServer server) {
        SERVER = server;
    }

    /** End of a server tick: move the weather on, and tell the players in the overworld the weather where they are. */
    public static void tick(MinecraftServer server) {
        if (!active) return;
        ServerLevel level = server.overworld();
        if (level == null) return;
        stepSim(level);
        if (level.getGameTime() % SEND_EVERY != 0) return;
        for (ServerPlayer p : level.players()) {
            if (!ServerPlayNetworking.canSend(p, WeatherPayload.TYPE)) continue;
            Local l = local(level, p.getX(), p.getEyeY(), p.getZ());
            WeatherModel.Sample s = l.weather();
            ServerPlayNetworking.send(p, new WeatherPayload(s.rain(), s.thunder(), s.cloud(),
                    s.tempAnomaly() * MC_PER_DEGREE, s.windU(), s.windV(),
                    l.wind().u(), l.wind().v(), l.wind().gustiness(), l.temperature(), l.humidity(), l.elevation()));
        }
    }

    /**
     * Every {@link #SIM_EVERY} ticks, moves the simulated weather on around the players (on the
     * grid worker, one step at a time; a step still running is not queued twice).
     */
    private static void stepSim(ServerLevel level) {
        WeatherSim s = sim;
        long tick = level.getGameTime();
        if (s == null || tick % SIM_EVERY != 0 || level.players().isEmpty()) return;
        if (!SIM_BUSY.compareAndSet(false, true)) return;
        double mpb = metresPerBlock();
        java.util.List<double[]> players = new java.util.ArrayList<>();
        for (ServerPlayer p : level.players()) players.add(new double[]{p.getX() * mpb, p.getZ() * mpb});
        float day = dayPhase(level);
        boolean first = !s.ready();
        WeatherGridService.submit(() -> {
            try {
                long t0 = System.nanoTime();
                s.step(players, tick / 20.0, day, SIM_EVERY / 20.0);
                if (first) {
                    LOG.info("Weather simulation started: {} tiles around {} player(s) in {} ms", s.tileCount(),
                            players.size(), (System.nanoTime() - t0) / 1_000_000);
                } else if (LOG.isDebugEnabled()) {
                    LOG.debug("Weather simulation step at tick {}: {} tiles in {} ms", tick, s.tileCount(),
                            (System.nanoTime() - t0) / 1_000_000);
                }
                CACHE.clear();
            } catch (Throwable e) {
                LOG.warn("Weather simulation step failed", e);
            } finally {
                SIM_BUSY.set(false);
            }
        });
    }

    /** The simulated weather (null when regional weather does not run). */
    public static WeatherSim sim() {
        return sim;
    }

    // ------------------------------------------------------------------
    // Climate from the drainage network's coarse cells (solved ones only)
    // ------------------------------------------------------------------

    private static final WeatherModel.Climate CLIMATE = new WeatherModel.Climate() {
        @Override
        public float precipitation(double x, double z) {
            return blend(x, z, 2);
        }

        @Override
        public float temperature(double x, double z) {
            return blend(x, z, 1);
        }

        @Override
        public float elevation(double x, double z) {
            return blend(x, z, 0);
        }
    };

    /** The ground as the simulation sees it: the sea floor stays negative, so it knows sea from land. */
    private static final WeatherSim.Ground GROUND = new WeatherSim.Ground() {
        @Override
        public float elevation(double x, double z) {
            return blend(x, z, 3);
        }

        @Override
        public float temperature(double x, double z) {
            return blend(x, z, 1);
        }

        @Override
        public float precipitation(double x, double z) {
            return blend(x, z, 2);
        }
    };

    /**
     * Bilinear blend of a climate channel between cell centres; NaN where none is solved.
     * Channel 0 is the elevation with the sea at its surface, 3 the elevation with the sea floor.
     */
    private static float blend(double x, double z, int channel) {
        double cellM = HydroNetwork.CELL * RES;
        double u = z / cellM - 0.5, v = x / cellM - 0.5;   // rows follow z, columns x
        int a0 = (int) Math.floor(u), b0 = (int) Math.floor(v);
        double fa = u - a0, fb = v - b0;
        double sum = 0, wsum = 0;
        for (int da = 0; da <= 1; da++) {
            for (int db = 0; db <= 1; db++) {
                float[] c = LocalTerrainProvider.peekClimate(a0 + da, b0 + db);
                if (c == null) continue;
                double w = (da == 0 ? 1 - fa : fa) * (db == 0 ? 1 - fb : fb);
                float val = c[channel == 3 ? 0 : channel];
                if (channel == 0) val = Math.max(0f, val);   // the sea surface, not the sea floor
                sum += w * val;
                wsum += w;
            }
        }
        return wsum > 1e-6 ? (float) (sum / wsum) : Float.NaN;
    }
}

package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs the regional weather of a Terrain Diffusion overworld on the server: answers where it
 * rains, snows and thunders for the game's own checks (snow cover, lightning, mobs and blocks in
 * the rain), and tells every player the weather where they stand, for the sky, the rain or snow
 * they see, and the clouds.
 *
 * <p>Vanilla's single world-wide weather cycle is set aside while this runs. The {@code /weather}
 * command still works: it puts every place under clear sky, rain or thunder for its duration.
 */
public final class WeatherService {
    private static final float RES = WorldPipelineModelConfig.nativeResolution();
    /** Degrees C to Minecraft biome temperature (0.15 is the snow line, ~0.045 per degree). */
    public static final float MC_PER_DEGREE = 0.045f;
    /** Ticks between weather updates sent to players. */
    private static final int SEND_EVERY = 20;
    /** Ticks a cached sample stays valid, and its cell size in blocks. */
    private static final int CACHE_TICKS = 40, CACHE_BLOCKS = 64;

    private static volatile boolean active;
    private static volatile WeatherModel model;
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
        serverThread = Thread.currentThread();
        overrideKind = 0;
        CACHE.clear();
        RECENT.clear();
        active = true;
    }

    public static void stop() {
        active = false;
        model = null;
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
        long day = Math.floorMod(level.getOverworldClockTime(), 24000L);
        float sun = (float) Math.sin(2.0 * Math.PI * day / 24000.0);
        return m.sample(bx * mpb, bz * mpb, tick / 20.0, CLIMATE, sun);
    }

    private static WeatherModel.Sample applyOverride(WeatherModel.Sample s, long tick) {
        int kind = overrideKind;
        if (kind == 0 || tick >= overrideUntil) return s;
        return switch (kind) {
            case 1 -> new WeatherModel.Sample(0f, 0f, Math.min(s.cloud(), 0.3f), s.tempAnomaly(), s.windU(), s.windV());
            case 2 -> new WeatherModel.Sample(Math.max(s.rain(), 0.8f), s.thunder(), 1f, s.tempAnomaly(), s.windU(), s.windV());
            default -> new WeatherModel.Sample(1f, Math.max(s.thunder(), 0.8f), 1f, s.tempAnomaly(), s.windU(), s.windV());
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
        WeatherModel.Sample s = applyOverride(new WeatherModel.Sample(sum / 4f, 0f, 0f, 0f, 0f, 0f), tick);
        if (RECENT.size() > 1024) RECENT.clear();
        RECENT.put(key, new Cached(tick, s));
        return s.rain();
    }

    // ------------------------------------------------------------------
    // Ticking
    // ------------------------------------------------------------------

    private static volatile MinecraftServer SERVER;

    public static void setServer(MinecraftServer server) {
        SERVER = server;
    }

    /** End of a server tick: tell the players in the overworld the weather where they are. */
    public static void tick(MinecraftServer server) {
        if (!active) return;
        ServerLevel level = server.overworld();
        if (level == null || level.getGameTime() % SEND_EVERY != 0) return;
        for (ServerPlayer p : level.players()) {
            if (!ServerPlayNetworking.canSend(p, WeatherPayload.TYPE)) continue;
            WeatherModel.Sample s = at(level, p.getX(), p.getZ());
            ServerPlayNetworking.send(p, new WeatherPayload(s.rain(), s.thunder(), s.cloud(),
                    s.tempAnomaly() * MC_PER_DEGREE, s.windU(), s.windV()));
        }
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

    /** Bilinear blend of a climate channel between cell centres; NaN where none is solved. */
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
                float val = c[channel];
                if (channel == 0) val = Math.max(0f, val);   // the sea surface, not the sea floor
                sum += w * val;
                wsum += w;
            }
        }
        return wsum > 1e-6 ? (float) (sum / wsum) : Float.NaN;
    }
}

package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.config.TerrainDiffusionConfig;
import com.github.xandergos.terraindiffusionmc.hydro.HydroNetwork;
import com.github.xandergos.terraindiffusionmc.pipeline.LocalTerrainProvider;
import com.github.xandergos.terraindiffusionmc.pipeline.WorldPipelineModelConfig;
import com.github.xandergos.terraindiffusionmc.weather.core.AirOut;
import com.github.xandergos.terraindiffusionmc.weather.core.Stubs;
import com.github.xandergos.terraindiffusionmc.weather.core.SunModel;
import com.github.xandergos.terraindiffusionmc.weather.core.SunState;
import com.github.xandergos.terraindiffusionmc.weather.core.Thermo;
import com.github.xandergos.terraindiffusionmc.weather.core.WeatherTime;
import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import com.github.xandergos.terraindiffusionmc.world.WorldScaleManager;
import com.github.xandergos.terraindiffusionmc.worldgen.TDBiomeMembership;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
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

    /**
     * Day of the year (0 = 1 Jan, continuous) from the overworld clock, set on the server thread every tick: the
     * season every weather query of this tick uses ({@link Seasons}). NaN before the first tick (no seasons).
     */
    private static volatile double seasonDoy = Double.NaN;
    /** The climate under each 64-block cell for {@link #temperatureAt}: {temperature, elevation, lapse}. Static. */
    private static final ConcurrentHashMap<Long, float[]> CLIMATE_CACHE = new ConcurrentHashMap<>();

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
        Seasons.setScale(TerrainDiffusionConfig.readDouble("weather.seasons.scale", 1.0));
        CLIMATE_CACHE.clear();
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
        seasonDoy = Double.NaN;
        CACHE.clear();
        RECENT.clear();
        CLIMATE_CACHE.clear();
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
        return carried != null ? carried : m.sample(bx * mpb, bz * mpb, tick / 20.0, CLIMATE, dayPhase(level),
                seasonDoy(level));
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
        return applyOverride(carried != null ? carried : m.sample(bx * mpb, bz * mpb, tick / 20.0, CLIMATE, day,
                seasonDoy), tick);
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

    /** Day of the year (0 = 1 Jan, continuous) the weather uses now; NaN while regional weather has not ticked. */
    public static double seasonDoy() {
        return seasonDoy;
    }

    /** The day of the year of the overworld's clock (the server's value once it ticks, else the level's own). */
    private static double seasonDoy(Level level) {
        double d = seasonDoy;
        return Double.isNaN(d) ? Season.doyContinuous(level.getOverworldClockTime()) : d;
    }

    /**
     * The season's part of the temperature at world metres (x, z) today: the day's mean against the annual mean
     * (degC, {@link Seasons#tempOffset}); 0 before the first tick.
     */
    public static float seasonOffset(double xM, double zM) {
        return seasonOffset(seasonDoy, xM, zM);
    }

    private static float seasonOffset(double doy, double xM, double zM) {
        return Double.isNaN(doy) ? 0f : Seasons.tempOffset(doy, climateAmplitude(xM, zM));
    }

    /** The climate's seasonal half-range (K) at world metres ({@link Seasons#climateAmplitude}). */
    private static float climateAmplitude(double xM, double zM) {
        return Seasons.climateAmplitude(CLIMATE.temperatureStd(xM, zM), CLIMATE.temperature(xM, zM),
                CLIMATE.precipitation(xM, zM), CLIMATE.elevation(xM, zM));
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

    /**
     * The weather's rain level (0..1) at and below which no rain or snow falls. The level is a
     * smooth field: it fades in at the edge of a rain area and, once the rain has passed, out
     * over many minutes; below this nothing falls, nothing is wet and the client shows no rain.
     */
    public static final float RAIN_VISIBLE = 0.15f;

    /** Whether it rains (or snows) over block column (x, z). */
    public static boolean rainingAt(Level level, BlockPos pos) {
        return at(level, pos.getX() + 0.5, pos.getZ() + 0.5).rain() > RAIN_VISIBLE;
    }

    /** Whether a thunderstorm stands over block column (x, z). */
    public static boolean thunderAt(Level level, int bx, int bz) {
        return at(level, bx + 0.5, bz + 0.5).thunder() > 0.3f;
    }

    /**
     * Shift of the Minecraft temperature at a block from today's weather and season (warm and cold
     * spells and the seasons move the snow line), for the server thread only; zero elsewhere (world
     * generation). The mod's biomes use {@link #weatherMcTemperature} instead; this stays for the others.
     */
    public static float temperatureShift(BlockPos pos) {
        MinecraftServer s = SERVER;
        if (!onServerThread() || s == null) return 0f;
        ServerLevel level = s.overworld();
        if (level == null) return 0f;
        return at(level, pos.getX() + 0.5, pos.getZ() + 0.5).tempAnomaly() * MC_PER_DEGREE;
    }

    /**
     * Air temperature (degC) at a block now, for the server thread only (NaN elsewhere): the climate of the place
     * carried to the block's altitude by the lapse rate, plus today's weather (spells, season, rain, the day-night
     * swing). The same arithmetic as {@link #local} without the cooling of a passing shower; the climate is taken at
     * the 64-block cell and cached (it never changes), the weather from the cached sample.
     */
    public static float temperatureAt(BlockPos pos) {
        return airAt(pos, false);
    }

    /** The day's mean air temperature (degC) at a block: {@link #temperatureAt} without the day-night swing. */
    public static float dayMeanTemperatureAt(BlockPos pos) {
        return airAt(pos, true);
    }

    /** Air temperature (degC) at and below which still water may freeze whatever the day's mean. */
    public static final float FREEZE_AIR_C = -5f;
    /** The day's mean (degC) at and below which still water may freeze; ice thaws only above {@link #ICE_THAW_MEAN_C}. */
    public static final float FREEZE_MEAN_C = -2f, ICE_THAW_MEAN_C = 0f;

    /**
     * Whether still water may freeze at a block today (server thread; true where the weather does not know, so vanilla's
     * rule stands): lakes and rivers need a day whose mean is at or below {@link #FREEZE_MEAN_C}, or a hard frost of
     * {@link #FREEZE_AIR_C}; a frosty night in a mild winter is not enough. Snow keeps the 1 degC snow line.
     */
    public static boolean mayFreezeAt(BlockPos pos) {
        float mean = dayMeanTemperatureAt(pos);
        return Float.isNaN(mean) || mean <= FREEZE_MEAN_C || temperatureAt(pos) <= FREEZE_AIR_C;
    }

    /** Whether ice made by freezing melts at a block now: the air at least {@code thawC} and the day's mean above 0. */
    public static boolean iceThawsAt(BlockPos pos, float thawC) {
        float t = temperatureAt(pos);
        return !Float.isNaN(t) && t >= thawC && dayMeanTemperatureAt(pos) > ICE_THAW_MEAN_C;
    }

    private static float airAt(BlockPos pos, boolean dayMean) {
        MinecraftServer srv = SERVER;
        if (!onServerThread() || srv == null) return Float.NaN;
        ServerLevel level = srv.overworld();
        if (level == null) return Float.NaN;
        double mpb = metresPerBlock();
        int cx = Math.floorDiv(pos.getX(), CACHE_BLOCKS), cz = Math.floorDiv(pos.getZ(), CACHE_BLOCKS);
        long key = (((long) cx) << 32) ^ (cz & 0xffffffffL);
        float[] c = CLIMATE_CACHE.get(key);
        if (c == null) {
            double xM = (cx + 0.5) * CACHE_BLOCKS * mpb, zM = (cz + 0.5) * CACHE_BLOCKS * mpb;
            float precip = CLIMATE.precipitation(xM, zM), temp = CLIMATE.temperature(xM, zM);
            float elev = CLIMATE.elevation(xM, zM);
            if (Float.isNaN(temp) || Float.isNaN(elev)) return Float.NaN;   // not solved yet: keep vanilla's value
            if (Float.isNaN(precip)) precip = 700f;
            float lapse = Math.max(-9.8f, Math.min(-4f, -6.5f + 0.0015f * precip)) / 1000f;
            c = new float[]{temp, elev, lapse};
            // kept only once all four coarse cells around are solved: a blend of some of them would stay for good
            if (climateSolved(xM, zM)) {
                if (CLIMATE_CACHE.size() > 16384) CLIMATE_CACHE.clear();
                CLIMATE_CACHE.put(key, c);
            }
        }
        float altitude = (float) (Math.max(0, pos.getY() - HeightConverter.seaLevel()) * mpb);
        WeatherModel.Sample s = at(level, pos.getX() + 0.5, pos.getZ() + 0.5);
        return c[0] + c[2] * (altitude - c[1]) + s.tempAnomaly() - (dayMean ? s.diurnal() : 0f);
    }

    /** Snow falls and water freezes at and below this air temperature (degC) in the mod's biomes. */
    public static final float SNOW_LINE_C = 1f;
    /** Minecraft's snow line (biome temperature 0.15). */
    public static final float MC_SNOW_LINE = 0.15f;

    /** Minecraft biome temperature of an air temperature: 0.15 (snow, ice) at {@link #SNOW_LINE_C}, 0.045 per degC. */
    public static float mcOfCelsius(float tempC) {
        return MC_SNOW_LINE + MC_PER_DEGREE * (tempC - SNOW_LINE_C);
    }

    /**
     * Biome#getTemperature of one of the mod's biomes while the weather runs (server thread): the real air temperature
     * at the block decides snow, rain and ice, so they follow the seasons and agree with the weather display. Permanent
     * ice and sea ice are never warmer than the air ({@link #combineMc}). {@code vanilla} is the value without the
     * weather; NaN-free.
     */
    public static float weatherMcTemperature(Biome biome, BlockPos pos, float vanilla) {
        float t = temperatureAt(pos);
        return combineMc(biome, Float.isNaN(t) ? Float.NaN : mcOfCelsius(t), vanilla, temperatureShift(pos));
    }

    /**
     * One rule for every mod biome: the air temperature ({@code air}, Minecraft units, NaN where unknown) decides. Permanent
     * ice and sea ice (base temperature 0 or below, or vanilla's {@code frozen} modifier) take the colder of the air and
     * their own temperature shifted by the weather ({@code vanilla + shift}), so they are never warmer than the land
     * beside them and keep their frozen-sea patches.
     */
    public static float combineMc(Biome biome, float air, float vanilla, float shift) {
        boolean ice = biome.getBaseTemperature() <= 0f || TDBiomeMembership.isSeaIce(biome);
        if (Float.isNaN(air)) return vanilla + shift;
        return ice ? Math.min(air, vanilla + shift) : air;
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
            sum += m.sample(bx * mpb, bz * mpb, (tick - k * 4000L) / 20.0, CLIMATE, 0f, seasonDoy(level)).rain();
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
        float mean = base + (underground ? undergroundSpell(spell, seasonDoy(level), x * mpb, z * mpb) : spell);
        // falling rain cools dry air more (evaporation towards the wet bulb): a savanna storm takes the
        // afternoon from the low 30s to the low 20s, rain in a wet climate cools a little less
        float now = mean + (underground ? 0f : s.diurnal() - showerCooling(s, x * mpb, z * mpb));

        // the day's moisture held fixed (its dew point), relative humidity follows the temperature:
        // high at dawn, lowest in the afternoon, saturated in rain
        float rh = underground ? Math.max(s.humidity(), 0.8f)
                : (float) Math.min(1.0, saturation(dewPoint(mean, s.humidity())) / saturation(now));
        if (!w.roofed() && s.rain() > 0.15f) rh = Math.max(rh, 0.88f + 0.1f * s.rain());
        rh = Math.max(0.05f, Math.min(1f, rh));
        return new Local(s, w, now, rh, eyeAltitude);
    }

    /**
     * What reaches the air deep under rock of the surface's departure from the annual mean (spell, the season in it):
     * 30% of the spells and 10% of the season, so caves stay near the year's mean temperature.
     */
    private static float undergroundSpell(float spell, double doy, double xM, double zM) {
        float season = seasonOffset(doy, xM, zM);
        return 0.3f * (spell - season) + 0.1f * season;
    }

    /**
     * Cooling (degC) of the air by the rain falling at world metres (x, z), beyond the weather's own
     * ({@link WeatherModel#RAIN_COOLING}): evaporation takes dry air further towards its wet bulb.
     */
    private static float showerCooling(WeatherModel.Sample s, double x, double z) {
        float shower = Math.max(0f, Math.min(1f, (s.rain() - RAIN_VISIBLE) / (1f - RAIN_VISIBLE)));
        if (shower <= 0f) return 0f;
        float precip = CLIMATE.precipitation(x, z);
        if (Float.isNaN(precip)) precip = 700f;
        float aridity = Math.max(0f, Math.min(1f, (1200f - precip) / 1000f));
        return shower * (1.5f + 4f * aridity);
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
    // The atmosphere contract (FINAL_ATMOSPHERE §9.1). Signatures frozen in B0; WP1 owns the bodies. The B0 bodies are
    // LEGACY: today's weather as local() and the HUD report it (source 3), nothing new computed on any tick.
    // ------------------------------------------------------------------

    /** Open-air state at a block-space point of the overworld. Server thread only (asserted). Reads immutable snapshots
     *  only, so the result is a pure function of (snapshot generations, position, clock). Hit ≤ 2 µs, miss ≤ 0.5 ms. */
    public record Air(
        float tempC,          // air temperature at (x,y,z), °C. At or below 2 m above natural ground: T2m (micro-climate, canopy
                              //   if inside it); higher: the BL/free-air profile. Below natural ground: the value 2 m above it.
        float humidity,       // relative humidity 0..1 over water at tempC; 1 inside cloud or fog
        float windU,          // m/s toward +x (east)
        float windV,          // m/s toward +z (south). Open-air wind ~10 m above local NATURAL ground (above d = 0.7·canopy),
                              //   or at the point's height if higher; terrain speed-up, shelter (≥ 8 blocks), channelling and
                              //   micro-climate winds included; NOT reduced by roofs, walls or blocks (the sibling's job)
        float gustiness,      // turbulence intensity I = σ_u/U, 0.04..0.45; expected 3 s peak = |V|·(1 + 2.5·I)
        float cloudCover,     // 1 − (1−low)(1−mid)(1−high) of the layers ABOVE the point, 0..1
        float lowCloud,       // low layer above the point 0..1; 1 when the point is inside fog or cloud
        float precipRate,     // mm/h at the point: physical (Earth-equivalent) intensity; 0 above the precipitating cloud
        int   precipType,     // 0 none, 1 rain, 2 snow, 3 sleet / freezing rain / ice pellets / wet snow, 4 hail
        float sunAltitudeDeg, // physical altitude (φ_eff, declination), sunrise/sunset at vanilla 06:00/18:00; < 0 at night
        float directBeam,     // W/m² NORMAL to the beam after cloud (and after the large-scale terrain horizon); 0 at night
        float diffuse,        // W/m² on a horizontal surface
        float yearPhase) {    // 0..1 from the date flip of 1 Jan: Season.yearPhase(clock)

        /** The Air part of an {@link AirOut} (B0 helper for the server and client diagnoses). */
        public static Air of(AirOut o) {
            return new Air(o.tempC, o.humidity, o.windU, o.windV, o.gustiness, o.cloudCover, o.lowCloud, o.precipRate,
                    o.precipType, o.sunAltitudeDeg, o.directBeam, o.diffuse, o.yearPhase);
        }
    }

    /** Same point with everything the sim knows. Never replaces Air. */
    public record AirDetail(
        Air air,
        float dewPointC, float wetBulbC, float pressureHpa, float tFreeC /*free air at the point's height*/,
        float tDailyMeanC, float tClimC /*today's climatological daily mean here*/,
        int blTopY, int cloudBaseY, int cloudTopY, int freezingLevelY, int snowLevelY, int fogTopY, // block y; Integer.MIN_VALUE if none
        float fog /*0..1*/, float visibilityM, float midCloud, float highCloud, float capCloud,
        float thunder /*0..1 flash proxy*/, float thunderDistanceM, boolean freezingRain, boolean graupel,
        float snowFraction /*p_snow 0..1*/, float accumMmPerGameSecond /*k-weighted ground accumulation*/,
        float freeU, float freeV /*V_F at the point's height*/, float lowCloudU, float lowCloudV /*low-layer drift wind*/,
        float gustPeakFactor /*1 + 2.5·I*/, float blowingSnow /*0..1*/,
        float snowDepthM, float sweMm, float soilWetness /*0..1*/, float recentRainMm /*12 game hours*/,
        byte waterKind /*WaterKind ordinal of the column*/, boolean waterFrozen, float waterTempC, float iceThicknessM,
        float waveHs, float wavePeriodS, float swellHs, float swellPeriodS, float swellDirDeg,
        float poolDeltaK, float microDeltaK, float sunAzimuthDeg, boolean terrainShaded, boolean belowGround,
        float rimeMmH, boolean hoar,
        int source /*0 fine nest, 1 physical + micro, 2 physical, 3 legacy, 4 stub*/, long generation) {

        /** The AirDetail of an {@link AirOut} (B0 helper for the server and client diagnoses). */
        public static AirDetail of(AirOut o) {
            return new AirDetail(Air.of(o), o.dewPointC, o.wetBulbC, o.pressureHpa, o.tFreeC, o.tDailyMeanC, o.tClimC,
                    o.blTopY, o.cloudBaseY, o.cloudTopY, o.freezingLevelY, o.snowLevelY, o.fogTopY,
                    o.fog, o.visibilityM, o.midCloud, o.highCloud, o.capCloud,
                    o.thunder, o.thunderDistanceM, o.freezingRain, o.graupel,
                    o.snowFraction, o.accumMmPerGameSecond, o.freeU, o.freeV, o.lowCloudU, o.lowCloudV,
                    o.gustPeakFactor, o.blowingSnow, o.snowDepthM, o.sweMm, o.soilWetness, o.recentRainMm,
                    o.waterKind, o.waterFrozen, o.waterTempC, o.iceThicknessM,
                    o.waveHs, o.wavePeriodS, o.swellHs, o.swellPeriodS, o.swellDirDeg,
                    o.poolDeltaK, o.microDeltaK, o.sunAzimuthDeg, o.terrainShaded, o.belowGround,
                    o.rimeMmH, o.hoar, o.source, o.generation);
        }
    }

    /**
     * Open-air state at a block-space point of the overworld (§9.1). B0 legacy body: {@link #local} at (x, y, z), y taken
     * as the eye height, so temperature, humidity, wind and gustiness are exactly what {@code /td-weather} and the HUD get.
     */
    public static Air air(ServerLevel level, double x, double y, double z) {
        return legacyAir(level, x, y, z, true).air();
    }

    /** Same point with everything the sim knows. Never replaces Air. B0 legacy body (see {@link #air}). */
    public static AirDetail airDetail(ServerLevel level, double x, double y, double z) {
        return legacyAir(level, x, y, z, true);
    }

    /**
     * Temperature, humidity and precipitation only: no LocalWind ring scan (mobs, crops, BiomeMixin). ≤ 10 µs.
     * B0 legacy body: {@link #local}'s arithmetic without the ring scan (open air: not underground, not roofed); the wind
     * fields carry the regional wind and gustiness 0.
     */
    public static Air airLite(ServerLevel level, double x, double y, double z) {
        return legacyAir(level, x, y, z, false).air();
    }

    /**
     * Biome#getTemperature for mod biomes: 0.15 + 0.045·(Tw − 0.75), cached per (x>>4, z>>4, y>>3), 100 ticks.
     * Legacy body: today's value as {@code BiomeMixin} gives it, {@link #weatherMcTemperature} for the mod's biomes
     * (the air temperature with the season; vanilla's frozen-ocean noise of the 5 sea-ice biomes is left out); NaN off
     * the server thread or in an unloaded chunk.
     */
    public static float mcTemperature(BlockPos pos) {
        MinecraftServer srv = SERVER;
        ServerLevel level = srv == null ? null : srv.overworld();
        if (level == null || !srv.isSameThread() || !level.hasChunkAt(pos)) return Float.NaN;
        Biome biome = level.getBiome(pos).value();
        float base = biome.getBaseTemperature();
        return TDBiomeMembership.contains(biome) ? weatherMcTemperature(biome, pos, base) : base;
    }

    /**
     * Still water frozen here now (§7.5). B0 legacy body: vanilla's freezing rule as {@code tickPrecipitation} applies it
     * today ({@code Biome#shouldFreeze}, the weather's temperature shift included); false off the server thread or in an
     * unloaded chunk.
     */
    public static boolean iceAt(BlockPos pos) {
        MinecraftServer srv = SERVER;
        ServerLevel level = srv == null ? null : srv.overworld();
        if (level == null || !srv.isSameThread() || !level.hasChunkAt(pos)) return false;
        return level.getBiome(pos).value().shouldFreeze(level, pos);
    }

    /** Snow depth (m) at the natural ground. B0 legacy body: 0, today's weather has no snowpack. */
    public static float snowDepthAt(double x, double z) {
        return 0f;
    }

    /**
     * Today's weather at a point as the contract's records (source 3; 4 when regional weather is not running).
     * precipRate = 8·rain² mm/h (the inverse of §9.2's rain = sqrt(P/8 mm/h)); cloud cover = today's sky cover.
     */
    private static AirDetail legacyAir(ServerLevel level, double x, double y, double z, boolean ringScan) {
        double mpb = RES / WorldScaleManager.getCurrentScale();
        int seaY = HeightConverter.seaLevel();
        float eyeAltitude = (float) (Math.max(0, y - seaY) * mpb);
        AirOut o = new AirOut();
        WeatherModel.Sample s;
        boolean underground = false;
        float altitude = eyeAltitude;
        if (ringScan) {
            Local l = local(level, x, y, z);
            LocalWind.Result w = l.wind();
            s = l.weather();
            underground = w.enclosed() && !Float.isNaN(w.surfaceY()) && w.surfaceY() > y + 4;
            if (underground) altitude = (float) (Math.max(0, w.surfaceY() - seaY) * mpb);
            o.tempC = l.temperature();
            o.humidity = l.humidity();
            o.windU = w.u();
            o.windV = w.v();
            o.gustiness = w.gustiness();
        } else {
            s = at(level, x, z);
            o.windU = s.windU();
            o.windV = s.windV();
            o.gustiness = 0f;
        }
        // local()'s climate at the height and the day's mean (the same arithmetic, in the same order)
        float base = legacyClimateTemperature(x, z, altitude, mpb);
        float spell = s.tempAnomaly() - s.diurnal();
        float mean = base + (underground ? undergroundSpell(spell, seasonDoy(level), x * mpb, z * mpb) : spell);
        if (!ringScan) {
            float now = mean + s.diurnal() - showerCooling(s, x * mpb, z * mpb);
            float rh = (float) Math.min(1.0, saturation(dewPoint(mean, s.humidity())) / saturation(now));
            if (s.rain() > 0.15f) rh = Math.max(rh, 0.88f + 0.1f * s.rain());
            o.tempC = now;
            o.humidity = Math.max(0.05f, Math.min(1f, rh));
        }
        double pHpa = Thermo.pressure(eyeAltitude);
        o.cloudCover = s.cloud();
        o.lowCloud = s.cloud();
        o.midCloud = s.mid();
        o.highCloud = s.high();
        o.precipRate = 8f * s.rain() * s.rain();
        o.precipType = legacyPrecipType(level, x, y, z, s.rain(), o.tempC, o.humidity, pHpa);
        long clock = level.getOverworldClockTime();
        double xM = x * mpb, zM = z * mpb;
        SunState sun = SunModel.at(clock, effectiveLatitude(xM, zM), eyeAltitude);
        double[] irradiance = new double[2];
        SunModel.irradiance(sun, s.cloud(), s.mid(), s.high(), false, irradiance);
        o.sunAltitudeDeg = (float) sun.altitudeDeg();
        o.sunAzimuthDeg = (float) sun.azimuthDeg();
        o.directBeam = (float) irradiance[0];
        o.diffuse = (float) irradiance[1];
        o.yearPhase = (float) Season.yearPhase(clock);
        o.dewPointC = (float) Thermo.dewPoint(o.tempC, o.humidity);
        o.wetBulbC = (float) Thermo.wetBulb(o.tempC, o.humidity, pHpa);
        o.pressureHpa = (float) pHpa;
        o.tFreeC = Float.NaN;
        o.tDailyMeanC = mean;
        o.tClimC = base;
        o.blTopY = o.cloudBaseY = o.cloudTopY = o.freezingLevelY = o.snowLevelY = o.fogTopY = Integer.MIN_VALUE;
        o.visibilityM = Float.NaN;
        o.thunder = s.thunder();
        o.thunderDistanceM = Float.NaN;
        o.snowFraction = o.precipType == Thermo.SNOW ? 1f : 0f;
        o.accumMmPerGameSecond = o.precipRate * 72f / 3600f;
        o.freeU = o.lowCloudU = s.windU();
        o.freeV = o.lowCloudV = s.windV();
        o.gustPeakFactor = 1f + 2.5f * o.gustiness;
        o.soilWetness = Float.NaN;
        o.recentRainMm = Float.NaN;
        o.waterTempC = Float.NaN;
        o.belowGround = underground;
        o.source = isActive() ? 3 : 4;
        o.generation = 0L;
        return AirDetail.of(o);
    }

    /** Effective latitude (degrees) at world metres for the sun ({@link Seasons#phiEff}): the world has no latitude. */
    private static float effectiveLatitude(double xM, double zM) {
        float t = CLIMATE.temperature(xM, zM), e = CLIMATE.elevation(xM, zM);
        float a = climateAmplitude(xM, zM);
        return Seasons.phiEff(Seasons.t0(Float.isNaN(t) ? 10f : t, e), a);
    }

    /** local()'s climate temperature (degC) at an altitude (m) over block (x, z): the same lines, in the same order. */
    private static float legacyClimateTemperature(double x, double z, float altitude, double mpb) {
        float precip = CLIMATE.precipitation(x * mpb, z * mpb);
        float temp = CLIMATE.temperature(x * mpb, z * mpb);
        float elev = CLIMATE.elevation(x * mpb, z * mpb);
        if (Float.isNaN(precip)) precip = 700f;
        if (Float.isNaN(temp)) temp = 10f;
        if (Float.isNaN(elev)) elev = altitude;
        float lapse = Math.max(-9.8f, Math.min(-4f, -6.5f + 0.0015f * precip)) / 1000f;
        return temp + lapse * (altitude - elev);
    }

    /**
     * Today's precipitation type at a point: vanilla's rain or snow of the biome there (its temperature with the weather's
     * shift); where the chunk is not loaded, the shared wet-bulb rule. 0 without rain.
     */
    private static int legacyPrecipType(ServerLevel level, double x, double y, double z, float rain, float tempC, float rh,
                                        double pHpa) {
        if (!(rain > 0f)) return Thermo.NONE;
        BlockPos pos = BlockPos.containing(x, y, z);
        MinecraftServer srv = SERVER;
        if (srv != null && srv.isSameThread() && level.hasChunkAt(pos)) {
            Biome.Precipitation p = level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel());
            return p == Biome.Precipitation.SNOW ? Thermo.SNOW : p == Biome.Precipitation.RAIN ? Thermo.RAIN : Thermo.NONE;
        }
        return Thermo.precipType(8.0 * rain * rain, Thermo.wetBulb(tempC, rh, pHpa), tempC, 0, 0, false);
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
        seasonDoy = Season.doyContinuous(level.getOverworldClockTime());
        stepSim(level);
        // the atmosphere runtime (FINAL_ATMOSPHERE §10.2): the B0 clock and the engines' enqueue-only ticks (B0: no-ops)
        Stubs.TIME.set(level.getGameTime() / 20.0, level.getOverworldClockTime());
        WeatherTime time = WeatherRuntime.time();
        WeatherRuntime.regionalEngine().tick(level, time);
        WeatherRuntime.microEngine().tick(level, time);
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
        double doy = seasonDoy(level);
        boolean first = !s.ready();
        WeatherGridService.submit(() -> {
            try {
                long t0 = System.nanoTime();
                s.step(players, tick / 20.0, day, doy, SIM_EVERY / 20.0);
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

        @Override
        public float temperatureStd(double x, double z) {
            return blend(x, z, 4);
        }

        @Override
        public float precipitationCv(double x, double z) {
            return blend(x, z, 5);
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

        @Override
        public float temperatureStd(double x, double z) {
            return blend(x, z, 4);
        }

        @Override
        public float precipitationCv(double x, double z) {
            return blend(x, z, 5);
        }
    };

    /**
     * Bilinear blend of a climate channel between cell centres; NaN where none is solved.
     * Channel 0 is the elevation with the sea at its surface, 3 the elevation with the sea floor;
     * 1 temperature, 2 precipitation, 4 temperature seasonality (BIO4), 5 precipitation seasonality (BIO15).
     */
    /** Whether all four coarse climate cells around world metres (x, z) are solved. */
    private static boolean climateSolved(double x, double z) {
        double cellM = HydroNetwork.CELL * RES;
        int a0 = (int) Math.floor(z / cellM - 0.5), b0 = (int) Math.floor(x / cellM - 0.5);
        for (int da = 0; da <= 1; da++) {
            for (int db = 0; db <= 1; db++) {
                if (LocalTerrainProvider.peekClimate(a0 + da, b0 + db) == null) return false;
            }
        }
        return true;
    }

    private static float blend(double x, double z, int channel) {
        double cellM = HydroNetwork.CELL * RES;
        double u = z / cellM - 0.5, v = x / cellM - 0.5;   // rows follow z, columns x
        int a0 = (int) Math.floor(u), b0 = (int) Math.floor(v);
        double fa = u - a0, fb = v - b0;
        double sum = 0, wsum = 0;
        for (int da = 0; da <= 1; da++) {
            for (int db = 0; db <= 1; db++) {
                float[] c = LocalTerrainProvider.peekClimate(a0 + da, b0 + db);
                if (c == null) {
                    // not solved yet (a world loaded where no new ground is made): have it solved, off
                    // this thread, so the place's own climate replaces the 10 degC stand-in shortly
                    LocalTerrainProvider.requestClimate(a0 + da, b0 + db);
                    continue;
                }
                double w = (da == 0 ? 1 - fa : fa) * (db == 0 ? 1 - fb : fb);
                int idx = channel == 3 ? 0 : channel >= 4 ? channel - 1 : channel;
                if (idx >= c.length) continue;
                float val = c[idx];
                if (Float.isNaN(val)) continue;
                if (channel == 0) val = Math.max(0f, val);   // the sea surface, not the sea floor
                sum += w * val;
                wsum += w;
            }
        }
        return wsum > 1e-6 ? (float) (sum / wsum) : Float.NaN;
    }
}

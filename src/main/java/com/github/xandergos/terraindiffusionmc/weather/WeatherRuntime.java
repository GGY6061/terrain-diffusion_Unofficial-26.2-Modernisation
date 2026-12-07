package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.weather.core.ClimateSource;
import com.github.xandergos.terraindiffusionmc.weather.core.Driver;
import com.github.xandergos.terraindiffusionmc.weather.core.MicroField;
import com.github.xandergos.terraindiffusionmc.weather.core.RegionalView;
import com.github.xandergos.terraindiffusionmc.weather.core.Stubs;
import com.github.xandergos.terraindiffusionmc.weather.core.WeatherTime;
import net.minecraft.server.level.ServerLevel;

/**
 * The only runtime coupling between the weather work packages (FINAL_ATMOSPHERE §1.2, §10.1 item 4). Each holder is one
 * {@code volatile} reference to an immutable published view or a service; readers take the reference once per call and
 * never see a half-built object. The defaults are the B0 stubs, so every package runs alone. Owners install their
 * implementations from their own {@code init()} ({@link WeatherBootstrap}). Frozen (B0): changes only through a CC.
 */
public final class WeatherRuntime {
    private WeatherRuntime() {}

    /**
     * A background engine fed by the server tick: the regional sim (WP2 {@code RegionalSim}, or WP1 {@code LegacyEngine})
     * or the micro-climate (WP3 {@code MicroEngine}). {@link #tick} runs on the server thread and only enqueues work on
     * the engine's own executor; it must return in microseconds and never block.
     */
    public interface Engine {
        /** Server thread, every server tick while regional weather runs (WeatherService.tick). Enqueue only. */
        void tick(ServerLevel level, WeatherTime time);

        /** A clock jump (sleep, /time; §2): integrate the surface state over [fromSec, toSec] and re-spin transients. */
        default void clockJump(double fromSec, double toSec) {}

        /** The server stops or regional weather is switched off: drop state, stop executors. */
        default void stop() {}
    }

    /** The engine of the B0 base: does nothing. */
    public static final Engine NO_ENGINE = (level, time) -> {};

    /** What the client source set (WP3, {@code WeatherClientNet}) provides to common code, e.g. BiomeMixin on the client thread. */
    public interface ClientHooks {
        /** Biome#getTemperature for mod biomes at a block from the client's pages (Thermo.mcTemperature); NaN = unknown, keep vanilla's. */
        float mcTemperature(int x, int y, int z);
    }

    /** The client hooks of the B0 base: nothing known. */
    public static final ClientHooks NO_CLIENT = (x, y, z) -> Float.NaN;

    private static volatile RegionalView regional = Stubs.REGIONAL;
    private static volatile MicroField micro = Stubs.MICRO;
    private static volatile ClimateSource climate = Stubs.CLIMATE;
    private static volatile Driver driver = Stubs.DRIVER;
    private static volatile WeatherTime time = Stubs.TIME;
    private static volatile Engine regionalEngine = NO_ENGINE;
    private static volatile Engine microEngine = NO_ENGINE;
    private static volatile ClientHooks client = NO_CLIENT;

    /** The latest published regional (L3) view; never null. */
    public static RegionalView regional() { return regional; }
    public static void setRegional(RegionalView v) { regional = v == null ? Stubs.REGIONAL : v; }

    /** The latest published micro-climate field (L4/L5); never null. */
    public static MicroField micro() { return micro; }
    public static void setMicro(MicroField f) { micro = f == null ? Stubs.MICRO : f; }

    /** The climate atlas (L1); never null. */
    public static ClimateSource climate() { return climate; }
    public static void setClimate(ClimateSource c) { climate = c == null ? Stubs.CLIMATE : c; }

    /** The synoptic driver (L2); never null. */
    public static Driver driver() { return driver; }
    public static void setDriver(Driver d) { driver = d == null ? Stubs.DRIVER : d; }

    /** Weather time and the overworld clock (WP1 WeatherClock; B0: Stubs.TIME, set by WeatherService.tick); never null. */
    public static WeatherTime time() { return time; }
    public static void setTime(WeatherTime t) { time = t == null ? Stubs.TIME : t; }

    /** The regional engine; never null. */
    public static Engine regionalEngine() { return regionalEngine; }
    public static void setRegionalEngine(Engine e) { regionalEngine = e == null ? NO_ENGINE : e; }

    /** The micro-climate engine; never null. */
    public static Engine microEngine() { return microEngine; }
    public static void setMicroEngine(Engine e) { microEngine = e == null ? NO_ENGINE : e; }

    /** The client hooks; never null. */
    public static ClientHooks client() { return client; }
    public static void setClient(ClientHooks h) { client = h == null ? NO_CLIENT : h; }

    /** Puts every server-side holder back to its stub (the client hooks stay). Engines are stopped first. */
    public static void resetServer() {
        Engine r = regionalEngine, m = microEngine;
        regionalEngine = NO_ENGINE;
        microEngine = NO_ENGINE;
        r.stop();
        m.stop();
        regional = Stubs.REGIONAL;
        micro = Stubs.MICRO;
        climate = Stubs.CLIMATE;
        driver = Stubs.DRIVER;
        time = Stubs.TIME;
    }
}

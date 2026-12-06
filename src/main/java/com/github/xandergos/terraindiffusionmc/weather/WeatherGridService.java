package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.world.HeightConverter;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sends the regional weather around each player who asked for it ({@link WeatherGridRequest}) as a
 * grid of {@link #SIZE}² cells ({@link WeatherGridPayload}), every {@link #EVERY} ticks, reaching
 * as far as the player sees (Distant Horizons included) and at least {@link #CLOUD_REACH_M} metres,
 * since clouds and storms stay in sight far beyond the drawn terrain; and a coarse far grid as wide
 * as the simulated weather ({@link WeatherSim#RADIUS_M} each way) every {@link #FAR_EVERY} ticks,
 * for the weather on the horizon and on zoomed-out maps. A player who moved far (a teleport) gets
 * both at once. The grids are sampled on a worker thread (which also steps the simulation) and sent
 * from the server thread. Players who never asked (no shader pack) get nothing.
 */
public final class WeatherGridService {
    private static final Logger LOG = LoggerFactory.getLogger(WeatherGridService.class);
    /** Cells per side. */
    public static final int SIZE = 128;
    /** How far the grid reaches at least, in metres: storms stand out on the horizon from this far. */
    public static final double CLOUD_REACH_M = 40_000;
    /** Ticks between grids. */
    private static final int EVERY = 100;
    /** Bounds of the radius a client may ask for (blocks). */
    private static final int MIN_RADIUS = 512, MAX_RADIUS = 65536;

    private static final Map<UUID, Integer> RADIUS = new ConcurrentHashMap<>();
    /** Players whose grid is being sampled now (one at a time each). */
    private static final Set<UUID> BUSY = ConcurrentHashMap.newKeySet();
    /** Players who asked since their last grid: sent at the next tick, not after up to EVERY ticks. */
    private static final Set<UUID> FRESH = ConcurrentHashMap.newKeySet();
    /**
     * Where each player's last grid was centred and how far it reached (blocks): a player who
     * moved far from it (a teleport) gets a new grid at the next tick, not after up to EVERY ticks.
     */
    private static final Map<UUID, double[]> SENT = new ConcurrentHashMap<>();
    /** The same for the far grid ({@link WeatherGridPayload#FAR}), sent every {@link #FAR_EVERY} ticks. */
    private static final Map<UUID, double[]> SENT_FAR = new ConcurrentHashMap<>();
    private static final int FAR_EVERY = 400;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Terrain Diffusion weather grid");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    private WeatherGridService() {
    }

    /** Runs a job on the weather worker (the simulation's steps, in order with the grids). */
    static void submit(Runnable job) {
        WORKER.execute(job);
    }

    /** A request from a client (server thread). */
    public static void request(ServerPlayer player, int radiusBlocks) {
        UUID id = player.getUUID();
        if (radiusBlocks <= 0) {
            RADIUS.remove(id);
            return;
        }
        int r = Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radiusBlocks));
        Integer old = RADIUS.put(id, r);
        if (old == null || old != r) FRESH.add(id);
    }

    public static void forget(UUID player) {
        RADIUS.remove(player);
        FRESH.remove(player);
        SENT.remove(player);
        SENT_FAR.remove(player);
    }

    public static void clear() {
        RADIUS.clear();
        FRESH.clear();
        SENT.clear();
        SENT_FAR.clear();
    }

    /** End of a server tick. */
    public static void tick(MinecraftServer server) {
        if (RADIUS.isEmpty() || !WeatherService.isActive()) return;
        ServerLevel level = server.overworld();
        if (level == null) return;
        long tick = level.getGameTime();
        boolean due = tick % EVERY == 0;
        for (ServerPlayer p : level.players()) {
            UUID id = p.getUUID();
            Integer radius = RADIUS.get(id);
            if (radius == null || BUSY.contains(id)) continue;
            double px = p.getX(), pz = p.getZ();
            double[] last = SENT.get(id), lastFar = SENT_FAR.get(id);
            boolean moved = last != null && Math.max(Math.abs(px - last[0]), Math.abs(pz - last[1])) > 0.25 * last[2];
            boolean fresh = FRESH.contains(id);
            boolean near = due || moved || fresh;
            boolean far = lastFar == null || fresh || tick % FAR_EVERY == 0
                    || Math.max(Math.abs(px - lastFar[0]), Math.abs(pz - lastFar[1])) > 0.15 * lastFar[2];
            if (!near && !far) continue;
            if (!ServerPlayNetworking.canSend(p, WeatherGridPayload.TYPE)) continue;
            FRESH.remove(id);
            BUSY.add(id);
            double mpb = WeatherService.metresPerBlock();
            int reach = (int) Math.min(MAX_RADIUS, Math.max(radius, Math.ceil(CLOUD_REACH_M / mpb)));
            int farReach = (int) Math.ceil(WeatherSim.RADIUS_M / mpb);
            if (near) SENT.put(id, new double[]{px, pz, reach});
            if (far) SENT_FAR.put(id, new double[]{px, pz, farReach});
            float day = WeatherService.dayPhase(level);
            int sea = HeightConverter.seaLevel();
            long queued = System.nanoTime();
            WORKER.execute(() -> {
                try {
                    long t0 = System.nanoTime();
                    WeatherGridPayload nearGrid = near ? sample(WeatherGridPayload.NEAR, px, pz, reach, tick, day, sea) : null;
                    WeatherGridPayload farGrid = far ? sample(WeatherGridPayload.FAR, px, pz, farReach, tick, day, sea) : null;
                    if (LOG.isDebugEnabled()) {
                        LOG.debug("Weather grid{}{} at ({}, {}) tick {}: waited {} ms, sampled in {} ms",
                                near ? " near" : "", far ? " far" : "", (int) px, (int) pz, tick,
                                (t0 - queued) / 1_000_000, (System.nanoTime() - t0) / 1_000_000);
                    }
                    server.execute(() -> {
                        BUSY.remove(id);
                        ServerPlayer now = server.getPlayerList().getPlayer(id);
                        if (now != null && RADIUS.containsKey(id) && now.level() == server.overworld()) {
                            if (farGrid != null) ServerPlayNetworking.send(now, farGrid);
                            if (nearGrid != null) ServerPlayNetworking.send(now, nearGrid);
                        }
                    });
                } catch (Throwable t) {
                    BUSY.remove(id);
                    LOG.warn("Weather grid failed", t);
                }
            });
        }
    }

    /** The grid around block (x, z) reaching {@code radius} blocks each way. */
    static WeatherGridPayload sample(int page, double x, double z, int radius, long tick, float day, int seaLevel) {
        int cell = Math.max(16, (int) Math.ceil(2.0 * radius / SIZE / 16.0) * 16);
        int ox = Math.floorDiv((int) Math.floor(x), cell) * cell - SIZE / 2 * cell;
        int oz = Math.floorDiv((int) Math.floor(z), cell) * cell - SIZE / 2 * cell;
        int n = SIZE * SIZE;
        byte[] cloud = new byte[n], rain = new byte[n], thunder = new byte[n], temp = new byte[n];
        byte[] windU = new byte[n], windV = new byte[n];
        byte[] form = new byte[n], mid = new byte[n], high = new byte[n], lens = new byte[n];
        byte[] streets = new byte[n], open = new byte[n], waves = new byte[n];
        for (int j = 0; j < SIZE; j++) {
            double bz = oz + (j + 0.5) * cell;
            for (int i = 0; i < SIZE; i++) {
                double bx = ox + (i + 0.5) * cell;
                WeatherModel.Sample s = WeatherService.sampleAt(bx, bz, tick, day);
                int k = j * SIZE + i;
                cloud[k] = unit(s.cloud());
                rain[k] = unit(s.rain());
                thunder[k] = unit(s.thunder());
                float t = WeatherService.groundTemperature(bx, bz, s);
                temp[k] = (byte) Math.max(0, Math.min(255, Math.round((t + 50f) * 2.55f)));
                windU[k] = WeatherGridPayload.wind(s.windU());
                windV[k] = WeatherGridPayload.wind(s.windV());
                form[k] = unit(s.form());
                mid[k] = unit(s.mid());
                high[k] = unit(s.high());
                lens[k] = unit(s.lens());
                streets[k] = unit(s.streets());
                open[k] = unit(s.open());
                waves[k] = unit(s.waves());
            }
        }
        float[] drift = WeatherService.driftBlocksPerTick(tick);
        return new WeatherGridPayload(page, tick, ox, oz, cell, SIZE, (float) WeatherService.metresPerBlock(), seaLevel,
                drift[0], drift[1], cloud, rain, thunder, temp, windU, windV, form, mid, high, lens, streets, open, waves);
    }

    private static byte unit(float v) {
        return (byte) Math.max(0, Math.min(255, Math.round(v * 255f)));
    }
}

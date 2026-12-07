package com.github.xandergos.terraindiffusionmc.weather;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The weather as air that moves: a simulation on a grid of {@link #CELL_M} cells over
 * {@link #RADIUS_M} around every player, in which each cell's air, moisture and cloud are carried
 * to the next by the wind.
 *
 * <p>{@link WeatherModel} gives the large-scale weather (the moving systems, their rain bands and
 * shields, the sun, the steering wind); this carries the air through it and lets the ground act on
 * it on the way:
 *
 * <ul>
 *   <li><b>Transport.</b> Each step, every field is taken from upwind (semi-Lagrangian, cubic and
 *   clamped so nothing new is invented between cells): the low cloud, rain and storms with the wind
 *   near the ground, the middle cloud and the high cloud with the faster winds aloft. A cloud
 *   raised in one place drifts on and lingers while the air stays moist: plumes downwind of hills,
 *   storms and their anvil cirrus carried away, rain bands that move as one.</li>
 *   <li><b>Air masses.</b> The air's temperature and moisture change only slowly on the way: over
 *   the sea towards the water's, over land towards the land's (the day's heating included). Cold
 *   air pouring off land over warmer sea is warmed and moistened from below, its boundary layer
 *   deepens with the distance over water: a clear strip off the coast, then cloud streets, then
 *   open cells further out. Warm moist air over colder water turns to stratus and fog.</li>
 *   <li><b>The ground.</b> Air rising up a slope makes cloud and rain; air sinking in the lee of a
 *   range dries out (rain shadow, foehn gaps); a strong wind over a ridge sets up lee waves.</li>
 *   <li><b>The sun.</b> Heated land raises a deep boundary layer by day and fair-weather cumulus
 *   over it, none over the cooler sea; warm, moist air over hot ground grows storms.</li>
 * </ul>
 *
 * <p>The grid is the same for every player (tiles fixed to the world), so players near each other
 * share their weather. Beyond {@link #RADIUS_M} a ring of tiles is held at the large-scale weather:
 * the air that flows in. Tiles nobody needs any more are dropped; new ones start from the
 * large-scale weather and are run forward a while before they are shown. Nothing is saved: after a
 * restart the weather starts again from the large-scale weather.
 *
 * <p>Steps run on one thread (the weather worker); {@link #sample} may be called from any thread
 * and reads the last finished step.
 */
public final class WeatherSim {
    /** Width of a cell (world metres). */
    public static final double CELL_M = 3000.0;
    /** Cells per tile side. */
    static final int TS = 32;
    static final double TILE_M = CELL_M * TS;
    /** Simulated around every player (world metres). */
    public static final double RADIUS_M = 300_000.0;
    /** Cooling (degC) of the air under the heaviest rain, as {@link WeatherModel}'s. */
    static final float RAIN_COOLING = WeatherModel.RAIN_COOLING;
    /** Width of the ring held at the large-scale weather beyond it. */
    static final double EDGE_M = 100_000.0;
    private static final int HALO = 4, P = TS + 2 * HALO;
    /** Steps after which a tile nobody needs is dropped. */
    private static final int KEEP_STEPS = 48;

    // the air's state: carried by the wind
    static final int AT = 0, Q = 1, H = 2, C = 3, R = 4, S = 5, M = 6, I = 7, NP = 8;
    // worked out from it each step (not carried)
    static final int FORM = 8, STREETS = 9, OPEN = 10, WAVES = 11, NS = 12;
    // the large-scale weather and the ground under each cell
    static final int F_TEQ = 0, F_HUM = 1, F_SYN = 2, F_FAIR = 3, F_RAIN = 4, F_THUN = 5, F_MID = 6, F_HIGH = 7,
            F_LENS = 8, F_AU = 9, F_AV = 10, F_WU = 11, F_WV = 12, F_HEAT = 13, F_ANOM = 14, F_DIUR = 15,
            F_FORM = 16, F_LIFT = 17, F_RIDGE = 18, F_SEAS = 19, F_SSEA = 20, NF = 21;

    /** What the sim knows of the ground: NaN where it is not known yet. */
    public interface Ground {
        /** Elevation (m) of the ground or, at sea, of the sea floor (negative), at world metres (x, z). */
        float elevation(double x, double z);

        /** Mean annual temperature (degC) at the mean ground. */
        float temperature(double x, double z);

        /** Mean annual precipitation (mm). */
        float precipitation(double x, double z);

        /** Temperature seasonality (WorldClim BIO4, {@link WeatherModel.Climate#temperatureStd}); NaN where unknown. */
        default float temperatureStd(double x, double z) {
            return Float.NaN;
        }

        /** Precipitation seasonality (WorldClim BIO15, %); NaN where unknown. */
        default float precipitationCv(double x, double z) {
            return Float.NaN;
        }
    }

    private static final class Tile {
        final int ti, tj;
        /** Ground elevation (m, the sea surface at sea), land (0..1), climate; NaN-free. */
        final float[] elev = new float[TS * TS], land = new float[TS * TS], tclim = new float[TS * TS],
                precip = new float[TS * TS], tstd = new float[TS * TS], pcv = new float[TS * TS];
        final boolean[] known = new boolean[TS * TS];
        final float[][] force = new float[NF][TS * TS];
        volatile float[][] state;
        boolean edge;
        long seen;
        int unknown;

        Tile(int ti, int tj) {
            this.ti = ti;
            this.tj = tj;
        }
    }

    private final WeatherModel model;
    private final Ground ground;
    private final Map<Long, Tile> tiles = new ConcurrentHashMap<>();
    private long steps;
    private volatile boolean ready;
    /** Day of the year of the last step (NaN before the first). */
    private double lastDoy = Double.NaN;

    public WeatherSim(WeatherModel model, Ground ground) {
        this.model = model;
        this.ground = ground;
    }

    private static long key(int ti, int tj) {
        return ((long) ti << 32) ^ (tj & 0xffffffffL);
    }

    /** Whether a step has finished (before that, {@link #sample} answers null everywhere). */
    public boolean ready() {
        return ready;
    }

    /** Tiles held now (for tests and the debug screen). */
    public int tileCount() {
        return tiles.size();
    }

    // ------------------------------------------------------------------
    // Stepping
    // ------------------------------------------------------------------

    /**
     * Moves the weather on by dt game seconds to game second t, around the players at world
     * metres {x, z}. Runs new ground forward a while first (spin-up), so it is shown developed.
     *
     * @param day phase of the day-night swing ({@link WeatherService#dayPhase})
     * @param doy day of the year ({@link Season#doyContinuous}; NaN for no seasons)
     */
    public synchronized void step(List<double[]> players, double t, float day, double doy, double dt) {
        if (players.isEmpty()) return;
        steps++;
        // the calendar jumped (a /time set, a long sleep): the air takes the new season at once
        boolean jump = !Double.isNaN(doy) && !Double.isNaN(lastDoy) && seasonGap(doy, lastDoy) > 2.0;
        lastDoy = doy;
        List<Tile> fresh = place(players, t, day, doy);
        if (jump) {
            for (Tile tile : tiles.values()) {
                if (fresh.contains(tile)) continue;
                for (int k = 0; k < TS * TS; k++) force(tile, k, t, day, doy);
                tile.state = equilibrium(tile);
            }
        } else {
            refreshForcing(t, day, doy);
        }
        boolean spin = !ready || jump || fresh.size() * 4 > tiles.size();
        if (spin) {
            // new ground: run it forward an hour and a half with the weather as it is now, long
            // enough for the air to cross a few hundred kilometres (air off a coast, plumes)
            for (int k = 0; k < 60; k++) advance(80.0);
        }
        advance(dt);
        ready = true;
    }

    /** Days between two days of the year, the short way round. */
    private static double seasonGap(double a, double b) {
        double d = Math.abs(a - b) % Season.DAYS_PER_YEAR;
        return Math.min(d, Season.DAYS_PER_YEAR - d);
    }

    /** Makes the tiles the players need, marks the ring at the edge, and drops the rest. */
    private List<Tile> place(List<double[]> players, double t, float day, double doy) {
        List<Tile> fresh = new ArrayList<>();
        Map<Long, Boolean> want = new java.util.HashMap<>();
        double reach = RADIUS_M + EDGE_M;
        for (double[] p : players) {
            int ti0 = (int) Math.floor((p[0] - reach) / TILE_M), ti1 = (int) Math.floor((p[0] + reach) / TILE_M);
            int tj0 = (int) Math.floor((p[1] - reach) / TILE_M), tj1 = (int) Math.floor((p[1] + reach) / TILE_M);
            for (int ti = ti0; ti <= ti1; ti++) {
                for (int tj = tj0; tj <= tj1; tj++) {
                    double x0 = ti * TILE_M, z0 = tj * TILE_M;
                    double dx = Math.max(0, Math.max(x0 - p[0], p[0] - x0 - TILE_M));
                    double dz = Math.max(0, Math.max(z0 - p[1], p[1] - z0 - TILE_M));
                    double d = Math.hypot(dx, dz);
                    if (d > reach) continue;
                    long k = key(ti, tj);
                    boolean active = d <= RADIUS_M;
                    want.merge(k, active, Boolean::logicalOr);
                }
            }
        }
        for (Map.Entry<Long, Boolean> e : want.entrySet()) {
            long k = e.getKey();
            Tile tile = tiles.get(k);
            if (tile == null) {
                tile = new Tile((int) (k >> 32), (int) k);
                tile.edge = !e.getValue();
                initGround(tile);
                tiles.put(k, tile);
                fresh.add(tile);
            }
            tile.edge = !e.getValue();
            tile.seen = steps;
        }
        tiles.values().removeIf(tile -> steps - tile.seen > KEEP_STEPS);
        // the new tiles' weather: their ground first (orography needs the neighbours'), then the air
        for (Tile tile : fresh) {
            for (int k = 0; k < TS * TS; k++) force(tile, k, t, day, doy);
            tile.state = equilibrium(tile);
        }
        return fresh;
    }

    private void initGround(Tile tile) {
        int n = 0;
        for (int k = 0; k < TS * TS; k++) {
            readGround(tile, k);
            if (!tile.known[k]) n++;
        }
        tile.unknown = n;
    }

    private void readGround(Tile tile, int k) {
        double x = (tile.ti * TS + (k % TS) + 0.5) * CELL_M, z = (tile.tj * TS + (k / TS) + 0.5) * CELL_M;
        float e = ground.elevation(x, z), tc = ground.temperature(x, z), pr = ground.precipitation(x, z);
        tile.tstd[k] = ground.temperatureStd(x, z);   // NaN stays NaN: Seasons has its fallbacks
        tile.pcv[k] = ground.precipitationCv(x, z);
        tile.known[k] = !Float.isNaN(e);
        if (!tile.known[k]) {
            // unknown ground: middling land, a middling climate
            tile.elev[k] = 100f;
            tile.land[k] = 1f;
            tile.tclim[k] = Float.isNaN(tc) ? 10f : tc;
            tile.precip[k] = Float.isNaN(pr) ? 700f : pr;
            return;
        }
        // the share of land around the cell: the coast lies between the climate's 8 km cells
        float land = 0f;
        for (int a = -1; a <= 1; a += 2) {
            for (int b = -1; b <= 1; b += 2) {
                float n = ground.elevation(x + a * 0.5 * CELL_M, z + b * 0.5 * CELL_M);
                land += (Float.isNaN(n) ? e : n) > 0f ? 0.25f : 0f;
            }
        }
        tile.elev[k] = Math.max(0f, e);
        tile.land[k] = land;
        tile.tclim[k] = Float.isNaN(tc) ? 10f : tc;
        tile.precip[k] = Float.isNaN(pr) ? 700f : pr;
    }

    /** Refreshes the large-scale weather of an eighth of the cells (each every eight steps). */
    private void refreshForcing(double t, float day, double doy) {
        int phase = (int) (steps & 7);
        boolean reground = steps % 24 == 0;
        for (Tile tile : tiles.values()) {
            if (reground && tile.unknown > 0) {
                for (int k = 0; k < TS * TS; k++) if (!tile.known[k]) readGround(tile, k);
                int n = 0;
                for (boolean b : tile.known) if (!b) n++;
                tile.unknown = n;
            }
            for (int k = 0; k < TS * TS; k++) {
                if ((((k % TS) + 3 * (k / TS)) & 7) == phase) force(tile, k, t, day, doy);
            }
        }
    }

    /** The large-scale weather over one cell, with the ground's slope and upwind ridge from the grid. */
    private void force(Tile tile, int k, double t, float day, double doy) {
        int gi = tile.ti * TS + (k % TS), gj = tile.tj * TS + (k / TS);
        double x = (gi + 0.5) * CELL_M, z = (gj + 0.5) * CELL_M;
        float[][] f = tile.force;
        // the wind's direction: from the last forcing, or the steering wind for a new cell
        double au = f[F_AU][k], av = f[F_AV][k];
        if (au == 0 && av == 0) {
            double[] s = model.steering(t);
            au = s[0];
            av = s[1];
        }
        double sp = Math.hypot(au, av);
        double ux = au / Math.max(1e-6, sp), uz = av / Math.max(1e-6, sp);
        float h = tile.elev[k];
        float ahead = elevationAt(x + ux * CELL_M, z + uz * CELL_M, h);
        float behind = elevationAt(x - ux * CELL_M, z - uz * CELL_M, h);
        float lift = (ahead - behind) / (float) (2 * CELL_M);
        float ridge = h;
        for (double d : new double[]{6000, 12000, 21000, 33000}) {
            ridge = Math.max(ridge, elevationAt(x - ux * d, z - uz * d, h));
        }
        WeatherModel.Forcing fc = model.forcing(x, z, t, tile.precip[k], tile.tclim[k], h, lift, ridge, day,
                tile.tstd[k], tile.pcv[k], doy);
        WeatherModel.Sample s = fc.sample();
        f[F_TEQ][k] = tile.tclim[k] + s.tempAnomaly();
        f[F_HUM][k] = s.humidity();
        f[F_SYN][k] = fc.synoptic();
        f[F_FAIR][k] = fc.fairCu();
        f[F_RAIN][k] = s.rain();
        f[F_THUN][k] = s.thunder();
        f[F_MID][k] = s.mid();
        f[F_HIGH][k] = s.high();
        f[F_LENS][k] = s.lens();
        // the air moves with the systems (the steering wind) and turns only partly with the local
        // circulation: clouds keep pace with the weather that makes them
        double[] steer = model.steering(t);
        f[F_AU][k] = (float) (steer[0] + 0.35 * (fc.advU() - steer[0]));
        f[F_AV][k] = (float) (steer[1] + 0.35 * (fc.advV() - steer[1]));
        f[F_WU][k] = s.windU();
        f[F_WV][k] = s.windV();
        f[F_HEAT][k] = fc.heating();
        f[F_ANOM][k] = s.tempAnomaly();
        f[F_DIUR][k] = s.diurnal();
        f[F_FORM][k] = s.form();
        f[F_LIFT][k] = lift;
        f[F_RIDGE][k] = ridge;
        f[F_SEAS][k] = fc.season();
        f[F_SSEA][k] = fc.seaSeason();
    }

    /** Ground elevation (m) at world metres from the tiles held, else {@code fallback}. */
    private float elevationAt(double x, double z, float fallback) {
        int gi = (int) Math.floor(x / CELL_M - 0.5), gj = (int) Math.floor(z / CELL_M - 0.5);
        float fx = (float) (x / CELL_M - 0.5 - gi), fz = (float) (z / CELL_M - 0.5 - gj);
        float a = cellElev(gi, gj, fallback), b = cellElev(gi + 1, gj, fallback);
        float c = cellElev(gi, gj + 1, fallback), d = cellElev(gi + 1, gj + 1, fallback);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    private float cellElev(int gi, int gj, float fallback) {
        Tile t = tiles.get(key(Math.floorDiv(gi, TS), Math.floorDiv(gj, TS)));
        return t == null ? fallback : t.elev[Math.floorMod(gj, TS) * TS + Math.floorMod(gi, TS)];
    }

    /** One step of dt game seconds: carry every field from upwind, then let the ground and the sky act. */
    private void advance(double dt) {
        Map<Tile, float[][]> next = new java.util.HashMap<>();
        float[] st = new float[NS];
        float[][] pad = new float[NP][P * P];
        for (Tile tile : tiles.values()) {
            if (tile.edge) {
                next.put(tile, equilibrium(tile));
                continue;
            }
            gather(tile, pad);
            float[][] out = new float[NS][TS * TS];
            float[][] f = tile.force;
            double scale = dt / CELL_M, lim = HALO - 1.6;
            for (int j = 0; j < TS; j++) {
                for (int i = 0; i < TS; i++) {
                    int k = j * TS + i;
                    double dx = Math.max(-lim, Math.min(lim, f[F_AU][k] * scale));
                    double dz = Math.max(-lim, Math.min(lim, f[F_AV][k] * scale));
                    double px = HALO + i - dx, pz = HALO + j - dz;
                    for (int v = AT; v <= S; v++) st[v] = cubic(pad[v], px, pz);
                    // the middle and high cloud ride the faster winds aloft
                    double mx = Math.max(-lim, Math.min(lim, dx * 1.3)), mz = Math.max(-lim, Math.min(lim, dz * 1.3));
                    st[M] = cubic(pad[M], HALO + i - mx, HALO + j - mz);
                    double hx = Math.max(-lim, Math.min(lim, dx * 1.7)), hz = Math.max(-lim, Math.min(lim, dz * 1.7));
                    st[I] = cubic(pad[I], HALO + i - hx, HALO + j - hz);
                    physics(tile, k, st, dt);
                    for (int v = 0; v < NS; v++) out[v][k] = st[v];
                }
            }
            next.put(tile, out);
        }
        for (Map.Entry<Tile, float[][]> e : next.entrySet()) e.getKey().state = e.getValue();
    }

    /** The carried fields of a tile and a ring of its neighbours' cells around it. */
    private void gather(Tile tile, float[][] pad) {
        Tile[] around = new Tile[9];
        for (int b = -1; b <= 1; b++) {
            for (int a = -1; a <= 1; a++) around[(b + 1) * 3 + a + 1] = tiles.get(key(tile.ti + a, tile.tj + b));
        }
        float[][] own = tile.state;
        for (int pj = 0; pj < P; pj++) {
            int cj = pj - HALO;
            int tb = cj < 0 ? -1 : (cj >= TS ? 1 : 0);
            for (int pi = 0; pi < P; pi++) {
                int ci = pi - HALO;
                int ta = ci < 0 ? -1 : (ci >= TS ? 1 : 0);
                Tile n = around[(tb + 1) * 3 + ta + 1];
                float[][] src;
                int k;
                if (n != null && n.state != null) {
                    src = n.state;
                    k = Math.floorMod(cj, TS) * TS + Math.floorMod(ci, TS);
                } else {
                    // nothing beyond: the edge cell's own value
                    src = own;
                    k = Math.max(0, Math.min(TS - 1, cj)) * TS + Math.max(0, Math.min(TS - 1, ci));
                }
                int o = pj * P + pi;
                for (int v = 0; v < NP; v++) pad[v][o] = src[v][k];
            }
        }
    }

    /** Catmull-Rom at (x, z) in a padded field, clamped to the four nearest values (no new extremes). */
    private static float cubic(float[] a, double x, double z) {
        int i = (int) Math.floor(x), j = (int) Math.floor(z);
        double fx = x - i, fz = z - j;
        double[] wx = weights(fx), wz = weights(fz);
        double sum = 0;
        for (int b = 0; b < 4; b++) {
            int row = (j - 1 + b) * P;
            double r = 0;
            for (int c = 0; c < 4; c++) r += wx[c] * a[row + i - 1 + c];
            sum += wz[b] * r;
        }
        float n0 = a[j * P + i], n1 = a[j * P + i + 1], n2 = a[(j + 1) * P + i], n3 = a[(j + 1) * P + i + 1];
        float lo = Math.min(Math.min(n0, n1), Math.min(n2, n3)), hi = Math.max(Math.max(n0, n1), Math.max(n2, n3));
        return (float) Math.max(lo, Math.min(hi, sum));
    }

    private static double[] weights(double t) {
        double t2 = t * t, t3 = t2 * t;
        return new double[]{
                0.5 * (-t3 + 2 * t2 - t),
                0.5 * (3 * t3 - 5 * t2 + 2),
                0.5 * (-3 * t3 + 4 * t2 + t),
                0.5 * (t3 - t2)};
    }

    // ------------------------------------------------------------------
    // Physics
    // ------------------------------------------------------------------

    /** Saturation specific humidity (g/kg) at a temperature (degC), near the ground. */
    static float qs(float t) {
        double es = 6.112 * Math.exp(17.62 * t / (243.12 + t));
        return (float) (622.0 * es / (950.0 - es));
    }

    /** Dew point (degC) of air holding q g/kg near the ground. */
    static float dewPoint(float q) {
        double es = Math.max(1e-3, q * 950.0 / (622.0 + q));
        double g = Math.log(es / 6.112);
        return (float) (243.12 * g / (17.62 - g));
    }

    private static float sat01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    /**
     * Temperature of the surface under the air: the land's (the sun's heating in it) or the sea's. The sea follows
     * its own season (smaller and later, {@link Seasons#seaOffset}) and 30% of the spells.
     */
    private static float surfaceTemp(Tile tile, float[][] f, int k) {
        float land = tile.land[k];
        float sea = tile.tclim[k] + f[F_SSEA][k] + 0.3f * (f[F_ANOM][k] - f[F_DIUR][k] - f[F_SEAS][k]);
        return land * f[F_TEQ][k] + (1f - land) * sea;
    }

    /** The state a cell's air would settle at under its large-scale weather (new and edge cells). */
    private float[][] equilibrium(Tile tile) {
        float[][] out = new float[NS][TS * TS];
        float[][] f = tile.force;
        float[] st = new float[NS];
        for (int k = 0; k < TS * TS; k++) {
            float land = tile.land[k];
            float tsfc = surfaceTemp(tile, f, k);
            st[AT] = land * f[F_TEQ][k] + (1f - land) * (0.5f * f[F_TEQ][k] + 0.5f * tsfc);
            st[Q] = f[F_HUM][k] * qs(st[AT]) * (land + (1f - land) * 1.05f);
            st[H] = 350f + land * 1700f * f[F_HEAT][k];
            st[C] = Math.max(f[F_SYN][k], land * f[F_FAIR][k]);
            st[R] = f[F_RAIN][k];
            st[S] = f[F_THUN][k];
            st[M] = f[F_MID][k];
            st[I] = f[F_HIGH][k];
            // let the cell's own physics settle it (a long step: the targets, not the rates)
            physics(tile, k, st, 1e5);
            for (int v = 0; v < NS; v++) out[v][k] = st[v];
        }
        return out;
    }

    /**
     * What the ground, the sun and the large-scale weather do to a cell's air over dt game seconds
     * (rates are per game second: the game's day is 72 times shorter than a real one, its weather
     * moves accordingly), and the cloud's form and organisation that follow.
     */
    private void physics(Tile tile, int k, float[] st, double dt) {
        float[][] f = tile.force;
        float land = tile.land[k];
        float teq = f[F_TEQ][k], hum = f[F_HUM][k], heat = f[F_HEAT][k];
        float tsfc = surfaceTemp(tile, f, k);
        float wind = (float) Math.hypot(f[F_WU][k], f[F_WV][k]);
        float wf = 0.4f + 0.6f * Math.min(1f, wind / 8f);
        float d = (float) dt;

        // the air takes the surface's temperature and moisture: fast when the surface is warmer
        // (it stirs the air), slowly when colder (stable air hardly mixes); and drifts back to the
        // large-scale weather's air mass over a couple of hours
        // (every rate is stepped implicitly: stable for any step, and a long step gives the balance)
        float at = st[AT];
        float kT = (tsfc > at ? 1f / 4000f : 1f / 9000f) * wf;
        at = relax(at, d, kT, tsfc, 1f / 14400f, teq);
        float q = Math.max(0.1f, st[Q]);
        float qsfc = land * hum * qs(teq) + (1f - land) * 0.8f * qs(tsfc);
        float kq = (qsfc > q ? 1f / 3500f : 1f / 9000f) * wf;
        // (rain takes water out of the air as it falls)
        q = (q + d * (kq * qsfc + hum * qs(at) / 14400f)) / (1f + d * (kq + 1f / 14400f + st[R] / 4000f));
        q = Math.min(q, 1.15f * qs(at));

        // the boundary layer: deep over heated land by day and over sea warmer than the air
        float instab = Math.max(0f, tsfc - at);
        float stable = sat01((at - tsfc + 0.5f) / 2f);
        // over land it follows the sun (thermals stir it up within the hour, it collapses at dusk);
        // over sea it deepens as long as the water heats the air from below and the air sinks
        // back slowly: cold air deepens its layer the further it goes over warm water
        float hLand = relax(st[H], d, 1f / 1500f, Math.min(3000f, 350f + 1700f * heat + 120f * instab), 0f, 0f);
        float hSea = (st[H] + d * (0.06f * instab + 400f / 9000f)) / (1f + d / 9000f);
        float h = Math.max(250f, Math.min(3000f, land * hLand + (1f - land) * hSea));

        // cloud in the boundary layer where it reaches its condensation level
        float lcl = Math.max(0f, 125f * (at - dewPoint(q)));
        float lift = f[F_LIFT][k], ridge = f[F_RIDGE][k], elev = tile.elev[k];
        float up = sat01(lift * 30f);
        float lee = Math.max(0f, Math.min(0.7f, (ridge - elev - 300f) / 1500f)) + 0.5f * sat01(-lift * 30f);
        float layer = sat01((h - lcl) / (stable > 0.5f ? 250f : 900f));
        float cBL = layer * (0.35f + 0.65f * stable) * (1f - 0.6f * Math.min(1f, lee));
        float cFair = land * f[F_FAIR][k];
        float cSyn = f[F_SYN][k] * (1f + 0.5f * up) * (1f - 0.5f * Math.min(1f, lee));
        float upSlope = 0.35f * up * sat01((h - lcl + 400f) / 600f);
        float cGen = Math.min(1f, Math.max(cSyn, Math.max(cBL, cFair)) + upSlope);
        // cloud forms quickly, and lingers while the air stays moist (dries fast in sinking air)
        float c = st[C];
        float wet = sat01(1f - lcl / 1500f);
        float tau = cGen > c ? 400f : 600f * (0.5f + wet) * (1f - 0.6f * Math.min(1f, lee));
        c = relax(c, d, 1f / Math.max(60f, tau), cGen, 0f, 0f);

        // storms: the large-scale weather's, and where warm, moist air rises over hot ground or
        // cold air over a much warmer sea
        float convLand = heat * sat01((q - 8f) / 6f) * sat01((at - 14f) / 10f);
        float convSea = sat01((instab - 4f) / 6f) * sat01((q - 7f) / 6f) * 0.5f;
        float conv = land * convLand + (1f - land) * convSea;
        float sGen = Math.max(f[F_THUN][k], sat01((conv - 0.45f) / 0.35f) * (0.5f + 0.5f * up));
        float s = st[S];
        s = relax(s, d, sGen > s ? 1f / 400f : 1f / 1200f, sGen, 0f, 0f);

        // rain: the large-scale bands (heavier up a slope, little in the lee), deep cloud, storms
        float rGen = Math.max(f[F_RAIN][k] * (1f + 0.6f * up) * (1f - 0.6f * Math.min(1f, lee)),
                0.4f * sat01((c - 0.8f) / 0.2f) * sat01((h - lcl - 600f) / 800f));
        rGen = Math.max(rGen, 0.9f * s);
        float r = st[R];
        r = relax(r, d, rGen > r ? 1f / 200f : 1f / 250f, rGen, 0f, 0f);
        r = Math.min(r, Math.max(c, s));

        // the middle and high cloud: the large-scale weather's, and storms' outflow (anvils)
        float mGen = Math.max(f[F_MID][k], 0.7f * s);
        float m = relax(st[M], d, mGen > st[M] ? 1f / 700f : 1f / 1200f, mGen, 0f, 0f);
        float iGen = Math.max(f[F_HIGH][k], 0.85f * s);
        float i = relax(st[I], d, iGen > st[I] ? 1f / 700f : 1f / 1800f, iGen, 0f, 0f);

        // the low cloud's form: the large-scale weather's where its systems make the cloud, else
        // layered in stable air (stratocumulus, stratus, fog) and heaped where the air is stirred
        float unstable = sat01((tsfc - at - 0.5f) / 2.5f);
        float own = Math.max(cBL, cFair);
        float wSyn = cSyn / Math.max(1e-3f, cSyn + own);
        float simForm = 0.12f + 0.45f * stable * (1f - land * heat) + 0.35f * stable * sat01((layer - 0.5f) * 2f)
                - 0.1f * unstable;
        float form = sat01(f[F_FORM][k] * wSyn + simForm * (1f - wSyn)) * (1f - sat01(s * 2.5f));

        // organisation: rolls (streets) in a stirred layer under a strong wind while it is shallow,
        // open cells once it has deepened over a much warmer sea; lee waves in stable air over a
        // ridge in a strong wind
        float streets = unstable * sat01((wind - 2.5f) / 3f) * (1f - sat01((h - 1300f) / 600f))
                + land * heat * 0.6f * sat01((wind - 6f) / 4f) * (1f - stable);
        float open = (1f - land) * sat01((tsfc - at - 1f) / 2.5f) * sat01((h - 1200f) / 600f);
        float waves = sat01((ridge - elev - 150f) / 600f) * sat01((ridge - 250f) / 800f) * sat01((wind - 4f) / 4f)
                * (0.3f + 0.7f * stable) * (1f - sat01(s * 3f));

        st[AT] = at;
        st[Q] = q;
        st[H] = h;
        st[C] = c;
        st[R] = r;
        st[S] = s;
        st[M] = m;
        st[I] = i;
        st[FORM] = form;
        st[STREETS] = sat01(streets);
        st[OPEN] = open;
        st[WAVES] = waves;
    }

    /** x relaxed for d seconds towards a at rate ka and towards b at rate kb (backward Euler). */
    private static float relax(float x, float d, float ka, float a, float kb, float b) {
        return (x + d * (ka * a + kb * b)) / (1f + d * (ka + kb));
    }

    /**
     * The raw state of the cell at world metres (x, z) for debugging: air temperature, moisture
     * (g/kg), boundary layer depth (m), low cloud, rain, storm, middle, high, form, streets, open
     * cells, lee waves, then the surface temperature, land, wind speed (m/s) and the dew point;
     * null where no tile is held.
     */
    public float[] probe(double x, double z) {
        int gi = (int) Math.floor(x / CELL_M), gj = (int) Math.floor(z / CELL_M);
        Tile t = tiles.get(key(Math.floorDiv(gi, TS), Math.floorDiv(gj, TS)));
        if (t == null || t.state == null) return null;
        int k = Math.floorMod(gj, TS) * TS + Math.floorMod(gi, TS);
        float[] out = new float[NS + 4];
        for (int n = 0; n < NS; n++) out[n] = t.state[n][k];
        out[NS] = surfaceTemp(t, t.force, k);
        out[NS + 1] = t.land[k];
        out[NS + 2] = (float) Math.hypot(t.force[F_WU][k], t.force[F_WV][k]);
        out[NS + 3] = dewPoint(t.state[Q][k]);
        return out;
    }

    // ------------------------------------------------------------------
    // Reading
    // ------------------------------------------------------------------

    /**
     * The weather at world metres (x, z) from the last finished step, or null where the sim holds
     * no tiles (or has not stepped yet).
     */
    public WeatherModel.Sample sample(double x, double z) {
        if (!ready) return null;
        double u = x / CELL_M - 0.5, v = z / CELL_M - 0.5;
        int gi = (int) Math.floor(u), gj = (int) Math.floor(v);
        float fx = (float) (u - gi), fz = (float) (v - gj);
        float[] acc = new float[NS + 6];
        float wsum = 0f;
        for (int b = 0; b <= 1; b++) {
            for (int a = 0; a <= 1; a++) {
                int ci = gi + a, cj = gj + b;
                Tile t = tiles.get(key(Math.floorDiv(ci, TS), Math.floorDiv(cj, TS)));
                float[][] st = t == null ? null : t.state;
                if (st == null) continue;
                float w = (a == 0 ? 1 - fx : fx) * (b == 0 ? 1 - fz : fz);
                if (w <= 0f) continue;
                int k = Math.floorMod(cj, TS) * TS + Math.floorMod(ci, TS);
                for (int n = 0; n < NS; n++) acc[n] += w * st[n][k];
                acc[NS] += w * t.tclim[k];
                acc[NS + 1] += w * t.force[F_DIUR][k];
                acc[NS + 2] += w * t.force[F_WU][k];
                acc[NS + 3] += w * t.force[F_WV][k];
                acc[NS + 4] += w * t.force[F_LENS][k];
                wsum += w;
            }
        }
        if (wsum < 0.5f) return null;
        for (int n = 0; n < acc.length; n++) acc[n] /= wsum;
        float rain = sat01(acc[R]);
        float thunder = sat01(acc[S]) * sat01(rain * 3f);
        float cloud = sat01(Math.max(acc[C], rain));
        // the carried air is the air mass: it changes over hours of play (spells, air off the sea, cold air
        // pouring out), far slower than a game day, so it holds the day's mean, hardly any of the day-night
        // swing, and hardly any of the cooling of a shower passing over. Both come from here and now: the
        // swing from the large-scale weather's sun and cloud, the cooling from the rain falling here.
        float diurnal = acc[NS + 1];
        float anomaly = acc[AT] - acc[NS] + diurnal - RAIN_COOLING * rain;
        float humidity = Math.max(0.12f, Math.min(0.97f, acc[Q] / qs(acc[AT])));
        // storms' outflow: gusts out ahead of the rain
        float push = 3f * rain + 4f * thunder;
        float wu = acc[NS + 2], wv = acc[NS + 3];
        float ws = (float) Math.hypot(wu, wv);
        if (ws > 1e-3f) {
            wu += push * wu / ws;
            wv += push * wv / ws;
        }
        return new WeatherModel.Sample(rain, thunder, cloud, anomaly, diurnal, humidity, wu, wv, sat01(acc[FORM]),
                sat01(acc[M]), sat01(acc[I]), sat01(acc[NS + 4]), sat01(acc[STREETS]), sat01(acc[OPEN]),
                sat01(acc[WAVES]));
    }
}

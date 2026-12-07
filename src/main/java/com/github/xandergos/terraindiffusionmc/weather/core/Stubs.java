package com.github.xandergos.terraindiffusionmc.weather.core;

import com.github.xandergos.terraindiffusionmc.weather.Season;
import java.util.List;

/** Defaults so every WP runs alone: a temperate climate, a seasonal westerly, no systems, no micro terms. */
public final class Stubs {
    private Stubs() {}
    public static final ClimateCell CELL = new ClimateCell(12f, -6.5f, 10f, 25f, 800f, 30f, 10, ClimateCell.BLEND,
            14f, 3f, 0.4f, 200f, 45f, 0.2f, 300f, 200f, false);

    public static final ClimateSource CLIMATE = new ClimateSource() {
        public ClimateCell cell(double x, double z) { return CELL; }
        public boolean ready(double x, double z) { return true; }
        public boolean calibrated(double x, double z) { return false; }
        public float eps(double x, double z, int m) { return 1f; }
        public float rhCritOffset(double x, double z, int m) { return 0f; }
        public float modMean(double x, double z, int m, int v) { return 0f; }
    };

    public static final Driver DRIVER = new Driver() {
        public void sample(double x, double z, double t, double doy, DriverSample o) { fillDriver(CELL, doy, o); }
        public void setForcing(int kind, double a, double b) {}
        public long epoch() { return 0; }
    };

    /** Seasonal westerly with climatological θ850 and Γθ from the cell (winter factor w = 1 at the coldest day). */
    public static void fillDriver(ClimateCell c, double doy, DriverSample o) {
        double w = 0.5 * (1 - Season.annualShape(doy, c.coldestDoy()));
        o.pAnomHpa = 0; o.u850 = (float) (7 + 4 * w); o.v850 = 0; o.u500 = (float) (13 + 11 * w); o.v500 = 0;
        o.u250 = (float) (22 + 16 * w); o.v250 = 0;
        double t850 = c.tFreeClim(doy, 1500), t500 = c.tFreeClim(doy, 5500);
        double th850 = Thermo.theta(t850 + Thermo.T0, 850), th500 = Thermo.theta(t500 + Thermo.T0, 505);
        o.theta850K = (float) th850; o.gammaThetaKPerKm = (float) ((th500 - th850) / 4.0); o.theta850AnomK = 0;
        o.zTropM = (float) FreeAir.zTrop(c.phiEffDeg()); o.zJetM = (float) FreeAir.zJet(c.phiEffDeg());
        o.invBaseM = 1500; o.invDThetaK = 0; o.rhFree = 0.5f; o.rhBlTarget = 0.7f; o.wLsMs = 0; o.wFrontMs = 0;
        o.frontDistKm = Float.NaN; o.frontType = 0; o.frontNormalX = 0; o.frontNormalZ = 0; o.ncfr = 0;
        o.steerU = (float) (0.6 * o.u500); o.steerV = 0; o.lifePhase = 0; o.slowModeTK = 0; o.slowModeP = 0; o.regime = 0; o.forcing = 0;
    }

    /** A mutable time the B0 WeatherService.tick updates until WeatherClock (WP1) replaces it. */
    public static final class MutableTime implements WeatherTime {
        private volatile double seconds; private volatile long clock, generation;
        public void set(double s, long c) { seconds = s; clock = c; }
        public void bump() { generation++; }
        public double seconds() { return seconds; } public long clock() { return clock; } public long generation() { return generation; }
    }
    public static final MutableTime TIME = new MutableTime();

    /** Climatology view: T2 = tClim at the cell ground, RH 0.7, V10 = 0.55·V850 backed 30°, no precipitation. */
    public static RegionalView regional(ClimateSource climate, Driver driver, WeatherTime time) {
        return new RegionalView() {
            public int source() { return 4; }
            public long generation() { return 0; }
            public double weatherTime() { return time.seconds(); }
            public boolean covers(double x, double z) { return true; }
            public List<ConvCell> cells(double x, double z, double r) { return List.of(); }
            public void sample(double x, double z, RegionalSample o) {
                ClimateCell c = climate.cell(x, z); double doy = Season.doyContinuous(time.clock());
                DriverSample d = new DriverSample(); driver.sample(x, z, time.seconds(), doy, d);   // stub only: allocation accepted
                o.source = 4; o.generation = 0; o.groundM = c.groundMeanM(); o.seaFraction = c.sea() ? 1 : 0;
                o.theta850K = d.theta850K; o.gammaThetaKPerKm = d.gammaThetaKPerKm; o.zTropM = d.zTropM; o.zJetM = d.zJetM;
                o.invBaseM = d.invBaseM; o.invDThetaK = d.invDThetaK; o.rhFree = d.rhFree;
                o.u850 = d.u850; o.v850 = d.v850; o.u500 = d.u500; o.v500 = d.v500; o.u250 = d.u250; o.v250 = d.v250;
                o.t2C = c.tClim(doy, c.groundMeanM()); o.t2DailyMeanC = o.t2C; o.tSkinC = o.t2C;
                double p = Thermo.pressure(c.groundMeanM()); o.q2 = (float) Thermo.qFromRh(0.7, o.t2C, p);
                o.blDepthM = 800; o.residualTopM = Float.NaN; o.surfaceInversionK = 0;
                double a = Math.toRadians(30);   // backed 30° (to the left of the BL-top wind)
                o.u10 = (float) (0.55 * (d.u850 * Math.cos(a) + d.v850 * Math.sin(a)));
                o.v10 = (float) (0.55 * (-d.u850 * Math.sin(a) + d.v850 * Math.cos(a)));
                o.uBl = 0.8f * d.u850; o.vBl = 0.8f * d.v850; o.ustar = 0.3f; o.z0M = 0.1f; o.sensibleWm2 = 0; o.latentWm2 = 0;
                o.cloudLow = 0.2f; o.cloudMid = 0.1f; o.cloudHigh = 0.1f; o.cloudBaseM = c.groundMeanM() + 1000; o.cloudTopM = o.cloudBaseM + 800;
                o.capCloud = 0; o.fog = 0; o.precipMmH = 0; o.convectiveShare = 0; o.accumClock = 72;
                o.freezingLevelM = (float) Math.max(0, c.groundMeanM() + o.t2C / 0.0065); o.warmNoseKm = 0; o.coldLayerKm = 0;
                o.thunder = 0; o.capeJkg = 0; o.cinJkg = 0; o.form = 0.2f; o.streets = 0; o.openCells = 0; o.waves = 0; o.lens = 0; o.anvil = 0;
                for (int k = 0; k < 4; k++) { o.sweMm[k] = 0; o.bandHeightM[k] = c.groundP5M() + k * 300; }
                o.soilWetness = 0.5f; o.recentRainMm = 0; o.lakeIceM = 0; o.lakeSurfaceC = Math.max(0, o.t2C); o.sstC = c.sst(doy);
                o.tClimC = o.t2C; o.amplitudeK = c.amplitudeK(); o.coldestDoy = c.coldestDoy(); o.maritime = c.maritime();
                o.phiEffDeg = c.phiEffDeg(); o.pAnnualMm = c.pAnnualMm(); o.rhClim = 0.7f; o.frontDistKm = Float.NaN; o.frontType = 0;
            }
        };
    }
    public static final RegionalView REGIONAL = regional(CLIMATE, DRIVER, TIME);

    public static final MicroField MICRO = new MicroField() {
        public int source() { return 4; }
        public long generation() { return 0; }
        public boolean covers(double x, double z) { return false; }
        public byte waterKind(int bx, int bz) { return 0; }
        public void sample(double x, double z, MicroSample o) { neutral(o); }
    };
    public static void neutral(MicroSample o) {
        o.source = 4; o.generation = 0; o.groundM = Float.NaN; o.tpiM = 0; o.fillDepthM = 0; o.svf = 1; o.canopyM = 0; o.z0M = 0.1f; o.albedo = 0.2f;
        java.util.Arrays.fill(o.horizonDeg, 0f); o.dT2K = 0; o.poolDeltaK = 0; o.poolTopM = Float.NaN; o.dRh = 0; o.du10 = 0; o.dv10 = 0;
        o.channelAxisX = 0; o.channelAxisZ = 0; o.channelWeight = 0; o.speedUpDS = 0; o.shelter = 1; o.gapFactor = 1;
        o.fog = 0; o.fogTopM = Float.NaN; o.seaFog = 0; o.seaFogTopM = Float.NaN; o.cumulusLine = 0; o.convergence = 0;
        o.snowFactor = 1; o.blowingSnow = 0; o.rimeMmH = 0; o.hoar = false; o.waterKind = 0; o.coastDistM = Float.NaN;
        o.coastNx = 0; o.coastNz = 0; o.lakeSurfaceC = Float.NaN; o.waveHs = 0; o.wavePeriodS = 0; o.swellHs = 0; o.swellPeriodS = 0;
        o.swellDirDeg = 0; o.fetchM = 0; o.onshore = false;
    }
}

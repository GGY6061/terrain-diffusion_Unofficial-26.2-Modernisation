package com.github.xandergos.terraindiffusionmc.weather.core;
/** Stage timers shared by all WPs (pure; read by /td-weather perf and the harness). */
public final class WeatherPerf {
    private WeatherPerf() {}
    public static final int STAGES = 64;
    private static final String[] NAMES = new String[STAGES];
    private static final java.util.concurrent.atomic.AtomicLongArray NANOS = new java.util.concurrent.atomic.AtomicLongArray(STAGES);
    private static final java.util.concurrent.atomic.AtomicLongArray COUNT = new java.util.concurrent.atomic.AtomicLongArray(STAGES);
    private static int next;
    public static synchronized int stage(String name) {
        for (int i = 0; i < next; i++) if (NAMES[i].equals(name)) return i;
        if (next == STAGES) return STAGES - 1;
        NAMES[next] = name; return next++;
    }
    public static void add(int stage, long nanos) { NANOS.addAndGet(stage, nanos); COUNT.incrementAndGet(stage); }
    public static synchronized String report() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < next; i++) { long c = COUNT.get(i); b.append(NAMES[i]).append(": ").append(c == 0 ? 0 : NANOS.get(i) / c / 1000).append(" µs x ").append(c).append('\n'); }
        return b.toString();
    }
    public static synchronized void reset() { for (int i = 0; i < STAGES; i++) { NANOS.set(i, 0); COUNT.set(i, 0); } }
}

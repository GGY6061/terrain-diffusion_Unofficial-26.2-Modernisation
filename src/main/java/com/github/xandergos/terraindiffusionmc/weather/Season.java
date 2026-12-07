package com.github.xandergos.terraindiffusionmc.weather;

/** Calendar and season clock shared by server, client, HUD and harness. Pure Java. Day 0 = 1 January of Year 1; the date
 *  changes at clock multiples of 24000 (06:00 on the vanilla clock), exactly as CalendarHud. clock = getOverworldClockTime().
 *  January is winter everywhere. */
public final class Season {
    private Season() {}
    public static final int DAYS_PER_YEAR = 365;
    public static final long TICKS_PER_DAY = 24000L;
    public static final double SECONDS_PER_DAY = 1200.0;
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    private static final int[] LENGTHS = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    private static final int[] START = new int[13];
    static { for (int m = 0; m < 12; m++) START[m + 1] = START[m] + LENGTHS[m]; }

    public static long dayIndex(long clock) { return Math.floorDiv(clock, TICKS_PER_DAY); }
    public static int dayOfYearOfDay(long day) { return (int) Math.floorMod(day, (long) DAYS_PER_YEAR); }
    public static int dayOfYear(long clock) { return dayOfYearOfDay(dayIndex(clock)); }            // 0 = 1 Jan
    public static long year(long clock) { return Math.floorDiv(dayIndex(clock), (long) DAYS_PER_YEAR) + 1; }
    public static int monthOfDoy(int doy) { int m = 0; while (doy >= START[m + 1]) m++; return m; }  // 0..11
    public static int month(long clock) { return monthOfDoy(dayOfYear(clock)); }
    public static int dayOfMonth(long clock) { int d = dayOfYear(clock); return d - START[monthOfDoy(d)] + 1; }
    public static int monthLength(int month) { return LENGTHS[month]; }
    public static int monthStartDoy(int month) { return START[month]; }
    public static double dayFraction(long clock) { return Math.floorMod(clock, TICKS_PER_DAY) / (double) TICKS_PER_DAY; }
    public static double doyContinuous(long clock) { return dayOfYear(clock) + dayFraction(clock); } // 0..365
    public static double yearPhase(long clock) { return doyContinuous(clock) / DAYS_PER_YEAR; }       // Air.yearPhase
    /** Clock hour 0..24: tick 0 = 06:00, 6000 = noon, 18000 = midnight. */
    public static double hourOfDay(long clock) { return (Math.floorMod(clock, TICKS_PER_DAY) / 1000.0 + 6.0) % 24.0; }
    public static double declinationDeg(double doy) { return 23.44 * Math.sin(2 * Math.PI * (doy - 80.0) / DAYS_PER_YEAR); }
    /** −1 on the coldest day, +1 half a year later. */
    public static double annualShape(double doy, double coldestDoy) {
        return -Math.cos(2 * Math.PI * (doy - coldestDoy) / DAYS_PER_YEAR);
    }
    /** "14 Mar, Year 1" — CalendarHud.format at a1e76fc, verbatim. */
    public static String format(long day) {
        long year = Math.floorDiv(day, DAYS_PER_YEAR) + 1;
        int d = (int) Math.floorMod(day, DAYS_PER_YEAR);
        int m = 0;
        while (d >= LENGTHS[m]) d -= LENGTHS[m++];
        return (d + 1) + " " + MONTHS[m] + ", Year " + year;
    }
}

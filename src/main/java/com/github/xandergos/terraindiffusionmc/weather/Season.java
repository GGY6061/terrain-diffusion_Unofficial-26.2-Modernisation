package com.github.xandergos.terraindiffusionmc.weather;

/** Calendar and season clock shared by server, client, HUD and harness. Pure Java. Day 0 = 1 January of Year 1; the date
 *  changes at clock multiples of 24000 (06:00 on the vanilla clock), exactly as CalendarHud. clock = getOverworldClockTime().
 *  January is winter everywhere.
 *
 *  <p>The world's calendar offset ({@link #offsetDays()}, days added to the clock's day count) is how a world starts in
 *  another month or has its month changed by command without moving the vanilla clock (which local difficulty and other
 *  game systems read). The server sets it from the world settings and sends it to the clients; every date and season
 *  function here goes through {@link #dayIndex}, so all of them follow it. 0 (the default) is the plain clock. */
public final class Season {
    private Season() {}
    public static final int DAYS_PER_YEAR = 365;
    public static final long TICKS_PER_DAY = 24000L;
    public static final double SECONDS_PER_DAY = 1200.0;
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
    private static final String[] MONTH_NAMES = {"january", "february", "march", "april", "may", "june", "july",
            "august", "september", "october", "november", "december"};
    private static final int[] LENGTHS = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    private static final int[] START = new int[13];
    static { for (int m = 0; m < 12; m++) START[m + 1] = START[m] + LENGTHS[m]; }

    /** Days added to the clock's day count by the current world's calendar (see the class comment). */
    private static volatile long offsetDays;

    public static long offsetDays() { return offsetDays; }
    public static void setOffsetDays(long days) { offsetDays = days; }

    /** The calendar day of the clock (0 = 1 Jan, Year 1), with the world's offset. */
    public static long dayIndex(long clock) { return Math.floorDiv(clock, TICKS_PER_DAY) + offsetDays; }
    public static int dayOfYearOfDay(long day) { return (int) Math.floorMod(day, (long) DAYS_PER_YEAR); }
    public static int dayOfYear(long clock) { return dayOfYearOfDay(dayIndex(clock)); }            // 0 = 1 Jan
    public static long year(long clock) { return Math.floorDiv(dayIndex(clock), (long) DAYS_PER_YEAR) + 1; }
    public static int monthOfDoy(int doy) { int m = 0; while (doy >= START[m + 1]) m++; return m; }  // 0..11
    public static int month(long clock) { return monthOfDoy(dayOfYear(clock)); }
    public static int dayOfMonth(long clock) { int d = dayOfYear(clock); return d - START[monthOfDoy(d)] + 1; }
    public static int monthLength(int month) { return LENGTHS[month]; }
    public static int monthStartDoy(int month) { return START[month]; }
    /** Lower-case English name of month 0..11 ("january"), as the commands take it. */
    public static String monthName(int month) { return MONTH_NAMES[month]; }
    /** Month 0..11 for "march", "mar" or "3" (any case); -1 for anything else. */
    public static int parseMonth(String s) {
        String t = s.trim().toLowerCase(java.util.Locale.ROOT);
        try {
            int n = Integer.parseInt(t);
            return n >= 1 && n <= 12 ? n - 1 : -1;
        } catch (NumberFormatException ignored) {
        }
        for (int m = 0; m < 12; m++) {
            if (MONTH_NAMES[m].equals(t) || (t.length() >= 3 && MONTH_NAMES[m].startsWith(t))) return m;
        }
        return -1;
    }
    /**
     * The offset that makes the date of {@code clock} day {@code targetDoy} (0 = 1 Jan) of the year it is in now under
     * {@code currentOffset}; the clock, and so the time of day, stay as they are.
     */
    public static long offsetForDate(long clock, long currentOffset, int targetDoy) {
        long day = Math.floorDiv(clock, TICKS_PER_DAY) + currentOffset;
        long target = Math.floorDiv(day, (long) DAYS_PER_YEAR) * DAYS_PER_YEAR + targetDoy;
        return currentOffset + (target - day);
    }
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
    /** "14 Mar, Year 1" for calendar day {@code day} (from {@link #dayIndex}), as CalendarHud shows it. */
    public static String format(long day) {
        long year = Math.floorDiv(day, DAYS_PER_YEAR) + 1;
        int d = (int) Math.floorMod(day, DAYS_PER_YEAR);
        int m = 0;
        while (d >= LENGTHS[m]) d -= LENGTHS[m++];
        return (d + 1) + " " + MONTHS[m] + ", Year " + year;
    }
}

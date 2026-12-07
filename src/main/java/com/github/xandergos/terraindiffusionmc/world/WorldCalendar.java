package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.weather.CalendarPayload;
import com.github.xandergos.terraindiffusionmc.weather.Season;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * The world's calendar: which month it starts in and the {@code /td-date} command that changes the date.
 *
 * <p>The date is never moved by moving the vanilla clock (local difficulty and other game systems count its days);
 * instead the world keeps a calendar offset in days ({@code calendar_offset_days} in {@link WorldScaleSettingsState}),
 * applied through {@link Season#setOffsetDays} and sent to the clients ({@link CalendarPayload}). Worlds saved before
 * the option existed have offset 0: 1 January on the clock's first day, as before.
 *
 * <p>The start month is chosen on the world-creation screen and handed over like {@link ContinentSize}: a world that
 * already has chunks never takes it.
 */
public final class WorldCalendar {
    private WorldCalendar() {}

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("terrain-diffusion-mc");
    private static final SimpleCommandExceptionType BAD_MONTH = new SimpleCommandExceptionType(
            Component.literal("Unknown month: use january..december, jan..dec or 1..12"));

    // ---- world-creation handoff (client and integrated server share the JVM) ----

    /** Month 0..11 chosen on the creation screen; null when none was chosen. */
    private static final AtomicReference<Integer> PENDING_START_MONTH = new AtomicReference<>();

    public static void setPendingStartMonth(int month) {
        PENDING_START_MONTH.set(month);
    }

    /** The start month chosen on the creation screen, or January (0) when none was made. */
    public static int pendingStartMonthOrDefault() {
        Integer p = PENDING_START_MONTH.get();
        return p != null ? p : 0;
    }

    /** Forgets the pending choice (a fresh world-creation screen starts from January). */
    public static void clearPending() {
        PENDING_START_MONTH.set(null);
    }

    /** Returns and clears the pending choice; null when nothing was chosen. */
    public static Integer consumePending() {
        return PENDING_START_MONTH.getAndSet(null);
    }

    /** The offset that puts 1st of {@code month} (0..11) on the clock's first day. */
    public static long offsetForStartMonth(int month) {
        return Season.monthStartDoy(month);
    }

    // ---- the current world's calendar ----

    /** Sets the calendar offset of the current world (server and, in single player, the client: one JVM). */
    public static void apply(long offsetDays) {
        Season.setOffsetDays(offsetDays);
    }

    /** Sends the current calendar offset to one player, if their client has the mod. */
    public static void sendTo(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, CalendarPayload.TYPE)) {
            ServerPlayNetworking.send(player, new CalendarPayload(Season.offsetDays()));
        }
    }

    /** Sends the current calendar offset to every player. */
    public static void sendToAll(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendTo(p);
    }

    /**
     * Moves the calendar so that today becomes day {@code dayOfMonth} of {@code month} in the current year; the clock
     * and the time of day stay as they are. Saved with the world and sent to all players.
     *
     * <p>Always the current year, so an earlier month moves the date back. The offset can then be negative (the clock's
     * first day falls before 1 January of Year 1); only a later vanilla {@code /time set} back past that point shows
     * it, as Year 0 or earlier. Accepted: moving the date into the next year instead would make the command behave
     * differently by world, and the seasons do not mind.
     *
     * @return how many days the calendar moved (negative: back)
     */
    public static long setDate(MinecraftServer server, int month, int dayOfMonth) {
        ServerLevel overworld = server.overworld();
        WorldScaleSettingsState state = overworld.getDataStorage().computeIfAbsent(WorldScaleSettingsState.TYPE);
        long clock = overworld.getOverworldClockTime();
        long before = state.getCalendarOffsetDays();
        long offset = Season.offsetForDate(clock, before, Season.monthStartDoy(month) + dayOfMonth - 1);
        state.setCalendarOffsetDays(offset);
        apply(offset);
        sendToAll(server);
        LOGGER.info("Terrain Diffusion: calendar set to {} (offset {} days)", Season.format(Season.dayIndex(clock)), offset);
        return offset - before;
    }

    // ---- /td-date ----

    private static final SuggestionProvider<CommandSourceStack> MONTHS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(IntStream.range(0, 12).mapToObj(Season::monthName), builder);

    /**
     * {@code /td-date}: today's date. {@code /td-date month <month>}: today becomes the 1st of that month.
     * {@code /td-date set <day> <month>}: today becomes that date. Both keep the year (so an earlier month moves the date
     * back) and the time of day (level 2).
     */
    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("td-date")
                .executes(WorldCalendar::showDate)
                .then(literal("month")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(argument("month", StringArgumentType.word()).suggests(MONTHS)
                                .executes(ctx -> setDate(ctx, 1))))
                .then(literal("set")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(argument("day", IntegerArgumentType.integer(1, 31))
                                .then(argument("month", StringArgumentType.word()).suggests(MONTHS)
                                        .executes(ctx -> setDate(ctx, IntegerArgumentType.getInteger(ctx, "day")))))));
    }

    private static String today(CommandSourceStack src) {
        return Season.format(Season.dayIndex(src.getServer().overworld().getOverworldClockTime()));
    }

    private static int showDate(CommandContext<CommandSourceStack> ctx) {
        String date = today(ctx.getSource());
        ctx.getSource().sendSuccess(() -> Component.literal("Today is " + date), false);
        return 1;
    }

    private static int setDate(CommandContext<CommandSourceStack> ctx, int day) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        int month = Season.parseMonth(StringArgumentType.getString(ctx, "month"));
        if (month < 0) throw BAD_MONTH.create();
        if (day > Season.monthLength(month)) {
            src.sendFailure(Component.literal(Season.monthName(month).substring(0, 1).toUpperCase(java.util.Locale.ROOT)
                    + Season.monthName(month).substring(1) + " has " + Season.monthLength(month) + " days"));
            return 0;
        }
        long moved = setDate(src.getServer(), month, day);
        String date = today(src);
        String how = moved == 0 ? "unchanged"
                : moved > 0 ? "moved forward " + moved + (moved == 1 ? " day" : " days")
                : "moved back " + (-moved) + (moved == -1 ? " day" : " days");
        src.sendSuccess(() -> Component.literal("The date is now " + date + " (" + how
                + "; the time of day and the world clock are unchanged)"), true);
        return 1;
    }
}

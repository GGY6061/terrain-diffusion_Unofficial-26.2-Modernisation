package com.github.xandergos.terraindiffusionmc.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * A small calendar in a top corner: the day, the month and the year of the world, counted from
 * 1 January of year 1 when the world began (a day is a game day, sleeping through the night
 * included; a year has 365 of them). Shown unless switched off in the settings or the HUD is
 * hidden (F1); below the weather display when that is in the same corner.
 *
 * <pre>  14 Mar, Year 1  </pre>
 */
public final class CalendarHud implements HudElement {
    private static final int PAD = 2, WHITE = 0xFFFFFFFF;
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep",
            "Oct", "Nov", "Dec"};
    private static final int[] LENGTHS = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
    static final int DAYS_PER_YEAR = 365;

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!ClientSettings.calendar() || level == null || mc.player == null || mc.gui.hud.isHidden()) return;
        String text = format(Math.floorDiv(level.getOverworldClockTime(), 24000L));

        Font font = mc.font;
        int w = PAD + font.width(text) + PAD, h = PAD + 9 + PAD - 1;
        float scale = ClientSettings.hudScale() / 100f;
        float sw = w * scale;
        boolean right = ClientSettings.calendarPosition() == ClientSettings.CalendarPosition.TOP_RIGHT;
        float x = right ? g.guiWidth() - sw - 2 : 2;
        float y = 2 + (right ? WeatherHud.topRightBottom : WeatherHud.topLeftBottom);

        g.pose().pushMatrix();
        g.pose().translate(Math.round(x), Math.round(y));
        if (scale != 1f) g.pose().scale(scale, scale);
        int alpha = Math.round(ClientSettings.hudBackground() * 2.55f);
        if (alpha > 0) g.fill(0, 0, w, h, alpha << 24);
        g.text(font, text, PAD, PAD, WHITE, true);
        g.pose().popMatrix();
    }

    /** "14 Mar, Year 1" for the day of the world (0: 1 January of year 1). */
    static String format(long day) {
        long year = Math.floorDiv(day, DAYS_PER_YEAR) + 1;
        int d = (int) Math.floorMod(day, DAYS_PER_YEAR);
        int m = 0;
        while (d >= LENGTHS[m]) d -= LENGTHS[m++];
        return (d + 1) + " " + MONTHS[m] + ", Year " + year;
    }
}

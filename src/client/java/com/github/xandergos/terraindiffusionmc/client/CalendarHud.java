package com.github.xandergos.terraindiffusionmc.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import com.github.xandergos.terraindiffusionmc.weather.Season;

/**
 * A small calendar in a top corner: the day, the month and the year of the world, counted from
 * the 1st of the world's start month in year 1 when the world began (a day is a game day, sleeping
 * through the night included; a year has 365 of them). The server's calendar offset (start month,
 * {@code /td-date}) comes in through {@link Season}. Shown unless switched off in the settings or the HUD is
 * hidden (F1); below the weather display when that is in the same corner.
 *
 * <pre>  14 Mar, Year 1  </pre>
 */
public final class CalendarHud implements HudElement {
    private static final int PAD = 2, WHITE = 0xFFFFFFFF;

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!ClientSettings.calendar() || level == null || mc.player == null || mc.gui.hud.isHidden()) return;
        String text = Season.format(Season.dayIndex(level.getOverworldClockTime()));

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
}

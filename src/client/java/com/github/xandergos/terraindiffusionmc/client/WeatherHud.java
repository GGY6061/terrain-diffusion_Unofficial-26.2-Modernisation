package com.github.xandergos.terraindiffusionmc.client;

import com.github.xandergos.terraindiffusionmc.weather.ClientWeather;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;

import java.util.Locale;

/**
 * The weather display, left of the hotbar unless placed elsewhere in the settings: a thermometer with the air temperature, the wind (an
 * arrow, where it comes from, its speed and the strongest recent gust) and the humidity, where
 * the player stands. Shown while the server reports regional weather (a Terrain Diffusion
 * overworld), unless switched off in the settings or the HUD is hidden (F1). Its place, size,
 * backdrop and parts (thermometer, humidity, gusts) are set in the settings.
 *
 * <pre>
 *   |   21.4°C   ◆ 64%
 *   |   ➚ SW 14 km/h
 *   O   gusts 22 km/h
 * </pre>
 */
public final class WeatherHud implements HudElement {
    private static final int PAD = 2, ROW = 10, THERMO_W = 5, THERMO_GAP = 4;
    private static final int WHITE = 0xFFFFFFFF, GREY = 0xFFB0B0B0, DARK = 0xFF202020;
    private static final int WATER = 0xFF5AB4FF;
    /** Room kept free left of the hotbar for the off-hand slot or the attack indicator. */
    private static final int HOTBAR_HALF = 91, BESIDE_HOTBAR = 29;
    private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    /**
     * Bottom of the display (GUI pixels) when it was last drawn in the top-left or top-right
     * corner, else 0: the calendar goes below it.
     */
    static int topLeftBottom, topRightBottom;

    /** The speed shown changes twice a second, not every frame. */
    private long shownAt;
    private float shownSpeed, shownGust;

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        topLeftBottom = 0;
        topRightBottom = 0;
        if (!ClientSettings.weatherDisplay() || player == null || mc.gui.hud.isHidden() || !ClientWeather.active()) {
            return;
        }
        float partial = delta.getGameTimeDeltaPartialTick(false);
        Font font = mc.font;

        float u = ClientWeather.gustU(partial), v = ClientWeather.gustV(partial);
        long now = System.currentTimeMillis();
        if (now - shownAt > 500) {
            shownAt = now;
            shownSpeed = (float) Math.hypot(u, v);
            shownGust = ClientWeather.peakGust();
        }
        ClientSettings.WindUnit unit = ClientSettings.windUnit();
        float tempC = ClientWeather.temperature();
        String temp = String.format(Locale.ROOT, "%.1f%s",
                ClientSettings.temperatureUnit().convert(tempC), ClientSettings.temperatureUnit().label);
        String humidity = Math.round(ClientWeather.humidity() * 100) + "%";
        boolean calm = ClientWeather.meanWindSpeed() < 0.3f && shownSpeed < 0.5f;
        String wind = calm ? "Calm" : compassFrom(u, v) + " " + unit.format(shownSpeed);
        String gusts = calm ? "" : "gusts " + unit.format(Math.max(shownGust, shownSpeed));

        boolean thermo = ClientSettings.hudThermometer(), showHumidity = ClientSettings.hudHumidity();
        boolean showGusts = ClientSettings.hudGusts() && !gusts.isEmpty();
        int firstRow = font.width(temp) + (showHumidity ? 6 + 7 + font.width(humidity) : 0);
        int textW = Math.max(firstRow, Math.max(11 + font.width(wind), showGusts ? font.width(gusts) : 0));
        int rows = showGusts ? 3 : 2;
        int w = PAD + (thermo ? THERMO_W + THERMO_GAP : 0) + textW + PAD;
        int h = PAD + Math.max(rows * ROW, thermo ? 28 : 0);

        // where it goes, in GUI pixels, for its size at the chosen scale
        float scale = ClientSettings.hudScale() / 100f;
        float sw = w * scale, sh = h * scale;
        int gw = g.guiWidth(), gh = g.guiHeight();
        int center = gw / 2;
        float left = center - HOTBAR_HALF - BESIDE_HOTBAR - 3 - sw, right = center + HOTBAR_HALF + BESIDE_HOTBAR + 3;
        float x, y;
        switch (ClientSettings.hudPosition()) {
            case TOP_LEFT -> { x = 2; y = 2; }
            case TOP_RIGHT -> { x = gw - sw - 2; y = 2; }
            case BOTTOM_LEFT -> { x = 2; y = gh - sh - 2; }
            case BOTTOM_RIGHT -> { x = gw - sw - 2; y = gh - sh - 2; }
            default -> {
                boolean preferLeft = ClientSettings.hudPosition() == ClientSettings.HudPosition.LEFT_OF_HOTBAR;
                boolean leftFits = left >= 2, rightFits = right + sw <= gw - 2;
                y = gh - sh - 1;
                if (preferLeft ? leftFits : !rightFits && leftFits) {
                    x = left;
                } else if (rightFits) {
                    x = right;
                } else {                                  // a very narrow window: the top-left corner
                    x = 2;
                    y = 2;
                }
            }
        }

        if (y < 3) {
            if (x < gw / 2f) topLeftBottom = Math.round(y + sh); else topRightBottom = Math.round(y + sh);
        }
        g.pose().pushMatrix();
        g.pose().translate(Math.round(x), Math.round(y));
        if (scale != 1f) g.pose().scale(scale, scale);
        int alpha = Math.round(ClientSettings.hudBackground() * 2.55f);
        if (alpha > 0) g.fill(0, 0, w, h, alpha << 24);
        if (thermo) thermometer(g, PAD, PAD + 1, tempC);
        int tx = PAD + (thermo ? THERMO_W + THERMO_GAP : 0);
        int row1 = PAD + 1, row2 = row1 + ROW, row3 = row2 + ROW;

        g.text(font, temp, tx, row1, WHITE, true);
        if (showHumidity) {
            int hx = tx + font.width(temp) + 6;
            droplet(g, hx, row1);
            g.text(font, humidity, hx + 7, row1, WHITE, true);
        }

        if (calm) {
            ring(g, tx + 4, row2 + 4);
        } else {
            arrow(g, tx + 4, row2 + 4, u, v, player.getViewYRot(partial));
        }
        g.text(font, wind, tx + 11, row2, WHITE, true);
        if (showGusts) g.text(font, gusts, tx, row3, GREY, true);
        g.pose().popMatrix();
    }

    /** Compass point the wind (x east, z south) blows from. */
    private static String compassFrom(float u, float v) {
        double bearing = Math.toDegrees(Math.atan2(-u, v));   // of the source, clockwise from north (-z)
        return COMPASS[Math.floorMod((int) Math.round(bearing / 45.0), 8)];
    }

    /**
     * An arrow the way the wind blows: up is the way the player looks (wind at the back), or
     * north, as set.
     */
    private static void arrow(GuiGraphicsExtractor g, int cx, int cy, float u, float v, float yaw) {
        double sx, sy;   // screen direction, y down
        if (ClientSettings.arrowMode() == ClientSettings.ArrowMode.NORTH) {
            sx = u;
            sy = v;
        } else {
            double r = Math.toRadians(yaw);
            double fx = -Math.sin(r), fz = Math.cos(r);   // facing
            double rx = -fz, rz = fx;                       // the player's right hand
            sx = u * rx + v * rz;
            sy = -(u * fx + v * fz);
        }
        double len = Math.hypot(sx, sy);
        if (len < 1e-6) return;
        double dx = sx / len, dy = sy / len;
        // drawn pixel by pixel along the direction, so it stays crisp at any angle: a shaft and two barbs
        for (int pass = 0; pass < 2; pass++) {   // shadow, then the arrow
            int color = pass == 0 ? 0xFF3A3A3A : WHITE;
            int o = pass == 0 ? 1 : 0;
            line(g, cx + o - dx * 4, cy + o - dy * 4, cx + o + dx * 4, cy + o + dy * 4, color);
            for (int side = -1; side <= 1; side += 2) {
                double a = Math.toRadians(150) * side;
                double bx = dx * Math.cos(a) - dy * Math.sin(a), by = dx * Math.sin(a) + dy * Math.cos(a);
                line(g, cx + o + dx * 4, cy + o + dy * 4, cx + o + dx * 4 + bx * 3.2, cy + o + dy * 4 + by * 3.2, color);
            }
        }
    }

    /** A one-pixel line between two points, as filled pixels. */
    private static void line(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, int color) {
        int steps = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) * 2) + 1;
        int lx = Integer.MIN_VALUE, ly = Integer.MIN_VALUE;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            int x = (int) Math.round(x0 + (x1 - x0) * t), y = (int) Math.round(y0 + (y1 - y0) * t);
            if (x == lx && y == ly) continue;
            g.fill(x, y, x + 1, y + 1, color);
            lx = x;
            ly = y;
        }
    }

    /** A small open circle for still air. */
    private static void ring(GuiGraphicsExtractor g, int cx, int cy) {
        g.fill(cx - 1, cy - 3, cx + 2, cy - 2, WHITE);
        g.fill(cx - 1, cy + 3, cx + 2, cy + 4, WHITE);
        g.fill(cx - 3, cy - 1, cx - 2, cy + 2, WHITE);
        g.fill(cx + 3, cy - 1, cx + 4, cy + 2, WHITE);
        g.fill(cx - 2, cy - 2, cx - 1, cy - 1, WHITE);
        g.fill(cx + 2, cy - 2, cx + 3, cy - 1, WHITE);
        g.fill(cx - 2, cy + 2, cx - 1, cy + 3, WHITE);
        g.fill(cx + 2, cy + 2, cx + 3, cy + 3, WHITE);
    }

    private static void droplet(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x + 2, y, x + 3, y + 2, WATER);
        g.fill(x + 1, y + 2, x + 4, y + 3, WATER);
        g.fill(x, y + 3, x + 5, y + 6, WATER);
        g.fill(x + 1, y + 6, x + 4, y + 7, WATER);
        g.fill(x + 1, y + 3, x + 2, y + 5, 0xFFB8E0FF);   // a glint
    }

    /** A thermometer 5 wide and 27 high, filled to the temperature (-30 to 45 degC). */
    private static void thermometer(GuiGraphicsExtractor g, int x, int y, float tempC) {
        int color = temperatureColor(tempC);
        g.fill(x + 1, y, x + 4, y + 23, DARK);          // tube
        g.fill(x + 2, y + 1, x + 3, y + 22, 0xFFE8E8E8);  // glass
        g.fill(x, y + 21, x + 5, y + 27, DARK);           // bulb
        g.fill(x + 1, y + 22, x + 4, y + 26, color);
        float level = Math.max(0f, Math.min(1f, (tempC + 30f) / 75f));
        int top = y + 1 + Math.round((1f - level) * 21f);
        g.fill(x + 2, top, x + 3, y + 23, color);
        for (int i = 0; i <= 3; i++) g.fill(x + 4, y + 2 + i * 6, x + 5, y + 3 + i * 6, 0xFF808080);   // marks
    }

    /** Violet in deep cold, blue to 0, green, yellow, orange, red in great heat. */
    static int temperatureColor(float t) {
        float[][] stops = {{-25, 0x80, 0x60, 0xFF}, {-10, 0x50, 0x90, 0xFF}, {0, 0x80, 0xD0, 0xFF},
                {10, 0x60, 0xD0, 0x60}, {20, 0xF0, 0xD0, 0x40}, {30, 0xF0, 0x80, 0x30}, {40, 0xE0, 0x30, 0x30}};
        if (t <= stops[0][0]) return argb(stops[0]);
        for (int i = 1; i < stops.length; i++) {
            if (t <= stops[i][0]) {
                float f = (t - stops[i - 1][0]) / (stops[i][0] - stops[i - 1][0]);
                float[] c = new float[4];
                for (int k = 1; k < 4; k++) c[k] = stops[i - 1][k] + (stops[i][k] - stops[i - 1][k]) * f;
                return argb(c);
            }
        }
        return argb(stops[stops.length - 1]);
    }

    private static int argb(float[] c) {
        return 0xFF000000 | ((int) c[1] << 16) | ((int) c[2] << 8) | (int) c[3];
    }
}

package com.github.xandergos.terraindiffusionmc.client.compat.journeymap;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import com.github.xandergos.terraindiffusionmc.client.ClientSettings;
import com.github.xandergos.terraindiffusionmc.client.ClientSettings.MapFill;
import com.github.xandergos.terraindiffusionmc.client.map.WeatherMapLayers;
import com.mojang.blaze3d.platform.NativeImage;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.display.ImageOverlay;
import journeymap.api.v2.client.event.DisplayUpdateEvent;
import journeymap.api.v2.client.event.FullscreenDisplayEvent;
import journeymap.api.v2.client.event.FullscreenRenderEvent;
import journeymap.api.v2.client.fullscreen.CustomToolBarBuilder;
import journeymap.api.v2.client.fullscreen.IThemeButton;
import journeymap.api.v2.client.fullscreen.IThemeToolBar;
import journeymap.api.v2.client.model.MapImage;
import journeymap.api.v2.client.util.UIState;
import journeymap.api.v2.common.Context;
import journeymap.api.v2.common.JourneyMapPlugin;
import journeymap.api.v2.common.event.ClientEventRegistry;
import journeymap.api.v2.common.event.FullscreenEventRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * JourneyMap: the regional weather as layers on the full-screen map. Three buttons on the left
 * switch on the temperature or the rain and snow (a colour fill laid over the map) and the wind
 * (arrows); a panel in the corner gives the legend and the weather under the mouse.
 *
 * <p>Only JourneyMap loads this class (the {@code journeymap} entrypoint), so nothing here runs
 * without it. The layers are drawn by {@link WeatherMapLayers} into an image over what the map
 * shows (and a margin around it), redrawn when the view moves or new weather arrives.
 */
@JourneyMapPlugin(apiVersion = "2.0.0")
public class JourneyMapWeatherPlugin implements IClientPlugin {
    private static final Logger LOG = LoggerFactory.getLogger("terrain-diffusion");
    private static final String MOD_ID = TerrainDiffusionMc.MOD_ID;
    /** Longest side of the layer image (pixels), and its finest detail (pixels per block). */
    private static final int MAX_PIXELS = 1024;
    private static final double MAX_PER_BLOCK = 4;
    /** How far the image reaches past the view on each side (share of the view), so a drag shows no edge. */
    private static final double MARGIN = 0.3;
    /** Wind arrows across the width of the view. */
    private static final int ARROWS_ACROSS = 14;
    /** Left edge of the buttons: just right of JourneyMap's own column of zoom buttons. */
    private static final int TOOLBAR_X = 48;
    /** New weather redraws the layers at most this often (ms). */
    private static final long WEATHER_REDRAW_MS = 8000;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "terrain-diffusion-map-weather");
        t.setDaemon(true);
        return t;
    });

    private IClientAPI api;
    /** What the full-screen map shows, while it is open. */
    private UIState view;
    private ImageOverlay overlay;
    private NativeImage image;
    private boolean building, again;
    private long lastWeatherRedraw;
    private BlockPos mouse;
    private IThemeButton temperatureButton, precipitationButton, windButton;

    @Override
    public String getModId() {
        return MOD_ID;
    }

    @Override
    public void initialize(IClientAPI api) {
        this.api = api;
        FullscreenEventRegistry.CUSTOM_TOOLBAR_UPDATE_EVENT.subscribe(MOD_ID, this::toolbar);
        FullscreenEventRegistry.FULLSCREEN_RENDER_EVENT.subscribe(MOD_ID, this::render);
        FullscreenEventRegistry.FULLSCREEN_MAP_MOVE_EVENT.subscribe(MOD_ID, e -> mouse = e.getLocation());
        ClientEventRegistry.DISPLAY_UPDATE_EVENT.subscribe(MOD_ID, this::display);
        WeatherMapLayers.setAvailable(this::weatherArrived);
        LOG.info("JourneyMap found: weather layers on the full-screen map");
    }

    // --- buttons --------------------------------------------------------------------------------

    private void toolbar(FullscreenDisplayEvent.CustomToolbarEvent event) {
        CustomToolBarBuilder b = event.getCustomToolBarBuilder();
        temperatureButton = b.getThemeToggleButton("Temperature", icon("temperature"), button -> setFill(MapFill.TEMPERATURE));
        precipitationButton = b.getThemeToggleButton("Rain and snow", icon("precipitation"), button -> setFill(MapFill.PRECIPITATION));
        windButton = b.getThemeToggleButton("Wind", icon("wind"), button -> {
            ClientSettings.setMapWind(!ClientSettings.mapWind());
            changed();
        });
        temperatureButton.setTooltip("Weather: temperature", "Colours the map by the air temperature");
        precipitationButton.setTooltip("Weather: rain and snow", "Where it rains or snows now, and how hard");
        windButton.setTooltip("Weather: wind", "Arrows showing where the wind blows, longer and redder in stronger wind");
        syncButtons();

        IThemeToolBar bar = b.getNewToolbar(temperatureButton, precipitationButton, windButton);
        // on the left: a second column beside JourneyMap's zoom buttons, centred like them (the
        // corners hold JourneyMap's logo and theme label)
        Screen screen = event.getFullscreen().getScreen();
        bar.setLayoutCenteredVertical(TOOLBAR_X, screen.height / 2, 2, true);
    }

    private static Identifier icon(String name) {
        return Identifier.fromNamespaceAndPath(MOD_ID, "textures/gui/journeymap/" + name + ".png");
    }

    private void setFill(MapFill fill) {
        ClientSettings.setMapFill(ClientSettings.mapFill() == fill ? MapFill.NONE : fill);
        changed();
    }

    private void changed() {
        syncButtons();
        rebuild();
    }

    private void syncButtons() {
        MapFill fill = ClientSettings.mapFill();
        if (temperatureButton != null) temperatureButton.setToggled(fill == MapFill.TEMPERATURE);
        if (precipitationButton != null) precipitationButton.setToggled(fill == MapFill.PRECIPITATION);
        if (windButton != null) windButton.setToggled(ClientSettings.mapWind());
    }

    private static boolean layersOn() {
        return ClientSettings.mapFill() != MapFill.NONE || ClientSettings.mapWind();
    }

    // --- the overlay ----------------------------------------------------------------------------

    private void display(DisplayUpdateEvent event) {
        UIState s = event.uiState;
        if (s == null || s.ui != Context.UI.Fullscreen) return;
        if (!s.active) {
            view = null;
            removeOverlay();
            return;
        }
        view = s;
        rebuild();
    }

    private void weatherArrived() {
        long now = System.currentTimeMillis();
        if (view == null || (overlay != null && now - lastWeatherRedraw < WEATHER_REDRAW_MS)) return;
        lastWeatherRedraw = now;
        rebuild();
    }

    /** Draws the layers anew for the current view, off the client thread; one drawing at a time. */
    private void rebuild() {
        Minecraft mc = Minecraft.getInstance();
        UIState v = view;
        if (api == null || mc.level == null || v == null || !layersOn() || !Level.OVERWORLD.equals(v.dimension)
                || !WeatherMapLayers.hasGrid()) {
            removeOverlay();
            return;
        }
        if (building) {
            again = true;
            return;
        }
        double t = mc.level.getGameTime();
        double[] grid = WeatherMapLayers.bounds(t);
        AABB b = v.blockBounds;
        if (grid == null || b == null) return;
        double w = b.maxX - b.minX, h = b.maxZ - b.minZ;
        if (w <= 0 || h <= 0) return;
        double minX = Math.max(b.minX - w * MARGIN, grid[0]), maxX = Math.min(b.maxX + w * MARGIN, grid[0] + grid[2]);
        double minZ = Math.max(b.minZ - h * MARGIN, grid[1]), maxZ = Math.min(b.maxZ + h * MARGIN, grid[1] + grid[2]);
        if (maxX - minX < 1 || maxZ - minZ < 1) {
            removeOverlay();
            return;
        }
        double perBlock = Math.min(MAX_PER_BLOCK, MAX_PIXELS / Math.max(maxX - minX, maxZ - minZ));
        int pw = Math.max(1, (int) Math.round((maxX - minX) * perBlock));
        int ph = Math.max(1, (int) Math.round((maxZ - minZ) * perBlock));
        float spacing = (float) (w / ARROWS_ACROSS * perBlock);
        MapFill fill = ClientSettings.mapFill();
        boolean wind = ClientSettings.mapWind();
        float opacity = ClientSettings.mapOpacity() / 100f;
        double x0 = minX, z0 = minZ, x1 = maxX, z1 = maxZ;
        building = true;
        worker.execute(() -> {
            int[] px = null;
            try {
                px = WeatherMapLayers.image(fill, wind, x0, z0, x1, z1, pw, ph, t, opacity, spacing);
            } catch (Throwable e) {
                LOG.warn("Could not draw the weather layers for JourneyMap", e);
            }
            int[] pixels = px;
            mc.execute(() -> {
                building = false;
                if (pixels != null) show(pixels, pw, ph, x0, z0, x1, z1);
                if (again) {
                    again = false;
                    rebuild();
                }
            });
        });
    }

    private void show(int[] px, int w, int h, double minX, double minZ, double maxX, double maxZ) {
        if (view == null || !layersOn()) {
            removeOverlay();
            return;
        }
        NativeImage img = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) img.setPixel(x, y, px[y * w + x]);
        }
        MapImage mapImage = new MapImage(img).setBlur(true);
        ImageOverlay o = new ImageOverlay(MOD_ID,
                new BlockPos((int) Math.floor(minX), 0, (int) Math.floor(minZ)),
                new BlockPos((int) Math.ceil(maxX), 0, (int) Math.ceil(maxZ)), mapImage);
        o.setDimension(Level.OVERWORLD);
        o.setActiveUIs(Context.UI.Fullscreen);
        try {
            api.show(o);
        } catch (Throwable e) {
            LOG.warn("JourneyMap would not show the weather layers", e);
            img.close();
            return;
        }
        removeOverlay();
        overlay = o;
        image = img;
    }

    private void removeOverlay() {
        if (overlay != null && api != null) api.remove(overlay);
        overlay = null;
        if (image != null) image.close();
        image = null;
    }

    // --- legend and readout ---------------------------------------------------------------------

    private void render(FullscreenRenderEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // what the map shows, every frame: JourneyMap's display events do not come when the map
        // first opens, only when it moves
        UIState now = event.getFullscreen().getUiState();
        if (now != null && now.active && !now.equals(view)) {
            view = now;
            rebuild();
        }
        if (!layersOn() || !WeatherMapLayers.hasGrid()) return;
        GuiGraphicsExtractor g = event.getGraphics();
        Font font = mc.font;
        Screen screen = event.getFullscreen().getScreen();
        MapFill fill = ClientSettings.mapFill();

        BlockPos m = mouse;
        WeatherMapLayers.Sample here = m == null ? null : WeatherMapLayers.sample(m.getX() + 0.5, m.getZ() + 0.5, mc.level.getGameTime());
        String[] lines = here == null ? new String[0] : WeatherMapLayers.describe(here);

        int width = 132, pad = 4;
        int legend = fill == MapFill.NONE ? 0 : (fill == MapFill.PRECIPITATION ? 36 : 22);
        if (legend == 0 && lines.length == 0) return;
        int height = pad * 2 + legend + lines.length * 10;
        int x = screen.width - width - 6, y = screen.height - height - 30;
        g.nextStratum();   // above the map and its layers
        g.fill(x, y, x + width, y + height, 0xB0000000);
        int cy = y + pad;
        if (fill != MapFill.NONE) {
            g.text(font, fill == MapFill.TEMPERATURE ? "Temperature (" + ClientSettings.temperatureUnit().label + ")" : "Rain / snow", x + pad, cy, 0xFFFFFFFF, false);
            cy += 10;
            cy = bar(g, font, x + pad, cy, width - 2 * pad, fill, false);
            if (fill == MapFill.PRECIPITATION) cy = bar(g, font, x + pad, cy + 2, width - 2 * pad, fill, true);
        }
        for (String line : lines) {
            g.text(font, line, x + pad, cy, 0xFFFFFFFF, false);
            cy += 10;
        }
    }

    /** A colour bar with its labels; returns the y below it. */
    private static int bar(GuiGraphicsExtractor g, Font font, int x, int y, int w, MapFill fill, boolean snow) {
        int h = 5;
        for (int i = 0; i < w; i++) g.fill(x + i, y, x + i + 1, y + h, WeatherMapLayers.legendColor(fill, snow, i / (float) (w - 1)));
        if (fill == MapFill.TEMPERATURE) {
            String[] labels = WeatherMapLayers.legendLabels(fill);
            for (int k = 0; k < labels.length; k += 3) {
                int lx = x + Math.round(k / (float) (labels.length - 1) * (w - 1));
                int tw = font.width(labels[k]);
                g.text(font, labels[k], Math.max(x, Math.min(x + w - tw, lx - tw / 2)), y + h + 1, 0xFFDDDDDD, false);
            }
            return y + h + 11;
        }
        g.text(font, snow ? "snow" : "rain", x, y + h + 1, 0xFFDDDDDD, false);
        String right = snow ? "heavy" : "storm";
        g.text(font, right, x + w - font.width(right), y + h + 1, 0xFFDDDDDD, false);
        return y + h + 11;
    }
}

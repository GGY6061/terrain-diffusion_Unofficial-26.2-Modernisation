package com.github.xandergos.terraindiffusionmc.client.shader;

import com.github.xandergos.terraindiffusionmc.client.ClientSettings;
import com.github.xandergos.terraindiffusionmc.weather.ClientWeather;
import com.github.xandergos.terraindiffusionmc.weather.WeatherGridPayload;
import com.github.xandergos.terraindiffusionmc.weather.WeatherGridRequest;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import com.github.xandergos.terraindiffusionmc.client.map.WeatherMapLayers;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.FloatBuffer;

/**
 * Hands the regional weather to shader packs: the texture {@code uWeatherGridTex} and the
 * uniforms below, which Iris gives every program of the pack (gbuffers, shadow, Distant Horizons,
 * composite, final) once our mixins have added them. A pack that does not declare them is not
 * affected. All heights are block y; all positions are world block coordinates.
 *
 * <table>
 *   <caption>Uniforms</caption>
 *   <tr><td>sampler2D uWeatherGridTex</td><td>RGBA32F, see {@link ClientWeatherGrid}</td></tr>
 *   <tr><td>vec2 uWeatherGridOriginXZ</td><td>world x, z of the texture's north-west corner, moving with the weather</td></tr>
 *   <tr><td>float uWeatherGridWorldSize</td><td>blocks the texture spans; 0 while there is no weather (fade to the pack's own)</td></tr>
 *   <tr><td>float uWorldScaleMetersPerBlock</td><td>metres per block, horizontally and vertically (5 at scale 6)</td></tr>
 *   <tr><td>float uCloudBaseAltitudeY, uCloudTopAltitudeY</td><td>cloud base and tropopause (G = 0 and G = 1)</td></tr>
 *   <tr><td>float uSeaLevelY</td><td>sea level</td></tr>
 *   <tr><td>float uDhRenderDistanceBlocks</td><td>how far the world is drawn: Distant Horizons, else the view distance</td></tr>
 *   <tr><td>vec2 uWindVector</td><td>mean wind where the player is, m/s, x east, y = world z south</td></tr>
 *   <tr><td>float uWindGust</td><td>how far the gust now exceeds the mean wind, m/s</td></tr>
 *   <tr><td>vec3 uLightningFlashPos</td><td>where the last flash lit the cloud</td></tr>
 *   <tr><td>float uLightningFlashIntensity</td><td>its brightness now, 0..1</td></tr>
 *   <tr><td>float uWeatherActive</td><td>1 when the world runs Terrain Diffusion's regional weather</td></tr>
 *   <tr><td>vec4 uWeatherHere</td><td>over the player: cloud (R), cloud tops (G), temperature degC, humidity 0..1</td></tr>
 *   <tr><td>vec2 uGroundWater</td><td>the ground around the player: x how wet its surfaces are 0..1, y how full the puddles are 0..1 (0 while frozen); both dry after the rain, see {@link ClientWeather#groundWet}</td></tr>
 *   <tr><td>vec2 uCloudDriftXZ</td><td>how far the clouds have drifted (blocks), to move cloud noise with them</td></tr>
 *   <tr><td>vec2 uCloudDriftVel</td><td>how fast they drift now (blocks per second)</td></tr>
 *   <tr><td>vec2 uWindOffsetXZ</td><td>how far the air near the ground has moved (blocks), wrapping every 4608</td></tr>
 *   <tr><td>float uWindPhase</td><td>plant flutter phase in cycles, quicker in more wind, wrapping every 1000</td></tr>
 *   <tr><td>sampler2D uCloudLayersTex</td><td>RGBA32F, twice as wide: the cloud layers and the anvils, see {@link ClientWeatherGrid}</td></tr>
 *   <tr><td>sampler3D uCloudShapeTex, uCloudDetailTex</td><td>RGBA8, tiling: the noise the clouds are made of, see {@link CloudNoise}</td></tr>
 *   <tr><td>vec2 uCloudUpperWind</td><td>wind at the cloud tops (m/s): cirrus streaks and anvils follow it</td></tr>
 *   <tr><td>vec4 uCloudQuality</td><td>x raymarch steps, y light steps, z fine detail 0..1, w unused</td></tr>
 *   <tr><td>vec4 uCloudOptions</td><td>x cloud shadows on the ground 0/1, y how far clouds are drawn (blocks, 0 to the horizon), z noise ready 0/1, w the weather's clouds replace a patched pack's own 0/1</td></tr>
 * </table>
 */
public final class WeatherShaderBridge {
    private static final Logger LOG = LoggerFactory.getLogger(WeatherShaderBridge.class);
    private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
    private static final boolean DH = FabricLoader.getInstance().isModLoaded("distanthorizons");
    /** Ticks between checks of the view distance and whether a shader pack is on. */
    private static final int CHECK_EVERY = 20;

    private static final ClientWeatherGrid GRID = new ClientWeatherGrid();
    private static int texture, textureSize, layersTexture, layersSize;
    private static int shapeTexture, detailTexture;
    private static volatile byte[] shapeNoise, detailNoise;
    private static boolean noiseStarted;
    private static FloatBuffer upload;
    private static boolean wanted, failed;
    private static int sentRadius;
    private static long ticks;
    /** Smoothed height of the ground under the player above sea level (m), the cloud base and the tropopause. */
    private static float groundMetres = Float.NaN, baseMetres = 1200f, tropoMetres = 11000f;
    /** Where the player was last tick, and whether the heights start over at the next ground found. */
    private static double lastX = Double.NaN, lastZ = Double.NaN;
    private static boolean snapHeights = true;
    /** A move this far in one tick (blocks) is a teleport, not travel. */
    private static final double TELEPORT_BLOCKS = 256;
    private static int viewBlocks = 512;
    /** Integrated air movement (blocks) and flutter phase (cycles), this tick and last. */
    private static double windX, windZ, oWindX, oWindZ, phase, oPhase;
    private static final double WIND_WRAP = 256 * 18, PHASE_WRAP = 1000;

    private WeatherShaderBridge() {
    }

    /** Called once from the client entrypoint. */
    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(WeatherGridPayload.TYPE, (payload, context) -> {
            if (WeatherMapLayers.wanted()) WeatherMapLayers.receive(payload);
            if (!wanted) return;
            if (LOG.isDebugEnabled()) {
                Entity eye = context.client().player;
                LOG.debug("Weather grid {} received: sampled at tick {}, origin ({}, {}), {} cells of {} blocks; player at ({}, {}), tick {}",
                        payload.page() == WeatherGridPayload.FAR ? "far" : "near", payload.gameTime(),
                        payload.originX(), payload.originZ(), payload.size(), payload.cellBlocks(),
                        eye == null ? 0 : (int) eye.getX(), eye == null ? 0 : (int) eye.getZ(),
                        context.client().level == null ? -1 : context.client().level.getGameTime());
            }
            GRID.receive(payload);
            ShaderPackSetup.worldScale(payload.metresPerBlock(), payload.seaLevel());
        });
        ClientTickEvents.END_CLIENT_TICK.register(WeatherShaderBridge::tick);
        startNoise();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (wanted && entity instanceof LightningBolt bolt) {
                // the flash lights the cloud above the strike
                float y = baseAltitudeY() + 0.3f * (topAltitudeY() - baseAltitudeY());
                GRID.flash(bolt.getX(), Math.max(y, bolt.getY() + 64), bolt.getZ(), level.getGameTime());
            }
        });
    }

    private static void reset() {
        GRID.clear();
        WeatherMapLayers.clear();
        sentRadius = 0;
        groundMetres = Float.NaN;
        lastX = lastZ = Double.NaN;
        snapHeights = true;
    }

    /** Whether the weather goes to the shader pack now: Iris draws with a pack and the setting is on. */
    public static boolean wanted() {
        return wanted;
    }

    private static void tick(Minecraft client) {
        ticks++;
        ClientLevel level = client.level;
        if (level == null) return;
        if (ticks % CHECK_EVERY == 0 || ticks == 1) {
            boolean now = ClientSettings.shaderWeather() && IRIS && irisPackInUse();
            if (now != wanted && !now) GRID.clear();
            wanted = now;
            viewBlocks = renderDistanceBlocks(client);
            // a map with weather layers wants the grid too (the server sends at least its usual reach)
            request(wanted ? (int) Math.ceil(viewBlocks * 1.15 + 128) : (WeatherMapLayers.wanted() ? 128 : 0));
        }
        if (!wanted) return;
        if (!client.isPaused()) {
            heights(client, level);
            GRID.tick(level.getGameTime());
            advanceWind();
        }
        if (GRID.takeDirty()) uploadTexture();
    }

    /** Makes the cloud noise on a worker thread (a second or so, once a game). */
    private static synchronized void startNoise() {
        if (noiseStarted) return;
        noiseStarted = true;
        Thread t = new Thread(() -> {
            try {
                detailNoise = CloudNoise.detail(0x7D3A11L);
                shapeNoise = CloudNoise.shape(0x5EED5L);
            } catch (Throwable e) {
                LOG.warn("Could not make the cloud noise", e);
            }
        }, "Terrain Diffusion cloud noise");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        t.start();
    }

    private static boolean irisPackInUse() {
        try {
            return IrisCompat.shaderPackInUse();
        } catch (Throwable t) {
            return false;
        }
    }

    private static void request(int radius) {
        if (radius == sentRadius) return;
        if (!ClientPlayNetworking.canSend(WeatherGridRequest.TYPE)) return;
        ClientPlayNetworking.send(new WeatherGridRequest(radius));
        sentRadius = radius;
    }

    /** How far the world is drawn (blocks): Distant Horizons' distance if it draws, else the view distance. */
    private static int renderDistanceBlocks(Minecraft client) {
        int vanilla = client.options.getEffectiveRenderDistance() * 16;
        if (DH) {
            try {
                int dh = DhCompat.renderDistanceBlocks();
                if (dh > 0) return Math.max(dh, vanilla);
            } catch (Throwable ignored) {
                // an older API: the view distance it is
            }
        }
        return vanilla;
    }

    /**
     * The cloud base and the tropopause. The base is the lifting condensation level, about 125 m
     * for every degree between the air and its dew point, over the ground the player is on (slowly
     * smoothed, so it does not jump with the terrain); the tropopause is higher in warm air.
     * After a teleport (or on joining) they start over the new ground at once: smoothed, the
     * base took a minute to come from the old ground, and the clouds sat in the hills or far up
     * meanwhile.
     */
    private static void heights(Minecraft client, ClientLevel level) {
        float mpb = metresPerBlock();
        float sea = seaLevelY();
        var player = client.player;
        boolean snap = false;
        if (player != null) {
            double px = player.getX(), pz = player.getZ();
            if (Math.abs(px - lastX) + Math.abs(pz - lastZ) > TELEPORT_BLOCKS) snapHeights = true;
            lastX = px;
            lastZ = pz;
            int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
            float ground = Math.max(0f, (h - sea) * mpb);
            if (h > level.getMinY()) {   // (not while the chunk underfoot is still loading)
                snap = snapHeights;
                snapHeights = false;
                groundMetres = Float.isNaN(groundMetres) || snap ? ground : groundMetres + (ground - groundMetres) * 0.004f;
            }
        }
        float t = ClientWeather.active() ? ClientWeather.temperature() : 15f;
        float rh = ClientWeather.active() ? ClientWeather.humidity() : 0.6f;
        float lcl = Math.max(300f, Math.min(3500f, 125f * Math.max(0f, t - dewPoint(t, rh))));
        float base = (Float.isNaN(groundMetres) ? 0f : groundMetres) + lcl;
        float tropo = Math.max(8000f, Math.min(16000f, 11000f + 150f * (t - 10f)));
        baseMetres = snap ? base : baseMetres + (base - baseMetres) * 0.02f;
        tropoMetres = snap ? tropo : tropoMetres + (tropo - tropoMetres) * 0.02f;
        GRID.setHeights(baseMetres, tropoMetres);
    }

    /** Moves the gust pattern with the wind and advances the flutter, quicker in stronger wind. */
    private static void advanceWind() {
        oWindX = windX;
        oWindZ = windZ;
        oPhase = phase;
        float mpb = metresPerBlock();
        windX += ClientWeather.localWindU() / mpb * 0.05;
        windZ += ClientWeather.localWindV() / mpb * 0.05;
        float speed = ClientWeather.meanWindSpeed() + windGust();
        phase += (0.45 + 0.11 * Math.min(speed, 40f)) * 0.05;
        // wrap last tick's values by the same amount, so the interpolation does not jump
        double wx = Math.floor(windX / WIND_WRAP) * WIND_WRAP, wz = Math.floor(windZ / WIND_WRAP) * WIND_WRAP;
        double wp = Math.floor(phase / PHASE_WRAP) * PHASE_WRAP;
        windX -= wx;
        oWindX -= wx;
        windZ -= wz;
        oWindZ -= wz;
        phase -= wp;
        oPhase -= wp;
    }

    /** Dew point (degC) by the Magnus formula. */
    static float dewPoint(float celsius, float humidity) {
        double rh = Math.max(0.01, Math.min(1.0, humidity));
        double g = Math.log(rh) + 17.62 * celsius / (243.12 + celsius);
        return (float) (243.12 * g / (17.62 - g));
    }

    // --- the texture ----------------------------------------------------------------------------

    /** The texture's GL name, made on first use (an empty 1x1 texel until weather arrives). */
    public static int textureId() {
        if (texture == 0 && !failed) {
            try {
                texture = GL11.glGenTextures();
                upload(new float[4], 1);
            } catch (Throwable t) {
                failed = true;
                LOG.warn("Could not make the weather texture for shader packs", t);
            }
        }
        return texture;
    }

    /** The cloud layers' texture (made on first use, an empty 2x1 until weather arrives). */
    public static int layersTextureId() {
        if (layersTexture == 0 && !failed) {
            try {
                layersTexture = GL11.glGenTextures();
                layersSize = -1;
                uploadTo(layersTexture, new float[8], 2, 1, true);
            } catch (Throwable t) {
                failed = true;
                LOG.warn("Could not make the cloud layer texture for shader packs", t);
            }
        }
        return layersTexture;
    }

    /** The shape noise, a 3D texture (0 until it is made). */
    public static int shapeTextureId() {
        if (shapeTexture == 0 && shapeNoise != null) shapeTexture = upload3d(shapeNoise, CloudNoise.SHAPE);
        return shapeTexture;
    }

    public static int detailTextureId() {
        if (detailTexture == 0 && detailNoise != null) detailTexture = upload3d(detailNoise, CloudNoise.DETAIL);
        return detailTexture;
    }

    /** Whether both noise textures are on the GPU. */
    private static boolean noiseReady() {
        return shapeTexture != 0 && detailTexture != 0;
    }

    private static int upload3d(byte[] data, int size) {
        try {
            java.nio.ByteBuffer buf = MemoryUtil.memAlloc(data.length);
            buf.put(data).flip();
            int previous = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D);
            int unpackBuffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            if (unpackBuffer != 0) GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, 0);
            GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
            int t = GL11.glGenTextures();
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 4);
            GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8, size, size, size, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
            GL30.glGenerateMipmap(GL12.GL_TEXTURE_3D);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, previous);
            if (unpackBuffer != 0) GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, unpackBuffer);
            MemoryUtil.memFree(buf);
            return t;
        } catch (Throwable e) {
            LOG.warn("Could not upload the cloud noise", e);
            shapeNoise = detailNoise = null;
            return 0;
        }
    }

    /** The grid texture is two pages wide (near, far), the layers six blocks (three per page). */
    private static void uploadTexture() {
        if (textureId() == 0) return;
        int n = GRID.size();
        if (n <= 0) return;
        uploadTo(texture, GRID.texels(), 2 * n, n, textureSize != n);
        textureSize = n;
        if (layersTextureId() != 0) {
            uploadTo(layersTexture, GRID.layers(), 6 * n, n, layersSize != n);
            layersSize = n;
        }
    }

    private static void upload(float[] texels, int size) {
        if (size <= 0) return;
        uploadTo(texture, texels, size, size, true);
        textureSize = -1;
    }

    /** Uploads RGBA floats into a 2D texture, {@code fresh}: (re)allocating it at this size. */
    private static void uploadTo(int target, float[] texels, int width, int height, boolean fresh) {
        int n = width * height * 4;
        if (upload == null || upload.capacity() < n) {
            if (upload != null) MemoryUtil.memFree(upload);
            upload = MemoryUtil.memAllocFloat(n);
        }
        upload.clear();
        upload.put(texels, 0, n).flip();
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int unpackBuffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        if (unpackBuffer != 0) GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, target);
        if (fresh) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, width, height, 0, GL11.GL_RGBA, GL11.GL_FLOAT, upload);
        } else {
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, width, height, GL11.GL_RGBA, GL11.GL_FLOAT, upload);
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        if (unpackBuffer != 0) GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, unpackBuffer);
    }

    // --- uniform values (render thread, once a frame) ------------------------------------------

    private static double time() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return 0;
        return level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public static Vector2f gridOrigin() {
        double t = time();
        return new Vector2f(GRID.originX(t), GRID.originZ(t));
    }

    /**
     * The grid's width (blocks), or 0 while there is none, or while the camera is far off the
     * grid's middle (after a teleport, until the server's next grid arrives a tick or two later):
     * then the shaders draw no regional weather, and a patched pack its own clouds.
     */
    public static float gridWorldSize() {
        if (!wanted || !GRID.present()) return 0f;
        Minecraft mc = Minecraft.getInstance();
        Entity eye = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        if (eye != null && !GRID.covers(eye.getX(), eye.getZ(), time(), 0.2)) return 0f;
        return GRID.worldSize();
    }

    /** West and north edges of the far grid (blocks), which spans the whole simulated region. */
    public static Vector2f farOrigin() {
        double t = time();
        return new Vector2f(GRID.farOriginX(t), GRID.farOriginZ(t));
    }

    /**
     * The far grid's width (blocks), or 0 while there is none or the camera is off its middle:
     * then shaders fade the weather out beyond the near grid as before.
     */
    public static float farWorldSize() {
        if (!wanted || !GRID.farPresent() || !GRID.present()) return 0f;
        Minecraft mc = Minecraft.getInstance();
        Entity eye = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        if (eye != null && !GRID.farCovers(eye.getX(), eye.getZ(), time(), 0.3)) return 0f;
        return GRID.farWorldSize();
    }

    public static float metresPerBlock() {
        float m = GRID.metresPerBlock();
        return Float.isNaN(m) || m <= 0f ? 5f : m;
    }

    public static float seaLevelY() {
        int sea = GRID.seaLevel();
        if (sea != Integer.MIN_VALUE) return sea;
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 63f : level.getSeaLevel();
    }

    public static float baseAltitudeY() {
        return seaLevelY() + baseMetres / metresPerBlock();
    }

    public static float topAltitudeY() {
        return seaLevelY() + tropoMetres / metresPerBlock();
    }

    public static float renderDistance() {
        return viewBlocks;
    }

    public static Vector2f windVector() {
        return ClientWeather.active() ? new Vector2f(ClientWeather.localWindU(), ClientWeather.localWindV()) : new Vector2f();
    }

    public static float windGust() {
        if (!ClientWeather.active()) return 0f;
        float pt = partialTick();
        float now = (float) Math.hypot(ClientWeather.gustU(pt), ClientWeather.gustV(pt));
        return Math.max(0f, now - ClientWeather.meanWindSpeed());
    }

    public static Vector3f flashPosition() {
        return new Vector3f((float) GRID.flashX(), (float) GRID.flashY(), (float) GRID.flashZ());
    }

    public static float flashIntensity() {
        return wanted ? GRID.flashIntensity(time()) : 0f;
    }

    public static float weatherActive() {
        return ClientWeather.active() ? 1f : 0f;
    }

    public static Vector4f here() {
        Minecraft mc = Minecraft.getInstance();
        float[] rg = mc.player == null ? new float[2] : GRID.here(mc.player.getX(), mc.player.getZ(), time());
        // no grid over the player (none yet, or the player has left it until the next comes): the cover
        // the server reports where the player stands, so a pack falling back to its own clouds draws as
        // much cloud as the weather has here (Photon's own, with the weather's humidity, made it overcast)
        if (gridWorldSize() <= 0f && ClientWeather.active()) rg[0] = ClientWeather.cloud();
        return new Vector4f(rg[0], rg[1], ClientWeather.temperature(), ClientWeather.humidity());
    }

    /** Water on the ground around the player: surfaces' wetness and puddles' fill, 0..1 each. */
    public static Vector2f groundWater() {
        return new Vector2f(ClientWeather.groundWet(), ClientWeather.puddles());
    }

    public static Vector2f cloudDrift() {
        float pt = partialTick();
        return new Vector2f((float) ClientWeather.cloudX(pt), (float) ClientWeather.cloudZ(pt));
    }

    /**
     * How fast the clouds drift now (blocks per second of real time, x and z): {@link #cloudDrift}'s
     * rate, for packs that carry their clouds from frame to frame (Photon's temporal upscaling).
     */
    public static Vector2f cloudDriftVelocity() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused() || mc.level.tickRateManager().isFrozen()) return new Vector2f();
        float tps = mc.level.tickRateManager().tickrate();
        return new Vector2f((float) (ClientWeather.cloudX(1f) - ClientWeather.cloudX(0f)) * tps,
                (float) (ClientWeather.cloudZ(1f) - ClientWeather.cloudZ(0f)) * tps);
    }

    /** Wind at the cloud tops (m/s): the way the weather systems move, which steer cirrus and anvils. */
    public static Vector2f cloudUpperWind() {
        float mpb = metresPerBlock();
        float[] d = GRID.drift();
        return new Vector2f(d[0] * mpb * 20f, d[1] * mpb * 20f);
    }

    public static Vector4f cloudQuality() {
        ClientSettings.CloudQuality q = ClientSettings.cloudQuality();
        return new Vector4f(q.steps, q.lightSteps, q.detail, 0f);
    }

    public static Vector4f cloudOptions() {
        // noise textures go up on the render thread (where this is asked) once they are made
        shapeTextureId();
        detailTextureId();
        float reach = ClientSettings.cloudDistanceKm() * 1000f / metresPerBlock();
        return new Vector4f(ClientSettings.cloudShadows() ? 1f : 0f, reach, noiseReady() ? 1f : 0f,
                ClientSettings.cloudReplacePack() ? 1f : 0f);
    }

    public static Vector2f windOffset() {
        float pt = partialTick();
        return new Vector2f((float) (oWindX + (windX - oWindX) * pt), (float) (oWindZ + (windZ - oWindZ) * pt));
    }

    public static float windPhase() {
        return (float) (oPhase + (phase - oPhase) * partialTick());
    }

    private static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }
}

package com.github.xandergos.terraindiffusionmc.client;

import com.github.xandergos.terraindiffusionmc.weather.ClientWeather;
import com.github.xandergos.terraindiffusionmc.weather.WeatherSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * The sound of the wind where the player stands, from the weather the server reports
 * ({@link ClientWeather}): the wind's own roar in four layers crossfaded by its speed, a swell at
 * each gust, and the rustle of leaves, the whistle of grass and the hiss of blowing sand or snow
 * around. Played in the Weather sound category.
 *
 * <p>Each layer is one looping sound kept playing while it is heard, its volume and pitch eased
 * every tick, so nothing restarts as the wind changes. What the player hears it through is
 * sampled here: rays from the eye find walls and roofs (a building, a cave, a slot canyon), the
 * sky light and the rock overhead tell a cave from a house, a few columns sampled every tick tell
 * what grows or lies loose around, and the biome and the height above the sea tell how exposed
 * the place is. The mixing itself is {@link WindMix}.
 */
public final class WindSoundHandler {
    private static final SoundEvent[] EVENTS = {WeatherSounds.WIND_BREEZE, WeatherSounds.WIND_MODERATE,
            WeatherSounds.WIND_STRONG, WeatherSounds.WIND_GALE, WeatherSounds.LEAVES, WeatherSounds.GRASS, WeatherSounds.SAND};
    /** Volume under which a loop counts as silent; one silent for {@link #IDLE_TICKS} is stopped. */
    private static final float AUDIBLE = 0.002f;
    private static final int IDLE_TICKS = 60;
    /** How far the rays look (blocks), and how many columns are sampled for what grows around each tick. */
    private static final int RAY_LENGTH = 12, COLUMNS_PER_TICK = 16, COLUMN_RADIUS = 14;

    private static final Loop[] loops = new Loop[WindMix.LAYERS];
    private static final int[] idle = new int[WindMix.LAYERS], inactive = new int[WindMix.LAYERS];
    private static final int[] retryAt = new int[WindMix.LAYERS];
    private static final float[] vol = new float[WindMix.LAYERS], pitch = new float[WindMix.LAYERS];
    private static final List<Loop> gusts = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    /** Up and level directions for the shelter rays: 8 level, 8 rising at 45 degrees, 1 straight up. */
    private static final float[][] RAYS;

    static {
        List<float[]> d = new ArrayList<>();
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            d.add(new float[]{(float) Math.cos(a), 0f, (float) Math.sin(a), 1f});
            d.add(new float[]{(float) (Math.cos(a) * Math.sqrt(0.5)), (float) Math.sqrt(0.5),
                    (float) (Math.sin(a) * Math.sqrt(0.5)), 1f});
        }
        d.add(new float[]{0f, 1f, 0f, 1.5f});
        RAYS = d.toArray(new float[0][]);
    }

    private static long ticks;
    private static float open = 1f, connected = 1f, exposure = 1f;
    private static float leaves, grass, sand, snow;
    private static float lastExcess;
    private static int gustCooldown;
    private static boolean primed;

    private WindSoundHandler() {
    }

    /** Called every client tick. */
    public static void tick(Minecraft mc) {
        ticks++;
        SoundManager sounds = mc.getSoundManager();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        boolean on = ClientSettings.windSounds() && player != null && level != null && ClientWeather.active()
                && level.dimension() == Level.OVERWORLD
                && mc.options.getSoundSourceVolume(SoundSource.WEATHER) > 0f
                && mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0f;
        if (!on) {
            java.util.Arrays.fill(vol, 0f);
            for (Loop g : gusts) g.target = 0f;
            update(sounds);
            if (player == null) primed = false;
            return;
        }
        if (mc.isPaused()) return;

        // what the player hears it through
        double ex = player.getX(), ey = player.getEyeY(), ez = player.getZ();
        if (!primed || ticks % 5 == 0) shelter(level, ex, ey, ez, !primed);
        surroundings(level, ex, ey, ez, !primed);
        if (!primed || ticks % 20 == 0) exposure = exposure(level, ex, ey, ez);
        primed = true;

        float speed = (float) Math.hypot(ClientWeather.gustU(1f), ClientWeather.gustV(1f));
        float mean = ClientWeather.meanWindSpeed();
        boolean cold = ClientWeather.temperature() < -2f;
        WindMix.Place place = new WindMix.Place(open, connected, exposure,
                norm(leaves, 0.45f), norm(grass, 0.35f), Math.max(norm(sand, 0.5f), cold ? 0.8f * norm(snow, 0.5f) : 0f),
                ClientWeather.rain(1f), player.isEyeInFluid(FluidTags.WATER));
        WindMix.layers(speed, place, vol, pitch);
        // the player's own balance of the layers (settings)
        float windGain = ClientSettings.windVolume() / 100f;
        for (int k = WindMix.BREEZE; k <= WindMix.GALE; k++) vol[k] = Math.min(1f, vol[k] * windGain);
        float foliageGain = ClientSettings.foliageVolume() / 100f;
        vol[WindMix.LEAVES] = Math.min(1f, vol[WindMix.LEAVES] * foliageGain);
        vol[WindMix.GRASS] = Math.min(1f, vol[WindMix.GRASS] * foliageGain);
        vol[WindMix.SAND] = Math.min(1f, vol[WindMix.SAND] * ClientSettings.sandVolume() / 100f);

        // a swell at the onset of each gust, followed through it as the gust grows and fades
        float gustVol = ClientSettings.gustSwells() ? Math.min(1f, WindMix.gust(speed, mean, place) * windGain) : 0f;
        float excess = (speed - mean) / Math.max(mean, 2f);
        if (gustCooldown > 0) gustCooldown--;
        if (gustCooldown == 0 && excess > 0.18f && excess > lastExcess && gustVol > 0.01f && gusts.size() < 3) {
            Loop g = new Loop(WeatherSounds.WIND_GUST, false, 0.12f, 0.04f);
            g.target = gustVol;
            g.targetPitch = WindMix.gustPitch(speed, place) * (0.96f + 0.08f * RANDOM.nextFloat());
            g.snapPitch();
            if (sounds.play(g) != SoundEngine.PlayResult.NOT_STARTED) gusts.add(g);
            gustCooldown = 50;
        }
        lastExcess = excess;
        for (Loop g : gusts) g.target = gustVol;
        update(sounds);
    }

    /** Starts, steers and stops the loops for this tick's volumes. */
    private static void update(SoundManager sounds) {
        for (int k = 0; k < WindMix.LAYERS; k++) {
            Loop l = loops[k];
            if (l != null && (l.isStopped() || gone(sounds, l, k))) {
                loops[k] = l = null;
            }
            if (l == null) {
                if (vol[k] < AUDIBLE || ticks < retryAt[k]) continue;
                l = new Loop(EVENTS[k], true, 0.06f, 0.035f);
                l.targetPitch = pitch[k];
                l.snapPitch();
                if (sounds.play(l) == SoundEngine.PlayResult.NOT_STARTED) {
                    retryAt[k] = (int) Math.min(Integer.MAX_VALUE, ticks + 100);
                    continue;
                }
                loops[k] = l;
                idle[k] = inactive[k] = 0;
            }
            l.target = vol[k];
            l.targetPitch = pitch[k];
            if (vol[k] < AUDIBLE && l.volume() < AUDIBLE) {
                if (++idle[k] > IDLE_TICKS) {
                    l.end();
                    loops[k] = null;
                }
            } else {
                idle[k] = 0;
            }
        }
        gusts.removeIf(g -> {
            g.age++;
            if (g.isStopped()) return true;
            if (g.age > 10 && !sounds.isActive(g)) return true;   // played out
            if (g.age > 200) {
                g.end();
                return true;
            }
            return false;
        });
    }

    /** True once the sound engine has dropped a loop for a while (sounds stopped, a new world). */
    private static boolean gone(SoundManager sounds, Loop l, int k) {
        if (sounds.isActive(l)) {
            inactive[k] = 0;
            return false;
        }
        return ++inactive[k] > 20;
    }

    /** Stops every wind sound and forgets the surroundings (on leaving a world). */
    public static void reset() {
        for (int k = 0; k < WindMix.LAYERS; k++) {
            if (loops[k] != null) loops[k].end();
            loops[k] = null;
            idle[k] = inactive[k] = retryAt[k] = 0;
        }
        for (Loop g : gusts) g.end();
        gusts.clear();
        open = connected = exposure = 1f;
        leaves = grass = sand = snow = 0f;
        lastExcess = 0f;
        gustCooldown = 0;
        primed = false;
        ticks = 0;
    }

    // ------------------------------------------------------------------
    // What the player hears it through
    // ------------------------------------------------------------------

    /**
     * Shelter around the eye. Each ray runs until a solid block stops it, out to {@link #RAY_LENGTH}
     * blocks or into a column open to the sky (out of doors); its openness is how far it got, and
     * leaves let a little through. The rock overhead and the sky light tell how far the place is
     * from the outside: a cave far in hears nothing, a house still hears the storm.
     */
    private static void shelter(ClientLevel level, double ex, double ey, double ez, boolean snap) {
        float sum = 0f, weights = 0f;
        for (float[] d : RAYS) {
            float through = 1f, got = RAY_LENGTH;
            for (int s = 1; s <= RAY_LENGTH; s++) {
                int x = (int) Math.floor(ex + d[0] * s), y = (int) Math.floor(ey + d[1] * s), z = (int) Math.floor(ez + d[2] * s);
                if (!level.hasChunk(x >> 4, z >> 4)) break;
                if (y >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z)) break;   // under open sky
                BlockState st = level.getBlockState(POS.set(x, y, z));
                if (st.is(BlockTags.LEAVES)) {
                    through *= 0.85f;
                } else if (st.blocksMotion()) {
                    got = s - 1;
                    break;
                }
            }
            sum += d[3] * through * got / RAY_LENGTH;
            weights += d[3];
        }
        float rawOpen = sum / weights;

        int bx = (int) Math.floor(ex), by = (int) Math.floor(ey), bz = (int) Math.floor(ez);
        float sky = level.getBrightness(LightLayer.SKY, POS.set(bx, by, bz)) / 15f;
        float rock = level.hasChunk(bx >> 4, bz >> 4)
                ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - (float) ey : 0f;
        float rawConnected = Math.max(sky, 1f - WindMix.smoothstep(4f, 24f, rock));
        if (snap) {
            open = rawOpen;
            connected = rawConnected;
        } else {
            open += (rawOpen - open) * 0.35f;
            connected += (rawConnected - connected) * 0.35f;
        }
    }

    /**
     * What grows or lies loose on the ground around: the top block of a few random columns each
     * tick, averaged over about two seconds. Ground far above or below counts for less.
     */
    private static void surroundings(ClientLevel level, double ex, double ey, double ez, boolean snap) {
        float l = 0f, g = 0f, s = 0f, n = 0f;
        int count = 0;
        int samples = snap ? COLUMNS_PER_TICK * 8 : COLUMNS_PER_TICK;
        for (int k = 0; k < samples; k++) {
            double r = COLUMN_RADIUS * Math.sqrt(RANDOM.nextDouble()), a = RANDOM.nextDouble() * 2 * Math.PI;
            int x = (int) Math.floor(ex + r * Math.cos(a)), z = (int) Math.floor(ez + r * Math.sin(a));
            count++;
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            float dy = Math.abs(top - (float) ey);
            if (dy > 32f) continue;
            float w = 1f / (1f + Math.max(0f, dy - 4f) / 6f);
            BlockState st = level.getBlockState(POS.set(x, top, z));
            if (st.is(BlockTags.LEAVES)) l += w;
            else if (isGrass(st)) g += w;
            else if (st.is(BlockTags.SAND)) s += w;
            else if (st.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK) || st.is(Blocks.POWDER_SNOW)) n += w;
        }
        float rate = snap ? 1f : 0.04f;
        leaves += (l / count - leaves) * rate;
        grass += (g / count - grass) * rate;
        sand += (s / count - sand) * rate;
        snow += (n / count - snow) * rate;
    }

    private static boolean isGrass(BlockState st) {
        return st.is(Blocks.SHORT_GRASS) || st.is(Blocks.TALL_GRASS) || st.is(Blocks.FERN) || st.is(Blocks.LARGE_FERN)
                || st.is(Blocks.SHORT_DRY_GRASS) || st.is(Blocks.TALL_DRY_GRASS) || st.is(Blocks.BUSH);
    }

    private static final TagKey<Biome> PEAK = tag("is_mountain/peak"), MOUNTAIN = tag("is_mountain"),
            BEACH = tag("is_beach"), OCEAN = tag("is_ocean"), DESERT = tag("is_desert"), BADLANDS = tag("is_badlands"),
            SNOWY_PLAINS = tag("is_snowy_plains"), ICY = tag("is_icy"), PLATEAU = tag("is_plateau"), HILL = tag("is_hill"),
            FOREST = tag("is_forest"), JUNGLE = tag("is_jungle"), SWAMP = tag("is_swamp"), DENSE = tag("is_dense_vegetation");

    private static TagKey<Biome> tag(String path) {
        return TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", path));
    }

    /**
     * How loud the wind is for the place: more on high ground (up to 30% by 2500 m) and on open
     * land (peaks, coasts, deserts, tundra), less among trees.
     */
    private static float exposure(ClientLevel level, double ex, double ey, double ez) {
        float alt = WindMix.clamp01((ClientWeather.elevation() - 300f) / 2200f);
        float e = 1f + 0.3f * alt;
        Holder<Biome> b = level.getBiome(POS.set((int) Math.floor(ex), (int) Math.floor(ey), (int) Math.floor(ez)));
        if (b.is(PEAK)) e += 0.15f;
        else if (b.is(MOUNTAIN) || b.is(ICY)) e += 0.1f;
        else if (b.is(BEACH) || b.is(OCEAN) || b.is(DESERT) || b.is(BADLANDS) || b.is(SNOWY_PLAINS)) e += 0.08f;
        else if (b.is(PLATEAU) || b.is(HILL)) e += 0.05f;
        if (b.is(JUNGLE) || b.is(SWAMP)) e -= 0.12f;
        else if (b.is(FOREST) || b.is(DENSE)) e -= 0.08f;
        return Math.max(0.8f, Math.min(1.45f, e));
    }

    private static float norm(float density, float full) {
        return WindMix.clamp01(density / full);
    }

    // ------------------------------------------------------------------

    /** One wind sound, kept playing and eased towards the volume and pitch the handler sets. */
    private static final class Loop extends AbstractTickableSoundInstance {
        float target, targetPitch = 1f;
        int age;
        private final float up, down;

        Loop(SoundEvent event, boolean looping, float up, float down) {
            super(event, SoundSource.WEATHER, SoundInstance.createUnseededRandom());
            this.looping = looping;
            this.delay = 0;
            this.volume = 0f;
            this.pitch = 1f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.x = this.y = this.z = 0.0;
            this.up = up;
            this.down = down;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume += (target - volume) * (target > volume ? up : down);
            if (volume < 1e-4f && target <= 0f) volume = 0f;
            pitch += (targetPitch - pitch) * 0.05f;
        }

        float volume() {
            return volume;
        }

        void snapPitch() {
            pitch = targetPitch;
        }

        void end() {
            stop();
        }
    }
}

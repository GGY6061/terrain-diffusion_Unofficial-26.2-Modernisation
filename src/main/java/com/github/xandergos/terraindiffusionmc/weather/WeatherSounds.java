package com.github.xandergos.terraindiffusionmc.weather;

import com.github.xandergos.terraindiffusionmc.TerrainDiffusionMc;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * The sounds of the wind, played on the client by {@code WindSoundHandler} from the weather the
 * server reports. The files are in {@code assets/terrain-diffusion-mc/sounds/weather/}, made by
 * {@code scripts/generate_wind_sounds.py}; {@code sounds.json} maps these events to them.
 *
 * <ul>
 *   <li>four loops of the wind itself, from a light breeze to a gale, crossfaded by its speed;</li>
 *   <li>a swell played once at the onset of each gust;</li>
 *   <li>three loops of what the wind moves: leaves, grass, and blowing sand or snow.</li>
 * </ul>
 */
public final class WeatherSounds {
    public static final SoundEvent WIND_BREEZE = event("weather.wind.breeze");
    public static final SoundEvent WIND_MODERATE = event("weather.wind.moderate");
    public static final SoundEvent WIND_STRONG = event("weather.wind.strong");
    public static final SoundEvent WIND_GALE = event("weather.wind.gale");
    public static final SoundEvent WIND_GUST = event("weather.wind.gust");
    public static final SoundEvent LEAVES = event("weather.wind.leaves");
    public static final SoundEvent GRASS = event("weather.wind.grass");
    public static final SoundEvent SAND = event("weather.wind.sand");

    private static final SoundEvent[] ALL = {WIND_BREEZE, WIND_MODERATE, WIND_STRONG, WIND_GALE, WIND_GUST, LEAVES, GRASS, SAND};

    private WeatherSounds() {
    }

    private static SoundEvent event(String path) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(TerrainDiffusionMc.MOD_ID, path));
    }

    /** Adds the events to the sound event registry (once, at start-up). */
    public static void register() {
        for (SoundEvent e : ALL) Registry.register(BuiltInRegistries.SOUND_EVENT, e.location(), e);
    }
}

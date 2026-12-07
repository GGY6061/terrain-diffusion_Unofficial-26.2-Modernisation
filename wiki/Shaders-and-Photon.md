# Shaders and Photon

With **Iris** installed, the mod hands its regional weather (see [[Weather and Climate]]) to shader packs. A pack that reads it draws the weather's own clouds, storm cells, rain shafts and cloud shadows, out to the edge of the drawn world (Distant Horizons included), and sways plants with the real wind.

The mod brings two ways to see it:

- its own **standalone pack**, `Terrain Diffusion Weather (standalone).zip`;
- a **patched copy of Photon**, `<your Photon pack> + TD Weather.zip`, made on your computer from the Photon pack you already have.

The look of the clouds is still being tuned and can change between builds (see [Known limits](#known-limits)).

**Contents**
- [What you need](#what-you-need)
- [Installing the packs](#installing-the-packs)
- [Settings](#settings)
- [What you see](#what-you-see)
- [How the weather reaches the pack](#how-the-weather-reaches-the-pack)
- [The standalone pack](#the-standalone-pack)
- [What the Photon patch changes](#what-the-photon-patch-changes)
- [Wet ground and puddles (Photon)](#wet-ground-and-puddles-photon)
- [Distant Horizons](#distant-horizons)
- [Without a shader pack](#without-a-shader-pack)
- [Troubleshooting](#troubleshooting)
- [For shader pack authors](#for-shader-pack-authors)
- [Known limits](#known-limits)

---

## What you need

| Item | Version tested | Notes |
|---|---|---|
| Iris | 1.11.4 for 26.2 | Required for any shader weather. The mod's Iris hooks are only applied when Iris is installed. |
| Sodium | **0.9.2** | Iris 1.11.4 needs it; the Sodium 0.9.4 beta refuses to load alongside it. |
| Photon shader pack | v1.4 | Optional. Only Photon v1.4 has been tested for patching. |
| Distant Horizons | 3.4 for 26.2 | Optional. The weather then reaches as far as Distant Horizons draws. |
| A Terrain Diffusion world | | In the overworld, with `weather.regional=true` (the default). |
| The mod on the server | | In single player that is always the case. On a server without the mod the packs draw their own weather. |

The mod is only compiled against the APIs of Iris and Distant Horizons; it bundles neither. See [[Compatibility]].

## Installing the packs

There is nothing to do by hand. When the game starts with Iris installed (and **Auto-Install Packs** on), the mod writes into your `shaderpacks` folder:

| File | What it is |
|---|---|
| `Terrain Diffusion Weather (standalone).zip` | The mod's own pack: the regional weather over vanilla-like lighting, with shadows, cloud shadows and swaying plants. A fallback for people who do not use Photon. |
| `<name> + TD Weather.zip` | For **every** Photon pack in the folder (a `.zip` or a folder whose name contains "photon"): a patched copy that draws the regional weather. Your original pack is not changed. |

Then pick one in **Options → Video Settings → Shader Packs**.

**When the copies are rewritten.** Each copy carries a marker file, `shaders/td_weather_patch.txt`, with a fingerprint of the mod's shader files and patch, and the world settings it was made for. A copy is rewritten when:

- the original Photon pack changes (it is newer than the copy);
- the mod's shaders or its patch change (another build of the mod);
- you join a world of another **scale** or sea level: Photon's cloud scale is set to the world's metres per block, so the copies are patched again in the background (when Auto-Install Packs is on).

Otherwise the start-up check is quick and writes nothing.

**Install / Update Now** (in the settings) runs the installer at once on a background thread, for the scale of the last world played, and shows a small notice listing what it wrote (or that everything was up to date).

**Do not share the patched Photon copies.** They contain Photon's code under [Photon's licence](https://github.com/sixthsurge/photon/blob/main/LICENSE), which allows changing it for personal use but not sharing changed copies. The mod ships none of Photon's code: it carries only its own files and edits the copy on your computer. The marker file in each copy says the same.

### Installing from the command line

The installer runs without the game:

```
java -cp terrain-diffusion-mc-<version>.jar com.github.xandergos.terraindiffusionmc.client.shader.ShaderPackInstaller <shaderpacks folder> [metres per block] [sea level]
```

Metres per block is 30 divided by the world scale (5 at scale 6, 15 at scale 2); it defaults to 5. The sea level defaults to 63; it is 63 up to scale 6, -320 at scale 7 and -656 at scale 8 (see [[Terrain and Scales]]).

## Settings

In **Mod Menu → Terrain Diffusion → Clouds & Shader Packs** (or with the settings key; see [[HUD Settings and Maps]]). All are saved in `config/terrain-diffusion-mc-client.properties`.

| Setting | Config key | Default | What it does |
|---|---|---|---|
| Weather in Shader Packs | `shader_weather` | on | Sends the regional weather to the shader pack at all. Off: packs draw their own weather. |
| Cloud Quality | `cloud_quality` | High | How finely clouds are drawn (see the table below). Lower it if the frame rate drops under heavy cloud. |
| Cloud Distance | `cloud_distance_km` | Horizon (0) | How far clouds are drawn: **Horizon**, or 10 to 300 km in steps of 10. Horizon means until the haze hides them, about 150 km, never closer than the drawn world. |
| Detailed Cloud Shadows | `cloud_shadows` | on | Cloud shadows worked out for every pixel of vanilla and Distant Horizons terrain, every cloud layer included. Off: softer shadows from the weather grid alone (cheaper). |
| Replace Pack Clouds | `cloud_replace_pack` | on | In Photon + TD Weather: the weather's clouds replace Photon's own while the regional weather is on. Off: Photon draws its own clouds (taking their cover from the weather) and the weather adds only storms, anvils and rain shafts. |
| Auto-Install Packs | `auto_patch_photon` | on | Writes the standalone pack and the patched Photon copies at start-up, and re-patches after a change of world scale. |
| Install / Update Now | (button) | | Writes them now. |

**Cloud Quality levels:**

| Level | Steps through the cloud | Steps towards the sun | Fine detail |
|---|---|---|---|
| Low | 32 | 3 | 50 % |
| Medium | 48 | 4 | 75 % |
| High (default) | 72 | 6 | 100 % |
| Ultra | 112 | 8 | 100 % |

## What you see

With a pack that reads the weather:

- **Every cloud type** from the weather at every point: fair-weather cumulus, towering congestus and cumulonimbus with anvils and overshooting tops, stratocumulus, stratus and nimbostratus, altocumulus and altostratus, cirrus and cirrostratus, and lenticular (wave) clouds over mountains in strong wind. How each type forms is on [Weather and Climate: Clouds](Weather-and-Climate#clouds).
- **Organised cloud**: cloud streets, open cells and lee-wave bands from the weather simulation.
- **Storm cells** with anvils spread downwind from the storm tops, **shelf clouds** along the gust front, **rain shafts** and virga.
- **Light**: clouds are raymarched with light scattering (a bright rim when you look towards the sun, dark thick bases under deep cloud) and shade each other.
- **Cloud shadows** moving over the ground, Distant Horizons terrain included; **darker skies** under thick cloud and storms.
- **Lightning** lights the cloud above each strike; the flash flickers over about half a second.
- **Plants and leaves sway** with the real wind speed plus gusts, and their shadows sway with them.
- Clouds reach **out to the edge of the drawn world** and fade there instead of stopping at the last chunk.

Where the cloud base and tops are:

| Height | How it is worked out |
|---|---|
| Cloud base | The lifting condensation level: about 125 m above the ground for every degree between the air temperature and the dew point where you stand, kept between 300 m and 3500 m above the ground under you. It is smoothed slowly as you travel, and starts over at once after a teleport. |
| Highest storm tops (tropopause) | 11 km at 10 °C, 150 m higher per degree warmer, kept between 8 and 16 km. |

## How the weather reaches the pack

1. Every 20 ticks the client checks whether Iris is drawing with a shader pack and **Weather in Shader Packs** is on. If so it asks the server for a weather grid reaching as far as you see (Distant Horizons' distance if it draws, else the view distance, plus a margin).
2. The server samples the weather around you on a background thread and sends two grids of 128 × 128 cells:

| Grid | Reach | Sent |
|---|---|---|
| **Near** | As far as you see, and at least **40 km** each way (storms stand on the horizon from that far); cells are a multiple of 16 blocks | Every 100 ticks (5 s) |
| **Far** | The whole simulated area, about **300 km** each way | Every 400 ticks (20 s) |

   A player who moved far (a teleport) or just asked gets new grids at the next tick.
3. Between grids the client carries each grid along with the wind, and blends each new grid in over **2 seconds** (40 ticks).
4. The grids become textures and uniforms that Iris gives to every program of the pack that declares them. Packs that do not declare them are not affected.

Players who never ask (no shader pack, no map layers) are sent no grid.

## The standalone pack

`Terrain Diffusion Weather (standalone).zip` is the mod's own pack (MIT licence, part of the mod). It draws:

- the regional weather's clouds, storm cells with anvils and shelf clouds, and rain shafts, out to the edge of the drawn world (Distant Horizons included), fading there;
- cloud shadows on the ground and plants swaying with the wind (in the terrain and the shadow pass alike);
- everything else as in vanilla (vanilla-like lighting with sun and moon shadows; the pack's own clouds are off).

It has programs for vanilla terrain (`gbuffers_terrain`, `shadow`), Distant Horizons terrain and water (`dh_terrain`, `dh_water`), and two composite passes: the clouds are raymarched at **half resolution** (`composite`) and laid over the scene with a depth-aware 3 × 3 blur (`composite1`), which costs about a quarter of a full-resolution march and hides the dither.

It has no puddles or wet ground; those are drawn by the Photon patch only.

## What the Photon patch changes

Each change is applied only if the exact spot it expects is found in Photon (once, and only once). Without the first change (the shared include) nothing else can work, and the pack is reported as "this Photon version is not supported". The file `shaders/td_weather_patch.txt` in the copy lists which changes were applied and which were not.

| # | Change | Photon file(s) |
|---|---|---|
| 1 | The weather's uniforms and functions are included everywhere | `include/global.glsl` |
| 2 | Photon's low cloud layer takes its coverage from the weather, blending into Photon's own at the edge of the weather grids (about 300 km out) | `include/sky/clouds/coverage_map.glsl` |
| 3 | The weather's clouds: all of them in place of Photon's (with **Replace Pack Clouds** on), or only the storm cells, anvils, shelf clouds and rain shafts over Photon's own | `include/sky/clouds.glsl` |
| 4 | Cloud shadows: the weather's clouds and storms darken Photon's cloud shadow map, so their shadows move over vanilla and Distant Horizons terrain | `include/lighting/cloud_shadows.glsl` |
| 5 | Light shafts stop at the weather's cloud base, and their amount follows the cloud cover over you, while the weather draws the clouds | `include/sky/crepuscular_rays.glsl`, `include/weather/clouds.glsl` |
| 6 | Wet ground and puddles that dry after the rain (see below) | `include/surface/rain_puddles.glsl`, `program/d4_deferred_shading.fsh` |
| 7 | Sky light is dimmer under thick cloud and storms | `program/d0_sky_map.vsh` |
| 8 | Photon's temperature, humidity and wind follow the weather where you stand | `include/weather/core.glsl` |
| 9 | Plants and leaves sway with the wind speed plus gusts, in the terrain and shadow passes alike | `include/vertex/displacement.glsl` |
| 10 | Clouds are drawn out to the edge of the drawn world | `include/sky/clouds/cumulus.glsl` |
| 11 | Photon's **cloud scale** and **sea level** default to the world's (metres per block, kept between 1 and 60; the world's sea level). Both remain options in Photon's menu. | `settings.glsl` |

Change 8 in numbers: while the regional weather runs, Photon's temperature is `(°C + 5) / 40` (0 at -5 °C, 1 at 35 °C), its humidity the relative humidity where you stand, and its wind the mean wind speed divided by 14 m/s (full at 14 m/s and above).

When the regional weather is not running (another world, the Nether, a server without the mod), every patched part falls back to Photon's own behaviour.

## Wet ground and puddles (Photon)

In the patched Photon, puddles no longer follow Iris' wetness (which follows the rain level and dries on a fixed timer). They follow the water the mod keeps on the ground around you:

- Rain wets surfaces within a few game minutes, then fills the hollows.
- After the rain, sun, wind and dry air dry them: wet surfaces first (the high spots first, with a damp rim left around the puddles), then the puddles, which **shrink into the deepest hollows**.
- Soaked soil and sand darken; wet stone shines.
- Only where the rain reaches: open to the sky and away from torches (Photon's own test); not on leaves.
- Snow does not wet the ground; frozen puddles are not shown (they fade out between about +1 °C and -1 °C).

How fast the ground dries in different weather is on [Weather and Climate: Wet ground and puddles](Weather-and-Climate#wet-ground-and-puddles).

## Distant Horizons

With Distant Horizons installed and drawing:

- the weather grid is requested out to Distant Horizons' render distance (in chunks × 16 blocks), if that is further than the vanilla view distance;
- clouds, storms and rain shafts reach to the edge of Distant Horizons' terrain and fade there;
- cloud shadows fall on Distant Horizons terrain (in the standalone pack and in patched Photon);
- the standalone pack has its own Distant Horizons terrain and water programs.

Distant Horizons' own shadow pass is switched off in the standalone pack.

## Without a shader pack

Without Iris (or with Weather in Shader Packs off) you get vanilla's sky, but the regional weather still drives it: the sky darkens, rain and snow fall and thunder darkens with the weather where you stand, and **vanilla clouds drift with the regional wind** at your position (10 m/s moves them about one block per second) instead of always westward. See [[Weather and Climate]].

## Troubleshooting

**I see the pack's own clouds, or vanilla's.** Check that:
1. **Weather in Shader Packs** is on;
2. you picked the `+ TD Weather` copy (or the standalone pack), not the original Photon;
3. you are in the overworld of a Terrain Diffusion world, and the server runs the mod.

**A patch step was not applied.** Open `shaders/td_weather_patch.txt` inside the copy: lines starting "not applied (anchor not found)" name the changes that did not find their spot, usually because the Photon version differs from v1.4.

**Frame rate drops under heavy cloud.** Lower **Cloud Quality**, set a **Cloud Distance**, or turn off **Detailed Cloud Shadows**.

**The copy was not updated after changing scale.** Use **Install / Update Now**, or check that **Auto-Install Packs** is on.

## For shader pack authors

Any pack can use the weather: copy `include/td/td_weather.glsl` from the standalone pack into your pack and include it in a program. It declares only its own uniforms and `td_` functions. Without the mod the uniforms are 0 and `td_active()` is false, so your pack keeps its own weather. Declare a sampler in any program that reads it; the mod binds the textures to every program that declares them, each time the program is used, so a new grid needs no reload.

### Textures

| Sampler | Format | Contents |
|---|---|---|
| `uWeatherGridTex` | RGBA32F, linear, 2 × 128 wide, 128 high | Left half the near grid, right half the far grid, one texel per cell. R: cloud density and storm intensity 0..1. G: height of the cloud tops, 0 at the cloud base, 1 at the tropopause (anvils). B: rain or snow reaching the ground (rain shafts) 0..1. A: air temperature at the ground, (°C + 40) / 80; below 0.5 it freezes. |
| `uCloudLayersTex` | RGBA32F, 6 × 128 wide | Three blocks for the near grid, then three for the far one. Block 0: low cloud form (0 heaped to 1 layered), middle-layer cover, high-layer cover, wave clouds. Block 1: anvils, cloud streets, open cells, lee waves. Block 2: wind near the ground, `0.5 + m/s / 80` (x east, z south). |
| `uCloudShapeTex`, `uCloudDetailTex` | RGBA8 3D, tiling, mipmapped | The noise the clouds are made of (made once per game on a background thread). |

### Uniforms

All positions are world block coordinates, all heights block y.

| Uniform | Meaning |
|---|---|
| `vec2 uWeatherGridOriginXZ` | North-west corner of the near grid, moving with the weather |
| `float uWeatherGridWorldSize` | Blocks the near grid spans; **0 when there is no regional weather** |
| `vec2 uWeatherFarOriginXZ` | North-west corner of the far grid |
| `float uWeatherFarWorldSize` | Blocks the far grid spans (about 600 km); 0 while there is none |
| `float uWorldScaleMetersPerBlock` | Metres per block, horizontally and vertically (5 at scale 6, 15 at scale 2) |
| `float uCloudBaseAltitudeY` | Cloud base (lifting condensation level) |
| `float uCloudTopAltitudeY` | Tropopause, the highest storm tops (8 to 16 km) |
| `float uSeaLevelY` | Sea level |
| `float uDhRenderDistanceBlocks` | How far the world is drawn: Distant Horizons' distance, else the view distance |
| `vec2 uWindVector` | Mean wind where the player is, m/s (x east, y towards world z south) |
| `float uWindGust` | How far the gust now exceeds the mean wind, m/s |
| `vec3 uLightningFlashPos` | Where the last flash lit the cloud |
| `float uLightningFlashIntensity` | Its brightness now, 0..1 |
| `float uWeatherActive` | 1 when the world runs the regional weather |
| `vec4 uWeatherHere` | Over the player: cloud (x), cloud tops (y), temperature °C (z), relative humidity 0..1 (w) |
| `vec2 uGroundWater` | Ground around the player: x how wet surfaces are 0..1, y how full the puddles are 0..1 (0 while frozen) |
| `vec2 uCloudDriftXZ` | How far the clouds have drifted (blocks), to move cloud noise with them |
| `vec2 uWindOffsetXZ` | How far the air near the ground has moved (blocks), wrapping every 4608 |
| `float uWindPhase` | Plant flutter phase in cycles, quicker in more wind, wrapping every 1000 |
| `vec2 uCloudUpperWind` | Wind at the cloud tops (m/s): cirrus streaks and anvils follow it |
| `vec4 uCloudQuality` | x raymarch steps, y light steps, z fine detail 0..1 (from the Cloud Quality setting) |
| `vec4 uCloudOptions` | x cloud shadows on the ground 0/1, y cloud distance in blocks (0: to the horizon), z noise ready 0/1, w the weather's clouds replace a patched pack's own 0/1 |

### Functions

| Function | Use |
|---|---|
| `td_active()`, `td_sample(xz)`, `td_grid_weight(xz)` | The weather at a place, and how far to trust it (edge fade) |
| `td_density(p, deep_only, detail)` | Cloud and precipitation density at a world position |
| `td_march(origin, dir, max_distance, light_dir, light_color, sky_color, deep_only, dither, steps)` | Raymarch clouds, storms and rain shafts to the terrain (pass the distance from `depthtex0` or `dhDepthTex0`) or to the edge of the drawn world |
| `td_sun_transmittance(p, light_dir, deep_only)` | Cloud shadow at a world position |
| `td_sun_transmittance_fast(p, light_dir)` | A softer, much cheaper cloud shadow from the grid alone, for vertex shaders |
| `td_ambient_dim(xz)`, `td_ambient_dim_here()` | How much the sky's light is dimmed under the clouds |
| `td_wind_displacement(p, exposure, tall_top)` | Sway of a plant or leaf vertex; call it with the same inputs in `gbuffers_terrain` and `shadow` |

The standalone pack shows each of these in use. More detail for pack authors is in `SHADERS.md` in the repository.

## Known limits

- **Shader clouds are work in progress.** The weather-to-shader link and the pack installer are stable, but the look of the clouds is still being tuned and changes between builds; a build from the tip of the development branch can have unfinished clouds.
- Only **Photon v1.4** has been tested for patching.
- The standalone pack has been exercised less than the patched Photon.
- On a server without the mod there is no regional weather; the packs draw their own.

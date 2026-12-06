# Regional weather in shader packs (Iris, Photon, Distant Horizons)

Terrain Diffusion's regional weather (clouds, storm cells, rain and snow, wind and gusts, temperature)
can be drawn by Iris shader packs: storm fronts with towering cumulonimbus and anvils, shelf clouds
along the gust front, rain shafts and virga, and moving cloud shadows on the ground. All of it reaches
out to the edge of the drawn world, Distant Horizons included, and fades out there instead of
stopping at the last chunk. Plants and leaves sway with the real wind speed and gusts, and their
shadows sway with them.

The weather is computed by the mod (in Java, on the server or in single player), not by a separate
program. The client gets a grid of it around the player and hands it to the shader pack.

## What you need

- Iris and Sodium. Iris 1.11.4 for 26.2 needs **Sodium 0.9.2**: the Sodium 0.9.4 beta refuses to
  load alongside it.
- Optional: Distant Horizons (3.4 for 26.2). The weather then reaches as far as Distant Horizons draws.
- A world with Terrain Diffusion's regional weather (any Terrain Diffusion world in the overworld).
  The server must run this mod too; on a server without it the packs draw their own weather.

## Installing

Nothing to do by hand. When the game starts with Iris installed, the mod writes into your
`shaderpacks` folder:

| File | What it is |
| --- | --- |
| `Terrain Diffusion Weather (standalone).zip` | The mod's own pack: the regional weather over vanilla-like lighting, with shadows, cloud shadows and swaying plants. Works with any other mods; a fallback for people who do not use Photon. |
| `<your Photon pack> + TD Weather.zip` | For every Photon pack in the folder: a copy patched to draw the regional weather. Your original pack is not changed. |

Then pick one in **Options → Video Settings → Shader Packs**.

The copies are rewritten when the original pack or the mod changes, and when you play a world with
another scale (Photon's cloud scale is set to the world's metres per block, see below). The settings
are in **Mod Menu → Terrain Diffusion → Clouds & Shader Packs**:

- *Weather in Shader Packs*: send the weather to the pack at all.
- *Cloud Quality*: how finely the clouds are drawn (steps through the cloud, light steps, small
  detail). Lower it if the frame rate drops under heavy cloud.
- *Cloud Distance*: how far the clouds are drawn (Horizon: to the edge of the drawn world).
- *Detailed Cloud Shadows*: shadows traced through the clouds onto the ground (and Distant Horizons
  terrain), instead of a cheaper estimate.
- *Replace Pack Clouds*: the weather draws every cloud, cumulus to cirrus, in place of the pack's
  own (on by default). Off: the pack keeps its own clouds, takes their cover from the weather, and
  the weather adds only storms, anvils and rain shafts.
- *Auto-Install Packs*: write the packs at start-up (on by default).
- *Install / Update Now*: write them now.

### Which clouds you see

The cloud types come from the weather at every point: fair-weather cumulus, towering congestus
and cumulonimbus with their anvils and overshooting tops, stratocumulus, stratus and nimbostratus,
altocumulus and altostratus, cirrus and cirrostratus, and lenticular clouds over mountains in
strong wind. They are raymarched with light scattering (a bright rim when you look towards the
sun, dark, thick bases under deep cloud) and shade each other. If you see the pack's own clouds,
or vanilla's, check that *Weather in Shader Packs* is on, that you picked the `+ TD Weather` copy
(or the standalone pack) rather than the original, and that the world is a Terrain Diffusion world
whose server runs the mod.

The patched Photon copies are for your own computer. Photon's licence allows changing it for personal
use but not sharing changed copies, so do not upload or pass them on. The mod ships none of Photon's
code; it carries only its own files and edits the copy in your folder.

### Without the game (command line)

```
java -cp terrain-diffusion-mc-<version>.jar com.github.xandergos.terraindiffusionmc.client.shader.ShaderPackInstaller <shaderpacks folder> [metres per block] [sea level]
```

Metres per block is 30 divided by the world scale (5 at scale 6, 15 at scale 2); the sea level is 63
up to scale 6, -320 at scale 7 and -656 at scale 8.

## What the Photon patch changes

Each change is applied only if its spot in Photon is found exactly; the file
`shaders/td_weather_patch.txt` in the copy lists what was applied and what was not. Tested with
Photon v1.4.

| Change | Where |
| --- | --- |
| The weather's uniforms and functions are included everywhere | `include/global.glsl` |
| Photon's low cloud layer takes its coverage from the weather (blending into Photon's own at the grid's edge) | `include/sky/clouds/coverage_map.glsl` |
| Storm cells, anvils, shelf clouds and rain shafts, raymarched as one more cloud layer | `include/sky/clouds.glsl` |
| Storms darken the cloud shadow map, so their shadows move over vanilla and Distant Horizons terrain | `include/lighting/cloud_shadows.glsl` |
| Sky light is dimmer under thick cloud and storms | `program/d0_sky_map.vsh` |
| Photon's temperature, humidity and wind follow the weather | `include/weather/core.glsl` |
| Plants and leaves sway with the wind speed plus gusts, in the terrain and the shadow pass alike | `include/vertex/displacement.glsl` |
| Low clouds are drawn out to the edge of the drawn world | `include/sky/clouds/cumulus.glsl` |
| Cloud scale and sea level default to the world's | `settings.glsl` (both remain options in Photon's menu) |

## For shader pack authors

Any pack can use the weather: copy `include/td/td_weather.glsl` from the standalone pack into your
pack and include it in a program. It declares only its own uniforms and `td_` functions. Without the
mod the uniforms are 0 and `td_active()` is false, so your pack keeps its own weather.

### The texture

`uniform sampler2D uWeatherGridTex` — RGBA32F, one texel per grid cell (128 × 128), linear filtering:

| Channel | Meaning |
| --- | --- |
| R | cloud density and storm intensity, 0..1 |
| G | height of the cloud tops: 0 at `uCloudBaseAltitudeY`, 1 at `uCloudTopAltitudeY` (anvils) |
| B | rain or snow reaching the ground (rain shafts), 0..1 |
| A | air temperature at the ground, (°C + 40) / 80; below 0.5 it is freezing |

It covers the square from `uWeatherGridOriginXZ` to `uWeatherGridOriginXZ + uWeatherGridWorldSize`
(world block coordinates), moves with the weather between updates and blends into each new grid over
two seconds. It reaches at least 40 km from the player (further if the world is drawn further), so
distant storms stand on the horizon; fade out towards its edge (`td_grid_weight`, `td_cloud_reach`).

### Uniforms

All positions are world block coordinates, all heights block y.

| Uniform | Meaning |
| --- | --- |
| `vec2 uWeatherGridOriginXZ` | north-west corner of the texture |
| `float uWeatherGridWorldSize` | blocks the texture spans; **0 when there is no regional weather** |
| `float uWorldScaleMetersPerBlock` | metres per block, horizontally and vertically (5 at scale 6, 15 at scale 2) |
| `float uCloudBaseAltitudeY` | cloud base: the lifting condensation level, from the temperature and humidity |
| `float uCloudTopAltitudeY` | tropopause, the highest storm tops (8–16 km, higher in warm air) |
| `float uSeaLevelY` | sea level |
| `float uDhRenderDistanceBlocks` | how far the world is drawn: Distant Horizons' distance, else the view distance |
| `vec2 uWindVector` | mean wind where the player is, m/s (x towards east, y towards south) |
| `float uWindGust` | how far the gust now exceeds the mean wind, m/s |
| `vec3 uLightningFlashPos` | where the last lightning flash lit the cloud |
| `float uLightningFlashIntensity` | its brightness now, 0..1 (flickers over about half a second) |
| `float uWeatherActive` | 1 when the world runs the regional weather |
| `vec4 uWeatherHere` | over the player: cloud (R), cloud tops (G), temperature °C, relative humidity 0..1 |
| `vec2 uCloudDriftXZ` | how far the clouds have drifted (blocks), to move cloud noise with them |
| `vec2 uWindOffsetXZ` | how far the air near the ground has moved (blocks), wrapping every 4608 |
| `float uWindPhase` | flutter phase in cycles, quicker in more wind, wrapping every 1000 |

### Functions

| Function | Use |
| --- | --- |
| `td_active()`, `td_sample(xz)`, `td_grid_weight(xz)` | the weather at a place, and how far to trust it (edge fade) |
| `td_density(p, deep_only, detail)` | cloud and precipitation density at a world position |
| `td_march(origin, dir, max_distance, light_dir, light_color, sky_color, deep_only, dither, steps)` | raymarch clouds, storms and rain shafts to the terrain (pass the distance from `depthtex0` or `dhDepthTex0`) or to the edge of the drawn world |
| `td_sun_transmittance(p, light_dir, deep_only)` | cloud shadow at a world position |
| `td_sun_transmittance_fast(p, light_dir)` | a softer, much cheaper cloud shadow from the grid alone, for vertex shaders |
| `td_ambient_dim(xz)`, `td_ambient_dim_here()` | how much the sky's light is dimmed under the clouds |
| `td_wind_displacement(p, exposure, tall_top)` | sway of a plant or leaf vertex; call it with the same inputs in `gbuffers_terrain` and `shadow` |

The standalone pack (`gbuffers_terrain`, `shadow`, `dh_terrain`, `composite`, `composite1`) shows each
of these in use. It raymarches the clouds at half resolution into `colortex1` (`composite`) and lays
them over the scene with a depth-aware 3 × 3 blur (`composite1`), which costs about a quarter of a
full-resolution march and hides the dither.

Declare the sampler in any program that reads it; the mod binds the texture to every program that
declares `uWeatherGridTex`.

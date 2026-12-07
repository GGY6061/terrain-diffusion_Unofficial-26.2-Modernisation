# HUD, Settings and Maps

This page covers everything you see and set on your own screen: the **weather display**, the **calendar**, the **settings screen** (Mod Menu) with every option, the **key binds**, the **configuration files** with every key and its default, the **JourneyMap weather layers**, the **terrain explorer** (`/td-explore`) and the `/td-weather` report.

How the numbers on the display are worked out is on [[Weather and Climate]]; the cloud and shader options are explained in more depth on [[Shaders and Photon]].

**Contents**
- [Weather display](#weather-display)
- [Calendar](#calendar)
- [The settings screen](#the-settings-screen)
- [Key binds](#key-binds)
- [Client settings file](#client-settings-file-terrain-diffusion-mc-clientproperties)
- [Main configuration file](#main-configuration-file-terrain-diffusion-mcproperties)
- [JourneyMap weather layers](#journeymap-weather-layers)
- [Terrain explorer (/td-explore)](#terrain-explorer-td-explore)
- [Commands](#commands)

---

## Weather display

A small panel showing the weather **where you stand**:

```
 |   21.4°C   ◆ 64%
 |   ➚ SW 14 km/h
 O   gusts 22 km/h
```

| Part | What it shows |
|---|---|
| **Thermometer** | A small thermometer filled from -30 °C (empty) to 45 °C (full), coloured by temperature: violet in deep cold, blue to 0 °C, then green, yellow, orange and red in great heat |
| **Temperature** | The air temperature at your eye height, one decimal, in °C or °F |
| **Humidity** | A blue droplet and the relative humidity in percent |
| **Wind arrow** | Points the way the wind blows. *Follows view* (default): up means the wind is at your back. *North up*: like a map. A small ring instead when the air is calm. |
| **Wind** | The compass point the wind comes **from** (N, NE, E, SE, S, SW, W, NW) and its speed, gusts included. Shows **Calm** when the mean wind is under 0.3 m/s and the shown speed under 0.5 m/s. |
| **Gusts** | "gusts ..." in grey: the strongest gust of the last **10 seconds** |

The speed and gust readings change twice a second, not every frame, so they stay readable.

**When it shows.** Only while the server reports regional weather, which means the overworld of a Terrain Diffusion world, with the mod on the server and `weather.regional=true`. If no report has come for 5 seconds (100 ticks) it hides itself. It is also hidden with **F1** and when switched off in the settings or with its key.

**Where it sits.** Left of the hotbar by default, leaving room for the off-hand slot or the attack indicator. Beside the hotbar, it moves to the other side when the window is too narrow, or to the top-left corner if neither side fits. In a corner it stays 2 pixels from the edges.

**Wind units:**

| Unit | Example | Notes |
|---|---|---|
| km/h (default) | `14 km/h` | rounded |
| m/s | `3.5 m/s` | one decimal under 10 m/s |
| mph | `9 mph` | |
| knots | `7 kn` | |
| Beaufort | `Bft 4` | Beaufort number from 0 to 12 |

Beaufort numbers start at these speeds (m/s): 1 at 0.5, 2 at 1.5, 3 at 3.3, 4 at 5.5, 5 at 7.9, 6 at 10.7, 7 at 13.8, 8 at 17.1, 9 at 20.7, 10 at 24.4, 11 at 28.4, 12 at 32.6.

## Calendar

A small date in a top corner, for example **14 Mar, Year 1**.

- Day 0 of the world is the **1st of its start month, Year 1**. The start month is chosen on the world-creation screen (**Terrain Settings**, **Start month**, January by default). Worlds made before the option, and new worlds on a dedicated server, start in January. Every game day counts, sleeping through the night included.
- A year has **365 days**, months have their usual lengths, and there are no leap years.
- The date changes at 06:00 on the game clock (every 24,000 ticks of the overworld clock).
- It is shown in **every world**, whatever the world type, unless switched off. It is hidden with F1.
- It sits top left (default) or top right. When the weather display is in the same top corner, the calendar goes just below it.
- It uses the weather display's **Size** and **Backdrop** settings too.

### Changing the date: `/td-date`

- `/td-date` shows today's date (anyone can use it).
- `/td-date month <month>` makes today the 1st of that month; `/td-date set <day> <month>` makes today that date. Operators only (permission level 2).
- Months are written `january`..`december`, `jan`..`dec` or `1`..`12`; full names tab-complete. A day past the end of the month (31 April) is refused.
- The date stays in the **current year**, so an earlier month moves the calendar **back** (in December, `/td-date month january` goes back 334 days to 1 January of the same year). The command says how many days the date moved. Going back can put the world's first day before 1 January of Year 1; that only shows if the vanilla clock is later set back past it with `/time set`, as **Year 0** (or earlier).
- Only the calendar moves. The time of day and the vanilla world clock stay as they are, so local difficulty and other vanilla day counts are not affected. The new date is saved with the world and sent to every player; the seasons follow it.

The seasons (temperature, rain, snow) follow this calendar, so the start month and `/td-date` change them too (see [[Weather and Climate]]).

## The settings screen

Open **Terrain Diffusion Settings**:

- from **Mod Menu**: the mod is listed as **terrain-diffusion-mc**; click **Configure**;
- or with the key bind **Open Terrain Diffusion settings** (unbound by default, see [Key binds](#key-binds)).

The first page has a button for each of five pages. Every change takes effect at once and is saved straight away to `config/terrain-diffusion-mc-client.properties`. These settings belong to your game only; they do not change the world or the server.

### Weather Display

| Setting | Values | Default | Notes |
|---|---|---|---|
| Weather display | on / off | on | The whole display |
| Position | Left of hotbar, Right of hotbar, Top left, Top right, Bottom left, Bottom right | Left of hotbar | See *Where it sits* above |
| Size | 50 % to 200 % in steps of 25 % | 100 % | Relative to the GUI scale |
| Backdrop | 0 % to 100 % in steps of 5 % | 35 % | Darkness of the panel behind the text; 0 % shows the text alone |
| Wind arrow | Follows view, North up | Follows view | |
| Temperature | °C, °F | °C | Also used by the JourneyMap layers |
| Wind speed | km/h, m/s, mph, knots, Beaufort | km/h | Also used by the JourneyMap readout |
| Thermometer | on / off | on | |
| Humidity | on / off | on | |
| Gusts | on / off | on | The gust line under the wind |

### Calendar

| Setting | Values | Default |
|---|---|---|
| Calendar | on / off | on |
| Position | Top left, Top right | Top left |

### Wind Sounds

| Setting | Values | Default | Notes |
|---|---|---|---|
| Wind sounds | on / off | on | The wind where you stand, with leaves, grass and blowing sand or snow; silent in calm and light air |
| Wind | 0 % to 200 % in steps of 5 % | 100 % | Loudness of the wind itself (breeze to gale) and of the gust swells |
| Gust swells | on / off | on | A rising rush of air at the onset of each gust |
| Leaves & grass | 0 % to 200 % in steps of 5 % | 100 % | Rustling leaves and whistling grass |
| Blowing sand | 0 % to 200 % in steps of 5 % | 100 % | Hiss of blowing sand or dry snow in strong wind |

All of these sit on top of the vanilla **Weather** slider in Music & Sounds: nothing plays when Weather or Master is at 0. How the sounds work is on [Weather and Climate: Wind sounds](Weather-and-Climate#wind-sounds).

### Clouds & Shader Packs

| Setting | Values | Default |
|---|---|---|
| Weather in Shader Packs | on / off | on |
| Cloud Quality | Low, Medium, High, Ultra | High |
| Cloud Distance | Horizon, or 10 to 300 km in steps of 10 | Horizon |
| Detailed Cloud Shadows | on / off | on |
| Replace Pack Clouds | on / off | on |
| Auto-Install Packs | on / off | on |
| Install / Update Now | button | |

These only matter with Iris; each is explained on [Shaders and Photon: Settings](Shaders-and-Photon#settings).

### Map (JourneyMap)

| Setting | Values | Default | Notes |
|---|---|---|---|
| Map Colours | None, Temperature, Precipitation | None | The same as the Temperature and Rain and snow buttons on the map |
| Wind Arrows | on / off | off | The same as the Wind button on the map |
| Colour Opacity | 10 % to 100 % in steps of 5 % | 55 % | How strongly the colours cover the map |

## Key binds

In **Options → Controls → Key Binds → Terrain Diffusion**. Both are **unbound** by default.

| Key bind | What it does |
|---|---|
| Show/hide weather display | Switches the weather display on or off (the same as the *Weather display* setting) |
| Open Terrain Diffusion settings | Opens the settings screen, with or without Mod Menu |

## Client settings file (`terrain-diffusion-mc-client.properties`)

`config/terrain-diffusion-mc-client.properties` holds the settings above. It is written the first time you change a setting. You can edit it with the game closed; a value it cannot read falls back to the default, and numbers outside their range are clamped.

| Key | Values | Default |
|---|---|---|
| `weather_display` | `true`, `false` | `true` |
| `hud_position` | `left_of_hotbar`, `right_of_hotbar`, `top_left`, `top_right`, `bottom_left`, `bottom_right` | `left_of_hotbar` |
| `hud_scale` | 50 to 200 (percent) | `100` |
| `hud_background` | 0 to 100 (percent) | `35` |
| `wind_arrow` | `view`, `north` | `view` |
| `temperature_unit` | `celsius`, `fahrenheit` | `celsius` |
| `wind_unit` | `kmh`, `ms`, `mph`, `knots`, `beaufort` | `kmh` |
| `hud_thermometer` | `true`, `false` | `true` |
| `hud_humidity` | `true`, `false` | `true` |
| `hud_gusts` | `true`, `false` | `true` |
| `calendar` | `true`, `false` | `true` |
| `calendar_position` | `top_left`, `top_right` | `top_left` |
| `wind_sounds` | `true`, `false` | `true` |
| `wind_volume` | 0 to 200 (percent) | `100` |
| `gust_swells` | `true`, `false` | `true` |
| `foliage_volume` | 0 to 200 (percent) | `100` |
| `sand_volume` | 0 to 200 (percent) | `100` |
| `shader_weather` | `true`, `false` | `true` |
| `cloud_quality` | `low`, `medium`, `high`, `ultra` | `high` |
| `cloud_distance_km` | `0` (to the horizon) or 10 to 300 | `0` |
| `cloud_shadows` | `true`, `false` | `true` |
| `cloud_replace_pack` | `true`, `false` | `true` |
| `auto_patch_photon` | `true`, `false` | `true` |
| `map_fill` | `none`, `temperature`, `precipitation` | `none` |
| `map_wind` | `true`, `false` | `false` |
| `map_opacity` | 10 to 100 (percent) | `55` |
| `pack_scale` | metres per block, 0.5 to 60 | `5` |
| `pack_sea_level` | block y | `63` |

`pack_scale` and `pack_sea_level` are not settings: the mod records there the world scale and sea level the Photon copies were last patched for, and updates them itself when you join a world of another scale.

## Main configuration file (`terrain-diffusion-mc.properties`)

`config/terrain-diffusion-mc.properties` is created on the first launch. It holds the settings of the mod itself (terrain generation and the weather), which on a server are the server's.

| Key | Default in the file | What it does |
|---|---|---|
| `inference.device` | `gpu` | `cpu`, `gpu` or `auto` (try the GPU first, then fall back to the CPU). `gpu` uses DirectML on the Windows build and CUDA on the CUDA build; the CPU build always uses `auto`. |
| `inference.offload_models` | `false` | `true` offloads inactive models from video memory so only one is on the GPU at a time (keeps peak VRAM to 1.5-2 GB). On the Windows build re-creating a session after offloading can fail ("no GPU provider available"), so keep it `false` if you have the memory. (A key missing from your file takes the value of the file bundled with the mod, shown here.) |
| `validate_model` | `true` | Checks the SHA-256 of model files already in `.minecraft/terrain-diffusion-models`. `false` allows your own models without hash checks. |
| `explorer.port` | `19801` | Port of the terrain explorer web page (`/td-explore`) |
| `tile_size` | `256` | Side of a terrain generation region in blocks; must be a power of 2 (128, 256, 512, 1024...). Larger: more chunks per second; smaller: more responsive. An invalid value falls back to 256. |
| `spawn_search.initial_size` | `16` | Spawn search: starts with a square this many coarse pixels wide around (0, 0)... |
| `spawn_search.max_size` | `128` | ...and grows by 8 each try up to this size, looking for land |
| `weather.regional` | `true` | Regional weather in Terrain Diffusion worlds. `false`: vanilla's single world-wide weather (no weather display, no shader weather, no map layers). |
| `worldgen.ground_decorations` | `true` | Ground decorations (pebbles, rocks, boulders, sticks, pinecones, shells, driftwood, bones) in new chunks of worlds created with this version or later; `false` stops placing them in chunks generated from now on. See [[Ground Decorations]]. |

Keys read by the code but **not** in the file, for weather work still in development. On this branch they have **no effect**:

| Key | Default |
|---|---|
| `weather.physics` | `legacy` |
| `weather.micro` | `off` |
| `weather.fine` | `off` |
| `weather.sim.radiusKm` | `300` |
| `weather.calibration` | `offline` |
| `weather.debug.perf` | `false` |

World options (scale, rivers, azonal biome switches) are not in either file: they are chosen when you create the world and saved in it. See [[Terrain and Scales]] and [[Biome Selection]].

## JourneyMap weather layers

With [JourneyMap](https://modrinth.com/mod/journeymap) installed (tested with 6.0.11), the **full-screen map** gets three buttons on the left, in a column just right of JourneyMap's zoom buttons:

| Button | What it does |
|---|---|
| **Temperature** | Colours the map by the air temperature |
| **Rain and snow** | Colours where it rains or snows now, and how hard |
| **Wind** | Draws arrows the way the wind blows, longer and redder in stronger wind |

Temperature and Rain and snow are one at a time (clicking the lit one switches it off); Wind can be added to either. The buttons and the Map page of the settings change the same settings.

**Temperature colours** (in your temperature unit on the legend):

| °C | -30 | -15 | -5 | 0 | 5 | 12 | 20 | 27 | 34 | 42 |
|---|---|---|---|---|---|---|---|---|---|---|
| Colour | violet | deep blue | blue | pale blue | mint | green | yellow | orange | red-orange | dark red |

**Rain and snow colours** work like a weather radar. Light blue, green, dark green, yellow, orange, red as the rain grows heavier (from rain level 0.04 to 0.8); snow (where it is below about 0.5 °C) in pale blues to violet instead. Thunderstorms (thunder level above 0.3) are tinted magenta. Dry places stay clear.

**Wind arrows** stand on a lattice fixed to the world (about 14 across the view), so they do not crawl as you drag the map. Their colour is white up to 6 m/s, then yellow (11), orange (17) and red (25 m/s and more), and they grow longer up to 22 m/s. Calm air (under 0.7 m/s) shows a small ring.

**The panel** in the bottom right shows the legend of the colour layer and the weather **under the mouse**:
1. the temperature;
2. the wind ("Wind 14 km/h from SW") or "Calm";
3. the sky: Thunderstorm; Light rain or snow, Rain or Snow, Heavy rain or snow; or, when dry, Clear, Partly cloudy, Cloudy or Overcast.

**Detail and reach.** The layers come from the same weather grids the shader packs get: fine detail within about **40 km** of you, coarser out to about **300 km**, fading out at the edge. They move with the weather; new weather redraws them at most every 8 seconds, and moving or zooming the map redraws them at once. They are drawn in the overworld only, and only while a layer is switched on. Like everything else on this page, they need the mod on the server and regional weather running.

## Terrain explorer (`/td-explore`)

`/td-explore` prints a clickable link (by default `http://localhost:19801`, see `explorer.port`) to an interactive map of the world in your browser. Use it to scout continents, mountains, islands and climates before travelling.

| Part | What it does |
|---|---|
| **Overview map** | The whole region around the origin at coarse resolution. **Zoom In** / **Zoom Out** and the arrow buttons move it. Click it to open the detail view there. |
| **Detail map** | A close view. Views: **Relief** (default), **Elevation**, **Temperature**, **Biomes**. The arrow buttons pan it. |
| **Biomes view** | The biome map with hillshading, a legend sorted by area, and the biome name under the mouse. The world's azonal biome switches are respected. |
| **Rivers** checkbox | Rivers and lakes drawn as the game carves them (on by default; hidden when the world has rivers switched off) |
| **Climate filter** | Sliders for elevation (m), temperature (°), temperature variation (T std), precipitation and precipitation variation (P CV). Switch the filter on with its checkbox; places outside the chosen ranges are dimmed on the overview. **Load Stats for Sliders** sets each slider's range to the lowest and highest values in the area the overview shows. |
| **Coordinate Helper** | Shows how many metres one block is and a scale bar; click the detail map to get the block x and z there and a `/tp x ~ z` command you can click to copy |
| **Live players** | Markers with heading arrows for the players in the world, refreshed every 2 seconds; **Find me** centres both maps on you |
| **Seed** | The world's seed is shown; it cannot be changed while a world is open |

The explorer runs inside the game (or server) and only while it is running.

## Commands

| Command | What it does |
|---|---|
| `/td-explore` | Prints the link to the terrain explorer |
| `/td-weather` | Reports the weather where it is run: temperature and how far from the usual, humidity, rain, thunder and cloud levels, the local wind (speed, the direction it comes from, gustiness, "(under cover)" or "(enclosed)") and the regional wind. Only in a Terrain Diffusion overworld with `weather.regional=true`. Details on [Weather and Climate](Weather-and-Climate#the-weather-and-td-weather-commands). |
| `/weather clear\|rain\|thunder` | Vanilla; overrides the regional weather everywhere for its duration |

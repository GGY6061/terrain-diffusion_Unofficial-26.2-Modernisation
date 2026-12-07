# Terrain Diffusion for Minecraft 26.2 (Fabric), unofficial modernisation fork

> **This is an unofficial fork.** It is not the official Terrain Diffusion mod and is not supported by its author.
> The official mod, its releases and its issue tracker are at
> [xandergos/terrain-diffusion-mc](https://github.com/xandergos/terrain-diffusion-mc)
> ([Modrinth](https://modrinth.com/mod/terrain-diffusion)); the builds there are for Minecraft 1.21.x and do not run on 26.2.
> Please do not report problems with this fork to the upstream project.

**The research behind Terrain Diffusion has been accepted to SIGGRAPH 2026, the world's premier graphics conference: it
was peer reviewed and recognised as a significant contribution to the field.**

Terrain Diffusion generates whole Minecraft worlds (continents, mountain ranges, coasts, climate) with
a diffusion model, [Terrain Diffusion](https://github.com/xandergos/terrain-diffusion), running on your GPU or CPU.

This fork builds on [GGY6061's Minecraft 26.2 port](https://github.com/GGY6061/terrain-diffusion_Unofficial-26.2-Modernisation)
of the mod (Fabric, Mojang names, Java 25) and **adds a large set of new features** on top: 162 climate-driven biomes,
geology and ores, a river and lake network, regional weather with wind, a weather display, calendar and wind sounds,
weather drawn by shader packs, JourneyMap weather layers, world scales 7 and 8, and many generation fixes.

All the code added on top of the 26.2 port was written by an AI coding assistant (Claude Code). See
[AI-assisted development](#ai-assisted-development). The fork was inspired by the **Still Life** mod and, to some
extent, by **FT's Geology** mod (see [Credits](#credits-and-licence)).

## Showcase

<table>
<tr>
<td><img src="docs/screenshots/savanna-woodland.webp" alt="Savanna woodland with flat-topped trees under drifting cumulus"></td>
<td><img src="docs/screenshots/rainforest-river.webp" alt="A river winding through tall tropical rainforest"></td>
</tr>
<tr>
<td><img src="docs/screenshots/flowering-scrub.webp" alt="Flowering shrubland with baobabs on the horizon"></td>
<td><img src="docs/screenshots/baobab-savanna.webp" alt="Baobabs rising above dense thorn scrub"></td>
</tr>
<tr>
<td><img src="docs/screenshots/forest-valley.webp" alt="A forested valley with streams and a pale limestone plateau"></td>
<td><img src="docs/screenshots/mountain-valley.webp" alt="A mountain valley with layered red and white rock"></td>
</tr>
</table>

*In-game screenshots of this fork, with Iris and the patched Photon shader pack.*

**Real-time, local weather in Photon.** The mod patches Photon so that its sky draws the mod's own regional weather
simulation instead of Photon's generic clouds: individual, non-repeating cloud formations (fair-weather cumulus,
stratus and stratocumulus decks, cirrus, storm towers and anvils) placed where the simulation has them, moving with
its wind as weather systems and rain bands pass over, with shadows on the ground and rain only where it falls. See
[Weather in shader packs](#weather-in-shader-packs-iris-photon-distant-horizons-fork-client-experimental-look).

**Weather on the JourneyMap map.** With JourneyMap installed, the full-screen map shows the simulated weather around
you as layers (temperature, rain and snow, wind arrows), so you can see fronts and rain bands coming before they
arrive. See [JourneyMap weather layers](#journeymap-weather-layers-fork-client).

### Built in, no extra mods needed

Many things that usually take a separate mod each come with this fork:

| Usually a separate mod | Built in here |
|---|---|
| Steep surfaces / rocky slopes | Scree and bare rock on steep slopes, with thresholds per biome group and the biome's own rock; moss on forest cliffs; no trees on bare rock |
| Biome overhaul | 162 climate-driven biomes (60 biomes, 21 transitions, 81 real-world regional variants) with 16 new tree species, matching structures and mobs |
| Realistic rivers and lakes | A drainage network from springs to deltas and estuaries, meanders, braids, gravel bars, dressed beds, lakes filled to their rim |
| Flowing water currents | River current that carries swimmers, boats, items and mobs downstream |
| Geology and realistic ores | Rock strata by geological province, folded and tilted, with crystalline mountain cores, granite domes, veins and kimberlite pipes; ores in their real host rocks |
| Cave and lava fixes | Caves and lava stay underground (except karst, lava tubes and geothermal fields); springs no longer pour out of cliffs |
| Dynamic / regional weather | Local rain, snow and storms that move with the wind across a 300 km simulation; rain shadows; a moving snow line |
| Local wind | Wind sheltered by hills, walls and trees, channelled by valleys, stronger on summits, with gusts |
| Weather and temperature HUD | Thermometer, humidity, wind direction, speed and gusts, in your choice of units |
| Calendar | A 365-day calendar HUD |
| Ambient wind sounds | Synthesized wind, gusts, rustling leaves, grass, sand and snow, muffled under cover |
| Shader weather | Photon's sky drawing the local weather and its clouds (patched automatically) |
| Map weather overlay | Temperature, rain/snow and wind layers on the JourneyMap map |
| Denser, natural forests | Tree density recalibrated per biome (closed forests have 80-93 % canopy) |

**Contents:** [Requirements](#requirements) ·
[Showcase](#showcase) · [Which build?](#which-build-should-i-use) · [Installation](#installation) · [Features](#features) ·
[Settings and commands](#settings-and-commands) · [Known limitations](#known-limitations-and-experimental-features) ·
[Common issues](#common-issues) · [Building](#building-from-source) · [AI-assisted development](#ai-assisted-development) ·
[Credits and licence](#credits-and-licence)

Other documents:
- [BIOMES.md](BIOMES.md): every biome and variant, how a biome is chosen, steep ground, geology and ores, tree density,
  structures and mobs
- [SHADERS.md](SHADERS.md): the weather in shader packs (Iris, Photon, Distant Horizons), and the interface for pack authors
- [CUDA_INSTALL.md](CUDA_INSTALL.md): CUDA and cuDNN set-up for the `-cuda` build (Windows and Linux)
- [PATCH_NOTES.md](PATCH_NOTES.md): the 1.21.11 to 26.2 port, change by change
- [CONTRIBUTORS.md](CONTRIBUTORS.md)

---

## Requirements

| | Version |
|---|---|
| **Minecraft** | **26.2** (Java Edition) only |
| **Fabric Loader** | 0.19.3 or newer |
| **Fabric API** | 0.152.2+26.2 or newer for 26.2 ([Modrinth](https://modrinth.com/mod/fabric-api)), **required** |
| **Java** | **25** or newer (Minecraft 26.x requires it) |
| RAM | about 2.5 GB for the models on top of Minecraft's usual needs (you may need to raise Minecraft's memory allocation) |
| VRAM | about 1.5 to 2.5 GB on GPU builds (see `inference.offload_models` below) |
| Disk / network | the models (about 2.3 GB) are downloaded on the first launch, so start the game online at least once |

A GPU is strongly recommended (Windows with any modern GPU, or an NVIDIA GPU with the CUDA build). The CPU build
works but generates terrain very slowly, except on Apple Silicon Macs, where it uses CoreML.

### Optional mods

None of these are needed; each one adds something when it is installed. The mod is compiled against the APIs of Iris,
Distant Horizons and JourneyMap only, and bundles none of these mods.

| Mod | Tested version (26.2) | What it adds |
|---|---|---|
| [Mod Menu](https://modrinth.com/mod/modmenu) | any for 26.2 | A **Configure** button that opens the Terrain Diffusion settings (the settings are also reachable with a key bind) |
| [Iris](https://modrinth.com/mod/iris) + [Sodium](https://modrinth.com/mod/sodium) | Iris 1.11.4, **Sodium 0.9.2** (the 0.9.4 beta refuses to load with this Iris) | The regional weather drawn by shader packs: clouds, storms, rain shafts, cloud shadows, swaying plants |
| [Photon](https://modrinth.com/shader/photon-shader) shader pack | v1.4 | The mod writes a patched copy of it that draws the weather (see [SHADERS.md](SHADERS.md)) |
| [Distant Horizons](https://modrinth.com/mod/distanthorizons) | 3.4 | Clouds and weather reach as far as Distant Horizons draws, with cloud shadows on its terrain |
| [JourneyMap](https://modrinth.com/mod/journeymap) | 6.0.11 | Temperature, rain/snow and wind layers on the full-screen map |
| Ambient sound mods (e.g. AmbientSounds, Atmosfera) | any | No code link: every biome carries the shared `c:` convention tags, so these mods pick fitting sounds |

C2ME: a crash at chunk edges first seen under C2ME was fixed; compatibility with it is otherwise untested.

## Which build should I use?

| Build | Supports | Set-up required |
|---|---|---|
| **Windows** (DirectML, recommended) | Windows with any modern GPU | None |
| **CUDA** | NVIDIA GPUs on Windows or Linux | [CUDA 12 + cuDNN 9](CUDA_INSTALL.md) |
| **CPU** | Everything else; uses CoreML on Apple Silicon Macs | None |

**The CPU build is slow unless you are on macOS.** Use the CUDA build if you are on Linux with an NVIDIA GPU, or have
an NVIDIA GPU on Windows and prefer CUDA (it may be faster). Jars are named
`terrain-diffusion-mc-<version>-<build>+26.2.jar`.

## Installation

1. Install Fabric Loader for Minecraft 26.2 and put Fabric API in your `mods/` folder. Make sure the game runs on Java 25.
2. Get the mod jar for your build from this repository's
   [Releases](https://github.com/SubClocker/terrain-diffusion_Unofficial-26.2-Modernisation/releases) page if one is
   published there (none is yet), or build it yourself (see [Building from source](#building-from-source)). Put it in
   `mods/`. **If you use the CUDA build**, first follow [CUDA_INSTALL.md](CUDA_INSTALL.md).
3. Optionally add the [optional mods](#optional-mods).
4. **Upgrading from a 1.21.x version of the mod:** delete `config/terrain-diffusion-mc.properties` before the first launch.
   Old config files have `inference.offload_models=true`, which can make the DirectML build fail.
5. Launch Minecraft online at least once, so the models (about 2.3 GB) can be downloaded.
6. Create a world and choose the **Terrain Diffusion** world type. Click **Customize** to open **Terrain Settings**
   (world scale, rivers, continent size, start month, azonal biomes; see [World creation options](#world-creation-options)).
7. The mod looks for a land spawn near the world origin. If the area around (0, 0) is all ocean this can take a moment.
   Use `/td-explore` to scout the world.

### Existing worlds

- Worlds created with the 1.21.x mod cannot be opened on 26.2 (Minecraft changed its saved-data format).
- **Worlds created with the 26.2 port without these features** (the `master` branch, which has vanilla biomes and no
  rivers), **or with builds of this fork from before 6 December 2026, will not match**: chunks generated from now on
  get the new biomes, surface, geology and rivers, next to old chunks that have none of them. Scale 6 worlds also get a
  taller build height. Start a new world.
- Updating the mod can also change biomes, rock, ores, trees and other decorations in worlds created with this fork;
  see [Terrain versions and existing worlds](#terrain-versions-and-existing-worlds).

---

## Features

Everything here applies to the Terrain Diffusion world type in the overworld, unless it says otherwise. Features marked
*(fork)* were added by this fork; the rest come from the original mod.

### Terrain from a diffusion model
The model produces elevation and four climate variables (temperature, temperature seasonality, precipitation,
precipitation seasonality) for an effectively endless world, at a real-world scale you choose. The world is
generated in tiles on the GPU (or CPU) as you explore.

*(fork)* Changes to how the terrain is turned into blocks:
- **Smooth coastlines**: bicubic upsampling and a slightly smoothed shoreline instead of staircase coasts; cliffs keep
  their height.
- **Identical terrain in every session** of the same world (before, terrain could differ after a restart, because the
  tile cache and early stronghold lookups did not always see the world's scale and seed).
- **Terrain versions**: each world records the terrain version it was created with. The terrain shape (coastlines) and
  the rivers follow that version, so they stay the same when you update the mod. Biomes, rock, ores, trees and other
  decorations are not versioned (see [Terrain versions](#terrain-versions-and-existing-worlds)).

### World scales 1 to 8
One block represents 30 / scale metres. Scale 2 is the default and a good balance; scale 1 gives smaller, compressed
worlds. Lower scales run the model more often (more GPU load); higher scales make the world taller (more CPU load).
Most modern GPUs are held back by the CPU around scale 2 or 3.

| Scale | Metres per block | Sea level | World height (Y) |
|---|---|---|---|
| 1 | 30 | 63 | -64 to 399 |
| 2 (default) | 15 | 63 | -64 to 735 |
| 3 | 10 | 63 | -64 to 1071 |
| 4 | 7.5 | 63 | -64 to 1407 |
| 5 | 6 | 63 | -64 to 1743 |
| 6 | 5 | 63 | -64 to 2031 |
| 7 *(fork, experimental)* | 4.29 | **-320** | -448 to 2031 |
| 8 *(fork, experimental)* | 3.75 | **-656** | -784 to 2031 |

*(fork)* **Scales 7 and 8** lower the sea level so about 10 km of relief still fits under Minecraft's build limit. To
make that work, ores, caves, deepslate and deep structures keep their depth below the sea, water fills only up to the
sea (lava only at the very bottom), ocean monuments move down with the sea, and the dark lower sky follows the sea
level. Scale 6 now uses the full build height with a soft cap near the top.

### Biomes *(fork)*
Terrain Diffusion worlds use **none of Minecraft's vanilla overworld biomes**. Every column gets one of **162 biomes**:
- **60 biomes** in 11 groups: Mediterranean & shrublands, temperate rainforests, steppes, deserts, forests, plains,
  tundras, savannas, wetlands, polar & ice, and azonal & geological;
- **21 transitional biomes**: seas, coral reefs, beaches, sea cliffs, scree, glaciers, timberline belts and zone-blending
  forests and grasslands, so neighbouring zones blend instead of meeting at a hard edge;
- **81 regional variants**, one per biome, each a real landscape (Joshua tree woodland, kauri forest, burned taiga,
  baobab savanna, giant sequoia grove, ...), with 16 new tree species.

The biome is chosen from the model's climate, the landform (slope, ridge or valley, relief, nearness to the sea),
geological provinces and floristic realms, and was calibrated against real model output. Wetlands only form on flat low
ground, riparian forest follows rivers, salt flats sit on the floors of closed basins. Vanilla's cooling with altitude is
switched off for these biomes because the model's climate already includes it.

Biomes bring the right **structures and mobs**: matching village styles, desert pyramids, jungle temples, igloos, swamp
huts, mansions, ocean ruins, ancient cities under mountains; wolf variants, warm and cold farm animals, frog variants.

Full list and rules: [BIOMES.md](BIOMES.md).

### Ground, rock, trees and caves *(fork)*
- **Steep ground**: scree and bare rock on steep slopes, with thresholds per biome group; moss on forest cliffs.
- **Geology**: rock strata by geological province, folding gently over a basement cut by granite plutons, with quartz
  veins and kimberlite pipes, and thicknesses in real metres (they follow the world scale). New worlds (strata
  version 1) tilt and fold the beds, give about half of the high ranges crystalline cores (gneiss, granite domes)
  and volcanic provinces massive lobed flows, and show full banding only on steep faces. **Ores in realistic host
  rocks**: coal seams in basins, copper in red beds, banded iron, gold-quartz veins, diamonds in kimberlite, emeralds
  high in mountains. Deep deepslate still has the usual deep ores.
- **Forests that look like forests**: tree density recalibrated per biome (closed forests have 80-93 % canopy). This also
  fixes a 26.x change that left forests with about one tree per chunk. No trees on steep bare rock or in river channels.
- **Custom features**: bog pools, marshes, thermokarst ponds and hot springs that do not leak; dune fields; slot canyons
  and lava tubes; ice shelves.
- **Caves stay underground**: caves do not open within 8 blocks of the ground, sea or river floor (except in karst and
  lava-tube biomes); lava lakes stay deep except in geothermal fields; springs no longer pour out of cliffs and hillsides.
- Fixed floating moss and lichen carpets and snow layers.

### Rivers and lakes *(fork)*
Rivers follow a drainage network worked out from the terrain and the climate: springs and small streams run down side
valleys into tributaries, which feed main rivers that widen at every confluence (the largest are hundreds of metres
across) and reach the sea in a delta or an estuary. Rivers gather water from up to 4000 km upstream. Closed hollows fill
to their rim as lakes; dry closed basins end in salt pans. Where a ridge bars a river's way it cuts a gorge through it.
Rivers meander, braid, form pools, riffles and gravel bars. Beds are dressed by current and depth (cobbles in fast
water, gravel, then sand, mud and clay in the slow shallows), with damp banks, boulders, driftwood and water plants that
follow the climate.

**Flowing water has a current**: it carries swimmers, boats, items and mobs downstream, faster after rain upstream.
Lakes are still.

Rivers and lakes can be switched off per world (see [World creation options](#world-creation-options)).

### Regional weather *(fork)*
Instead of vanilla's single world-wide weather, weather in a Terrain Diffusion overworld is local:
- Rain, snow and thunderstorms **move across the land** with the wind. How often it rains follows each place's climate;
  more rain falls on windward slopes and less in rain shadows; thunderstorms form where it is warm and wet.
- A **weather simulation about 300 km around the players** carries cloud, rain, moisture and air temperature with the
  wind, which gives cloud streets, open cells and lee waves.
- **Seasons** follow the 365-day calendar. The world has one hemisphere: everywhere January is midwinter and July
  midsummer. How large the yearly temperature cycle is comes from each place's climate (the model's temperature
  seasonality, corrected where the model is biased: flatter in the wet tropics, wider in hot deserts): hot, dry Mediterranean summers (inland lowland highs in the upper 30s, low 40s on hot days) and mild,
  wet winters; cold continental winters well below zero; nearly flat temperatures in the tropics; deserts with 40+ °C
  summers. Rain follows the climate's rain season (dry summers and wet winters around the Mediterranean, a summer
  monsoon in the seasonal tropics, spring storms in warm deserts, summer showers inland, autumn and winter rain on
  oceanic coasts), with the year's total kept within about 10 %. Summer days swing more between day and night. The sea warms and cools later and less than the land.
- Warm and cold spells, cooling by rain and the day-night swing change the temperature on top of the season.
- In the mod's biomes **snow falls at about 1 °C and below** (the same temperature the weather display shows), so
  winter brings snow where it is cold; **lakes and rivers freeze only on cold days** (a day's mean of −2 °C or below, or
  a hard frost of −5 °C). Snow layers **melt again** above about 3 °C, lake ice once the day's mean is above 0 °C as well
  (only ice lying on or beside water, so ice you place on dry ground stays).
- Rain, snow cover and lightning are decided per place. The sky, rain and snow, and vanilla clouds follow the weather
  around you, and **vanilla clouds drift with the local wind**.
- **Local wind** where you stand: hills, walls and trees upwind shelter you; valleys and streets channel the wind;
  ridges and summits are windier; under a roof only what blows through the openings reaches you. Gusts come from rough
  ground, lee eddies, afternoon heating, rain and storms.
- `/weather clear|rain|thunder` still works and overrides the local weather everywhere for its duration.
- The server must run the mod; it sends each player their local weather. Whether players without the mod can join a
  server that runs it has not been tested.

### Weather display, calendar and wind sounds *(fork, client)*
- **Weather display** (left of the hotbar by default): thermometer and temperature, humidity, a wind arrow with
  direction and speed, and the strongest gust of the last few seconds. Units: °C/°F; km/h, m/s, mph, knots or Beaufort.
  Shown only in worlds with regional weather; hidden with F1.
- **Calendar** (top left by default): "14 Mar, Year 1", a 365-day year where every game day counts, sleeping included.
  It is shown in every world, whatever the world type, unless you switch it off in the settings.
- **Wind sounds**: eight synthesized sounds (no recordings): wind from breeze to gale crossfaded by speed, gust swells,
  rustling leaves, whistling grass, and hissing sand or blowing snow. They are muffled under cover (quieter in buildings
  and slot canyons, silent deep in caves) and louder on exposed peaks, coasts and deserts. Volume follows the
  **Weather** slider in Music & Sounds plus the mod's own sliders. Subtitles included.

### Weather in shader packs (Iris, Photon, Distant Horizons) *(fork, client, experimental look)*
With Iris installed, the mod writes into your `shaderpacks` folder its own pack,
`Terrain Diffusion Weather (standalone).zip`, and, for every Photon pack it finds there, a patched copy
`<pack> + TD Weather.zip` (your original is not changed). Pick one in **Options → Video Settings → Shader Packs**.
The copies are rewritten when the original pack, the mod's shaders or the world scale change, so switching between
worlds of different scales rewrites them.

They draw the regional weather: every cloud type from fair-weather cumulus to cumulonimbus with anvils, stratus,
altocumulus, cirrus and lenticular clouds over mountains; storm cells, shelf clouds, rain shafts and virga; cloud
shadows on the ground (Distant Horizons terrain included); darker skies under storms; light shafts that stop at the
cloud base; plants and leaves swaying with the real wind and gusts; lightning lighting the scene; clouds out to the edge
of the drawn world.

The patched Photon copies contain Photon's code under
[Photon's licence](https://github.com/sixthsurge/photon/blob/main/LICENSE). Please keep them for your own use and do not
upload them; Photon's licence restricts where modified copies may be shared. The mod itself ships none of Photon's code.

Details, settings, a command-line installer and the interface for pack authors: [SHADERS.md](SHADERS.md).

### JourneyMap weather layers *(fork, client)*
With JourneyMap installed, the full-screen map gets three buttons on the left, under the zoom buttons: **Temperature**
and **Rain and snow** colour the map with the regional weather (one at a time), and **Wind** draws arrows, longer and
redder in stronger wind. A panel in the bottom right shows the legend and the weather under the mouse. The layers show
fine detail within about 40 km of you, coarser out to about 300 km, and follow the weather as it moves.

### Terrain explorer (`/td-explore`)
`/td-explore` prints a link (e.g. `http://localhost:19801`) to an interactive map in your browser. Click the overview to
open a detail view; click the detail view to get coordinates in the bottom left; filter for climates. Use it to scout
continents, mountains and islands before travelling there.

*(fork)* additions:
- a **Biomes** view (with hillshading, a legend sorted by area and the biome name under the mouse), beside Relief,
  Elevation and Temperature;
- **rivers and lakes** drawn as the game carves them, with a Rivers checkbox;
- **live player markers** with heading arrows, refreshed every 2 seconds, and a **Find me** button;
- the world's biome switches are respected; the seed can no longer be changed while a world is open (the Set-seed
  button was also fixed).

---

## Settings and commands

### World creation options
On the World tab, with the Terrain Diffusion world type selected, click **Customize** to open **Terrain Settings**.
These are saved in the world and cannot be changed later. A dedicated server creates new worlds with the defaults; to
use other settings there, create the world in singleplayer and copy it to the server.

| Option | What it does | Default |
|---|---|---|
| **World Scale** (1-8) | Metres per block = 30 / scale; the screen shows the resulting metres per block, sea level and height range | 2 |
| **Rivers & lakes** *(fork)* | Off: no rivers, river water or current, no lakes and no riverside forest strips; only the sea | On |
| **Continents** *(fork)* | How large the land masses are: Archipelago (smaller islands and land masses), Default (the original Terrain Diffusion terrain), Continental (larger land, broader climate zones), Supercontinent (very large land, very broad climate zones) or Earth (about 29% land in separate continents 5,000-10,000 km across, with open ocean between them and only the odd pair joined by an isthmus) | Default |
| **Start month** *(fork)* | The month of the world's first day, so a world can start in summer. Seasons (temperature, rain, snow) follow the calendar. Unlike the other options it can be changed later with `/td-date month` | January |
| **Azonal & geological biomes** *(fork)*, one switch each (listed below) | Off: land that would get that biome gets the surrounding climate biome instead (also in the explorer) | All on |

The azonal and geological biomes with a switch: Geothermal Fields, Basalt/Ash Plains, Lava Tubes, Riparian Forest,
Alluvial Fan, Badlands, Slot Canyons, Karst, Salt Flats, Inselbergs.

### Terrain versions and existing worlds
Each world records the terrain version it was created with. The terrain shape (how the model's output is upsampled into
coastlines and slopes) and the rivers follow that version, so they stay the same when you update the mod and chunks
generated later join the ones already there:

| Terrain version | What it brought | Used by |
|---|---|---|
| 1 | Bilinear terrain, first rivers | Worlds made before terrain versions existed (see below) |
| 2 | Smooth coastlines | Worlds created with that version |
| 3 | Natural rivers | Worlds created with that version |
| 4 | River hierarchy (side streams, wide main rivers, water gaps, 4000 km basins) | **New worlds** |

Only new worlds get the newest terrain. **What is not versioned:** biomes, surface, rock and ores, trees and other
decorations, caves and springs. An update that changes them applies to every world and can leave a visible edge between
old and new chunks in an existing world; several fixes have already done this (see
[Known limitations](#known-limitations-and-experimental-features)).

Worlds from before terrain versions existed (the plain 26.2 port, or builds of this fork from before 6 December 2026)
are treated as version 1 with rivers on; they get the new biomes and rivers in every new chunk and will not match their
old chunks (see [Existing worlds](#existing-worlds)).

### Mod settings screen *(fork, client)*
Open **Terrain Diffusion Settings** from Mod Menu (the mod is listed there as **terrain-diffusion-mc**; click
**Configure**), or with the key bind **Open Terrain Diffusion settings** (Options → Controls → Key Binds → Terrain
Diffusion; unbound by default). Changes apply at once and are saved to `config/terrain-diffusion-mc-client.properties`.

| Page | Settings |
|---|---|
| Weather Display | on/off; position (left or right of the hotbar, or a screen corner); size 50-200 %; backdrop opacity; wind arrow relative to view or north; temperature and wind units; thermometer, humidity and gust parts |
| Calendar | on/off; top left or top right |
| Wind Sounds | on/off; wind volume; gust swells; leaves & grass volume; blowing sand volume |
| Clouds & Shader Packs | weather in shader packs; cloud quality (low to ultra); cloud distance (horizon or 10-300 km); detailed cloud shadows; replace the pack's clouds; auto-install packs; **Install / Update Now** |
| Map (JourneyMap) | map colours (none, temperature, precipitation); wind arrows; colour opacity |

Key binds (unbound by default): **Show/hide weather display**, **Open Terrain Diffusion settings**.

### Commands

| Command | What it does |
|---|---|
| `/td-explore` | Prints a link to the terrain explorer in your browser |
| `/td-weather` *(fork)* | Reports the weather where it is run: date, temperature (and how far from the annual mean, with the season's part), humidity, chance of rain and thunder, cloud cover, local wind speed, direction and gustiness, and the regional wind. Works only in a Terrain Diffusion overworld with `weather.regional=true` |
| `/td-date` *(fork)* | Shows today's date. `/td-date month <january..december>` makes today the 1st of that month, `/td-date set <day> <month>` makes today that date (same year; operators only). Only the calendar moves: the time of day and the vanilla clock (and so local difficulty) stay as they are. Saved with the world |
| `/weather ...` | Vanilla command; overrides the regional weather everywhere for its duration |

### Configuration file
`config/terrain-diffusion-mc.properties` is created on the first launch with this content:

```properties
# Terrain Diffusion MC configuration

# Inference device: "cpu", "gpu", or "auto" (try GPU first then fall back to CPU).
# Ignored for the CPU build.
inference.device=gpu

# Offload inactive models from VRAM so only one model occupies the GPU at a time.
# Keeps peak VRAM to 1.5-2 GB. Set to false if you have ~2.5+ GB of free VRAM for
# slightly faster generation (avoids reloading sessions between pipeline stages).
#
# NOTE: With DirectML (Windows build), session re-creation after eviction can fail
# ("no GPU provider available"). If you have >=4 GB VRAM, set this to false to keep
# all model sessions alive and avoid the re-creation failure.
inference.offload_models=false

# Validate SHA-256 for pre-existing files in .minecraft/terrain-diffusion-models.
# Set to false to allow custom user-provided models/config without hash checks.
validate_model=true

# Port for the local terrain explorer web UI (started with /td-explore command).
explorer.port=19801

# Terrain generation region side length in blocks. Must be a power of 2.
# Examples: 128, 256, 512, 1024.
# Use larger values to generate in larger batches (more chunks per second)
# Use smaller values to generate in smaller batches (most responsive)
tile_size=256

# Spawn search: coarse-pixel region sizes for land detection near (0,0).
# Starts at initial_size x initial_size, expands by 8 each iteration up to max_size x max_size.
spawn_search.initial_size=16
spawn_search.max_size=128

# Regional weather in Terrain Diffusion worlds: rain, snow and storms move across the land with
# the wind, rain more on windward slopes and less in the lee of mountains, and follow each
# place's climate; warm and cold spells move the snow line. Set to false for vanilla's single
# world-wide weather. (/weather still overrides it everywhere for the command's duration.)
weather.regional=true
```

`inference.device=gpu` uses DirectML on the `-windows` build and CUDA on the `-cuda` build; the CPU build uses `auto`.
`inference.offload_models` is `false` by default in this fork; set it to `true` only if you are short of VRAM.
`weather.regional` was added by this fork.

If a GPU session fails during play, the mod falls back to the CPU for that model instead of crashing.

---

## Known limitations and experimental features

- **Existing worlds are only partly protected from updates.** Terrain shape and rivers are versioned; biomes, rock,
  ores, trees and decorations are not. Several decoration fixes already apply to all worlds and can leave a seam
  between old and new chunks:
  - dunes lift plants instead of leaving pits, and dune fields were smoothed (they used to leave one-block sand pillars
    and pits far from the origin);
  - no trees on steep bare rock;
  - a river fix ("no single blocks standing out of the water") changed terrain version 4 rivers in place after version
    4 had shipped, so a version 4 world created with a build from the early hours (UTC) of 6 December 2026 can show
    seams along rivers.

  Worlds from the plain 26.2 port or from builds of this fork before 6 December 2026 do not match at all; see
  [Existing worlds](#existing-worlds).
- **Scales 7 and 8 are experimental.** The lowered sea level touches many vanilla systems; expect odd cases
  (structures, mob spawning heights, other mods that assume sea level 63).
- **Shader clouds are work in progress.** The weather-to-shader link and the pack installer are stable, but the look of
  the clouds is still being tuned and changes between builds; a build from the tip of the development branch can have
  unfinished clouds. Only Photon v1.4 has been tested for patching; each patch step is applied only if the code it
  expects is found, and `shaders/td_weather_patch.txt` in the patched pack lists what was applied.
- **Rivers (terrain version 4) are still being refined.** Fixes in progress (river courses through lakes, confluences,
  small streams cutting less) change river output; the intent is to release them as a new terrain version so that
  existing worlds keep the rivers they were created with.
- **Wind on exposed summits and in canyons can read unrealistically high** (for example well over 150 km/h on an alpine
  scree slope).
- **Seasons are a first version.** The model's temperature seasonality hardly tells oceanic from continental climates of
  the same mean temperature, so a dry-ish temperate place gets central-European winters (around 0 °C, some snow) and
  the coldest interiors stop near −25 °C in January; monsoons peak in July rather than before the rains; monsoon and
  desert rain totals can run up to about 10 % above the climate's. Leaf colours do not change with the seasons.
- The weather simulation radius is fixed at about 300 km. Some `weather.*` configuration keys exist in the code for
  features still in development and have no effect yet; they are not in the bundled config file.
- Regional weather, the weather display and the shader weather need the mod on the server; on a server without it you
  get vanilla weather and the packs draw their own.
- Worlds from the 1.21.x mod cannot be opened on 26.2.
- The CPU build is very slow except on Apple Silicon.
- This fork has had much less real-world testing than the official mod: it has been play-tested by one maintainer, mostly
  with the Windows (DirectML) build, at world scale 8, with Iris and the patched Photon pack. The default scales 2-6
  and the standalone shader pack have been exercised less.

## Common issues

**A dynamic link library (DLL) initialization routine failed**

This can happen with some Java builds. Use an up-to-date **Java 25** runtime (Minecraft 26.2 requires Java 25 anyway).

**LoadLibrary failed with error 126** *(CUDA build only)*

Usually an incomplete CUDA or cuDNN installation. See [CUDA_INSTALL.md](CUDA_INSTALL.md).

**java.lang.IllegalStateException: Failed to load terrain-diffusion models**

Usually out of memory (the log says so). The models take about 2.5 GB of RAM; give Minecraft enough memory.

**"No GPU provider available" or crashes after a while on the Windows build**

Check that `inference.offload_models=false` in `config/terrain-diffusion-mc.properties` (delete an old config file from
1.21.x so it is recreated).

**The patched Photon pack does not show the weather clouds**

Check that *Weather in Shader Packs* is on, that you picked the `+ TD Weather` copy (or the standalone pack) rather than
the original, and that you are in a Terrain Diffusion world whose server runs the mod. See [SHADERS.md](SHADERS.md).

**Reporting problems with this fork**

Report problems with this fork to this fork, not upstream. The issue tracker of
[this repository](https://github.com/SubClocker/terrain-diffusion_Unofficial-26.2-Modernisation) is not switched on
yet; it will be linked here once it is.

---

## Building from source

Requirements: JDK 25. The Gradle wrapper (Gradle 9.5.1) and Fabric Loom (1.17-SNAPSHOT) are fetched automatically. An
internet connection is needed during the build: to fetch the pinned model manifest metadata from Hugging Face, and the
Iris, Distant Horizons and JourneyMap compile dependencies from the Modrinth Maven repository.

```sh
./gradlew build -PuseDml=true    # Windows (DirectML), the default
./gradlew build -PuseCuda=true   # CUDA
./gradlew build -PuseCpu=true    # CPU (also handles macOS/CoreML)
./gradlew buildAll               # all three
```

The `-windows` build needs `libs/onnxruntime-dml.jar`, which is included in the repository. To build it yourself, see
[Building onnxruntime with DirectML](#building-onnxruntime-with-directml).

The biome data pack (biomes, features, surface rules, tags, translations) and the Java `TDBiome` enum are generated.
Edit the Python sources in `tools/worldgen/` (`biomes.py`, `variants.py`, `surface.py`, ...), not the JSON files, then
run (Python 3, standard library only):

```sh
python3 tools/worldgen/generate.py
```

The generator rewrites everything it produced, checks that every referenced feature exists, that each feature is in
exactly one generation step, and writes one global feature order. The wind sounds are generated by
`scripts/generate_wind_sounds.py`, which needs Python 3.9+, numpy and an `ffmpeg` binary with libvorbis.

### Building onnxruntime with DirectML

**Requirements**

- [Windows 10 SDK (10.0.17134.0)](https://developer.microsoft.com/en-us/windows/downloads/sdk-archive/index-legacy), for Windows 10 version 1803 or newer
- Visual Studio 2017 toolchain: install *Desktop development with C++* from the VS Installer
- Visual Studio 2022 toolchain: same as above
- Python 3.10+: [https://python.org/](https://python.org/)
- CMake 3.28 or higher

Keep both VS toolchains up to date. Full details in the [ONNX Runtime build docs](https://onnxruntime.ai/docs/build/inferencing.html) and the [DirectML EP requirements](https://onnxruntime.ai/docs/execution-providers/DirectML-ExecutionProvider.html#build).

**Steps**

Run all commands from the **Developer Command Prompt for VS 2022**.

```bat
git clone --recursive https://github.com/Microsoft/onnxruntime.git
cd onnxruntime
.\build.bat --config RelWithDebInfo --build_shared_lib --parallel --compile_no_warning_as_error --skip_submodule_sync --use_dml --build_java --build
```

The built jar appears in `java/build/`. Rename it to `onnxruntime-dml.jar` and place it in `libs/` in this repository.

### Note for mod developers

The model outputs elevation and four climate variables; everything after that (biomes, surface, rivers, weather) is
ordinary code. The original author's invitation still stands: the terrain diversity far outpaces the biome diversity,
and the biome classifier is the most direct way to improve the result. In upstream it is a
[250-line file](https://github.com/xandergos/terrain-diffusion-mc/blob/master/src/main/java/com/github/xandergos/terraindiffusionmc/pipeline/BiomeClassifier.java);
in this fork it is `pipeline/BiomeClassifier.java` (about 770 lines, with `LandformMetrics` and the generated `TDBiome`
enum) plus the Python generator in `tools/worldgen/`, documented in [BIOMES.md](BIOMES.md). Shader pack authors can read
the weather through `include/td/td_weather.glsl` (see [SHADERS.md](SHADERS.md#for-shader-pack-authors)).

---

## AI-assisted development

**This fork was written by AI coding assistants.** You should know that before you install it.

- **The Minecraft 26.2 port** (the `master` branch, by GGY6061) was made with "GLM 5.2 assistance, iterative debugging
  against the live 26.2 jar", in the words of [PATCH_NOTES.md](PATCH_NOTES.md).
- **Everything added on top of the 26.2 port** (everything marked *(fork)* above): all the code, the Python data-pack
  generator, the shaders and these documents were written by **Claude Code** (Claude Opus 5.5, Anthropic's AI coding
  assistant), at the maintainer's direction. Every such commit is authored "Claude" in the Git history.

The maintainer directs the work and tests it: chooses what to build, sets the requirements, plays the builds in a test
world, reports what looks wrong (with the coordinates where it happens), and decides what is kept. Larger features (the
biome catalogue, the river network, the weather physics) were planned with the maintainer before coding.

How the work was checked, as far as it goes:
- changes were compiled with the 26.2 toolchain during development (there is no automatic gate that enforces this);
- the data-pack generator (`tools/worldgen/generate.py`) validates its own output: every referenced feature exists,
  each feature is in exactly one generation step, and there is one global feature order. Anyone can rerun this;
- during development the assistant also ran these checks, with tools that are not part of this repository: the
  generated data pack was loaded headlessly through Minecraft 26.2's own registry loader (all registries load, the
  feature order is acyclic, the world preset decodes), and the patched shader packs were run through Iris's
  preprocessor and parser and compiled with glslang;
- the biome classifier and tree densities were calibrated against real model output and simulations;
- builds are then play-tested in game.

What this does **not** give you: there is no automated test suite, no continuous integration, no independent code
review, and testing has been done by one person on a small set of hardware. Worldgen changes were meant to be gated by
terrain version so that existing worlds keep their terrain, but only terrain shape and rivers are; several decoration
fixes (dunes, trees on steep rock) apply to all worlds (see
[Known limitations](#known-limitations-and-experimental-features)). AI-written code can contain mistakes that look
plausible; please report anything odd.

---

## Credits and licence

- **Terrain Diffusion** (the research, the model and the original Minecraft mod): **Alexander Goslin
  ([xandergos](https://github.com/xandergos))**. Research: [terrain-diffusion](https://github.com/xandergos/terrain-diffusion);
  mod: [terrain-diffusion-mc](https://github.com/xandergos/terrain-diffusion-mc).
- **Upstream contributors**: performance work (BillGoldenWater), CoreML support on macOS (AirRunner), deepslate
  generation (ThatDamnWittyWhizHard), CUDA on Linux documentation (ayushsucksaf), and the others listed in
  [CONTRIBUTORS.md](CONTRIBUTORS.md) (Joao, batata1-jg) and the upstream history.
- **Minecraft 26.2 port**: [GGY6061](https://github.com/GGY6061/terrain-diffusion_Unofficial-26.2-Modernisation), with
  GLM 5.2 assistance (see [PATCH_NOTES.md](PATCH_NOTES.md)). Migration references: NeoForged primer by
  ChampionAsh5357, Fabric blog posts and porting docs.
- **Modernisation features**: written by Claude Code (Anthropic), directed and play-tested by this fork's maintainer.
- **Inspiration**: this fork's realism features were inspired by the **Still Life** mod and, to some extent, by
  **FT's Geology** mod. No code or assets were taken from either.
- **Photon** is by Benjamin Stott ([sixthsurge](https://github.com/sixthsurge/photon)) and is under
  [its own licence](https://github.com/sixthsurge/photon/blob/main/LICENSE); this fork ships none of its code and only
  patches a copy on your computer.

This project is released under the **MIT License**, copyright (c) 2025 Alexander Goslin; see [LICENSE.txt](LICENSE.txt).
The upstream licence and copyright notice are kept unchanged. Some source files from upstream carry their own licence
headers:
- `pipeline/EDMScheduler.java`: Apache License 2.0, from the TSAIL Team and the Hugging Face Team;
- `pipeline/FastNoiseLite.java`: MIT License, Jordan Peck and contributors;
- `explorer/Colormaps.java`: colour tables from matplotlib, under the matplotlib licence.

The Terrain Diffusion models are downloaded from their original source at first launch and are not part of this
repository.

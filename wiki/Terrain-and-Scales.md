# Terrain and Scales

How a Terrain Diffusion world gets its shape: the diffusion model, how its output becomes blocks, the eight world
scales, the options on the world creation screen, steep rocky slopes, smooth coastlines and why caves stay underground.

Contents:
- [Where the terrain comes from](#where-the-terrain-comes-from)
- [From metres to blocks](#from-metres-to-blocks)
- [World scales](#world-scales)
- [Scales 7 and 8: the lowered sea](#scales-7-and-8-the-lowered-sea)
- [World creation options](#world-creation-options)
- [Terrain versions and decor versions](#terrain-versions-and-decor-versions)
- [Smooth coastlines](#smooth-coastlines)
- [Steep surfaces and rocky slopes](#steep-surfaces-and-rocky-slopes)
- [Caves kept off the surface](#caves-kept-off-the-surface)
- [Spawn point](#spawn-point)
- [Performance notes](#performance-notes)

Related pages: [[Rivers and Lakes]] · [[Geology]] · [[Biome Selection]] · [[Biome Catalogue]]

---

## Where the terrain comes from

The shape of the land is not made from Minecraft's noise. It comes from **Terrain Diffusion**, a diffusion model that
runs on your GPU (or CPU) while you play.

- The model produces, for an effectively endless world, the **elevation** and **four climate variables**: mean
  temperature, temperature seasonality, annual precipitation and precipitation seasonality.
- Its native grid is **30 m per pixel**. Everything else (blocks, biomes, rivers) is ordinary code built on top of
  that grid.
- It runs in three stages: a coarse stage (20 solver steps), a latent stage (2 steps) and a decoder (1 step). The
  coarse stage is guided by large-scale climate maps made from noise whose values are matched to real-world climate
  and elevation statistics, so every seed gives different continents with realistic climates.
- The world is generated in square **tiles** (256 x 256 blocks by default, see `tile_size` below) as you explore. A
  tile is a pure function of its position, the world scale and the seed, so the same world gives the same terrain in
  every session.
- The models (about 2.3 GB) are downloaded on the first launch.

The overworld's vanilla terrain noise is switched off entirely: the only thing deciding where ground stands is the
model's elevation. There are no vanilla noise caves and no aquifers (see [Caves](#caves-kept-off-the-surface)).

## From metres to blocks

### Land

Above sea level the conversion is linear: **one block = 30 / scale metres**. A 1000 m hill is 33 blocks above the sea
at scale 1 and 266 blocks above it at scale 8.

### Sea floor

Below sea level the depth is compressed with a square root, the same at every scale, so that even the deepest ocean
fits in the 128 blocks between the sea and the bottom of the world:

| Real depth | Blocks below sea level |
|---|---|
| 10 m | 2 |
| 50 m | 5 |
| 100 m | 8 |
| 200 m | 12 |
| 500 m | 20 |
| 1000 m | 29 |
| 2000 m | 42 |
| 4000 m | 61 |
| 6000 m | 75 |
| 11 000 m | 102 |

### Upsampling and slope detail

At scale 1 one block is one model pixel. At higher scales each model pixel covers `scale x scale` blocks, and the
elevation between pixels is interpolated:

- worlds created with terrain version 2 or newer use smooth **bicubic** (Catmull-Rom) interpolation;
- worlds from terrain version 1 keep **bilinear** interpolation, which shows steps one model pixel long along
  coastlines and lake shores.

On steep ground (scale 2 and up) a little extra relief is added so slopes are not perfectly smooth: two layers of
noise with wavelengths of roughly 24 and 6 blocks and amplitudes of 100 / scale and 70 / scale metres, weighted by how
steep the ground is (flat ground gets none). Land is never pushed below the sea by it in version 2+ worlds.

### The top of the world

Minecraft allows a world at most 4064 blocks tall with its top at Y 2031. Where the model's highest terrain (10 km)
would not fit, heights are compressed smoothly into the top 96 blocks below the build limit instead of being cut off
flat, so the highest peaks approach the limit but never pass it. Of the eight scales only **scale 6** needs this; all
the others stay exactly linear.

## World scales

One block represents **30 / scale metres**. Scale 2 is the default.

| Scale | Metres per block | Sea level | World height (Y) | Notes |
|---|---|---|---|---|
| 1 | 30 | 63 | -64 to 399 | compressed, small worlds |
| 2 (default) | 15 | 63 | -64 to 735 | good balance |
| 3 | 10 | 63 | -64 to 1071 | |
| 4 | 7.5 | 63 | -64 to 1407 | |
| 5 | 6 | 63 | -64 to 1743 | |
| 6 | 5 | 63 | -64 to 2031 | full build height, soft cap at the top |
| 7 | 4.29 | **-320** | -448 to 2031 | experimental, lowered sea |
| 8 | 3.75 | **-656** | -784 to 2031 | experimental, lowered sea |

### How high real mountains end up

The Y level of land at a given real elevation (above sea level), worked out from the conversion above:

| Scale | 1000 m | 2000 m | 4000 m | 6000 m | 8000 m | 10 000 m |
|---|---|---|---|---|---|---|
| 1 | 96 | 129 | 196 | 263 | 329 | 396 |
| 2 | 129 | 196 | 329 | 463 | 596 | 729 |
| 3 | 163 | 263 | 463 | 663 | 863 | 1063 |
| 4 | 196 | 329 | 596 | 863 | 1129 | 1396 |
| 5 | 229 | 396 | 729 | 1063 | 1396 | 1729 |
| 6 | 263 | 463 | 863 | 1263 | 1663 | 2016 (capped) |
| 7 | -87 | 146 | 613 | 1080 | 1546 | 2013 |
| 8 | -390 | -123 | 410 | 944 | 1477 | 2010 |

At scales 7 and 8 most lowland lies at negative Y. That is normal: the sea is lower, and everything is measured from it.

### Sizes in blocks

Horizontal distances scale the same way. Some useful sizes:

| | Real size | Scale 1 | Scale 2 | Scale 4 | Scale 8 |
|---|---|---|---|---|---|
| One model pixel | 30 m | 1 block | 2 blocks | 4 blocks | 8 blocks |
| Geological province (about) | 22 km | 733 | 1467 | 2933 | 5867 |
| Drainage cell of the river network | 7.68 km | 256 | 512 | 1024 | 2048 |
| 1 km | 1 km | 33 | 67 | 133 | 267 |

### Choosing a scale

- **Lower scales** run the model more often per block explored (more GPU load); scale 1 gives smaller, compressed worlds.
- **Higher scales** make the world taller and features wider in blocks (more CPU load for chunk generation).
- Most modern GPUs are held back by the CPU around scale 2 or 3.
- Rock layers, river widths and other things measured in real metres keep their real size at every scale, so they
  are more blocks thick or wide at higher scales (see [[Geology]] and [[Rivers and Lakes]]).

## Scales 7 and 8: the lowered sea

Above Y 63 there are only 1968 blocks to the build limit. At scales 7 and 8, 10 km of relief needs more than that, so
these worlds **lower the sea level** (to -320 and -656) instead of compressing the mountains. The bottom of the world
stays 128 blocks below the sea, as in vanilla.

To keep the rest of the game working with a sea that is not at Y 63:

- **Underground features keep their depth below the sea.** Every height that vanilla places at an absolute Y (ore
  bands, caves and canyons, deepslate, geodes, dungeons, ancient cities, trial chambers) is moved down by
  `sea level - 63`. At scales 1 to 6 the shift is zero and nothing changes.
- **Water fills only up to the sea**, and lava only the lowest 10 blocks of the world. (Vanilla would otherwise fill
  every open space below Y -54 with lava, which would turn the deep ocean into lava.)
- **Ocean monuments** are moved down with the sea, and stay there when the structure is reloaded.
- **The dark lower sky** (which vanilla shows when the camera is below Y 63) follows the lowered sea, so standing on a
  lowland does not show a black sky below the horizon.

Scales 7 and 8 are **experimental**. The lowered sea touches many vanilla systems; expect odd cases with structures,
mob spawning heights and other mods that assume a sea level of 63.

## World creation options

Choose the **Terrain Diffusion** world type on the World tab, then click **Customize** to open **Terrain Settings**.
These settings are saved in the world and **cannot be changed later**.

| Option | What it does | Default |
|---|---|---|
| **World Scale** | A number from 1 to 8. A line under it shows the result, for example `15.00 m per block, sea level Y 63, world Y -64 to 735`; scale 8 is marked *(experimental)*. Any other value shows an error and is not accepted. | 2 |
| **Rivers & lakes** | Off: no rivers, no river water or current, no lakes and no riverside forest strips; only the sea. Closed dry basins keep their salt flats, which follow the climate, not the rivers. | On |
| **Azonal & geological biomes** | Ten on/off switches. Off: land that would get that biome gets the surrounding climate biome instead (the terrain explorer respects the switches too). | All on |

The ten switchable biomes are: Geothermal Fields, Basalt / Ash Plains, Lava Tubes, Riparian Forest, Alluvial Fan,
Badlands, Slot Canyons, Karst (Stone Forests), Salt Flats, Inselbergs.

What the screen does behind the scenes:

- **Scales 1 to 6** only change the overworld's dimension type (its height).
- **Scales 7 and 8** also change the generator's settings, because their sea level is different.
- The settings are stored in the world save, in `data/terrain-diffusion-mc/terrain_diffusion_world_settings.dat` of
  the overworld.
- A world made without the screen (for example by a dedicated server) takes its scale from the overworld's dimension
  type (`terrain-diffusion-mc:terrain_diffusion_scale_N`), or the default scale 2, with rivers and all biomes on.

## Terrain versions and decor versions

Each world records the **terrain version** it was created with. Coastlines and rivers follow that version, so when you
update the mod, new chunks still join the old ones:

| Terrain version | What it brought |
|---|---|
| 1 | Bilinear terrain, first rivers |
| 2 | Smooth (bicubic) coastlines |
| 3 | Natural rivers: smooth bends, cut a little into the valley floor, deeper and wider downstream, shaped beds (pools, point bars, braided reaches), natural banks, deltas, nearly all reaching the sea |
| 4 | River hierarchy: side streams, wide main rivers, water gaps, basins up to 4000 km, river beds dressed by current and climate, no trees in channels. **New worlds get this.** |

Worlds from before terrain versions existed are treated as version 1 with rivers on.

A separate **decor version** does the same for ground decorations and hand-built tree shapes:

| Decor version | What it brought |
|---|---|
| 0 | Worlds made before: no ground decorations, the old palm and bald cypress shapes |
| 1 | Pebbles, rocks, boulders, sticks, pinecones, shells, driftwood and bones; palms with fronds, columnar and bald cypresses. **New worlds get this.** |

Ground decorations can also be switched off with `worldgen.ground_decorations=false` in
`config/terrain-diffusion-mc.properties`. See [[Ground Decorations]] and [[Trees and Vegetation]].

**Not versioned:** biomes, the surface, rock and ores, most trees and plants, caves and springs. A mod update that
changes them applies to every world, and can leave a visible edge between old and new chunks in an existing world.

## Smooth coastlines

The model draws a shore as a sharp land/sea edge sampled every 30 m. Interpolating such an edge, however smoothly,
still leaves one step per model pixel: seen from above, a staircase of steps `scale` blocks long.

In worlds created with terrain version 2 or newer the mod fixes this:

1. It works out which side of the shore each block should be on from the model's elevation, capped at 8 m above and
   below the sea (so a tall cliff or a deep trench does not pull the line) and blurred by about one model pixel. The
   zero line of that blurred field is a smooth curve through the middle of the staircase.
2. Blocks on the wrong side of that curve, all within about one model pixel of the shore, are brought to just above
   or just below the sea.
3. Every other height is left alone, so **coastal cliffs keep their full height**.

At scale 1 (one block per model pixel) there is no staircase to smooth.

## Steep surfaces and rocky slopes

Steep ground loses its soil. Each biome has two slope limits:

- above the first, soil gives way to **scree** (loose talus with outcrops of rock);
- above the second, the ground is **bare rock**.

The slope is the true gradient of the terrain (rise over run, measured over 4 blocks, the same in every direction and
seamless across chunk borders), not vanilla's `steep` check, which only sees north- and east-facing drops. Because a
block is the same size in metres across and up, the angle is the real slope angle at every scale.

| Biomes | Scree from | Bare rock from |
|---|---|---|
| Rock country: Badlands, Slot Canyons, Inselbergs, Karst (Stone Forests), Sea Cliffs, Nunataks, Shingle Beach | 0.42 (23°) | 0.65 (33°) |
| Cold: High Arctic, Low Arctic and Alpine Tundra, Forest-Tundra, Ice Sheet, Alpine Steppe, Subalpine Meadow, Alpine Scree, Alpine Glacier | 0.50 (27°) | 0.80 (39°) |
| Volcanic: Geothermal Fields, Basalt / Ash Plains, Lava Tubes | 0.55 (29°) | 0.85 (40°) |
| Dry: all deserts, Thorn Savanna, Alluvial Fan, Salt Flats, Sandy Beach | 0.58 (30°) | 0.85 (40°) |
| Forests (roots hold the soil): all temperate rainforests and forests, Wooded Savanna, Riparian Forest, Subalpine, Hemiboreal and Montane Conifer Forest, Mediterranean Woodland, Lichen Woodland, Eucalypt Forest | 0.80 (39°) | 1.10 (48°) |
| Everything else (shrublands, steppes, prairies, meadows, other savannas, wetlands, other transitional biomes) | 0.70 (35°) | 0.95 (44°) |

Each regional variant uses the limits of the biome it is a variant of. Seas, Coral Reef, Ice Shelf and Pack Ice have no
slope rule.

Details:

- **Ragged edges.** Both limits are moved by up to 0.12 with a shared noise about 16 blocks across, so soil, scree and
  rock meet along natural, ragged lines instead of contour lines.
- **What the rock is.** Bare cliffs show the bedrock geology underneath (the rock layers of [[Geology]]), so a
  mountainside exposes the same strata you find when you dig. A few biomes keep their own rock instead: Badlands
  (terracotta bands), Painted Hills, glacier and ice-sheet ice, Slickrock Domes, Limestone Pavement, Balancing Rock
  Hills and White Chalk Cliffs.
- **What the scree is.** The loose fragments follow the biome's rock palette: gravel and cobblestone in most places,
  sand under sandstone, red sand under red rock and laterite, gravel and tuff under basalt, gravel and calcite on
  limestone and in high mountains, gravel on ice, and coarse dirt, moss and gravel in forests. See
  [Rock on the surface](Geology#rock-on-the-surface) for the full table.
- **Thin soil.** Under the scree band there is rock straight away, not a soil layer.
- **Moss.** Cliffs in forests and in humid biomes with a mossy rock palette get patches of moss blocks.
- **No trees on rock.** No tree grows on ground steeper than 0.9 (about 42°), or where at least 4 of the 24 columns
  within two blocks are bare rock. (Scree, gravel, sand and boulders do not count as rock for this.) This also applies
  to the hand-built palms and cypresses.

## Caves kept off the surface

Terrain Diffusion's tall, steep relief exposes anything that comes near the surface. Vanilla caves, springs and lava
were made for gentler terrain, so the mod keeps them underground.

- **Caves are carved caves only.** The terrain has no vanilla noise caves ("cheese" and "spaghetti" caves) and no
  aquifers; the caves and ravines you find are vanilla's carved caves and canyons, which every biome uses.
- **An 8-block roof.** No cave or canyon removes a block within 8 blocks of the ground surface, or of the floor of a
  sea, lake or river. So caves do not open in hillsides, river beds or the sea floor.
- **Exceptions:** in **Karst (Stone Forests)**, **Limestone Pavement** and **Lava Tubes**, caves may break through to
  the surface (sinkholes and skylights), as they do in real karst and young lava fields. Karst and Lava Tubes biomes
  (and their variants) also get dripstone.
- **Springs only underground.** A water or lava spring is placed only where its opening is at least 8 blocks below the
  surface of its column, so single source blocks no longer pour down cliffs and mountainsides.
- **Lava stays deep.** Lava springs and underground lava lakes are kept below Y 0 (63 blocks under the sea; moved with
  the sea at scales 7 and 8), and a lava lake also needs at least 12 blocks of ground above it. Only **Geothermal
  Fields** have lava lakes at the surface.
- Slot canyons and lava tubes in their own biomes are custom features, not caves; see [[Biome Catalogue]].

## Spawn point

The mod looks for land near (0, 0) on the coarse elevation map: it starts with a 16 x 16 coarse-pixel square around
the origin and grows it by 8 per step up to 128 x 128 (`spawn_search.initial_size` and `spawn_search.max_size` in
the config), and takes the land pixel nearest the centre whose eight neighbours are all land. If none is found it falls
back to block (0, 0). If the area around the origin is all ocean, finding spawn can take a moment. Use `/td-explore` to
scout the world.

## Performance notes

- `tile_size` in `config/terrain-diffusion-mc.properties` (default 256, must be a power of 2) sets how big a square of
  terrain is generated at once. Larger tiles generate more chunks per second; smaller tiles are more responsive.
- Chunks that need a tile which has not been generated yet wait for it. One tile can take 10 to 30 seconds or more,
  so the first visit to a new area can stall.
- See the README for GPU, VRAM and memory settings.

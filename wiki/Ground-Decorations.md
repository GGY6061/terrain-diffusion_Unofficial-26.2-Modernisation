# Ground Decorations

New Terrain Diffusion worlds are strewn with small loose objects: **pebbles, rocks and boulders** of the local
rock, **sticks** of the trees around, **pinecones** under conifers, **seashells** and **driftwood** on beaches and
**bones** in deserts. River beds and bars get pebbles and rocks sorted by the current, and lake and shallow sea
floors get pebbles and shells. There are **52 decoration blocks** in all, and every one can be picked up.

Contents:
- [The 52 blocks](#the-52-blocks)
- [How they look](#how-they-look)
- [How they behave](#how-they-behave)
- [Where they appear](#where-they-appear)
- [What they are made of](#what-they-are-made-of)
- [Densities by biome](#densities-by-biome)
- [Turning them off, and older worlds](#turning-them-off-and-older-worlds)

For trees, shrubs, fallen logs and plants see [[Trees and Vegetation]].

## The 52 blocks

- **39 stones:** pebbles, a rock and a boulder in each of 13 rock materials
- **9 sticks:** one per wood
- **4 single objects:** pinecone, seashell, driftwood, bones

They are all in their own creative tab, **Terrain Diffusion: Ground Decorations** (its icon is the andesite rock).
Block ids are `terrain-diffusion-mc:<id>`.

### Stones

| Material | Pebbles | Rock | Boulder | Texture (side / top) | Sound |
|---|---|---|---|---|---|
| Stone | `stone_pebbles` | `stone_rock` | `stone_boulder` | stone | stone |
| Andesite | `andesite_pebbles` | `andesite_rock` | `andesite_boulder` | andesite | stone |
| Diorite | `diorite_pebbles` | `diorite_rock` | `diorite_boulder` | diorite | stone |
| Granite | `granite_pebbles` | `granite_rock` | `granite_boulder` | granite | stone |
| Tuff | `tuff_pebbles` | `tuff_rock` | `tuff_boulder` | tuff | tuff |
| Deepslate | `deepslate_pebbles` | `deepslate_rock` | `deepslate_boulder` | deepslate / deepslate top | deepslate |
| Calcite | `calcite_pebbles` | `calcite_rock` | `calcite_boulder` | calcite | calcite |
| Basalt | `basalt_pebbles` | `basalt_rock` | `basalt_boulder` | basalt side / basalt top | basalt |
| Blackstone | `blackstone_pebbles` | `blackstone_rock` | `blackstone_boulder` | blackstone / blackstone top | stone |
| Sandstone | `sandstone_pebbles` | `sandstone_rock` | `sandstone_boulder` | sandstone / sandstone top | stone |
| Red Sandstone | `red_sandstone_pebbles` | `red_sandstone_rock` | `red_sandstone_boulder` | red sandstone / red sandstone top | stone |
| Terracotta | `terracotta_pebbles` | `terracotta_rock` | `terracotta_boulder` | terracotta | stone |
| Mossy | `mossy_pebbles` | `mossy_rock` | `mossy_boulder` | mossy cobblestone | stone |

The "Mossy" stones use the mossy cobblestone texture. They are the mossy form of a rock in wet forests (see
[What they are made of](#what-they-are-made-of)).

### Sticks

| Block | Id | Texture (bark / end grain) | Sound |
|---|---|---|---|
| Oak Sticks | `oak_sticks` | oak log / oak log top | wood |
| Spruce Sticks | `spruce_sticks` | spruce log / spruce log top | wood |
| Birch Sticks | `birch_sticks` | birch log / birch log top | wood |
| Jungle Sticks | `jungle_sticks` | jungle log / jungle log top | wood |
| Acacia Sticks | `acacia_sticks` | acacia log / acacia log top | wood |
| Dark Oak Sticks | `dark_oak_sticks` | dark oak log / dark oak log top | wood |
| Mangrove Sticks | `mangrove_sticks` | mangrove log / mangrove log top | wood |
| Cherry Sticks | `cherry_sticks` | cherry log / cherry log top | cherry wood |
| Pale Oak Sticks | `pale_oak_sticks` | pale oak log / pale oak log top | wood |

Cherry sticks exist as a block, but no tree of the mod has a cherry trunk, so world generation never places them.

### Single objects

| Block | Id | Textures | Sound |
|---|---|---|---|
| Pinecone | `pinecone` | spruce log, with a stripped spruce log top or spruce log top (2 models) | wood |
| Seashell | `seashell` | three models: calcite; pink terracotta with a white terracotta top; white terracotta with a calcite top | calcite |
| Driftwood | `driftwood` | stripped pale oak log (bleached wood) | wood |
| Bones | `bones` | bone block | bone block |

## How they look

The models are the mod's own small shapes made of a few cuboids, but **every face uses a vanilla texture**
(stone, andesite, the logs, calcite, bone block...). The mod ships no textures for them, so a **resource pack
restyles each decoration together with the block it is made of**: if your pack changes andesite, the andesite
pebbles change with it. Sticks, pinecones and driftwood show bark along the piece and end grain at the cut ends.

Each block picks one of several models and one of four rotations at random per position, so neighbouring
objects do not repeat:

| Kind | Models | Outline (pixels, of 16) | Notes |
|---|---|---|---|
| Pebbles | 3 | 8 x 2 x 8 | a few small stones; shifted sideways at random, like flowers |
| Rock | 2 | 8 x 5 x 8 | one stone with a smaller one beside it; random sideways offset |
| Boulder | 2 | 14 x 10 x 14 | a large stone, up to 10 pixels high |
| Sticks | 2 | 14 x 2 x 14 | three crossed twigs |
| Pinecone | 2 | 6 x 4 x 6 | lying or standing cone; random sideways offset |
| Seashell | 3 | 8 x 2 x 8 | random sideways offset |
| Driftwood | 2 | 14 x 4 x 14 | a weathered branch with a side stub |
| Bones | 2 | 12 x 3 x 12 | a long bone with knobbed ends, or a spine with ribs |

## How they behave

- **Break instantly** and **drop themselves** (an explosion may destroy some, as with other blocks).
- **No collision**, except boulders: you walk through pebbles, sticks and shells; a boulder has a solid core
  12 x 8 x 12 pixels, half a block high.
- **Waterloggable.** Placed in a water source block they become waterlogged; generated ones under water always are.
- They need a block below with a sturdy middle of its top face, and **pop off** (dropping themselves) when that
  block is removed. Pistons destroy them.
- Trees grow through them: all 52 are in `#minecraft:replaceable_by_trees`.
- Their map colours follow the material (stone grey, diorite quartz-white, granite dirt-brown, sandstone sand...).

## Where they appear

One ground-decoration feature runs per chunk for each biome (`terrain-diffusion-mc:ground_decor`, in the
top-layer step) and only touches the columns of its own biome. It runs **after the plants and trees**, so it never
takes the place of a plant and lands on the finished ground, also **under tree crowns** (it looks down through the
leaves). It runs **before snow and ice** (`freeze_top_layer` now runs last), so snowy tundra and scree keep their
stones with the snow lying around them.

Rules for every spot:
- The ground must be natural: the block tag `terrain-diffusion-mc:decor_ground` (dirt, grass and other
  `#minecraft:substrate_overworld` blocks, sand, gravel, the base stones, terracotta, calcite, clay, mud, packed mud,
  basalt, smooth basalt, blackstone, cobblestone, mossy cobblestone, sandstones, moss block, coarse and rooted dirt).
- Nothing is placed on top of a plant or snow layer, and boulders on land need two blocks of free air.
- **Chunks that hold part of a village, temple or other surface structure get no decorations.**
- Whether a column gets something, and what, depends only on the world seed and the position, so the result is
  the same whatever order the chunks are generated in.

Each column falls into one of five kinds of site. The base densities come from the biome (see
[Densities by biome](#densities-by-biome)).

| Site | What is placed |
|---|---|
| **Land** | pebbles, rocks and boulders, in patches (a patch noise a few dozen blocks across raises them up to 2.2x or thins them down to 0.15x); sticks, pinecones, shells, bones and driftwood evenly |
| **Shore**: land within 2 blocks of water | sticks (only where the biome has trees), driftwood, shells, pebbles |
| **Lake or sea floor**: up to 8 blocks of water above | pebbles, rocks, boulders and shells, plus sunken sticks (half the land rate), all waterlogged; also in patches |
| **River bed**: a river's channel under water | pebbles, rocks and boulders sorted by the bed, sticks, waterlogged |
| **River bar**: dry ground inside a river's channel | as river beds, plus driftwood |

A spot right at the water surface where the water will freeze is skipped: a waterlogged block does not freeze and
would leave a hole in the ice.

### River beds and bars

The river bed itself (fast water leaves cobbles and gravel, slow water sand and mud) decides what lies on it.
Per 256 river columns, before the biome's river factor:

| Bed | Pebbles | Rocks | Boulders | Sticks (bed / bar) |
|---|---|---|---|---|
| Gravel, cobblestone, mossy cobblestone, bare rock | 34 | 12 | 1.5 | 1.5 / 6 |
| Sand | 14 | 3 | 0.2 | 1.5 / 6 |
| Mud, clay, dirt, coarse dirt, packed mud, muddy mangrove roots | 4 | 0.5 | 0.2 | 5 / 6 |
| Anything else | 10 | 4 | 0.2 | 1.5 / 6 |

- **Sticks** follow the biome's trees: the numbers above are reached only in woodland (where the biome's stick
  density is 2 or more), less in sparser country, and none at all where the biome has no trees.
- **Driftwood** lies on bars: 3 per 256 bar columns in woodland, up to 4.2 where the biome has no trees.
- The **river factor** scales all of it: 0.6 in wetlands (peat bog, marsh, swamp, fen, wet meadow, flooded
  grassland and savanna, mangroves, salt marsh), 1.3 in rocky, alpine and polar country (and the lichen woodland,
  forest-tundra and shrub tundra), 1 elsewhere.

### Shores

Per 256 shore columns: sticks 8 x river factor in woodland (fewer where trees are sparse, none without trees);
driftwood (2 + up to 1.6 more where there are no trees) x river factor, plus twice the biome's driftwood density;
shells 1.5 x the biome's shell density; pebbles the biome's pebble density + 2.

### Lake and sea floors

The biome's pebbles, rocks, boulders and shells (and half its sticks, sunken), times a water factor: 0.8 in most
biomes, 0.5 in deserts and on salt flats.

## What they are made of

**Rock.** A pebble, rock or boulder on land is made of **the block it lies on** when that is a rock (stone,
andesite, granite, sandstone, terracotta...). Otherwise (on soil, under water and on river bars) it takes a rock
of the chunk:
- in biomes whose steep slopes show the strata ("or local strata" in the table), the rocks of the bedrock geology
  under the middle of the chunk, from 2 to 26 blocks down, so stones match the cliffs nearby
- otherwise, or where that gives nothing usable, the biome's own rock palette (the rock of its steep slopes)

**Moss.** In wet forests and mires a share of rocks and boulders on dry ground (land, shores and river bars; not
pebbles, not under water) turn into mossy stones: 60% in the perhumid, boreal, Valdivian and cloud rainforests,
50% in the redwood rainforest, 40% in the tropical rainforest, 30% in fens and peat bogs, down to 5% in eucalypt
forest (column "Mossy").

**Sticks** take the woods of the biome's own trees, in proportion to how many of each the biome plants (woods
under a tenth of the main one are left out). The bark decides the wood: eucalypts give birch sticks, redwoods and
red cedars mangrove sticks, beeches pale oak sticks, Joshua trees spruce sticks. The palms and cypresses add jungle and
spruce sticks. Beaches and seas with no trees of their own get oak and birch.

**Pinecones** follow the biome's share of conifers (trees with spruce leaves).

### How the biome densities are set

The land densities are expected objects per chunk (256 columns). Pebbles, rocks and boulders come from the kind of
country:

| Country | Biomes | Pebbles | Rocks | Boulders |
|---|---|---|---|---|
| Rocky and alpine | Alpine Scree, Nunataks, Alpine Tundra, Alpine Steppe, Sea Cliffs, Inselbergs, High-Altitude (Puna) Desert, Alluvial Fan, Karst, Slot Canyons, Badlands, Basalt / Ash Plains, Geothermal Fields, Lava Tubes, Montane Chaparral, Subalpine Meadow | 10 | 5 | 1.5 |
| Shingle beach | Shingle Beach | 20 | 5 | 0.5 |
| Polar | Polar Desert | 8 | 3 | 0.6 |
| Polar | High Arctic Tundra | 7 | 3 | 0.8 |
| Polar | Low Arctic (Shrub) Tundra | 4 | 2 | 0.5 |
| Polar | Lichen Woodland | 4 | 2 | 0.6 |
| Polar | Forest-Tundra | 3 | 1.5 | 0.4 |
| Desert | Subtropical (Hot), Coastal and Cold Desert, Desert Chaparral | 4 | 1.5 | 0.3 |
| Scrub | Coastal Sage Scrub, Interior and Maritime Chaparral, Fynbos, Mallee, Mediterranean Woodland, Pinyon-Juniper Woodland | 4 | 1.6 | 0.35 |
| Open grassland | the steppes and prairies, the savannas, Oak Savanna, Aspen Parkland, Heathland | 2.5 | 0.8 | 0.15 |
| Sandy beach | Sandy Beach | 1.5 | 0.2 | 0 |
| Salt flats | Salt Flats (Playa) | 0.6 | 0.2 | 0 |
| Wetland | Peat Bog, Freshwater Marsh, Deepwater Swamp, Fen, Wet Meadow, Flooded Grassland, Flooded Savanna, Mangrove Forest, Salt Marsh | 0.3 | 0.1 | 0 |
| Sea | Coral Reef, Tropical Sea | 1 | 0.3 | 0 |
| Sea | Temperate Sea | 2 | 0.6 | 0.1 |
| Sea | Cold Sea | 3 | 1 | 0.2 |
| Sea | Polar Sea | 3 | 1.2 | 0.3 |
| Everything else | forests, rainforests and the remaining biomes | 1.5 | 0.7 | 0.2 |
| Ice | Ice Sheet, Ice Shelf, Pack Ice, Alpine Glacier (and their variants) | none | none | none |

- A **regional variant** uses its parent's row.
- **Mountain biomes** outside the rocky row carry 1.6 times as many stones.
- **Sticks** grow with the number of trees the biome plants: 0.15 per tree attempt per chunk plus up to 0.5, at most 7
  (halved in wetlands).
- **Pinecones:** the conifer share times (0.4 + 0.12 per tree attempt), at most 5.
- **Shells:** Sandy Beach 7, Shingle Beach 1.5, Coral Reef and Tropical Sea 3, Temperate Sea 1.5, Cold Sea 0.5.
- **Driftwood:** Sandy Beach 1.2, Shingle Beach 1.
- **Bones:** Subtropical (Hot) Desert 0.25, Coastal Desert 0.15, Cold Desert 0.1, Salt Flats 0.08, Thorn Savanna,
  Open Savanna and Desert Chaparral 0.05.

## Densities by biome

Expected objects per chunk on land (pebbles, rocks and boulders before the patch noise). *(var.)* marks a regional
variant. "Stick woods" gives the share of each wood among the sticks.

### Mediterranean & Shrublands

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Desert Chaparral | 4 | 1.5 | 0.3 | 1.4 | - | bones 0.05 | - | acacia 57%, dark oak 29%, oak 14% | granite, diorite, andesite, stone (or local strata) |
| Coastal Sage Scrub | 4 | 1.6 | 0.35 | 2.3 | - | - | - | oak 80%, dark oak 20% | sandstone, diorite (or local strata) |
| Interior (Chamise) Chaparral | 4 | 1.6 | 0.35 | 3.83 | - | - | - | dark oak 50%, oak 38%, mangrove 12% | granite, diorite, andesite, stone (or local strata) |
| Maritime Chaparral | 4 | 1.6 | 0.35 | 2.72 | 0.12 | - | - | oak 50%, mangrove 38%, spruce 12% | sandstone (or local strata) |
| Montane Chaparral | 10 | 5 | 1.5 | 2.33 | 0.18 | - | - | oak 50%, mangrove 25%, dark oak 12%, spruce 12% | granite, diorite, andesite, stone (or local strata) |
| Fynbos | 4 | 1.6 | 0.35 | 2.6 | - | - | - | oak | sandstone, andesite, stone (or local strata) |
| Mallee | 4 | 1.6 | 0.35 | 2.35 | - | - | - | birch 80%, acacia 20% | terracotta (or local strata) |
| Joshua Tree Woodland *(var.)* | 4 | 1.5 | 0.3 | 1.28 | - | bones 0.05 | - | spruce 44%, dark oak 22%, acacia 22%, oak 11% | granite, diorite, andesite, stone (or local strata) |
| Maritime Succulent Scrub *(var.)* | 4 | 1.6 | 0.35 | 1.1 | - | - | - | oak 80%, acacia 20% | sandstone, diorite (or local strata) |
| Blue Oak Woodland *(var.)* | 4 | 1.6 | 0.35 | 1.02 | - | - | - | oak | granite, diorite, andesite, stone (or local strata) |
| Closed-Cone Pine Forest *(var.)* | 4 | 1.6 | 0.35 | 2.3 | 1.38 | - | - | spruce 67%, mangrove 17%, oak 17% | sandstone (or local strata) |
| Bristlecone Pine Woodland *(var.)* | 10 | 5 | 1.5 | 0.88 | 0.45 | - | - | pale oak 50%, oak 38%, spruce 12% | calcite, diorite, stone (or local strata) |
| Renosterveld *(var.)* | 4 | 1.6 | 0.35 | 1.4 | - | - | - | oak | andesite, tuff, stone (or local strata) |
| Kwongan Sandplain Heath *(var.)* | 4 | 1.6 | 0.35 | 2.48 | - | - | - | oak 80%, birch 20% | sandstone (or local strata) |

### Temperate Rainforests

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Perhumid (Classic) Rainforest | 1.5 | 0.7 | 0.2 | 6.35 | 3.8 | - | 60% | spruce 67%, oak 17%, mangrove 17% | mossy, andesite, stone (or local strata) |
| Seasonal (Redwood) Rainforest | 1.5 | 0.7 | 0.2 | 5 | 2.87 | - | 50% | mangrove 57%, oak 29%, spruce 14% | deepslate, tuff, andesite (or local strata) |
| Boreal (Cold) Rainforest | 1.5 | 0.7 | 0.2 | 5.3 | 3.89 | - | 60% | spruce 67%, mangrove 17%, birch 17% | mossy, andesite, stone (or local strata) |
| Warm-Temperate (Valdivian/Kiwi) Rainforest | 1.5 | 0.7 | 0.2 | 5.6 | 0.67 | - | 60% | dark oak 57%, oak 29%, jungle 14% | mossy, andesite, stone (or local strata) |
| Montane (Cloud) Rainforest | 2.4 | 1.12 | 0.32 | 7 | 0.45 | - | 60% | jungle 80%, dark oak 20% | mossy, andesite, stone (or local strata) |
| Mossy Maple Flats *(var.)* | 1.5 | 0.7 | 0.2 | 2.6 | 0.42 | - | 60% | oak 67%, spruce 17%, birch 17% | mossy, andesite, stone (or local strata) |
| Old-Growth Redwood Grove *(var.)* | 1.5 | 0.7 | 0.2 | 2.6 | 2.08 | - | 50% | mangrove | deepslate, tuff, andesite (or local strata) |
| Mountain Hemlock Parkland *(var.)* | 2.4 | 1.12 | 0.32 | 1.81 | 1.45 | - | 60% | spruce | mossy, andesite, stone (or local strata) |
| Kauri Forest *(var.)* | 1.5 | 0.7 | 0.2 | 4.92 | 0.98 | - | 60% | oak 36%, dark oak 27%, jungle 27%, pale oak 9% | mossy, andesite, stone (or local strata) |
| Elfin Cloud Forest *(var.)* | 2.4 | 1.12 | 0.32 | 5 | - | - | 60% | jungle | mossy, andesite, stone (or local strata) |

### Steppes & Shortgrass Prairies

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Cold Steppe | 2.5 | 0.8 | 0.15 | 0.2 | 0.22 | - | - | oak 50%, spruce 50% | andesite, tuff, stone (or local strata) |
| Temperate Shortgrass Prairie | 2.5 | 0.8 | 0.15 | 0.01 | - | - | - | oak | sandstone (or local strata) |
| Subtropical (Warm) Steppe | 2.5 | 0.8 | 0.15 | 0.58 | - | - | - | acacia | sandstone (or local strata) |
| Alpine Steppe | 10 | 5 | 1.5 | - | - | - | - | - | andesite, tuff, stone (or local strata) |
| Shrub-Steppe | 2.5 | 0.8 | 0.15 | 1.85 | - | - | - | oak 80%, acacia 20% | basalt, blackstone (or local strata) |
| Saline Steppe *(var.)* | 2.5 | 0.8 | 0.15 | 0.26 | - | - | - | acacia | andesite, tuff, stone (or local strata) |
| Sandhills Prairie *(var.)* | 2.5 | 0.8 | 0.15 | 0.72 | - | - | - | oak | sandstone (or local strata) |
| Succulent Karoo *(var.)* | 2.5 | 0.8 | 0.15 | 0.2 | - | - | - | acacia | sandstone (or local strata) |
| Kobresia Sedge Meadow *(var.)* | 10 | 5 | 1.5 | - | - | - | - | - | andesite, tuff, stone (or local strata) |
| Basalt Scabland *(var.)* | 2.5 | 0.8 | 0.15 | 0.95 | - | - | - | oak | basalt, blackstone (or local strata) |

### Deserts

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Subtropical (Hot) Desert | 4 | 1.5 | 0.3 | 0.01 | - | bones 0.25 | - | jungle | red sandstone, sandstone, terracotta (or local strata) |
| Cold Desert | 4 | 1.5 | 0.3 | 0.52 | - | bones 0.1 | - | acacia | red sandstone, andesite, tuff, stone, terracotta (or local strata) |
| Coastal Desert | 4 | 1.5 | 0.3 | - | - | bones 0.15 | - | jungle | granite, diorite, andesite, stone, sandstone (or local strata) |
| Polar Desert | 8 | 3 | 0.6 | - | - | - | - | - | andesite, tuff, stone (or local strata) |
| High-Altitude (Puna) Desert | 10 | 5 | 1.5 | 0.03 | - | - | - | mangrove | tuff, basalt, andesite (or local strata) |
| Hamada (Stony Desert) *(var.)* | 4 | 1.5 | 0.3 | 0.05 | - | bones 0.25 | - | acacia 80%, jungle 20% | red sandstone, sandstone, terracotta (or local strata) |
| Takyr (Clay Pan Desert) *(var.)* | 4 | 1.5 | 0.3 | 0.2 | - | bones 0.1 | - | acacia | red sandstone, andesite, tuff, stone, terracotta (or local strata) |
| Lomas (Fog Oasis) *(var.)* | 4 | 1.5 | 0.3 | 0.69 | - | bones 0.15 | - | oak 44%, acacia 44%, jungle 11% | granite, diorite, andesite, stone, sandstone (or local strata) |
| Polygonal Patterned Ground *(var.)* | 8 | 3 | 0.6 | - | - | - | - | - | andesite, tuff, stone (or local strata) |
| Bofedal (High Andean Wetland) *(var.)* | 10 | 5 | 1.5 | - | - | - | - | - | tuff, basalt, andesite (or local strata) |

### Forests

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Tropical Moist Forest (True Jungle) | 1.5 | 0.7 | 0.2 | 7 | - | - | 40% | jungle 80%, oak 20% | stone, terracotta (or local strata) |
| Tropical Dry (Monsoon) Forest | 1.5 | 0.7 | 0.2 | 3.05 | - | - | 15% | oak 40%, dark oak 30%, jungle 20%, acacia 10% | stone, terracotta (or local strata) |
| Temperate Deciduous Forest | 1.5 | 0.7 | 0.2 | 4.85 | - | - | 25% | oak 67%, pale oak 33% | calcite, diorite, stone (or local strata) |
| Boreal Forest (True Taiga) | 1.5 | 0.7 | 0.2 | 4.7 | 3.01 | - | 20% | spruce 80%, birch 20% | granite, diorite, andesite, stone (or local strata) |
| Subtropical Evergreen (Humid) Forest | 1.5 | 0.7 | 0.2 | 4.7 | 0.29 | - | 30% | oak | andesite, calcite, stone (or local strata) |
| Kerangas (Heath Forest) *(var.)* | 1.5 | 0.7 | 0.2 | 4.4 | 0.72 | - | 40% | jungle 67%, oak 17%, pale oak 17% | stone, terracotta (or local strata) |
| Bamboo Forest *(var.)* | 1.5 | 0.7 | 0.2 | 0.8 | - | - | 15% | oak 50%, dark oak 50% | stone, terracotta (or local strata) |
| Old-Growth Beech Forest *(var.)* | 1.5 | 0.7 | 0.2 | 4.54 | - | - | 25% | pale oak 80%, oak 20% | calcite, diorite, stone (or local strata) |
| Burned Taiga (Fire Regrowth) *(var.)* | 1.5 | 0.7 | 0.2 | 1.7 | 0.23 | - | 20% | oak 50%, birch 38%, spruce 12% | granite, diorite, andesite, stone (or local strata) |
| Longleaf Pine Flatwoods *(var.)* | 1.5 | 0.7 | 0.2 | 2.15 | 1.09 | - | 30% | spruce 57%, jungle 29%, oak 14% | andesite, calcite, stone (or local strata) |

### Plains & Tallgrass

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Tallgrass Prairie | 2.5 | 0.8 | 0.15 | 0.04 | - | - | - | oak | calcite, diorite, stone (or local strata) |
| Wet Meadow | 0.3 | 0.1 | - | 0.13 | - | - | - | oak | andesite, tuff, stone (or local strata) |
| Heathland / Moorland | 2.5 | 0.8 | 0.15 | 0.26 | 0.3 | - | - | spruce 67%, birch 33% | granite, diorite, andesite, stone (or local strata) |
| Flooded Grassland (Pampas) | 0.3 | 0.1 | - | 0.02 | - | - | - | jungle | andesite, tuff, stone (or local strata) |
| Subalpine Meadow | 10 | 5 | 1.5 | 0.44 | 0.48 | - | - | spruce | granite, diorite, stone, calcite, deepslate, tuff, andesite (or local strata) |
| Flint Hills (Rocky Tallgrass) *(var.)* | 2.5 | 0.8 | 0.15 | 0.1 | - | - | - | oak | calcite, diorite, stone (or local strata) |
| Tussock Sedge Meadow *(var.)* | 0.3 | 0.1 | - | 0.2 | - | - | - | oak | andesite, tuff, stone (or local strata) |
| Juniper Sand Heath *(var.)* | 2.5 | 0.8 | 0.15 | 1.16 | 0.89 | - | - | spruce 80%, oak 20% | granite, diorite, andesite, stone (or local strata) |
| Palm Grassland (Palmares) *(var.)* | 0.3 | 0.1 | - | 0.47 | - | - | - | jungle | andesite, tuff, stone (or local strata) |
| Avalanche Track *(var.)* | 10 | 5 | 1.5 | 1.4 | - | - | - | oak 80%, birch 20% | granite, diorite, stone, calcite, deepslate, tuff, andesite (or local strata) |

### Tundras

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| High Arctic Tundra | 7 | 3 | 0.8 | 0.07 | - | - | - | oak | andesite, tuff, stone (or local strata) |
| Low Arctic Tundra (Shrub Tundra) | 4 | 2 | 0.5 | 2.6 | - | - | - | birch 57%, oak 43% | andesite, tuff, stone (or local strata) |
| Alpine Tundra | 10 | 5 | 1.5 | 0.2 | 0.44 | - | - | spruce | granite, diorite, stone, calcite, deepslate, tuff, andesite (or local strata) |
| Forest-Tundra (Ecotone) | 3 | 1.5 | 0.4 | 1.7 | 0.59 | - | - | spruce 57%, birch 29%, oak 14% | granite, diorite, andesite, stone (or local strata) |
| Wet Sedge Tundra *(var.)* | 7 | 3 | 0.8 | - | - | - | - | - | andesite, tuff, stone (or local strata) |
| Tussock Tundra *(var.)* | 4 | 2 | 0.5 | 0.72 | - | - | - | birch 67%, oak 33% | andesite, tuff, stone (or local strata) |
| Alpine Fellfield *(var.)* | 10 | 5 | 1.5 | - | - | - | - | - | granite, diorite, stone, calcite, deepslate, tuff, andesite (or local strata) |
| Palsa Mire *(var.)* | 3 | 1.5 | 0.4 | 0.88 | 0.14 | - | - | birch 80%, spruce 20% | granite, diorite, andesite, stone (or local strata) |

### Savannas

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Typical (Open) Savanna | 2.5 | 0.8 | 0.15 | 0.52 | - | bones 0.05 | - | acacia | granite, diorite, andesite, stone (or local strata) |
| Wooded Savanna | 2.5 | 0.8 | 0.15 | 1.18 | - | - | - | acacia 80%, jungle 20% | stone, terracotta (or local strata) |
| Thorn Savanna (Veld) | 2.5 | 0.8 | 0.15 | 0.95 | - | bones 0.05 | - | acacia | terracotta (or local strata) |
| Flooded Savanna (Pantanal) | 0.3 | 0.1 | - | 0.55 | - | - | - | jungle 80%, oak 20% | stone, terracotta (or local strata) |
| Montane Savanna | 4 | 1.28 | 0.24 | 0.39 | - | - | - | oak 50%, acacia 38%, mangrove 12% | granite, diorite, andesite, stone (or local strata) |
| Baobab Savanna *(var.)* | 2.5 | 0.8 | 0.15 | 0.74 | - | bones 0.05 | - | acacia | granite, diorite, andesite, stone (or local strata) |
| Mopane Woodland *(var.)* | 2.5 | 0.8 | 0.15 | 1.7 | - | - | - | dark oak 67%, acacia 33% | stone, terracotta (or local strata) |
| Spiny Thicket *(var.)* | 2.5 | 0.8 | 0.15 | 2.04 | - | bones 0.05 | - | acacia | terracotta (or local strata) |
| Murundu Mound Savanna *(var.)* | 0.3 | 0.1 | - | 0.36 | - | - | - | acacia 67%, jungle 33% | stone, terracotta (or local strata) |
| Afroalpine Moorland *(var.)* | 4 | 1.28 | 0.24 | 0.68 | - | - | - | spruce | granite, diorite, andesite, stone (or local strata) |

### Wetlands

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Mangrove Forest | 0.3 | 0.1 | - | 2.12 | - | - | - | oak | andesite, tuff, stone (or local strata) |
| Peat Bog | 0.3 | 0.1 | - | 0.2 | 0.47 | - | 30% | spruce | andesite, tuff, stone (or local strata) |
| Freshwater Marsh | 0.3 | 0.1 | - | 0.07 | - | - | - | oak | andesite, tuff, stone (or local strata) |
| Deepwater Swamp | 0.3 | 0.1 | - | 1.6 | - | - | - | spruce 57%, oak 29%, jungle 14% | andesite, tuff, stone (or local strata) |
| Fen | 0.3 | 0.1 | - | 0.33 | - | - | 30% | oak 57%, birch 43% | calcite, diorite, stone (or local strata) |
| Nipa Palm Swamp *(var.)* | 0.3 | 0.1 | - | 1.3 | - | - | - | jungle 80%, oak 20% | andesite, tuff, stone (or local strata) |
| String Bog (Aapa Mire) *(var.)* | 0.3 | 0.1 | - | 0.13 | 0.45 | - | 30% | spruce | andesite, tuff, stone (or local strata) |
| Reed Bed *(var.)* | 0.3 | 0.1 | - | 0.03 | - | - | - | oak | andesite, tuff, stone (or local strata) |
| Bottomland Hardwood Forest *(var.)* | 0.3 | 0.1 | - | 2.05 | - | - | - | oak 67%, spruce 17%, jungle 17% | andesite, tuff, stone (or local strata) |
| Alder Carr *(var.)* | 0.3 | 0.1 | - | 1.6 | - | - | 30% | birch 80%, oak 20% | calcite, diorite, stone (or local strata) |

### Polar & Ice

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Ice Sheet | none (ice) | | | | | | | | |
| Ice Shelf | none (ice) | | | | | | | | |
| Pack Ice | none (ice) | | | | | | | | |
| Nunataks | 10 | 5 | 1.5 | - | - | - | - | - | deepslate, tuff, andesite (or local strata) |
| Blue Ice Area *(var.)* | none (ice) | | | | | | | | |
| Ice Shelf Melt Ponds *(var.)* | none (ice) | | | | | | | | |
| Ridged Multiyear Ice *(var.)* | none (ice) | | | | | | | | |
| Dry Valley *(var.)* | 10 | 5 | 1.5 | - | - | - | - | - | deepslate, tuff, andesite (or local strata) |

### Azonal & Geological

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Geothermal Fields | 10 | 5 | 1.5 | 0.1 | 0.14 | - | - | oak 67%, spruce 33% | tuff, basalt, andesite (or local strata) |
| Basalt / Ash Plains | 10 | 5 | 1.5 | - | - | - | - | - | basalt, blackstone (or local strata) |
| Lava Tubes | 10 | 5 | 1.5 | - | - | - | - | - | basalt, blackstone (or local strata) |
| Riparian Forest | 1.5 | 0.7 | 0.2 | 3.05 | - | - | 30% | oak 67%, birch 17%, jungle 17% | sandstone (or local strata) |
| Alluvial Fan | 10 | 5 | 1.5 | 0.68 | - | - | - | acacia 57%, oak 43% | granite, diorite, andesite, stone (or local strata) |
| Badlands | 10 | 5 | 1.5 | 0.03 | 0.41 | - | - | oak | stone, andesite |
| Slot Canyons | 10 | 5 | 1.5 | 0.36 | 0.13 | - | - | oak | red sandstone, terracotta (or local strata) |
| Karst (Stone Forests) | 10 | 5 | 1.5 | 0.88 | - | - | - | oak | andesite, calcite, stone (or local strata) |
| Salt Flats (Playa) | 0.6 | 0.2 | - | - | - | bones 0.08 | - | - | sandstone (or local strata) |
| Inselbergs (Monadnocks) | 10 | 5 | 1.5 | 0.33 | - | - | - | acacia 50%, jungle 25%, oak 25% | granite, diorite, andesite, stone, terracotta (or local strata) |
| Travertine Terraces *(var.)* | 10 | 5 | 1.5 | 0.07 | - | - | - | oak | tuff, basalt, andesite (or local strata) |
| Mossy Lava Field *(var.)* | 10 | 5 | 1.5 | - | - | - | - | - | basalt, blackstone (or local strata) |
| Kipuka Forest *(var.)* | 10 | 5 | 1.5 | 4.7 | - | - | - | dark oak 40%, jungle 40%, oak 20% | basalt, blackstone (or local strata) |
| Desert Palm Oasis *(var.)* | 1.5 | 0.7 | 0.2 | 1.85 | - | - | 30% | jungle 80%, acacia 20% | sandstone (or local strata) |
| Cactus Bajada *(var.)* | 10 | 5 | 1.5 | 0.95 | - | - | - | acacia | granite, diorite, andesite, stone (or local strata) |
| Painted Hills *(var.)* | 10 | 5 | 1.5 | - | - | - | - | - | stone, andesite |
| Slickrock Domes *(var.)* | 10 | 5 | 1.5 | 0.26 | 0.45 | - | - | oak 80%, spruce 20% | sandstone, red sandstone |
| Limestone Pavement *(var.)* | 10 | 5 | 1.5 | 0.52 | - | - | - | oak | calcite, diorite, stone |
| Gypsum Dune Field *(var.)* | 0.6 | 0.2 | - | - | - | bones 0.08 | - | - | sandstone (or local strata) |
| Balancing Rock Hills *(var.)* | 10 | 5 | 1.5 | 0.39 | - | - | - | acacia 80%, jungle 20% | granite, diorite, andesite, stone |

### Transitional

| Biome | Pebbles | Rocks | Boulders | Sticks | Pinecones | Shells / bones / driftwood | Mossy | Stick woods | Rock palette |
|---|---|---|---|---|---|---|---|---|---|
| Coral Reef | 1 | 0.3 | - | - | - | shells 3 | - | oak 50%, birch 50% | stone, andesite |
| Tropical Sea | 1 | 0.3 | - | - | - | shells 3 | - | oak 50%, birch 50% | stone, andesite |
| Temperate Sea | 2 | 0.6 | 0.1 | - | - | shells 1.5 | - | oak 50%, birch 50% | stone, andesite |
| Cold Sea | 3 | 1 | 0.2 | - | - | shells 0.5 | - | oak 50%, birch 50% | stone, andesite |
| Polar Sea | 3 | 1.2 | 0.3 | - | - | - | - | oak 50%, birch 50% | stone, andesite |
| Sandy Beach | 1.5 | 0.2 | - | - | - | shells 7, driftwood 1.2 | - | oak 33%, birch 33%, jungle 33% | sandstone (or local strata) |
| Shingle Beach | 20 | 5 | 0.5 | - | - | shells 1.5, driftwood 1 | - | oak 50%, birch 50% | andesite, tuff, stone (or local strata) |
| Sea Cliffs | 10 | 5 | 1.5 | 0.07 | 0.41 | - | - | spruce | diorite, calcite, sandstone, andesite, tuff, stone (or local strata) |
| Alpine Scree | 10 | 5 | 1.5 | - | - | - | - | - | granite, diorite, stone, calcite, deepslate, tuff, andesite (or local strata) |
| Alpine Glacier | none (ice) | | | | | | | | |
| Subalpine Forest | 2.4 | 1.12 | 0.32 | 4.54 | 3.63 | - | 15% | spruce | granite, diorite, stone, calcite, deepslate, tuff, andesite (or local strata) |
| Hemiboreal Mixed Forest | 1.5 | 0.7 | 0.2 | 4.4 | 1.76 | - | 20% | spruce 50%, birch 25%, oak 25% | granite, diorite, andesite, stone (or local strata) |
| Montane Conifer Forest | 2.4 | 1.12 | 0.32 | 2.38 | 1.67 | - | 15% | spruce | granite, diorite, andesite, stone (or local strata) |
| Mediterranean Woodland (Maquis) | 4 | 1.6 | 0.35 | 2 | 0.13 | - | - | oak 50%, dark oak 38%, spruce 12% | calcite, diorite, stone (or local strata) |
| Pinyon-Juniper Woodland | 4 | 1.6 | 0.35 | 1.48 | 0.82 | - | - | oak 67%, spruce 33% | red sandstone, terracotta (or local strata) |
| Mixed-Grass Prairie | 2.5 | 0.8 | 0.15 | 0.03 | - | - | - | oak | sandstone (or local strata) |
| Salt Marsh | 0.3 | 0.1 | - | - | - | - | - | - | andesite, tuff, stone (or local strata) |
| Oak Savanna | 2.5 | 0.8 | 0.15 | 1.19 | - | - | - | oak | calcite, diorite, stone (or local strata) |
| Aspen Parkland | 2.5 | 0.8 | 0.15 | 1.85 | 0.16 | - | - | birch 67%, spruce 17%, oak 17% | granite, diorite, andesite, stone (or local strata) |
| Lichen Woodland (Open Taiga) | 4 | 2 | 0.6 | 2.08 | 1.16 | - | - | spruce 80%, birch 20% | granite, diorite, andesite, stone (or local strata) |
| Eucalypt Forest | 1.5 | 0.7 | 0.2 | 3.95 | - | - | 5% | birch 80%, oak 20% | sandstone (or local strata) |
| Coral Lagoon *(var.)* | 1 | 0.3 | - | - | - | shells 3 | - | oak 50%, birch 50% | stone, andesite |
| Tropical Seagrass Meadow *(var.)* | 1 | 0.3 | - | - | - | shells 3 | - | oak 50%, birch 50% | stone, andesite |
| Kelp Forest *(var.)* | 2 | 0.6 | 0.1 | - | - | shells 1.5 | - | oak 50%, birch 50% | stone, andesite |
| Iceberg Alley *(var.)* | 3 | 1 | 0.2 | - | - | shells 0.5 | - | oak 50%, birch 50% | stone, andesite |
| Polynya *(var.)* | 3 | 1.2 | 0.3 | - | - | - | - | oak 50%, birch 50% | stone, andesite |
| Coastal Dune Field *(var.)* | 1.5 | 0.2 | - | 0.07 | 0.41 | shells 7, driftwood 1.2 | - | spruce 80%, jungle 20% | sandstone (or local strata) |
| Black Sand Beach *(var.)* | 20 | 5 | 0.5 | - | - | shells 1.5, driftwood 1 | - | oak 50%, birch 50% | basalt, blackstone (or local strata) |
| White Chalk Cliffs *(var.)* | 10 | 5 | 1.5 | 0.07 | 0.41 | - | - | spruce | diorite, calcite |
| Rock Glacier *(var.)* | 10 | 5 | 1.5 | - | - | - | - | - | granite, diorite, stone, calcite, deepslate, tuff, andesite (or local strata) |
| Debris-Covered Glacier *(var.)* | none (ice) | | | | | | | | |
| Larch-Stone Pine Forest *(var.)* | 2.4 | 1.12 | 0.32 | 3.88 | 1.34 | - | 15% | spruce | granite, diorite, stone, calcite, deepslate, tuff, andesite (or local strata) |
| Silver Birch Forest *(var.)* | 1.5 | 0.7 | 0.2 | 4.33 | 0.3 | - | 20% | birch 80%, spruce 20% | granite, diorite, andesite, stone (or local strata) |
| Giant Sequoia Grove *(var.)* | 2.4 | 1.12 | 0.32 | 2.71 | 1.94 | - | 15% | spruce 80%, oak 20% | granite, diorite, andesite, stone (or local strata) |
| Dehesa (Oak Pasture) *(var.)* | 4 | 1.6 | 0.35 | 0.8 | - | - | - | dark oak 67%, oak 17%, spruce 17% | calcite, diorite, stone (or local strata) |
| Gambel Oak Scrub *(var.)* | 4 | 1.6 | 0.35 | 2.35 | 0.05 | - | - | oak | red sandstone, terracotta (or local strata) |
| Prairie Potholes *(var.)* | 2.5 | 0.8 | 0.15 | 0.1 | - | - | - | oak | sandstone (or local strata) |
| Tidal Mudflats *(var.)* | 0.3 | 0.1 | - | - | - | - | - | - | andesite, tuff, stone (or local strata) |
| Oak Barrens *(var.)* | 2.5 | 0.8 | 0.15 | 1.02 | 0.1 | - | - | oak 80%, spruce 20% | calcite, diorite, stone (or local strata) |
| Quaking Aspen Grove *(var.)* | 2.5 | 0.8 | 0.15 | 4.33 | 0.33 | - | - | birch 80%, spruce 20% | granite, diorite, andesite, stone (or local strata) |
| Black Spruce Muskeg *(var.)* | 4 | 2 | 0.6 | 1.93 | 1.06 | - | - | spruce 80%, birch 20% | granite, diorite, andesite, stone (or local strata) |
| Grassy Gum Woodland *(var.)* | 1.5 | 0.7 | 0.2 | 1.4 | - | - | 5% | birch 80%, oak 20% | sandstone (or local strata) |


## Turning them off, and older worlds

- **Config:** `worldgen.ground_decorations` in `config/terrain-diffusion-mc.properties` (default `true`). Set it to
  `false` to stop placing decorations in chunks generated from then on; chunks already generated keep theirs.
- **New worlds only:** decorations belong to *decor version 1*. Each world stores its version as `decor_version`
  when it is created. Worlds created before this version have decor version 0 and never get ground decorations
  (nor the new palm and cypress shapes), so newly explored chunks still match the old ones. The server log reports
  the world's decor version and whether ground decorations are on.
- Decorations already in the world are ordinary blocks: break them, pick them up and place them like any other.


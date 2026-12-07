# Geology

What lies under the ground in a Terrain Diffusion world: rock layers that change from region to region, a folded
crystalline basement with granite plutons, quartz veins and kimberlite pipes, and ores that sit in the rocks they
belong to instead of in vanilla's uniform height bands. This page also covers the rock you see on cliffs and scree
slopes.

Contents:
- [At a glance](#at-a-glance)
- [What a column is made of](#what-a-column-is-made-of)
- [Geological provinces](#geological-provinces)
- [How the layers are arranged](#how-the-layers-are-arranged)
- [The rock layers of each province](#the-rock-layers-of-each-province)
- [The basement](#the-basement)
- [The ocean floor](#the-ocean-floor)
- [The deep crust (deepslate)](#the-deep-crust-deepslate)
- [Ores](#ores)
- [Where to look for each ore](#where-to-look-for-each-ore)
- [What vanilla underground features remain](#what-vanilla-underground-features-remain)
- [Rock on the surface](#rock-on-the-surface)
- [Notes and limitations](#notes-and-limitations)

Related pages: [[Terrain and Scales]] · [[Rivers and Lakes]] · [[Biome Selection]] · [[Biome Catalogue]] ·
[[Ground Decorations]]

---

## At a glance

- The world is divided into **geological provinces** about **22 km** across: volcanic, sandstone, limestone, granite
  shield, soft sediment (coal basins) and ordinary platform. Deep ocean floor has its own column.
- Each province has a **cover** of sedimentary or volcanic layers (formations) over a crystalline **basement**.
- **Thicknesses are real metres**, converted with the world scale. A 150 m limestone is 10 blocks thick at scale 2
  and 30 at scale 6, and every layer sits at the same real elevation at every scale.
- Layers **fold gently** over kilometres and are **lifted under high ground**, so hillsides, valley sides and
  mountain flanks cut through many layers.
- The basement is **foliated gneiss and schist** in steep bands, cut by **granite plutons**, **quartz veins with gold**
  and **banded iron formations**. Old shields have **kimberlite pipes with diamonds**.
- **Ores follow their host rocks**: coal in coal measures, iron in ironstone and limestone, copper in red beds and
  andesite, redstone in volcanic tuff, lapis in marble, gold in quartz veins, diamonds in kimberlite and the deep crust,
  emeralds in high mountain basement.
- **Deepslate** starts 63 blocks below sea level, as in vanilla, and always carries iron, redstone, gold, lapis and
  diamonds, so no region is without them.
- Cliffs show these same layers, so a mountainside exposes the strata you find when you dig.

## What a column is made of

From the top of a column down:

| Part | What it is |
|---|---|
| **Surface layers** | The biome's own ground: the top block, the soil under it and, in some biomes, a thicker layer below (sandstone under desert sand, ice under firn, basalt under lava fields, terracotta bands in badlands and so on). See [[Biome Catalogue]]. On steep slopes this is replaced by scree or bare rock (see [Rock on the surface](#rock-on-the-surface)). |
| **Strata** | Everything else above the deep crust: the cover formations of the province, the basement, plutons, veins, pipes and the ores in them. |
| **Deep crust** | Deepslate with tuff lenses and the deep ores, from 63 blocks below sea level down. |
| **Bedrock floor** | Bedrock at the bottom of the world, fading out over the lowest 5 blocks as in vanilla. |

The strata are not placed by features after the terrain is built: they are the rock the terrain is made of (a
surface rule, `terrain-diffusion-mc:strata`, fills every underground block). There is no plain stone filler.

## Geological provinces

Every column belongs to one province. Provinces are cells about **22 km** across whose borders are warped at a
regional scale (about 18 km) and an outcrop scale (about 1.5 km), so contacts wander like real geological borders
instead of running straight. The province map depends only on the position: it does not change with the world seed
or the terrain, and it is the same in every session.

| Province | Share of the map (about) | Cover | Typical landscape it feeds |
|---|---|---|---|
| **Ordinary platform** | 47% | 1300 m of grey shale, sandstone, limestone, mudstone and arkose | most land |
| **Sandstone (plateau)** | 14% | 2600 m of strongly coloured sandstones, shales and limestones, Colorado Plateau style | sandy heaths and plains, Kerangas, Sandhills Prairie, kwongan |
| **Limestone (karst)** | 13% | 2000 m of massive limestone, chalk, marl, dolomite and marble | Flint Hills, bristlecone pines on dolomite, chalk Sea Cliffs |
| **Granite (shield)** | 12% | only 120 m of arkose and shale over the basement | Inselbergs and Balancing Rock Hills, shingle beaches, sandy oak barrens |
| **Soft sediment (basin)** | 9% | 3000 m of mudstone, red beds and thick coal measures | renosterveld on shale, sandhills, heath |
| **Volcanic** | 5% | 1600 m of basalt and andesite flows, tuff and breccia | Basalt Scabland, black sand beaches, volcanic biomes |

The shares follow from the thresholds the code applies to the province noise; any one area can differ. Provinces also steer
which biome variants appear (see [[Biome Selection]]).

**Ocean floor.** Where the mean elevation within about 1 km is deeper than **900 m below sea level**, the column is
ocean crust instead of the province's (see [The ocean floor](#the-ocean-floor)). Shallower seas and continental
shelves keep their province's layers.

## How the layers are arranged

- **A repeating stack.** Each province's formations are stacked in a fixed order and the stack **repeats with depth**
  (as real basins fill cycle after cycle), and also upwards. The length of one cycle is the sum of the formation
  thicknesses (see the tables below). Below the cover lies the basement.
- **Lifted under high ground.** The whole stack is raised by **60% of the mean elevation within about 1 km**. A layer
  that lies at sea level in a lowland lies 1200 m higher under a 2000 m high region. Valley sides and mountain flanks
  therefore cut across many layers, and coal seams crop out along hillsides.
- **Gentle folds.** On top of that the layers bend up and down in long, gentle folds (wavelengths of roughly 9 km and
  2.2 km). How strong the folding is depends on the province:

  | Province | Fold amplitude |
  |---|---|
  | Ordinary platform | 220 m |
  | Limestone | 160 m |
  | Soft sediment | 120 m |
  | Granite shield | 60 m |
  | Sandstone | 40 m (almost flat-lying) |
  | Volcanic | 25 m |
  | Ocean floor | 20 m |

- **Bed sets.** Inside a formation the rock alternates between its main and its secondary rock in **bed sets two
  blocks thick**. The bed boundaries undulate over a few hundred metres and the beds pinch out sideways, so the
  pattern changes as you follow a cliff.
- **Marker beds.** Some formations carry thin recurring beds: coal seams, ironstone, chert-like tuff, orange
  interbeds. Each has its own real thickness and spacing and comes and goes along its length (present along only part
  of it). A bed thinner than one block is drawn **one block thick** and spaced out by the same factor, so it keeps its
  real share of the rock at every scale: a 2 m coal seam every 40 m is 5% of the coal measures whether a block is 15 m
  or 4 m.
- **Thin formations.** A formation thinner than one block (the 5 m flow top of the volcanic pile at scale 2, for
  example) still appears, but only in some cycles and places.

### Layer thickness in blocks

One block is `30 / scale` metres, so the same rock is thicker in blocks at higher scales:

| Real thickness | Scale 1 | Scale 2 | Scale 4 | Scale 6 | Scale 8 |
|---|---|---|---|---|---|
| 30 m | 1 | 2 | 4 | 6 | 8 |
| 100 m | 3.3 | 6.7 | 13.3 | 20 | 26.7 |
| 150 m | 5 | 10 | 20 | 30 | 40 |
| 480 m | 16 | 32 | 64 | 96 | 128 |
| 1000 m | 33 | 67 | 133 | 200 | 267 |

## The rock layers of each province

Formations are listed from the top of a cycle downwards. "Secondary" is the rock of the alternating bed sets, with its
share of the formation. Ore figures are the share of the formation's blocks that are ore (see [Ores](#ores)).
Block counts are for scale 2 and scale 8.

### Sandstone province (plateau)

Flat-lying, strongly coloured sandstones, shales and limestones. Cycle: **950 m** (63 blocks at scale 2, 253 at
scale 8). Cover: **2600 m**.

| Formation | Thickness | Blocks (2 / 8) | Main rock | Secondary (share) | Beds and ores |
|---|---|---|---|---|---|
| Cap limestone | 70 m | 4.7 / 18.7 | diorite | calcite (35%) | |
| White sandstone | 110 m | 7.3 / 29.3 | sandstone | smooth sandstone (30%) | |
| Red shale | 80 m | 5.3 / 21.3 | red terracotta | terracotta (30%) | |
| Red sandstone | 220 m | 14.7 / 58.7 | red sandstone | smooth red sandstone (25%) | orange terracotta interbeds (3 m every 30 m, along about 70% of their length); copper 0.25% |
| Grey limestone | 150 m | 10 / 40 | stone | andesite (30%) | iron 0.3% |
| Green shale | 90 m | 6 / 24 | tuff | green terracotta (25%) | iron 0.15% |
| Coal shale | 160 m | 10.7 / 42.7 | light gray terracotta | gray terracotta (30%) | **coal seams** in gray terracotta (2.5 m every 45 m, along about 60%; 70% of the seam is coal ore) |
| Brown sandstone | 70 m | 4.7 / 18.7 | brown terracotta | sandstone (40%) | |

### Limestone province (karst country)

A carbonate platform: thick limestones, chalk, marl, dolomite, and marble at depth. Cycle: **605 m** (40 blocks at
scale 2, 161 at scale 8). Cover: **2000 m**.

| Formation | Thickness | Blocks (2 / 8) | Main rock | Secondary (share) | Beds and ores |
|---|---|---|---|---|---|
| Massive limestone | 220 m | 14.7 / 58.7 | stone | diorite (20%) | tuff beds (chert-like, 1 m every 35 m, along about 50%); iron 0.15% |
| Chalk | 90 m | 6 / 24 | calcite | diorite (25%) | |
| Marl | 40 m | 2.7 / 10.7 | white terracotta | light gray terracotta (40%) | |
| Dolomite | 150 m | 10 / 40 | andesite | stone (30%) | iron 0.4% |
| Shale | 45 m | 3 / 12 | gray terracotta | tuff (20%) | thin coal seams in gray terracotta (1.5 m every 45 m, along about 30%; 80% coal) |
| Marble | 60 m | 4 / 16 | calcite | polished diorite (20%) | **lapis 0.5%** |

### Soft sediment province (foreland and coal basin)

Mudstones, red beds and thick, cyclic coal measures with ironstone. Cycle: **960 m** (64 blocks at scale 2, 256 at
scale 8). Cover: **3000 m**.

| Formation | Thickness | Blocks (2 / 8) | Main rock | Secondary (share) | Beds and ores |
|---|---|---|---|---|---|
| Mudstone | 70 m | 4.7 / 18.7 | packed mud | brown terracotta (30%) | |
| Red beds | 160 m | 10.7 / 42.7 | red terracotta | red sandstone (35%) | copper 0.15% |
| **Coal measures** | 480 m | 32 / 128 | gray terracotta | sandstone (25%) | **coal seams** in gray terracotta (2 m every 40 m, along about 65%; 75% coal) and **ironstone beds** in brown terracotta (1.5 m every 65 m, along about 45%; 35% iron ore) |
| Limestone | 110 m | 7.3 / 29.3 | stone | andesite (20%) | iron 0.25% |
| Siltstone | 140 m | 9.3 / 37.3 | brown terracotta | light gray terracotta (30%) | iron 0.3% |

### Volcanic province

A volcanic pile of basalt and andesite flows, tuff and breccia, with porphyry copper and cinnabar (redstone). Cycle:
**164 m** (11 blocks at scale 2, 44 at scale 8). Cover: **1600 m**.

| Formation | Thickness | Blocks (2 / 8) | Main rock | Secondary (share) | Beds and ores |
|---|---|---|---|---|---|
| Basalt flow | 35 m | 2.3 / 9.3 | basalt | smooth basalt (15%) | iron 0.15% |
| Tuff | 14 m | 0.9 / 3.7 | tuff | none | **redstone 0.8%** |
| Basalt flow | 50 m | 3.3 / 13.3 | basalt | smooth basalt (12%) | iron 0.15% |
| Flow top | 5 m | 0.3 / 1.3 | red terracotta | blackstone (30%) | |
| Andesite | 40 m | 2.7 / 10.7 | andesite | tuff (20%) | **copper 0.7%**, gold 0.05% |
| Breccia | 20 m | 1.3 / 5.3 | blackstone | tuff (30%) | redstone 0.3% |

### Granite province (crystalline shield)

Only a thin cover over the basement, which has the most plutons, quartz-gold veins, banded iron and kimberlite pipes.
Cycle and cover: **120 m** (8 blocks at scale 2, 32 at scale 8).

| Formation | Thickness | Blocks (2 / 8) | Main rock | Secondary (share) | Beds and ores |
|---|---|---|---|---|---|
| Arkose | 60 m | 4 / 16 | granite | andesite (40%) | |
| Shale | 60 m | 4 / 16 | stone | tuff (20%) | |

### Ordinary platform

Grey shales, sandstones and limestones over basement. Cycle: **370 m** (25 blocks at scale 2, 99 at scale 8). Cover:
**1300 m**.

| Formation | Thickness | Blocks (2 / 8) | Main rock | Secondary (share) | Beds and ores |
|---|---|---|---|---|---|
| Shale | 110 m | 7.3 / 29.3 | stone | tuff (20%) | thin coal seams in tuff (1.2 m every 25 m, along about 45%; 75% coal); coal 0.4%, iron 0.15% |
| Sandstone | 70 m | 4.7 / 18.7 | andesite | stone (30%) | copper 0.2% |
| Limestone | 100 m | 6.7 / 26.7 | stone | diorite (30%) | iron 0.5% |
| Mudstone | 60 m | 4 / 16 | tuff | stone (40%) | iron 0.2% |
| Arkose | 30 m | 2 / 8 | granite | andesite (50%) | |

### How often a seam turns up

Because thin beds are drawn one block thick and spaced out to keep their share, in blocks they recur at a fixed rhythm
at every scale (where present along their length, and only inside their own formation):

| Bed | One block in every |
|---|---|
| Coal seam, soft sediment coal measures | 20 blocks |
| Coal seam, sandstone coal shale | 18 blocks |
| Coal seam, ordinary shale | about 21 blocks |
| Coal seam, limestone shale | 30 blocks |
| Ironstone bed, coal measures | about 43 blocks |
| Orange interbed, red sandstone | 10 blocks |
| Tuff bed, massive limestone | 35 blocks |

A formation thinner than that rhythm still holds a seam in a share of its cycles.

## The basement

Below the cover (and wherever erosion or a deep valley reaches it) lies the crystalline basement.

- **Gneiss and schist.** Foliated rock in **steeply dipping bands (about 57°)** at least 55 m (and at least about 4
  blocks) wide. The strike (the direction the bands run) is fixed per world but bent by a smooth warp, so it swings by
  tens of degrees and the band spacing varies. Each band is one rock:

  | Rock | Share of bands |
  |---|---|
  | Granite (pink, granitic gneiss) | 30% |
  | Andesite (grey) | 28% |
  | Diorite (kept rare as bright bands) | 16% |
  | Stone | 14% |
  | Deepslate (dark) | 12% |

- **Banded iron formations.** Some bands (2% in sandstone, limestone, soft sediment and ordinary provinces, 5% in
  granite shields, none in volcanic provinces) are banded iron: in the middle 60% of such a band, 28% of the blocks are
  **iron ore** and the rest are thin alternating layers of red terracotta (jasper) and deepslate.
- **Quartz veins with gold.** Thin veins, one block thick, cut across the foliation about every 180 m. Whether a vein
  is present depends on the province (50% of veins in granite shields, 25% in sandstone, limestone, soft sediment and
  ordinary provinces, 15% in volcanic provinces, none on the ocean floor) and it comes and goes along its length. Vein
  blocks are calcite (quartz) with **7% gold ore**.
- **Granite plutons.** Dome-shaped bodies of granite rise from the depths, about 2.6 km scale, steep-sided from their
  margins. They may push up into the lower part of the cover, but their roof always stays at least 35% of the cover
  thickness below the stack's (lifted and folded) reference level. Granite shields have the most plutons, then ordinary platforms, then the
  sedimentary provinces, and volcanic provinces the fewest. Pluton granite has the odd dark diorite enclave and
  pockets of **iron (0.15%)**, **copper (0.12%)** and **gold (0.07%)**.
- **Kimberlite pipes.** In **granite shields** (30% of 1.5 km cells) and **ordinary platforms** (12% of cells) a
  vertical pipe 4 to 8 blocks across runs through the whole column, from the deep crust to the surface. A pipe is
  **tuff** (deepslate in the deep crust) with **diamond ore**. Diamonds get richer with depth: about 0.18% of the
  blocks from about 19 blocks above sea level upwards, about 0.36% at sea level, about 1% some 64 blocks below the sea
  and 1.2% from about 90 blocks below the sea down. A pipe shows on a cliff or in a hillside as a round column of tuff.
- **Emerald pegmatites.** Basement rock lying **above 1500 m** real elevation has rare pockets of **emerald ore**
  (0.06%).
- **Basement ores.** Besides the above, the basement holds scattered pockets:

  | Province | Iron | Copper | Gold | Redstone | Lapis |
  |---|---|---|---|---|---|
  | Sandstone, limestone, soft sediment, ordinary | 0.35% | 0.12% | 0.045% | 0.06% | 0.02% |
  | Granite shield | 0.35% | 0.08% | 0.1% | 0.05% | 0.03% |
  | Volcanic | 0.2% | 0.4% | 0.08% | 0.15% | |
  | Ocean floor | 0.15% | 0.2% | 0.03% | | |

### Where the basement comes near the surface

The basement starts one cover thickness below the top of the (lifted and folded) stack. In practice:

- In **granite shields** the cover is only 120 m, so the basement, veins and pipes are close under your feet and show
  on many cliffs.
- In the other provinces the cover is 1.3 to 3 km thick. Under lowland the basement then usually lies deeper than the
  deep crust begins (945 m below the sea at scale 2, less at higher scales; see
  [The deep crust](#the-deep-crust-deepslate)), so you dig from the cover straight into deepslate. Under high ground the stack
  is lifted, and the basement may appear above the deepslate.

## The ocean floor

Where the sea is deep (the mean elevation within about 1 km is below -900 m), the column is ocean crust:

- **220 m of pelagic clay**: clay, with packed mud as the secondary rock (30%).
- Below it, **basaltic crust**: basalt in bands (at least 12 m, and at least one block, thick), every fourth band
  smooth basalt, with pockets of copper (0.2%), iron (0.15%) and gold (0.03%).
- Ocean crust has no plutons, veins or banded iron, and no kimberlite pipes.

## The deep crust (deepslate)

- **Deepslate begins 63 blocks below sea level**, with the usual dithered transition over 8 blocks above it (the higher
  in that band, the rarer the deepslate). At scales 1 to 6 that is Y 0 to 8, as in vanilla. At scales 7 and 8, where
  the sea is lower, it moves down with the sea (Y -383 at scale 7, Y -719 at scale 8). See
  [[Terrain and Scales]].
- The deep crust is deepslate with occasional **tuff lenses**, as in vanilla's deep layer.
- It carries the deep ores **everywhere**, whatever the province:

  | Ore | Share of deepslate blocks |
  |---|---|
  | Redstone | 0.3% |
  | Iron | 0.25% |
  | Gold | 0.1% |
  | Lapis | 0.06% |
  | Diamond | 0.035% |

  These are the deepslate variants of the ores. There is no coal, copper or emerald in the deep crust.

Because the deep crust starts at a fixed number of blocks below the sea, it begins at a different real depth at each
scale, and the strata above it are a thinner slice of the province's column at higher scales:

| Scale | Deepslate begins (real depth below sea level) |
|---|---|
| 1 | 1890 m |
| 2 | 945 m |
| 3 | 630 m |
| 4 | 473 m |
| 5 | 378 m |
| 6 | 315 m |
| 7 | 270 m |
| 8 | 236 m |

## Ores

**How ore is placed.** Apart from the seams and beds above, ore comes in pockets: the rock is divided into cells of
6 x 4 x 6 blocks, and each cell holds at most one ragged, slightly flattened blob with a radius of 1 to 2.6 blocks
(about 78% of the blocks inside the blob are ore). The chance of a blob is set so that ore makes up the listed share
of its host rock's blocks. Pocket sizes are in blocks, so at every scale a pocket looks the same, while thicker
formations at higher scales hold more of them.

**Stone or deepslate ore.** Ore in the cover, the basement and plutons is the ordinary (stone) variant, whatever rock
it sits in. Ore in the deep crust is the deepslate variant. Kimberlite diamonds take the deepslate variant inside the
deep crust.

**Ore by host rock:**

| Ore | Host rocks |
|---|---|
| **Coal** | Coal seams of coal measures (soft sediment basins, richest), coal shale (sandstone provinces), shale (ordinary platform, also as pockets, 0.4%) and the shale of limestone provinces |
| **Iron** | Ironstone beds of coal measures; limestones and dolomites (up to 0.5%); siltstone, shales and basalt flows; banded iron formations (28% of their core); the basement, plutons, ocean crust and the deep crust |
| **Copper** | Red sandstone and red beds (0.15 to 0.25%), ordinary sandstone (0.2%), volcanic andesite (porphyry, 0.7%), volcanic basement (0.4%), plutons, ocean crust |
| **Redstone** | Volcanic tuff (as cinnabar, 0.8%) and breccia (0.3%); the basement; the deep crust (0.3%) |
| **Lapis** | Marble of the limestone provinces (0.5%); traces in the basement; the deep crust |
| **Gold** | Quartz veins of the basement (7% of vein blocks); plutons; basement pockets (most in granite shields); volcanic andesite; the deep crust |
| **Diamond** | Kimberlite pipes in granite shields and ordinary platforms (richer with depth); the deep crust (0.035%) |
| **Emerald** | Basement pegmatites above 1500 m elevation (0.06%) |

## Where to look for each ore

- **Coal**: hills and valley sides in **soft sediment basins** (coal measures are 480 m thick, with a seam every 20
  blocks) and sandstone plateaus. The layers are lifted under high ground, so seams crop out along valley sides and
  mountain flanks: the coal formed in lowland swamps, and uplift and erosion bring it to the surface.
- **Iron**: almost everywhere. Richest in limestone and dolomite, in the ironstone beds of coal basins and in banded
  iron formations of the basement (most in granite shields). Every region has iron in the deep crust.
- **Copper**: red rock country (red sandstone, red beds) and **volcanic provinces** (andesite flows and the volcanic
  basement).
- **Redstone**: the tuff and breccia layers of **volcanic provinces**, close to the surface; otherwise deep in the
  deepslate.
- **Lapis**: the **marble** at the bottom of each limestone cycle in karst country; otherwise deep in the deepslate.
- **Gold**: quartz veins and plutons, most of all in **granite shields**, where the basement is near the surface;
  otherwise deep in the deepslate.
- **Diamonds**: **kimberlite pipes** (round columns of tuff 4 to 8 blocks across) in granite shields and ordinary
  platforms, best dug deep; otherwise deep in the deepslate.
- **Emeralds**: basement rock above 1500 m. The basement reaches that high mainly in granite shield mountains, where
  the cover is thin (roughly where the mean elevation of the region is above about 2.7 km), and only in very high
  ranges elsewhere.

## What vanilla underground features remain

| Feature | In Terrain Diffusion worlds |
|---|---|
| Vanilla ore bands (coal, iron, copper, gold, redstone, lapis, diamond, emerald) | **Not placed**: ores come from the geology |
| Dirt, gravel, granite, diorite, andesite and tuff blobs | **Not placed**: the rock comes from the geology |
| Infested stone (silverfish) | Kept in 27 mountain biomes: Afroalpine Moorland, Alpine Fellfield, Alpine Glacier, Alpine Scree, Alpine Steppe, Alpine Tundra, Avalanche Track, Balancing Rock Hills, Bofedal, Bristlecone Pine Woodland, Montane (Cloud) Rainforest, Debris-Covered Glacier, Dry Valley, Elfin Cloud Forest, Giant Sequoia Grove, Inselbergs, Kobresia Sedge Meadow, Larch-Stone Pine Forest, Montane Chaparral, Montane Conifer Forest, Montane Savanna, Mountain Hemlock Parkland, Nunataks, High-Altitude (Puna) Desert, Rock Glacier, Subalpine Forest, Subalpine Meadow |
| Amethyst geodes, dungeons | Kept in every biome |
| Sand, clay and gravel disks under water, underwater magma | Kept in every biome |
| Carved caves and canyons, water springs | Kept, but held below the surface (see [[Terrain and Scales]]) |
| Lava springs and underground lava lakes | Kept deep only (see [[Terrain and Scales]]) |
| Dripstone | Only in Karst (Stone Forests), Limestone Pavement, Lava Tubes and Kipuka Forest |

## Rock on the surface

### Cliffs: the strata

Steep ground loses its soil (the slope limits per biome group are on [[Terrain and Scales]]). Above the second limit
the ground is **bare rock**, and in almost every biome that rock is **the strata described above**: the same
formations, beds, ores, pipes and basement you would find by digging. Ore can therefore crop out on a cliff. Under the
scree band there is rock straight away, not soil.

**Moss.** In forest biomes, and in biomes with the mossy rock palette, bare cliffs get patches of moss blocks over the
strata.

**Biomes that keep their own rock.** A few biomes are defined by their rock and show it on cliffs instead of the
strata:

| Biome | Cliff rock |
|---|---|
| Badlands, Painted Hills | vanilla badlands terracotta bands |
| Ice Sheet, Alpine Glacier, Blue Ice Area, Debris-Covered Glacier | packed ice with blue ice |
| Slickrock Domes | sandstone, smooth sandstone and smooth red sandstone |
| Limestone Pavement | calcite and diorite in stone |
| White Chalk Cliffs | calcite with diorite |
| Balancing Rock Hills | granite, diorite and andesite in stone |

Seas, Coral Reef, Ice Shelf and Pack Ice (and their variants) have no slope rule.

### Scree: regional rock palettes

Between the two slope limits lies **scree**: loose fragments with outcrops of rock (the strata, or the biome's own
rock above) between them. Each biome has a **rock palette** that names the kind of rock its country is made of; the
palette decides what the loose fragments are:

| Scree kind | Loose fragments | Palettes that give it |
|---|---|---|
| Badlands | red sand, coarse dirt, terracotta bands | badlands bands |
| Ice | gravel, with ice | ice |
| Red rock | red sand, coarse dirt | red rock (red sandstone), ironstone, laterite (red and orange terracotta) |
| Sandstone | sand, gravel | sandstone, quartzite |
| Volcanic | gravel, tuff | basalt, volcanic (tuff and smooth basalt) |
| Limestone and mountain | gravel, calcite | limestone, karst, chalk, mountain |
| Forest | coarse dirt, moss block, gravel | any palette without one of the rocks above, in a forest biome; the mossy palette |
| Ordinary | gravel, cobblestone, coarse dirt | grey, granite, dark, alpine (outside forests) |

The kinds are checked in the order listed, so a forest on limestone gets limestone scree and a forest on red rock gets
red rock scree.

**The scree of every biome:**

| Scree kind | Biomes |
|---|---|
| Badlands | Badlands, Painted Hills |
| Ice | Ice Sheet, Alpine Glacier, Blue Ice Area, Debris-Covered Glacier |
| Red rock | Mallee, Subtropical (Hot) Desert, Cold Desert, Tropical Moist Forest, Tropical Dry (Monsoon) Forest, Wooded Savanna, Thorn Savanna, Flooded Savanna, Slot Canyons, Inselbergs, Pinyon-Juniper Woodland, Hamada, Takyr, Kerangas, Bamboo Forest, Mopane Woodland, Spiny Thicket, Murundu Mound Savanna, Slickrock Domes, Gambel Oak Scrub |
| Sandstone | Coastal Sage Scrub, Maritime Chaparral, Fynbos, Temperate Shortgrass Prairie, Subtropical (Warm) Steppe, Coastal Desert, Riparian Forest, Salt Flats, Sandy Beach, Sea Cliffs, Mixed-Grass Prairie, Eucalypt Forest, Maritime Succulent Scrub, Closed-Cone Pine Forest, Kwongan Sandplain Heath, Sandhills Prairie, Succulent Karoo, Lomas, Desert Palm Oasis, Gypsum Dune Field, Coastal Dune Field, Prairie Potholes, Grassy Gum Woodland |
| Volcanic | Shrub-Steppe, High-Altitude (Puna) Desert, Geothermal Fields, Basalt / Ash Plains, Lava Tubes, Basalt Scabland, Bofedal, Travertine Terraces, Mossy Lava Field, Kipuka Forest, Black Sand Beach |
| Limestone and mountain | Temperate Deciduous Forest, Subtropical Evergreen Forest, Tallgrass Prairie, Subalpine Meadow, Alpine Tundra, Fen, Karst (Stone Forests), Alpine Scree, Subalpine Forest, Mediterranean Woodland, Oak Savanna, Bristlecone Pine Woodland, Old-Growth Beech Forest, Longleaf Pine Flatwoods, Flint Hills, Avalanche Track, Alpine Fellfield, Alder Carr, Limestone Pavement, White Chalk Cliffs, Rock Glacier, Larch-Stone Pine Forest, Dehesa, Oak Barrens |
| Forest | Perhumid (Classic), Seasonal (Redwood), Boreal (Cold), Warm-Temperate (Valdivian/Kiwi) and Montane (Cloud) Rainforest, Boreal Forest (True Taiga), Hemiboreal Mixed Forest, Montane Conifer Forest, Lichen Woodland, Mossy Maple Flats, Old-Growth Redwood Grove, Mountain Hemlock Parkland, Kauri Forest, Elfin Cloud Forest, Burned Taiga, Silver Birch Forest, Giant Sequoia Grove, Black Spruce Muskeg |
| Ordinary | Desert Chaparral, Interior (Chamise) Chaparral, Montane Chaparral, Cold Steppe, Alpine Steppe, Polar Desert, Wet Meadow, Heathland / Moorland, Flooded Grassland, High Arctic Tundra, Low Arctic Tundra, Forest-Tundra, Typical (Open) Savanna, Montane Savanna, Mangrove Forest, Peat Bog, Freshwater Marsh, Deepwater Swamp, Nunataks, Alluvial Fan, Shingle Beach, Salt Marsh, Aspen Parkland, Joshua Tree Woodland, Blue Oak Woodland, Renosterveld, Saline Steppe, Kobresia Sedge Meadow, Polygonal Patterned Ground, Tussock Sedge Meadow, Juniper Sand Heath, Palm Grassland, Wet Sedge Tundra, Tussock Tundra, Palsa Mire, Baobab Savanna, Afroalpine Moorland, Nipa Palm Swamp, String Bog, Reed Bed, Bottomland Hardwood Forest, Dry Valley, Cactus Bajada, Balancing Rock Hills, Tidal Mudflats, Quaking Aspen Grove |

A regional variant keeps its parent's palette unless it has its own rock. The **mountain** palette mixes four rock
kinds (granite, limestone, dark and grey) in broad patches.

### Loose stones

Pebbles, rocks and boulders of the ground decorations are made of the local rock: in biomes whose cliffs show the
strata, of the rock found under the middle of the chunk; elsewhere, of the biome's palette. See
[[Ground Decorations]].

### Trees

No tree grows on bare rock (see [[Terrain and Scales]] and [[Trees and Vegetation]]).

## Notes and limitations

- **Not versioned.** Rock, strata and ores are not tied to a world's terrain version: an update that changes them
  applies to new chunks of every world and can leave a visible edge between old and new chunks.
- **Thin formations** under one block thick (the volcanic flow top and tuff at low scales) show only in some places.
- The geology depends on the world seed, the position and the terrain only, so it is the same in every session.

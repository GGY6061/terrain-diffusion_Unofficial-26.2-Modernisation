# Terrain Diffusion biomes

Terrain Diffusion worlds use none of Minecraft's vanilla biomes. Every
overworld column gets one of **81 biomes** from this mod:
- the **60 biomes** of the 11 requested groups
- **21 transitional biomes**: seas, coasts, timberline belts and vegetation belts between zones, so neighbouring zones blend instead of meeting at a hard edge

The data pack (biomes, features, surface rules, tags, translations) and the
Java `TDBiome` enum are **generated**. Edit the Python sources in
`tools/worldgen/`, not the JSON files, then run:

```
python3 tools/worldgen/generate.py
```

The generator:
- removes everything it wrote last time and writes it again
- checks that every feature it references exists
- checks that each feature sits in exactly one generation step
- writes a single global feature order, which Minecraft requires so that biome feature lists cannot form a cycle

## The biome set

| Group | Biomes |
|---|---|
| Mediterranean & Shrublands | Desert Chaparral, Coastal Sage Scrub, Interior (Chamise) Chaparral, Maritime Chaparral, Montane Chaparral, Fynbos, Mallee |
| Temperate Rainforests | Perhumid (Classic), Seasonal (Redwood), Boreal (Cold), Warm-Temperate (Valdivian/Kiwi), Montane (Cloud) |
| Steppes & Shortgrass Prairies | Cold Steppe, Temperate Shortgrass Prairie, Subtropical (Warm) Steppe, Alpine Steppe, Shrub-Steppe |
| Deserts | Subtropical (Hot), Cold, Coastal, Polar, High-Altitude (Puna) |
| Forests | Tropical Moist Forest, Tropical Dry (Monsoon) Forest, Temperate Deciduous Forest, Boreal Forest (True Taiga), Subtropical Evergreen Forest |
| Plains & Tallgrass | Tallgrass Prairie, Wet Meadow, Heathland / Moorland, Flooded Grassland (Pampas), Subalpine Meadow |
| Tundras | High Arctic Tundra, Low Arctic (Shrub) Tundra, Alpine Tundra, Forest-Tundra |
| Savannas | Open, Wooded, Thorn (Veld), Flooded (Pantanal), Montane |
| Wetlands | Mangrove Forest, Peat Bog, Freshwater Marsh, Deepwater Swamp, Fen |
| Polar & Ice | Ice Sheet, Ice Shelf, Pack Ice, Nunataks |
| Azonal & Geological | Geothermal Fields, Basalt / Ash Plains, Lava Tubes, Riparian Forest, Alluvial Fan, Badlands, Slot Canyons, Karst (Stone Forests), Salt Flats (Playa), Inselbergs |
| Transitional (added) | Coral Reef, Tropical / Temperate / Cold / Polar Sea, Sandy Beach, Shingle Beach, Sea Cliffs, Alpine Scree, Alpine Glacier, Subalpine Forest, Hemiboreal Mixed Forest, Montane Conifer Forest, Mediterranean Woodland (Maquis), Pinyon-Juniper Woodland, Mixed-Grass Prairie, Salt Marsh, Oak Savanna, Aspen Parkland, Lichen Woodland (Open Taiga), Eucalypt Forest |

## How a biome is chosen

`pipeline/BiomeClassifier.java` runs on every tile the diffusion model
produces. It works from three kinds of input.

**Climate** (from the model):
- mean annual temperature
- temperature seasonality
- annual precipitation
- precipitation seasonality

From these it derives:
- the warmest-month and coldest-month temperatures
- an aridity ratio, precipitation ÷ (20·T + 140), the Köppen dry-climate threshold

**Landform** (`pipeline/LandformMetrics.java`, on the native 30 m grid):
- slope
- topographic position at about 180 m and about 1 km (ridge, hollow, valley floor, hilltop)
- local relief
- fraction of sea nearby

**Geology and realm** (low-frequency noise):
- geological provinces of roughly 22 km (volcanic, sandstone, limestone, granite, soft sediment)
- floristic realms of roughly 600 km (Holarctic, Cape, Australasian). The realm picks fynbos, mallee or chaparral in Mediterranean climates.

The decision order is:

1. sea
2. perennial ice
3. coasts
4. azonal landforms (volcanic, karst, canyons, wetlands in flat hollows, riparian corridors)
5. the tree line and its ecotone
6. the zonal climate biomes: desert, then semi-arid, then semi-humid, then humid

The later transitional biomes sit on these borders:

| Biome | Where |
|---|---|
| Oak Savanna | the wet side of the prairie in continental climates (aridity ratio about 1.5–1.75), where open-grown oaks return before the closed deciduous forest |
| Aspen Parkland | the same border on the cold side (mean below about 5 °C), and the dry continental edge of the taiga: aspen groves in fescue grassland with willow sloughs |
| Lichen Woodland | between the forest-tundra and the closed continental taiga (warmest month about 12.5–14 °C): widely spaced black spruce over reindeer lichen |
| Eucalypt Forest | warm-temperate, nearly frost-free country of the Australasian realm, in place of laurel and oak forest; the wettest gullies keep subtropical rainforest |

Elevation enters through real temperature, because the model's climate
already includes altitude cooling. Vanilla's own altitude cooling is
therefore switched off for these biomes (`mixin/BiomeMixin.java`).

## Steep ground

Surface rules use the true slope of the terrain heightmap
(`terrain-diffusion-mc:slope`, rise over run measured across 4 blocks), not
vanilla's `steep` check, which only sees north- and east-facing drops. Each
biome group has two thresholds:
- above the first, soil gives way to scree (talus fragments over rock)
- above the second, the ground is bare bedrock from the strata below

| Biomes | Scree from | Bare rock from |
|---|---|---|
| Rocky (badlands, slot canyons, inselbergs, karst, sea cliffs, nunataks, shingle beach) | 0.42 (23°) | 0.65 (33°) |
| Cold (tundra, polar & ice, alpine scree, glacier, steppe and meadow) | 0.50 (27°) | 0.80 (39°) |
| Volcanic | 0.55 (29°) | 0.85 (40°) |
| Dry (deserts, salt flats, alluvial fans, thorn savanna) | 0.58 (30°) | 0.85 (40°) |
| Everything else | 0.70 (35°) | 0.95 (44°) |
| Forests and rainforests (roots hold the soil) | 0.80 (39°) | 1.10 (48°) |

Badlands and ice keep their own rock. Forest cliffs get a moss overlay.

## Geology: strata and ores

Below the surface layer every column is filled from `worldgen/Geology.java`
(the `terrain-diffusion-mc:strata` surface rule), not with plain stone.
Thicknesses are real metres, so layers keep their real elevation at every
world scale. A 150 m limestone is 10 blocks thick at scale 2 and 30 at scale 6.

Each geological province has a cover sequence over a crystalline basement.

| Province | Cover | Characteristic ores |
|---|---|---|
| Sandstone (plateau) | coloured sandstones, red shale, limestone, coal shale | coal seams, copper in red sandstone |
| Limestone (karst) | massive limestone, chalk, marl, dolomite, marble | iron in dolomite, lapis in marble |
| Soft sediment (basin) | mudstone, red beds, thick coal measures with ironstone | rich coal seams, ironstone beds |
| Volcanic | basalt flows, tuff, andesite, breccia | copper and gold (porphyry), redstone in tuff |
| Granite (shield) | thin arkose and shale | gold-quartz veins, banded iron, kimberlite pipes with diamonds, emeralds above 1500 m |
| Ordinary platform | shale, sandstone, limestone, mudstone | thin coal seams, iron, copper |
| Ocean floor | pelagic clay over basalt | copper, iron |

How the layers are arranged:
- Formations fold gently over kilometres.
- They are lifted under high ground, so mountain flanks and valley sides expose deeper layers. This is why coal seams crop out in hills and mountains: the coal formed in lowland swamps, and uplift and erosion bring it to the surface.
- The basement is folded gneiss, cut by dome-shaped granite plutons and quartz veins.
- Deepslate starts 63 blocks below sea level, as in vanilla, and always carries the usual deep ores (iron, redstone, gold, lapis, diamonds). No region is left without them.

Vanilla's ore, dirt, gravel and granite/diorite/andesite blobs are not used.

## Tree and shrub density

During decoration Minecraft's final heightmaps already include the leaves
of trees placed a moment earlier. A canopy tree positioned on the
`OCEAN_FLOOR` heightmap therefore fails wherever a crown already covers the
ground. Trees fill the gaps until the canopy closes, so the number of
attempts sets canopy cover, not the number of trunks. Vanilla forests use
about 10 attempts per chunk and reach roughly 50% cover. The counts here
were calibrated by simulating that rule against each tree's crown size.

| Biomes | Canopy cover |
|---|---|
| Tropical, cloud, Valdivian and temperate rainforests; temperate deciduous and subtropical evergreen forest | 80–93%, about 8 canopy trees per chunk (15 in tropical rainforest) |
| Boreal (patchy: closed spruce stands and open lichen woodland), hemiboreal, monsoon and riparian forest | 75–85% |
| Eucalypt forest (open gum crowns), deepwater swamp, subalpine and montane conifer forest | 58–70% |
| Mallee, Mediterranean woodland, wooded savanna, oak savanna, aspen parkland, chaparral | 30–60% |
| Lichen woodland, pinyon-juniper, thorn savanna, forest-tundra, shrub-steppe, open savanna | 12–35% |
| Prairies, heath, bogs and fens | a lone tree or a willow carr here and there |

Two rules keep trees on the ground in Minecraft 26.x:
- **Soil.** In 26.x the `#minecraft:dirt` block tag no longer contains grass, podzol or mycelium. Every tree is therefore checked against `#minecraft:substrate_overworld` (dirt, mud, moss and grass blocks). The generator refuses any data that still uses `#minecraft:dirt` for this, and any tree placement that has no soil check.
- **Vines.** Every tree uses `ignore_vines`, as vanilla jungle trees do, so vines hanging from a neighbour's crown do not stop a tree from growing in a gap. Pale hanging moss can be replaced by trees for the same reason.

Two kinds of planting use the worldgen heightmap (`OCEAN_FLOOR_WG`), which
is not updated during decoration:
- understory shrubs, tree ferns and small trees (`trees(..., under=True)`), so they grow beneath the canopy
- the stems of multi-stemmed clumps (mallee, krummholz, fir islands), so they grow through each other's crowns

Ground plants use `WORLD_SURFACE_WG` for the same reason: they reach the
forest floor instead of landing on the leaves. Closed forests carry ferns,
moss and leaf litter rather than grass.

## Custom features

Four Java features in `worldgen/` cover what vanilla features can't do:

| Feature | Used for |
|---|---|
| `terrain-diffusion-mc:surface_pools` | Bog pools, marsh open water, flood sheets, thermokarst ponds, hot springs, brine sheets and tidal or backwater creeks (`ridged`). It only places water where the blocks around and below are solid, so pools never leak. |
| `terrain-diffusion-mc:dunes` | Transverse dunes with a long windward slope, a steep slip face, sinuous crests and slowly drifting wind direction. They fade out at the biome edge. |
| `terrain-diffusion-mc:channels` | `slot_canyon`: narrow, deep, swaying slots with banded sandstone walls. `lava_tube`: buried basalt tubes with skylight collapses and rare lava. |
| `terrain-diffusion-mc:ice_shelf` | A floating shelf with a sheer front, snow cover, crevasses and blue basal ice. |

Each runs once per chunk and checks the biome per column, so the shapes run
seamlessly across chunk borders.

## Mobs and structures

Biome tags put the vanilla structures where they belong:
- villages of the matching style
- desert pyramids, jungle temples, igloos, swamp huts, mansions and ocean ruins
- ancient cities under mountain biomes, because these worlds have no deep dark

Tags also drive these mob variants:
- wolf variants (woods, ashen, black, chestnut, snowy, rusty, spotted, striped)
- warm and cold farm-animal variants
- frog variants

# Terrain Diffusion biomes

Terrain Diffusion worlds use none of Minecraft's vanilla biomes. Every
overworld column gets one of **77 biomes** from this mod:
- the **60 biomes** of the 11 requested groups
- **17 transitional biomes**: seas, coasts, timberline belts and a few vegetation belts between zones, so neighbouring zones blend instead of meeting at a hard edge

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
| Transitional (added) | Coral Reef, Tropical / Temperate / Cold / Polar Sea, Sandy Beach, Shingle Beach, Sea Cliffs, Alpine Scree, Alpine Glacier, Subalpine Forest, Hemiboreal Mixed Forest, Montane Conifer Forest, Mediterranean Woodland (Maquis), Pinyon-Juniper Woodland, Mixed-Grass Prairie, Salt Marsh |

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

Elevation enters through real temperature, because the model's climate
already includes altitude cooling. Vanilla's own altitude cooling is
therefore switched off for these biomes (`mixin/BiomeMixin.java`).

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

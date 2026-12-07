# Terrain Diffusion biomes

Terrain Diffusion worlds use none of Minecraft's vanilla biomes. Every
overworld column gets one of **162 biomes** from this mod:
- the **60 biomes** of the 11 requested groups
- **21 transitional biomes**: seas, coasts, timberline belts and vegetation belts between zones, so neighbouring zones blend instead of meeting at a hard edge
- **81 regional variants**, one for each of those biomes (see [Regional variants](#regional-variants))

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

## Regional variants

Every biome has one regional variant (ids 82-162, after the original 81 so
existing ids never move). Each is a real landscape found inside its parent's
climate. It differs from the parent in one of these ways:
- substrate: sand heath on sandstone, renosterveld on shale
- landform: old-growth groves on valley flats, elfin forest on exposed crests, muskeg in hollows
- disturbance: burned taiga, avalanche tracks
- regional flora: kauri, mopane, bristlecone pine

A variant keeps its parent's climate, music, mobs and structures unless its
record changes them. It has its own ground, plants, trees and colours.

Where it appears: `BiomeClassifier.variant()` replaces a biome with its
variant where a patch noise (features of ~3 km), plus a bias, clears a
threshold. Each parent gets its own decorrelated copy of the noise. The bias
comes from the landform, substrate (geological province) or climate the
variant favours. With no bias, a variant covers about a third of its parent;
where the bias is strong it takes most of it, and where it is weak it is
rare. A few variants can only occur in part of their parent's range:
- desert palm oases only in hot deserts
- seagrass and kelp only in the shallows
- bottomland hardwoods only outside the tropics

Over the 24 calibration patches, most variants cover 20-50% of their
parent's area.

The variants are defined in `tools/worldgen/variants.py`. `V()` copies the
parent's record and overrides single fields or single ground layers.

| Group | Parent | Variant | Favoured where |
|---|---|---|---|
| Mediterranean & Shrublands | Desert Chaparral | **Joshua Tree Woodland** | high desert, 700-1500 m |
|  | Coastal Sage Scrub | **Maritime Succulent Scrub** | the warmest coasts |
|  | Interior (Chamise) Chaparral | **Blue Oak Woodland** | gentle foothills and valleys |
|  | Maritime Chaparral | **Closed-Cone Pine Forest** | foggier coasts |
|  | Montane Chaparral | **Bristlecone Pine Woodland** | above ~1800 m, favours limestone |
|  | Fynbos | **Renosterveld** | shale and clay lowlands, drier |
|  | Mallee | **Kwongan Sandplain Heath** | sandstone and granite sandplains |
| Temperate Rainforests | Perhumid (Classic) Rainforest | **Mossy Maple Flats** | valley floors |
|  | Seasonal (Redwood) Rainforest | **Old-Growth Redwood Grove** | alluvial flats |
|  | Boreal (Cold) Rainforest | **Mountain Hemlock Parkland** | high ground, 400-1100 m |
|  | Warm-Temperate (Valdivian/Kiwi) Rainforest | **Kauri Forest** | warmer ridges |
|  | Montane (Cloud) Rainforest | **Elfin Cloud Forest** | exposed crests, high |
| Steppes | Cold Steppe | **Saline Steppe** | flat basin floors, drier |
|  | Temperate Shortgrass Prairie | **Sandhills Prairie** | sandstone and soft sediment |
|  | Subtropical (Warm) Steppe | **Succulent Karoo** | driest parts, Cape realm |
|  | Alpine Steppe | **Kobresia Sedge Meadow** | moister, gentle ground |
|  | Shrub-Steppe | **Basalt Scabland** | volcanic provinces |
| Deserts | Subtropical (Hot) Desert | **Hamada (Stony Desert)** | plateaus and rocky relief |
|  | Cold Desert | **Takyr (Clay Pan Desert)** | flat basin floors |
|  | Coastal Desert | **Lomas (Fog Oasis)** | the coastal fog belt, 150-1000 m |
|  | Polar Desert | **Polygonal Patterned Ground** | flats |
|  | High-Altitude (Puna) Desert | **Bofedal (High Andean Wetland)** | wet hollows |
| Forests | Tropical Moist Forest (True Jungle) | **Kerangas (Heath Forest)** | sandstone |
|  | Tropical Dry (Monsoon) Forest | **Bamboo Forest** | slopes |
|  | Temperate Deciduous Forest | **Old-Growth Beech Forest** | wetter uplands |
|  | Boreal Forest (True Taiga) | **Burned Taiga (Fire Regrowth)** | drier taiga |
|  | Subtropical Evergreen (Humid) Forest | **Longleaf Pine Flatwoods** | flat sandy lowlands |
| Plains | Tallgrass Prairie | **Flint Hills (Rocky Tallgrass)** | hilly ground, limestone |
|  | Wet Meadow | **Tussock Sedge Meadow** | anywhere |
|  | Heathland / Moorland | **Juniper Sand Heath** | sandstone and soft sediment |
|  | Flooded Grassland (Pampas) | **Palm Grassland (Palmares)** | low rises, warmer |
|  | Subalpine Meadow | **Avalanche Track** | steep slopes |
| Tundras | High Arctic Tundra | **Wet Sedge Tundra** | flat lowlands |
|  | Low Arctic Tundra (Shrub Tundra) | **Tussock Tundra** | gentle ground |
|  | Alpine Tundra | **Alpine Fellfield** | ridges, coldest |
|  | Forest-Tundra (Ecotone) | **Palsa Mire** | flat hollows |
| Savannas | Typical (Open) Savanna | **Baobab Savanna** | drier, hottest |
|  | Wooded Savanna | **Mopane Woodland** | hot lowlands |
|  | Thorn Savanna (Veld) | **Spiny Thicket** | hottest |
|  | Flooded Savanna (Pantanal) | **Murundu Mound Savanna** | anywhere |
|  | Montane Savanna | **Afroalpine Moorland** | above ~2600 m |
| Wetlands | Mangrove Forest | **Nipa Palm Swamp** | estuaries, away from open sea |
|  | Peat Bog | **String Bog (Aapa Mire)** | continental climates |
|  | Freshwater Marsh | **Reed Bed** | anywhere |
|  | Deepwater Swamp | **Bottomland Hardwood Forest** | low rises, outside the tropics |
|  | Fen | **Alder Carr** | anywhere |
| Polar & Ice | Ice Sheet | **Blue Ice Area** | wind-scoured slopes |
|  | Ice Shelf | **Ice Shelf Melt Ponds** | the mildest shelves |
|  | Pack Ice | **Ridged Multiyear Ice** | the coldest pack |
|  | Nunataks | **Dry Valley** | valley floors |
| Azonal & Geological | Geothermal Fields | **Travertine Terraces** | anywhere |
|  | Basalt / Ash Plains | **Mossy Lava Field** | wet climates |
|  | Lava Tubes | **Kipuka Forest** | wet climates |
|  | Riparian Forest | **Desert Palm Oasis** | hot deserts only |
|  | Alluvial Fan | **Cactus Bajada** | warm deserts only |
|  | Badlands | **Painted Hills** | rounded, gentler ground |
|  | Slot Canyons | **Slickrock Domes** | anywhere |
|  | Karst (Stone Forests) | **Limestone Pavement** | flat ground |
|  | Salt Flats (Playa) | **Gypsum Dune Field** | basin margins |
|  | Inselbergs (Monadnocks) | **Balancing Rock Hills** | granite |
| Transitional | Coral Reef | **Coral Lagoon** | shallow reef |
|  | Tropical Sea | **Tropical Seagrass Meadow** | shallows above 45 m depth |
|  | Temperate Sea | **Kelp Forest** | shallows above 60 m depth |
|  | Cold Sea | **Iceberg Alley** | coldest waters |
|  | Polar Sea | **Polynya** | shelf waters |
|  | Sandy Beach | **Coastal Dune Field** | flat coasts |
|  | Shingle Beach | **Black Sand Beach** | volcanic coasts |
|  | Sea Cliffs | **White Chalk Cliffs** | limestone coasts |
|  | Alpine Scree | **Rock Glacier** | cold cirques |
|  | Alpine Glacier | **Debris-Covered Glacier** | valley tongues |
|  | Subalpine Forest | **Larch-Stone Pine Forest** | continental, drier |
|  | Hemiboreal Mixed Forest | **Silver Birch Forest** | anywhere |
|  | Montane Conifer Forest | **Giant Sequoia Grove** | moist draws |
|  | Mediterranean Woodland (Maquis) | **Dehesa (Oak Pasture)** | rolling plains |
|  | Pinyon-Juniper Woodland | **Gambel Oak Scrub** | higher, 1800-2500 m |
|  | Mixed-Grass Prairie | **Prairie Potholes** | flat glacial plains |
|  | Salt Marsh | **Tidal Mudflats** | lowest ground |
|  | Oak Savanna | **Oak Barrens** | sandstone and granite |
|  | Aspen Parkland | **Quaking Aspen Grove** | moister parkland |
|  | Lichen Woodland (Open Taiga) | **Black Spruce Muskeg** | flat hollows |
|  | Eucalypt Forest | **Grassy Gum Woodland** | drier eucalypt country |

New trees for the variants:
- Joshua tree, bristlecone pine
- giant coast redwood and giant sequoia
- kauri, elfin cloud-forest tree, tall beech
- longleaf pine, saw palmetto, columnar juniper
- big baobab, mopane, giant groundsel
- nipa palm, Swiss stone pine
- charred snag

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

In worlds made with strata version 1 (below), only slopes past about 45°
(jittered) show the full rock banding. Bare rock between the bare-rock
threshold and 45°, and the top three blocks off those faces, show each
formation in its main rock only (a weathered face); this window exists only
in biomes whose bare-rock threshold lies below 45° (rocky, cold and dry
ones), as forest and grass slopes are soil- or scree-covered up to about
45°. Rock shows through 12–35% of the scree band (30–50% in crystalline and
volcanic country) instead of about 45%, loose talus covers the rest, and
gentle ground (from 14°) in crystalline and volcanic country has rare
bare-rock patches that reach down through the soil layer.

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

In classic worlds (made before strata version 1) the basement and plutons
almost never reach the surface: the cover repeats upwards, so every
mountain shows stacked horizontal bands.

**Strata version 1** (`worldgen/StrataStyle.java`; saved per world as
`strata_version`, so worlds made before keep the classic strata in new
chunks):
- **Folds and tilt.** Beds follow 35% (not 60%) of the ~1 km mean elevation,
  plus the gentle folds, a regional dip that tilts panels by 2–4° over about
  5 km, fold trains in fold belts (about 1.1 km wavelength and never shorter
  than about 180 blocks, limbs about 15° in most of a belt and up to about
  35° in its core, axes along the basement's foliation strike) and a wobble
  of under a block, so bands bend on cliffs instead of tracking the elevation.
- **Rock character.** A crystalline index from a ~40 km orogenic-belt noise and
  the 1 km mean elevation (1300 to 2700 m), plus the granite province
  (shields), lifts the basement to about 400 m above the mean ground. About
  half of the high ranges have crystalline cores; the others stay folded
  sedimentary mountains. High ground in the sandstone, limestone and
  soft-sediment provinces turns crystalline only weakly, so high plateaus
  keep flat-lying beds. Provinces are blended over about 8 km, so at a
  shield margin the basement meets the cover on a dipping contact rather
  than a vertical wall. In the transition zone, cover rests on basement in
  the cliffs.
  - Plutons (granite domes, batholiths) reach the surface as granite,
    granodiorite or diorite: mostly light grey granodiorite, with pink
    granite in a minority of plutons, the families interfingering at their
    contacts. They are blotchy, cut by sparse near-vertical joints, and have
    no horizontal features.
  - Metamorphic cores show steep (~70°) foliation in grey schist and gneiss
    lenses at least about 4 blocks wide that pinch out along strike, each
    mottled with a neighbouring rock, and quartz-calcite veins at least about
    20 blocks apart.
  - Volcanic provinces are thick lobed basalt and andesite units mottled
    towards their contacts, with tuff only as lenses and red oxidised patches
    in the tops of basalt flows.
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
| `terrain-diffusion-mc:dunes` | Transverse dunes with a long windward slope, a steeper slip face, sinuous crests and a crest direction that wanders slowly across the world. They fade out at the biome edge and towards the sea, rivers and lakes. An optional `top` block caps them, as in the grass-stabilised sandhills; an optional `lakes` (threshold and scale of the biome's `surface_pools`) keeps them clear of its interdune pools. |
| `terrain-diffusion-mc:channels` | `slot_canyon`: narrow, deep, swaying slots with banded sandstone walls. `lava_tube`: buried basalt tubes with skylight collapses and rare lava. |
| `terrain-diffusion-mc:ice_shelf` | A floating shelf with a sheer front, snow cover, crevasses and blue basal ice. |

Each runs once per chunk and checks the biome per column, so the shapes run
seamlessly across chunk borders.

## Ground decorations and hand-built trees

Worlds created since decor version 1 (saved per world as `decor_version`; older worlds
keep generating as before) also get:

- **Ground decorations** (`terrain-diffusion-mc:ground_decor`, one per biome in the
  top-layer step, written by `tools/worldgen/decor.py`): pebbles, rocks and boulders of
  13 rocks, sticks of 9 woods, pinecones, seashells, driftwood and bones. Their models
  use only vanilla textures, so resource packs restyle them. Rock follows the block
  underneath, else the local geology (where the biome's cliffs show the strata) or the
  biome's rock palette; sticks follow the biome's own trees, pinecones its conifer
  share. Rocky and alpine ground carries many stones, tundra and polar desert pebbles,
  deserts a few stones and bones, forests sticks (mossy rocks in wet forests),
  wetlands little, beaches shells and driftwood, shingle beaches many pebbles. River
  beds and bars get pebbles and rocks sorted by the bed (gravel and cobbles: rocks;
  sand: pebbles; mud: sticks), banks driftwood; lake and shallow sea floors pebbles and
  shells. Under water they are waterlogged. They lie under tree crowns as well as in
  clearings, and come before snow and ice (`freeze_top_layer` now runs last), so snowy
  tundra and scree keep their stones with the snow around them. Sticks on banks and bars
  only where the biome has trees, driftwood elsewhere. Trees grow through them (they are
  in `#minecraft:replaceable_by_trees`). Config key `worldgen.ground_decorations`.
- **Palms with fronds and cypresses** (`terrain-diffusion-mc:palm`, `:cypress`): the
  coconut, date and fan palms and the bald cypress keep their places in the biome lists
  but take new shapes; new are coconut palms on beaches next to tropical biomes, date
  palms along desert rivers and hot dry coasts, the columnar Mediterranean cypress in
  Mediterranean woodland, and cabbage palms in deepwater swamps. They obey the same
  site rules as vanilla trees (not in river channels, on steep slopes or bare rock), and
  their crowns decay when the trunk is cut.

## Mobs and structures

Biome tags put the vanilla structures where they belong:
- villages of the matching style
- desert pyramids, jungle temples, igloos, swamp huts, mansions and ocean ruins
- ancient cities under mountain biomes, because these worlds have no deep dark

Tags also drive these mob variants:
- wolf variants (woods, ashen, black, chestnut, snowy, rusty, spotted, striped)
- warm and cold farm-animal variants
- frog variants

## Ambient sound mods

Sound mods that know nothing about these biomes (AmbientSounds, Atmosfera and
others) work out what a biome is from its tags. So every biome also carries
the convention `c:` tags that Fabric and NeoForge mods share, written by
`tools/worldgen/convention_tags.py`:
- climate: `c:is_hot`, `c:is_temperate`, `c:is_cold`, `c:is_wet`, `c:is_dry`, `c:is_snowy`, each also with an `/overworld` form where one exists
- vegetation: `c:is_dense_vegetation`, `c:is_sparse_vegetation`
- tree types: `c:is_coniferous_tree`, `c:is_deciduous_tree`, `c:is_jungle_tree`, `c:is_savanna_tree`
- landscape:
  - land cover: `c:is_forest`, `c:is_taiga`, `c:is_jungle`, `c:is_savanna`, `c:is_desert`, `c:is_badlands`, `c:is_plains`, `c:is_snowy_plains`, `c:is_swamp`
  - coasts and seas: `c:is_beach`, `c:is_stony_shores`, `c:is_ocean`, `c:is_shallow_ocean`, `c:is_aquatic`, `c:is_aquatic_icy`
  - relief: `c:is_mountain` (with `/peak`, `/slope`), `c:is_hill`, `c:is_plateau`
  - character: `c:is_icy`, `c:is_old_growth`, `c:is_birch_forest`, `c:is_floral`, `c:is_sandy`, `c:is_wasteland`, `c:is_dead`, `c:is_lush`

**AmbientSounds** picks a sound set by matching words against the biome id
(for example "desert", "swamp", "bog", "marsh", "beach", "glacier",
"steppe") and against tag ids. Its tag entries ("#is_jungle", "#is_taiga",
"#is_savanna", "#is_badlands", "#is_beach", "#is_ocean", "#is_mountain",
"#is_hill") also match the `c:` tags above. Through those, most biomes reach
a fitting set:
- taiga sounds in conifer forests
- jungle sounds in tropical forests
- savanna sounds on savannas, prairies and chaparral
- mesa sounds in badlands, canyons, steppes and stony desert
- swamp sounds in swamps, marshes and bogs
- beach, ocean and highland sounds on coasts, at sea and in mountains
- cold winds on ice

Biomes with no match fall back to AmbientSounds' generic forest and grass
sounds, which it plays wherever trees or grass are near. AmbientSounds only
plays jungle sounds where the biome's temperature is 0.5 or higher. So the
cool temperate rainforests sit just below that, and get taiga sounds
instead.

# Biome Selection

How Terrain Diffusion decides which of its **162 biomes** a place gets. The full list, with what grows in each biome, is in the [[Biome Catalogue]].

Terrain Diffusion worlds use **none of Minecraft's vanilla overworld biomes**. Vanilla picks biomes from abstract noise. This mod picks them from the climate and landform that the terrain model generates. The rules work like a real climate classification (Köppen-style aridity, tree lines, wetlands in hollows), then add regional geology and floristic realms.

All rules live in `pipeline/BiomeClassifier.java` (with `pipeline/LandformMetrics.java`). The biomes themselves are generated from `tools/worldgen/biomes.py` and `tools/worldgen/variants.py`.

---

## 1. The inputs

### Climate (from the terrain model)

For every point, the model provides four climate values. Its temperature already includes cooling with altitude:

| Model value | Meaning |
|---|---|
| Mean annual temperature | °C, already lower on mountains |
| Temperature seasonality | standard deviation of the monthly means |
| Annual precipitation | mm per year |
| Precipitation seasonality | coefficient of variation of monthly rain, % |

The classifier works out a few more values from these. This page uses the following short names:

| Symbol | Meaning | How it is worked out |
|---|---|---|
| **T** | mean annual temperature (°C) | model value, plus noise of ±0.8 °C with features about 9 km across, so zone borders wander instead of following contour lines |
| **P** | annual precipitation (mm) | model value, plus or minus up to 12 % noise (features about 7 km across) |
| **σ** | temperature seasonality (°C) | model value, corrected in warm climates (see below) |
| **Tw** | warmest-month temperature | T + 1.414·σ |
| **Tc** | coldest-month temperature | T − 1.414·σ |
| **A** | aridity ratio | P ÷ (20·T + 140), the Köppen dry-climate threshold (T below 0 counts as 0) |
| **CV** | rain seasonality (%) | model value, roughened by a little noise |

**Seasonality correction.** In every hot climate the model's temperature seasonality sits near 6 °C, wet or dry. Real values run from about 0.5 °C in the wet tropics to 5-7 °C in hot deserts. The classifier removes this warm-climate bias: 0.25 °C for every degree of T above 2 °C, at most 4.5 °C. Only 30 % of that is removed where A < 0.5, and 70 % where A < 1. Without this correction, tropical, oceanic and Mediterranean climates would not be recognised.

**What the aridity ratio means in rain.** The same rainfall is wetter in a cold climate than in a hot one:

| T (°C) | Desert (A < 0.5) | Semi-arid (A 0.5-1.0) | Semi-humid (A 1.0-1.6) | Humid (A ≥ 1.6) |
|---|---|---|---|---|
| 0 or below | < 70 mm | 70-140 mm | 140-224 mm | ≥ 224 mm |
| 5 | < 120 mm | 120-240 mm | 240-384 mm | ≥ 384 mm |
| 10 | < 170 mm | 170-340 mm | 340-544 mm | ≥ 544 mm |
| 15 | < 220 mm | 220-440 mm | 440-704 mm | ≥ 704 mm |
| 20 | < 270 mm | 270-540 mm | 540-864 mm | ≥ 864 mm |
| 25 | < 320 mm | 320-640 mm | 640-1024 mm | ≥ 1024 mm |

**Named climate tests** used throughout:

| Test | Condition |
|---|---|
| **Tropical** | T ≥ 19 °C and Tc ≥ 14 °C |
| **Mediterranean** (dry summers) | T 11-21 °C, Tc > 1 °C, σ 2.5-7 °C, CV ≥ 65 %, P between 250 and 1100 mm |
| **Montane** | elevation above 1400 m, or above 800 m with local relief over 160 m |
| **Coastal air** | any sea within about 1 km |
| **Continental** | σ > 7 °C (hot summers, cold winters) |
| **Eucalypt country** | Australasian realm, T ≥ 11 °C, Tc > 1 °C, not tropical |

### Landform

`LandformMetrics` measures the terrain on the model's native 30 m grid:

| Measure | What it tells |
|---|---|
| **Slope** | rise over run (0.1 = 10 % ≈ 6°, 1.0 = 45°) |
| **Small topographic position** | height above or below the mean within about 180 m: ridge (+) or hollow (−) |
| **Large topographic position** | the same within about 960 m: hilltop (+) or valley floor (−) |
| **Relief** | standard deviation of elevation within about 960 m |
| **Sea fraction** | share of sea within about 960 m |

The classifier also gets the **rivers** (how close a point lies to a river channel) and the **closed basins** (how far a point lies inside a basin with no outlet, and the height of its floor).

### Geology and realms

Two kinds of low-frequency cellular noise, sized in real metres so they do not change with the world scale:

- **Geological provinces**, cells about 22 km across. Their borders are warped at 18 km and 1.5 km scale so they wander like real rock contacts. The provinces are: volcanic (the rarest), sandstone, limestone, granite, soft sediment, and ordinary platform (the most common). Provinces also decide the rock strata and ores underground.
- **Volcanic activity**, a separate noise with features about 3 km across, inside volcanic provinces.
- **Floristic realms**, cells about 600 km across: Holarctic, Cape and Australasian. The realm decides which flora a climate gets. The same Mediterranean climate becomes chaparral in the Holarctic, fynbos in the Cape and mallee in the Australasian realm.

Two more noises shape the details. A **patch noise** (features about 2.5 km across) and a **detail noise** (about 700 m) break up borders and split pairs of biomes, for example subalpine meadow and subalpine forest.

---

## 2. The decision order

Each point goes through these steps in order. The first one that applies decides the biome.

| Step | Rule | Biomes it can give |
|---|---|---|
| 1. Sea | elevation below sea level | the seas, coral reef, pack ice, ice shelf |
| 2. Perennial ice | Tw below −0.5 °C | Ice Sheet, Alpine Glacier, Nunataks |
| 3. Coast | coastal air, low or steep ground at the shore | beaches, sea cliffs, salt marsh, mangrove forest |
| 4. Azonal landforms | volcanic, arid, rock and wetland landforms | the 10 azonal biomes and the wetlands |
| 5. Tree line | Tw below 10 °C | tundras, alpine biomes, polar desert, puna |
| 6. Timberline belt | Tw 10-12.5 °C | forest-tundra, subalpine belt, cold steppe |
| 7. Open taiga | cool continental summers | Lichen Woodland |
| 8. Zonal climate | aridity band, then temperature | everything else |
| 9. Regional variant | variant noise + site bias (see [section 3](#3-regional-variants)) | replaces the biome with its variant |
| 10. Clean-up | specks of 4 or fewer pixels | absorbed into the surrounding biome |

### Step 1: sea

| Biome | Sea temperature (T) |
|---|---|
| Ice Shelf | below −12 °C, and less than 700 m deep |
| Pack Ice | below −4 °C |
| Polar Sea | −4 to 3 °C |
| Cold Sea | 3 to 11 °C |
| Temperate Sea | 11 to 20 °C |
| Coral Reef | 22 °C or more, less than 70 m deep, where the patch noise allows |
| Tropical Sea | 20 °C or more (where no reef forms) |

### Step 2: perennial ice

Where even the warmest month stays below −0.5 °C:
- **Nunataks**: steep rock sticking out of the ice (slope over 0.6, or a ridge more than 60 m above its surroundings with slope over 0.3)
- **Alpine Glacier**: montane ground with T above −14 °C
- **Ice Sheet**: everywhere else

### Step 3: coast

Only where there is sea within about 1 km. The beach band is the lowest few metres above the sea: 0.7 × the map pixel size, between 4 and 24 m.

| Biome | Rule |
|---|---|
| Sea Cliffs | slope over 0.4, below 160 m, more than 3 % sea nearby |
| Mangrove Forest | flat (slope < 0.05), up to 1.6 × the beach height, sheltered (noise), Tc > 13 °C, T ≥ 20 °C, P > 700 mm |
| Salt Marsh | the same low flats, sheltered, slope < 0.025, T 3-21 °C, A > 0.7 |
| Shingle Beach | beach band, slope < 0.12, and T below 8 °C, or a granite province, or a rugged coast (relief over 80 m, noise) |
| Sandy Beach | the remaining beach band |

Frozen coasts (T below −6 °C) get no beach and take the land biome behind them.

### Step 4: azonal landforms and wetlands

Azonal biomes depend on the ground more than on the climate. Each has its own conditions. Each of the ten can be switched off (see [section 4](#4-azonal-biomes-and-their-world-creation-switches)). The rules are checked in this order:

| Biome | Conditions |
|---|---|
| Geothermal Fields | volcanic province, Tw > 6 °C, volcanic activity > 0.55, slope < 0.25 |
| Lava Tubes | volcanic province, Tw > 6 °C, activity 0.15-0.55, slope < 0.12, A < 3.5 |
| Basalt / Ash Plains | volcanic province, Tw > 6 °C, slope < 0.3, A < 3.0 |
| Salt Flats | floor of a closed basin in dry country: about halfway or more inside the basin (noise moves the edge), A < 0.6, slope < 0.02, within 40 m of the basin floor, Tw > 5 °C |
| Riparian Forest | close to a river, A < 1.3, T > 2 °C, slope < 0.15, Tw ≥ 10 °C |
| Salt Flats (second rule) | A < 0.45, very flat (slope < 0.012), a hollow more than 6 m below its surroundings, Tw > 8 °C |
| Alluvial Fan | A < 0.6, slope 0.02-0.12, relief > 110 m, mid-slope position, Tw > 12 °C |
| Slot Canyons | sandstone province, A < 0.85, T > 4 °C, above 600 m, slope < 0.3, patch noise |
| Badlands | sandstone or soft-sediment province, A < 0.7, T > 6 °C, slope 0.12-0.9, below 2200 m, relief 25-260 m, patch noise |
| Inselbergs | a dome more than 70 m above its surroundings, slope > 0.22, T > 11 °C, A < 1.8, relief < 260 m, granite or sandstone province (or detail noise) |
| Karst (Stone Forests) | limestone province, A > 1.1, T > 9 °C, Tw > 16 °C, below 2400 m, relief < 220 m, on rises or slopes |
| Wetlands | flat low ground (see below) |
| Riparian Forest (second rule) | deep valley bottoms in dry country: A 0.3-1.1, T > 4 °C, more than 25 m below the surroundings (and more than 4 m below the nearby ground), slope < 0.08, relief > 35 m |

**Wetlands** form only on flat low ground: relief under 20 m, slope under 0.06, not raised above the surroundings, and Tw ≥ 10 °C. A wetness score must also be over 0.65. The score is

> 0.6·(min(A, 2.2) − 1.2) − 0.025·(large position) − 0.02·(small position) + 0.35·patch + 0.25 (if near the sea) − 0.02·relief

So wet climates, hollows and coasts flood, and beyond A ≈ 2.2 the shape of the ground decides. Which wetland forms:

| Climate | Wetland |
|---|---|
| T < 4 °C or Tw < 15 °C | Fen on limestone (or by noise), otherwise Peat Bog |
| T 4-12 °C | Fen on limestone (or by noise); Wet Meadow if the score is below 0.95; Peat Bog if A > 2.2 and σ < 6; otherwise Freshwater Marsh |
| Tropical, CV > 60 % (seasonal floods) | Flooded Savanna above 22 °C, Flooded Grassland below |
| Tropical, even rain | Deepwater Swamp |
| T ≥ 15 °C, P > 1100 mm, score > 0.9 | Deepwater Swamp |
| Other warm climates, A < 1.8 | Flooded Grassland |
| Other warm climates, score < 0.85 | Wet Meadow |
| Otherwise | Freshwater Marsh |

### Step 5: the tree line (Tw below 10 °C)

Too cold for trees. Ground counts as **alpine** if it is montane, or if the climate is oceanic (σ < 4).

| Ground | Rule | Biome |
|---|---|---|
| Alpine | slope over 0.7 | Alpine Scree |
| Alpine | above 3000 m in the tropics (T > 0 and T + 0.0062 × elevation > 22) | Puna Desert if A < 0.9, else Alpine Tundra |
| Alpine | A < 0.75 | Puna Desert if A < 0.35 and above 3000 m, else Alpine Steppe |
| Alpine | Tw < 3 °C | Alpine Scree on slopes over 0.35, else Alpine Tundra |
| Alpine | otherwise | Alpine Tundra |
| Lowland | P < 250 mm and Tw < 6 °C | Polar Desert |
| Lowland | Tw < 5 °C | High Arctic Tundra |
| Lowland | A < 0.5 | Polar Desert if T < −8 °C, else Cold Steppe |
| Lowland | otherwise | Low Arctic (Shrub) Tundra |

### Step 6: the timberline belt (Tw 10-12.5 °C)

| Ground | Rule | Biome |
|---|---|---|
| Montane | slope over 0.75 | Alpine Scree |
| Montane | A < 0.8 | Alpine Steppe |
| Montane | otherwise | Subalpine Meadow or Subalpine Forest, split by patch noise |
| Lowland | A < 0.6 | Cold Steppe |
| Lowland | otherwise | Forest-Tundra |

### Step 7: open taiga

**Lichen Woodland** fills the gap between the forest-tundra and the closed taiga. It needs Tw below about 14.2 °C (±0.6 by noise), lowland ground, a continental climate (σ > 7) and A between 0.8 and 3.0.

### Step 8: zonal climate biomes

The aridity ratio picks the band, then temperature and the other tests pick the biome. Within each band the rules are checked from top to bottom.

**Desert (A < 0.5)**

| Rule | Biome |
|---|---|
| above 3000 m and T < 14 °C | High-Altitude (Puna) Desert |
| T < −2 °C and Tw < 8 °C | Polar Desert |
| T > 8 °C and coastal fog (coastal air, or σ < 4 with T 12-24 °C below 500 m) | Coastal Desert |
| Tc < 2 °C or T < 15 °C | Cold Desert |
| otherwise | Subtropical (Hot) Desert |

**Semi-arid (A 0.5-1.0)**

| Rule | Biome |
|---|---|
| Mediterranean, Cape realm | Fynbos |
| Mediterranean, Australasian realm | Mallee |
| Mediterranean, Holarctic: coastal air or σ < 4 | Coastal Sage Scrub |
| Mediterranean, Holarctic: T > 17 °C or A < 0.7 | Desert Chaparral |
| Mediterranean, Holarctic: above 1300 m | Montane Chaparral |
| Mediterranean, Holarctic: otherwise | Interior (Chamise) Chaparral |
| tropical | Thorn Savanna (Veld) |
| above 2600 m, or montane with T < 5 °C | Alpine Steppe |
| T ≥ 16 °C | Mallee (Australasian realm, below 20 °C), otherwise Subtropical (Warm) Steppe |
| 1300-2700 m, T 5-14 °C, A > 0.7, relief > 50 m | Pinyon-Juniper Woodland |
| T 4-12 °C, Tc < −3 °C, CV < 45 % | Shrub-Steppe |
| T ≥ 7 °C and σ > 6 | Temperate Shortgrass Prairie |
| otherwise | Cold Steppe |

**Semi-humid (A 1.0-1.6)**

The *prairie edge* is A = 1.48 ± 0.08 (patch noise). On its wet side, trees come back.

| Rule | Biome |
|---|---|
| Mediterranean, Cape realm | Fynbos |
| Mediterranean, Australasian realm | Mallee (A < 1.25) or Mediterranean Woodland |
| Mediterranean, Holarctic: above 1300 m | Montane Chaparral |
| Mediterranean, Holarctic: coastal air or σ < 4, T < 17 °C | Maritime Chaparral |
| Mediterranean, Holarctic: otherwise | Interior (Chamise) Chaparral or Mediterranean Woodland (patch noise) |
| tropical, above 1500 m | Montane Savanna |
| tropical | Typical (Open) Savanna (A < 1.25) or Wooded Savanna |
| eucalypt country, A ≥ 1.3 | Eucalypt Forest |
| T ≥ 15 °C, Tc > 6 °C | Open Savanna (A < 1.3) or Wooded Savanna |
| T ≥ 15 °C, A ≥ prairie edge | Oak Savanna |
| T ≥ 15 °C | Mixed-Grass Prairie (A < 1.3) or Tallgrass Prairie |
| montane | mountain forest (see below) |
| T ≥ 3 °C, continental, A ≥ prairie edge | Aspen Parkland (T < 5.5 °C) or Oak Savanna |
| T ≥ 3 °C, continental, T < 4.5 °C and A ≥ 1.15 | Aspen Parkland |
| T ≥ 3 °C, continental | Mixed-Grass Prairie (A < 1.3) or Tallgrass Prairie |
| T ≥ 3 °C | Temperate Deciduous Forest (T ≥ 7 °C) or Hemiboreal Mixed Forest |
| T < 3 °C, continental, A < 1.35 (±0.08) | Aspen Parkland |
| otherwise | Boreal Forest (True Taiga) |

*Mountain forest*: Subalpine Forest where Tw < 15 °C, Boreal Forest where T < 1 °C, otherwise Montane Conifer Forest.

**Humid (A ≥ 1.6)**

| Rule | Biome |
|---|---|
| tropical, montane, A > 2, T < 23 °C | Montane (Cloud) Rainforest |
| tropical, CV > 70 %, or A < 2.3 with CV > 45 % | Tropical Dry (Monsoon) Forest |
| tropical, A < 2.3 | Subtropical Evergreen Forest (T < 23 °C) or Monsoon Forest |
| tropical | Tropical Moist Forest (True Jungle) |
| T ≥ 14 °C, montane, A > 2.5 | Montane (Cloud) Rainforest |
| T 14-17 °C, A > 3.0, σ < 5 | Warm-Temperate (Valdivian/Kiwi) Rainforest |
| T ≥ 14 °C, Mediterranean | Mediterranean Woodland (Maquis) |
| T ≥ 14 °C, eucalypt country, A < 2.8 | Eucalypt Forest |
| T ≥ 14 °C, Tc < 2 °C, montane | Montane Conifer Forest |
| T ≥ 14 °C, Tc < 2 °C, σ > 6, A < 1.75 (±0.08) | Oak Savanna |
| T ≥ 14 °C, Tc < 2 °C | Temperate Deciduous Forest |
| T ≥ 14 °C | Subtropical Evergreen (Humid) Forest |
| T 4-14 °C, A > 3.5, σ < 5.5 | Valdivian Rainforest (outside the Holarctic, T ≥ 8 °C); Seasonal (Redwood) Rainforest (T ≥ 9 °C, σ < 4.5, CV > 50 %); otherwise Perhumid (Classic) Rainforest |
| T 10-14 °C, Mediterranean | Redwood Rainforest (coastal air, σ < 4.5) or Mediterranean Woodland |
| T 4-14 °C, σ < 5.5, Tw < 16.5 °C, A > 1.8, 150-1100 m, not in a hollow, patch noise | Heathland / Moorland |
| T 4-14 °C, eucalypt country, Tw ≥ 15 °C | Eucalypt Forest |
| T 4-14 °C, montane | mountain forest |
| T 4-14 °C, continental, A < 1.75 (±0.08) | Aspen Parkland (T < 5.5 °C) or Oak Savanna |
| T 4-14 °C | Temperate Deciduous Forest (T ≥ 7 °C) or Hemiboreal Mixed Forest |
| T < 4 °C, A > 3.0, σ < 7 | Boreal (Cold) Rainforest |
| T < 4 °C, montane | Subalpine Forest |
| T < 4 °C, continental, A < 1.7 (±0.08) | Aspen Parkland |
| T 1.5-4 °C, Tw ≥ 17 °C | Hemiboreal Mixed Forest |
| otherwise | Boreal Forest (True Taiga) |

### Step 10: clean-up

The game samples biomes once per 4×4 blocks. Without a clean-up, a single odd pixel would become a stray biome cell. So any pixel that shares its biome with at most 4 of the 25 pixels around it is absorbed into the most common neighbouring biome, as long as that biome holds at least 10 of the 25. Narrow strips such as beaches and riparian corridors, two or more pixels wide, keep enough neighbours to survive.

---

## 3. Regional variants

Each of the 81 biomes above has **one regional variant**: a real landscape found inside its parent's climate (ids 82-162). A variant keeps its parent's climate, music, mobs and structures unless its record changes them. It has its own ground, plants, trees and colours.

A variant replaces its parent where

> variant noise + site bias > 0.176

- **Variant noise**: a smooth noise with features about 3 km across. Each parent gets its own shifted copy, so the variants of neighbouring biomes do not line up.
- **Site bias**: how strongly the place favours the variant. It comes from the landform (slope, ridge or hollow, relief, elevation), the geological province or the climate the variant prefers.
- With no bias a variant covers about **a third** of its parent. Where the bias is strong it takes most of the parent; where it is weak it is rare. Over the 24 calibration patches, most variants cover 20-50 % of their parent's area.
- A few variants **cannot occur** in part of their parent's range:
  - Desert Palm Oasis only where T > 17 °C and A < 0.8 (hot deserts)
  - Cactus Bajada only where T > 14 °C
  - Tropical Seagrass Meadow only in water shallower than 45 m
  - Kelp Forest only in water shallower than 60 m
  - Bottomland Hardwood Forest only outside the tropics

The "Favoured where" column of the [[Biome Catalogue]] gives the site each variant prefers. Variants count as their parent in the azonal switches below.

---

## 4. Azonal biomes and their world-creation switches

The **Azonal & geological** group has ten biomes that come from landforms rather than climate. Each can be switched off when you create a world:

1. On the **World** tab, select the Terrain Diffusion world type and click **Customize** to open **Terrain Settings**.
2. Under **Azonal & geological biomes**, set any of these buttons to **Off**: **Geothermal Fields, Basalt / Ash Plains, Lava Tubes, Riparian Forest, Alluvial Fan, Badlands, Slot Canyons, Karst (Stone Forests), Salt Flats (Playa), Inselbergs (Monadnocks)**.

All ten are on by default. The choice is saved in the world and cannot be changed later.

A switched-off biome is never returned by the classifier. The point falls through to the next rule (the tree line, then the zonal climate biome), so the land underneath still gets a sensible biome for its climate. Because a variant only replaces its parent, switching a biome off also removes its variant: for example, no Badlands means no Painted Hills. The terrain explorer (`/td-explore`) respects the switches.

The **Rivers & lakes** switch on the same screen also matters here: with rivers off there are no riverside forest strips.

---

## 5. Steep ground

Surface rules use the **true slope** of the terrain heightmap (`terrain-diffusion-mc:slope`, rise over run measured across 4 blocks, with a little jitter). Vanilla's `steep` check only sees north- and east-facing drops. Each biome group has two thresholds:

- above the first, soil gives way to **scree**: loose fragments of the local rock with outcrops of the rock itself
- above the second, the ground is **bare bedrock** from the rock strata below

| Biomes | Scree from | Bare rock from |
|---|---|---|
| Rocky: Badlands, Slot Canyons, Inselbergs, Karst, Sea Cliffs, Nunataks, Shingle Beach | 0.42 (23°) | 0.65 (33°) |
| Cold: tundras, polar & ice, Alpine Scree, Alpine Glacier, Alpine Steppe, Subalpine Meadow | 0.50 (27°) | 0.80 (39°) |
| Volcanic: Geothermal Fields, Basalt / Ash Plains, Lava Tubes | 0.55 (29°) | 0.85 (40°) |
| Dry: deserts, Salt Flats, Alluvial Fan, Sandy Beach, Thorn Savanna | 0.58 (30°) | 0.85 (40°) |
| Everything else (grassland, shrubland, wetland) | 0.70 (35°) | 0.95 (44°) |
| Forests: temperate rainforests, the forest group, Hemiboreal, Montane Conifer, Subalpine Forest, Mediterranean Woodland, Riparian, Wooded Savanna, Cloud Forest, Eucalypt, Lichen Woodland (roots hold the soil) | 0.80 (39°) | 1.10 (48°) |

Details:
- A regional variant uses its parent's thresholds.
- Cliffs normally show the **local geology** (the strata of the geological province). Biomes defined by their own rock keep it: badlands banding, glacier ice, and the White Chalk Cliffs, Slickrock Domes, Limestone Pavement and Balancing Rock Hills variants.
- Forest and humid cliffs get **moss** patches.
- Trees do not grow on steep bare rock.

---

## 6. Altitude, snow and rain

- The model's temperature already includes cooling with altitude. That is how alpine, subalpine and glacier biomes are chosen from elevation.
- So **vanilla's own altitude cooling is switched off** for these biomes (`mixin/BiomeMixin.java`). Otherwise temperate valleys and mid slopes would be buried in snow. Snow, ice and rain follow each biome's own temperature.
- The mod's regional weather shifts the temperature of its biomes, so the snow line rises in warm spells and falls in cold ones.

---

## 7. Finding biomes

- The terrain explorer (`/td-explore`) has a **Biomes** view with hillshading, a legend sorted by area, and the biome name under the mouse.
- Biome ids all use the namespace `terrain-diffusion-mc`, for example `terrain-diffusion-mc:kauri_forest`. Every id is listed in the [[Biome Catalogue]].

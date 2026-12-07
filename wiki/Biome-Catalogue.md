# Biome Catalogue

Every biome in Terrain Diffusion: **162 in total**. These are the 81 main biomes (60 requested biomes in 11 groups plus 21 transitional ones) and **one regional variant for each** of them. Terrain Diffusion worlds use none of Minecraft's vanilla overworld biomes.

How the game decides which biome goes where is explained on [[Biome Selection]]. This page lists what each biome is and what you will find there.

**Contents**
- [Reading the tables](#reading-the-tables)
- [Tropical & subtropical](#tropical--subtropical)
- [Arid & semi-arid](#arid--semi-arid): [deserts](#deserts), [steppes](#steppes), [Mediterranean & dry shrublands](#mediterranean--dry-shrublands)
- [Temperate](#temperate): [rainforests](#temperate-rainforests), [forests](#temperate-forests), [grasslands & heaths](#temperate-grasslands--heaths)
- [Boreal](#boreal)
- [Polar & alpine](#polar--alpine): [arctic and ice](#arctic-and-ice), [mountains](#mountains)
- [Wetlands](#wetlands)
- [Coastal & marine](#coastal--marine)
- [Azonal & geological](#azonal--geological)
- [Regional variants](#regional-variants)
- [Biome index (A-Z)](#biome-index-a-z)

---

## Reading the tables

- **Biome**: the in-game name, with the id below it. Every id has the namespace `terrain-diffusion-mc`, so `fynbos` means `terrain-diffusion-mc:fynbos`.
- **Where it forms**: the climate and site rules of the classifier, in short form (symbols below). Elevations are real metres. The full decision tree is on [[Biome Selection]].
- **Trees and shrubs**: listed most common first. "Shrub" means a small tree with a one-block trunk and a bush crown. Names are the real species each tree stands for; many use vanilla wood and leaf blocks in new shapes.
- **Ground plants**: the real plant first, with the block used for it in brackets where it differs.
- **Surface**: the mix of top blocks, and what lies just below them. Steep slopes turn to scree and then bare rock in every biome (see [[Biome Selection]]).
- **Notable**: custom features, special mobs, structures, music and atmosphere.

Symbols used in **Where it forms**:

| Symbol | Meaning |
|---|---|
| T | mean annual temperature in °C (already includes cooling with altitude) |
| Tw / Tc | warmest-month / coldest-month temperature |
| A | aridity ratio: precipitation ÷ (20·T + 140). Below 0.5 is desert, 0.5-1.0 semi-arid, 1.0-1.6 semi-humid, 1.6 and above humid. At T = 15 °C, A = 1 means 440 mm of rain a year. |
| CV | how seasonal the rain is, % |
| σ | temperature seasonality; over 7 °C counts as *continental* |
| *tropical* | T ≥ 19 °C and Tc ≥ 14 °C |
| *Mediterranean* | dry-summer climate: T 11-21 °C, mild winters (Tc > 1 °C), CV ≥ 65 %, 250-1100 mm of rain |
| *montane* | above 1400 m, or above 800 m with high local relief |
| *realm* | floristic realm: Holarctic, Cape or Australasian (cells about 600 km across) |
| *province* | geological province: volcanic, sandstone, limestone, granite, soft sediment or ordinary (cells about 22 km across) |

Worlds created since the decoration update (decor version 1) also get:
- **ground decorations** in land biomes (not on ice): pebbles, rocks, boulders, sticks, pinecones, seashells, driftwood and bones, matching the biome's rocks and trees (config key `worldgen.ground_decorations`)
- the hand-built **palms and cypresses** named in the tables: coconut palms on beaches, date palms by desert water, Mediterranean cypresses and cabbage palms. Fan palms, date palms, coconut palms and bald cypresses also take their new shapes there.

Older worlds keep generating as before.

---

## Tropical & subtropical

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Tropical Moist Forest (True Jungle)**<br>`tropical_rainforest` | Evergreen equatorial rainforest (Amazon, Congo, Borneo) | Tropical, humid with A ≥ 2.3, rain not strongly seasonal (CV up to 70 %), below cloud-forest country | Emergent kapok (with cocoa pods); canopy of rainforest trees, big laurels, strangler figs, coconut palms; understory of small rainforest trees, jungle shrubs, tree ferns | Ferns, large ferns, aroids (big dripleaf), bamboo clumps, hanging vines, leaf litter, heliconia (torchflower, poppy, blue orchid) | Grass with podzol and mud; red and orange terracotta (laterite) subsoil | The densest canopy of any biome, about 15 canopy trees per chunk. Parrots, ocelots; jungle temples, trail ruins; jungle music |
| **Tropical Dry (Monsoon) Forest**<br>`monsoon_forest` | Deciduous monsoon forest (India, Southeast Asia) | Tropical, humid, with a real dry season (CV > 70 %, or A < 2.3 and CV > 45 %); also warm tropical humid country with A < 2.3 and T ≥ 23 °C | Teak and sal, some rainforest trees and miombo; jungle and laurel shrubs beneath | Bamboo groves, thick leaf litter, grass, dry grass | Grass with coarse dirt; red terracotta subsoil | Pandas, parrots, ocelots; jungle temples; bamboo-jungle music |
| **Subtropical Evergreen (Humid) Forest**<br>`subtropical_evergreen_forest` | Laurel and evergreen-oak forest (southern China, southern Japan, south-eastern USA) | Humid, T ≥ 14 °C with mild winters (Tc ≥ 2 °C); also the evenly rainy tropical margins with A 1.6-2.3 and T below 23 °C | Laurel (camphor, magnolia), big laurels, southern live oak, pine, fig; laurel shrubs, rhododendrons and tree ferns beneath | Bamboo, azaleas, ferns, vines, leaf litter | Grass and podzol over one layer of red terracotta | Pandas, parrots; woodland mansions; light fog; cherry-grove music |
| **Montane (Cloud) Rainforest**<br>`cloud_forest` | Tropical montane cloud forest (Andes, Costa Rica) | Montane and very wet: tropical with A > 2 and T below 23 °C, or T ≥ 14 °C with A > 2.5 | Twisted, moss- and vine-laden cloud-forest trees, tall cloud trees, podocarps; tree ferns beneath | Ferns, large ferns, moss carpets and moss beds, mossy nurse logs, mushrooms, bromeliads (small dripleaf), giant leaves (big dripleaf), orchids (blue orchid, allium, pink tulip), vines | Grass, moss and podzol; mossy cliffs | Dense fog (visibility about 112 blocks), drifting spore-blossom particles, lush-caves music. Parrots, ocelots |
| **Typical (Open) Savanna**<br>`open_savanna` | Grass savanna with scattered trees (Serengeti) | Tropical, semi-humid with A 1.0-1.25, below 1500 m; also frost-free warm country (T ≥ 15 °C, Tc > 6 °C) with A < 1.3 | Scattered umbrella-thorn acacias, wide acacias, baobabs | Tall dry grass, tall grass, short dry grass, a few flowers | Grass with coarse dirt and red sand; red terracotta subsoil | Termite mounds (packed mud and coarse dirt), granite kopjes, armadillos, horses; savanna villages |
| **Wooded Savanna**<br>`wooded_savanna` | Miombo woodland (south-central Africa) | Tropical, semi-humid with A 1.25-1.6, below 1500 m; also frost-free warm country with A 1.3-1.6 | Miombo trees, acacias, baobabs; thorn and jungle shrubs | Tall dry grass, grass, leaf litter | As open savanna | Termite mounds, armadillos; savanna villages |
| **Thorn Savanna (Veld)**<br>`thorn_savanna` | Dry thornbush (Kalahari, Sahel) | Tropical and semi-arid (A 0.5-1.0) | Thorn shrubs, acacias, saxaul | Dry grass, dead bushes; red terracotta stones | Red sand, coarse dirt and grass; red sandstone below | A few termite mounds, armadillos; savanna villages |
| **Montane Savanna**<br>`montane_savanna` | Highland grassland with scattered trees (East African and Ethiopian highlands) | Tropical, semi-humid, above 1500 m | Protea shrubs, acacias, queñoa (Polylepis) | Grass, dry grass, flowers (torchflower, oxeye daisy, pink tulip) | Grass with coarse dirt and gravel | Granite boulders; savanna villages |

---

## Arid & semi-arid

### Deserts

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Subtropical (Hot) Desert**<br>`hot_desert` | Sand sea (Sahara, Arabia) | A < 0.5, T ≥ 15 °C, Tc ≥ 2 °C, away from coastal fog | Rare date palms; date palms along rivers and lakes (only within 5 blocks of water) | Cacti and saguaros in patches, dead bushes, a little dry grass | Sand, with large regions of red sand and gravel; sandstone and red sandstone up to 6 blocks deep | **Dunes** up to 7 blocks high. Husks and parched; camels, rabbits; desert pyramids, desert villages; bones on the ground; desert music |
| **Cold Desert**<br>`cold_desert` | Continental desert with cold winters (Gobi, Great Basin) | A < 0.5 where T < 15 °C or Tc < 2 °C | Saxaul, thorn shrubs | Dry grass, dead bushes, many stones | Sand, red sand, coarse dirt, gravel | Low dunes up to 4 blocks; husks; desert villages |
| **Coastal Desert**<br>`coastal_desert` | Fog desert (Atacama, Namib) | A < 0.5, T > 8 °C, near the sea, or in mild foggy climates (σ < 4, T 12-24 °C, below 500 m) | Date palms along rivers and lakes | Lichen fields (pale moss carpet), Copiapoa cacti, dead bushes | Red sand, gravel and light-grey terracotta on sand | Sea fog, dunes up to 6 blocks; desert pyramids |
| **High-Altitude (Puna) Desert**<br>`puna_desert` | High plateau desert (Altiplano) | Deserts above 3000 m with T < 14 °C; also dry treeless high ground: A < 0.35 above 3000 m, or the tropical high plateau with A < 0.9 | Rare queñoa (Polylepis) | Ichu grass (tall dry grass), tola shrubs (bush), yareta cushions (moss) | Coarse dirt, red sand, gravel, tuff | **Salt lagoons** with calcite beds and rims; llamas, goats; deep blue sky; stony-peaks music |

Polar Desert is listed under [arctic and ice](#arctic-and-ice).

### Steppes

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Cold Steppe**<br>`cold_steppe` | Feather-grass steppe (Kazakhstan, Mongolia) | Cool semi-arid country not taken by another rule; also dry lowland at the timberline (Tw 10-12.5 °C, A < 0.6) and dry treeless arctic land with T ≥ −8 °C | Rare sagebrush and juniper shrubs | Feather grass (dry grass), short grass, wormwood (bush), steppe tulips (red and orange tulip, poppy) | Grass with coarse dirt and gravel | Horses, donkeys, sheep; plains villages, pillager outposts |
| **Temperate Shortgrass Prairie**<br>`shortgrass_prairie` | Shortgrass plains (Great Plains) | Semi-arid, T ≥ 7 °C and σ > 6 | A cottonwood now and then | Short grass, buffalo grass (short dry grass), prairie flowers, sunflowers, prickly pear | Grass with coarse dirt | Horses; plains villages, pillager outposts |
| **Subtropical (Warm) Steppe**<br>`warm_steppe` | Hot semi-desert grassland (Sahel fringe, Karoo) | Semi-arid, T ≥ 16 °C, not tropical or Mediterranean, below 2600 m; in the Australasian realm only from 20 °C (below that it is Mallee) | Thorn shrubs, saxaul, an occasional acacia | Dry grass, dead bushes | Coarse dirt, red sand, grass | Armadillos; savanna villages |
| **Shrub-Steppe**<br>`shrub_steppe` | Sagebrush steppe (Great Basin, Columbia Plateau) | Semi-arid, T 4-12 °C, cold winters (Tc < −3 °C), rain spread through the year (CV < 45 %) | Sagebrush (silver-grey), saxaul | Bunchgrass (dry grass), short grass, flowers; basalt stones | Grass with coarse dirt | Horses, sheep; plains villages |

Alpine Steppe is listed under [mountains](#mountains).

### Mediterranean & dry shrublands

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Desert Chaparral**<br>`desert_chaparral` | Desert-edge chaparral and creosote scrub (inland southern California) | Holarctic realm, Mediterranean climate, semi-arid, inland, and hot (T > 17 °C) or dry (A < 0.7) | Chamise, saxaul (creosote), thorn shrubs, scrub oak | Cholla, saguaros, dry grass, dead bushes, brittlebush (golden dandelion, dandelion, orange tulip) | Sand, grass, gravel and coarse dirt; sandstone below | Granite boulders; desert villages, pillager outposts; badlands music |
| **Coastal Sage Scrub**<br>`coastal_sage_scrub` | Soft, aromatic coastal scrub (California coast) | Holarctic Mediterranean, semi-arid, near the coast or in mild oceanic climates | Sagebrush, chamise, scrub oak, laurel shrubs | Bushes, dry grass, green grass, prickly pear, flowers (orange tulip, cornflower) | Coarse dirt, sand, grass | Light coastal haze; plains villages |
| **Interior (Chamise) Chaparral**<br>`chamise_chaparral` | Dense, fire-prone evergreen shrubland (inland California) | Holarctic Mediterranean: semi-arid inland, T up to 17 °C and A ≥ 0.7, below 1300 m; also part of the semi-humid country (by patch noise) | Dense chamise, scrub oak, manzanita, ceanothus; rare live and holm oaks | Dry grass, dead bushes, flowers | Coarse dirt, gravel, grass | Granite boulders; savanna villages |
| **Maritime Chaparral**<br>`maritime_chaparral` | Foggy coastal chaparral (Monterey coast) | Holarctic Mediterranean, semi-humid, near the coast or oceanic, T below 17 °C, below 1300 m | Manzanita, ceanothus, laurel shrubs, sagebrush; Monterey cypress, twisted pines, a few columnar Mediterranean cypresses | Grass, flowers (cornflower, orange tulip, pink petals), lichen (pale moss carpet) | Sand, coarse dirt, grass; sand below | Thick sea fog (visibility about 230 blocks) |
| **Montane Chaparral**<br>`montane_chaparral` | Mountain shrubland (Sierra Nevada foothills) | Holarctic Mediterranean above 1300 m | Manzanita, scrub oak, ceanothus, chamise; ponderosa pine, juniper, limber pine | Grass, flowers | Coarse dirt, gravel, grass | Granite boulders, many stones; goats; stony-peaks music |
| **Fynbos**<br>`fynbos` | Cape heathland (South Africa) | Cape realm, Mediterranean climate, semi-arid or semi-humid | Proteas, rhododendrons, laurel shrubs | Ericas (flowering azalea), restios (tall dry grass), dry grass, many flowers (peony, pink tulip, torchflower, allium, wildflowers) | Sand, coarse dirt, grass | Tea-coloured (tannin) water; plains villages |
| **Mallee**<br>`mallee` | Multi-stemmed eucalypt scrub (southern Australia) | Australasian realm: Mediterranean with A 0.5-1.25; also semi-arid country at 16-20 °C | Multi-stemmed mallee eucalypts in clumps, single eucalypts; saxaul, thorn shrubs | Spinifex (dry grass), saltbush (bush), flowers; ironstone stones | Red sand, coarse dirt, grass; red sandstone below | Savanna villages |
| **Mediterranean Woodland (Maquis)**<br>`mediterranean_woodland` | Evergreen oak woodland and maquis (Mediterranean basin) | Mediterranean climates that are semi-humid or humid: Holarctic (where not chaparral), Australasian with A ≥ 1.25, and humid Mediterranean country with T ≥ 10 °C | Holm oak, olive, stone pine, oak; maquis of laurel shrubs, scrub oak, chamise, sagebrush; **columnar Mediterranean cypresses** | Dry grass, grass, poppies, cornflowers; limestone stones | Coarse dirt, red sand, grass | Plains villages, pillager outposts |
| **Pinyon-Juniper Woodland**<br>`pinyon_juniper_woodland` | Pygmy conifer woodland (Colorado Plateau) | Semi-arid uplands: 1300-2700 m, T 5-14 °C, A > 0.7, hilly ground | Juniper, pinyon pine; sagebrush | Dry grass, prickly pear; red sandstone stones | Red sand, coarse dirt, grass; red sandstone below | Desert villages; badlands music |

---

## Temperate

### Temperate rainforests

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Perhumid (Classic) Rainforest**<br>`perhumid_rainforest` | Temperate rainforest of the Pacific Northwest (Olympic Peninsula) | Humid, T 4-14 °C, A > 3.5, oceanic (σ < 5.5), where not redwood or Valdivian | Western hemlock, giant Sitka spruce, western red cedar, Douglas fir, moss-draped big-leaf maple, alder; laurel, hazel and rhododendron beneath | Ferns, large ferns, moss carpets and moss beds, mossy nurse logs, mushrooms, salmonberry (sweet berries), grass | Grass, podzol, moss; mossy cliffs | Fog (visibility about 190 blocks); taiga villages, trail ruins |
| **Seasonal (Redwood) Rainforest**<br>`redwood_rainforest` | Coast redwood forest (northern California) | Humid, T 9-14 °C, A > 3.5, very mild (σ < 4.5), seasonal rain (CV > 50 %); also humid Mediterranean coasts with T ≥ 10 °C | Coast redwoods and young redwoods, Douglas fir, tanoak, laurel; rhododendron and laurel beneath | Sword ferns, redwood sorrel (pink petals, wildflowers), leaf litter, long fallen redwood logs, mushrooms | Podzol, coarse dirt, grass | Fog (visibility about 240 blocks); trail ruins |
| **Boreal (Cold) Rainforest**<br>`boreal_rainforest` | Cold coastal rainforest (south-east Alaska) | Humid, T < 4 °C, A > 3.0, σ < 7 | Western hemlock, tall spruce, Sitka spruce, red cedar, birch | Ferns, moss, nurse logs, mushrooms, blueberries (young sweet berries), lichen | Moss, podzol, grass | Fog; cold-climate farm animals; trail ruins |
| **Warm-Temperate (Valdivian/Kiwi) Rainforest**<br>`valdivian_rainforest` | Southern-hemisphere temperate rainforest (Chile, New Zealand) | Humid, T 14-17 °C, A > 3.0, σ < 5; also outside the Holarctic realm at T 8-14 °C with A > 3.5 | Southern beech (Nothofagus), laurels, podocarps (rimu, kahikatea); tree ferns beneath | Chusquea bamboo, ferns, moss, nurse logs, gunnera (big dripleaf), fuchsia (rose bush, poppy), vines | Moss, podzol, grass | Tea-coloured water, fog; jungle music |

The tropical **Montane (Cloud) Rainforest** belongs to the same mod group and is listed under [tropical](#tropical--subtropical).

### Temperate forests

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Temperate Deciduous Forest**<br>`temperate_deciduous_forest` | Broadleaf hardwood forest (eastern USA, Central Europe) | Semi-humid or humid, T 7-15 °C, not continental; also humid T ≥ 14 °C with frosty winters (Tc < 2 °C) | Closed canopy of beech, oak, big oak, maple, linden, hornbeam, some birch; hazel and holly beneath | Thick leaf litter, ferns, a little grass, spring flowers (lily of the valley, azure bluet, white tulip), fallen oak logs, mushrooms | Grass with podzol and coarse dirt | 80-93 % canopy cover. Foxes, wolves; woodland mansions, plains villages; forest music |
| **Hemiboreal Mixed Forest**<br>`hemiboreal_forest` | Mixed conifer and broadleaf forest (Baltic, southern Scandinavia) | Semi-humid or humid, T 3-7 °C, not continental; also T 1.5-4 °C with warm summers (Tw ≥ 17 °C) | Spruce, pine, birch, aspen, oak, linden, maple | Bilberry, ferns, moss, lily of the valley, grass, fallen birch logs, mushrooms | Podzol, moss, grass | Taiga villages, trail ruins |
| **Eucalypt Forest**<br>`eucalypt_forest` | Wet and dry sclerophyll gum forest (south-eastern Australia) | Australasian realm, warm-temperate, nearly frost-free (T ≥ 11 °C, Tc > 1 °C): semi-humid with A ≥ 1.3; humid with A < 2.8 above 14 °C, or with warm summers (Tw ≥ 15 °C) at 11-14 °C | Eucalypts, tall mountain ash and blue gum, mallee eucalypts; banksia and wattle (protea shrubs), tree ferns and laurel shrubs beneath | Tussock grass, grass, ferns, bark litter, fallen pale logs | Coarse dirt, red sand, grass | Open gum crowns, 58-70 % canopy; plains villages |

Riparian Forest, which follows rivers, is listed under [azonal](#azonal--geological).

### Temperate grasslands & heaths

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Tallgrass Prairie**<br>`tallgrass_prairie` | Tallgrass prairie (Kansas, Iowa) | Semi-humid, A from 1.3 to the prairie edge (about 1.48), in continental climates (T 3-15 °C) or warm frosty ones (T ≥ 15 °C) | Very rare bur oaks | Big bluestem (tall grass), short grass, prairie flowers (allium, oxeye daisy, cornflower, orange tulip), sunflowers | Grass | Horses; plains villages, pillager outposts; meadow music |
| **Mixed-Grass Prairie**<br>`mixed_grass_prairie` | Mixed prairie (Dakotas, Saskatchewan) | As tallgrass prairie, but drier (A 1.0-1.3) | A lone oak or hazel here and there | Tall grass, short grass, short dry grass, flowers, sunflowers | Grass with coarse dirt | Plains villages, pillager outposts; meadow music |
| **Oak Savanna**<br>`oak_savanna` | Open-grown oaks over tallgrass (Midwest oak openings, cross timbers) | The wet side of the prairie in continental climates above 5.5 °C (A about 1.5-1.75), and warm frosty climates on the prairie's wet side | Big oaks, oaks and live oaks in groves; hazel | Big bluestem, short grass, flowers, leaf litter | Grass with coarse dirt | Plains villages; meadow music |
| **Heathland / Moorland**<br>`heathland` | Heather moor (Scotland, Dartmoor) | Humid, oceanic (σ < 5.5), cool summers (Tw < 16.5 °C), A > 1.8, 150-1100 m, not in hollows | A few birches, twisted pines, juniper shrubs | Heather (flowering azalea), bracken (fern, large fern), gorse (wildflowers), grass | Podzol, coarse dirt, grass; mud patches below | Granite tors, bog pools; tea-coloured water; fog |

Temperate Shortgrass Prairie and the other dry grasslands are under [steppes](#steppes). Aspen Parkland is under [boreal](#boreal).

---

## Boreal

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Boreal Forest (True Taiga)**<br>`boreal_forest` | Spruce and pine taiga (Canada, Siberia) | Semi-humid with T < 3 °C, humid with T < 4 °C, and cold mountain forest (T < 1 °C) | Spruce, black spruce, pine, birch, aspen, larch: closed spruce stands alternating with open woodland | Lingonberry (young sweet berries), ferns, moss, reindeer lichen (pale moss carpet), fallen spruce logs, mushrooms, grass | Podzol, moss, coarse dirt, grass | Wolves, foxes; taiga villages, trail ruins |
| **Lichen Woodland (Open Taiga)**<br>`lichen_woodland` | Widely spaced black spruce over reindeer lichen (northern Québec) | Lowland, continental, cool summers (Tw about 12.5-14 °C), A 0.8-3.0 | Black spruce, stunted spruce, larch, birch; dwarf birch and willow shrubs | Thick reindeer lichen, moss, berries, grass | Pale moss, moss, podzol, grass | Bog pools; igloos, taiga villages |
| **Forest-Tundra (Ecotone)**<br>`forest_tundra` | Transition from taiga to tundra | Lowland timberline belt (Tw 10-12.5 °C), A ≥ 0.6 | Islands of stunted spruce, black spruce, larch and birch; dwarf birch and willow shrubs | Reindeer lichen, moss, berries, grass | Moss, podzol, grass; mud below | Ponds; igloos, taiga villages |
| **Aspen Parkland**<br>`aspen_parkland` | Aspen groves in fescue grassland (Canadian prairies) | The cold side of the prairie-forest border and the dry continental edge of the taiga (continental, T below about 5.5 °C) | Aspen groves, birch, spruce; willow and hazel shrubs | Tall grass, short grass, flowers, berries | Grass with coarse dirt | Sloughs (ponds); plains villages; meadow music |

---

## Polar & alpine

### Arctic and ice

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **High Arctic Tundra**<br>`high_arctic_tundra` | Sparse polar tundra (Canadian Arctic islands) | Treeless lowland, Tw below 5 °C | A rare polar willow | Moss, a little grass, arctic flowers, snow patches, frost-heaved stones | Snow, gravel, moss, coarse dirt, grass | Gravel-bottomed ponds; polar bears, foxes; igloos, snowy villages |
| **Low Arctic Tundra (Shrub Tundra)**<br>`shrub_tundra` | Shrub tundra (Alaska North Slope) | Treeless lowland, Tw 5-10 °C, A ≥ 0.5 | Dwarf birch and willow shrubs in patches | Grass, cottongrass (azure bluet), cloudberry (sweet berries), moss, lily pads | Moss, podzol, grass; mud below | Thermokarst ponds; igloos, snowy villages |
| **Polar Desert**<br>`polar_desert` | Frost desert (northern Greenland, Antarctic coast) | Treeless lowland with under 250 mm of rain and Tw < 6 °C; very cold dry land (A < 0.5 and T < −8 °C); deserts with T < −2 °C and Tw < 8 °C | none | Sparse moss, snow patches, frost-shattered stones | Snow, coarse dirt, stone, gravel | Polar bears; igloos |
| **Ice Sheet**<br>`ice_sheet` | Continental ice cap (Greenland, Antarctica) | Perennial ice (Tw below −0.5 °C), away from steep rock and mountain valleys | none | none | Snow, powder snow, blue ice; packed ice 30 blocks deep | Drifting snowflake particles; polar bears; igloos; frozen-peaks music |
| **Nunataks**<br>`nunataks` | Rock peaks breaking through the ice | Perennial ice on steep ground or ridges | none | A little moss (lichen) | Snow, gravel, andesite, stone | Goats; jagged-peaks music |

Ice Shelf, Pack Ice and Polar Sea are listed under [coastal & marine](#coastal--marine).

### Mountains

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Alpine Tundra**<br>`alpine_tundra` | Alpine grassland above the tree line | Treeless (Tw < 10 °C) montane or oceanic ground with A ≥ 0.75; the wetter tropical high plateau | Krummholz (wind-flattened conifers), juniper shrubs | Short grass, moss cushions, flowers (cornflower, pink petals), snow patches, stones | Snow, gravel, moss, grass | Boulders; goats; stony-peaks music |
| **Alpine Steppe**<br>`alpine_steppe` | Dry high grassland (Tibetan Plateau, Pamir) | Dry treeless montane ground (A < 0.75); dry montane timberline (A < 0.8); semi-arid land above 2600 m or montane with T < 5 °C | none | Stipa (short dry grass), short grass, moss cushions, flowers, many stones | Gravel, coarse dirt, grass | Llamas, goats; stony-peaks music |
| **Alpine Scree**<br>`alpine_scree` | Talus slopes of loose rock | Steep treeless mountain ground (slope over 0.7, or over 0.35 where Tw < 3 °C; over 0.75 in the timberline belt) | none | A little moss | Gravel, cobblestone, snow, andesite | Talus stones and boulders; jagged-peaks music |
| **Alpine Glacier**<br>`alpine_glacier` | Valley glacier | Perennial ice on montane ground with T above −14 °C | none | none | Moraine stripes of gravel, blue ice, powder snow, snow; packed ice 18 blocks deep | Moraine stones; frozen-peaks music |
| **Subalpine Meadow**<br>`subalpine_meadow` | Flower meadow at the tree line (Alps, Rockies) | Montane timberline belt (Tw 10-12.5 °C) with A ≥ 0.8, where the patch noise favours meadow | Clumps of subalpine fir ("fir islands") | Grass, wildflowers (cornflower, poppy, red tulip, azure bluet, allium, oxeye daisy) | Grass with gravel | Boulders; plains villages; meadow music |
| **Subalpine Forest**<br>`subalpine_forest` | Spruce-fir forest just below the tree line (Rockies) | The forest half of the montane timberline belt; mountain forest with Tw < 15 °C; humid montane ground with T < 4 °C | Subalpine fir, Engelmann spruce, limber pine, spruce; krummholz clumps | Huckleberry (sweet berries), grass, beargrass (oxeye daisy, cornflower, poppy), moss, fallen logs | Podzol, gravel, grass | Taiga villages; grove music |
| **Montane Conifer Forest**<br>`montane_conifer_forest` | Open pine and fir forest of temperate ranges (Sierra Nevada, Rockies) | Mountain forest below the subalpine belt (Tw ≥ 15 °C, T ≥ 1 °C); humid warm montane ground with frosty winters | Ponderosa pine, tall spruce, Douglas fir, pine; manzanita and ceanothus | Grass, pine needles (leaf litter), flowers | Coarse dirt, podzol, grass | Granite boulders; taiga villages; grove music |

Montane Chaparral is under [Mediterranean](#mediterranean--dry-shrublands), Montane Savanna and Cloud Rainforest under [tropical](#tropical--subtropical), and High-Altitude (Puna) Desert under [deserts](#deserts).

---

## Wetlands

Wetlands only form on flat, low ground in a wet climate: valley floors, basins and coastal lowlands, never hillsides (see [[Biome Selection]]). Most have the mod's leak-proof **surface pools**: bog pools, open water and flood sheets.

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Mangrove Forest**<br>`mangrove_forest` | Tidal mangrove forest (Sundarbans, Florida) | Sheltered, flat tidal coast, frost-free (Tc > 13 °C), T ≥ 20 °C, over 700 mm of rain | Mangroves and tall mangroves, rooting in water up to 5 blocks deep | Seagrass, grass | Muddy mangrove roots and mud; clay below | Tidal creeks; frogs; swamp huts; swamp music |
| **Peat Bog**<br>`peat_bog` | Raised sphagnum bog (Ireland, Scandinavia) | Cold wetlands (T < 4 °C or Tw < 15 °C) away from limestone; also very wet oceanic cool wetlands | Stunted spruce, twisted pine | Heather, cottongrass (azure bluet, lily of the valley), sphagnum (moss carpet), cranberry (sweet berries), lily pads, grass | Podzol, mud, rooted dirt and moss; mud 4 blocks deep | Bog pools; tea-coloured water; fog; swamp music |
| **Fen**<br>`fen` | Groundwater-fed sedge fen | Cool wetlands on limestone (or by noise) | Willow carr, alder, birch | Sedges (tall grass), grass, brown moss, orchids (blue orchid, pink tulip), reeds | Mud, moss, grass; clay below | Pools; swamp music |
| **Freshwater Marsh**<br>`freshwater_marsh` | Reed and cattail marsh | The wettest temperate wetlands, and warm non-tropical wetlands with A ≥ 1.8 | A few willows | Cattails (sugar cane), sedges, grass, lily pads, pondweed (seagrass), flowers | Grass with mud; clay below | Open water; frogs; swamp huts |
| **Deepwater Swamp**<br>`deepwater_swamp` | Bald-cypress swamp (Louisiana bayous) | Tropical wetlands with even rain; warm wetlands with T ≥ 15 °C and over 1100 mm of rain | Bald cypress with Spanish moss (standing in water up to 3 deep), willow, live oak; **cabbage palms** | Duckweed (lily pads), ferns, vines, mushrooms | Mud with grass patches; clay below | Standing water 2 blocks deep over large areas; swamp huts; fog |
| **Wet Meadow**<br>`wet_meadow` | Damp sedge-and-flower meadow | Less waterlogged temperate wetlands; warm non-tropical wetlands that are only moderately wet | Willow shrubs, a few willows | Sedges, grass, flowers (blue orchid, dandelion, oxeye daisy), rushes along the water, lily pads | Mud, moss, grass | Pools; plains villages; meadow music |
| **Flooded Grassland (Pampas)**<br>`flooded_grassland` | Seasonally flooded grassland (Pampas, Llanos) | Tropical wetlands with seasonal rain up to 22 °C; warm non-tropical wetlands with A < 1.8 | Rare fan palms | Pampas grass (tall grass), short grass, reeds, flowers, lily pads | Mud and grass | Wide flood sheets; frogs |
| **Flooded Savanna (Pantanal)**<br>`flooded_savanna` | Seasonally flooded savanna (Pantanal) | Tropical wetlands with seasonal rain (CV > 60 %) above 22 °C | Forest islands ("cordilheiras") of fan palms, figs and laurels | Tall grass, short grass, water hyacinth (lily pads), reeds | Mud and grass | Bays of open water ("bahías"); frogs |

Salt Marsh is listed under [coastal & marine](#coastal--marine).

---

## Coastal & marine

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Coral Reef**<br>`coral_reef` | Warm-water coral reef | Sea at T ≥ 22 °C, less than 70 m deep, in patches | none | Coral (warm-ocean vegetation), seagrass, sea pickles | Sand with some gravel; sandstone below | Very clear turquoise water. Tropical fish, pufferfish, dolphins, nautilus; ocean monuments, warm ocean ruins |
| **Tropical Sea**<br>`tropical_sea` | Warm open sea | Sea at T ≥ 20 °C | none | Seagrass, sea pickles | Sand with some gravel | Tropical fish, dolphins; ocean monuments, warm ocean ruins |
| **Temperate Sea**<br>`temperate_sea` | Mid-latitude sea | Sea at T 11-20 °C | none | Seagrass, kelp | Sand, gravel, clay | Cod, squid, dolphins; ocean monuments, cold ocean ruins |
| **Cold Sea**<br>`cold_sea` | Sub-polar sea | Sea at T 3-11 °C | none | Seagrass, kelp | Gravel, sand, clay | Cod, salmon; ocean monuments, cold ocean ruins |
| **Polar Sea**<br>`polar_sea` | Ice-covered sea | Sea at T −4 to 3 °C | none | Seagrass | Gravel, sand, clay | Freezes over; icebergs of packed and blue ice; polar bears |
| **Pack Ice**<br>`pack_ice` | Drifting sea ice | Sea at T below −4 °C | none | none | Gravel seabed | Frozen surface with pressure ridges of packed ice, icebergs, blue ice; polar bears; cold ocean ruins |
| **Ice Shelf**<br>`ice_shelf` | Floating ice shelf (Ross, Ronne) | Sea at T below −12 °C, less than 700 m deep | none | none | Gravel seabed | A **floating shelf**: snow-covered top 2-6 blocks above the water, sheer front, crevasses, blue ice underneath; snowflake particles |
| **Sandy Beach**<br>`sandy_beach` | Sand beach | The lowest strip of coast, gentle, T ≥ 8 °C, not granite or rugged | **Coconut palms** leaning over the sand, only within 48 blocks of tropical biomes | Marram (tall dry grass), beach grass | Sand; sandstone below | Low foredunes up to 2 blocks, driftwood logs, many seashells; turtles; buried treasure, beached shipwrecks |
| **Shingle Beach**<br>`shingle_beach` | Pebble beach | The beach strip where T < 8 °C, on granite, or on rugged coasts | none | Sea kale (bush) | Gravel, cobblestone, a little sand | Lots of pebbles, some driftwood; buried treasure, beached shipwrecks |
| **Sea Cliffs**<br>`sea_cliffs` | Rocky coastal cliffs | Steep coast (slope over 0.4) below 160 m | Rare juniper (gorse) shrubs | Short grass, thrift (pink petals, oxeye daisy) | Grass on top; the cliff faces show the local rock strata | Long sight lines (visibility about 480 blocks) |
| **Salt Marsh**<br>`salt_marsh` | Tidal salt marsh (Wadden Sea, New England) | Sheltered, very flat low coast, T 3-21 °C, A > 0.7 | none | Cordgrass (tall grass), grass, sea lavender (allium, azure bluet), samphire (bush) | Mud stripes and grass; clay below | Branching tidal creeks; frogs; swamp music |

---

## Azonal & geological

Biomes made by landforms and rock rather than by climate. Each one can be switched off when you create a world (see [[Biome Selection]]).

| Biome | What it is | Where it forms | Trees and shrubs | Ground plants | Surface | Notable |
|---|---|---|---|---|---|---|
| **Geothermal Fields**<br>`geothermal_fields` | Hot-spring and geyser basin (Yellowstone, Iceland) | Volcanic province, Tw > 6 °C, the most active spots (volcanic activity > 0.55), slope < 0.25 | Dead snags, a few pines | Grass, dry grass | Calcite (sinter), white, yellow and orange terracotta, tuff, grass; tuff 6 deep | **Hot springs** with calcite rims (2 deep); **geysers** (water over potent sulfur over lava, erupting periodically); **steam vents** (over magma, venting continuously); **sulfur crusts** with cinnabar; **fumaroles**; **mud pots**; the only biome with lava lakes at the surface. White ash particles, sulfur-caves music; no animals |
| **Basalt / Ash Plains**<br>`basalt_plains` | Young lava field (Craters of the Moon, Iceland) | Volcanic province, Tw > 6 °C, slope < 0.3, A < 3.0 | none | Moss, a little grass, ferns; scoria stones | Tuff, smooth basalt, moss, gravel, basalt; basalt 8 deep | **Spatter cones** of blackstone and basalt; falling ash particles; no animals |
| **Lava Tubes**<br>`lava_tubes` | Lava field with tube caves (Hawaii) | Volcanic province, Tw > 6 °C, moderately active (0.15-0.55), slope < 0.12, A < 3.5 | none | Moss, ferns, a little grass | Smooth basalt, moss, tuff, basalt; blackstone and basalt 14 deep | **Buried lava tubes** 4-9 blocks down, with skylight collapses and a little lava; dripstone; caves may open to the surface here; no animals; dripstone-caves music |
| **Riparian Forest**<br>`riparian_forest` | Gallery forest along rivers in dry country | Close to a river where the land is too dry for forest (A < 1.3, T > 2 °C); also deep valley bottoms in dry country | Cottonwood, willow, alder, fig; willow thickets | Reeds, grass, horsetails (fern), firefly bushes, pondweed | Sand, gravel bars, mud and grass; sand below | Backwater channels; the riverside strips need the Rivers option on |
| **Alluvial Fan**<br>`alluvial_fan` | Gravel fan at a mountain foot (Death Valley) | Dry country (A < 0.6), gentle mid-slope ground below high relief, Tw > 12 °C | Saxaul (creosote), sagebrush, thorn shrubs | Dry grass, many cobbles | Gravel and sand in stripes, cobblestone, coarse dirt; gravel 6 deep | Debris boulders; desert music |
| **Badlands**<br>`badlands` | Eroded clay hills (Badlands NP, Bryce) | Soft-sediment or sandstone province, dry (A < 0.7), T > 6 °C, gullied hills (slope 0.12-0.9, relief 25-260 m) below 2200 m | Rare junipers | Dead bushes, dry grass, prickly pear | Banded terracotta (40 blocks deep) with red sand and coarse dirt | **Hoodoos**: terracotta pillars 3-7 high capped with smooth sandstone. Armadillos; mesa mineshafts; badlands music |
| **Slot Canyons**<br>`slot_canyons` | Narrow sandstone slots (Antelope Canyon) | Sandstone province, A < 0.85, T > 4 °C, above 600 m, slope < 0.3 | Junipers, pinyon pine, sagebrush | Dry grass | Red sand, smooth red sandstone, red sandstone; banded rock 60 deep | **Slot canyons** 12-40 blocks deep with swaying, banded red-sandstone walls; mesa mineshafts |
| **Karst (Stone Forests)**<br>`karst_stone_forest` | Limestone stone forest and tower karst (Shilin, Guilin) | Limestone province, A > 1.1, T > 9 °C, Tw > 16 °C, below 2400 m, on rises and slopes | Laurels and laurel shrubs, oak | Bamboo, ferns, grass, moss | Stone, andesite, calcite, grass | **Stone forest** pillars 3-12 blocks high; **dolines** (sinkholes); dripstone; caves may open to the surface; dripstone-caves music |
| **Salt Flats (Playa)**<br>`salt_flats` | Dry salt lake (Bonneville, Salar de Uyuni) | The floors of closed basins in dry country, and very flat dry hollows | none | none | Calcite (salt crust), white terracotta, diorite; clay, then mud | **Brine sheets**; bones; no animals; desert music |
| **Inselbergs (Monadnocks)**<br>`inselbergs` | Isolated rock domes rising from plains (Uluru, Spitzkoppe) | Domes more than 70 m above the plain, slope > 0.22, T > 11 °C, A < 1.8, mostly in granite or sandstone provinces | Crevice shrubs: thorn shrubs, fig, laurel shrubs | Dry grass | Granite and diorite, or red terracotta, with coarse dirt | Granite tors and spalls; badlands music |

---
## Regional variants

Every main biome has **one regional variant** (ids 82-162): a real landscape that occurs inside its parent's climate. It differs from the parent in one of these ways:
- **substrate**: sand heath on sandstone, renosterveld on shale
- **landform**: old-growth groves on valley flats, elfin forest on exposed crests, muskeg in hollows
- **disturbance**: burned taiga, avalanche tracks
- **regional flora**: kauri, mopane, bristlecone pine

A variant keeps its parent's climate, music, mobs and structures unless noted. It has its own ground, plants, trees and colours. It replaces its parent in patches about 3 km across. With no preference it covers about a third of the parent's area; the **Favoured where** column says what makes it more common. Over the calibration areas most variants cover 20-50 % of their parent. For a switched-off azonal biome, its variant is gone too. Details: [[Biome Selection]].

The variants bring 16 new trees: Joshua tree, bristlecone pine, giant coast redwood, giant sequoia, kauri, elfin cloud-forest tree, tall beech, longleaf pine, saw palmetto, columnar juniper, big baobab, mopane, giant groundsel, nipa palm, Swiss stone pine, and charred snags.

### Tropical & subtropical variants

| Variant | Parent | What it is | Favoured where | Trees and shrubs | Plants and features | Surface |
|---|---|---|---|---|---|---|
| **Kerangas (Heath Forest)**<br>`kerangas_heath_forest` | Tropical Moist Forest | Stunted pole forest on white sand (Borneo) | Sandstone provinces (rare elsewhere) | Pole forest of small rainforest trees, laurels, podocarps, a few kauri; jungle shrubs | **Pitcher plants**, ferns, moss, lichen, leaf litter | Sand under podzol and grass; sandstone below; tea-coloured water |
| **Bamboo Forest**<br>`bamboo_forest` | Tropical Dry (Monsoon) Forest | Bamboo-dominated forest | Slopes | Teak and sal emergents | **Dense bamboo**, leaf litter, ferns, a little grass | Podzol and grass |
| **Longleaf Pine Flatwoods**<br>`longleaf_pine_flatwoods` | Subtropical Evergreen (Humid) Forest | Open pine savanna (Florida, Gulf Coast) | Flat sandy lowlands below about 400 m, sandstone and soft sediment | **Longleaf pine**, pine; **saw palmetto**, scrub oak beneath | Wiregrass (tall grass), dry grass, pitcher plants, pine straw (leaf litter); cypress ponds | Sand, coarse dirt, grass; sand below. Forest music and forest animals instead of pandas |
| **Elfin Cloud Forest**<br>`elfin_cloud_forest` | Montane (Cloud) Rainforest | Knee- to head-high, gnarled, moss-laden forest on ridges | Exposed crests, high ground (2200-3200 m) | **Elfin trees**, some cloud trees | Chusquea bamboo, bromeliads (small dripleaf), deep moss, ferns, orchids, vines, moss beds | Moss, podzol, grass. Even denser fog (visibility about 80 blocks) |
| **Baobab Savanna**<br>`baobab_savanna` | Typical (Open) Savanna | Baobab country (Madagascar, Tanzania) | Drier (A below 1.4) and hottest (T 22-27 °C) | Baobabs, **big baobabs**, acacias | Tall dry grass, short dry grass, flowers; termite mounds | As the parent |
| **Mopane Woodland**<br>`mopane_woodland` | Wooded Savanna | Mopane woodland (Zambezi valley) | Hot (T 21-26 °C) lowlands, below 400-1000 m | **Mopane**, baobabs; thorn coppice | Dry grass, grass, butterfly-leaf litter; many termite mounds | Coarse dirt, packed mud, grass |
| **Spiny Thicket**<br>`spiny_thicket` | Thorn Savanna (Veld) | Spiny forest (south-west Madagascar) | Slightly favours the hottest country (T 20-26 °C) | Dense thorn shrubs, saxaul, baobabs | Octopus trees (tall cactus columns), succulents (cholla), dead bushes, dry grass | As the parent |
| **Afroalpine Moorland**<br>`afroalpine_moorland` | Montane Savanna | Moorland of the East African peaks (Kilimanjaro, Rwenzori) | Above about 2600 m, more so towards 3600 m | **Giant groundsels** | Tussocks (tall dry grass), everlastings (flowering azalea), flowers, stones | Gravel, moss, grass. Colder; goats and sheep; stony-peaks music; no longer a savanna (no savanna villages) |

### Arid & semi-arid variants

| Variant | Parent | What it is | Favoured where | Trees and shrubs | Plants and features | Surface |
|---|---|---|---|---|---|---|
| **Hamada (Stony Desert)**<br>`hamada` | Subtropical (Hot) Desert | Rocky desert plateau with desert pavement (Sahara) | Rugged ground (relief 30-150 m) and plateaus (300-1200 m) | A few acacias and thorn shrubs in wadis; date palms by water | Desert pavement stones (brown terracotta, cobblestone, granite), dead bushes, red sandstone boulders. No dunes | Brown terracotta, red sandstone, coarse dirt, gravel |
| **Takyr (Clay Pan Desert)**<br>`takyr_clay_pan` | Cold Desert | Cracked clay pans (Central Asia) | Flat basin floors | Saxaul | Ephemeral pools on clay, dead bushes, dry grass, stones | Packed mud (clay crust), light-grey terracotta, sand, coarse dirt; clay below |
| **Lomas (Fog Oasis)**<br>`lomas_fog_oasis` | Coastal Desert | Fog-fed green hills of the Peruvian desert coast | The coastal fog belt: rises from 150 to 600 m, fades above 1000-1500 m | Laurel and thorn shrubs, tara trees (wide acacia, oak); date palms by water | Green grass, amancaes flowers (golden dandelion, cornflower, tulips), tillandsia (pale moss carpet), moss, a few cacti | Sand, coarse dirt, grass |
| **Bofedal (High Andean Wetland)**<br>`bofedal` | High-Altitude (Puna) Desert | Cushion-plant bog of the high Andes | Wet hollows on flat ground | none | Pools, cushion bog (moss), short grass, gentians (azure bluet, cornflower) | Mud, moss, grass; glacial-blue water |
| **Saline Steppe**<br>`saline_steppe` | Cold Steppe | Salt steppe around drying lakes | Flat basin floors, drier | Saxaul | Saltbush (bush), short dry grass, grass, tamarisk (pink tulip, allium); brine pools with calcite rims | Calcite and white terracotta salt crusts in patches, coarse dirt, grass; clay below |
| **Sandhills Prairie**<br>`sandhills_prairie` | Temperate Shortgrass Prairie | Grass-stabilised dune field (Nebraska Sandhills) | Sandstone and soft-sediment provinces | Sandsage (sagebrush) | **Grass-capped dunes** up to 8 blocks; interdune lakes; sand bluestem (tall grass), dry grass, short grass, yucca (bush), flowers | Sand and grass; sand 3 deep |
| **Succulent Karoo**<br>`succulent_karoo` | Subtropical (Warm) Steppe | Succulent semi-desert (Namaqualand) | The driest parts (A below 0.9), and the Cape realm | Thorn shrubs | Succulents (bush), cacti (cholla), dead bushes, dry grass, **spring flower carpets** (orange tulip, golden dandelion, wildflowers); quartz fields (calcite stones) | Red sand, coarse dirt, calcite, grass |
| **Basalt Scabland**<br>`basalt_scabland` | Shrub-Steppe | Flood-scoured basalt (Channeled Scablands) | Volcanic provinces, rises | Low sagebrush | Bunchgrass, buckwheat (golden dandelion, allium, white tulip), **mima mounds**, basalt stones, vernal pools on basalt | Smooth basalt, basalt, coarse dirt, grass |
| **Joshua Tree Woodland**<br>`joshua_tree_woodland` | Desert Chaparral | Mojave high desert | 700-1500 m (rare lower down) | **Joshua trees**; blackbrush (chamise, saxaul, sagebrush) | Cholla, dry grass, dead bushes, flowers; monzogranite boulders (granite) | Sand, gravel, grass, coarse dirt |
| **Maritime Succulent Scrub**<br>`maritime_succulent_scrub` | Coastal Sage Scrub | Cactus-rich coastal scrub (Baja California) | The warmest coasts (T 14-19 °C) | Sagebrush, thorn shrubs | **Prickly pear**, cardón (saguaro), agave (bush), dry grass, flowers | Sand, coarse dirt, grass |
| **Blue Oak Woodland**<br>`blue_oak_woodland` | Interior (Chamise) Chaparral | Oak woodland over golden grass (California foothills) | Gentle foothills and valleys, moister | Blue oaks (oak), live oak, big oak; scrub oak, manzanita, ceanothus | Golden dry grass, green grass, poppies (orange tulip), cornflowers; granite boulders | Coarse dirt and grass. Grassland animals (farm animals, horses) |
| **Closed-Cone Pine Forest**<br>`closed_cone_pine_forest` | Maritime Chaparral | Monterey and bishop pine forest | Foggier, moister coasts | Pines, twisted pines, Monterey cypress, a few Mediterranean cypresses; manzanita and laurel beneath | Pine needles (leaf litter), lichen, ferns, grass, fallen logs | As the parent |
| **Bristlecone Pine Woodland**<br>`bristlecone_pine_woodland` | Montane Chaparral | Ancient pines on dolomite (White Mountains, California) | Above about 1800 m (more so towards 2800 m), favours limestone | **Bristlecone pines**, limber pine, dead snags; sagebrush | Bunchgrass (short dry grass), dolomite stones (calcite, diorite) | Calcite, gravel, diorite, coarse dirt; gravel below |
| **Renosterveld**<br>`renosterveld` | Fynbos | Grassy shrubland on shale (Western Cape) | Soft-sediment and ordinary provinces, drier | Renosterbos (sagebrush), proteas | Grass, dry grass, **bulb flowers** (tulips, allium) | Coarse dirt and grass |
| **Kwongan Sandplain Heath**<br>`kwongan_heath` | Mallee | Wildflower sandplain heath (south-western Australia) | Sandstone and granite provinces | Banksias (protea shrubs), ceanothus, rhododendrons; mallee clumps | Heath (flowering azalea), sedges, flowers (torchflower, pink tulip, golden dandelion, wildflowers) | Sand, coarse dirt, grass; sandstone below |
| **Dehesa (Oak Pasture)**<br>`dehesa` | Mediterranean Woodland (Maquis) | Grazed evergreen-oak parkland (Spain, Portugal) | Rolling plains (gentle slopes) | Holm oak, live oak; Mediterranean cypresses | Grass, dry grass, **spring flowers** (poppies, oxeye daisy, cornflower) | Coarse dirt and grass |
| **Gambel Oak Scrub**<br>`gambel_oak_scrub` | Pinyon-Juniper Woodland | Oak thickets of the southern Rockies | Higher ground (1800-2500 m), moister | Scrub-oak thickets, oak, serviceberry (hazel), a few ponderosa pines | Grass, flowers | Coarse dirt and grass |

### Temperate variants

| Variant | Parent | What it is | Favoured where | Trees and shrubs | Plants and features | Surface |
|---|---|---|---|---|---|---|
| **Mossy Maple Flats**<br>`mossy_maple_flats` | Perhumid (Classic) Rainforest | Elk-grazed river terraces (Hoh valley) | Valley floors, not slopes | Moss-draped big-leaf maples, alder, Sitka spruce, hemlock: open, with lawns between | Grass, ferns, moss, nurse logs, mushrooms | Moss and grass |
| **Old-Growth Redwood Grove**<br>`old_growth_redwood_grove` | Seasonal (Redwood) Rainforest | Cathedral groves of the tallest trees on Earth | Alluvial flats on valley floors | **Giant coast redwoods**, redwoods | Redwood sorrel (pink petals), sword ferns, leaf litter, huge fallen logs (10-16 long), mushrooms | As the parent; denser fog (visibility about 200 blocks) |
| **Mountain Hemlock Parkland**<br>`mountain_hemlock_parkland` | Boreal (Cold) Rainforest | Subalpine tree clumps and meadows (Cascades) | High ground (400-1100 m), ridges | Clumps of mountain hemlock, subalpine fir | Heather, huckleberry, grass, lupines (cornflower, poppy, azure bluet), snow patches, tarns | Moss, podzol, grass. Counts as mountain; meadow music |
| **Kauri Forest**<br>`kauri_forest` | Warm-Temperate (Valdivian/Kiwi) Rainforest | Kauri forest (Waipoua, New Zealand) | Warmer (T 11-15 °C) ridges | **Kauri** emergents over podocarps, laurels, southern beech; tree ferns | Ferns, moss, pale nurse logs, leaf litter | As the parent; warmer |
| **Old-Growth Beech Forest**<br>`old_growth_beech_forest` | Temperate Deciduous Forest | Primeval beech forest (Carpathians) | Wetter (A 1.6-3) uplands (300-900 m) | **Tall beeches**, beech, maple, big oak; hazel saplings | Deep leaf litter, few ferns, anemones (lily of the valley, white tulip), fallen logs, standing snags, many mushrooms | Podzol, coarse dirt, grass |
| **Silver Birch Forest**<br>`silver_birch_forest` | Hemiboreal Mixed Forest | Birch woodland (Scandinavia, Russia) | Anywhere in the parent | Birch, tall birch, aspen, spruce; hazel and willow | Grass, bilberry, ferns, flowers (lily of the valley, azure bluet), **fly agaric** (red mushroom), fallen birch | As the parent |
| **Grassy Gum Woodland**<br>`grassy_gum_woodland` | Eucalypt Forest | Open grassy eucalypt woodland | Drier eucalypt country (A below 2) | Eucalypts, mallee and tall eucalypts; wattle (protea shrubs) | Kangaroo grass (tall grass), dry grass, grass, everlastings (golden dandelion, oxeye daisy, allium), fallen logs | Coarse dirt, red sand, grass |
| **Flint Hills (Rocky Tallgrass)**<br>`flint_hills_prairie` | Tallgrass Prairie | Rocky tallgrass on limestone (Kansas) | Hilly ground (relief 20-80 m), limestone | Oaks and hazel in the draws | Big bluestem, grass, flowers; chert (calcite stones), limestone ledges | Calcite, coarse dirt, grass |
| **Prairie Potholes**<br>`prairie_potholes` | Mixed-Grass Prairie | Glacial pothole ponds (Dakotas) | Flat plains with little relief | Willow shrubs | **Pothole ponds**, cattails (sugar cane), sedge rings, grass, flowers, duckweed | As the parent; pond floors of mud and clay |
| **Oak Barrens**<br>`oak_barrens` | Oak Savanna | Scrubby oak on sand (Great Lakes) | Sandstone and granite provinces | Oak, scrub oak, pine | Blueberries, lupines (cornflower), dry grass, tall grass, bracken | Sand, coarse dirt, grass |
| **Juniper Sand Heath**<br>`juniper_sand_heath` | Heathland / Moorland | Lowland sand heath with juniper (Lüneburg Heath) | Sandstone and soft-sediment provinces, drier | **Columnar junipers**, juniper shrubs, juniper; a few birches and pines | Heather, grass, lichen | Sand, podzol, grass. No fog |

### Boreal variants

| Variant | Parent | What it is | Favoured where | Trees and shrubs | Plants and features | Surface |
|---|---|---|---|---|---|---|
| **Burned Taiga (Fire Regrowth)**<br>`burned_taiga` | Boreal Forest (True Taiga) | Taiga after a forest fire | Drier taiga | **Charred snags**, regrowing aspen, birch, pine and black spruce | Charred fallen logs, fireweed (allium, pink tulip), grass, blueberries | Coarse dirt, black terracotta (charcoal), podzol, grass |
| **Black Spruce Muskeg**<br>`black_spruce_muskeg` | Lichen Woodland (Open Taiga) | Spruce bog (Canadian Shield) | Flat hollows | Black spruce, stunted spruce, larch; Labrador tea (dwarf birch) | Pools, sphagnum (moss), cranberry, cottongrass, pitcher plants | Mud, moss, podzol, grass |
| **Palsa Mire**<br>`palsa_mire` | Forest-Tundra (Ecotone) | Peatland with frozen peat mounds (Lapland) | Flat hollows | Dwarf birch, stunted spruce | **Palsa mounds** (podzol), pools, cottongrass, cloudberry, lichen | Mud, moss, podzol, grass |
| **Quaking Aspen Grove**<br>`quaking_aspen_grove` | Aspen Parkland | Closed clonal aspen stand | Moister parkland (A 1.2-1.7) | Aspen, a few spruces; willow and hazel | Tall forbs (tall grass), grass, flowers, ferns, leaf litter | As the parent; counts as forest |

### Polar & alpine variants

| Variant | Parent | What it is | Favoured where | Trees and shrubs | Plants and features | Surface |
|---|---|---|---|---|---|---|
| **Wet Sedge Tundra**<br>`wet_sedge_tundra` | High Arctic Tundra | Waterlogged polygon tundra | Flat lowlands | none | **Polygon ponds**, sedges, grass, cottongrass, moss, snow patches | Mud, moss, grass |
| **Tussock Tundra**<br>`tussock_tundra` | Low Arctic Tundra (Shrub Tundra) | Cottongrass tussock tundra (Alaska) | Gentle ground | Dwarf birch, willow | **Tussocks** (raised turf blocks), lots of cottongrass, cloudberry, moss, grass, thermokarst ponds | As the parent |
| **Polygonal Patterned Ground**<br>`polygon_ground` | Polar Desert | Frost-sorted stone polygons | Flats | none | Moss, snow patches, frost-shattered stones | A network of cobblestone rings with snow, gravel and coarse dirt |
| **Blue Ice Area**<br>`blue_ice_area` | Ice Sheet | Wind-scoured bare blue ice (Antarctica) | Wind-scoured slopes | none | Rare **meteorites** (blackstone and raw iron blocks) | Blue ice, packed ice, snow |
| **Dry Valley**<br>`dry_valley` | Nunataks | Ice-free polar desert valley (McMurdo Dry Valleys) | Valley floors (gentler ground) | none | Ventifacts (granite, blackstone, andesite stones), boulders, **frozen ponds** | Sand, gravel, coarse dirt |
| **Alpine Fellfield**<br>`alpine_fellfield` | Alpine Tundra | Frost-shattered stony alpine ground | Ridges and the coldest spots | none | Moss cushions, moss campion (pink petals), lichen, many frost-shattered stones, boulders, snow patches | Gravel, cobblestone, snow, moss, coarse dirt |
| **Kobresia Sedge Meadow**<br>`kobresia_meadow` | Alpine Steppe | Grazing lawn of the Tibetan Plateau | Moister (A 0.5-0.9), gentle ground | none | Dense short grass, moss cushions, gentians (cornflower), ponds | Moss and grass |
| **Rock Glacier**<br>`rock_glacier` | Alpine Scree | Slowly creeping rock rubble over ice | Cold cirques, gentler slopes | none | Blocks (cobblestone and andesite boulders), dense talus | Cobblestone, andesite, gravel, stone; packed ice beneath |
| **Debris-Covered Glacier**<br>`debris_covered_glacier` | Alpine Glacier | Glacier tongue buried under rubble | Valley tongues, milder | none | Debris boulders, rubble, **supraglacial ponds** | Packed ice, cobblestone, andesite, gravel; ice beneath |
| **Avalanche Track**<br>`avalanche_track` | Subalpine Meadow | Avalanche chute through the forest | Steep slopes | Slide alder (willow, hazel, dwarf birch shrubs) | Avalanche debris (fallen spruce logs), tall herbs, large ferns, flowers, stones | Gravel stripes, coarse dirt, grass |
| **Larch-Stone Pine Forest**<br>`larch_stone_pine_forest` | Subalpine Forest | Inner-alpine larch and arolla forest (Engadin) | Continental, drier ranges | Larch, **Swiss stone pine**, spruce; alpenrose (rhododendron), juniper | Bilberry, grass, flowers, boulders | As the parent |
| **Giant Sequoia Grove**<br>`giant_sequoia_grove` | Montane Conifer Forest | Giant sequoia grove (Sierra Nevada) | Moist (A 1-2) draws and hollows; rarer than most variants | **Giant sequoias**, ponderosa, tall spruce, pine, Douglas fir; dogwood (rhododendron), hazel | Leaf litter, ferns, grass, giant fallen logs, granite boulders | As the parent |

### Wetland variants

| Variant | Parent | What it is | Favoured where | Trees and shrubs | Plants and features | Surface |
|---|---|---|---|---|---|---|
| **Nipa Palm Swamp**<br>`nipa_palm_swamp` | Mangrove Forest | Nipa palm estuary (Southeast Asia) | Estuaries, away from the open sea | **Nipa palms**, mangroves | Tidal creeks, reeds, seagrass, grass | As the parent |
| **String Bog (Aapa Mire)**<br>`string_bog` | Peat Bog | Patterned mire of peat strings and water-filled flarks (Finland) | Continental climates (σ 6-12) | Twisted pine, stunted spruce | **Linear flarks** (ridged pools), sedges, cottongrass, sphagnum, heather, cranberry | As the parent; colder |
| **Alder Carr**<br>`alder_carr` | Fen | Waterlogged alder wood | Anywhere in the parent | Alders, birch, willow; willow shrubs | Pools, ferns, sedges, moss, marsh marigolds (golden dandelion, blue orchid), fallen birch | Mud, moss, podzol, grass; counts as forest |
| **Reed Bed**<br>`reed_bed` | Freshwater Marsh | Dense reed swamp | Anywhere in the parent | A rare willow shrub | **Dense reeds** (sugar cane), sedges, open water, lily pads | As the parent |
| **Bottomland Hardwood Forest**<br>`bottomland_hardwood_forest` | Deepwater Swamp | Floodplain hardwood forest (Mississippi valley) | Low rises; only outside the tropics | Big oaks, maple, live oak, cottonwood, bald cypress, willow; laurel and hazel; cabbage palms | Sloughs, canebrake (bamboo), ferns, leaf litter, vines, fallen oaks, mushrooms | Mud, podzol, grass; counts as forest |
| **Tussock Sedge Meadow**<br>`tussock_sedge_meadow` | Wet Meadow | Sedge meadow of raised tussocks | Anywhere in the parent | Willow shrubs | Pools, **tussocks**, sedges, grass, flowers | Mud, moss, grass |
| **Palm Grassland (Palmares)**<br>`palm_grassland` | Flooded Grassland (Pampas) | Yatay palm grassland (Argentina, Uruguay) | Low rises, warmer (T 15-20 °C) | **Yatay palms** (fan palms) | Pampas grass, short grass, flowers, floods | As the parent |
| **Murundu Mound Savanna**<br>`murundu_savanna` | Flooded Savanna (Pantanal) | Seasonally flooded grassland dotted with earth mounds (Brazil) | Anywhere in the parent | Fan palms, acacias and miombo on the mounds | Floodwater, **murundus** (grassy mounds), termite mounds, tall grass, water hyacinth | As the parent |

### Coastal & marine variants

| Variant | Parent | What it is | Favoured where | Trees and shrubs | Plants and features | Surface |
|---|---|---|---|---|---|---|
| **Coral Lagoon**<br>`coral_lagoon` | Coral Reef | Shallow reef lagoon | Shallow water (above 10-40 m) | none | Coral bommies, turtle grass (tall seagrass), seagrass, sea pickles | Sand with a little gravel; even clearer water |
| **Tropical Seagrass Meadow**<br>`seagrass_meadow` | Tropical Sea | Seagrass beds | Only shallower than 45 m, more so near 10 m | none | **Dense tall and short seagrass**, sea pickles | Sand |
| **Kelp Forest**<br>`kelp_forest` | Temperate Sea | Giant kelp forest (California) | Only shallower than 60 m | none | **Giant kelp**, seagrass | Rocky floor: stone, cobblestone, gravel, sand |
| **Iceberg Alley**<br>`iceberg_sea` | Cold Sea | Iceberg-strewn sea (Newfoundland) | The coldest water (T below 9 °C) | none | **Icebergs**, seagrass, kelp | As the parent |
| **Polynya**<br>`polynya` | Polar Sea | Open water inside the sea ice | Shelf waters (shallower than about 200 m) | none | Seagrass | Does **not** freeze over |
| **Ice Shelf Melt Ponds**<br>`melt_pond_ice_shelf` | Ice Shelf | Ice shelf with surface melt | The mildest shelves (T −18 to −8 °C) | none | Blue-ice-topped floating shelf with **melt ponds** | As the parent; milder |
| **Ridged Multiyear Ice**<br>`ridged_multiyear_ice` | Pack Ice | Thick, heavily ridged old sea ice | The coldest pack (T below −6 °C) | none | Many more pressure ridges, blue-ice rubble, icebergs | As the parent; colder |
| **Coastal Dune Field**<br>`coastal_dune_field` | Sandy Beach | Coastal dunes (Outer Banks, Les Landes) | Flat coasts | Twisted dune pines; coconut palms near tropical biomes | **Dunes** up to 7 blocks, marram, beach grass, sea rocket (bush) | Sand |
| **Black Sand Beach**<br>`black_sand_beach` | Shingle Beach | Volcanic black-sand beach (Iceland, Hawaii) | Volcanic coasts (rare elsewhere) | none | Basalt and blackstone pebbles, sea kale | Black sand (black concrete powder) and basalt; blackstone under water |
| **White Chalk Cliffs**<br>`chalk_cliffs` | Sea Cliffs | Chalk cliffs (Dover, Rügen) | Limestone coasts | Juniper (gorse) shrubs | Short grass, downland flowers (cornflower, pink petals), flints (calcite stones) | Calcite and grass; cliffs of white chalk (calcite and diorite) instead of the local strata |
| **Tidal Mudflats**<br>`tidal_mudflats` | Salt Marsh | Bare intertidal mud (Wadden Sea) | The lowest ground (below about 10 m) | none | Tidal creeks, sparse samphire, cordgrass, seagrass | Mud, sand, clay |

### Azonal & geological variants

| Variant | Parent | What it is | Favoured where | Trees and shrubs | Plants and features | Surface |
|---|---|---|---|---|---|---|
| **Travertine Terraces**<br>`travertine_terraces` | Geothermal Fields | Stepped hot-spring terraces (Pamukkale, Mammoth Hot Springs) | Anywhere (slightly rarer than a third) | Dead snags | **Terrace pools** rimmed with calcite, hot springs, sulfur crusts | White and orange terracotta on calcite |
| **Mossy Lava Field**<br>`mossy_lava_field` | Basalt / Ash Plains | Moss-blanketed lava (Iceland) | Wet climates (A 1.2-2.5) | none | **Thick moss**, lichen, spatter cones, ferns | Basalt, smooth basalt and moss |
| **Kipuka Forest**<br>`kipuka_forest` | Lava Tubes | Forest island spared by the lava (Hawaii) | Wet climates (A 1-2) | Tall cloud-forest trees, laurels, tree ferns | Lava tubes with more skylights and no lava, ferns, moss | Podzol, moss, grass; counts as forest; forest music |
| **Desert Palm Oasis**<br>`desert_palm_oasis` | Riparian Forest | Palm oasis (Sahara, Arabia) | **Hot deserts only** (T > 17 °C, A < 0.8) | Date palms, fan palms; thorn shrubs, saxaul | **Spring pools** with sand beds and mud edges, reeds, grass | Sand, coarse dirt, grass. Dry desert climate, desert music |
| **Cactus Bajada**<br>`cactus_bajada` | Alluvial Fan | Cactus-covered fan (Sonoran Desert) | **Warm deserts only** (T > 14 °C) | Paloverde (acacia, thorn shrubs), creosote (saxaul) | **Saguaro forest**, cholla, barrel cactus, brittlebush, cobbles | As the parent |
| **Painted Hills**<br>`painted_hills` | Badlands | Bare, colour-banded clay hills (Oregon) | Rounded, gentler ground | none | Nearly bare: a rare dead bush | Red and yellow terracotta over banded terracotta |
| **Slickrock Domes**<br>`slickrock_domes` | Slot Canyons | Bare sandstone domes (Utah) | Anywhere in the parent | Junipers, pinyon pine | **Potholes** (pools in the rock), ephedra (bush), dry grass | Smooth sandstone, smooth red sandstone, cut sandstone, sandstone; keeps its own rock on cliffs |
| **Limestone Pavement**<br>`limestone_pavement` | Karst (Stone Forests) | Clints and grykes (the Burren, Yorkshire) | Flat ground | Hazel | **Grykes**: a net of narrow fissures 3-5 deep with moss floors; ferns, grass, moss, flowers (oxeye daisy, blue orchid), granite erratics | Stone, calcite, grass; keeps its own rock on cliffs |
| **Gypsum Dune Field**<br>`gypsum_dunes` | Salt Flats (Playa) | White gypsum dunes (White Sands) | Basin margins | none | **White dunes** up to 9 blocks, yucca (bush), dry grass | White concrete powder; calcite in hollows |
| **Balancing Rock Hills**<br>`balancing_rocks` | Inselbergs (Monadnocks) | Piled granite boulders (Matopos, Zimbabwe) | Granite provinces | Fig, thorn shrubs, baobab in crevices | **Granite pedestals**, boulder piles, dry grass, spalls | As the parent; keeps its own granite on cliffs |

---

## Biome index (A-Z)

All 162 biomes alphabetically, with id and family. Variants show their parent.
| Biome | Id | Family | Variant of |
|---|---|---|---|
| Afroalpine Moorland | `afroalpine_moorland` | Regional variant | Montane Savanna |
| Alder Carr | `alder_carr` | Regional variant | Fen |
| Alluvial Fan | `alluvial_fan` | Azonal & geological |  |
| Alpine Fellfield | `alpine_fellfield` | Regional variant | Alpine Tundra |
| Alpine Glacier | `alpine_glacier` | Polar & alpine: mountains |  |
| Alpine Scree | `alpine_scree` | Polar & alpine: mountains |  |
| Alpine Steppe | `alpine_steppe` | Polar & alpine: mountains |  |
| Alpine Tundra | `alpine_tundra` | Polar & alpine: mountains |  |
| Aspen Parkland | `aspen_parkland` | Boreal |  |
| Avalanche Track | `avalanche_track` | Regional variant | Subalpine Meadow |
| Badlands | `badlands` | Azonal & geological |  |
| Balancing Rock Hills | `balancing_rocks` | Regional variant | Inselbergs (Monadnocks) |
| Bamboo Forest | `bamboo_forest` | Regional variant | Tropical Dry (Monsoon) Forest |
| Baobab Savanna | `baobab_savanna` | Regional variant | Typical (Open) Savanna |
| Basalt / Ash Plains | `basalt_plains` | Azonal & geological |  |
| Basalt Scabland | `basalt_scabland` | Regional variant | Shrub-Steppe |
| Black Sand Beach | `black_sand_beach` | Regional variant | Shingle Beach |
| Black Spruce Muskeg | `black_spruce_muskeg` | Regional variant | Lichen Woodland (Open Taiga) |
| Blue Ice Area | `blue_ice_area` | Regional variant | Ice Sheet |
| Blue Oak Woodland | `blue_oak_woodland` | Regional variant | Interior (Chamise) Chaparral |
| Bofedal (High Andean Wetland) | `bofedal` | Regional variant | High-Altitude (Puna) Desert |
| Boreal (Cold) Rainforest | `boreal_rainforest` | Temperate: rainforests |  |
| Boreal Forest (True Taiga) | `boreal_forest` | Boreal |  |
| Bottomland Hardwood Forest | `bottomland_hardwood_forest` | Regional variant | Deepwater Swamp |
| Bristlecone Pine Woodland | `bristlecone_pine_woodland` | Regional variant | Montane Chaparral |
| Burned Taiga (Fire Regrowth) | `burned_taiga` | Regional variant | Boreal Forest (True Taiga) |
| Cactus Bajada | `cactus_bajada` | Regional variant | Alluvial Fan |
| Closed-Cone Pine Forest | `closed_cone_pine_forest` | Regional variant | Maritime Chaparral |
| Coastal Desert | `coastal_desert` | Arid: deserts |  |
| Coastal Dune Field | `coastal_dune_field` | Regional variant | Sandy Beach |
| Coastal Sage Scrub | `coastal_sage_scrub` | Arid: Mediterranean & dry shrublands |  |
| Cold Desert | `cold_desert` | Arid: deserts |  |
| Cold Sea | `cold_sea` | Coastal & marine |  |
| Cold Steppe | `cold_steppe` | Arid: steppes |  |
| Coral Lagoon | `coral_lagoon` | Regional variant | Coral Reef |
| Coral Reef | `coral_reef` | Coastal & marine |  |
| Debris-Covered Glacier | `debris_covered_glacier` | Regional variant | Alpine Glacier |
| Deepwater Swamp | `deepwater_swamp` | Wetlands |  |
| Dehesa (Oak Pasture) | `dehesa` | Regional variant | Mediterranean Woodland (Maquis) |
| Desert Chaparral | `desert_chaparral` | Arid: Mediterranean & dry shrublands |  |
| Desert Palm Oasis | `desert_palm_oasis` | Regional variant | Riparian Forest |
| Dry Valley | `dry_valley` | Regional variant | Nunataks |
| Elfin Cloud Forest | `elfin_cloud_forest` | Regional variant | Montane (Cloud) Rainforest |
| Eucalypt Forest | `eucalypt_forest` | Temperate: forests |  |
| Fen | `fen` | Wetlands |  |
| Flint Hills (Rocky Tallgrass) | `flint_hills_prairie` | Regional variant | Tallgrass Prairie |
| Flooded Grassland (Pampas) | `flooded_grassland` | Wetlands |  |
| Flooded Savanna (Pantanal) | `flooded_savanna` | Wetlands |  |
| Forest-Tundra (Ecotone) | `forest_tundra` | Boreal |  |
| Freshwater Marsh | `freshwater_marsh` | Wetlands |  |
| Fynbos | `fynbos` | Arid: Mediterranean & dry shrublands |  |
| Gambel Oak Scrub | `gambel_oak_scrub` | Regional variant | Pinyon-Juniper Woodland |
| Geothermal Fields | `geothermal_fields` | Azonal & geological |  |
| Giant Sequoia Grove | `giant_sequoia_grove` | Regional variant | Montane Conifer Forest |
| Grassy Gum Woodland | `grassy_gum_woodland` | Regional variant | Eucalypt Forest |
| Gypsum Dune Field | `gypsum_dunes` | Regional variant | Salt Flats (Playa) |
| Hamada (Stony Desert) | `hamada` | Regional variant | Subtropical (Hot) Desert |
| Heathland / Moorland | `heathland` | Temperate: grasslands & heaths |  |
| Hemiboreal Mixed Forest | `hemiboreal_forest` | Temperate: forests |  |
| High Arctic Tundra | `high_arctic_tundra` | Polar: arctic and ice |  |
| High-Altitude (Puna) Desert | `puna_desert` | Arid: deserts |  |
| Ice Sheet | `ice_sheet` | Polar: arctic and ice |  |
| Ice Shelf | `ice_shelf` | Coastal & marine |  |
| Ice Shelf Melt Ponds | `melt_pond_ice_shelf` | Regional variant | Ice Shelf |
| Iceberg Alley | `iceberg_sea` | Regional variant | Cold Sea |
| Inselbergs (Monadnocks) | `inselbergs` | Azonal & geological |  |
| Interior (Chamise) Chaparral | `chamise_chaparral` | Arid: Mediterranean & dry shrublands |  |
| Joshua Tree Woodland | `joshua_tree_woodland` | Regional variant | Desert Chaparral |
| Juniper Sand Heath | `juniper_sand_heath` | Regional variant | Heathland / Moorland |
| Karst (Stone Forests) | `karst_stone_forest` | Azonal & geological |  |
| Kauri Forest | `kauri_forest` | Regional variant | Warm-Temperate (Valdivian/Kiwi) Rainforest |
| Kelp Forest | `kelp_forest` | Regional variant | Temperate Sea |
| Kerangas (Heath Forest) | `kerangas_heath_forest` | Regional variant | Tropical Moist Forest (True Jungle) |
| Kipuka Forest | `kipuka_forest` | Regional variant | Lava Tubes |
| Kobresia Sedge Meadow | `kobresia_meadow` | Regional variant | Alpine Steppe |
| Kwongan Sandplain Heath | `kwongan_heath` | Regional variant | Mallee |
| Larch-Stone Pine Forest | `larch_stone_pine_forest` | Regional variant | Subalpine Forest |
| Lava Tubes | `lava_tubes` | Azonal & geological |  |
| Lichen Woodland (Open Taiga) | `lichen_woodland` | Boreal |  |
| Limestone Pavement | `limestone_pavement` | Regional variant | Karst (Stone Forests) |
| Lomas (Fog Oasis) | `lomas_fog_oasis` | Regional variant | Coastal Desert |
| Longleaf Pine Flatwoods | `longleaf_pine_flatwoods` | Regional variant | Subtropical Evergreen (Humid) Forest |
| Low Arctic Tundra (Shrub Tundra) | `shrub_tundra` | Polar: arctic and ice |  |
| Mallee | `mallee` | Arid: Mediterranean & dry shrublands |  |
| Mangrove Forest | `mangrove_forest` | Wetlands |  |
| Maritime Chaparral | `maritime_chaparral` | Arid: Mediterranean & dry shrublands |  |
| Maritime Succulent Scrub | `maritime_succulent_scrub` | Regional variant | Coastal Sage Scrub |
| Mediterranean Woodland (Maquis) | `mediterranean_woodland` | Arid: Mediterranean & dry shrublands |  |
| Mixed-Grass Prairie | `mixed_grass_prairie` | Temperate: grasslands & heaths |  |
| Montane (Cloud) Rainforest | `cloud_forest` | Tropical & subtropical |  |
| Montane Chaparral | `montane_chaparral` | Arid: Mediterranean & dry shrublands |  |
| Montane Conifer Forest | `montane_conifer_forest` | Polar & alpine: mountains |  |
| Montane Savanna | `montane_savanna` | Tropical & subtropical |  |
| Mopane Woodland | `mopane_woodland` | Regional variant | Wooded Savanna |
| Mossy Lava Field | `mossy_lava_field` | Regional variant | Basalt / Ash Plains |
| Mossy Maple Flats | `mossy_maple_flats` | Regional variant | Perhumid (Classic) Rainforest |
| Mountain Hemlock Parkland | `mountain_hemlock_parkland` | Regional variant | Boreal (Cold) Rainforest |
| Murundu Mound Savanna | `murundu_savanna` | Regional variant | Flooded Savanna (Pantanal) |
| Nipa Palm Swamp | `nipa_palm_swamp` | Regional variant | Mangrove Forest |
| Nunataks | `nunataks` | Polar: arctic and ice |  |
| Oak Barrens | `oak_barrens` | Regional variant | Oak Savanna |
| Oak Savanna | `oak_savanna` | Temperate: grasslands & heaths |  |
| Old-Growth Beech Forest | `old_growth_beech_forest` | Regional variant | Temperate Deciduous Forest |
| Old-Growth Redwood Grove | `old_growth_redwood_grove` | Regional variant | Seasonal (Redwood) Rainforest |
| Pack Ice | `pack_ice` | Coastal & marine |  |
| Painted Hills | `painted_hills` | Regional variant | Badlands |
| Palm Grassland (Palmares) | `palm_grassland` | Regional variant | Flooded Grassland (Pampas) |
| Palsa Mire | `palsa_mire` | Regional variant | Forest-Tundra (Ecotone) |
| Peat Bog | `peat_bog` | Wetlands |  |
| Perhumid (Classic) Rainforest | `perhumid_rainforest` | Temperate: rainforests |  |
| Pinyon-Juniper Woodland | `pinyon_juniper_woodland` | Arid: Mediterranean & dry shrublands |  |
| Polar Desert | `polar_desert` | Polar: arctic and ice |  |
| Polar Sea | `polar_sea` | Coastal & marine |  |
| Polygonal Patterned Ground | `polygon_ground` | Regional variant | Polar Desert |
| Polynya | `polynya` | Regional variant | Polar Sea |
| Prairie Potholes | `prairie_potholes` | Regional variant | Mixed-Grass Prairie |
| Quaking Aspen Grove | `quaking_aspen_grove` | Regional variant | Aspen Parkland |
| Reed Bed | `reed_bed` | Regional variant | Freshwater Marsh |
| Renosterveld | `renosterveld` | Regional variant | Fynbos |
| Ridged Multiyear Ice | `ridged_multiyear_ice` | Regional variant | Pack Ice |
| Riparian Forest | `riparian_forest` | Azonal & geological |  |
| Rock Glacier | `rock_glacier` | Regional variant | Alpine Scree |
| Saline Steppe | `saline_steppe` | Regional variant | Cold Steppe |
| Salt Flats (Playa) | `salt_flats` | Azonal & geological |  |
| Salt Marsh | `salt_marsh` | Coastal & marine |  |
| Sandhills Prairie | `sandhills_prairie` | Regional variant | Temperate Shortgrass Prairie |
| Sandy Beach | `sandy_beach` | Coastal & marine |  |
| Sea Cliffs | `sea_cliffs` | Coastal & marine |  |
| Seasonal (Redwood) Rainforest | `redwood_rainforest` | Temperate: rainforests |  |
| Shingle Beach | `shingle_beach` | Coastal & marine |  |
| Shrub-Steppe | `shrub_steppe` | Arid: steppes |  |
| Silver Birch Forest | `silver_birch_forest` | Regional variant | Hemiboreal Mixed Forest |
| Slickrock Domes | `slickrock_domes` | Regional variant | Slot Canyons |
| Slot Canyons | `slot_canyons` | Azonal & geological |  |
| Spiny Thicket | `spiny_thicket` | Regional variant | Thorn Savanna (Veld) |
| String Bog (Aapa Mire) | `string_bog` | Regional variant | Peat Bog |
| Subalpine Forest | `subalpine_forest` | Polar & alpine: mountains |  |
| Subalpine Meadow | `subalpine_meadow` | Polar & alpine: mountains |  |
| Subtropical (Hot) Desert | `hot_desert` | Arid: deserts |  |
| Subtropical (Warm) Steppe | `warm_steppe` | Arid: steppes |  |
| Subtropical Evergreen (Humid) Forest | `subtropical_evergreen_forest` | Tropical & subtropical |  |
| Succulent Karoo | `succulent_karoo` | Regional variant | Subtropical (Warm) Steppe |
| Takyr (Clay Pan Desert) | `takyr_clay_pan` | Regional variant | Cold Desert |
| Tallgrass Prairie | `tallgrass_prairie` | Temperate: grasslands & heaths |  |
| Temperate Deciduous Forest | `temperate_deciduous_forest` | Temperate: forests |  |
| Temperate Sea | `temperate_sea` | Coastal & marine |  |
| Temperate Shortgrass Prairie | `shortgrass_prairie` | Arid: steppes |  |
| Thorn Savanna (Veld) | `thorn_savanna` | Tropical & subtropical |  |
| Tidal Mudflats | `tidal_mudflats` | Regional variant | Salt Marsh |
| Travertine Terraces | `travertine_terraces` | Regional variant | Geothermal Fields |
| Tropical Dry (Monsoon) Forest | `monsoon_forest` | Tropical & subtropical |  |
| Tropical Moist Forest (True Jungle) | `tropical_rainforest` | Tropical & subtropical |  |
| Tropical Sea | `tropical_sea` | Coastal & marine |  |
| Tropical Seagrass Meadow | `seagrass_meadow` | Regional variant | Tropical Sea |
| Tussock Sedge Meadow | `tussock_sedge_meadow` | Regional variant | Wet Meadow |
| Tussock Tundra | `tussock_tundra` | Regional variant | Low Arctic Tundra (Shrub Tundra) |
| Typical (Open) Savanna | `open_savanna` | Tropical & subtropical |  |
| Warm-Temperate (Valdivian/Kiwi) Rainforest | `valdivian_rainforest` | Temperate: rainforests |  |
| Wet Meadow | `wet_meadow` | Wetlands |  |
| Wet Sedge Tundra | `wet_sedge_tundra` | Regional variant | High Arctic Tundra |
| White Chalk Cliffs | `chalk_cliffs` | Regional variant | Sea Cliffs |
| Wooded Savanna | `wooded_savanna` | Tropical & subtropical |  |

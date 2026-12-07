# Trees and Vegetation

Terrain Diffusion replaces every vanilla biome with its own (see [[Biome Catalogue]]), and each of those biomes
carries its own trees, shrubs and ground plants. Every tree is modelled on a real species or growth form and is
built **only from vanilla blocks** (logs, leaves, vines, cocoa, moss), so resource packs restyle the trees
together with the rest of the world. This page lists every tree, shrub and plant the mod places, where it
grows and how dense it is.

In all there are **101 kinds of trees and shrubs**: 78 trees and 16 shrubs built with vanilla tree shapes, three
hand-built newcomers (beach coconut palm, riverside date palm, Mediterranean cypress), vanilla's two mangroves and
two kinds of dead snag. Four of the trees (coconut, date and fan palm, bald cypress) take hand-built shapes in new worlds.

Contents:
- [How trees are placed](#how-trees-are-placed)
- [Tree catalogue](#tree-catalogue): [Conifers](#conifers), [Temperate broadleaf trees](#temperate-broadleaf-trees), [Evergreen and subtropical trees](#evergreen-and-subtropical-trees), [Tropical and savanna trees](#tropical-and-savanna-trees), [Shrubs](#shrubs), [Palms and cypresses](#palms-and-cypresses), [Mangroves](#mangroves), [Dead trees](#dead-trees)
- [Fallen logs](#fallen-logs)
- [Ground plants](#ground-plants)
- [Flowers by biome](#flowers-by-biome)
- [Tree density per biome](#tree-density-per-biome)

Loose sticks, pinecones and stones on the ground are on the [[Ground Decorations]] page.

## How trees are placed

### Leaf colour

Oak, jungle, acacia, dark oak and mangrove leaves (and vines) take the **biome's foliage colour**. The same
leaf block can therefore look silver-grey in a shrubland and deep glossy green in a rainforest. Spruce and birch
leaves keep their fixed vanilla colours. Several species borrow another wood for its bark colour: mangrove logs
give the reddish bark of redwoods, sequoias and red cedars, pale oak logs the smooth grey bark of beech, hornbeam
and kauri, and stripped birch logs the pale bark of eucalypts.

### Attempts, not trunks

The numbers on this page are **attempts per chunk** (16x16 blocks). Minecraft's heightmaps already include the
leaves of trees placed a moment earlier, so a canopy tree only grows where no crown covers the ground yet: trees
fill the gaps until the canopy closes. The number of attempts therefore sets how closed the canopy is, not the
number of trunks. The counts were calibrated by simulating this against each tree's crown size:

| Biomes | Canopy cover |
|---|---|
| Tropical, cloud, Valdivian and temperate rainforests; temperate deciduous and subtropical evergreen forest | 80-93%, about 8 canopy trees per chunk (15 in tropical rainforest) |
| Boreal (patchy: closed spruce stands and open lichen woodland), hemiboreal, monsoon and riparian forest | 75-85% |
| Eucalypt forest (open gum crowns), deepwater swamp, subalpine and montane conifer forest | 58-70% |
| Mallee, Mediterranean woodland, wooded savanna, oak savanna, aspen parkland, chaparral | 30-60% |
| Lichen woodland, pinyon-juniper, thorn savanna, forest-tundra, shrub-steppe, open savanna | 12-35% |
| Prairies, heath, bogs and fens | a lone tree or a willow carr here and there |

A value below 1 means one attempt in so many chunks (0.2 = one attempt every 5 chunks). "Patchy" groups use
vanilla's noise threshold count: the number of attempts switches between two values across the landscape, which
gives groves and clearings (for example the boreal forest: 16 or 40 attempts per chunk).

Three kinds of planting are positioned on the bare ground instead, so they grow *beneath* the canopy:
- **understory** trees and shrubs (tree ferns, hazel, laurel shrubs, saw palmetto, ...) marked "understory" in the tables
- the stems of **multi-stemmed clumps** (mallee, krummholz, subalpine fir islands, mountain hemlock clumps), which grow through each other's crowns
- ground plants (grass, ferns, flowers, moss), which reach the forest floor instead of landing on the leaves

### Where a tree may not stand

- **Soil.** Trees need soil under the trunk: the block tag `terrain-diffusion-mc:tree_soil`, which holds
  `#minecraft:substrate_overworld` (dirt, mud, moss and grass blocks), `#minecraft:sand`,
  gravel, `#minecraft:terracotta`, packed mud, clay and snow blocks. (In Minecraft 26.x the `#minecraft:dirt` tag no
  longer contains grass, podzol or mycelium; the mod checks the wider tag so forests are not left with about one
  tree per chunk.) The vanilla mangroves keep their own rule and may root in water.
- **Water.** Trees are not placed in water, except mangroves (up to 5 blocks deep), bald cypresses in the deepwater
  swamp (up to 3 blocks) and nipa palms (up to 3 blocks).
- **Steep or rocky ground.** No tree grows where the slope is steeper than a rise of 0.9 over a run of 1
  (about 42 degrees), or where 4 or more of the 24 columns within two blocks show bare rock (stone and the other base stones,
  terracotta, calcite, basalt, blackstone, cobblestone, sandstone, packed or blue ice). Gravel, sand and boulders do not count,
  so trees still grow beside scree. Without this rule trees took root on the small steps of grass left between the
  rock of cliffs and mountainsides.
- **Rivers.** No tree grows in a river's channel or on its bars.

These site rules apply to every leafy tree (through the vanilla tree feature) and to the hand-built palms and
cypresses. They only act in Terrain Diffusion worlds.

- **Vines.** Every tree ignores vines, as vanilla jungle trees do, so vines hanging from a neighbour's crown do not
  stop a tree from growing in a gap. Pale hanging moss can be replaced by trees for the same reason. Ground
  decorations (pebbles, sticks...) are in `#minecraft:replaceable_by_trees`, so trees grow through them.

## Tree catalogue

Heights are the trunk height in blocks; the crown adds to it. The biome list gives the expected attempts per
chunk for that tree in that biome (its share of the biome's tree mix).

### Conifers

#### Spruce

Norway / white spruce.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 7-13 blocks
- **Crown:** conical spruce crown, radius 2-3
- **Grows in** (attempts per chunk): Boreal Forest (True Taiga) (11); Hemiboreal Mixed Forest (7.4); Quaking Aspen Grove (2.4); Subalpine Forest (2.4); Larch-Stone Pine Forest (2.2); Silver Birch Forest (2.2); Aspen Parkland (1)

#### Tall spruce

A taller form of the spruce.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 12-20 blocks
- **Crown:** conical spruce crown, radius 2-3
- **Grows in** (attempts per chunk): Boreal (Cold) Rainforest (11); Giant Sequoia Grove (4); Montane Conifer Forest (2.4)

#### Black spruce

A very narrow spire.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 6-11 blocks
- **Crown:** conical spruce crown, radius 1
- **Grows in** (attempts per chunk): Boreal Forest (True Taiga) (7.5); Lichen Woodland (Open Taiga) (4.9); Black Spruce Muskeg (3.6); Forest-Tundra (Ecotone) (1.5); Burned Taiga (Fire Regrowth) (0.44)

#### Stunted spruce

Stunted spruce of the tree line and of bogs.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 3-6 blocks
- **Crown:** conical spruce crown, radius 1
- **Grows in** (attempts per chunk): Black Spruce Muskeg (2.9); Lichen Woodland (Open Taiga) (2.5); Forest-Tundra (Ecotone) (2); Palsa Mire (0.5); Peat Bog (0.33); String Bog (Aapa Mire) (0.25)

#### Subalpine fir

A dense narrow cone reaching the ground.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 8-14 blocks
- **Crown:** conical spruce crown, radius 1-2
- **Grows in** (attempts per chunk): Subalpine Forest (12); Mountain Hemlock Parkland (2); Subalpine Meadow (0.64)

#### Engelmann spruce

Engelmann spruce.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 10-16 blocks
- **Crown:** conical spruce crown, radius 1-2
- **Grows in** (attempts per chunk): Subalpine Forest (9.5)

#### Sitka spruce

The giant Sitka spruce, the emergent of the perhumid rainforest.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, **2x2** blocks thick, 20-40 blocks
- **Crown:** tall narrow giant-conifer crown, 12-17 blocks deep
- **Extras:** podzol on the ground around the trunk
- **Grows in** (attempts per chunk): Perhumid (Classic) Rainforest (6.4); Boreal (Cold) Rainforest (2.7); Mossy Maple Flats (1.4)

#### Pine

Scots / lodgepole pine: a long bare bole and a small crown.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 10-17 blocks
- **Crown:** small tufted crown at the top, radius 1, 3-4 high
- **Grows in** (attempts per chunk): Hemiboreal Mixed Forest (5.6); Closed-Cone Pine Forest (3.9); Boreal Forest (True Taiga) (3.7); Subtropical Evergreen (Humid) Forest (2.2); Giant Sequoia Grove (2); Montane Conifer Forest (1.2); Longleaf Pine Flatwoods (1); Burned Taiga (Fire Regrowth) (0.89); Oak Barrens (0.44); Juniper Sand Heath (0.25); Geothermal Fields (0.05)

#### Twisted pine

A bent, wind-shaped pine.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** bends to one side, 6-9 blocks
- **Crown:** open, irregular crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Closed-Cone Pine Forest (2.6); Maritime Chaparral (0.4); String Bog (Aapa Mire) (0.25); Heathland / Moorland (0.17); Peat Bog (0.17); Coastal Dune Field (0.1)

#### Ponderosa pine

Ponderosa / Jeffrey pine: an open, irregular crown on a tall straight trunk.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 12-21 blocks
- **Crown:** open, irregular crown, radius 3, 3 high
- **Extras:** coarse dirt on the ground around the trunk
- **Grows in** (attempts per chunk): Montane Conifer Forest (6.1); Giant Sequoia Grove (4); Montane Chaparral (0.6); Gambel Oak Scrub (0.33)

#### Longleaf pine

Longleaf pine: a very tall clear bole and a tufted crown.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 14-22 blocks
- **Crown:** small tufted crown at the top, radius 2, 3-4 high
- **Grows in** (attempts per chunk): Longleaf Pine Flatwoods (6)

#### Limber pine

Whitebark / limber pine at the tree line.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** bends to one side, 4-6 blocks
- **Crown:** open, irregular crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Subalpine Forest (2.4); Bristlecone Pine Woodland (0.4); Montane Chaparral (0.2)

#### Bristlecone pine

Great Basin bristlecone pine: squat, wind-polished silver wood, sparse tufts of needles.

- **Blocks:** stripped pale oak log trunk, spruce leaves
- **Trunk:** bends to one side, 3-5 blocks
- **Crown:** open, irregular crown, radius 1, 2 high
- **Grows in** (attempts per chunk): Bristlecone Pine Woodland (1.2)

#### Swiss stone pine

Swiss stone pine (arolla): a dense rounded crown.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 6-10 blocks
- **Crown:** rounded crown, radius 2, 3 high
- **Grows in** (attempts per chunk): Larch-Stone Pine Forest (6.7)

#### Stone pine

Aleppo / stone pine: an umbrella crown.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** forked, leaning (acacia style), 6-10 blocks
- **Crown:** flat-topped crown, radius 3
- **Grows in** (attempts per chunk): Mediterranean Woodland (Maquis) (0.8)

#### Pinyon pine

Pinyon pine: a small rounded crown.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 3-5 blocks
- **Crown:** rounded crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Pinyon-Juniper Woodland (2); Slickrock Domes (0.12); Slot Canyons (0.04)

#### Douglas fir

Douglas fir.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, **2x2** blocks thick, 16-30 blocks
- **Crown:** tall narrow giant-conifer crown, 6-11 blocks deep
- **Extras:** podzol on the ground around the trunk
- **Grows in** (attempts per chunk): Seasonal (Redwood) Rainforest (4.3); Perhumid (Classic) Rainforest (4.2); Giant Sequoia Grove (2); Montane Conifer Forest (1.2)

#### Hemlock

Western hemlock.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 14-24 blocks
- **Crown:** conical spruce crown, radius 2-3
- **Grows in** (attempts per chunk): Boreal (Cold) Rainforest (13); Perhumid (Classic) Rainforest (13); Mountain Hemlock Parkland (6.8); Mossy Maple Flats (1.4)

#### Western red cedar

Western red cedar: a buttressed reddish trunk (mangrove log) and a broad drooping crown.

- **Blocks:** mangrove log trunk, spruce leaves
- **Trunk:** straight, **2x2** blocks thick, 14-26 blocks
- **Crown:** tall narrow giant-conifer crown, 9-14 blocks deep
- **Extras:** podzol on the ground around the trunk
- **Grows in** (attempts per chunk): Perhumid (Classic) Rainforest (6.4); Boreal (Cold) Rainforest (2.7)

#### Young redwood

A young coast redwood.

- **Blocks:** mangrove log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 14-22 blocks
- **Crown:** conical spruce crown, radius 2-3
- **Grows in** (attempts per chunk): Seasonal (Redwood) Rainforest (8.6)

#### Coast redwood

Coast redwood: tall red-barked giants (mangrove log).

- **Blocks:** mangrove log trunk, spruce leaves
- **Trunk:** straight, **2x2** blocks thick, 30-54 blocks
- **Crown:** tall narrow giant-conifer crown, 14-20 blocks deep
- **Extras:** podzol on the ground around the trunk; leaf litter beneath
- **Grows in** (attempts per chunk): Seasonal (Redwood) Rainforest (8.6); Old-Growth Redwood Grove (7)

#### Giant redwood

Old-growth coast redwood, the tallest tree in the mod.

- **Blocks:** mangrove log trunk, spruce leaves
- **Trunk:** straight, **2x2** blocks thick, 32-58 blocks
- **Crown:** tall narrow giant-conifer crown, 16-24 blocks deep
- **Extras:** podzol on the ground around the trunk; leaf litter beneath
- **Grows in** (attempts per chunk): Old-Growth Redwood Grove (7)

#### Giant sequoia

Giant sequoia: a massive cinnamon trunk with a rounded crown high above.

- **Blocks:** mangrove log trunk, spruce leaves
- **Trunk:** straight, **2x2** blocks thick, 26-42 blocks
- **Crown:** tall narrow giant-conifer crown, 8-13 blocks deep
- **Extras:** podzol on the ground around the trunk; leaf litter beneath
- **Grows in** (attempts per chunk): Giant Sequoia Grove (1.2)

#### Larch

Larch, the deciduous conifer of the forest-tundra (birch leaves for its pale green).

- **Blocks:** spruce log trunk, birch leaves
- **Trunk:** straight, 1 block thick, 7-11 blocks
- **Crown:** conical spruce crown, radius 1-2
- **Grows in** (attempts per chunk): Larch-Stone Pine Forest (11); Boreal Forest (True Taiga) (1.9); Black Spruce Muskeg (1.5); Forest-Tundra (Ecotone) (1); Lichen Woodland (Open Taiga) (0.82)

#### Utah juniper

Utah juniper: short, gnarled, with shaggy bark.

- **Blocks:** oak log trunk, spruce leaves
- **Trunk:** bends to one side, 2-3 blocks
- **Crown:** open, irregular crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Pinyon-Juniper Woodland (2.5); Juniper Sand Heath (0.57); Montane Chaparral (0.4); Slickrock Domes (0.38); Slot Canyons (0.11); Badlands (0.05)

#### Columnar juniper

Common juniper: narrow columns on sand heaths.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 2-4 blocks
- **Crown:** conical spruce crown, radius 1
- **Grows in** (attempts per chunk): Juniper Sand Heath (2.3)

#### Monterey cypress

Monterey cypress: a wind-sculpted flat top.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** bends to one side, 4-6 blocks
- **Crown:** open, irregular crown, radius 3, 2 high
- **Extras:** pale hanging moss (Spanish moss / old-man's-beard)
- **Grows in** (attempts per chunk): Closed-Cone Pine Forest (2.6); Maritime Chaparral (0.6)

#### Krummholz

Wind-flattened dwarf conifer mats.

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 2
- **Grows in** (attempts per chunk): Subalpine Forest (1); Alpine Tundra (0.22)

#### Podocarp

Podocarp emergent (rimu / kahikatea) of warm-temperate rainforest.

- **Blocks:** jungle log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 16-25 blocks
- **Crown:** open, irregular crown, radius 3, 4 high
- **Extras:** vines on the trunk
- **Grows in** (attempts per chunk): Kauri Forest (7.3); Kerangas (Heath Forest) (5.3); Warm-Temperate (Valdivian/Kiwi) Rainforest (5.1); Montane (Cloud) Rainforest (4.4)

#### Kauri

Kauri: a clean grey column with an emergent crown over the podocarp canopy.

- **Blocks:** pale oak log trunk, dark oak leaves
- **Trunk:** straight, **2x2** blocks thick, 18-28 blocks
- **Crown:** open, irregular crown, radius 4, 4 high
- **Extras:** vines on the trunk
- **Grows in** (attempts per chunk): Kerangas (Heath Forest) (2.7); Kauri Forest (2.5)

#### Bald cypress

Bald cypress draped in Spanish moss (old worlds; see [Palms and cypresses](#palms-and-cypresses) for new worlds).

- **Blocks:** spruce log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 10-17 blocks
- **Crown:** open, irregular crown, radius 3, 3 high
- **Extras:** pale hanging moss (Spanish moss / old-man's-beard)
- **Grows in** (attempts per chunk): Deepwater Swamp (13); Bottomland Hardwood Forest (2.4)

### Temperate broadleaf trees

#### Oak

Oak.

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 5-8 blocks
- **Crown:** rounded crown, radius 2, 3 high
- **Extras:** leaf litter beneath; bee nest (0.5% of trees)
- **Grows in** (attempts per chunk): Temperate Deciduous Forest (4.3); Hemiboreal Mixed Forest (1.9); Blue Oak Woodland (1.7); Gambel Oak Scrub (1.6); Oak Savanna (1.5); Oak Barrens (1.3); Mediterranean Woodland (Maquis) (0.4); Karst (Stone Forests) (0.36); Lomas (Fog Oasis) (0.17); Flint Hills (Rocky Tallgrass) (0.07); Tallgrass Prairie (0.03); Mixed-Grass Prairie (0.02)

#### Big oak

Big branching oak.

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** branching (big-oak style), 5-14 blocks
- **Crown:** big branching crown (big-oak style), radius 2
- **Extras:** leaf litter beneath; bee nest (0.5% of trees)
- **Grows in** (attempts per chunk): Bottomland Hardwood Forest (7.3); Temperate Deciduous Forest (4.3); Old-Growth Beech Forest (2.4); Oak Savanna (2); Blue Oak Woodland (0.42); Tallgrass Prairie (0.03); Mixed-Grass Prairie (0.01)

#### Beech

European / American beech: smooth grey bark (pale oak log) and a dense dome.

- **Blocks:** pale oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 7-11 blocks
- **Crown:** rounded crown, radius 3, 4 high
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Old-Growth Beech Forest (7.1); Temperate Deciduous Forest (5.8)

#### Tall beech

Old-growth beech: a tall smooth grey bole and a high dome.

- **Blocks:** pale oak log trunk, oak leaves
- **Trunk:** branching (big-oak style), 10-18 blocks
- **Crown:** big branching crown (big-oak style), radius 3
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Old-Growth Beech Forest (14)

#### Hornbeam

Hornbeam (pale oak log).

- **Blocks:** pale oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 5-7 blocks
- **Crown:** rounded crown, radius 2, 3 high
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Temperate Deciduous Forest (2.9)

#### Maple

Sugar maple / sycamore.

- **Blocks:** oak log trunk, dark oak leaves
- **Trunk:** straight, 1 block thick, 7-12 blocks
- **Crown:** rounded crown, radius 3, 3 high
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Bottomland Hardwood Forest (4.9); Temperate Deciduous Forest (4.3); Old-Growth Beech Forest (2.4); Hemiboreal Mixed Forest (1.9)

#### Mossy big-leaf maple

Big-leaf maple draped in moss.

- **Blocks:** oak log trunk, dark oak leaves
- **Trunk:** bends to one side, 7-10 blocks
- **Crown:** rounded crown, radius 3, 3 high
- **Extras:** pale hanging moss (Spanish moss / old-man's-beard); vines on the trunk
- **Grows in** (attempts per chunk): Mossy Maple Flats (8.4); Perhumid (Classic) Rainforest (4.2)

#### Linden

Linden / ash of mixed forests.

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 8-12 blocks
- **Crown:** rounded crown, radius 3, 3 high
- **Extras:** leaf litter beneath; bee nest (1% of trees)
- **Grows in** (attempts per chunk): Temperate Deciduous Forest (2.9); Hemiboreal Mixed Forest (1.9)

#### Birch

Birch.

- **Blocks:** birch log trunk, birch leaves
- **Trunk:** straight, 1 block thick, 6-9 blocks
- **Crown:** rounded crown, radius 2, 3 high
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Silver Birch Forest (11); Hemiboreal Mixed Forest (5.6); Alder Carr (3.6); Boreal (Cold) Rainforest (2.7); Boreal Forest (True Taiga) (1.9); Temperate Deciduous Forest (1.4); Burned Taiga (Fire Regrowth) (1.3); Aspen Parkland (1); Lichen Woodland (Open Taiga) (0.82); Forest-Tundra (Ecotone) (0.5); Juniper Sand Heath (0.25); Fen (0.2); Heathland / Moorland (0.17)

#### Tall birch

Tall birch.

- **Blocks:** birch log trunk, birch leaves
- **Trunk:** straight, 1 block thick, 9-14 blocks
- **Crown:** rounded crown, radius 2, 3 high
- **Grows in** (attempts per chunk): Silver Birch Forest (8.7)

#### Aspen

Aspen.

- **Blocks:** birch log trunk, birch leaves
- **Trunk:** straight, 1 block thick, 8-13 blocks
- **Crown:** rounded crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Quaking Aspen Grove (22); Aspen Parkland (6); Silver Birch Forest (2.2); Boreal Forest (True Taiga) (1.9); Hemiboreal Mixed Forest (1.9); Burned Taiga (Fire Regrowth) (1.3)

#### Alder

Alder / sycamore of river strips.

- **Blocks:** birch log trunk, dark oak leaves
- **Trunk:** straight, 1 block thick, 6-9 blocks
- **Crown:** rounded crown, radius 2, 3 high
- **Grows in** (attempts per chunk): Alder Carr (11); Riparian Forest (2.8); Mossy Maple Flats (2.8); Perhumid (Classic) Rainforest (2.1); Fen (0.2)

#### Willow

Willow with weeping vines.

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** bends to one side, 4-6 blocks
- **Crown:** rounded crown, radius 3, 3 high
- **Extras:** vines hanging from the leaves (45% per leaf)
- **Grows in** (attempts per chunk): Riparian Forest (4.2); Deepwater Swamp (2.6); Bottomland Hardwood Forest (2.4); Alder Carr (1.8); Wet Meadow (0.12); Freshwater Marsh (0.07)

#### Cottonwood

Fremont / eastern cottonwood.

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** branching (big-oak style), 7-16 blocks
- **Crown:** big branching crown (big-oak style), radius 3
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Riparian Forest (5.6); Bottomland Hardwood Forest (2.4); Temperate Shortgrass Prairie (0.02)

### Evergreen and subtropical trees

#### Live oak

Southern live oak: low, massive and spreading, with Spanish moss.

- **Blocks:** oak log trunk, dark oak leaves
- **Trunk:** **2x2**, short and spreading (dark-oak style), 4-7 blocks
- **Crown:** broad dark-oak crown
- **Extras:** pale hanging moss (Spanish moss / old-man's-beard)
- **Grows in** (attempts per chunk): Subtropical Evergreen (Humid) Forest (4.4); Deepwater Swamp (2.6); Bottomland Hardwood Forest (2.4); Oak Savanna (0.5); Blue Oak Woodland (0.42); Dehesa (Oak Pasture) (0.4); Interior (Chamise) Chaparral (0.1)

#### Holm oak

Holm / cork oak: a dense dark evergreen crown.

- **Blocks:** dark oak log trunk, dark oak leaves
- **Trunk:** straight, 1 block thick, 4-6 blocks
- **Crown:** rounded crown, radius 3, 2 high
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Mediterranean Woodland (Maquis) (2); Dehesa (Oak Pasture) (1.6); Interior (Chamise) Chaparral (0.1)

#### Olive

Olive: a silver crown on a gnarled trunk.

- **Blocks:** dark oak log trunk, azalea leaves
- **Trunk:** bends to one side, 2-3 blocks
- **Crown:** open, irregular crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Mediterranean Woodland (Maquis) (0.8)

#### Laurel

Laurel / camphor / magnolia: a glossy evergreen.

- **Blocks:** oak log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 6-10 blocks
- **Crown:** rounded crown, radius 3, 3 high
- **Extras:** vines on the trunk
- **Grows in** (attempts per chunk): Kauri Forest (11); Subtropical Evergreen (Humid) Forest (11); Warm-Temperate (Valdivian/Kiwi) Rainforest (7.6); Kipuka Forest (5.5); Kerangas (Heath Forest) (5.3); Seasonal (Redwood) Rainforest (2.2); Karst (Stone Forests) (1.1); Flooded Savanna (Pantanal) (0.8)

#### Big laurel

A big branching laurel.

- **Blocks:** oak log trunk, jungle leaves
- **Trunk:** branching (big-oak style), 6-14 blocks
- **Crown:** big branching crown (big-oak style), radius 3
- **Extras:** vines on the trunk
- **Grows in** (attempts per chunk): Tropical Moist Forest (True Jungle) (9.6); Subtropical Evergreen (Humid) Forest (4.4); Warm-Temperate (Valdivian/Kiwi) Rainforest (2.5)

#### Tanoak

Tanoak, under the redwoods.

- **Blocks:** oak log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 6-9 blocks
- **Crown:** rounded crown, radius 2, 3 high
- **Grows in** (attempts per chunk): Seasonal (Redwood) Rainforest (4.3)

#### Southern beech

Southern beech (Nothofagus): small dark leaves, gnarled.

- **Blocks:** dark oak log trunk, dark oak leaves
- **Trunk:** bends to one side, 8-12 blocks
- **Crown:** open, irregular crown, radius 3, 3 high
- **Extras:** vines on the trunk; pale hanging moss (Spanish moss / old-man's-beard)
- **Grows in** (attempts per chunk): Warm-Temperate (Valdivian/Kiwi) Rainforest (13); Kauri Forest (3.7)

#### Tree fern

Tree fern (Dicksonia / Cyathea): a fibrous trunk and a flat crown of fronds.

- **Blocks:** dark oak log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 3-6 blocks
- **Crown:** flat-topped crown, radius 2
- **Extras:** vines on the trunk
- **Grows in** (attempts per chunk): Warm-Temperate (Valdivian/Kiwi) Rainforest (6, understory); Kipuka Forest (6, understory); Kipuka Forest (5.5); Montane (Cloud) Rainforest (5, understory); Kauri Forest (5, understory); Eucalypt Forest (1.4, understory); Tropical Moist Forest (True Jungle) (1.1, understory); Subtropical Evergreen (Humid) Forest (0.67, understory)

#### Cloud-forest tree

Montane cloud-forest tree: twisted, laden with moss and lichen.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** bends to one side, 5-8 blocks
- **Crown:** open, irregular crown, radius 3, 3 high
- **Extras:** vines on the trunk; vines hanging from the leaves (20% per leaf); pale hanging moss (Spanish moss / old-man's-beard)
- **Grows in** (attempts per chunk): Montane (Cloud) Rainforest (26); Elfin Cloud Forest (5)

#### Tall cloud-forest tree

A taller, straight cloud-forest tree.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 10-16 blocks
- **Crown:** rounded crown, radius 3, 3 high
- **Extras:** vines on the trunk; pale hanging moss (Spanish moss / old-man's-beard)
- **Grows in** (attempts per chunk): Montane (Cloud) Rainforest (13); Kipuka Forest (11)

#### Elfin tree

Elfin (dwarf cloud-forest) tree: knee-high to head-high, gnarled and moss-laden.

- **Blocks:** jungle log trunk, azalea leaves
- **Trunk:** bends to one side, 2-4 blocks
- **Crown:** rounded crown, radius 2, 2 high
- **Extras:** vines on the trunk; pale hanging moss (Spanish moss / old-man's-beard)
- **Grows in** (attempts per chunk): Elfin Cloud Forest (25)

#### Eucalypt

Eucalypt with pale smooth bark (stripped birch log).

- **Blocks:** stripped birch log trunk, acacia leaves
- **Trunk:** straight, 1 block thick, 11-19 blocks
- **Crown:** open, irregular crown, radius 3, 3 high
- **Grows in** (attempts per chunk): Eucalypt Forest (10); Grassy Gum Woodland (3.6); Mallee (0.33)

#### Tall eucalypt

Mountain ash / blue gum: a very tall smooth pale trunk and an open crown.

- **Blocks:** stripped birch log trunk, acacia leaves
- **Trunk:** straight, 1 block thick, 18-30 blocks
- **Crown:** open, irregular crown, radius 3, 4 high
- **Grows in** (attempts per chunk): Eucalypt Forest (6); Grassy Gum Woodland (0.71)

#### Mallee eucalypt

Multi-stemmed mallee eucalypt with pale smooth bark (stripped birch log), planted in clumps.

- **Blocks:** stripped birch log trunk, acacia leaves
- **Trunk:** forked, leaning (acacia style), 3-6 blocks
- **Crown:** open, irregular crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Mallee (10); Eucalypt Forest (2); Kwongan Sandplain Heath (1.5); Grassy Gum Woodland (0.71)

#### Polylepis

Queñoa (Polylepis) of the puna.

- **Blocks:** stripped mangrove log trunk, acacia leaves
- **Trunk:** bends to one side, 3-5 blocks
- **Crown:** open, irregular crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Montane Savanna (0.08); High-Altitude (Puna) Desert (0.05)

#### Joshua tree

Joshua tree: a forked fibrous trunk ending in spiky rosettes (Mojave high desert).

- **Blocks:** stripped spruce log trunk, azalea leaves
- **Trunk:** forked, leaning (acacia style), 3-6 blocks
- **Crown:** flat-topped crown, radius 1
- **Grows in** (attempts per chunk): Joshua Tree Woodland (2.2)

#### Giant groundsel

Giant groundsel (Dendrosenecio): a forked trunk clothed in dead leaves, with cabbage-like rosettes.

- **Blocks:** stripped spruce log trunk, azalea leaves
- **Trunk:** forked, leaning (acacia style), 3-5 blocks
- **Crown:** flat-topped crown, radius 1
- **Grows in** (attempts per chunk): Afroalpine Moorland (1.2)

### Tropical and savanna trees

#### Kapok

Kapok, the emergent giant of the tropical rainforest.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** **2x2** jungle-giant trunk with side branches, 22-40 blocks
- **Crown:** jungle crown, radius 3
- **Extras:** vines on the trunk; vines hanging from the leaves (25% per leaf); cocoa pods (15% chance)
- **Grows in** (attempts per chunk): Tropical Moist Forest (True Jungle) (1.2)

#### Rainforest tree

Tropical rainforest canopy tree.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 8-18 blocks
- **Crown:** rounded crown, radius 2, 3 high
- **Extras:** vines on the trunk; vines hanging from the leaves (25% per leaf); cocoa pods (20% chance)
- **Grows in** (attempts per chunk): Tropical Moist Forest (True Jungle) (24); Tropical Dry (Monsoon) Forest (1.4)

#### Rainforest understory tree

Small tropical understory tree.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 4-7 blocks
- **Crown:** rounded crown, radius 2, 2 high
- **Extras:** vines on the trunk
- **Grows in** (attempts per chunk): Kerangas (Heath Forest) (11); Tropical Moist Forest (True Jungle) (3.3, understory)

#### Fig

Strangler fig / gallery-forest fig.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** **2x2**, short and spreading (dark-oak style), 6-10 blocks
- **Crown:** broad dark-oak crown
- **Extras:** vines on the trunk; vines hanging from the leaves (15% per leaf)
- **Grows in** (attempts per chunk): Tropical Moist Forest (True Jungle) (9.6); Subtropical Evergreen (Humid) Forest (2.2); Riparian Forest (1.4); Flooded Savanna (Pantanal) (0.8); Inselbergs (Monadnocks) (0.12); Balancing Rock Hills (0.12)

#### Teak

Teak: a tall deciduous monsoon tree with large leaves.

- **Blocks:** oak log trunk, jungle leaves
- **Trunk:** branching (big-oak style), 7-14 blocks
- **Crown:** big branching crown (big-oak style), radius 3
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Tropical Dry (Monsoon) Forest (5.6); Bamboo Forest (1)

#### Sal

Sal: a tall deciduous monsoon tree with large leaves.

- **Blocks:** dark oak log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 10-16 blocks
- **Crown:** rounded crown, radius 3, 3 high
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Tropical Dry (Monsoon) Forest (5.6); Bamboo Forest (1)

#### Umbrella acacia

Umbrella-thorn acacia.

- **Blocks:** acacia log trunk, acacia leaves
- **Trunk:** forked, leaning (acacia style), 5-9 blocks
- **Crown:** flat-topped crown, radius 2
- **Grows in** (attempts per chunk): Thorn Savanna (Veld) (0.75); Wooded Savanna (0.67); Typical (Open) Savanna (0.5); Murundu Mound Savanna (0.5); Cactus Bajada (0.33); Baobab Savanna (0.23); Subtropical (Warm) Steppe (0.17); Montane Savanna (0.17); Hamada (Stony Desert) (0.03)

#### Wide acacia

A wider, flatter umbrella acacia.

- **Blocks:** acacia log trunk, acacia leaves
- **Trunk:** forked, leaning (acacia style), 4-7 blocks
- **Crown:** flat-topped crown, radius 3
- **Grows in** (attempts per chunk): Typical (Open) Savanna (0.33); Wooded Savanna (0.33); Lomas (Fog Oasis) (0.17)

#### Miombo

Miombo woodland tree.

- **Blocks:** acacia log trunk, jungle leaves
- **Trunk:** forked, leaning (acacia style), 6-11 blocks
- **Crown:** flat-topped crown, radius 3
- **Grows in** (attempts per chunk): Wooded Savanna (1.7); Tropical Dry (Monsoon) Forest (1.4); Murundu Mound Savanna (0.5)

#### Mopane

Mopane: a compact crown of butterfly leaves.

- **Blocks:** dark oak log trunk, acacia leaves
- **Trunk:** straight, 1 block thick, 5-9 blocks
- **Crown:** rounded crown, radius 2, 2 high
- **Extras:** leaf litter beneath
- **Grows in** (attempts per chunk): Mopane Woodland (5.1)

#### Baobab

Baobab: a short massive trunk and a small crown.

- **Blocks:** acacia log trunk, acacia leaves
- **Trunk:** straight, **2x2** blocks thick, 6-10 blocks
- **Crown:** flat-topped crown, radius 3
- **Grows in** (attempts per chunk): Baobab Savanna (0.91); Mopane Woodland (0.86); Wooded Savanna (0.33); Spiny Thicket (0.25); Typical (Open) Savanna (0.17); Balancing Rock Hills (0.12)

#### Big baobab

Big baobab: a swollen trunk and a crown of short branches.

- **Blocks:** acacia log trunk, acacia leaves
- **Trunk:** straight, **2x2** blocks thick, 10-16 blocks
- **Crown:** flat-topped crown, radius 4
- **Grows in** (attempts per chunk): Baobab Savanna (0.46)

#### Coconut palm

Coconut palm of the jungle (old worlds; see [Palms and cypresses](#palms-and-cypresses) for new worlds).

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 7-12 blocks
- **Crown:** flat-topped crown, radius 2
- **Grows in** (attempts per chunk): Tropical Moist Forest (True Jungle) (4.8)

#### Date palm

Date palm of oases (old worlds; see [Palms and cypresses](#palms-and-cypresses) for new worlds).

- **Blocks:** stripped jungle log trunk, jungle leaves
- **Trunk:** bends to one side, 6-9 blocks
- **Crown:** flat-topped crown, radius 2
- **Grows in** (attempts per chunk): Desert Palm Oasis (4); Subtropical (Hot) Desert (0.01)

#### Fan palm

Carandá / buriti fan palm (old worlds; see [Palms and cypresses](#palms-and-cypresses) for new worlds).

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 8-13 blocks
- **Crown:** flat-topped crown, radius 2
- **Grows in** (attempts per chunk): Desert Palm Oasis (4); Palm Grassland (Palmares) (3); Flooded Savanna (Pantanal) (2.4); Deepwater Swamp (1, cabbage palms); Bottomland Hardwood Forest (1, cabbage palms); Murundu Mound Savanna (0.5); Flooded Grassland (Pampas) (0.05)

#### Nipa palm

Nipa palm: fronds rising straight from a creeping stem in the mud.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 1-2 blocks
- **Crown:** flat-topped crown, radius 2
- **Grows in** (attempts per chunk): Nipa Palm Swamp (11)

### Shrubs

#### Scrub oak

Scrub oak.

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 1-2 blocks
- **Crown:** low bush, radius 2
- **Grows in** (attempts per chunk): Gambel Oak Scrub (9.4); Interior (Chamise) Chaparral (4.1); Montane Chaparral (4); Mediterranean Woodland (Maquis) (1.8); Oak Barrens (1.8); Coastal Sage Scrub (1.3); Longleaf Pine Flatwoods (1, understory); Desert Chaparral (0.67); Blue Oak Woodland (0.5)

#### Chamise

Chamise.

- **Blocks:** dark oak log trunk, dark oak leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 1
- **Grows in** (attempts per chunk): Interior (Chamise) Chaparral (11); Coastal Sage Scrub (2.7); Desert Chaparral (2); Mediterranean Woodland (Maquis) (1.2); Joshua Tree Woodland (1.2); Montane Chaparral (1)

#### Manzanita

Manzanita, with red bark (stripped mangrove log).

- **Blocks:** stripped mangrove log trunk, oak leaves
- **Trunk:** bends to one side, 2-3 blocks
- **Crown:** open, irregular crown, radius 2, 2 high
- **Grows in** (attempts per chunk): Maritime Chaparral (5.8); Interior (Chamise) Chaparral (4.1); Montane Chaparral (4); Closed-Cone Pine Forest (2, understory); Montane Conifer Forest (1); Blue Oak Woodland (0.25)

#### Ceanothus

Ceanothus, with flowering azalea leaves.

- **Blocks:** oak log trunk, flowering azalea leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 2
- **Grows in** (attempts per chunk): Maritime Chaparral (3.5); Interior (Chamise) Chaparral (2.8); Montane Chaparral (2); Kwongan Sandplain Heath (1.7); Montane Conifer Forest (0.5); Blue Oak Woodland (0.25)

#### Protea

Protea (also used for banksias, renosterbos and wattles).

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 1
- **Grows in** (attempts per chunk): Fynbos (10); Kwongan Sandplain Heath (8.6); Eucalypt Forest (2.1, understory); Renosterveld (1.5); Grassy Gum Woodland (1); Montane Savanna (0.25)

#### Thorn shrub

Thorn shrub.

- **Blocks:** acacia log trunk, acacia leaves
- **Trunk:** straight, 1 block thick, 1-2 blocks
- **Crown:** low bush, radius 2
- **Grows in** (attempts per chunk): Spiny Thicket (7.1); Mopane Woodland (2); Thorn Savanna (Veld) (1.9); Desert Chaparral (1.3); Wooded Savanna (1); Maritime Succulent Scrub (1); Cactus Bajada (0.67); Mallee (0.5); Subtropical (Warm) Steppe (0.5); Lomas (Fog Oasis) (0.5); Desert Palm Oasis (0.5); Succulent Karoo (0.33); Cold Desert (0.25); Inselbergs (Monadnocks) (0.25); Balancing Rock Hills (0.25); Alluvial Fan (0.24); Hamada (Stony Desert) (0.06)

#### Jungle shrub

Jungle shrub.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 2
- **Grows in** (attempts per chunk): Tropical Moist Forest (True Jungle) (5.6, understory); Tropical Dry (Monsoon) Forest (2, understory); Kerangas (Heath Forest) (2, understory); Wooded Savanna (0.5)

#### Laurel shrub

Laurel shrub.

- **Blocks:** oak log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 1-2 blocks
- **Crown:** low bush, radius 2
- **Grows in** (attempts per chunk): Mediterranean Woodland (Maquis) (2.4); Maritime Chaparral (2.3); Fynbos (2); Subtropical Evergreen (Humid) Forest (2, understory); Perhumid (Classic) Rainforest (1.5, understory); Eucalypt Forest (1.4, understory); Coastal Sage Scrub (1.3); Karst (Stone Forests) (1.1); Seasonal (Redwood) Rainforest (1, understory); Tropical Dry (Monsoon) Forest (1, understory); Closed-Cone Pine Forest (1, understory); Bottomland Hardwood Forest (1, understory); Temperate Deciduous Forest (0.75, understory); Lomas (Fog Oasis) (0.5); Inselbergs (Monadnocks) (0.12)

#### Rhododendron

Rhododendron (also alpenrose and dogwood), with flowering azalea leaves.

- **Blocks:** oak log trunk, flowering azalea leaves
- **Trunk:** straight, 1 block thick, 1-2 blocks
- **Crown:** low bush, radius 2
- **Grows in** (attempts per chunk): Fynbos (2); Kwongan Sandplain Heath (1.7); Larch-Stone Pine Forest (1.7, understory); Subtropical Evergreen (Humid) Forest (1.3, understory); Seasonal (Redwood) Rainforest (1, understory); Perhumid (Classic) Rainforest (0.75, understory); Giant Sequoia Grove (0.75, understory)

#### Hazel

Hazel, a multi-stemmed understory shrub (also serviceberry).

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 2-3 blocks
- **Crown:** low bush, radius 2
- **Grows in** (attempts per chunk): Temperate Deciduous Forest (2.2, understory); Avalanche Track (2); Bottomland Hardwood Forest (1, understory); Limestone Pavement (1); Gambel Oak Scrub (1); Perhumid (Classic) Rainforest (0.75, understory); Silver Birch Forest (0.75, understory); Giant Sequoia Grove (0.75, understory); Quaking Aspen Grove (0.75, understory); Oak Savanna (0.5); Old-Growth Beech Forest (0.5, understory); Aspen Parkland (0.33); Flint Hills (Rocky Tallgrass) (0.07); Mixed-Grass Prairie (0.02)

#### Willow shrub

Willow shrub.

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 1
- **Grows in** (attempts per chunk): Low Arctic Tundra (Shrub Tundra) (6); Riparian Forest (3); Avalanche Track (3); Alder Carr (2); Forest-Tundra (Ecotone) (1.2); Silver Birch Forest (0.75, understory); Quaking Aspen Grove (0.75, understory); Aspen Parkland (0.67); Fen (0.6); Lichen Woodland (Open Taiga) (0.5); Tussock Sedge Meadow (0.5); Tussock Tundra (0.5); Wet Meadow (0.38); Prairie Potholes (0.14); Freshwater Marsh (0.13); High Arctic Tundra (0.1); Reed Bed (0.1)

#### Dwarf birch

Dwarf birch.

- **Blocks:** birch log trunk, birch leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 1
- **Grows in** (attempts per chunk): Low Arctic Tundra (Shrub Tundra) (8); Palsa Mire (2); Forest-Tundra (Ecotone) (1.8); Black Spruce Muskeg (1.5); Lichen Woodland (Open Taiga) (1); Avalanche Track (1); Tussock Tundra (1)

#### Juniper shrub

Juniper shrub (also gorse on sea cliffs).

- **Blocks:** spruce log trunk, spruce leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 1
- **Grows in** (attempts per chunk): Juniper Sand Heath (1.1); Larch-Stone Pine Forest (0.83, understory); Cold Steppe (0.17); Heathland / Moorland (0.17); Alpine Tundra (0.11); Sea Cliffs (0.1); White Chalk Cliffs (0.1)

#### Saw palmetto

Saw palmetto, a fan-leaved ground palm.

- **Blocks:** jungle log trunk, jungle leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** flat-topped crown, radius 1
- **Grows in** (attempts per chunk): Longleaf Pine Flatwoods (3, understory)

#### Sagebrush

Sagebrush, silver-grey through the biome's foliage tint.

- **Blocks:** oak log trunk, oak leaves
- **Trunk:** straight, 1 block thick, 1 block
- **Crown:** low bush, radius 1
- **Grows in** (attempts per chunk): Shrub-Steppe (7.7); Coastal Sage Scrub (6.7); Renosterveld (4.5); Maritime Succulent Scrub (3); Basalt Scabland (3); Maritime Chaparral (2.3); Pinyon-Juniper Woodland (2); Sandhills Prairie (1.5); Mediterranean Woodland (Maquis) (0.6); Joshua Tree Woodland (0.6); Slot Canyons (0.5); Bristlecone Pine Woodland (0.5); Alluvial Fan (0.48); Cold Steppe (0.17)

#### Saxaul

Saxaul / creosote bush.

- **Blocks:** stripped acacia log trunk, acacia leaves
- **Trunk:** bends to one side, 1-2 blocks
- **Crown:** open, irregular crown, radius 1, 2 high
- **Grows in** (attempts per chunk): Spiny Thicket (2.9); Desert Chaparral (2); Cactus Bajada (2); Shrub-Steppe (1.3); Joshua Tree Woodland (1.2); Mallee (1); Cold Desert (0.75); Saline Steppe (0.5); Desert Palm Oasis (0.5); Alluvial Fan (0.48); Thorn Savanna (Veld) (0.38); Subtropical (Warm) Steppe (0.33); Takyr (Clay Pan Desert) (0.33)

### Palms and cypresses

Palms and cypresses are **hand-built** by the mod's own features (`terrain-diffusion-mc:palm` and
`terrain-diffusion-mc:cypress`), still from vanilla blocks only. All blocks of a tree are gathered first and placed
together, so a tree that does not fit is not placed at all. Their leaves get real distances to the wood, so
**the crown decays like a vanilla tree's when the trunk is cut** (the few frond tips beyond decay range are left
out). They obey the same site rules as other trees (soil, no river channels, no steep or rocky ground).

> **New worlds only.** These shapes belong to *decor version 1*, which is stored per world as `decor_version`.
> Worlds created before it keep the old shapes listed in the catalogue above (coconut palm, date palm, fan palm,
> bald cypress) in chunks generated later, and get none of the new beach palms, riverside date palms or
> Mediterranean cypresses. The cabbage palms of the Deepwater Swamp and Bottomland Hardwood Forest are fan palms,
> so in older worlds they still appear there, in the old fan-palm shape.

| Tree | Style | Blocks | Trunk height | Where |
|---|---|---|---|---|
| Coconut palm | coconut, leaning 2.5 | jungle log and jungle wood, jungle leaves, cocoa pods | 9-14 | Tropical Moist Forest (replaces the old coconut palm) |
| Beach coconut palm | coconut, leaning 4 | jungle log and jungle wood, jungle leaves, cocoa pods | 8-13 | Sandy Beach and Coastal Dune Field, only within about 48 blocks of a tropical biome: tropical rainforest, monsoon forest, mangrove forest, coral reef, tropical sea or one of their variants (1.5 attempts per chunk) |
| Date palm | date, leaning 1 | jungle log and jungle wood, jungle leaves, cocoa pods | 6-10 | Desert Palm Oasis, Subtropical (Hot) Desert (replaces the old date palm) |
| Riverside date palm | date, leaning 1 | jungle log and jungle wood, jungle leaves, cocoa pods | 6-10 | Subtropical (Hot) Desert, Coastal Desert, Hamada, Lomas: only within 5 blocks of water (3 attempts per chunk) |
| Fan palm (cabbage palm, carandá) | fan, leaning 0.6 | jungle log and jungle wood, jungle leaves | 7-12 | Flooded Savanna, Palm Grassland, Desert Palm Oasis, Murundu Mound Savanna, Flooded Grassland; new: cabbage palms in Deepwater Swamp and Bottomland Hardwood Forest (1 attempt per chunk) |
| Bald cypress | bald | spruce log and spruce wood, mangrove leaves, pale hanging moss | 11-16 plus the water depth | Deepwater Swamp (in water up to 3 deep), Bottomland Hardwood Forest |
| Mediterranean cypress | columnar | spruce log, spruce leaves | 8-14 | Mediterranean Woodland and Dehesa (1.5 attempts per chunk), Maritime Chaparral and Closed-Cone Pine Forest (1 per 3 chunks) |

**Palm shapes.** A slender trunk without branches that bends more and more towards the top, ending in a crown of
long fronds that arch out and droop at their tips. Each frond is a chain of leaves; the long fronds of coconut and
date palms start from a short woody frond base. About 30% of fronds are one block shorter.
- **Coconut:** 8-10 long fronds reaching 5 blocks out and drooping 2 blocks below the crown. The trunk **leans
  towards open water** when there is some within 10 blocks (80% of the time; otherwise in a random direction).
  Coconuts are cocoa pods under the crown (35% chance per side; 40% on beach palms).
- **Date:** a dense crown of 10-12 stiff arching fronds over a ring of up to 8 old fronds hanging down, and
  clusters of dates (cocoa pods, 50% chance per side). Straighter trunk.
- **Fan:** a straight trunk with a compact round head (3x3, two layers) and 12 short fronds: the cabbage palm,
  carandá or Washingtonia look. No fruit.

The amount of lean is random per tree, between 40% and 100% of the style's lean (the number in the table is the
sideways offset in blocks at the top).

**Bald cypress.** A trunk flaring into a **buttressed base** of wood two blocks high (three in water 2 or more deep),
2-5 **knees** standing 2-4 blocks from the trunk and rising one or two blocks out of the water or mud (none in water
over 3 deep), a flat-topped open crown of 3-5 spreading limbs ending in pads of foliage, and pale hanging moss under
the crown (from 12% of the leaves with open air beneath them, 1-3 blocks long). It may root in water up to 3 blocks deep; the
trunk grows taller by the depth of the water.

**Mediterranean (pencil) cypress.** A dense, narrow dark-green flame: one block wide at the foot and the tip, a plus
shape over most of its height with a few fuller rows about a third of the way up, tapering at the top, and reaching
almost to the ground.

### Mangroves

The Mangrove Forest uses vanilla's own mangrove and tall mangrove (roots, propagules and all), 25 attempts per
chunk in a 4:1 mix, in water up to 5 blocks deep. The Nipa Palm Swamp mixes vanilla mangroves into its nipa palms.

- **Mangrove (vanilla):** Mangrove Forest (20); Nipa Palm Swamp (2.8)
- **Tall mangrove (vanilla):** Mangrove Forest (5)

### Dead trees

Bare standing trunks, placed on solid ground that is not leaves or logs.

| Tree | Blocks | Height | Grows in |
|---|---|---|---|
| Dead snag | stripped spruce log | 3-7 | Bristlecone Pine Woodland (0.33); Old-Growth Beech Forest (0.33); Travertine Terraces (0.1); Geothermal Fields (0.1) |
| Charred snag | dark oak log (charred black) | 3-8 | Burned Taiga (Fire Regrowth) (4) |

## Fallen logs

Fallen trunks (vanilla's fallen tree feature) lie on the floor of many forests, as nurse logs in the rainforests.
Most carry moss carpet on top (35% per block) and brown or red mushrooms (8%), with vines on the stump.

| Biome | Log | Length | Per chunk | Moss | Mushrooms |
|---|---|---|---|---|---|
| Perhumid (Classic) Rainforest | spruce log | 6-12 | 2 | yes | yes |
| Seasonal (Redwood) Rainforest | mangrove log | 8-14 | 1 | yes | yes |
| Boreal (Cold) Rainforest | spruce log | 6-12 | 1.5 | yes | yes |
| Warm-Temperate (Valdivian/Kiwi) Rainforest | dark oak log | 6-12 | 1.2 | yes | yes |
| Montane (Cloud) Rainforest | jungle log | 6-12 | 1 | yes | yes |
| Temperate Deciduous Forest | oak log | 5-9 | 1 per 2 | yes | yes |
| Boreal Forest (True Taiga) | spruce log | 5-9 | 1 per 2 | yes | yes |
| Sandy Beach | stripped oak log | 3-5 | 1 per 6 | no | no |
| Subalpine Forest | spruce log | 5-9 | 1 per 3 | no | yes |
| Hemiboreal Mixed Forest | birch log | 5-9 | 1 per 2 | yes | yes |
| Eucalypt Forest | stripped birch log | 5-9 | 1 per 2 | no | yes |
| Closed-Cone Pine Forest | spruce log | 5-9 | 1 per 3 | no | yes |
| Mossy Maple Flats | spruce log | 6-12 | 1.2 | yes | yes |
| Old-Growth Redwood Grove | mangrove log | 10-16 | 1.2 | yes | yes |
| Kauri Forest | pale oak log | 6-12 | 1 | yes | yes |
| Old-Growth Beech Forest | pale oak log | 8-14 | 1.4 | yes | yes |
| Burned Taiga (Fire Regrowth) | dark oak log | 5-9 | 1 | no | no |
| Avalanche Track | spruce log | 5-9 | 1 | no | yes |
| Bottomland Hardwood Forest | oak log | 5-9 | 1 per 2 | yes | yes |
| Alder Carr | birch log | 5-9 | 1 per 2 | yes | yes |
| Silver Birch Forest | birch log | 5-9 | 1 per 2 | yes | yes |
| Giant Sequoia Grove | mangrove log | 10-16 | 1 per 3 | no | yes |
| Grassy Gum Woodland | stripped birch log | 5-9 | 1 per 3 | no | yes |

The "driftwood" logs on the Sandy Beach are short (3-5) stripped oak logs. The fallen logs of the Burned Taiga are charred (dark oak).

## Ground plants

Ground plants are placed in patches: each patch tries a number of placements scattered around one spot, so they
grow in drifts. The number after each biome is the **patches per chunk** (1/4 = one patch every 4 chunks; "2 or 6"
= switches between the two across the landscape). Plants must stand on a solid block, so carpets and snow never
settle on top of other plants. Closed forests carry ferns, moss and leaf litter rather than grass.

| Plant | Blocks | Biomes (patches per chunk) |
|---|---|---|
| Short grass | short grass | Cold Steppe (3), Temperate Shortgrass Prairie (10), Alpine Steppe (3), Shrub-Steppe (1), Tallgrass Prairie (6), Wet Meadow (8), Heathland / Moorland (4), Flooded Grassland (Pampas) (6), High Arctic Tundra (1), Alpine Tundra (4), Flooded Savanna (Pantanal) (6), Mangrove Forest (1), Peat Bog (2), Freshwater Marsh (4), Fen (6), Basalt / Ash Plains (1), Lava Tubes (1/2), Sea Cliffs (6), Mixed-Grass Prairie (8), Salt Marsh (8), Oak Savanna (6), Aspen Parkland (8), Saline Steppe (2), Sandhills Prairie (4), Kobresia Sedge Meadow (12), Bofedal (High Andean Wetland) (8), Flint Hills (Rocky Tallgrass) (6), Tussock Sedge Meadow (4), Juniper Sand Heath (3), Palm Grassland (Palmares) (6), Wet Sedge Tundra (4), Murundu Mound Savanna (6), Nipa Palm Swamp (2), Mossy Lava Field (1/2), White Chalk Cliffs (8), Prairie Potholes (8), Oak Barrens (3) |
| Tall grass | tall grass | Tallgrass Prairie (14), Wet Meadow (8), Flooded Grassland (Pampas) (12), Typical (Open) Savanna (4), Flooded Savanna (Pantanal) (10), Freshwater Marsh (10), Fen (8), Mixed-Grass Prairie (6), Salt Marsh (6), Oak Savanna (10), Aspen Parkland (4), Eucalypt Forest (3), Sandhills Prairie (6), Longleaf Pine Flatwoods (6), Flint Hills (Rocky Tallgrass) (10), Tussock Sedge Meadow (12), Palm Grassland (Palmares) (10), Avalanche Track (4), Wet Sedge Tundra (4), Murundu Mound Savanna (10), String Bog (Aapa Mire) (4), Reed Bed (12), Alder Carr (4), Prairie Potholes (6), Tidal Mudflats (1), Oak Barrens (4), Quaking Aspen Grove (4), Grassy Gum Woodland (6) |
| Grass mix | short grass and tall grass, 4:1 | Coastal Sage Scrub (1), Maritime Chaparral (2), Montane Chaparral (2), Perhumid (Classic) Rainforest (1), Tropical Dry (Monsoon) Forest (3), Temperate Deciduous Forest (1), Boreal Forest (True Taiga) (1), Subalpine Meadow (8), Low Arctic Tundra (Shrub Tundra) (4), Forest-Tundra (Ecotone) (2), Wooded Savanna (4), Montane Savanna (8), Geothermal Fields (2), Riparian Forest (3), Karst (Stone Forests) (4), Sandy Beach (1), Subalpine Forest (1.5), Hemiboreal Mixed Forest (2), Montane Conifer Forest (4), Mediterranean Woodland (Maquis) (2), Lichen Woodland (Open Taiga) (1), Eucalypt Forest (3), Blue Oak Woodland (2), Closed-Cone Pine Forest (1), Renosterveld (4), Mossy Maple Flats (6), Mountain Hemlock Parkland (4), Lomas (Fog Oasis) (6), Bamboo Forest (1), Burned Taiga (Fire Regrowth) (6), Tussock Tundra (3), Mopane Woodland (2), Desert Palm Oasis (3), Limestone Pavement (2), Coastal Dune Field (2), Larch-Stone Pine Forest (3), Silver Birch Forest (4), Giant Sequoia Grove (2), Dehesa (Oak Pasture) (8), Gambel Oak Scrub (4), Quaking Aspen Grove (4), Grassy Gum Woodland (3) |
| Dry grass | short dry grass and tall dry grass, 3:2 | Desert Chaparral (1.5), Coastal Sage Scrub (3), Interior (Chamise) Chaparral (1), Fynbos (2), Mallee (6), Cold Steppe (7), Subtropical (Warm) Steppe (6), Shrub-Steppe (4), Subtropical (Hot) Desert (1/2), Cold Desert (1.2), Tropical Dry (Monsoon) Forest (2), Thorn Savanna (Veld) (6), Montane Savanna (3), Geothermal Fields (1), Alluvial Fan (1), Badlands (1), Slot Canyons (1/2), Inselbergs (Monadnocks) (1), Mediterranean Woodland (Maquis) (3), Pinyon-Juniper Woodland (2), Joshua Tree Woodland (2), Maritime Succulent Scrub (2), Blue Oak Woodland (8), Renosterveld (2), Sandhills Prairie (3), Succulent Karoo (1.5), Basalt Scabland (3), Hamada (Stony Desert) (1/7), Takyr (Clay Pan Desert) (1/2), Longleaf Pine Flatwoods (2), Mopane Woodland (3), Spiny Thicket (1), Cactus Bajada (1/2), Slickrock Domes (1/2), Gypsum Dune Field (1/5), Balancing Rock Hills (1.5), Dehesa (Oak Pasture) (3), Oak Barrens (2), Grassy Gum Woodland (3) |
| Short dry grass | short dry grass | Temperate Shortgrass Prairie (4), Alpine Steppe (5), Typical (Open) Savanna (3), Mixed-Grass Prairie (2), Bristlecone Pine Woodland (1.5), Saline Steppe (4), Baobab Savanna (3) |
| Tall dry grass | tall dry grass (restios, marram, savanna grass) | Fynbos (3), High-Altitude (Puna) Desert (4), Typical (Open) Savanna (10), Wooded Savanna (6), Sandy Beach (2), Kwongan Sandplain Heath (3), Baobab Savanna (8), Afroalpine Moorland (5), Coastal Dune Field (6) |
| Ferns | fern | Perhumid (Classic) Rainforest (12), Seasonal (Redwood) Rainforest (10), Boreal (Cold) Rainforest (8), Warm-Temperate (Valdivian/Kiwi) Rainforest (10), Montane (Cloud) Rainforest (12), Tropical Moist Forest (True Jungle) (6), Temperate Deciduous Forest (3), Boreal Forest (True Taiga) (2), Subtropical Evergreen (Humid) Forest (4), Heathland / Moorland (0 or 6), Deepwater Swamp (2), Basalt / Ash Plains (1/2), Lava Tubes (1), Riparian Forest (3), Karst (Stone Forests) (3), Hemiboreal Mixed Forest (3), Eucalypt Forest (3), Closed-Cone Pine Forest (1), Mossy Maple Flats (6), Old-Growth Redwood Grove (8), Kauri Forest (8), Elfin Cloud Forest (6), Kerangas (Heath Forest) (2), Bamboo Forest (2), Old-Growth Beech Forest (1), Bottomland Hardwood Forest (3), Alder Carr (6), Mossy Lava Field (1/2), Kipuka Forest (6), Limestone Pavement (4), Silver Birch Forest (2), Giant Sequoia Grove (1.5), Oak Barrens (1), Quaking Aspen Grove (1) |
| Large ferns | large fern | Perhumid (Classic) Rainforest (4), Boreal (Cold) Rainforest (2.7), Warm-Temperate (Valdivian/Kiwi) Rainforest (3.3), Montane (Cloud) Rainforest (4), Tropical Moist Forest (True Jungle) (3), Heathland / Moorland (1.5), Mossy Maple Flats (2), Kauri Forest (2.7), Avalanche Track (3) |
| Bushes | bush (saltbush, sea kale) | Coastal Sage Scrub (3), Mallee (2), Cold Steppe (1.5), High-Altitude (Puna) Desert (1.2), Shingle Beach (1/3), Salt Marsh (1), Maritime Succulent Scrub (3), Saline Steppe (4), Sandhills Prairie (1), Succulent Karoo (4), Slickrock Domes (1/2), Gypsum Dune Field (1/3), Coastal Dune Field (1/3), Black Sand Beach (1/5), Tidal Mudflats (1/3) |
| Dead bushes | dead bush | Desert Chaparral (1), Interior (Chamise) Chaparral (1/2), Subtropical (Warm) Steppe (1/2), Subtropical (Hot) Desert (1), Cold Desert (1/2), Coastal Desert (1/3), Thorn Savanna (Veld) (1/2), Badlands (1.2), Joshua Tree Woodland (1/2), Succulent Karoo (1/2), Hamada (Stony Desert) (1/3), Takyr (Clay Pan Desert) (1/2), Spiny Thicket (1/2), Painted Hills (1/10) |
| Firefly bushes | firefly bush | Riparian Forest (1/3) |
| Heather | flowering azalea and azalea, 3:1 (heather, ericas) | Fynbos (4), Subtropical Evergreen (Humid) Forest (1), Heathland / Moorland (4 or 10), Peat Bog (4), Kwongan Sandplain Heath (2), Mountain Hemlock Parkland (4), Juniper Sand Heath (10), Afroalpine Moorland (3), String Bog (Aapa Mire) (3) |
| Ripe berry bushes | sweet berry bush, fully grown | Perhumid (Classic) Rainforest (1/2) |
| Young berry bushes | sweet berry bush, ages 1 and 2 (2:1) | Boreal (Cold) Rainforest (1.2), Boreal Forest (True Taiga) (1.5), Low Arctic Tundra (Shrub Tundra) (1), Forest-Tundra (Ecotone) (1), Peat Bog (1), Subalpine Forest (2), Hemiboreal Mixed Forest (1), Aspen Parkland (1/2), Lichen Woodland (Open Taiga) (1.2), Mountain Hemlock Parkland (2), Burned Taiga (Fire Regrowth) (2), Tussock Tundra (1.5), Palsa Mire (1.5), String Bog (Aapa Mire) (1), Larch-Stone Pine Forest (2), Silver Birch Forest (1.5), Oak Barrens (1.5), Black Spruce Muskeg (1.5) |
| Leaf litter | leaf litter, 1-3 segments, any facing | Seasonal (Redwood) Rainforest (3), Tropical Moist Forest (True Jungle) (2), Tropical Dry (Monsoon) Forest (6), Temperate Deciduous Forest (10), Subtropical Evergreen (Humid) Forest (2), Wooded Savanna (1), Montane Conifer Forest (1), Oak Savanna (1), Eucalypt Forest (4), Closed-Cone Pine Forest (4), Old-Growth Redwood Grove (4), Kauri Forest (3), Kerangas (Heath Forest) (3), Bamboo Forest (6), Old-Growth Beech Forest (16), Longleaf Pine Flatwoods (3), Mopane Woodland (2), Bottomland Hardwood Forest (6), Giant Sequoia Grove (4), Quaking Aspen Grove (3) |
| Pink petals | pink petals (redwood sorrel) | Old-Growth Redwood Grove (6) |
| Moss carpet | moss carpet | Perhumid (Classic) Rainforest (4), Boreal (Cold) Rainforest (6), Warm-Temperate (Valdivian/Kiwi) Rainforest (5), Montane (Cloud) Rainforest (8), Polar Desert (1/2), Boreal Forest (True Taiga) (2), High Arctic Tundra (1.5), Low Arctic Tundra (Shrub Tundra) (2), Forest-Tundra (Ecotone) (2), Peat Bog (3), Fen (1.5), Nunataks (1/5), Basalt / Ash Plains (0 or 4), Lava Tubes (0 or 3), Karst (Stone Forests) (1.5), Alpine Scree (1/3), Subalpine Forest (2), Hemiboreal Mixed Forest (2), Lichen Woodland (Open Taiga) (1), Mossy Maple Flats (4), Kauri Forest (3), Elfin Cloud Forest (10), Lomas (Fog Oasis) (1), Polygonal Patterned Ground (1/2), Kerangas (Heath Forest) (2), Wet Sedge Tundra (3), Tussock Tundra (3), String Bog (Aapa Mire) (3), Alder Carr (3), Mossy Lava Field (10), Kipuka Forest (3), Limestone Pavement (2), Rock Glacier (1/10), Black Spruce Muskeg (4) |
| Lichen | pale moss carpet (reindeer lichen) | Maritime Chaparral (1), Boreal (Cold) Rainforest (1), Coastal Desert (0 or 3), Boreal Forest (True Taiga) (0 or 3), Forest-Tundra (Ecotone) (3), Lichen Woodland (Open Taiga) (5), Closed-Cone Pine Forest (1), Lomas (Fog Oasis) (1.5), Kerangas (Heath Forest) (1), Juniper Sand Heath (1.5), Alpine Fellfield (1/2), Palsa Mire (2), Mossy Lava Field (1) |
| Mushrooms | brown and red mushrooms, 3:1 | Perhumid (Classic) Rainforest (1), Seasonal (Redwood) Rainforest (1), Boreal (Cold) Rainforest (1), Warm-Temperate (Valdivian/Kiwi) Rainforest (1), Montane (Cloud) Rainforest (1), Temperate Deciduous Forest (1/2), Boreal Forest (True Taiga) (1), Deepwater Swamp (1/2), Hemiboreal Mixed Forest (1), Mossy Maple Flats (1), Old-Growth Redwood Grove (1), Kauri Forest (1), Old-Growth Beech Forest (1.5), Bottomland Hardwood Forest (1/2) |
| Red mushrooms | red mushroom (fly agaric) | Silver Birch Forest (1) |
| Sunflowers | sunflower | Temperate Shortgrass Prairie (1/12), Tallgrass Prairie (0 or 2), Mixed-Grass Prairie (0 or 1) |
| Reeds | sugar cane 2-4 blocks tall | Wet Meadow (1), Flooded Grassland (Pampas) (2), Flooded Savanna (Pantanal) (1), Freshwater Marsh (8), Fen (1), Riparian Forest (3), Nipa Palm Swamp (2), Reed Bed (20), Desert Palm Oasis (3), Prairie Potholes (4) |
| Cactus | cactus 1-3 blocks, a cactus flower on top 1 time in 4 | Subtropical (Hot) Desert (0 or 2), Cactus Bajada (1/2) |
| Saguaro | cactus 3-6 blocks, a cactus flower on top 1 time in 3 | Desert Chaparral (1/7), Subtropical (Hot) Desert (0 or 1), Maritime Succulent Scrub (1/3), Spiny Thicket (1.5), Cactus Bajada (2) |
| Cholla / prickly pear | cactus 1-2 blocks | Desert Chaparral (1/2), Coastal Sage Scrub (1/3), Temperate Shortgrass Prairie (1/17), Coastal Desert (1/4), Badlands (1/5), Pinyon-Juniper Woodland (1/7), Joshua Tree Woodland (1/2), Maritime Succulent Scrub (2.5), Succulent Karoo (1.5), Lomas (Fog Oasis) (1/5), Spiny Thicket (1), Cactus Bajada (1.5) |
| Bamboo | vanilla bamboo, with podzol around 20% of stalks | Warm-Temperate (Valdivian/Kiwi) Rainforest (0 or 2), Tropical Moist Forest (True Jungle) (0 or 1), Tropical Dry (Monsoon) Forest (0 or 3), Subtropical Evergreen (Humid) Forest (0 or 3), Karst (Stone Forests) (0 or 2), Elfin Cloud Forest (0 or 2), Bamboo Forest (16), Bottomland Hardwood Forest (0 or 2) |
| Vines | vines on trees and walls | Warm-Temperate (Valdivian/Kiwi) Rainforest (4), Montane (Cloud) Rainforest (6), Tropical Moist Forest (True Jungle) (12), Subtropical Evergreen (Humid) Forest (3), Deepwater Swamp (3), Elfin Cloud Forest (8), Bottomland Hardwood Forest (2) |
| Big dripleaf | big dripleaf | Warm-Temperate (Valdivian/Kiwi) Rainforest (1/2), Montane (Cloud) Rainforest (1), Tropical Moist Forest (True Jungle) (1.5) |
| Small dripleaf | small dripleaf | Montane (Cloud) Rainforest (1.5), Elfin Cloud Forest (3) |
| Lily pads | lily pads on still water | Wet Meadow (1/2), Flooded Grassland (Pampas) (1), Low Arctic Tundra (Shrub Tundra) (1/7), Flooded Savanna (Pantanal) (3), Peat Bog (1/2), Freshwater Marsh (4), Deepwater Swamp (10), Murundu Mound Savanna (1), Reed Bed (2), Prairie Potholes (1/2) |
| Seagrass | seagrass (30% tall) | Mangrove Forest (1), Freshwater Marsh (2), Riparian Forest (1), Nipa Palm Swamp (1), Tropical Seagrass Meadow (6), Tidal Mudflats (1) |
| Tall seagrass | seagrass (80% tall) | Coral Lagoon (4), Tropical Seagrass Meadow (8) |
| Kelp | kelp | Kelp Forest (10) |
| Snow patches | snow, 1 or 2 layers (3:1) | Polar Desert (2), High Arctic Tundra (1.5), Alpine Tundra (1), Mountain Hemlock Parkland (1), Polygonal Patterned Ground (1.5), Wet Sedge Tundra (1/2), Alpine Fellfield (1) |
| Seagrass (vanilla, warm) | vanilla feature | Coral Reef, Tropical Sea, Coral Lagoon, Tropical Seagrass Meadow |
| Seagrass (vanilla) | vanilla feature | Temperate Sea, Kelp Forest |
| Seagrass (vanilla, cold) | vanilla feature | Cold Sea, Polar Sea, Iceberg Alley, Polynya |
| Kelp (vanilla, cold) | vanilla feature | Temperate Sea, Cold Sea, Kelp Forest, Iceberg Alley |
| Sea pickles (vanilla) | vanilla feature | Coral Reef, Tropical Sea, Coral Lagoon, Tropical Seagrass Meadow |
| Coral (vanilla warm ocean vegetation) | vanilla feature | Coral Reef |
| Glow lichen (vanilla, in caves) | glow lichen | every biome |

Rivers add their own plants on top of this (seagrass, lily pads and, in warm water, sea pickles in the slow
shallows; sugar cane, ferns and moss carpet on the damp banks).

Other ground features that read as vegetation:
- **Moss floors** (moss block patches with moss carpet): Perhumid, Boreal, Valdivian and Cloud rainforests, Mossy Maple Flats, Kauri Forest, Elfin Cloud Forest.
- **Cushion plants** (small moss-block cushions): Alpine Steppe, Alpine Tundra, Kobresia Sedge Meadow, Alpine Fellfield, the yareta of the Puna Desert and the cushion bog of the Bofedal.
- **Tussocks** (single raised turf blocks): Tussock Sedge Meadow, Tussock Tundra.

## Flowers by biome

Every biome with flowers has its own mix. Shares are by weight within the mix.

| Biome | Patches per chunk | Flowers |
|---|---|---|
| Desert Chaparral | 1/2 | golden dandelion 50%, dandelion 33%, orange tulip 17% |
| Coastal Sage Scrub | 1 | orange tulip 44%, cornflower 33%, dandelion 11%, pink tulip 11% |
| Interior (Chamise) Chaparral | 1/3 | orange tulip 40%, cornflower 40%, white tulip 20% |
| Maritime Chaparral | 1/2 | cornflower 40%, orange tulip 40%, pink petals 20% |
| Montane Chaparral | 1/2 | cornflower 50%, poppy 25%, dandelion 25% |
| Fynbos | 1.2 | peony 18%, pink tulip 18%, torchflower 18%, allium 18%, wildflowers 18%, poppy 9% |
| Mallee | 1/3 | golden dandelion 40%, wildflowers 40%, pink tulip 20% |
| Seasonal (Redwood) Rainforest | 2 | pink petals 75%, wildflowers 25% |
| Warm-Temperate (Valdivian/Kiwi) Rainforest | 1/2 | poppy 67%, rose bush 33% |
| Montane (Cloud) Rainforest | 1/2 | blue orchid 50%, allium 25%, pink tulip 25% |
| Cold Steppe | 1/3 | red tulip 43%, poppy 29%, orange tulip 14%, golden dandelion 14% |
| Temperate Shortgrass Prairie | 1/2 | golden dandelion 33%, allium 33%, dandelion 17%, cornflower 17% |
| Subtropical (Warm) Steppe | 1/5 | golden dandelion 67%, orange tulip 33% |
| Alpine Steppe | 1/3 | cornflower 50%, oxeye daisy 25%, allium 25% |
| Shrub-Steppe | 1/3 | golden dandelion 50%, allium 25%, orange tulip 25% |
| Tropical Moist Forest (True Jungle) | 1/2 | torchflower 33%, poppy 33%, blue orchid 33% |
| Temperate Deciduous Forest | 1/2 | lily of the valley 43%, azure bluet 29%, white tulip 14%, dandelion 14% |
| Tallgrass Prairie | 1.5 | allium 30%, oxeye daisy 20%, cornflower 20%, golden dandelion 20%, orange tulip 10% |
| Wet Meadow | 2 | blue orchid 33%, dandelion 22%, oxeye daisy 22%, pink tulip 11%, lily of the valley 11% |
| Heathland / Moorland | 1 | wildflowers 75%, golden dandelion 25% |
| Flooded Grassland (Pampas) | 1/2 | blue orchid 33%, oxeye daisy 33%, pink tulip 33% |
| Subalpine Meadow | 3 | cornflower 27%, poppy 13%, azure bluet 13%, allium 13%, dandelion 13%, oxeye daisy 13%, red tulip 7% |
| High Arctic Tundra | 1/4 | dandelion 50%, allium 25%, oxeye daisy 25% |
| Low Arctic Tundra (Shrub Tundra) | 1.2 | azure bluet 75%, oxeye daisy 25% |
| Alpine Tundra | 1 | cornflower 38%, pink petals 25%, dandelion 25%, oxeye daisy 12% |
| Typical (Open) Savanna | 1/7 | orange tulip 50%, golden dandelion 50% |
| Montane Savanna | 1/2 | torchflower 40%, oxeye daisy 40%, pink tulip 20% |
| Peat Bog | 2 | azure bluet 75%, lily of the valley 25% |
| Freshwater Marsh | 1/2 | blue orchid 67%, pink tulip 33% |
| Fen | 1 | blue orchid 40%, pink tulip 40%, oxeye daisy 20% |
| Sea Cliffs | 1.2 | pink petals 75%, oxeye daisy 25% |
| Subalpine Forest | 1/2 | oxeye daisy 50%, cornflower 25%, poppy 25% |
| Hemiboreal Mixed Forest | 1/2 | lily of the valley 80%, azure bluet 20% |
| Montane Conifer Forest | 1/5 | poppy 50%, cornflower 50% |
| Mediterranean Woodland (Maquis) | 1/2 | poppy 50%, cornflower 25%, allium 12%, golden dandelion 12% |
| Mixed-Grass Prairie | 1 | allium 33%, golden dandelion 33%, oxeye daisy 17%, cornflower 17% |
| Salt Marsh | 1/2 | allium 67%, azure bluet 33% |
| Oak Savanna | 1.2 | allium 25%, oxeye daisy 25%, cornflower 25%, golden dandelion 12%, orange tulip 12% |
| Aspen Parkland | 1 | cornflower 33%, oxeye daisy 33%, allium 17%, golden dandelion 17% |
| Joshua Tree Woodland | 1/2 | golden dandelion 60%, orange tulip 20%, allium 20% |
| Maritime Succulent Scrub | 1/2 | orange tulip 40%, golden dandelion 40%, pink tulip 20% |
| Blue Oak Woodland | 1 | orange tulip 50%, cornflower 33%, poppy 17% |
| Renosterveld | 2 | orange tulip 30%, red tulip 20%, allium 20%, pink tulip 20%, white tulip 10% |
| Kwongan Sandplain Heath | 1.5 | torchflower 25%, pink tulip 25%, golden dandelion 25%, wildflowers 25% |
| Mountain Hemlock Parkland | 1.5 | cornflower 50%, poppy 33%, azure bluet 17% |
| Elfin Cloud Forest | 1 | blue orchid 50%, pink tulip 25%, allium 25% |
| Saline Steppe | 1/5 | pink tulip 50%, allium 50% |
| Sandhills Prairie | 1/2 | golden dandelion 50%, allium 25%, cornflower 25% |
| Succulent Karoo | 0 or 5 | orange tulip 33%, golden dandelion 33%, wildflowers 22%, allium 11% |
| Kobresia Sedge Meadow | 1 | cornflower 60%, allium 20%, dandelion 20% |
| Basalt Scabland | 1 | golden dandelion 50%, allium 25%, white tulip 25% |
| Lomas (Fog Oasis) | 2 | golden dandelion 43%, cornflower 29%, orange tulip 14%, white tulip 14% |
| Bofedal (High Andean Wetland) | 1/2 | azure bluet 50%, cornflower 25%, dandelion 25% |
| Kerangas (Heath Forest) | 1 | pitcher plant 100% |
| Old-Growth Beech Forest | 1/2 | lily of the valley 75%, white tulip 25% |
| Burned Taiga (Fire Regrowth) | 3 | allium 80%, pink tulip 20% |
| Longleaf Pine Flatwoods | 1/2 | pitcher plant 33%, orange tulip 33%, golden dandelion 33% |
| Flint Hills (Rocky Tallgrass) | 1.2 | allium 29%, oxeye daisy 29%, golden dandelion 29%, cornflower 14% |
| Tussock Sedge Meadow | 1 | golden dandelion 40%, blue orchid 40%, oxeye daisy 20% |
| Palm Grassland (Palmares) | 1/2 | oxeye daisy 33%, pink tulip 33%, golden dandelion 33% |
| Avalanche Track | 1.5 | cornflower 40%, allium 40%, poppy 20% |
| Wet Sedge Tundra | 1.5 | azure bluet 100% |
| Tussock Tundra | 3 | azure bluet 80%, oxeye daisy 20% |
| Alpine Fellfield | 1/2 | pink petals 67%, dandelion 33% |
| Palsa Mire | 2 | azure bluet 100% |
| Baobab Savanna | 1/7 | orange tulip 50%, golden dandelion 50% |
| Afroalpine Moorland | 1/2 | oxeye daisy 67%, golden dandelion 33% |
| String Bog (Aapa Mire) | 1.5 | azure bluet 75%, lily of the valley 25% |
| Alder Carr | 1/2 | golden dandelion 67%, blue orchid 33% |
| Cactus Bajada | 1/2 | golden dandelion 75%, orange tulip 25% |
| Limestone Pavement | 1 | oxeye daisy 50%, blue orchid 25%, pink tulip 25% |
| White Chalk Cliffs | 1.5 | cornflower 33%, pink petals 33%, oxeye daisy 17%, allium 17% |
| Larch-Stone Pine Forest | 1/2 | cornflower 33%, poppy 33%, oxeye daisy 33% |
| Silver Birch Forest | 1 | lily of the valley 50%, azure bluet 33%, white tulip 17% |
| Dehesa (Oak Pasture) | 2 | poppy 33%, oxeye daisy 33%, cornflower 22%, golden dandelion 11% |
| Gambel Oak Scrub | 1/2 | orange tulip 33%, cornflower 33%, poppy 33% |
| Prairie Potholes | 1 | allium 40%, golden dandelion 40%, oxeye daisy 20% |
| Oak Barrens | 1.2 | cornflower 60%, allium 20%, orange tulip 20% |
| Quaking Aspen Grove | 1.2 | cornflower 33%, allium 33%, poppy 17%, oxeye daisy 17% |
| Black Spruce Muskeg | 1 | azure bluet 100% |
| Black Spruce Muskeg | 1/5 | pitcher plant 100% |
| Grassy Gum Woodland | 1 | golden dandelion 50%, oxeye daisy 25%, allium 25% |

## Tree density per biome

Every tree and shrub placement of every biome, in attempts per chunk (see [Attempts, not trunks](#attempts-not-trunks)).
Groups marked *new worlds only* are the palms and cypresses of decor version 1 (worlds created before it do not get them). Biomes not listed with trees have
none (ice, seas, beaches without palms, bare rock and most tundra).

### Mediterranean & Shrublands

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Desert Chaparral | shrubs | 6 | [Chamise](#chamise) 33%, [Saxaul](#saxaul) 33%, [Thorn shrub](#thorn-shrub) 22%, [Scrub oak](#scrub-oak) 11% |
| Coastal Sage Scrub | shrubs | 12 | [Sagebrush](#sagebrush) 56%, [Chamise](#chamise) 22%, [Scrub oak](#scrub-oak) 11%, [Laurel shrub](#laurel-shrub) 11% |
| Interior (Chamise) Chaparral | shrubs | 22 | [Chamise](#chamise) 50%, [Manzanita](#manzanita) 19%, [Scrub oak](#scrub-oak) 19%, [Ceanothus](#ceanothus) 12% |
|  | oaks | 1 per 5 chunks | [Live oak](#live-oak) 50%, [Holm oak](#holm-oak) 50% |
| Maritime Chaparral | shrubs | 14 | [Manzanita](#manzanita) 42%, [Ceanothus](#ceanothus) 25%, [Laurel shrub](#laurel-shrub) 17%, [Sagebrush](#sagebrush) 17% |
|  | cypress | 1 | [Monterey cypress](#monterey-cypress) 60%, [Twisted pine](#twisted-pine) 40% |
|  | cypresses (new worlds only) | 1 per 3 chunks | [Mediterranean cypress](#palms-and-cypresses) |
| Montane Chaparral | shrubs | 11 | [Manzanita](#manzanita) 36%, [Scrub oak](#scrub-oak) 36%, [Ceanothus](#ceanothus) 18%, [Chamise](#chamise) 9% |
|  | conifers | 1.2 | [Ponderosa pine](#ponderosa-pine) 50%, [Utah juniper](#utah-juniper) 33%, [Limber pine](#limber-pine) 17% |
| Fynbos | proteas | 14 | [Protea](#protea) 71%, [Rhododendron](#rhododendron) 14%, [Laurel shrub](#laurel-shrub) 14% |
| Mallee | mallee (clumps of 2-5 stems) | 3 | [Mallee eucalypt](#mallee-eucalypt) |
|  | eucalypts | 1 per 3 chunks | [Eucalypt](#eucalypt) |
|  | shrubs | 1.5 | [Saxaul](#saxaul) 67%, [Thorn shrub](#thorn-shrub) 33% |
| Joshua Tree Woodland *(variant of Desert Chaparral)* | joshua trees | 2.2 | [Joshua tree](#joshua-tree) |
|  | blackbrush | 3 | [Chamise](#chamise) 40%, [Saxaul](#saxaul) 40%, [Sagebrush](#sagebrush) 20% |
| Maritime Succulent Scrub *(variant of Coastal Sage Scrub)* | sage | 4 | [Sagebrush](#sagebrush) 75%, [Thorn shrub](#thorn-shrub) 25% |
| Blue Oak Woodland *(variant of Interior (Chamise) Chaparral)* | oaks | 2.5 | [Oak](#oak) 67%, [Live oak](#live-oak) 17%, [Big oak](#big-oak) 17% |
|  | shrubs | 1 | [Scrub oak](#scrub-oak) 50%, [Manzanita](#manzanita) 25%, [Ceanothus](#ceanothus) 25% |
| Closed-Cone Pine Forest *(variant of Maritime Chaparral)* | pines | 9 | [Pine](#pine) 43%, [Twisted pine](#twisted-pine) 29%, [Monterey cypress](#monterey-cypress) 29% |
|  | understory | 3 | [Manzanita](#manzanita) 67%, [Laurel shrub](#laurel-shrub) 33% |
|  | cypresses (new worlds only) | 1 per 3 chunks | [Mediterranean cypress](#palms-and-cypresses) |
| Bristlecone Pine Woodland *(variant of Montane Chaparral)* | bristlecones | 1.6 | [Bristlecone pine](#bristlecone-pine) 75%, [Limber pine](#limber-pine) 25% |
|  | deadwood | 1 per 3 chunks | [Dead snag](#dead-trees) |
|  | sage | 1 per 2 chunks | [Sagebrush](#sagebrush) |
| Renosterveld *(variant of Fynbos)* | renosterbos | 6 | [Sagebrush](#sagebrush) 75%, [Protea](#protea) 25% |
| Kwongan Sandplain Heath *(variant of Mallee)* | banksias | 12 | [Protea](#protea) 71%, [Ceanothus](#ceanothus) 14%, [Rhododendron](#rhododendron) 14% |
|  | mallee (clumps of 2-4 stems) | 1 per 2 chunks | [Mallee eucalypt](#mallee-eucalypt) |

### Temperate Rainforests

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Perhumid (Classic) Rainforest | canopy | 36 | [Hemlock](#hemlock) 35%, [Sitka spruce](#sitka-spruce) 18%, [Western red cedar](#western-red-cedar) 18%, [Douglas fir](#douglas-fir) 12%, [Mossy big-leaf maple](#mossy-big-leaf-maple) 12%, [Alder](#alder) 6% |
|  | understory | 3 | [Laurel shrub](#laurel-shrub) 50%, [Hazel](#hazel) 25%, [Rhododendron](#rhododendron) 25% |
| Seasonal (Redwood) Rainforest | redwoods | 28 | [Coast redwood](#coast-redwood) 31%, [Young redwood](#young-redwood) 31%, [Douglas fir](#douglas-fir) 15%, [Tanoak](#tanoak) 15%, [Laurel](#laurel) 8% |
|  | understory | 2 | [Rhododendron](#rhododendron) 50%, [Laurel shrub](#laurel-shrub) 50% |
| Boreal (Cold) Rainforest | canopy | 32 | [Hemlock](#hemlock) 42%, [Tall spruce](#tall-spruce) 33%, [Sitka spruce](#sitka-spruce) 8%, [Western red cedar](#western-red-cedar) 8%, [Birch](#birch) 8% |
| Warm-Temperate (Valdivian/Kiwi) Rainforest | canopy | 28 | [Southern beech](#southern-beech) 45%, [Laurel](#laurel) 27%, [Podocarp](#podocarp) 18%, [Big laurel](#big-laurel) 9% |
|  | tree ferns (understory) | 6 | [Tree fern](#tree-fern) |
| Montane (Cloud) Rainforest | canopy | 44 | [Cloud-forest tree](#cloud-forest-tree) 60%, [Tall cloud-forest tree](#tall-cloud-forest-tree) 30%, [Podocarp](#podocarp) 10% |
|  | tree ferns (understory) | 5 | [Tree fern](#tree-fern) |
| Mossy Maple Flats *(variant of Perhumid (Classic) Rainforest)* | maples | 14 | [Mossy big-leaf maple](#mossy-big-leaf-maple) 60%, [Alder](#alder) 20%, [Sitka spruce](#sitka-spruce) 10%, [Hemlock](#hemlock) 10% |
| Old-Growth Redwood Grove *(variant of Seasonal (Redwood) Rainforest)* | giants | 14 | [Giant redwood](#giant-redwood) 50%, [Coast redwood](#coast-redwood) 50% |
| Mountain Hemlock Parkland *(variant of Boreal (Cold) Rainforest)* | hemlock clumps (clumps of 3-6 stems) | 1.5 | [Hemlock](#hemlock) |
|  | firs | 2 | [Subalpine fir](#subalpine-fir) |
| Kauri Forest *(variant of Warm-Temperate (Valdivian/Kiwi) Rainforest)* | kauri | 2.5 | [Kauri](#kauri) |
|  | canopy | 22 | [Laurel](#laurel) 50%, [Podocarp](#podocarp) 33%, [Southern beech](#southern-beech) 17% |
|  | tree ferns (understory) | 5 | [Tree fern](#tree-fern) |
| Elfin Cloud Forest *(variant of Montane (Cloud) Rainforest)* | elfin | 30 | [Elfin tree](#elfin-tree) 83%, [Cloud-forest tree](#cloud-forest-tree) 17% |

### Steppes & Shortgrass Prairies

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Cold Steppe | shrubs | 1 per 3 chunks | [Sagebrush](#sagebrush) 50%, [Juniper shrub](#juniper-shrub) 50% |
| Temperate Shortgrass Prairie | cottonwood | 1 per 50 chunks | [Cottonwood](#cottonwood) |
| Subtropical (Warm) Steppe | shrubs | 1 | [Thorn shrub](#thorn-shrub) 50%, [Saxaul](#saxaul) 33%, [Umbrella acacia](#umbrella-acacia) 17% |
| Alpine Steppe | none | - | no trees or shrubs |
| Shrub-Steppe | sagebrush | 9 | [Sagebrush](#sagebrush) 86%, [Saxaul](#saxaul) 14% |
| Saline Steppe *(variant of Cold Steppe)* | shrubs | 1 per 2 chunks | [Saxaul](#saxaul) |
| Sandhills Prairie *(variant of Temperate Shortgrass Prairie)* | sandsage | 1.5 | [Sagebrush](#sagebrush) |
| Succulent Karoo *(variant of Subtropical (Warm) Steppe)* | thorns | 1 per 3 chunks | [Thorn shrub](#thorn-shrub) |
| Kobresia Sedge Meadow *(variant of Alpine Steppe)* | none | - | no trees or shrubs |
| Basalt Scabland *(variant of Shrub-Steppe)* | low sage | 3 | [Sagebrush](#sagebrush) |

### Deserts

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Subtropical (Hot) Desert | date palms | 1 per 100 chunks | [Date palm](#date-palm) |
|  | riverside date palms (new worlds only) | 3 | [Riverside date palm](#palms-and-cypresses) |
| Cold Desert | saxaul | 1 | [Saxaul](#saxaul) 75%, [Thorn shrub](#thorn-shrub) 25% |
| Coastal Desert | riverside date palms (new worlds only) | 3 | [Riverside date palm](#palms-and-cypresses) |
| Polar Desert | none | - | no trees or shrubs |
| High-Altitude (Puna) Desert | quenoa | 1 per 20 chunks | [Polylepis](#polylepis) |
| Hamada (Stony Desert) *(variant of Subtropical (Hot) Desert)* | wadi trees | 1 per 12 chunks | [Thorn shrub](#thorn-shrub) 67%, [Umbrella acacia](#umbrella-acacia) 33% |
|  | riverside date palms (new worlds only) | 3 | [Riverside date palm](#palms-and-cypresses) |
| Takyr (Clay Pan Desert) *(variant of Cold Desert)* | saxaul | 1 per 3 chunks | [Saxaul](#saxaul) |
| Lomas (Fog Oasis) *(variant of Coastal Desert)* | shrubs | 1 | [Laurel shrub](#laurel-shrub) 50%, [Thorn shrub](#thorn-shrub) 50% |
|  | tara | 1 per 3 chunks | [Wide acacia](#wide-acacia) 50%, [Oak](#oak) 50% |
|  | riverside date palms (new worlds only) | 3 | [Riverside date palm](#palms-and-cypresses) |
| Polygonal Patterned Ground *(variant of Polar Desert)* | none | - | no trees or shrubs |
| Bofedal (High Andean Wetland) *(variant of High-Altitude (Puna) Desert)* | none | - | no trees or shrubs |

### Forests

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Tropical Moist Forest (True Jungle) | emergents | 1.2 | [Kapok](#kapok) |
|  | canopy | 48 | [Rainforest tree](#rainforest-tree) 50%, [Big laurel](#big-laurel) 20%, [Fig](#fig) 20%, [Coconut palm](#coconut-palm) 10% |
|  | understory | 10 | [Jungle shrub](#jungle-shrub) 56%, [Rainforest understory tree](#rainforest-understory-tree) 33%, [Tree fern](#tree-fern) 11% |
| Tropical Dry (Monsoon) Forest | canopy | 14 | [Teak](#teak) 40%, [Sal](#sal) 40%, [Rainforest tree](#rainforest-tree) 10%, [Miombo](#miombo) 10% |
|  | understory | 3 | [Jungle shrub](#jungle-shrub) 67%, [Laurel shrub](#laurel-shrub) 33% |
| Temperate Deciduous Forest | canopy | 26 | [Beech](#beech) 22%, [Big oak](#big-oak) 17%, [Oak](#oak) 17%, [Maple](#maple) 17%, [Linden](#linden) 11%, [Hornbeam](#hornbeam) 11%, [Birch](#birch) 6% |
|  | understory | 3 | [Hazel](#hazel) 75%, [Laurel shrub](#laurel-shrub) 25% |
| Boreal Forest (True Taiga) | canopy | 16 or 40 (patchy) | [Spruce](#spruce) 40%, [Black spruce](#black-spruce) 27%, [Pine](#pine) 13%, [Birch](#birch) 7%, [Aspen](#aspen) 7%, [Larch](#larch) 7% |
| Subtropical Evergreen (Humid) Forest | canopy | 24 | [Laurel](#laurel) 45%, [Big laurel](#big-laurel) 18%, [Live oak](#live-oak) 18%, [Pine](#pine) 9%, [Fig](#fig) 9% |
|  | understory | 4 | [Laurel shrub](#laurel-shrub) 50%, [Rhododendron](#rhododendron) 33%, [Tree fern](#tree-fern) 17% |
| Kerangas (Heath Forest) *(variant of Tropical Moist Forest (True Jungle))* | pole forest | 24 | [Rainforest understory tree](#rainforest-understory-tree) 44%, [Laurel](#laurel) 22%, [Podocarp](#podocarp) 22%, [Kauri](#kauri) 11% |
|  | understory | 2 | [Jungle shrub](#jungle-shrub) |
| Bamboo Forest *(variant of Tropical Dry (Monsoon) Forest)* | emergents | 2 | [Teak](#teak) 50%, [Sal](#sal) 50% |
| Old-Growth Beech Forest *(variant of Temperate Deciduous Forest)* | canopy | 26 | [Tall beech](#tall-beech) 55%, [Beech](#beech) 27%, [Maple](#maple) 9%, [Big oak](#big-oak) 9% |
|  | saplings (understory) | 1 per 2 chunks | [Hazel](#hazel) |
|  | snags | 1 per 3 chunks | [Dead snag](#dead-trees) |
| Burned Taiga (Fire Regrowth) *(variant of Boreal Forest (True Taiga))* | snags | 4 | [Charred snag](#dead-trees) |
|  | regrowth | 4 | [Aspen](#aspen) 33%, [Birch](#birch) 33%, [Pine](#pine) 22%, [Black spruce](#black-spruce) 11% |
| Longleaf Pine Flatwoods *(variant of Subtropical Evergreen (Humid) Forest)* | longleaf | 7 | [Longleaf pine](#longleaf-pine) 86%, [Pine](#pine) 14% |
|  | palmetto (understory) | 4 | [Saw palmetto](#saw-palmetto) 75%, [Scrub oak](#scrub-oak) 25% |

### Plains & Tallgrass

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Tallgrass Prairie | bur oak | 1 per 17 chunks | [Big oak](#big-oak) 50%, [Oak](#oak) 50% |
| Wet Meadow | willows | 1 per 2 chunks | [Willow shrub](#willow-shrub) 75%, [Willow](#willow) 25% |
| Heathland / Moorland | trees | 1 per 2 chunks | [Birch](#birch) 33%, [Twisted pine](#twisted-pine) 33%, [Juniper shrub](#juniper-shrub) 33% |
| Flooded Grassland (Pampas) | palms | 1 per 20 chunks | [Fan palm](#fan-palm) |
| Subalpine Meadow | fir islands (clumps of 3-6 stems) | 1 per 7 chunks | [Subalpine fir](#subalpine-fir) |
| Flint Hills (Rocky Tallgrass) *(variant of Tallgrass Prairie)* | draws | 1 per 7 chunks | [Oak](#oak) 50%, [Hazel](#hazel) 50% |
| Tussock Sedge Meadow *(variant of Wet Meadow)* | willows | 1 per 2 chunks | [Willow shrub](#willow-shrub) |
| Juniper Sand Heath *(variant of Heathland / Moorland)* | junipers | 4 | [Columnar juniper](#columnar-juniper) 57%, [Juniper shrub](#juniper-shrub) 29%, [Utah juniper](#utah-juniper) 14% |
|  | birch | 1 per 2 chunks | [Birch](#birch) 50%, [Pine](#pine) 50% |
| Palm Grassland (Palmares) *(variant of Flooded Grassland (Pampas))* | yatay palms | 3 | [Fan palm](#fan-palm) |
| Avalanche Track *(variant of Subalpine Meadow)* | slide alder | 6 | [Willow shrub](#willow-shrub) 50%, [Hazel](#hazel) 33%, [Dwarf birch](#dwarf-birch) 17% |

### Tundras

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| High Arctic Tundra | polar willow | 1 per 10 chunks | [Willow shrub](#willow-shrub) |
| Low Arctic Tundra (Shrub Tundra) | shrubs | 6 or 22 (patchy) | [Dwarf birch](#dwarf-birch) 57%, [Willow shrub](#willow-shrub) 43% |
| Alpine Tundra | krummholz | 1 per 3 chunks | [Krummholz](#krummholz) 67%, [Juniper shrub](#juniper-shrub) 33% |
| Forest-Tundra (Ecotone) | taiga islands | 0 or 10 (patchy) | [Stunted spruce](#stunted-spruce) 40%, [Black spruce](#black-spruce) 30%, [Larch](#larch) 20%, [Birch](#birch) 10% |
|  | shrubs | 3 | [Dwarf birch](#dwarf-birch) 60%, [Willow shrub](#willow-shrub) 40% |
| Wet Sedge Tundra *(variant of High Arctic Tundra)* | none | - | no trees or shrubs |
| Tussock Tundra *(variant of Low Arctic Tundra (Shrub Tundra))* | dwarf shrubs | 1.5 | [Dwarf birch](#dwarf-birch) 67%, [Willow shrub](#willow-shrub) 33% |
| Alpine Fellfield *(variant of Alpine Tundra)* | none | - | no trees or shrubs |
| Palsa Mire *(variant of Forest-Tundra (Ecotone))* | dwarf birch | 2 | [Dwarf birch](#dwarf-birch) |
|  | stunted | 1 per 2 chunks | [Stunted spruce](#stunted-spruce) |

### Savannas

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Typical (Open) Savanna | acacias | 1 | [Umbrella acacia](#umbrella-acacia) 50%, [Wide acacia](#wide-acacia) 33%, [Baobab](#baobab) 17% |
| Wooded Savanna | woodland | 3 | [Miombo](#miombo) 56%, [Umbrella acacia](#umbrella-acacia) 22%, [Wide acacia](#wide-acacia) 11%, [Baobab](#baobab) 11% |
|  | shrubs | 1.5 | [Thorn shrub](#thorn-shrub) 67%, [Jungle shrub](#jungle-shrub) 33% |
| Thorn Savanna (Veld) | thorns | 3 | [Thorn shrub](#thorn-shrub) 62%, [Umbrella acacia](#umbrella-acacia) 25%, [Saxaul](#saxaul) 12% |
| Flooded Savanna (Pantanal) | cordilheiras | 0 or 8 (patchy) | [Fan palm](#fan-palm) 60%, [Fig](#fig) 20%, [Laurel](#laurel) 20% |
| Montane Savanna | trees | 1 per 2 chunks | [Protea](#protea) 50%, [Umbrella acacia](#umbrella-acacia) 33%, [Polylepis](#polylepis) 17% |
| Baobab Savanna *(variant of Typical (Open) Savanna)* | baobabs | 1.6 | [Baobab](#baobab) 57%, [Big baobab](#big-baobab) 29%, [Umbrella acacia](#umbrella-acacia) 14% |
| Mopane Woodland *(variant of Wooded Savanna)* | mopane | 6 | [Mopane](#mopane) 86%, [Baobab](#baobab) 14% |
|  | coppice | 2 | [Thorn shrub](#thorn-shrub) |
| Spiny Thicket *(variant of Thorn Savanna (Veld))* | thicket | 10 | [Thorn shrub](#thorn-shrub) 71%, [Saxaul](#saxaul) 29% |
|  | baobabs | 1 per 4 chunks | [Baobab](#baobab) |
| Murundu Mound Savanna *(variant of Flooded Savanna (Pantanal))* | mound trees | 1.5 | [Fan palm](#fan-palm) 33%, [Umbrella acacia](#umbrella-acacia) 33%, [Miombo](#miombo) 33% |
| Afroalpine Moorland *(variant of Montane Savanna)* | groundsels | 1.2 | [Giant groundsel](#giant-groundsel) |

### Wetlands

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Mangrove Forest | mangroves (in water up to 5 deep) | 25 | [Mangrove (vanilla)](#mangroves) 80%, [Tall mangrove (vanilla)](#mangroves) 20% |
| Peat Bog | stunted | 1 per 2 chunks | [Stunted spruce](#stunted-spruce) 67%, [Twisted pine](#twisted-pine) 33% |
| Freshwater Marsh | willows | 1 per 5 chunks | [Willow shrub](#willow-shrub) 67%, [Willow](#willow) 33% |
| Deepwater Swamp | cypress (in water up to 3 deep) | 18 | [Bald cypress](#bald-cypress) 71%, [Willow](#willow) 14%, [Live oak](#live-oak) 14% |
|  | cabbage palms (added with decor version 1; old fan-palm shape in older worlds) | 1 | [Fan palm](#fan-palm) |
| Fen | carr | 1 | [Willow shrub](#willow-shrub) 60%, [Alder](#alder) 20%, [Birch](#birch) 20% |
| Nipa Palm Swamp *(variant of Mangrove Forest)* | nipa (in water up to 3 deep) | 14 | [Nipa palm](#nipa-palm) 80%, [Mangrove (vanilla)](#mangroves) 20% |
| String Bog (Aapa Mire) *(variant of Peat Bog)* | pines | 1 per 2 chunks | [Twisted pine](#twisted-pine) 50%, [Stunted spruce](#stunted-spruce) 50% |
| Reed Bed *(variant of Freshwater Marsh)* | willows | 1 per 10 chunks | [Willow shrub](#willow-shrub) |
| Bottomland Hardwood Forest *(variant of Deepwater Swamp)* | canopy | 22 | [Big oak](#big-oak) 33%, [Maple](#maple) 22%, [Live oak](#live-oak) 11%, [Cottonwood](#cottonwood) 11%, [Bald cypress](#bald-cypress) 11%, [Willow](#willow) 11% |
|  | understory | 2 | [Laurel shrub](#laurel-shrub) 50%, [Hazel](#hazel) 50% |
|  | cabbage palms (added with decor version 1; old fan-palm shape in older worlds) | 1 | [Fan palm](#fan-palm) |
| Alder Carr *(variant of Fen)* | alders | 16 | [Alder](#alder) 67%, [Birch](#birch) 22%, [Willow](#willow) 11% |
|  | willows | 2 | [Willow shrub](#willow-shrub) |

### Polar & Ice

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Ice Sheet | none | - | no trees or shrubs |
| Ice Shelf | none | - | no trees or shrubs |
| Pack Ice | none | - | no trees or shrubs |
| Nunataks | none | - | no trees or shrubs |
| Blue Ice Area *(variant of Ice Sheet)* | none | - | no trees or shrubs |
| Ice Shelf Melt Ponds *(variant of Ice Shelf)* | none | - | no trees or shrubs |
| Ridged Multiyear Ice *(variant of Pack Ice)* | none | - | no trees or shrubs |
| Dry Valley *(variant of Nunataks)* | none | - | no trees or shrubs |

### Azonal & Geological

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Geothermal Fields | snags | 1 per 7 chunks | [Dead snag](#dead-trees) 67%, [Pine](#pine) 33% |
| Basalt / Ash Plains | none | - | no trees or shrubs |
| Lava Tubes | none | - | no trees or shrubs |
| Riparian Forest | gallery | 14 | [Cottonwood](#cottonwood) 40%, [Willow](#willow) 30%, [Alder](#alder) 20%, [Fig](#fig) 10% |
|  | thickets | 3 | [Willow shrub](#willow-shrub) |
| Alluvial Fan | shrubs | 1.2 | [Saxaul](#saxaul) 40%, [Sagebrush](#sagebrush) 40%, [Thorn shrub](#thorn-shrub) 20% |
| Badlands | junipers | 1 per 20 chunks | [Utah juniper](#utah-juniper) |
| Slot Canyons | junipers | 1 per 7 chunks | [Utah juniper](#utah-juniper) 75%, [Pinyon pine](#pinyon-pine) 25% |
|  | sage | 1 per 2 chunks | [Sagebrush](#sagebrush) |
| Karst (Stone Forests) | trees | 2.5 | [Laurel](#laurel) 43%, [Laurel shrub](#laurel-shrub) 43%, [Oak](#oak) 14% |
| Salt Flats (Playa) | none | - | no trees or shrubs |
| Inselbergs (Monadnocks) | crevice shrubs | 1 per 2 chunks | [Thorn shrub](#thorn-shrub) 50%, [Fig](#fig) 25%, [Laurel shrub](#laurel-shrub) 25% |
| Travertine Terraces *(variant of Geothermal Fields)* | snags | 1 per 10 chunks | [Dead snag](#dead-trees) |
| Mossy Lava Field *(variant of Basalt / Ash Plains)* | none | - | no trees or shrubs |
| Kipuka Forest *(variant of Lava Tubes)* | canopy | 22 | [Tall cloud-forest tree](#tall-cloud-forest-tree) 50%, [Laurel](#laurel) 25%, [Tree fern](#tree-fern) 25% |
|  | tree ferns (understory) | 6 | [Tree fern](#tree-fern) |
| Desert Palm Oasis *(variant of Riparian Forest)* | palms | 8 | [Date palm](#date-palm) 50%, [Fan palm](#fan-palm) 50% |
|  | shrubs | 1 | [Thorn shrub](#thorn-shrub) 50%, [Saxaul](#saxaul) 50% |
| Cactus Bajada *(variant of Alluvial Fan)* | paloverde | 1 | [Thorn shrub](#thorn-shrub) 67%, [Umbrella acacia](#umbrella-acacia) 33% |
|  | creosote | 2 | [Saxaul](#saxaul) |
| Painted Hills *(variant of Badlands)* | none | - | no trees or shrubs |
| Slickrock Domes *(variant of Slot Canyons)* | junipers | 1 per 2 chunks | [Utah juniper](#utah-juniper) 75%, [Pinyon pine](#pinyon-pine) 25% |
| Limestone Pavement *(variant of Karst (Stone Forests))* | hazel | 1 | [Hazel](#hazel) |
| Gypsum Dune Field *(variant of Salt Flats (Playa))* | none | - | no trees or shrubs |
| Balancing Rock Hills *(variant of Inselbergs (Monadnocks))* | crevice trees | 1 per 2 chunks | [Thorn shrub](#thorn-shrub) 50%, [Fig](#fig) 25%, [Baobab](#baobab) 25% |

### Transitional

| Biome | Tree group | Attempts per chunk | Species (share of the group) |
|---|---|---|---|
| Coral Reef | none | - | no trees or shrubs |
| Tropical Sea | none | - | no trees or shrubs |
| Temperate Sea | none | - | no trees or shrubs |
| Cold Sea | none | - | no trees or shrubs |
| Polar Sea | none | - | no trees or shrubs |
| Sandy Beach | beach palms (new worlds only) | 1.5 | [Beach coconut palm](#palms-and-cypresses) |
| Shingle Beach | none | - | no trees or shrubs |
| Sea Cliffs | gorse | 1 per 10 chunks | [Juniper shrub](#juniper-shrub) |
| Alpine Scree | none | - | no trees or shrubs |
| Alpine Glacier | none | - | no trees or shrubs |
| Subalpine Forest | canopy | 26 | [Subalpine fir](#subalpine-fir) 45%, [Engelmann spruce](#engelmann-spruce) 36%, [Limber pine](#limber-pine) 9%, [Spruce](#spruce) 9% |
|  | krummholz (clumps of 2-4 stems) | 1 per 3 chunks | [Krummholz](#krummholz) |
| Hemiboreal Mixed Forest | canopy | 26 | [Spruce](#spruce) 29%, [Pine](#pine) 21%, [Birch](#birch) 21%, [Aspen](#aspen) 7%, [Oak](#oak) 7%, [Linden](#linden) 7%, [Maple](#maple) 7% |
| Montane Conifer Forest | canopy | 11 | [Ponderosa pine](#ponderosa-pine) 56%, [Tall spruce](#tall-spruce) 22%, [Douglas fir](#douglas-fir) 11%, [Pine](#pine) 11% |
|  | shrubs | 1.5 | [Manzanita](#manzanita) 67%, [Ceanothus](#ceanothus) 33% |
| Mediterranean Woodland (Maquis) | woodland | 4 | [Holm oak](#holm-oak) 50%, [Olive](#olive) 20%, [Stone pine](#stone-pine) 20%, [Oak](#oak) 10% |
|  | maquis | 6 | [Laurel shrub](#laurel-shrub) 40%, [Scrub oak](#scrub-oak) 30%, [Chamise](#chamise) 20%, [Sagebrush](#sagebrush) 10% |
|  | cypresses (new worlds only) | 1.5 | [Mediterranean cypress](#palms-and-cypresses) |
| Pinyon-Juniper Woodland | pj | 4.5 | [Utah juniper](#utah-juniper) 56%, [Pinyon pine](#pinyon-pine) 44% |
|  | sage | 2 | [Sagebrush](#sagebrush) |
| Mixed-Grass Prairie | lone trees | 1 per 20 chunks | [Oak](#oak) 40%, [Hazel](#hazel) 40%, [Big oak](#big-oak) 20% |
| Salt Marsh | none | - | no trees or shrubs |
| Oak Savanna | oaks | 1 or 7 (patchy) | [Big oak](#big-oak) 50%, [Oak](#oak) 38%, [Live oak](#live-oak) 12% |
|  | hazel | 1 per 2 chunks | [Hazel](#hazel) |
| Aspen Parkland | aspen groves | 0 or 16 (patchy) | [Aspen](#aspen) 75%, [Birch](#birch) 12%, [Spruce](#spruce) 12% |
|  | willows | 1 | [Willow shrub](#willow-shrub) 67%, [Hazel](#hazel) 33% |
| Lichen Woodland (Open Taiga) | spruce | 9 | [Black spruce](#black-spruce) 55%, [Stunted spruce](#stunted-spruce) 27%, [Larch](#larch) 9%, [Birch](#birch) 9% |
|  | shrubs | 1.5 | [Dwarf birch](#dwarf-birch) 67%, [Willow shrub](#willow-shrub) 33% |
| Eucalypt Forest | gums | 18 | [Eucalypt](#eucalypt) 56%, [Tall eucalypt](#tall-eucalypt) 33%, [Mallee eucalypt](#mallee-eucalypt) 11% |
|  | understory | 5 | [Protea](#protea) 43%, [Tree fern](#tree-fern) 29%, [Laurel shrub](#laurel-shrub) 29% |
| Coral Lagoon *(variant of Coral Reef)* | none | - | no trees or shrubs |
| Tropical Seagrass Meadow *(variant of Tropical Sea)* | none | - | no trees or shrubs |
| Kelp Forest *(variant of Temperate Sea)* | none | - | no trees or shrubs |
| Iceberg Alley *(variant of Cold Sea)* | none | - | no trees or shrubs |
| Polynya *(variant of Polar Sea)* | none | - | no trees or shrubs |
| Coastal Dune Field *(variant of Sandy Beach)* | dune pines | 1 per 10 chunks | [Twisted pine](#twisted-pine) |
|  | beach palms (new worlds only) | 1.5 | [Beach coconut palm](#palms-and-cypresses) |
| Black Sand Beach *(variant of Shingle Beach)* | none | - | no trees or shrubs |
| White Chalk Cliffs *(variant of Sea Cliffs)* | gorse | 1 per 10 chunks | [Juniper shrub](#juniper-shrub) |
| Rock Glacier *(variant of Alpine Scree)* | none | - | no trees or shrubs |
| Debris-Covered Glacier *(variant of Alpine Glacier)* | none | - | no trees or shrubs |
| Larch-Stone Pine Forest *(variant of Subalpine Forest)* | canopy | 20 | [Larch](#larch) 56%, [Swiss stone pine](#swiss-stone-pine) 33%, [Spruce](#spruce) 11% |
|  | alpenrose (understory) | 2.5 | [Rhododendron](#rhododendron) 67%, [Juniper shrub](#juniper-shrub) 33% |
| Silver Birch Forest *(variant of Hemiboreal Mixed Forest)* | canopy | 24 | [Birch](#birch) 45%, [Tall birch](#tall-birch) 36%, [Aspen](#aspen) 9%, [Spruce](#spruce) 9% |
|  | understory | 1.5 | [Hazel](#hazel) 50%, [Willow shrub](#willow-shrub) 50% |
| Giant Sequoia Grove *(variant of Montane Conifer Forest)* | sequoias | 1.2 | [Giant sequoia](#giant-sequoia) |
|  | canopy | 12 | [Ponderosa pine](#ponderosa-pine) 33%, [Tall spruce](#tall-spruce) 33%, [Pine](#pine) 17%, [Douglas fir](#douglas-fir) 17% |
|  | dogwood (understory) | 1.5 | [Rhododendron](#rhododendron) 50%, [Hazel](#hazel) 50% |
| Dehesa (Oak Pasture) *(variant of Mediterranean Woodland (Maquis))* | oaks | 2 | [Holm oak](#holm-oak) 80%, [Live oak](#live-oak) 20% |
|  | cypresses (new worlds only) | 1.5 | [Mediterranean cypress](#palms-and-cypresses) |
| Gambel Oak Scrub *(variant of Pinyon-Juniper Woodland)* | oak thickets | 4 or 18 (patchy) | [Scrub oak](#scrub-oak) 86%, [Oak](#oak) 14% |
|  | serviceberry | 1 | [Hazel](#hazel) |
|  | ponderosa | 1 per 3 chunks | [Ponderosa pine](#ponderosa-pine) |
| Prairie Potholes *(variant of Mixed-Grass Prairie)* | willows | 1 per 7 chunks | [Willow shrub](#willow-shrub) |
| Tidal Mudflats *(variant of Salt Marsh)* | none | - | no trees or shrubs |
| Oak Barrens *(variant of Oak Savanna)* | scrub oaks | 1 or 6 (patchy) | [Scrub oak](#scrub-oak) 50%, [Oak](#oak) 38%, [Pine](#pine) 12% |
| Quaking Aspen Grove *(variant of Aspen Parkland)* | aspens | 24 | [Aspen](#aspen) 90%, [Spruce](#spruce) 10% |
|  | understory | 1.5 | [Willow shrub](#willow-shrub) 50%, [Hazel](#hazel) 50% |
| Black Spruce Muskeg *(variant of Lichen Woodland (Open Taiga))* | spruce | 8 | [Black spruce](#black-spruce) 45%, [Stunted spruce](#stunted-spruce) 36%, [Larch](#larch) 18% |
|  | labrador tea | 1.5 | [Dwarf birch](#dwarf-birch) |
| Grassy Gum Woodland *(variant of Eucalypt Forest)* | gums | 5 | [Eucalypt](#eucalypt) 71%, [Mallee eucalypt](#mallee-eucalypt) 14%, [Tall eucalypt](#tall-eucalypt) 14% |
|  | wattles | 1 | [Protea](#protea) |


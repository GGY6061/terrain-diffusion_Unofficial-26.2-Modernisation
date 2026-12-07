# Rivers and Lakes

Rivers in a Terrain Diffusion world are not painted on with noise. They follow a **drainage network** worked out from
the model's terrain and climate: rain falls, runs downhill, gathers into streams and tributaries, and reaches the sea
in a delta or an estuary. Hollows with no way out fill into lakes, and in dry country they end in salt pans.

This page describes rivers as **new worlds** make them (terrain version 4). Older worlds keep the rivers they were
created with; see [Terrain versions](#rivers-in-older-worlds).

Contents:
- [At a glance](#at-a-glance)
- [Switching rivers off](#switching-rivers-off)
- [The drainage network](#the-drainage-network)
- [Where a river runs](#where-a-river-runs)
- [How big rivers get](#how-big-rivers-get)
- [The shape of the channel](#the-shape-of-the-channel)
- [Confluences](#confluences)
- [River mouths: deltas and estuaries](#river-mouths-deltas-and-estuaries)
- [Lakes and salt pans](#lakes-and-salt-pans)
- [Riverbeds and bed materials](#riverbeds-and-bed-materials)
- [Rocks, driftwood and plants](#rocks-driftwood-and-plants)
- [The river current](#the-river-current)
- [Trees and riverside forest](#trees-and-riverside-forest)
- [Seeing rivers on the map](#seeing-rivers-on-the-map)
- [Rivers in older worlds](#rivers-in-older-worlds)
- [Known limitations](#known-limitations)

Related pages: [[Terrain and Scales]] · [[Geology]] · [[Ground Decorations]] · [[Biome Selection]]

---

## At a glance

- Streams start well up their valleys and run down side valleys into tributaries, which feed main rivers that
  **widen at every confluence**. The largest are hundreds of metres to kilometres across.
- A river carries the water of its **whole basin, up to 4000 km upstream**.
- Rivers **meander** on flat valley floors, **braid** where they are steep for their size, and have **pools, riffles,
  point bars and gravel bars**.
- Where a ridge bars a river's only way on, it **cuts a gorge through it** (a water gap).
- Rivers reach the sea in a **delta** or an **estuary**; nearly every river reaches the sea, directly or through
  another river.
- Closed hollows fill **to their rim** as lakes; closed basins in truly arid country end in **salt pans**.
- Beds are **dressed by current and depth**: cobbles in fast water, gravel, then sand, mud and clay in the slow
  shallows, with damp banks, boulders, driftwood and water plants that follow the climate.
- Flowing water has a **current** that carries swimmers, boats, items and mobs downstream. Lakes are still.

## Switching rivers off

**Rivers & lakes** is an on/off switch in **Terrain Settings** on the world creation screen (see
[[Terrain and Scales]]). It is on by default and cannot be changed after the world is created.

Off means: no river or lake is carved, no river water is placed, there is no current, and the biome classifier puts no
riverside forest strips along them. Only the sea remains. Closed dry basins still get their salt flats, which follow the
climate, not the rivers.

## The drainage network

The network is solved on a coarse grid of **drainage cells 7.68 km across** (256 model pixels; 256 x scale blocks).

1. **Valley floors.** Each cell's valley floor is taken as the low end (5th percentile) of the model's elevation in
   it. Cells whose mean elevation is below sea level are the sea.
2. **Filling hollows.** A priority flood from the sea fills every closed hollow to the level where it spills, and
   gives every land cell one cell it drains into, so all water finds a way down. Water moves only to the four
   neighbours sharing an edge (never diagonally across a corner, which might be a ridge).
3. **Choosing the way.** On open slopes water takes the steepest way down. Across a filled hollow it takes the
   cheapest way to the outlet along the lowest valley floors, as real rivers thread a basin along its valleys. A little
   fixed roughness, scaled by local relief, is added to the surface so streams converge into trunk valleys instead of
   running down parallel lines.
4. **Runoff.** Each cell adds water from its own climate: precipitation minus evaporation from plants and soil
   (the Budyko curve in Fu's form), with potential evaporation from temperature
   (`max(60, 350 + 45 x T)` mm per year, T in °C).
5. **Losses.** Rivers crossing truly dry country lose a little water to their bed in each cell (at most 7% per cell,
   so a river can still cross a desert and reach the sea, like the Nile or the Colorado). Lakes lose water to open
   evaporation; a basin whose evaporation beats its inflow never spills and becomes **endorheic** (closed). Only basins
   in truly arid country (potential evaporation more than three times precipitation) close up this way.
6. **Discharge.** Water is added up downstream. In new worlds a cell's discharge counts its whole basin up to 4000 km
   upstream, however many regions the basin spans.
7. **Which streams are drawn.** A stream is drawn as a river from a discharge of **2.5 m³/s** (a catchment of about
   a hundred km² in a wet climate). Once a river, it stays a river all the way to the sea or to its closed basin, even
   where a lake's evaporation or a dry stretch takes its discharge below the threshold again.

Every value depends only on the seed and the cell, never on which chunk asked first, so rivers are identical whichever
way you explore.

## Where a river runs

The drainage network says which cell drains into which. Inside each cell the river's actual course is found on a finer
grid (one sample every 240 m), then laid onto the finished 30 m terrain.

- **Along the valley floor.** Each step of a course costs more the higher it lies above the cell's lowest ground
  (double at 15 m above), so rivers keep to valley bottoms.
- **The water never runs uphill.** Inside a cell the water surface only goes down. A river cuts at most 20 m into a
  sill across its valley. Behind a higher sill the water rises into a **lake** until it spills over, and the river goes
  on from the outlet.
- **Round, not through.** A river only takes ways along which its water never has to rise, so it goes round a ridge
  rather than through it. If the ridge blocks the way the network chose, the river leaves its valley where the rim is
  lowest, into the valley of a lower river beside it or the sea.
- **Water gaps.** Where no way round exists, a river **cuts a gorge through the ridge** rather than ending in a lake
  and rising again beyond. The cut can be up to 400 m deep, with pools of at most 20 m on the way, and the drop is
  spread through the gap as rapids. Rivers that do start again beyond a ridge rise small, from springs.
- **On the finished ground.** Each course is then moved sideways onto the lowest ground of the 30 m terrain within
  reach (moving costs 1.5 m of height per 100 m, so it keeps its line unless the floor is clearly lower), smoothed so
  it swings rather than steps, and cut a little into the valley floor (1.5 to 6 m, more for bigger rivers).
- **Meanders.** Where the valley floor is flat, the river meanders across it: about one channel width each way
  (80 to 350 m), at a wavelength of about fourteen channel widths (600 m to 4 km). Steeper ground straightens it.
- **Cell crossings.** Where a river passes from one drainage cell into the next, it crosses the shared edge at the
  lowest stretch of that edge and runs straight across it for a short way, so both cells carve it the same. Within
  about 300 m of such a crossing the bed has less detail. You may notice these short straight stretches every 7.68 km
  along big rivers.

## How big rivers get

Channel width and depth follow hydraulic geometry laws of real rivers, scaled up so they show in blocks.

- **Width (bankfull):** `W = 8 x Q^0.5` metres up to 100 m³/s, and `W = 8 x Q^0.5 x (Q/100)^0.3` above, so wide
  lowland rivers keep spreading as tributaries join.
- **Depth at the centre line:** `D = Q^0.45` metres.
- **Banks** are reshaped for `2 x half-width + 40` m beyond the channel (40 to 250 m).

| Discharge (m³/s) | Width (m) | Depth (m) | Width at scale 2 (blocks) | Width at scale 8 (blocks) | Depth at scale 8 (blocks) |
|---|---|---|---|---|---|
| 2.5 (smallest drawn) | 13 | 1.5 | 1 | 3 | 0.4 |
| 10 | 25 | 2.8 | 2 | 7 | 0.8 |
| 40 (deltas from here) | 51 | 5.3 | 3 | 14 | 1.4 |
| 100 | 80 | 7.9 | 5 | 21 | 2.1 |
| 200 | 139 | 10.9 | 9 | 37 | 2.9 |
| 500 | 290 | 16.4 | 19 | 77 | 4.4 |
| 1000 | 505 | 22.4 | 34 | 135 | 6.0 |
| 5000 | 1829 | 46.2 | 122 | 488 | 12.3 |

Whatever the numbers round to, **every channel is at least two blocks wide and holds at least one block of water**, so
no column of ground is left standing across a river where its level steps down a block.

## The shape of the channel

- **Bends.** The deepest line of the channel swings towards the **outer bank** of a bend (by up to 0.4 of the half
  width in the tightest bends), where the bank is cut steep. The inner side flattens into a long **point bar**, which
  in tight bends of channels wider than five blocks rises out of the water near the inner bank.
- **Pools and riffles.** Along the river the depth varies from about 0.65 to 1.6 times its mean, deeper in bends,
  shallower between, repeating about every six channel widths.
- **Braided reaches.** Where a river is steep for its size (more than about 1.5 times the critical slope
  `0.0125 x Q^-0.44`, Leopold and Wolman's braiding threshold), carries at least 15 m³/s, and is not too steep
  (braiding fades out between slopes of 2% and 4%), it spreads into a braided reach: up to 2.5 times as wide and half
  as deep, with **gravel bars** elongated down the river. Bars are whole shapes, at least about 4 blocks wide and 15
  long, only in channels more than eight blocks wide, and always leave a winding **main thread** open, so a river is
  never strewn with single blocks standing out of its water. Braiding comes and goes in stretches.
- **Bed texture.** The bed has a slight roughness of its own, but never rises out of the water: where the channel
  holds water it is at least half a block deep.
- **Banks.** Banks rise from half a block to a block above the water and vary along the river, from low beaches to
  steep cuts: steeper where a bend cuts into them, gentler on the inner side. On some stretches they climb in
  **terraces** (flat treads about two blocks apart).
- **Natural levees.** Where the land beside the river lies lower than its water, the river builds a natural levee that
  slopes gently away, never a wall. The ground next to every channel reaches at least the water's surface, so water
  never spills out sideways (the open sea is never walled off from a river, though).
- **No river below the sea.** A river crossing low ground below sea level (a marsh, a lagoon, a dip) runs on across
  it at sea level to the open sea, instead of stopping at the first patch of low ground. A river's banks never raise
  the sea floor into land.

## Confluences

Where a tributary joins a river:

- the **point of land between them is worn down** to a low bar, flat by the water and rising into the banks, running
  back a few channel widths from the tip;
- the bed just below the junction is **scoured deeper** (up to 60% deeper) by the two currents;
- the tributary enters in a single channel: it does not braid over its last 250 m.

## River mouths: deltas and estuaries

Where a river reaches the open sea:

- **Deltas.** A river carrying at least **40 m³/s** that ends in the sea (not as a tributary) builds a delta in 7 out
  of 10 cases. Some 1.2 to 5 km before the coast (about 18 channel widths) it splits: the main channel keeps half its
  water and one or two distributaries (one in 4 out of 10 deltas, else two), each with a quarter of the water, fan out
  at 26° to 42° and bend down the slope of the plain to their own mouths. Every mouth runs on into the sea between low
  banks of its own sediment (a **lobe**), 250 m to 1.5 km long for the main channel and shorter for the
  distributaries, while the sea is shallower than 25 m.
- **Estuaries.** Every other river mouth widens into an estuary: the channel funnels out to three times its width
  over its last kilometre or more (at least eight channel widths).
- **Inland deltas.** A river of at least 15 m³/s that ends in a lake or on a salt pan sometimes (about one in three)
  spreads into braided threads fanning out over its last kilometre or so.
- At the mouth the water comes down smoothly to sea level over the last few channel widths, so the river meets the
  shore without a bank holding it up.

## Lakes and salt pans

- **Basin lakes.** A lake fills its basin **up to the level where it spills**. Water stands at that level wherever the
  ground lies below it within the basin, over the natural ground: the lake is not dug out and has no banks built round
  it. Water must stand at least 3 m above the ground to count as a lake rather than a channel.
- A lake stays within its drainage cell and below the rivers that feed it; where it would not, its outlet is cut deeper
  (at most as deep as a gorge).
- Rivers **run into and out of lakes**: a river meeting standing water runs into it where it first comes within 45 m
  of it, and out where it last does, instead of running along the shore or through the water. A river passing more
  than 6 m higher beside the water runs on past it.
- **Lakes are still water**: no current.
- **Lake shores keep their trees**: the no-trees-in-channels rule applies only to rivers.
- **Closed basins.** A basin that never spills is endorheic. In dry country (potential evaporation more than twice
  precipitation) a river ending in such a basin **dies away on a salt pan** instead of ending in a lake. The floors of
  closed basins in dry country become **Salt Flats** (see [[Biome Selection]]).

## Riverbeds and bed materials

In new worlds a dedicated feature dresses the beds and banks of every river and lake in every biome. Each column's
water depth and current come with the terrain, so the materials follow the river's own shape: noise only breaks each
material into patches.

**Sorting by current and depth:**

| Where | Rule | Material |
|---|---|---|
| Fast, deep water | current strength at least 75%, or at least 3 blocks deep with current at least 45% | scoured: cobbles and bare rock |
| Middle depths | at least 2 blocks deep, or current at least 50% | gravel and coarse, worn ground |
| Slow, shallow water and inner bends | everything else | fine sediment: sand, mud, clay |
| Bars standing out of the water | | gravel by fast water (or in cold country), fine sediment by slow water |
| Banks up to 2 blocks above the water, within 3 blocks of it | | damp ground, more often nearer the water |

**Materials by the country the river runs through** (decided from the biome: its temperature, whether it is dry, and
the kind of country its name says it is):

| Country | Fast water | Middle depths | Slow shallows | Damp banks |
|---|---|---|---|---|
| **Arid** (deserts, dunes, salt flats, badlands, dry scrub, steppes, ...) | cobblestone, andesite, tuff, gravel | gravel, coarse dirt | sand, red sand in patches | coarse dirt, sand |
| **Cold** (tundra, glaciers, ice, polar, alpine) | cobblestone, andesite, tuff, gravel | gravel, cobblestone | gravel, sand | coarse dirt, gravel, mossy cobblestone |
| **Temperate** | cobblestone, andesite, tuff, gravel (mossy cobblestone in wetter patches) | gravel, coarse dirt | sand, mud, clay | mud, coarse dirt, moss, mossy cobblestone |
| **Wet** (swamps, marshes, bogs, rainforests, riparian, mangroves, monsoon, very warm country) | mossy cobblestone, cobblestone, tuff, andesite | gravel, coarse dirt, rooted dirt in the shallows | mud, clay, packed mud | mud, moss, rooted dirt, mossy cobblestone |

Under a bed of sand, gravel, clay or mud lies more of the same; under packed mud or rooted dirt, mud; under other
materials, gravel. Only natural ground is changed (soil, sediment and rock), never ice, wood or anything built.

Lakes are dressed the same way with no current: their shallowest edge gets fine sediment, deeper water the middle
materials.

## Rocks, driftwood and plants

- **Boulder clusters** stand in fast water and on the banks: a few blocks of cobblestone, andesite, tuff and (in
  temperate and wet country) mossy cobblestone, edged in the water by waterlogged stairs and slabs. A few blocks
  downstream of a boulder in the water lies a **pocket of gravel**, or of sand in arid and wet country, dropped in the
  slack water.
- **Driftwood**: logs 3 to 5 blocks long, half buried at one end, on bars and on the banks near the water (stripped
  spruce in cold country and sometimes in temperate country, else stripped oak).
- **Water plants** grow only in slow water (the fast centre stays bare): seagrass and tall seagrass, most in wet
  country and fewest in arid and cold country; **sea pickles** in warm, wet country; **lily pads** on slow, shallow
  water in warm country.
- **Soft edges**: waterlogged slabs on one-block-deep water next to the bank soften the step from the shallows to the
  land.
- **Bank plants**: moss carpet on moss banks, **sugar cane** right at the water's edge (not in cold country, and only
  here and there in arid country), and **ferns** in temperate and wet country.
- Whether a rock or a log lies at a spot depends only on the terrain and the position, so one that straddles two
  chunks is placed the same from both.
- River beds and bars also get **pebbles and rocks** from the ground decorations; see [[Ground Decorations]].

## The river current

Flowing river water **pushes** whatever floats or swims in it downstream: swimming players, boats, dropped items and
mobs.

- The push is applied on top of vanilla's own water push: between 0.008 and 0.022 blocks per tick per tick at full
  strength (vanilla flowing water pushes 0.014).
- It is **faster on steeper reaches and in mid-stream**, slower near the banks.
- It is **faster after rain**: up to 60% faster, depending on the rain over the last ten minutes where you are.
- **Lakes are still**: no push.
- It works only near the river's surface, not in caves below the bed, only in the overworld of a Terrain Diffusion
  world, and only where the terrain has already been generated. It runs on the game's server side (single player, or
  a server that runs the mod).

## Trees and riverside forest

- **No trees in river channels** or on their bars (this includes the hand-built palms and cypresses). Lake shallows
  keep their trees.
- **Riverside strips.** Each river waters a strip beside it, 60 to 300 m wide depending on its size; the biome
  classifier uses it to place **Riparian Forest** along rivers in dry-land valley bottoms. See [[Biome Selection]] and
  [[Biome Catalogue]].

## Seeing rivers on the map

The terrain explorer (`/td-explore`) draws rivers and lakes on its detail view exactly as the game carves them, with a
**Rivers** checkbox to hide them. In a world with rivers switched off they are not drawn.

## Rivers in older worlds

Each world keeps the river generation of the terrain version it was created with:

| Terrain version | Rivers |
|---|---|
| 1 and 2 | The first rivers: plain parabolic channels with banks at a fixed slope; width `4.5 x Q^0.5`, depth `0.4 x Q^0.4`; rivers drawn from 6 m³/s; water from beyond about 860 km not counted |
| 3 | Natural rivers: smooth bends and meanders, cut a little into the valley floor, width `6 x Q^0.5` and depth `Q^0.45`, shaped beds (pools, point bars, braided reaches), natural banks and levees, deltas and estuaries, fewer closed basins so nearly all rivers reach the sea, gorges through low ridges (up to 40 m) |
| 4 (new worlds) | Everything on this page: streams from 2.5 m³/s, wider channels, basins up to 4000 km, water gaps, rivers running on to the open sea over low ground, worn-down confluences and scour pools, whole-shape braid bars, dressed beds with rocks, driftwood and plants, no trees in channels |

## Known limitations

- **Rivers in terrain version 4 are still being refined.** Fixes in progress (river courses through lakes,
  confluences, small streams cutting less) change river output; the intent is to release them as a new terrain
  version so existing worlds keep the rivers they were created with.
- A river fix ("no single blocks standing out of the water") changed terrain version 4 rivers in place after version 4
  had shipped, so a version 4 world created with a build from the early hours (UTC) of 6 December 2026 can show seams
  along rivers.
- The current is only applied where the terrain tile is already loaded, and only by a server running the mod.
- The bed dressing, rocks, driftwood and plants are not versioned like the river courses: an update that changes them
  applies to new chunks of every terrain version 4 world.

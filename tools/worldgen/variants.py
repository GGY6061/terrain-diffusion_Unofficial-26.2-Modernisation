"""
One regional variant for every biome (ids 82-162, appended after the original 81 so
existing ids never move).

Each variant is a real landscape that occurs inside its parent's climate: a different
substrate (sand heath on sandstone, renosterveld on shale), a landform (old-growth groves
on valley flats, elfin forest on cloud-forest ridges, muskeg in hollows), a disturbance
(burned taiga, avalanche tracks) or a regional flora (kauri, mopane, bristlecone).
BiomeClassifier.variant() decides where each one replaces its parent; a record here only
says what the variant looks like. Unless overridden, a variant keeps its parent's climate,
colours, music, mob spawns, structures and ground.
"""
from __future__ import annotations

from wg import S, log, simple, weighted, uniform, p_tag, p_any, p_blocks, p_solid, p_all, p_not, P_TRUE, \
    IN_SQUARE, BIOME, heightmap, density, filt, td, REG
import flora as F
from flora import VEG, LOCAL, PLANT, TREES, patch, water_patch, trees, tree_clusters, boulders, stones, \
    fallen_logs, columns, ground_patch, disk, use
from surface import Surface, BANDS, fine, mid, broad, pool, stripe, rockmix
from biomes import (V, veg, ROCK, SEA_FLOOR, GRASS, PODZOL, DIRT, COARSE, SAND, RSAND, GRAVEL, CLAY, MUD, PMUD,
                    SNOW_BLOCK, PICE, BICE, MOSS, MUS, spawners, fl, grass, surface_pools, dunes, channels,
                    ice_shelf, snow_patches, termite_mounds, rainforest_floor, REEDS_PRED, LOCAL as _LOCAL)

L = F.L
SANDY = p_tag("sand", (0, -1, 0))

# ===========================================================================
# Trees used only by variants
# ===========================================================================


def variant_trees():
    t = F.tree
    # Joshua tree: forked fibrous trunk ending in spiky rosettes (Mojave high desert)
    t("joshua_tree", log("stripped_spruce_log"), L("azalea_leaves"), F.forking(3, 2, 1), F.acacia_fp(1, 0),
      F.two_layers(1, 0, 1))
    # Great Basin bristlecone: squat, wind-polished silver wood, sparse needle tufts
    t("bristlecone", log("stripped_pale_oak_log"), L("spruce_leaves"), F.bending(3, 2, 0, 1, 2, 2),
      F.spread_fp(1, 2, 18), F.two_layers(1, 0, 1))
    # old-growth coast redwood: the tallest trees on Earth
    t("redwood_giant", log("mangrove_log"), L("spruce_leaves"), F.giant(32, 12, 14), F.mega_pine_fp(16, 24),
      F.two_layers(1, 1, 2), decorators=[F.d_ground(simple(PODZOL)), F.d_litter()])
    # giant sequoia: massive cinnamon trunk, rounded crown high above
    t("sequoia_giant", log("mangrove_log"), L("spruce_leaves"), F.giant(26, 8, 8), F.mega_pine_fp(8, 13, 1),
      F.two_layers(1, 1, 2), decorators=[F.d_ground(simple(PODZOL)), F.d_litter()])
    # kauri: clean grey column, emergent crown over the podocarp canopy
    t("kauri", log("pale_oak_log"), L("dark_oak_leaves"), F.giant(18, 6, 4), F.spread_fp(4, 4, 110),
      F.two_layers(1, 1, 2), decorators=[F.d_vine_trunk()])
    # elfin (dwarf cloud-forest) tree: knee-high to head-high, gnarled and moss-laden
    t("elfin_tree", log("jungle_log"), L("azalea_leaves"), F.bending(2, 2, 0, 1, 2, 2), F.blob(2, 2),
      F.two_layers(1, 0, 1), decorators=[F.d_vine_trunk(), F.d_hanging_moss(0.25, 0.5, 0.0)])
    # old-growth beech: tall smooth grey bole, high dome
    t("beech_tall", log("pale_oak_log"), L("oak_leaves"), F.fancy_tp(10, 8, 0), F.fancy_fp(3, 4, 4),
      F.two_layers(0, 0, 0), decorators=[F.d_litter()])
    # longleaf pine: very tall clear bole, tufted crown
    t("longleaf_pine", log("spruce_log"), L("spruce_leaves"), F.straight(14, 6, 2), F.pine_fp(2, 3, 4),
      F.two_layers(2, 0, 2))
    # saw palmetto: fan-leaved ground palm
    t("shrub_palmetto", log("jungle_log"), L("jungle_leaves"), F.straight(1, 0, 0), F.acacia_fp(1, 0),
      F.two_layers(0, 0, 0))
    # common juniper: narrow columns on sand heaths
    t("juniper_column", log("spruce_log"), L("spruce_leaves"), F.straight(2, 2, 0), F.spruce_fp(1, 1, 0, 1, 0, 1),
      F.two_layers(1, 0, 1))
    # big baobab: swollen trunk, crown of short branches
    t("baobab_big", log("acacia_log"), L("acacia_leaves"), F.giant(10, 3, 3), F.acacia_fp(4), F.two_layers(1, 1, 2))
    # mopane: compact crown of butterfly leaves
    t("mopane", log("dark_oak_log"), L("acacia_leaves"), F.straight(5, 3, 1), F.blob(2, 2), F.two_layers(1, 0, 1),
      decorators=[F.d_litter()])
    # giant groundsel (Dendrosenecio): forked trunk clothed in dead leaves, cabbage rosettes
    t("giant_groundsel", log("stripped_spruce_log"), L("azalea_leaves"), F.forking(3, 2, 0), F.acacia_fp(1, 0),
      F.two_layers(1, 0, 1))
    # nipa palm: fronds rising straight from a creeping stem in the mud
    t("nipa", log("jungle_log"), L("jungle_leaves"), F.straight(1, 1, 0), F.acacia_fp(2, 0), F.two_layers(0, 0, 1))
    # Swiss stone pine (arolla): dense rounded crown
    t("arolla_pine", log("spruce_log"), L("spruce_leaves"), F.straight(6, 3, 1), F.blob(2, 3), F.two_layers(1, 0, 1))
    # fire-killed trunk, charred black
    cf = REG.cf("tree/snag_charred", "block_column", {
        "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
        "direction": "up", "prioritize_tip": False,
        "layers": [{"height": uniform(3, 8), "provider": simple(log("dark_oak_log"))}]})
    TREES["snag_charred"] = REG.pf("tree/snag_charred", cf, [filt(p_all(
        p_solid((0, -1, 0)), p_not(p_tag("leaves", (0, -1, 0))), p_not(p_tag("logs", (0, -1, 0)))))])


def tussocks(b, label, avg, tries=10):
    """Knee-high tussocks: single raised turf blocks."""
    columns(b, label, [(uniform(1, 1), GRASS)], avg, tries=tries, xz=6)


def mounds(b, label, state, avg):
    """Low rounded earth mounds (mima mounds, palsas, murundus)."""
    boulders(b, label, state, avg)


# ===========================================================================
# 1. Mediterranean & shrublands
# ===========================================================================

V("desert_chaparral", "joshua_tree_woodland", "Joshua Tree Woodland", grass="#b0a46a", foliage="#7d8a5a",
  surf=dict(top=[(SAND, mid(0.1)), (GRAVEL, fine(0.5)), (GRASS, fine(-0.25, 0.1)), COARSE]))

V("coastal_sage_scrub", "maritime_succulent_scrub", "Maritime Succulent Scrub", grass="#b0a56a", foliage="#8a9a7a",
  surf=dict(top=[(SAND, mid(0.2)), (COARSE, fine(0.2)), GRASS]))

V("chamise_chaparral", "blue_oak_woodland", "Blue Oak Woodland", grass="#b8a45c", foliage="#7f9488", dry="#a48a55",
  surf=dict(top=[(COARSE, fine(0.45)), GRASS], under=DIRT), spawns=spawners("grassland"))

V("maritime_chaparral", "closed_cone_pine_forest", "Closed-Cone Pine Forest", foliage="#5a6e48",
  tags_add={"is_forest"})

V("montane_chaparral", "bristlecone_pine_woodland", "Bristlecone Pine Woodland", grass="#9c9e70",
  surf=dict(top=[(S("calcite"), fine(0.2)), (GRAVEL, fine(-0.5, 0.2)), (S("diorite"), fine(-1.0, -0.7)), COARSE],
            under=GRAVEL, steep=ROCK["limestone"]))

V("fynbos", "renosterveld", "Renosterveld", grass="#a49e66", foliage="#7f8a6c", water="lake",
  surf=dict(top=[(COARSE, fine(0.4)), GRASS], under=DIRT, steep=ROCK["grey"]))

V("mallee", "kwongan_heath", "Kwongan Sandplain Heath", grass="#a8a268", foliage="#7c8a5c",
  surf=dict(top=[(SAND, mid(-0.3)), (COARSE, fine(0.4)), GRASS], under=[(SAND, mid(-0.4)), COARSE],
            deep=S("sandstone"), steep=ROCK["sandstone"]))

# ===========================================================================
# 2. Temperate rainforests
# ===========================================================================

V("perhumid_rainforest", "mossy_maple_flats", "Mossy Maple Flats", grass="#5f9440",
  surf=dict(top=[(MOSS, fine(0.0)), GRASS]))

V("redwood_rainforest", "old_growth_redwood_grove", "Old-Growth Redwood Grove", fog_end=200.0)

V("boreal_rainforest", "mountain_hemlock_parkland", "Mountain Hemlock Parkland", grass="#6c9447", mountain=True,
  music=MUS("meadow"), surf=dict(top=[(MOSS, fine(0.35)), (PODZOL, fine(-1.0, -0.4)), GRASS]),
  tags_add={"is_mountain"}, tags_remove={"is_forest"})

V("valdivian_rainforest", "kauri_forest", "Kauri Forest", temp=0.7, grass="#5c8d3c")

V("cloud_forest", "elfin_cloud_forest", "Elfin Cloud Forest", fog_end=80.0,
  surf=dict(top=[(MOSS, fine(-0.4)), (PODZOL, fine(-1.0, -0.6)), GRASS]))

# ===========================================================================
# 3. Steppes
# ===========================================================================

V("cold_steppe", "saline_steppe", "Saline Steppe", grass="#a8a06c", foliage="#8f9268",
  surf=dict(top=[(S("calcite"), pool(0.45)), (S("white_terracotta"), pool(0.3, 0.45)), (COARSE, fine(0.3)), GRASS],
            under=[(CLAY, pool(0.3)), DIRT]))

V("shortgrass_prairie", "sandhills_prairie", "Sandhills Prairie", grass="#9fa25c",
  surf=dict(top=[(SAND, mid(0.45)), GRASS], under=[(SAND, mid(0.0)), DIRT], deep=SAND, deep_depth=3))

V("warm_steppe", "succulent_karoo", "Succulent Karoo", grass="#b0a466", foliage="#8e9a6a",
  surf=dict(top=[(RSAND, mid(0.2)), (COARSE, fine(0.2)), (S("calcite"), fine(0.72)), GRASS]))

V("alpine_steppe", "kobresia_meadow", "Kobresia Sedge Meadow", grass="#8aa055", foliage="#78904c",
  surf=dict(top=[(MOSS, fine(0.6)), GRASS], under=DIRT))

V("shrub_steppe", "basalt_scabland", "Basalt Scabland", grass="#a3a06c",
  surf=dict(top=[(S("smooth_basalt"), mid(0.25)), (S("basalt", axis="y"), fine(0.55)), (COARSE, fine(-1.0, -0.5)),
                 GRASS], under=[(S("smooth_basalt"), mid(0.1)), COARSE]))

# ===========================================================================
# 4. Deserts
# ===========================================================================

V("hot_desert", "hamada", "Hamada (Stony Desert)",
  surf=dict(top=[(S("brown_terracotta"), fine(0.5)), (S("red_sandstone"), mid(0.35)), (COARSE, fine(-1.0, -0.55)),
                 GRAVEL], under=[(S("red_sandstone"), mid(0.2)), GRAVEL]))

V("cold_desert", "takyr_clay_pan", "Takyr (Clay Pan Desert)",
  surf=dict(top=[(PMUD, pool(-0.35)), (S("light_gray_terracotta"), fine(0.6)), (SAND, mid(0.5)), COARSE],
            under=[(CLAY, pool(-0.35)), COARSE]))

V("coastal_desert", "lomas_fog_oasis", "Lomas (Fog Oasis)", grass="#8f9e58", foliage="#6f8a4c",
  surf=dict(top=[(SAND, mid(0.35)), (COARSE, fine(0.4)), GRASS], under=[(SAND, mid(0.2)), DIRT]))

V("polar_desert", "polygon_ground", "Polygonal Patterned Ground",
  surf=dict(top=[(S("cobblestone"), pool(-0.07, 0.07)), (SNOW_BLOCK, mid(0.45)), (GRAVEL, fine(-0.3)), COARSE],
            under=GRAVEL))

V("puna_desert", "bofedal", "Bofedal (High Andean Wetland)", grass="#6f9a45", foliage="#5f8a3d", water="glacial",
  surf=dict(top=[(MUD, pool(0.4)), (MOSS, fine(0.0)), GRASS], under=[(MUD, pool(0.2)), DIRT],
            wet_top=SEA_FLOOR["peat"], wet_under=SEA_FLOOR["peat"]))

# ===========================================================================
# 5. Forests
# ===========================================================================

V("tropical_rainforest", "kerangas_heath_forest", "Kerangas (Heath Forest)", grass="#7a9a4a", foliage="#5a8a3a",
  water="tannin", surf=dict(top=[(SAND, mid(-0.35)), (PODZOL, fine(0.3)), GRASS], under=[(SAND, mid(-0.5)), DIRT],
                            deep=S("sandstone"), deep_depth=3))

V("monsoon_forest", "bamboo_forest", "Bamboo Forest", foliage="#6f9a3a", grass="#86a048",
  surf=dict(top=[(PODZOL, fine(0.0)), GRASS]))

V("temperate_deciduous_forest", "old_growth_beech_forest", "Old-Growth Beech Forest", foliage="#5c9038",
  surf=dict(top=[(PODZOL, fine(0.3)), (COARSE, fine(-1.0, -0.75)), GRASS]))

V("boreal_forest", "burned_taiga", "Burned Taiga (Fire Regrowth)", grass="#8a9a52", foliage="#7aa046",
  surf=dict(top=[(COARSE, fine(0.1)), (S("black_terracotta"), fine(-1.0, -0.75)), (PODZOL, fine(-0.75, -0.55)), GRASS]))

V("subtropical_evergreen_forest", "longleaf_pine_flatwoods", "Longleaf Pine Flatwoods", grass="#8aa04a",
  foliage="#6a8f3c", music=MUS("forest"), spawns=spawners("forest"),
  surf=dict(top=[(SAND, mid(0.3)), (COARSE, fine(0.5)), GRASS], under=[(SAND, mid(0.0)), DIRT], deep=SAND,
            deep_depth=2))

# ===========================================================================
# 6. Plains
# ===========================================================================

V("tallgrass_prairie", "flint_hills_prairie", "Flint Hills (Rocky Tallgrass)",
  surf=dict(top=[(S("calcite"), fine(0.62)), (COARSE, fine(-1.0, -0.6)), GRASS], steep=ROCK["limestone"]))

V("wet_meadow", "tussock_sedge_meadow", "Tussock Sedge Meadow", grass="#7a9c48",
  surf=dict(top=[(MUD, pool(0.3)), (MOSS, fine(0.4)), GRASS]))

V("heathland", "juniper_sand_heath", "Juniper Sand Heath", grass="#94925a", sky="temperate", fog="temperate",
  fog_end=None, fog_start=None,
  surf=dict(top=[(SAND, mid(0.3)), (PODZOL, fine(0.2)), GRASS], under=[(SAND, mid(0.1)), DIRT]))

V("flooded_grassland", "palm_grassland", "Palm Grassland (Palmares)", grass="#86a44a")

V("subalpine_meadow", "avalanche_track", "Avalanche Track", grass="#6f9e45",
  surf=dict(top=[(GRAVEL, stripe(0.2)), (COARSE, fine(0.55)), GRASS]))

# ===========================================================================
# 7. Tundras
# ===========================================================================

V("high_arctic_tundra", "wet_sedge_tundra", "Wet Sedge Tundra", grass="#8f9e62",
  surf=dict(top=[(MUD, pool(0.35)), (MOSS, fine(-0.2)), GRASS], under=[(MUD, pool(0.2)), DIRT]))

V("shrub_tundra", "tussock_tundra", "Tussock Tundra", grass="#9a9c5c", foliage="#7a8a4c")

V("alpine_tundra", "alpine_fellfield", "Alpine Fellfield", grass="#9a9c70",
  surf=dict(top=[(GRAVEL, fine(0.1)), (S("cobblestone"), fine(-0.3, 0.1)), (SNOW_BLOCK, mid(0.6)),
                 (MOSS, fine(-1.0, -0.7)), COARSE], under=GRAVEL))

V("forest_tundra", "palsa_mire", "Palsa Mire", grass="#8c9a58",
  surf=dict(top=[(MUD, pool(0.4)), (MOSS, fine(0.0)), (PODZOL, fine(-1.0, -0.5)), GRASS],
            under=[(MUD, pool(0.3)), DIRT]))

# ===========================================================================
# 8. Savannas
# ===========================================================================

V("open_savanna", "baobab_savanna", "Baobab Savanna")

V("wooded_savanna", "mopane_woodland", "Mopane Woodland", foliage="#8f9a3e", dry="#a07a40",
  surf=dict(top=[(COARSE, fine(0.1)), (PMUD, mid(0.5)), GRASS]))

V("thorn_savanna", "spiny_thicket", "Spiny Thicket", foliage="#7f8f48")

V("flooded_savanna", "murundu_savanna", "Murundu Mound Savanna")

V("montane_savanna", "afroalpine_moorland", "Afroalpine Moorland", temp=0.4, grass="#8f9a5c", foliage="#6e8a4c",
  music=MUS("stony_peaks"), spawns=spawners("alpine"), surf=dict(top=[(GRAVEL, fine(0.5)), (MOSS, fine(-1.0, -0.6)), GRASS]),
  tags_remove={"is_savanna", "has_structure/village_savanna"})

# ===========================================================================
# 9. Wetlands
# ===========================================================================

V("mangrove_forest", "nipa_palm_swamp", "Nipa Palm Swamp")

V("peat_bog", "string_bog", "String Bog (Aapa Mire)", temp=0.35)

V("freshwater_marsh", "reed_bed", "Reed Bed", grass="#7a9a48")

V("deepwater_swamp", "bottomland_hardwood_forest", "Bottomland Hardwood Forest", grass_mod=None, water="marsh",
  surf=dict(top=[(MUD, pool(0.4)), (PODZOL, fine(0.4)), GRASS], under=[(MUD, pool(0.3)), DIRT]),
  tags_add={"is_forest"})

V("fen", "alder_carr", "Alder Carr", surf=dict(top=[(MUD, pool(0.3)), (MOSS, fine(0.3)), (PODZOL, fine(-1.0, -0.6)), GRASS]),
  tags_add={"is_forest"})

# ===========================================================================
# 10. Polar & ice
# ===========================================================================

V("ice_sheet", "blue_ice_area", "Blue Ice Area",
  surf=dict(top=[(SNOW_BLOCK, mid(0.55)), (PICE, fine(0.5)), BICE], under=[(PICE, mid(0.3)), BICE]))

V("ice_shelf", "melt_pond_ice_shelf", "Ice Shelf Melt Ponds", temp=0.2)

V("pack_ice", "ridged_multiyear_ice", "Ridged Multiyear Ice", temp=-0.7)

V("nunataks", "dry_valley", "Dry Valley", grass="#9a9078",
  surf=dict(top=[(SAND, mid(0.25)), (GRAVEL, fine(-0.2)), COARSE], under=GRAVEL))

# ===========================================================================
# 11. Azonal
# ===========================================================================

V("geothermal_fields", "travertine_terraces", "Travertine Terraces",
  surf=dict(top=[(S("white_terracotta"), fine(0.5)), (S("orange_terracotta"), fine(-1.0, -0.7)), S("calcite")],
            under=S("calcite"), wet_top=[S("calcite")], wet_under=[S("calcite")]))

V("basalt_plains", "mossy_lava_field", "Mossy Lava Field", grass="#7f9a58",
  surf=dict(top=[(S("basalt", axis="y"), fine(0.55)), (S("smooth_basalt"), fine(0.35, 0.55)), MOSS],
            under=[(MOSS, fine(0.0)), S("smooth_basalt")]))

V("lava_tubes", "kipuka_forest", "Kipuka Forest", grass="#5f9440", foliage="#4f8a35", music=MUS("forest"),
  surf=dict(top=[(PODZOL, fine(0.4)), (MOSS, fine(-1.0, -0.6)), GRASS], under=DIRT), tags_add={"is_forest"})

V("riparian_forest", "desert_palm_oasis", "Desert Palm Oasis", temp=1.8, downfall=0.2, precip=False, grass="#7a9e48", foliage="#5f8f3a", water="desert",
  sky="desert", fog="desert", golem_melts=True, music=MUS("desert"),
  surf=dict(top=[(SAND, pool(-1.0, -0.15)), (COARSE, fine(0.55)), GRASS], under=[(SAND, pool(-1.0, 0.0)), DIRT]),
  tags_remove={"is_forest"})

V("alluvial_fan", "cactus_bajada", "Cactus Bajada")

V("badlands", "painted_hills", "Painted Hills",
  surf=dict(top=[(S("red_terracotta"), mid(0.55)), (S("yellow_terracotta"), mid(-1.0, -0.6)), BANDS]))

V("slot_canyons", "slickrock_domes", "Slickrock Domes",
  surf=dict(top=[(S("smooth_sandstone"), mid(0.2)), (S("smooth_red_sandstone"), mid(-0.3, 0.2)), (S("cut_sandstone"), fine(0.6)),
                 S("sandstone")], under=S("sandstone"),
            steep=[(S("smooth_sandstone"), rockmix(0.1)), (S("smooth_red_sandstone"), rockmix(-0.5, 0.1)), S("sandstone")],
            own_rock=True))

V("karst_stone_forest", "limestone_pavement", "Limestone Pavement", grass="#7a9c4a",
  surf=dict(top=[(S("stone"), mid(-0.1)), (S("calcite"), fine(0.55)), GRASS], under=[(S("stone"), mid(-0.2)), DIRT],
            steep=ROCK["limestone"], own_rock=True))

V("salt_flats", "gypsum_dunes", "Gypsum Dune Field",
  surf=dict(top=[(S("calcite"), pool(0.5)), S("white_concrete_powder")], under=S("white_concrete_powder"),
            wet_top=[S("calcite")], wet_under=[S("calcite")]))

V("inselbergs", "balancing_rocks", "Balancing Rock Hills",
  surf=dict(steep=ROCK["granite"], own_rock=True))

# ===========================================================================
# 12. Transitional
# ===========================================================================

V("coral_reef", "coral_lagoon", "Coral Lagoon", water_fog_mul=1.8,
  surf=dict(top=[(GRAVEL, fine(0.75)), SAND], under=SAND, wet_top=[(GRAVEL, fine(0.75)), SAND], wet_under=[SAND]))

V("tropical_sea", "seagrass_meadow", "Tropical Seagrass Meadow",
  surf=dict(top=[SAND], wet_top=[(GRAVEL, fine(0.7)), SAND], wet_under=[SAND]))

V("temperate_sea", "kelp_forest", "Kelp Forest",
  surf=dict(top=[(GRAVEL, fine(0.3)), (S("cobblestone"), fine(-0.2, 0.3)), (SAND, fine(-1.0, -0.6)), S("stone")],
            wet_top=[(GRAVEL, fine(0.3)), (S("cobblestone"), fine(-0.2, 0.3)), (SAND, fine(-1.0, -0.6)), S("stone")],
            wet_under=[S("stone")]))

V("cold_sea", "iceberg_sea", "Iceberg Alley")

V("polar_sea", "polynya", "Polynya", frozen=False, temp=0.16)

V("sandy_beach", "coastal_dune_field", "Coastal Dune Field", grass="#9aa25c")

V("shingle_beach", "black_sand_beach", "Black Sand Beach",
  surf=dict(top=[(S("basalt", axis="y"), fine(0.6)), S("black_concrete_powder")], under=S("black_concrete_powder"),
            steep=ROCK["basalt"], wet_top=[(GRAVEL, fine(0.3)), S("blackstone")], wet_under=[S("blackstone")]))

V("sea_cliffs", "chalk_cliffs", "White Chalk Cliffs",
  surf=dict(top=[(S("calcite"), fine(0.7)), GRASS], steep=ROCK["chalk"], own_rock=True))

V("alpine_scree", "rock_glacier", "Rock Glacier",
  surf=dict(top=[(S("cobblestone"), fine(-0.2)), (S("andesite"), fine(-0.6, -0.2)), (GRAVEL, mid(0.5)), S("stone")],
            under=[(PICE, mid(-0.2)), GRAVEL]))

V("alpine_glacier", "debris_covered_glacier", "Debris-Covered Glacier",
  surf=dict(top=[(PICE, pool(0.45)), (S("cobblestone"), fine(0.2)), (S("andesite"), fine(-0.3, 0.2)), GRAVEL],
            under=[(GRAVEL, fine(0.4)), PICE]))

V("subalpine_forest", "larch_stone_pine_forest", "Larch-Stone Pine Forest", grass="#7c9c4a")

V("hemiboreal_forest", "silver_birch_forest", "Silver Birch Forest", foliage="#6e9a45", grass="#74a048",
  tags_remove={"is_taiga"})

V("montane_conifer_forest", "giant_sequoia_grove", "Giant Sequoia Grove")

V("mediterranean_woodland", "dehesa", "Dehesa (Oak Pasture)", grass="#a5a55e",
  surf=dict(top=[(COARSE, fine(0.6)), GRASS]))

V("pinyon_juniper_woodland", "gambel_oak_scrub", "Gambel Oak Scrub", grass="#9aa064", foliage="#6f8a46",
  surf=dict(top=[(COARSE, fine(0.2)), GRASS], under=DIRT))

V("mixed_grass_prairie", "prairie_potholes", "Prairie Potholes", grass="#8ea24e",
  surf=dict(wet_top=SEA_FLOOR["peat"], wet_under=SEA_FLOOR["peat"]))

V("salt_marsh", "tidal_mudflats", "Tidal Mudflats",
  surf=dict(top=[(SAND, mid(0.4)), (CLAY, fine(0.6)), MUD], under=MUD))

V("oak_savanna", "oak_barrens", "Oak Barrens", grass="#9aa452",
  surf=dict(top=[(SAND, mid(0.35)), (COARSE, fine(0.6)), GRASS], under=[(SAND, mid(0.1)), DIRT]))

V("aspen_parkland", "quaking_aspen_grove", "Quaking Aspen Grove", tags_add={"is_forest"})

V("lichen_woodland", "black_spruce_muskeg", "Black Spruce Muskeg",
  surf=dict(top=[(MUD, pool(0.4)), (MOSS, fine(-0.2)), (PODZOL, fine(-1.0, -0.6)), GRASS],
            under=[(MUD, pool(0.3)), DIRT]))

V("eucalypt_forest", "grassy_gum_woodland", "Grassy Gum Woodland", grass="#9ea25a",
  surf=dict(top=[(COARSE, fine(0.55)), (RSAND, mid(0.65)), GRASS]))

# ===========================================================================
# Vegetation
# ===========================================================================

# ---- 1. Mediterranean & shrublands ----

@veg("joshua_tree_woodland")
def _(b):
    trees(b, "joshua_trees", [("joshua_tree", 1)], 2.2)
    trees(b, "blackbrush", [("shrub_chamise", 2), ("saxaul", 2), ("sagebrush", 1)], 3)
    patch(b, "cholla", PLANT["cholla"], 0.4, tries=6, pred=SANDY)
    grass(b, 2, "dry_grass", tries=24)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.6, tries=6)
    patch(b, "flowers", fl("v_mojave", ("golden_dandelion", 3), ("orange_tulip", 1), ("allium", 1)), 0.4, tries=10)
    boulders(b, "monzogranite", S("granite"), 0.15)
    stones(b, "stones", [(S("granite"), 2), (S("cobblestone"), 1)], 0.5)


@veg("maritime_succulent_scrub")
def _(b):
    patch(b, "prickly_pear", PLANT["cholla"], 2.5, tries=8, pred=p_solid((0, -1, 0)))
    patch(b, "cardon", PLANT["saguaro"], 0.3, tries=3, pred=p_any(SANDY, p_blocks("coarse_dirt", (0, -1, 0))))
    patch(b, "agave", PLANT["bush"], 3, tries=24)
    trees(b, "sage", [("sagebrush", 3), ("shrub_thorn", 1)], 4)
    grass(b, 2, "dry_grass", tries=24)
    patch(b, "flowers", fl("v_succulent", ("orange_tulip", 2), ("golden_dandelion", 2), ("pink_tulip", 1)), 0.4, tries=12)
    stones(b, "stones", [(S("cobblestone"), 1)], 0.2)


@veg("blue_oak_woodland")
def _(b):
    trees(b, "oaks", [("oak", 4), ("live_oak", 1), ("oak_big", 1)], 2.5)
    trees(b, "shrubs", [("shrub_scrub_oak", 2), ("shrub_manzanita", 1), ("shrub_ceanothus", 1)], 1.0)
    grass(b, 8, "dry_grass", tries=56)
    grass(b, 2, "grass_mix", tries=24, label="green_grass")
    patch(b, "flowers", fl("v_blue_oak", ("orange_tulip", 3), ("cornflower", 2), ("poppy", 1)), 0.8, tries=20)
    boulders(b, "boulders", S("granite"), 0.06)


@veg("closed_cone_pine_forest")
def _(b):
    trees(b, "pines", [("pine", 3), ("pine_twisted", 2), ("monterey_cypress", 2)], 9)
    trees(b, "understory", [("shrub_manzanita", 2), ("shrub_laurel", 1)], 3, under=True)
    patch(b, "needles", PLANT["leaf_litter"], 4, tries=40)
    patch(b, "lichen", PLANT["pale_moss_carpet"], 1, tries=16)
    patch(b, "ferns", PLANT["fern"], 1, tries=16)
    grass(b, 1, "grass_mix", tries=16)
    fallen_logs(b, "fallen", "spruce_log", 0.3, mossy=False)


@veg("bristlecone_pine_woodland")
def _(b):
    trees(b, "bristlecones", [("bristlecone", 3), ("limber_pine", 1)], 1.6)
    trees(b, "deadwood", [("snag", 1)], 0.3)
    trees(b, "sage", [("sagebrush", 1)], 0.6)
    patch(b, "bunchgrass", PLANT["dry_grass_short"], 1.5, tries=16)
    stones(b, "dolomite", [(S("calcite"), 2), (S("diorite"), 1)], 1.0)
    boulders(b, "boulders", S("diorite"), 0.1)


@veg("renosterveld")
def _(b):
    trees(b, "renosterbos", [("sagebrush", 3), ("shrub_protea", 1)], 6)
    grass(b, 4, "grass_mix", tries=40)
    grass(b, 2, "dry_grass", tries=24, label="dry_grass")
    patch(b, "bulbs", fl("v_renosterveld", ("orange_tulip", 3), ("red_tulip", 2), ("allium", 2), ("white_tulip", 1),
                         ("pink_tulip", 2)), 2.0, tries=32)
    stones(b, "stones", [(S("cobblestone"), 1)], 0.2)


@veg("kwongan_heath")
def _(b):
    trees(b, "banksias", [("shrub_protea", 5), ("shrub_ceanothus", 1), ("shrub_rhododendron", 1)], 12)
    tree_clusters(b, "mallee", "mallee_eucalypt", 0.4, per_cluster=(2, 4), spread=2)
    patch(b, "heath", PLANT["heather"], 2, tries=24)
    patch(b, "sedges", PLANT["dry_grass_tall"], 3, tries=32)
    patch(b, "flowers", fl("v_kwongan", ("torchflower", 2), ("pink_tulip", 2), ("golden_dandelion", 2),
                           ("wildflowers", 2)), 1.5, tries=24)


# ---- 2. Temperate rainforests ----

@veg("mossy_maple_flats")
def _(b):
    # elk-grazed river terraces: big-leaf maples draped in moss, open lawn between them
    trees(b, "maples", [("maple_mossy", 6), ("sitka_spruce", 1), ("alder", 2), ("hemlock", 1)], 14)
    grass(b, 6, "grass_mix", tries=48)
    rainforest_floor(b, 6, 4, 1.2)


@veg("old_growth_redwood_grove")
def _(b):
    trees(b, "giants", [("redwood_giant", 3), ("redwood", 3)], 14)
    patch(b, "redwood_sorrel", PLANT["pink_petals"], 6, tries=48)
    patch(b, "sword_ferns", PLANT["fern"], 8, tries=48)
    patch(b, "litter", PLANT["leaf_litter"], 4, tries=40)
    fallen_logs(b, "fallen", "mangrove_log", 1.2, length=(10, 16))
    patch(b, "mushrooms", PLANT["mushrooms"], 0.8, tries=10)


@veg("mountain_hemlock_parkland")
def _(b):
    tree_clusters(b, "hemlock_clumps", "hemlock", 1.5, per_cluster=(3, 6), spread=3)
    trees(b, "firs", [("subalpine_fir", 1)], 2)
    patch(b, "heather", PLANT["heather"], 4, tries=40)
    patch(b, "huckleberry", PLANT["berries_young"], 2, tries=20)
    grass(b, 4, "grass_mix", tries=40)
    patch(b, "lupines", fl("v_parkland", ("cornflower", 3), ("poppy", 2), ("azure_bluet", 1)), 1.5, tries=24)
    snow_patches(b, 1)
    surface_pools(b, "tarns", 0.62, scale=0.05, bed=GRAVEL)


@veg("kauri_forest")
def _(b):
    trees(b, "kauri", [("kauri", 1)], 2.5)
    trees(b, "canopy", [("podocarp", 2), ("laurel", 3), ("southern_beech", 1)], 22)
    trees(b, "tree_ferns", [("tree_fern", 1)], 5, under=True)
    rainforest_floor(b, 8, 3, 0.8, log_block="pale_oak_log")
    patch(b, "litter", PLANT["leaf_litter"], 3, tries=32)


@veg("elfin_cloud_forest")
def _(b):
    trees(b, "elfin", [("elfin_tree", 5), ("cloud_tree", 1)], 30)
    patch(b, "chusquea", PLANT["bamboo"], 1.0, tries=12, noise=(0.0, 0, 2))
    patch(b, "bromeliads", PLANT["small_dripleaf"], 3, tries=24)
    patch(b, "moss", PLANT["moss_carpet"], 10, tries=48)
    patch(b, "ferns", PLANT["fern"], 6, tries=40)
    patch(b, "orchids", fl("v_elfin", ("blue_orchid", 2), ("pink_tulip", 1), ("allium", 1)), 1.0, tries=12)
    patch(b, "vines", PLANT["vines"], 8, tries=48, y=8, pred=P_TRUE)
    ground_patch(b, "moss_floor", MOSS, 2, radius=(2, 4), veg_cf=PLANT["moss_carpet"], veg_chance=0.3)


# ---- 3. Steppes ----

@veg("saline_steppe")
def _(b):
    patch(b, "saltbush", PLANT["bush"], 4, tries=32)
    trees(b, "shrubs", [("saxaul", 1)], 0.4)
    patch(b, "grass", PLANT["dry_grass_short"], 4, tries=40)
    grass(b, 2, "short_grass", tries=24)
    patch(b, "tamarisk", fl("v_saline", ("pink_tulip", 1), ("allium", 1)), 0.2, tries=8)
    surface_pools(b, "brine", 0.62, scale=0.03, bed=S("calcite"), edge=S("calcite"))


@veg("sandhills_prairie")
def _(b):
    # grass-stabilised dunes with sand blowouts and interdunal lakes
    dunes(b, "grass_dunes", 8, wavelength=72.0, block=SAND, coverage=0.7, top=GRASS, lakes=(0.62, 0.03))
    surface_pools(b, "interdune_lakes", 0.62, scale=0.03, bed=SAND)
    # on the live surface, so the grass also grows on the dunes heaped earlier in this step
    patch(b, "sand_bluestem", PLANT["tall_grass"], 6, tries=48, hm="WORLD_SURFACE")
    patch(b, "dry", PLANT["dry_grass"], 3, tries=32, hm="WORLD_SURFACE")
    patch(b, "short_grass", PLANT["short_grass"], 4, tries=40, hm="WORLD_SURFACE")
    patch(b, "yucca", PLANT["bush"], 0.8, tries=12)
    trees(b, "sandsage", [("sagebrush", 1)], 1.5)
    patch(b, "flowers", fl("v_sandhills", ("golden_dandelion", 2), ("allium", 1), ("cornflower", 1)), 0.5, tries=16)


@veg("succulent_karoo")
def _(b):
    patch(b, "succulents", PLANT["bush"], 4, tries=32)
    patch(b, "cacti", PLANT["cholla"], 1.5, tries=6, pred=p_solid((0, -1, 0)))
    patch(b, "dead_bush", PLANT["dead_bush"], 0.5, tries=6)
    patch(b, "grass", PLANT["dry_grass"], 1.5, tries=16)
    patch(b, "spring_carpets", fl("v_karoo", ("orange_tulip", 3), ("golden_dandelion", 3), ("wildflowers", 2),
                                  ("allium", 1)), 2.5, tries=40, noise=(0.0, 0, 5))
    stones(b, "quartz_fields", [(S("calcite"), 3), (S("diorite"), 1)], 1.5, tries=8)
    trees(b, "thorns", [("shrub_thorn", 1)], 0.3)


@veg("kobresia_meadow")
def _(b):
    grass(b, 12, "short_grass", tries=64)
    ground_patch(b, "cushions", MOSS, 0.4, radius=(1, 2))
    patch(b, "gentians", fl("v_kobresia", ("cornflower", 3), ("allium", 1), ("dandelion", 1)), 0.8, tries=16)
    surface_pools(b, "ponds", 0.6, scale=0.05, bed=MUD)
    stones(b, "stones", [(S("cobblestone"), 1)], 0.2)


@veg("basalt_scabland")
def _(b):
    trees(b, "low_sage", [("sagebrush", 1)], 3)
    patch(b, "bunchgrass", PLANT["dry_grass"], 3, tries=32)
    patch(b, "buckwheat", fl("v_scabland", ("golden_dandelion", 2), ("allium", 1), ("white_tulip", 1)), 0.8, tries=16)
    mounds(b, "mima_mounds", GRASS, 0.4)
    stones(b, "basalt", [(S("basalt", axis="y"), 1), (S("smooth_basalt"), 1)], 0.6)
    surface_pools(b, "vernal_pools", 0.65, scale=0.04, bed=S("smooth_basalt"))


# ---- 4. Deserts ----

@veg("hamada")
def _(b):
    stones(b, "pavement", [(S("brown_terracotta"), 2), (S("cobblestone"), 1), (S("granite"), 1)], 2.5, tries=10)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.3, tries=4)
    patch(b, "dry_grass", PLANT["dry_grass"], 0.15, tries=4)
    trees(b, "wadi_trees", [("acacia", 1), ("shrub_thorn", 2)], 0.08)
    boulders(b, "boulders", S("red_sandstone"), 0.06)


@veg("takyr_clay_pan")
def _(b):
    surface_pools(b, "ephemeral", 0.66, scale=0.02, bed=CLAY)
    trees(b, "saxaul", [("saxaul", 1)], 0.3)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.4, tries=5)
    patch(b, "dry_grass", PLANT["dry_grass"], 0.4, tries=8)
    stones(b, "stones", [(S("cobblestone"), 1)], 0.3)


@veg("lomas_fog_oasis")
def _(b):
    grass(b, 6, "grass_mix", tries=48)
    patch(b, "amancaes", fl("v_lomas", ("golden_dandelion", 3), ("cornflower", 2), ("orange_tulip", 1),
                            ("white_tulip", 1)), 2, tries=32)
    trees(b, "shrubs", [("shrub_laurel", 1), ("shrub_thorn", 1)], 1.0)
    trees(b, "tara", [("acacia_wide", 1), ("oak", 1)], 0.3)
    patch(b, "tillandsia", PLANT["pale_moss_carpet"], 1.5, tries=24)
    patch(b, "moss", PLANT["moss_carpet"], 1, tries=16)
    patch(b, "cacti", PLANT["cholla"], 0.2, tries=3, pred=p_solid((0, -1, 0)))


@veg("polygon_ground")
def _(b):
    patch(b, "moss", PLANT["moss_carpet"], 0.4, tries=10)
    snow_patches(b, 1.5)
    stones(b, "frost_shatter", [(S("cobblestone"), 2), (S("andesite"), 1)], 0.6)


@veg("bofedal")
def _(b):
    surface_pools(b, "pools", 0.45, scale=0.05, bed=MUD, edge=MUD)
    ground_patch(b, "cushion_bog", MOSS, 2.5, radius=(2, 4))
    grass(b, 8, "short_grass", tries=48)
    patch(b, "gentians", fl("v_bofedal", ("azure_bluet", 2), ("cornflower", 1), ("dandelion", 1)), 0.6, tries=16)
    stones(b, "stones", [(S("tuff"), 1)], 0.1)


# ---- 5. Forests ----

@veg("kerangas_heath_forest")
def _(b):
    trees(b, "pole_forest", [("rainforest_understory", 4), ("laurel", 2), ("podocarp", 2), ("kauri", 1)], 24)
    trees(b, "understory", [("shrub_jungle", 1)], 2, under=True)
    patch(b, "pitcher_plants", fl("v_pitcher", ("pitcher_plant", 1)), 1.0, tries=12)
    patch(b, "ferns", PLANT["fern"], 2, tries=24)
    patch(b, "moss", PLANT["moss_carpet"], 2, tries=24)
    patch(b, "lichen", PLANT["pale_moss_carpet"], 1, tries=16)
    patch(b, "litter", PLANT["leaf_litter"], 3, tries=32)


@veg("bamboo_forest")
def _(b):
    patch(b, "bamboo", PLANT["bamboo"], 16, tries=64)
    trees(b, "emergents", [("teak", 1), ("sal", 1)], 2)
    patch(b, "litter", PLANT["leaf_litter"], 6, tries=48)
    patch(b, "ferns", PLANT["fern"], 2, tries=24)
    grass(b, 1, "grass_mix", tries=16)


@veg("old_growth_beech_forest")
def _(b):
    # deep shade: tall beech, a bare floor of litter, standing and fallen deadwood
    trees(b, "canopy", [("beech_tall", 6), ("beech", 3), ("maple", 1), ("oak_big", 1)], 26)
    trees(b, "saplings", [("shrub_hazel", 1)], 0.6, under=True)
    patch(b, "litter", PLANT["leaf_litter"], 16, tries=64)
    patch(b, "ferns", PLANT["fern"], 1, tries=16)
    patch(b, "anemones", fl("v_beech", ("lily_of_the_valley", 3), ("white_tulip", 1)), 0.4, tries=24)
    fallen_logs(b, "fallen", "pale_oak_log", 1.4, length=(8, 14))
    trees(b, "snags", [("snag", 1)], 0.3)
    patch(b, "mushrooms", PLANT["mushrooms"], 1.5, tries=12)


@veg("burned_taiga")
def _(b):
    trees(b, "snags", [("snag_charred", 1)], 4)
    fallen_logs(b, "fallen", "dark_oak_log", 1.0, mossy=False, fungi=False)
    trees(b, "regrowth", [("aspen", 3), ("birch", 3), ("pine", 2), ("black_spruce", 1)], 4)
    patch(b, "fireweed", fl("v_fireweed", ("allium", 4), ("pink_tulip", 1)), 3, tries=40)
    grass(b, 6, "grass_mix", tries=48)
    patch(b, "blueberries", PLANT["berries_young"], 2, tries=24)


@veg("longleaf_pine_flatwoods")
def _(b):
    trees(b, "longleaf", [("longleaf_pine", 6), ("pine", 1)], 7)
    trees(b, "palmetto", [("shrub_palmetto", 3), ("shrub_scrub_oak", 1)], 4, under=True)
    patch(b, "wiregrass", PLANT["tall_grass"], 6, tries=48)
    patch(b, "dry", PLANT["dry_grass"], 2, tries=24)
    patch(b, "flowers", fl("v_flatwoods", ("pitcher_plant", 1), ("orange_tulip", 1), ("golden_dandelion", 1)), 0.5,
          tries=16)
    patch(b, "pine_straw", PLANT["leaf_litter"], 3, tries=32)
    surface_pools(b, "cypress_ponds", 0.62, scale=0.04, bed=MUD)


# ---- 6. Plains ----

@veg("flint_hills_prairie")
def _(b):
    patch(b, "big_bluestem", PLANT["tall_grass"], 10, tries=56)
    grass(b, 6, "short_grass", tries=48)
    patch(b, "forbs", fl("v_flint_hills", ("allium", 2), ("oxeye_daisy", 2), ("cornflower", 1), ("golden_dandelion", 2)),
          1.2, tries=24)
    stones(b, "chert", [(S("calcite"), 2), (S("diorite"), 1)], 1.5)
    boulders(b, "ledges", S("calcite"), 0.15)
    trees(b, "draws", [("oak", 1), ("shrub_hazel", 1)], 0.15)


@veg("tussock_sedge_meadow")
def _(b):
    surface_pools(b, "pools", 0.4, scale=0.06, bed=MUD)
    tussocks(b, "tussocks", 2)
    patch(b, "sedges", PLANT["tall_grass"], 12, tries=56)
    grass(b, 4, "short_grass", tries=32)
    patch(b, "flowers", fl("v_sedge_meadow", ("golden_dandelion", 2), ("blue_orchid", 2), ("oxeye_daisy", 1)), 1.0,
          tries=20)
    trees(b, "willows", [("shrub_willow", 1)], 0.6)


@veg("juniper_sand_heath")
def _(b):
    patch(b, "heather", PLANT["heather"], 10, tries=56)
    trees(b, "junipers", [("juniper_column", 4), ("shrub_juniper", 2), ("juniper", 1)], 4)
    trees(b, "birch", [("birch", 1), ("pine", 1)], 0.4)
    grass(b, 3, "short_grass", tries=32)
    patch(b, "lichen", PLANT["pale_moss_carpet"], 1.5, tries=24)


@veg("palm_grassland")
def _(b):
    trees(b, "yatay_palms", [("fan_palm", 1)], 3)
    patch(b, "pampas", PLANT["tall_grass"], 10, tries=56)
    grass(b, 6, "short_grass", tries=40)
    patch(b, "flowers", fl("v_palmar", ("oxeye_daisy", 1), ("pink_tulip", 1), ("golden_dandelion", 1)), 0.5, tries=16)
    surface_pools(b, "floods", 0.55, scale=0.03, bed=MUD)


@veg("avalanche_track")
def _(b):
    trees(b, "slide_alder", [("shrub_willow", 3), ("shrub_hazel", 2), ("shrub_dwarf_birch", 1)], 6)
    fallen_logs(b, "avalanche_debris", "spruce_log", 1.0, mossy=False)
    patch(b, "tall_herbs", PLANT["tall_grass"], 4, tries=40)
    patch(b, "large_ferns", PLANT["large_fern"], 3, tries=32)
    patch(b, "flowers", fl("v_tall_herbs", ("cornflower", 2), ("allium", 2), ("poppy", 1)), 1.5, tries=24)
    stones(b, "stones", [(S("cobblestone"), 1), (S("andesite"), 1)], 1.2)


# ---- 7. Tundras ----

@veg("wet_sedge_tundra")
def _(b):
    surface_pools(b, "polygon_ponds", 0.45, scale=0.06, bed=MUD)
    patch(b, "sedges", PLANT["tall_grass"], 4, tries=40)
    grass(b, 4, "short_grass", tries=32)
    patch(b, "cottongrass", fl("v_arctic_cotton", ("azure_bluet", 3)), 1.5, tries=24)
    patch(b, "moss", PLANT["moss_carpet"], 3, tries=32)
    snow_patches(b, 0.5)


@veg("tussock_tundra")
def _(b):
    tussocks(b, "tussocks", 3, tries=12)
    patch(b, "cottongrass", fl("v_tussock_cotton", ("azure_bluet", 4), ("oxeye_daisy", 1)), 3, tries=32)
    trees(b, "dwarf_shrubs", [("shrub_dwarf_birch", 2), ("shrub_willow", 1)], 1.5)
    patch(b, "cloudberry", PLANT["berries_young"], 1.5, tries=16)
    patch(b, "moss", PLANT["moss_carpet"], 3, tries=32)
    grass(b, 3, "grass_mix", tries=32)
    surface_pools(b, "thermokarst", 0.55, scale=0.04, bed=MUD)


@veg("alpine_fellfield")
def _(b):
    ground_patch(b, "cushions", MOSS, 0.8, radius=(1, 1))
    patch(b, "moss_campion", fl("v_fellfield", ("pink_petals", 2), ("dandelion", 1)), 0.4, tries=12)
    patch(b, "lichen", PLANT["pale_moss_carpet"], 0.5, tries=10)
    stones(b, "frost_shatter", [(S("cobblestone"), 2), (S("andesite"), 1)], 2.5, tries=10)
    boulders(b, "boulders", S("andesite"), 0.2)
    snow_patches(b, 1)


@veg("palsa_mire")
def _(b):
    mounds(b, "palsas", PODZOL, 0.8)
    surface_pools(b, "pools", 0.4, scale=0.06, bed=MUD)
    patch(b, "cottongrass", fl("v_palsa_cotton", ("azure_bluet", 3)), 2, tries=24)
    patch(b, "cloudberry", PLANT["berries_young"], 1.5, tries=16)
    trees(b, "dwarf_birch", [("shrub_dwarf_birch", 1)], 2)
    patch(b, "lichen", PLANT["pale_moss_carpet"], 2, tries=24)
    trees(b, "stunted", [("spruce_stunted", 1)], 0.5)


# ---- 8. Savannas ----

@veg("baobab_savanna")
def _(b):
    trees(b, "baobabs", [("baobab", 4), ("baobab_big", 2), ("acacia", 1)], 1.6)
    patch(b, "tall_grass", PLANT["dry_grass_tall"], 8, tries=56)
    grass(b, 3, "dry_grass_short", tries=32)
    termite_mounds(b, 0.2)
    patch(b, "flowers", fl("v_baobab", ("orange_tulip", 1), ("golden_dandelion", 1)), 0.15, tries=8)


@veg("mopane_woodland")
def _(b):
    trees(b, "mopane", [("mopane", 6), ("baobab", 1)], 6)
    trees(b, "coppice", [("shrub_thorn", 1)], 2)
    patch(b, "grass", PLANT["dry_grass"], 3, tries=32)
    grass(b, 2, "grass_mix", tries=24)
    termite_mounds(b, 0.35)
    patch(b, "butterfly_leaves", PLANT["leaf_litter"], 2, tries=24)


@veg("spiny_thicket")
def _(b):
    trees(b, "thicket", [("shrub_thorn", 5), ("saxaul", 2)], 10)
    patch(b, "octopus_trees", PLANT["saguaro"], 1.5, tries=4, pred=p_solid((0, -1, 0)))
    patch(b, "succulents", PLANT["cholla"], 1.0, tries=6, pred=p_solid((0, -1, 0)))
    trees(b, "baobabs", [("baobab", 1)], 0.25)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.4, tries=6)
    patch(b, "grass", PLANT["dry_grass"], 1, tries=16)


@veg("murundu_savanna")
def _(b):
    surface_pools(b, "floodwater", 0.4, scale=0.025, bed=MUD, edge=MUD)
    mounds(b, "murundus", GRASS, 1.2)
    trees(b, "mound_trees", [("fan_palm", 1), ("acacia", 1), ("miombo", 1)], 1.5)
    termite_mounds(b, 0.6)
    patch(b, "grass", PLANT["tall_grass"], 10, tries=56)
    grass(b, 6, "short_grass", tries=40)
    water_patch(b, "water_hyacinth", PLANT["lily_pad"], 1, surface_plant=True)


@veg("afroalpine_moorland")
def _(b):
    trees(b, "groundsels", [("giant_groundsel", 1)], 1.2)
    patch(b, "tussocks", PLANT["dry_grass_tall"], 5, tries=40)
    patch(b, "everlastings", PLANT["heather"], 3, tries=32)
    patch(b, "flowers", fl("v_afroalpine", ("oxeye_daisy", 2), ("golden_dandelion", 1)), 0.6, tries=16)
    stones(b, "stones", [(S("andesite"), 1), (S("cobblestone"), 1)], 0.6)


# ---- 9. Wetlands ----

@veg("nipa_palm_swamp")
def _(b):
    trees(b, "nipa", [("nipa", 4), ("mangrove_v", 1)], 14, max_water=3)
    surface_pools(b, "creeks", 0.35, scale=0.03, bed=MUD, ridged=True)
    patch(b, "reeds", PLANT["sugar_cane"], 2, tries=24, pred=REEDS_PRED)
    water_patch(b, "seagrass", PLANT["seagrass_short"], 1)
    grass(b, 2, "short_grass", tries=16)


@veg("string_bog")
def _(b):
    # aapa mire: linear water-filled flarks between low peat strings
    surface_pools(b, "flarks", 0.3, scale=0.04, bed=MUD, ridged=True)
    patch(b, "sedges", PLANT["tall_grass"], 4, tries=40)
    patch(b, "cottongrass", fl("v_aapa_cotton", ("azure_bluet", 3), ("lily_of_the_valley", 1)), 1.5, tries=24)
    patch(b, "sphagnum", PLANT["moss_carpet"], 3, tries=40)
    patch(b, "heather", PLANT["heather"], 3, tries=32)
    trees(b, "pines", [("pine_twisted", 1), ("spruce_stunted", 1)], 0.4)
    patch(b, "cranberry", PLANT["berries_young"], 0.8, tries=16)


@veg("reed_bed")
def _(b):
    surface_pools(b, "open_water", 0.25, scale=0.035, bed=MUD, edge=MUD)
    patch(b, "reeds", PLANT["sugar_cane"], 20, tries=64, pred=REEDS_PRED)
    patch(b, "sedges", PLANT["tall_grass"], 12, tries=56)
    water_patch(b, "lily_pads", PLANT["lily_pad"], 2, surface_plant=True)
    trees(b, "willows", [("shrub_willow", 1)], 0.1)


@veg("bottomland_hardwood_forest")
def _(b):
    surface_pools(b, "sloughs", 0.5, scale=0.03, bed=MUD)
    trees(b, "canopy", [("oak_big", 3), ("live_oak", 1), ("maple", 2), ("cottonwood", 1), ("bald_cypress", 1),
                        ("willow", 1)], 22)
    trees(b, "understory", [("shrub_laurel", 1), ("shrub_hazel", 1)], 2, under=True)
    patch(b, "canebrake", PLANT["bamboo"], 0.5, tries=12, noise=(0.4, 0, 2))
    patch(b, "ferns", PLANT["fern"], 3, tries=32)
    patch(b, "litter", PLANT["leaf_litter"], 6, tries=48)
    patch(b, "vines", PLANT["vines"], 2, tries=24, y=8, pred=P_TRUE)
    fallen_logs(b, "fallen", "oak_log", 0.6)
    patch(b, "mushrooms", PLANT["mushrooms"], 0.6, tries=8)


@veg("alder_carr")
def _(b):
    surface_pools(b, "pools", 0.5, scale=0.05, bed=MUD)
    trees(b, "alders", [("alder", 6), ("birch", 2), ("willow", 1)], 16)
    trees(b, "willows", [("shrub_willow", 1)], 2)
    patch(b, "ferns", PLANT["fern"], 6, tries=40)
    patch(b, "sedges", PLANT["tall_grass"], 4, tries=32)
    patch(b, "moss", PLANT["moss_carpet"], 3, tries=32)
    patch(b, "marigolds", fl("v_carr", ("golden_dandelion", 2), ("blue_orchid", 1)), 0.6, tries=16)
    fallen_logs(b, "fallen", "birch_log", 0.4)


# ---- 10. Polar & ice ----

@veg("blue_ice_area")
def _(b):
    # wind-scoured blue ice concentrates meteorites
    stones(b, "meteorites", [(S("blackstone"), 3), (S("raw_iron_block"), 1)], 0.05, tries=1)


@veg("melt_pond_ice_shelf")
def _(b):
    ice_shelf(b, "shelf", top=BICE)
    surface_pools(b, "melt_ponds", 0.45, scale=0.04, bed=BICE, edge=BICE)


@veg("ridged_multiyear_ice")
def _(b):
    cf = REG.cf(f"{b.id}/pressure_ridges", "block_blob", {"can_place_on": p_blocks(["ice", "packed_ice"]),
                                                            "state": PICE})
    pid = REG.pf(f"{b.id}/pressure_ridges", cf, density(5) + [IN_SQUARE, heightmap("MOTION_BLOCKING"), BIOME])
    b.sink.add(LOCAL, pid)
    cf = REG.cf(f"{b.id}/blue_rubble", "block_blob", {"can_place_on": p_blocks(["ice", "packed_ice"]), "state": BICE})
    pid = REG.pf(f"{b.id}/blue_rubble", cf, density(1.5) + [IN_SQUARE, heightmap("MOTION_BLOCKING"), BIOME])
    b.sink.add(LOCAL, pid)
    use(b, LOCAL, "iceberg_packed", "iceberg_blue")


@veg("dry_valley")
def _(b):
    stones(b, "ventifacts", [(S("granite"), 1), (S("blackstone"), 1), (S("andesite"), 1)], 1.5, tries=8)
    boulders(b, "boulders", S("granite"), 0.15)
    surface_pools(b, "frozen_ponds", 0.65, scale=0.03, bed=GRAVEL, fluid=S("ice"))


# ---- 11. Azonal ----

@veg("travertine_terraces")
def _(b):
    surface_pools(b, "terrace_pools", 0.3, scale=0.08, bed=S("calcite"), edge=S("calcite"))
    surface_pools(b, "hot_springs", 0.6, scale=0.05, depth=2, bed=S("calcite"), edge=S("white_terracotta"))
    disk(b, "sulfur_crust", weighted((S("sulfur"), 2), (S("yellow_terracotta"), 1)),
         ["calcite", "white_terracotta", "orange_terracotta"], 0.2, radius=(1, 2), half_height=0)
    trees(b, "snags", [("snag", 1)], 0.1)


@veg("mossy_lava_field")
def _(b):
    patch(b, "moss", PLANT["moss_carpet"], 10, tries=64)
    patch(b, "lichen", PLANT["pale_moss_carpet"], 1.0, tries=16)
    columns(b, "spatter_cones", [(uniform(1, 2), S("blackstone")), (uniform(0, 1), S("basalt", axis="y"))], 0.1, tries=3, xz=2)
    patch(b, "ferns", PLANT["fern"], 0.6, tries=10)
    grass(b, 0.5, "short_grass", tries=10)


@veg("kipuka_forest")
def _(b):
    channels(b, "tubes", "lava_tube", scale=0.012, width=0.07, min_depth=4, max_depth=9, height=4,
             skylight=0.75, wall=S("smooth_basalt"), floor=S("basalt", axis="y"), lava_chance=0.0)
    trees(b, "canopy", [("cloud_tree_tall", 2), ("laurel", 1), ("tree_fern", 1)], 22)
    trees(b, "tree_ferns", [("tree_fern", 1)], 6, under=True)
    patch(b, "ferns", PLANT["fern"], 6, tries=40)
    patch(b, "moss", PLANT["moss_carpet"], 3, tries=32)


@veg("desert_palm_oasis")
def _(b):
    surface_pools(b, "springs", 0.55, scale=0.04, bed=SAND, edge=MUD)
    trees(b, "palms", [("date_palm", 3), ("fan_palm", 3)], 8)
    patch(b, "reeds", PLANT["sugar_cane"], 3, tries=24, pred=REEDS_PRED)
    grass(b, 3, "grass_mix", tries=32)
    trees(b, "shrubs", [("shrub_thorn", 1), ("saxaul", 1)], 1)


@veg("cactus_bajada")
def _(b):
    patch(b, "saguaro_forest", PLANT["saguaro"], 2.0, tries=4, pred=p_solid((0, -1, 0)))
    patch(b, "cholla", PLANT["cholla"], 1.5, tries=6, pred=p_solid((0, -1, 0)))
    patch(b, "barrel_cactus", PLANT["cactus"], 0.6, tries=4, pred=SANDY)
    trees(b, "paloverde", [("acacia", 1), ("shrub_thorn", 2)], 1.0)
    trees(b, "creosote", [("saxaul", 1)], 2)
    patch(b, "dry_grass", PLANT["dry_grass"], 0.5, tries=8)
    patch(b, "brittlebush", fl("v_bajada", ("golden_dandelion", 3), ("orange_tulip", 1)), 0.4, tries=10)
    stones(b, "cobbles", [(S("cobblestone"), 2), (S("granite"), 1)], 1.5)


@veg("painted_hills")
def _(b):
    patch(b, "dead_bush", PLANT["dead_bush"], 0.1, tries=3)


@veg("slickrock_domes")
def _(b):
    surface_pools(b, "potholes", 0.62, scale=0.09, bed=S("sandstone"))
    trees(b, "junipers", [("juniper", 3), ("pinyon", 1)], 0.4)
    patch(b, "ephedra", PLANT["bush"], 0.6, tries=8)
    patch(b, "dry_grass", PLANT["dry_grass"], 0.4, tries=6)


@veg("limestone_pavement")
def _(b):
    # clints and grykes: a net of narrow fissures through bare limestone
    channels(b, "grykes", "slot_canyon", scale=0.05, width=0.035, min_depth=3, max_depth=5,
             floor=MOSS, wall=S("stone"), band_thickness=2.0, bands=[S("stone"), S("andesite")])
    patch(b, "ferns", PLANT["fern"], 4, tries=40)
    grass(b, 2, "grass_mix", tries=24)
    patch(b, "moss", PLANT["moss_carpet"], 2, tries=24)
    patch(b, "flowers", fl("v_burren", ("oxeye_daisy", 2), ("blue_orchid", 1), ("pink_tulip", 1)), 1.0, tries=20)
    trees(b, "hazel", [("shrub_hazel", 1)], 0.8)
    boulders(b, "erratics", S("granite"), 0.08)


@veg("gypsum_dunes")
def _(b):
    dunes(b, "dunes", 9, wavelength=56.0, block=S("white_concrete_powder"), coverage=0.75)
    patch(b, "yucca", PLANT["bush"], 0.3, tries=6)
    patch(b, "dry_grass", PLANT["dry_grass"], 0.2, tries=4)


@veg("balancing_rocks")
def _(b):
    columns(b, "pedestals", [(uniform(1, 3), S("granite"))], 0.3, tries=3, xz=4)
    boulders(b, "boulder_piles", S("granite"), 1.0)
    trees(b, "crevice_trees", [("fig", 1), ("shrub_thorn", 2), ("baobab", 1)], 0.6)
    patch(b, "dry_grass", PLANT["dry_grass"], 1.5, tries=16)
    stones(b, "spalls", [(S("granite"), 2), (S("diorite"), 1)], 0.6)


# ---- 12. Transitional ----

@veg("coral_lagoon")
def _(b):
    pid = REG.pf(f"{b.id}/bommies", "minecraft:warm_ocean_vegetation",
                 [{"type": "minecraft:count", "count": 3}, IN_SQUARE, heightmap("OCEAN_FLOOR_WG"), BIOME])
    b.sink.add(VEG, pid)
    water_patch(b, "turtle_grass", PLANT["seagrass_tall"], 4, tries=48)
    use(b, VEG, "seagrass_warm", "sea_pickle")


@veg("seagrass_meadow")
def _(b):
    water_patch(b, "seagrass_tall", PLANT["seagrass_tall"], 8, tries=48)
    water_patch(b, "seagrass_short", PLANT["seagrass_short"], 6, tries=48)
    use(b, VEG, "seagrass_warm", "sea_pickle")


@veg("kelp_forest")
def _(b):
    water_patch(b, "giant_kelp", PLANT["kelp"], 10, tries=48)
    use(b, VEG, "seagrass_normal", "kelp_cold")


@veg("iceberg_sea")
def _(b):
    use(b, LOCAL, "iceberg_packed", "iceberg_blue")
    use(b, VEG, "seagrass_cold", "kelp_cold")


@veg("polynya")
def _(b):
    use(b, VEG, "seagrass_cold")


@veg("coastal_dune_field")
def _(b):
    dunes(b, "dunes", 7, wavelength=40.0, block=SAND, coverage=0.75)
    patch(b, "marram", PLANT["dry_grass_tall"], 6, tries=48, pred=SANDY)
    patch(b, "beach_grass", PLANT["grass_mix"], 2, tries=24)
    patch(b, "sea_rocket", PLANT["bush"], 0.3, tries=6)
    trees(b, "dune_pines", [("pine_twisted", 1)], 0.1)


@veg("black_sand_beach")
def _(b):
    stones(b, "pebbles", [(S("basalt", axis="y"), 1), (S("blackstone"), 1)], 0.6)
    patch(b, "sea_kale", PLANT["bush"], 0.2, tries=6)


@veg("chalk_cliffs")
def _(b):
    grass(b, 8, "short_grass", tries=48)
    patch(b, "downland_flowers", fl("v_chalk", ("cornflower", 2), ("pink_petals", 2), ("oxeye_daisy", 1), ("allium", 1)),
          1.5, tries=24)
    stones(b, "flints", [(S("calcite"), 1)], 0.2)
    trees(b, "gorse", [("shrub_juniper", 1)], 0.1)


@veg("rock_glacier")
def _(b):
    boulders(b, "blocks", S("cobblestone"), 1.2)
    boulders(b, "andesite_blocks", S("andesite"), 0.6)
    stones(b, "talus", [(S("cobblestone"), 2), (S("andesite"), 1), (S("stone"), 1)], 4, tries=12)
    patch(b, "moss", PLANT["moss_carpet"], 0.1, tries=4)


@veg("debris_covered_glacier")
def _(b):
    surface_pools(b, "supraglacial_ponds", 0.55, scale=0.05, bed=PICE)
    boulders(b, "debris", S("cobblestone"), 0.5)
    stones(b, "rubble", [(S("cobblestone"), 1), (S("andesite"), 1)], 2)


@veg("larch_stone_pine_forest")
def _(b):
    trees(b, "canopy", [("larch", 5), ("arolla_pine", 3), ("spruce", 1)], 20)
    trees(b, "alpenrose", [("shrub_rhododendron", 2), ("shrub_juniper", 1)], 2.5, under=True)
    patch(b, "bilberry", PLANT["berries_young"], 2, tries=20)
    grass(b, 3, "grass_mix", tries=32)
    patch(b, "flowers", fl("v_larch", ("cornflower", 1), ("poppy", 1), ("oxeye_daisy", 1)), 0.6, tries=12)
    boulders(b, "boulders", S("andesite"), 0.1)


@veg("silver_birch_forest")
def _(b):
    trees(b, "canopy", [("birch", 5), ("birch_tall", 4), ("aspen", 1), ("spruce", 1)], 24)
    trees(b, "understory", [("shrub_hazel", 1), ("shrub_willow", 1)], 1.5, under=True)
    grass(b, 4, "grass_mix", tries=40)
    patch(b, "bilberry", PLANT["berries_young"], 1.5, tries=16)
    patch(b, "ferns", PLANT["fern"], 2, tries=24)
    patch(b, "flowers", fl("v_birchwood", ("lily_of_the_valley", 3), ("azure_bluet", 2), ("white_tulip", 1)), 1.0,
          tries=20)
    patch(b, "fly_agaric", PLANT["red_mushroom"], 1.0, tries=8)
    fallen_logs(b, "fallen", "birch_log", 0.5)


@veg("giant_sequoia_grove")
def _(b):
    trees(b, "sequoias", [("sequoia_giant", 1)], 1.2)
    trees(b, "canopy", [("ponderosa", 2), ("spruce_tall", 2), ("pine", 1), ("douglas_fir", 1)], 12)
    trees(b, "dogwood", [("shrub_rhododendron", 1), ("shrub_hazel", 1)], 1.5, under=True)
    patch(b, "litter", PLANT["leaf_litter"], 4, tries=40)
    patch(b, "ferns", PLANT["fern"], 1.5, tries=16)
    grass(b, 2, "grass_mix", tries=24)
    fallen_logs(b, "fallen_giant", "mangrove_log", 0.3, length=(10, 16), mossy=False)
    boulders(b, "boulders", S("granite"), 0.08)


@veg("dehesa")
def _(b):
    trees(b, "oaks", [("holm_oak", 4), ("live_oak", 1)], 2.0)
    grass(b, 8, "grass_mix", tries=56)
    patch(b, "dry_grass", PLANT["dry_grass"], 3, tries=32)
    patch(b, "spring_flowers", fl("v_dehesa", ("poppy", 3), ("oxeye_daisy", 3), ("cornflower", 2),
                                  ("golden_dandelion", 1)), 2.0, tries=32)
    stones(b, "stones", [(S("granite"), 1)], 0.2)


@veg("gambel_oak_scrub")
def _(b):
    trees(b, "oak_thickets", [("shrub_scrub_oak", 6), ("oak", 1)], noise=(0.0, 4, 18))
    trees(b, "serviceberry", [("shrub_hazel", 1)], 1)
    grass(b, 4, "grass_mix", tries=40)
    patch(b, "flowers", fl("v_gambel", ("orange_tulip", 1), ("cornflower", 1), ("poppy", 1)), 0.5, tries=12)
    trees(b, "ponderosa", [("ponderosa", 1)], 0.3)


@veg("prairie_potholes")
def _(b):
    surface_pools(b, "potholes", 0.42, scale=0.045, bed=MUD, edge=MUD)
    patch(b, "cattails", PLANT["sugar_cane"], 4, tries=32, pred=REEDS_PRED)
    patch(b, "sedge_rings", PLANT["tall_grass"], 6, tries=48)
    grass(b, 8, "short_grass", tries=56)
    patch(b, "forbs", fl("v_potholes", ("allium", 2), ("golden_dandelion", 2), ("oxeye_daisy", 1)), 0.8, tries=24)
    water_patch(b, "duckweed", PLANT["lily_pad"], 0.6, surface_plant=True)
    trees(b, "willows", [("shrub_willow", 1)], 0.15)


@veg("tidal_mudflats")
def _(b):
    surface_pools(b, "tidal_creeks", 0.35, scale=0.03, bed=MUD, ridged=True)
    patch(b, "samphire", PLANT["bush"], 0.3, tries=8)
    patch(b, "cordgrass", PLANT["tall_grass"], 1.0, tries=16)
    water_patch(b, "seagrass", PLANT["seagrass_short"], 1)


@veg("oak_barrens")
def _(b):
    trees(b, "scrub_oaks", [("oak", 3), ("shrub_scrub_oak", 4), ("pine", 1)], noise=(0.25, 1, 6))
    patch(b, "blueberries", PLANT["berries_young"], 1.5, tries=16)
    patch(b, "lupines", fl("v_barrens", ("cornflower", 3), ("allium", 1), ("orange_tulip", 1)), 1.2, tries=24)
    patch(b, "dry", PLANT["dry_grass"], 2, tries=24)
    patch(b, "tall", PLANT["tall_grass"], 4, tries=40)
    grass(b, 3, "short_grass", tries=32)
    patch(b, "bracken", PLANT["fern"], 1, tries=16)


@veg("quaking_aspen_grove")
def _(b):
    trees(b, "aspens", [("aspen", 9), ("spruce", 1)], 24)
    trees(b, "understory", [("shrub_willow", 1), ("shrub_hazel", 1)], 1.5, under=True)
    patch(b, "tall_forbs", PLANT["tall_grass"], 4, tries=40)
    grass(b, 4, "grass_mix", tries=40)
    patch(b, "flowers", fl("v_aspen", ("cornflower", 2), ("allium", 2), ("poppy", 1), ("oxeye_daisy", 1)), 1.2, tries=20)
    patch(b, "ferns", PLANT["fern"], 1, tries=16)
    patch(b, "litter", PLANT["leaf_litter"], 3, tries=32)


@veg("black_spruce_muskeg")
def _(b):
    surface_pools(b, "pools", 0.48, scale=0.05, bed=MUD)
    trees(b, "spruce", [("black_spruce", 5), ("spruce_stunted", 4), ("larch", 2)], 8)
    trees(b, "labrador_tea", [("shrub_dwarf_birch", 1)], 1.5)
    patch(b, "sphagnum", PLANT["moss_carpet"], 4, tries=40)
    patch(b, "cranberry", PLANT["berries_young"], 1.5, tries=16)
    patch(b, "cottongrass", fl("v_muskeg_cotton", ("azure_bluet", 3)), 1, tries=16)
    patch(b, "pitcher_plants", fl("v_muskeg_pitcher", ("pitcher_plant", 1)), 0.2, tries=6)


@veg("grassy_gum_woodland")
def _(b):
    trees(b, "gums", [("eucalypt", 5), ("mallee_eucalypt", 1), ("eucalypt_tall", 1)], 5)
    patch(b, "kangaroo_grass", PLANT["tall_grass"], 6, tries=48)
    patch(b, "dry", PLANT["dry_grass"], 3, tries=32)
    grass(b, 3, "grass_mix", tries=32)
    trees(b, "wattles", [("shrub_protea", 1)], 1)
    patch(b, "everlastings", fl("v_grassy_gum", ("golden_dandelion", 2), ("oxeye_daisy", 1), ("allium", 1)), 0.8, tries=16)
    fallen_logs(b, "fallen", "stripped_birch_log", 0.3, mossy=False)


assert len([b for b in __import__("biomes").BIOMES if b.base != b.key]) == 81

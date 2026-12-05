"""
Convention ("c:") biome tags, shared by Fabric and NeoForge mods.

Mods that react to biomes without knowing them (ambient sound mods such as AmbientSounds
and Atmosfera, mob and structure mods, seasons mods) read these tags instead of biome
names. Vanilla's own tags (is_forest, is_taiga, ...) are kept in the biome records because
they change vanilla behaviour; the convention tags only describe the biome.

AmbientSounds matches its "#is_forest"-style entries as a substring of a biome's tag ids,
so "c:is_jungle" also selects its jungle sounds, "c:is_badlands" its mesa sounds, and so on.
"""
from __future__ import annotations

# ---- landscape sets (by biome key; a variant is listed by its own key) ----

DESERTS = {"hot_desert", "cold_desert", "coastal_desert", "puna_desert", "hamada", "takyr_clay_pan",
           "joshua_tree_woodland", "salt_flats", "gypsum_dunes", "alluvial_fan", "cactus_bajada", "desert_chaparral"}
BADLANDS = {"badlands", "painted_hills", "slot_canyons", "slickrock_domes", "hamada"}
SWAMPS = {"deepwater_swamp", "bottomland_hardwood_forest", "mangrove_forest", "nipa_palm_swamp", "freshwater_marsh",
          "reed_bed", "peat_bog", "string_bog", "fen", "alder_carr", "salt_marsh", "bofedal", "palsa_mire",
          "black_spruce_muskeg", "tussock_sedge_meadow", "flooded_grassland"}
PLAINS = {"tallgrass_prairie", "flint_hills_prairie", "mixed_grass_prairie", "prairie_potholes", "shortgrass_prairie",
          "sandhills_prairie", "wet_meadow", "tussock_sedge_meadow", "flooded_grassland", "palm_grassland",
          "subalpine_meadow", "cold_steppe", "saline_steppe", "warm_steppe", "succulent_karoo", "shrub_steppe",
          "basalt_scabland", "alpine_steppe", "kobresia_meadow", "lomas_fog_oasis", "renosterveld"}
SNOWY_PLAINS = {"high_arctic_tundra", "wet_sedge_tundra", "polar_desert", "polygon_ground"}
BEACHES = {"sandy_beach", "coastal_dune_field", "shingle_beach", "black_sand_beach", "salt_marsh", "tidal_mudflats"}
STONY_SHORES = {"shingle_beach", "black_sand_beach", "sea_cliffs", "chalk_cliffs"}
SHALLOW_SEAS = {"coral_reef", "coral_lagoon", "seagrass_meadow", "kelp_forest"}
ICY_SEAS = {"pack_ice", "ridged_multiyear_ice", "ice_shelf", "melt_pond_ice_shelf", "polar_sea", "polynya", "iceberg_sea"}
ICY = {"ice_sheet", "blue_ice_area", "ice_shelf", "melt_pond_ice_shelf", "pack_ice", "ridged_multiyear_ice",
       "alpine_glacier", "debris_covered_glacier"}
PEAKS = {"alpine_scree", "rock_glacier", "alpine_glacier", "debris_covered_glacier", "nunataks", "dry_valley",
         "alpine_tundra", "alpine_fellfield"}
SLOPES = {"subalpine_meadow", "avalanche_track", "subalpine_forest", "larch_stone_pine_forest",
          "mountain_hemlock_parkland", "alpine_steppe", "kobresia_meadow", "montane_chaparral",
          "bristlecone_pine_woodland", "montane_savanna", "afroalpine_moorland"}
PLATEAUS = {"puna_desert", "bofedal", "alpine_steppe", "kobresia_meadow"}
OLD_GROWTH = {"old_growth_redwood_grove", "old_growth_beech_forest", "giant_sequoia_grove", "kauri_forest",
              "redwood_rainforest"}
BIRCH = {"silver_birch_forest"}
FLORAL = {"fynbos", "renosterveld", "succulent_karoo", "kwongan_heath", "lomas_fog_oasis", "dehesa",
          "subalpine_meadow", "chalk_cliffs"}
SANDY = {"hot_desert", "coastal_desert", "sandy_beach", "coastal_dune_field", "gypsum_dunes", "sandhills_prairie",
         "kwongan_heath", "juniper_sand_heath", "longleaf_pine_flatwoods", "kerangas_heath_forest"}
WASTELAND = {"salt_flats", "gypsum_dunes", "painted_hills", "takyr_clay_pan", "polar_desert", "dry_valley",
             "basalt_plains", "geothermal_fields"}
DEAD = {"burned_taiga"}
LUSH = {"tropical_rainforest", "kerangas_heath_forest", "cloud_forest", "elfin_cloud_forest", "perhumid_rainforest",
        "mossy_maple_flats", "valdivian_rainforest", "kauri_forest", "kipuka_forest", "monsoon_forest", "bamboo_forest"}

CONIFEROUS = {"closed_cone_pine_forest", "longleaf_pine_flatwoods", "pinyon_juniper_woodland",
              "bristlecone_pine_woodland", "montane_conifer_forest", "giant_sequoia_grove", "juniper_sand_heath"}
DECIDUOUS = {"temperate_deciduous_forest", "old_growth_beech_forest", "hemiboreal_forest", "silver_birch_forest",
             "aspen_parkland", "quaking_aspen_grove", "riparian_forest", "bottomland_hardwood_forest", "alder_carr",
             "oak_savanna", "oak_barrens", "blue_oak_woodland", "mossy_maple_flats", "gambel_oak_scrub",
             "deepwater_swamp"}
JUNGLE_TREES = {"mangrove_forest", "nipa_palm_swamp", "kipuka_forest"}


def convention_tags(b) -> set[str]:
    """The c: tags (without the namespace) for one biome record."""
    k, t = b.key, b.tags
    out = {"is_overworld"}

    # climate
    if b.temp >= 0.95:
        out |= {"is_hot", "is_hot/overworld"}
    elif b.temp <= 0.3:
        out |= {"is_cold", "is_cold/overworld"}
    else:
        out |= {"is_temperate", "is_temperate/overworld"}
    if b.downfall >= 0.85:
        out |= {"is_wet", "is_wet/overworld"}
    elif b.downfall <= 0.25 or not b.precip:
        out |= {"is_dry", "is_dry/overworld"}
    if b.temp < 0.15 and not b.ocean:
        out.add("is_snowy")

    # vegetation amount
    forest = "is_forest" in t
    if ("is_jungle" in t) or (forest and b.downfall >= 0.7):
        out |= {"is_dense_vegetation", "is_dense_vegetation/overworld"}
    elif not forest and (b.group in (4, 7, 10) or b.downfall <= 0.25 or k in BADLANDS or k in WASTELAND
                         or k in PEAKS or k in ICY):
        out |= {"is_sparse_vegetation", "is_sparse_vegetation/overworld"}

    # tree types
    if "is_taiga" in t or k in CONIFEROUS:
        out.add("is_coniferous_tree")
    if k in DECIDUOUS:
        out.add("is_deciduous_tree")
    if "is_jungle" in t or k in JUNGLE_TREES:
        out.add("is_jungle_tree")
    if "is_savanna" in t:
        out.add("is_savanna_tree")

    # landscape types, mirroring vanilla's tags where the biome carries them
    for tag in ("is_forest", "is_taiga", "is_jungle", "is_savanna", "is_badlands", "is_beach", "is_ocean",
                "is_mountain", "is_hill"):
        if tag in t:
            out.add(tag)
    sets = [(DESERTS, "is_desert"), (BADLANDS, "is_badlands"), (SWAMPS, "is_swamp"), (PLAINS, "is_plains"),
            (SNOWY_PLAINS, "is_snowy_plains"), (BEACHES, "is_beach"), (STONY_SHORES, "is_stony_shores"),
            (SHALLOW_SEAS, "is_shallow_ocean"), (ICY, "is_icy"), (PEAKS, "is_mountain/peak"),
            (SLOPES, "is_mountain/slope"), (PLATEAUS, "is_plateau"), (OLD_GROWTH, "is_old_growth"),
            (BIRCH, "is_birch_forest"), (FLORAL, "is_floral"), (SANDY, "is_sandy"), (WASTELAND, "is_wasteland"),
            (DEAD, "is_dead"), (LUSH, "is_lush")]
    for keys, tag in sets:
        if k in keys:
            out.add(tag)
    if "is_mountain/peak" in out or "is_mountain/slope" in out:
        out.add("is_mountain")
    if b.ocean:
        out.add("is_aquatic")
        if k in ICY_SEAS:
            out.add("is_aquatic_icy")
    if k in SNOWY_PLAINS or k in ICY:
        out.add("is_snowy")
    return out


def all_convention_tags(biome_list) -> dict[str, list[str]]:
    groups: dict[str, list[str]] = {}
    for b in biome_list:
        for tag in sorted(convention_tags(b)):
            groups.setdefault(tag, []).append(b.id)
    return groups

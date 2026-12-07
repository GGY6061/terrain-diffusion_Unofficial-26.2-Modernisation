"""
Flora library: trees, shrubs, ground plants and other decorations built only
from vanilla blocks. Every tree is modelled on a real species or growth
form; the comment on each entry names the plant it imitates.

Leaf colour of oak / jungle / acacia / dark-oak / mangrove leaves and vines
follows the biome's foliage colour, so the same block can read as a
silver-grey sclerophyll in a shrubland and as a deep glossy green in a
rainforest. Spruce and birch leaves have fixed colours.
"""
from __future__ import annotations

from wg import (REG, S, log, leaves, simple, weighted, provider, facing4, uniform, biased, wlist,
                p_tag, p_blocks, p_all, p_any, p_not, p_survive, p_solid, p_fluids, P_AIR, P_TRUE,
                IN_SQUARE, BIOME, count, rarity, heightmap, water_depth, offset_spread, filt,
                noise_threshold_count, density, inline, td, mc)

# Feature generation steps (GenerationStep.Decoration order)
RAW, LAKES, LOCAL, UG_STRUCT, SURF_STRUCT, STRONGHOLDS, ORES, UG_DECOR, SPRINGS, VEG, TOP = range(11)

SOIL_TAG = td("tree_soil")            # block tag written by the generator
ROCK_BASE_TAG = td("boulder_base")

# ---------------------------------------------------------------------------
# Trunk / foliage placers and feature sizes
# ---------------------------------------------------------------------------

def straight(base, a=0, b=0):
    return {"type": "minecraft:straight_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}


def forking(base, a=0, b=0):
    return {"type": "minecraft:forking_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}


def giant(base, a=0, b=0):
    return {"type": "minecraft:giant_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}


def mega_jungle(base, a=0, b=0):
    return {"type": "minecraft:mega_jungle_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}


def dark_oak_tp(base, a=0, b=0):
    return {"type": "minecraft:dark_oak_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}


def fancy_tp(base, a=0, b=0):
    return {"type": "minecraft:fancy_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b}


def bending(base, a, b, bend_lo, bend_hi, min_leaves=3):
    return {"type": "minecraft:bending_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": b,
            "bend_length": uniform(bend_lo, bend_hi), "min_height_for_leaves": min_leaves}


def cherry_tp(base, a, branches=(1, 3), length=(2, 4)):
    return {"type": "minecraft:cherry_trunk_placer", "base_height": base, "height_rand_a": a, "height_rand_b": 0,
            "branch_count": wlist(*[(n, 1) for n in range(branches[0], branches[1] + 1)]),
            "branch_horizontal_length": uniform(*length),
            "branch_start_offset_from_top": {"min_inclusive": -4, "max_inclusive": -3},
            "branch_end_offset_from_top": uniform(-1, 0)}


def blob(r, h, off=0):
    return {"type": "minecraft:blob_foliage_placer", "radius": r, "offset": off, "height": h}


def spruce_fp(r_lo, r_hi, off_lo=0, off_hi=2, th_lo=1, th_hi=2):
    return {"type": "minecraft:spruce_foliage_placer", "radius": uniform(r_lo, r_hi),
            "offset": uniform(off_lo, off_hi), "trunk_height": uniform(th_lo, th_hi)}


def pine_fp(r, h_lo, h_hi, off=1):
    return {"type": "minecraft:pine_foliage_placer", "radius": r, "offset": off, "height": uniform(h_lo, h_hi)}


def acacia_fp(r, off=0):
    return {"type": "minecraft:acacia_foliage_placer", "radius": r, "offset": off}


def bush_fp(r, h, off=1):
    return {"type": "minecraft:bush_foliage_placer", "radius": r, "offset": off, "height": h}


def fancy_fp(r, h, off):
    return {"type": "minecraft:fancy_foliage_placer", "radius": r, "offset": off, "height": h}


def jungle_fp(r, h, off=0):
    return {"type": "minecraft:jungle_foliage_placer", "radius": r, "offset": off, "height": h}


def mega_pine_fp(c_lo, c_hi, r=0, off=0):
    return {"type": "minecraft:mega_pine_foliage_placer", "radius": r, "offset": off, "crown_height": uniform(c_lo, c_hi)}


def dark_oak_fp(r=0, off=0):
    return {"type": "minecraft:dark_oak_foliage_placer", "radius": r, "offset": off}


def spread_fp(r, fh, attempts, off=0):
    return {"type": "minecraft:random_spread_foliage_placer", "radius": r, "offset": off,
            "foliage_height": fh, "leaf_placement_attempts": attempts}


def cherry_fp(r, h, hang=0.17, hang_ext=0.33, wide_hole=0.25, corner=0.25):
    return {"type": "minecraft:cherry_foliage_placer", "radius": r, "offset": 0, "height": h,
            "wide_bottom_layer_hole_chance": wide_hole, "corner_hole_chance": corner,
            "hanging_leaves_chance": hang, "hanging_leaves_extension_chance": hang_ext}


def two_layers(limit=1, lower=0, upper=1):
    return {"type": "minecraft:two_layers_feature_size", "limit": limit, "lower_size": lower, "upper_size": upper}


def three_layers(limit=1, upper_limit=1, lower=0, middle=1, upper=1):
    return {"type": "minecraft:three_layers_feature_size", "limit": limit, "upper_limit": upper_limit,
            "lower_size": lower, "middle_size": middle, "upper_size": upper}

# ---------------------------------------------------------------------------
# Tree decorators
# ---------------------------------------------------------------------------

def d_vine_trunk():
    return {"type": "minecraft:trunk_vine"}


def d_vine_leaves(p):
    return {"type": "minecraft:leave_vine", "probability": p}


def d_cocoa(p):
    return {"type": "minecraft:cocoa", "probability": p}


def d_beehive(p):
    return {"type": "minecraft:beehive", "probability": p}


def d_hanging_moss(leaves_p=0.15, trunk_p=0.4, ground_p=0.0):
    """Pale hanging moss reads as Spanish moss / old-man's-beard lichen."""
    return {"type": "minecraft:pale_moss", "leaves_probability": leaves_p, "trunk_probability": trunk_p,
            "ground_probability": ground_p}


def d_ground(state_provider):
    return {"type": "minecraft:alter_ground", "provider": {
        "type": "minecraft:rule_based_state_provider",
        "rules": [{"if_true": p_tag("beneath_tree_podzol_replaceable"), "then": state_provider}]}}


LEAF_LITTER = facing4("leaf_litter", "segment_amount", (1, 2, 3))


def d_litter():
    return {"type": "minecraft:place_on_ground", "block_state_provider": LEAF_LITTER}


def d_logs(state_provider, p, directions=("up",)):
    return {"type": "minecraft:attached_to_logs", "block_provider": state_provider,
            "directions": list(directions), "probability": p}


BELOW_TRUNK = {"type": "minecraft:rule_based_state_provider", "rules": [
    {"if_true": p_not(p_tag("cannot_replace_below_tree_trunk")), "then": simple(S("dirt"))}]}

# ---------------------------------------------------------------------------
# Tree / shrub library
# ---------------------------------------------------------------------------

TREES: dict[str, str] = {}     # name -> placed feature id (with soil check)
TREE_BLOCKS: dict[str, tuple[str, str]] = {}   # name -> (trunk block, leaf block), for ground decorations


def tree(name, trunk, leaf, trunk_placer, foliage_placer, size=None, decorators=(), ignore_vines=True,
         root_placer=None, soil_check=True):
    cfg = {
        "below_trunk_provider": BELOW_TRUNK,
        "decorators": list(decorators),
        "foliage_placer": foliage_placer,
        "foliage_provider": provider(leaf),
        "ignore_vines": ignore_vines,
        "minimum_size": size or two_layers(),
        "trunk_placer": trunk_placer,
        "trunk_provider": provider(trunk),
    }
    if root_placer:
        cfg["root_placer"] = root_placer
    TREE_BLOCKS[name] = (trunk["Name"], leaf["Name"])
    cf = REG.cf("tree/" + name, "tree", cfg)
    # without a soil check (mangroves rooting in water) a stem must at least never stand on a
    # crown or trunk, or a tree placed on a leaf-seeing heightmap grows out of another tree
    placement = [filt(p_tag(SOIL_TAG, (0, -1, 0)))] if soil_check else \
        [filt(p_all(p_not(p_tag("leaves", (0, -1, 0))), p_not(p_tag("logs", (0, -1, 0)))))]
    TREES[name] = REG.pf("tree/" + name, cf, placement)
    return TREES[name]


L = leaves  # alias
OAK, BIRCH, SPRUCE, JUNGLE, ACACIA, DARK_OAK, MANGROVE, PALE_OAK = (
    "oak", "birch", "spruce", "jungle", "acacia", "dark_oak", "mangrove", "pale_oak")


def build_trees():
    # ---------------- Conifers ----------------
    # Norway / white spruce
    tree("spruce", log("spruce_log"), L("spruce_leaves"), straight(7, 4, 2), spruce_fp(2, 3, 0, 2, 1, 2),
         two_layers(2, 0, 2))
    tree("spruce_tall", log("spruce_log"), L("spruce_leaves"), straight(12, 6, 2), spruce_fp(2, 3, 0, 1, 2, 4),
         two_layers(2, 0, 2))
    # black spruce: very narrow spire
    tree("black_spruce", log("spruce_log"), L("spruce_leaves"), straight(6, 5, 0), spruce_fp(1, 1, 0, 1, 1, 3),
         two_layers(2, 0, 1))
    # stunted spruce at the tree line / on bogs
    tree("spruce_stunted", log("spruce_log"), L("spruce_leaves"), straight(3, 2, 1), spruce_fp(1, 1, 0, 0, 0, 1),
         two_layers(1, 0, 1))
    # subalpine fir: dense narrow cone reaching the ground
    tree("subalpine_fir", log("spruce_log"), L("spruce_leaves"), straight(8, 5, 1), spruce_fp(1, 2, 0, 1, 0, 1),
         two_layers(2, 0, 1))
    # Scots / lodgepole pine: long bare bole, small crown
    tree("pine", log("spruce_log"), L("spruce_leaves"), straight(10, 5, 2), pine_fp(1, 3, 4), two_layers(2, 0, 2))
    tree("pine_twisted", log("spruce_log"), L("spruce_leaves"), bending(6, 3, 0, 1, 2, 4), spread_fp(2, 2, 35),
         two_layers(1, 0, 1))
    # ponderosa / Jeffrey pine: open irregular crown on a tall straight trunk
    tree("ponderosa", log("spruce_log"), L("spruce_leaves"), straight(12, 6, 3), spread_fp(3, 3, 55, 0),
         two_layers(2, 0, 2), decorators=[d_ground(simple(S("coarse_dirt")))])
    # Douglas fir / western hemlock
    tree("douglas_fir", log("spruce_log"), L("spruce_leaves"), giant(16, 4, 10), mega_pine_fp(6, 11),
         two_layers(1, 1, 2), decorators=[d_ground(simple(S("podzol", snowy=False)))])
    tree("hemlock", log("spruce_log"), L("spruce_leaves"), straight(14, 6, 4), spruce_fp(2, 3, 0, 1, 3, 6),
         two_layers(2, 0, 2))
    # Sitka spruce giant (perhumid rainforest emergent)
    tree("sitka_spruce", log("spruce_log"), L("spruce_leaves"), giant(20, 6, 14), mega_pine_fp(12, 17),
         two_layers(1, 1, 2), decorators=[d_ground(simple(S("podzol", snowy=False)))], ignore_vines=True)
    # Western red cedar: buttressed reddish trunk, broad drooping crown
    tree("red_cedar", log("mangrove_log"), L("spruce_leaves"), giant(14, 4, 8), mega_pine_fp(9, 14, 1),
         two_layers(1, 1, 2), decorators=[d_ground(simple(S("podzol", snowy=False)))])
    # Coast redwood: tall red-barked giants
    tree("redwood", log("mangrove_log"), L("spruce_leaves"), giant(30, 10, 14), mega_pine_fp(14, 20),
         two_layers(1, 1, 2), decorators=[d_ground(simple(S("podzol", snowy=False))), d_litter()])
    tree("redwood_young", log("mangrove_log"), L("spruce_leaves"), straight(14, 6, 2), spruce_fp(2, 3, 0, 1, 3, 6),
         two_layers(2, 0, 2))
    # Utah juniper: short, gnarled, shaggy bark
    tree("juniper", log("oak_log"), L("spruce_leaves"), bending(2, 1, 0, 1, 2, 1), spread_fp(2, 2, 28),
         two_layers(1, 0, 1))
    # pinyon pine: small rounded crown
    tree("pinyon", log("spruce_log"), L("spruce_leaves"), straight(3, 2, 0), blob(2, 2), two_layers(1, 0, 1))
    # krummholz: wind-flattened dwarf conifer mats
    tree("krummholz", log("spruce_log"), L("spruce_leaves"), straight(1, 0, 0), bush_fp(2, 1, 0),
         two_layers(0, 0, 0))
    # bald cypress draped in Spanish moss
    tree("bald_cypress", log("spruce_log"), L("oak_leaves"), straight(10, 5, 2), spread_fp(3, 3, 60),
         two_layers(2, 0, 2), decorators=[d_hanging_moss(0.25, 0.3, 0.0)], ignore_vines=True)
    # podocarp emergent (rimu / kahikatea) in warm-temperate rainforest
    tree("podocarp", log("jungle_log"), L("spruce_leaves"), straight(16, 6, 3), spread_fp(3, 4, 60),
         two_layers(2, 0, 2), decorators=[d_vine_trunk()], ignore_vines=True)

    # ---------------- Temperate broadleaf ----------------
    tree("oak", log("oak_log"), L("oak_leaves"), straight(5, 3, 0), blob(2, 3), two_layers(1, 0, 1),
         decorators=[d_litter(), d_beehive(0.005)])
    tree("oak_big", log("oak_log"), L("oak_leaves"), fancy_tp(5, 9, 0), fancy_fp(2, 4, 4), two_layers(0, 0, 0),
         decorators=[d_litter(), d_beehive(0.005)])
    # European / American beech: smooth grey bark, dense dome
    tree("beech", log("pale_oak_log"), L("oak_leaves"), straight(7, 4, 0), blob(3, 4), two_layers(1, 0, 1),
         decorators=[d_litter()])
    # sugar maple / sycamore
    tree("maple", log("oak_log"), L("dark_oak_leaves"), straight(7, 4, 1), blob(3, 3), two_layers(1, 0, 1),
         decorators=[d_litter()])
    tree("birch", log("birch_log"), L("birch_leaves"), straight(6, 3, 0), blob(2, 3), two_layers(1, 0, 1),
         decorators=[d_litter()])
    tree("birch_tall", log("birch_log"), L("birch_leaves"), straight(9, 5, 0), blob(2, 3), two_layers(1, 0, 1))
    tree("aspen", log("birch_log"), L("birch_leaves"), straight(8, 4, 1), blob(2, 2, 1), two_layers(1, 0, 1))
    tree("hornbeam", log("pale_oak_log"), L("oak_leaves"), straight(5, 2, 0), blob(2, 3), two_layers(1, 0, 1),
         decorators=[d_litter()])
    # willow with weeping vines
    tree("willow", log("oak_log"), L("oak_leaves"), bending(4, 2, 0, 1, 2, 3), blob(3, 3), two_layers(1, 0, 1),
         decorators=[d_vine_leaves(0.45)], ignore_vines=True)
    # Fremont / eastern cottonwood
    tree("cottonwood", log("oak_log"), L("oak_leaves"), fancy_tp(7, 9, 0), fancy_fp(3, 4, 4), two_layers(0, 0, 0),
         decorators=[d_litter()])
    # sycamore / alder for riparian strips
    tree("alder", log("birch_log"), L("dark_oak_leaves"), straight(6, 3, 0), blob(2, 3), two_layers(1, 0, 1))

    # ---------------- Evergreen broadleaf / subtropical ----------------
    # southern live oak: low, massive, spreading, with Spanish moss
    tree("live_oak", log("oak_log"), L("dark_oak_leaves"), dark_oak_tp(4, 2, 1), dark_oak_fp(),
         three_layers(1, 1, 0, 1, 2), decorators=[d_hanging_moss(0.18, 0.2, 0.0)], ignore_vines=True)
    # laurel / camphor / magnolia: glossy evergreen
    tree("laurel", log("oak_log"), L("jungle_leaves"), straight(6, 3, 1), blob(3, 3), two_layers(1, 0, 1),
         decorators=[d_vine_trunk()], ignore_vines=True)
    tree("laurel_big", log("oak_log"), L("jungle_leaves"), fancy_tp(6, 8, 0), fancy_fp(3, 4, 4), two_layers(0, 0, 0),
         decorators=[d_vine_trunk()], ignore_vines=True)
    # southern beech (Nothofagus) - small dark leaves, gnarled
    tree("southern_beech", log("dark_oak_log"), L("dark_oak_leaves"), bending(8, 4, 0, 1, 3, 5), spread_fp(3, 3, 70),
         two_layers(1, 0, 1), decorators=[d_vine_trunk(), d_hanging_moss(0.08, 0.3, 0.0)], ignore_vines=True)
    # tree fern (Dicksonia / Cyathea): fibrous trunk, flat frond crown
    tree("tree_fern", log("dark_oak_log"), L("jungle_leaves"), straight(3, 3, 0), acacia_fp(2, 0),
         two_layers(1, 0, 1), decorators=[d_vine_trunk()], ignore_vines=True)
    # montane cloud-forest tree: twisted, moss- and lichen-laden
    tree("cloud_tree", log("jungle_log"), L("jungle_leaves"), bending(5, 3, 0, 1, 3, 4), spread_fp(3, 3, 65),
         two_layers(1, 0, 1), decorators=[d_vine_trunk(), d_vine_leaves(0.2), d_hanging_moss(0.2, 0.5, 0.1)],
         ignore_vines=True)
    tree("cloud_tree_tall", log("jungle_log"), L("jungle_leaves"), straight(10, 5, 1), blob(3, 3),
         two_layers(1, 0, 1), decorators=[d_vine_trunk(), d_hanging_moss(0.15, 0.4, 0.0)], ignore_vines=True)
    # eucalyptus with pale smooth bark (mallee is multi-stemmed: placed in clusters)
    tree("mallee_eucalypt", log("stripped_birch_log"), L("acacia_leaves"), forking(3, 2, 1), spread_fp(2, 2, 30),
         two_layers(1, 0, 1))
    tree("eucalypt", log("stripped_birch_log"), L("acacia_leaves"), straight(11, 6, 2), spread_fp(3, 3, 55),
         two_layers(2, 0, 2))

    # ---------------- Tropical ----------------
    tree("kapok", log("jungle_log"), L("jungle_leaves"), mega_jungle(22, 4, 14), jungle_fp(3, 2),
         two_layers(1, 1, 2), decorators=[d_vine_trunk(), d_vine_leaves(0.25), d_cocoa(0.15)], ignore_vines=True)
    tree("rainforest_tree", log("jungle_log"), L("jungle_leaves"), straight(8, 8, 2), blob(2, 3),
         two_layers(1, 0, 1), decorators=[d_vine_trunk(), d_vine_leaves(0.25), d_cocoa(0.2)], ignore_vines=True)
    tree("rainforest_understory", log("jungle_log"), L("jungle_leaves"), straight(4, 3, 0), blob(2, 2),
         two_layers(1, 0, 1), decorators=[d_vine_trunk()], ignore_vines=True)
    tree("palm", log("jungle_log"), L("jungle_leaves"), straight(7, 5, 0), acacia_fp(2, 0), two_layers(1, 0, 1))
    # teak / sal: tall deciduous monsoon trees with large leaves
    tree("teak", log("oak_log"), L("jungle_leaves"), fancy_tp(7, 7, 0), fancy_fp(3, 4, 4), two_layers(0, 0, 0),
         decorators=[d_litter()])
    tree("sal", log("dark_oak_log"), L("jungle_leaves"), straight(10, 5, 1), blob(3, 3), two_layers(1, 0, 1),
         decorators=[d_litter()])
    # umbrella-thorn acacia
    tree("acacia", log("acacia_log"), L("acacia_leaves"), forking(5, 2, 2), acacia_fp(2), two_layers(1, 0, 2))
    tree("acacia_wide", log("acacia_log"), L("acacia_leaves"), forking(4, 2, 1), acacia_fp(3), two_layers(1, 0, 2))
    # miombo / mopane woodland
    tree("miombo", log("acacia_log"), L("jungle_leaves"), forking(6, 3, 2), acacia_fp(3), two_layers(1, 0, 2))
    # baobab: short massive trunk, small crown
    tree("baobab", log("acacia_log"), L("acacia_leaves"), giant(6, 2, 2), acacia_fp(3), two_layers(1, 1, 2))
    tree("mangrove", log("mangrove_log"), L("mangrove_leaves"), straight(5, 3, 0), blob(2, 3), soil_check=False)

    # ---------------- Shrubs (trunk + bush foliage) ----------------
    tree("shrub_scrub_oak", log("oak_log"), L("oak_leaves"), straight(1, 1, 0), bush_fp(2, 2, 1), two_layers(0, 0, 0))
    tree("shrub_chamise", log("dark_oak_log"), L("dark_oak_leaves"), straight(1, 0, 0), bush_fp(1, 1, 0),
         two_layers(0, 0, 0))
    tree("shrub_manzanita", log("stripped_mangrove_log"), L("oak_leaves"), bending(2, 1, 0, 1, 1, 1),
         spread_fp(2, 2, 26), two_layers(0, 0, 0))
    tree("shrub_ceanothus", log("oak_log"), L("flowering_azalea_leaves"), straight(1, 0, 0), bush_fp(2, 1, 0),
         two_layers(0, 0, 0))
    tree("shrub_protea", log("oak_log"), L("oak_leaves"), straight(1, 0, 0), bush_fp(1, 2, 1), two_layers(0, 0, 0))
    tree("shrub_thorn", log("acacia_log"), L("acacia_leaves"), straight(1, 1, 0), bush_fp(2, 1, 0),
         two_layers(0, 0, 0))
    tree("shrub_jungle", log("jungle_log"), L("jungle_leaves"), straight(1, 0, 0), bush_fp(2, 2, 1),
         two_layers(0, 0, 0))
    tree("shrub_willow", log("oak_log"), L("oak_leaves"), straight(1, 0, 0), bush_fp(1, 1, 0), two_layers(0, 0, 0))
    tree("shrub_dwarf_birch", log("birch_log"), L("birch_leaves"), straight(1, 0, 0), bush_fp(1, 1, 0),
         two_layers(0, 0, 0))
    tree("shrub_juniper", log("spruce_log"), L("spruce_leaves"), straight(1, 0, 0), bush_fp(1, 1, 0),
         two_layers(0, 0, 0))
    tree("shrub_laurel", log("oak_log"), L("jungle_leaves"), straight(1, 1, 0), bush_fp(2, 2, 1), two_layers(0, 0, 0))
    tree("shrub_rhododendron", log("oak_log"), L("flowering_azalea_leaves"), straight(1, 1, 0), bush_fp(2, 2, 1),
         two_layers(0, 0, 0))
    tree("shrub_mangrove", log("mangrove_log"), L("mangrove_leaves"), straight(1, 0, 0), bush_fp(2, 1, 0),
         two_layers(0, 0, 0), soil_check=False)


def vanilla_tree(vanilla_placed: str, name: str) -> str:
    TREES[name] = mc(vanilla_placed)
    REG.vanilla(TREES[name])
    return TREES[name]


# ---------------------------------------------------------------------------
# Plant configured features (shared)
# ---------------------------------------------------------------------------

def simple_block(name, prov) -> str:
    return REG.cf("plant/" + name, "simple_block", {"to_place": provider(prov)})


def column(name, layers, allowed=None) -> str:
    return REG.cf("plant/" + name, "block_column", {
        "allowed_placement": allowed or P_AIR, "direction": "up", "prioritize_tip": False,
        "layers": [{"height": h, "provider": provider(p)} for h, p in layers]})


PLANT: dict[str, str] = {}


def build_plants():
    P = PLANT
    P["short_grass"] = simple_block("short_grass", S("short_grass"))
    P["tall_grass"] = simple_block("tall_grass", S("tall_grass", half="lower"))
    P["fern"] = simple_block("fern", S("fern"))
    P["large_fern"] = simple_block("large_fern", S("large_fern", half="lower"))
    P["grass_mix"] = simple_block("grass_mix", [(S("short_grass"), 4), (S("tall_grass", half="lower"), 1)])
    P["dry_grass"] = simple_block("dry_grass", [(S("short_dry_grass"), 3), (S("tall_dry_grass"), 2)])
    P["dry_grass_short"] = simple_block("dry_grass_short", S("short_dry_grass"))
    P["dry_grass_tall"] = simple_block("dry_grass_tall", S("tall_dry_grass"))
    P["bush"] = simple_block("bush", S("bush"))
    P["firefly_bush"] = simple_block("firefly_bush", S("firefly_bush"))
    P["dead_bush"] = simple_block("dead_bush", S("dead_bush"))
    P["leaf_litter"] = simple_block("leaf_litter", LEAF_LITTER)
    P["wildflowers"] = simple_block("wildflowers", facing4("wildflowers", "flower_amount"))
    P["pink_petals"] = simple_block("pink_petals", facing4("pink_petals", "flower_amount"))
    P["moss_carpet"] = simple_block("moss_carpet", S("moss_carpet"))
    P["pale_moss_carpet"] = simple_block("pale_moss_carpet", S("pale_moss_carpet", bottom=True, north="none",
                                                                 east="none", south="none", west="none"))
    P["azalea"] = simple_block("azalea", S("azalea"))
    P["flowering_azalea"] = simple_block("flowering_azalea", S("flowering_azalea"))
    P["heather"] = simple_block("heather", [(S("flowering_azalea"), 3), (S("azalea"), 1)])
    P["berries"] = simple_block("berries", S("sweet_berry_bush", age=3))
    P["berries_young"] = simple_block("berries_young", [(S("sweet_berry_bush", age=1), 2), (S("sweet_berry_bush", age=2), 1)])
    P["lily_pad"] = simple_block("lily_pad", S("lily_pad"))
    P["brown_mushroom"] = simple_block("brown_mushroom", S("brown_mushroom"))
    P["red_mushroom"] = simple_block("red_mushroom", S("red_mushroom"))
    P["mushrooms"] = simple_block("mushrooms", [(S("brown_mushroom"), 3), (S("red_mushroom"), 1)])
    P["sunflower"] = simple_block("sunflower", S("sunflower", half="lower"))
    P["golden_dandelion"] = simple_block("golden_dandelion", S("golden_dandelion"))
    P["sugar_cane"] = column("reeds", [(biased(2, 4), S("sugar_cane", age=0))])
    P["papyrus"] = column("papyrus", [(biased(2, 3), S("sugar_cane", age=0))])
    P["cactus"] = column("cactus", [(biased(1, 3), S("cactus", age=0)),
                                     (wlist((0, 3), (1, 1)), S("cactus_flower"))])
    P["saguaro"] = column("saguaro", [(uniform(3, 6), S("cactus", age=0)),
                                       (wlist((0, 2), (1, 1)), S("cactus_flower"))])
    P["cholla"] = column("cholla", [(uniform(1, 2), S("cactus", age=0))])
    P["bamboo"] = REG.cf("plant/bamboo", "bamboo", {"probability": 0.2})
    P["seagrass_short"] = REG.cf("plant/seagrass_short", "seagrass", {"probability": 0.3})
    P["seagrass_tall"] = REG.cf("plant/seagrass_tall", "seagrass", {"probability": 0.8})
    P["kelp"] = REG.cf("plant/kelp", "kelp", {})
    P["sea_pickle"] = REG.cf("plant/sea_pickle", "sea_pickle", {"count": 20})
    P["big_dripleaf"] = simple_block("big_dripleaf", S("big_dripleaf", facing="north", tilt="none", waterlogged=False))
    P["small_dripleaf"] = simple_block("small_dripleaf", S("small_dripleaf", facing="north", half="lower",
                                                           waterlogged=False))
    P["vines"] = REG.cf("plant/vines", "vines", {})
    P["snow_layer"] = simple_block("snow_layer", [(S("snow", layers=1), 3), (S("snow", layers=2), 1)])
    P["mangrove_propagule"] = simple_block("mangrove_propagule", S("mangrove_propagule", age=4, hanging=False,
                                                                   stage=0, waterlogged=True))


def flowers(name, pairs) -> str:
    """Register a weighted flower mix (configured feature)."""
    return simple_block("flowers_" + name, [(S(f, half="lower") if f in DOUBLE else S(f), w) for f, w in pairs])


DOUBLE = {"sunflower", "lilac", "rose_bush", "peony", "tall_grass", "large_fern", "pitcher_plant", "tall_seagrass"}


# ---------------------------------------------------------------------------
# Per-biome placement helpers
# ---------------------------------------------------------------------------

class FeatureSink:
    """Collects placed feature ids per generation step for one biome."""

    def __init__(self, bid: str):
        self.bid = bid
        self.id = bid
        self.sink = self
        self.steps: list[list[str]] = [[] for _ in range(11)]
        self.tree_mix: list[tuple[str, float]] = []   # (tree name, expected attempts per chunk)

    def add(self, step: int, pid: str):
        self.steps[step].append(pid)


def patch(b: FeatureSink, label: str, cf: str, avg=None, tries=32, xz=7, y=3, hm="WORLD_SURFACE_WG",
          pred=None, noise=None, step=VEG):
    """Scattered patch of a plant: `avg` patches per chunk, `tries` placements each.

    Ground plants must stand on a solid block: carpets (moss, lichen) and snow layers would
    otherwise settle on top of grass and flowers placed earlier and float in the air.
    `pred=P_TRUE` marks climbers (vines) that attach sideways and skip that check."""
    head = density(avg) if noise is None else [noise_threshold_count(*noise)]
    if pred is P_TRUE:
        pr = P_AIR
    elif pred is None:
        pr = p_all(P_AIR, p_solid((0, -1, 0)))
    else:
        pr = p_all(P_AIR, p_solid((0, -1, 0)), pred)
    pid = REG.pf(f"{b.bid}/{label}", cf, head + [IN_SQUARE, heightmap(hm), BIOME, count(tries),
                                                 offset_spread(xz, y), filt(pr)])
    b.add(step, pid)
    return pid


def water_patch(b: FeatureSink, label: str, cf: str, avg, tries=24, xz=6, y=2, surface_plant=False, step=VEG):
    """Plants on/in shallow water (lily pads, seagrass in pools)."""
    if surface_plant:
        pr = p_all(P_AIR, p_fluids("water", (0, -1, 0)))
        hm = "WORLD_SURFACE_WG"
    else:
        pr = p_fluids("water")
        hm = "OCEAN_FLOOR_WG"
    pid = REG.pf(f"{b.bid}/{label}", cf, density(avg) + [IN_SQUARE, heightmap(hm), BIOME, count(tries),
                                                          offset_spread(xz, y), filt(pr)])
    b.add(step, pid)
    return pid


def trees(b: FeatureSink, label: str, entries, avg=None, noise=None, max_water=0, step=VEG, under=False):
    """Weighted tree mix. entries: list of (tree name or placed id, weight).

    During decoration the final heightmaps already see leaves placed earlier, so a tree
    positioned with OCEAN_FLOOR fails wherever a crown covers the ground: canopy trees fill
    gaps and stop when the canopy closes. `under=True` positions on the worldgen heightmap
    (the bare ground, not updated during decoration) so understory shrubs, tree ferns and
    saplings grow beneath the canopy; they still need open air at the stem base."""
    feats = []
    est = avg if avg is not None else (noise[1] + noise[2]) / 2.0
    tot = float(sum(w for _, w in entries)) or 1.0
    for name, w in entries:
        b.sink.tree_mix.append((name, est * w / tot))
    for name, w in entries:
        pid = TREES.get(name, name)
        feats.append({"data": pid, "weight": int(w)})
    sel = REG.cf(f"{b.bid}/{label}", "weighted_random_selector", {"features": feats})
    head = density(avg) if noise is None else [noise_threshold_count(*noise)]
    pos = [heightmap("OCEAN_FLOOR_WG"), filt(P_AIR)] if under else [heightmap("OCEAN_FLOOR")]
    pid = REG.pf(f"{b.bid}/{label}", sel, head + [IN_SQUARE, water_depth(max_water)] + pos + [BIOME])
    b.add(step, pid)
    return pid


def tree_clusters(b: FeatureSink, label: str, tree_name: str, avg, per_cluster=(2, 4), spread=2, noise=None):
    """Multi-stemmed clumps (mallee, willow thickets, krummholz islands).

    The clump centre needs open ground (OCEAN_FLOOR), but its stems are positioned on the
    worldgen heightmap so they grow through each other's crowns instead of failing on them."""
    head = density(avg) if noise is None else [noise_threshold_count(*noise)]
    est = avg if avg is not None else (noise[1] + noise[2]) / 2.0
    b.sink.tree_mix.append((tree_name, est * (per_cluster[0] + per_cluster[1]) / 2.0))
    pid = REG.pf(f"{b.bid}/{label}", td("tree/" + tree_name),
                 head + [IN_SQUARE, water_depth(0), heightmap("OCEAN_FLOOR"), BIOME,
                         count(uniform(*per_cluster)), offset_spread(spread, 0),
                         heightmap("OCEAN_FLOOR_WG"), filt(p_all(P_AIR, p_tag(SOIL_TAG, (0, -1, 0))))])
    b.add(VEG, pid)
    return pid


def boulders(b: FeatureSink, label: str, state, avg, step=LOCAL):
    cf = REG.cf(f"{b.bid}/{label}", "block_blob", {"can_place_on": p_tag(ROCK_BASE_TAG), "state": state})
    pid = REG.pf(f"{b.bid}/{label}", cf, density(avg) + [IN_SQUARE, heightmap("MOTION_BLOCKING"), BIOME])
    b.add(step, pid)
    return pid


def stones(b: FeatureSink, label: str, prov, avg, tries=6, xz=5):
    """Single loose stones / cobbles lying on the ground."""
    cf = REG.cf(f"{b.bid}/{label}", "simple_block", {"to_place": provider(prov)})
    return patch(b, label, cf, avg, tries=tries, xz=xz, y=1, pred=p_solid((0, -1, 0)))


def fallen_logs(b: FeatureSink, label: str, log_block: str, avg, length=(5, 9), mossy=True, fungi=True):
    log_dec = []
    if mossy:
        log_dec.append(d_logs(simple(S("moss_carpet")), 0.35))
    if fungi:
        log_dec.append(d_logs(weighted((S("brown_mushroom"), 2), (S("red_mushroom"), 1)), 0.08))
    cf = REG.cf(f"{b.bid}/{label}", "fallen_tree", {
        "trunk_provider": simple(log(log_block)), "log_length": uniform(*length),
        "log_decorators": log_dec, "stump_decorators": [d_vine_trunk()] if mossy else []})
    pid = REG.pf(f"{b.bid}/{label}", cf, density(avg) + [IN_SQUARE, water_depth(0), heightmap("OCEAN_FLOOR"), BIOME,
                                                          filt(p_tag(SOIL_TAG, (0, -1, 0)))])
    b.add(VEG, pid)
    return pid


def columns(b: FeatureSink, label: str, layers, avg, tries=8, xz=4, step=LOCAL, base_pred=None):
    """Pillars (stone forests, hoodoos, termite mounds, basalt stacks)."""
    cf = REG.cf(f"{b.bid}/{label}", "block_column", {
        "allowed_placement": p_any(P_AIR, p_tag("replaceable")), "direction": "up", "prioritize_tip": False,
        "layers": [{"height": h, "provider": provider(p)} for h, p in layers]})
    pred = p_solid((0, -1, 0)) if base_pred is None else base_pred
    pid = REG.pf(f"{b.bid}/{label}", cf, density(avg) + [IN_SQUARE, heightmap("WORLD_SURFACE_WG"), BIOME,
                                                          count(tries), offset_spread(xz, 0),
                                                          heightmap("WORLD_SURFACE_WG"), filt(pred)])
    b.add(step, pid)
    return pid


def ground_patch(b: FeatureSink, label: str, ground, avg, radius=(2, 5), veg_cf=None, veg_chance=0.0, depth=1,
                 replaceable="#minecraft:moss_replaceable", step=LOCAL):
    """Patch of a different ground block (moss, podzol, coarse dirt...) optionally carrying vegetation."""
    veg = inline("simple_block", {"to_place": simple(S("air"))}) if veg_cf is None else {"feature": veg_cf, "placement": []}
    cf = REG.cf(f"{b.bid}/{label}", "vegetation_patch", {
        "surface": "floor", "depth": depth, "vertical_range": 5, "extra_bottom_block_chance": 0.0,
        "extra_edge_column_chance": 0.3, "vegetation_chance": veg_chance, "xz_radius": uniform(*radius),
        "replaceable": replaceable, "ground_state": provider(ground), "vegetation_feature": veg})
    pid = REG.pf(f"{b.bid}/{label}", cf, density(avg) + [IN_SQUARE, heightmap("WORLD_SURFACE_WG"), BIOME])
    b.add(step, pid)
    return pid


def disk(b: FeatureSink, label: str, state, targets, avg, radius=(2, 5), half_height=1, underwater=False,
         step=ORES):
    cf = REG.cf(f"{b.bid}/{label}", "disk", {
        "state_provider": {"type": "minecraft:rule_based_state_provider", "fallback": provider(state), "rules": []},
        "target": p_blocks(targets), "radius": uniform(*radius), "half_height": half_height})
    pl = density(avg) + [IN_SQUARE, heightmap("OCEAN_FLOOR_WG" if underwater else "WORLD_SURFACE_WG")]
    if underwater:
        pl.append(filt(p_fluids("water")))
    else:
        pl.append(offset_spread(0, 0))
    pl.append(BIOME)
    pid = REG.pf(f"{b.bid}/{label}", cf, pl)
    b.add(step, pid)
    return pid


def pools(b: FeatureSink, label: str, rarity_n: int, barrier, fluid=None, step=LAKES):
    """Small surface lakes/ponds (the vanilla 16x8x16 lake shape)."""
    cf = REG.cf(f"{b.bid}/{label}", "lake", {
        "fluid": simple(fluid or S("water", level=0)), "barrier": provider(barrier),
        "can_place_feature": P_TRUE,
        "can_replace_with_air_or_fluid": p_not(p_tag("features_cannot_replace")),
        "can_replace_with_barrier": p_not(p_tag("lava_pool_stone_cannot_replace"))})
    pid = REG.pf(f"{b.bid}/{label}", cf, [rarity(rarity_n), IN_SQUARE, heightmap("WORLD_SURFACE_WG"), BIOME])
    b.add(step, pid)
    return pid


def custom(b: FeatureSink, label: str, ftype: str, config: dict, placement: list, step: int) -> str:
    cf = REG.cf(f"{b.bid}/{label}", ftype, config)
    pid = REG.pf(f"{b.bid}/{label}", cf, placement)
    b.add(step, pid)
    return pid


def use(b: FeatureSink, step: int, *vanilla_ids: str):
    for v in vanilla_ids:
        vid = mc(v)
        REG.vanilla(vid)
        b.add(step, vid)

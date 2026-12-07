"""
Ground decorations: pebbles, rocks, boulders, sticks, pinecones, seashells, driftwood and bones.

Writes the client assets (blockstates, block models, item models), names, loot tables and the
block tag of ground they may lie on, and builds one `terrain-diffusion-mc:ground_decor` feature
per biome (Java: worldgen/GroundDecorFeature) whose densities and materials follow the biome:
its rock palette (or the local geology where its cliffs show the strata), the wood of its own
trees, and what kind of country it is.

The models are our own small cuboid shapes. Every face uses a vanilla texture (stone, andesite,
logs, calcite, bone block...), so a resource pack restyles the decorations together with the
blocks they are made of; the mod ships no textures for them. The material and wood names must
match DecorBlocks.java.
"""
from __future__ import annotations

import os

from wg import REG, NS, write_json, td
import flora as F

# rock materials: (side texture, top texture)
MATERIALS = {
    "stone": ("stone", "stone"),
    "andesite": ("andesite", "andesite"),
    "diorite": ("diorite", "diorite"),
    "granite": ("granite", "granite"),
    "tuff": ("tuff", "tuff"),
    "deepslate": ("deepslate", "deepslate_top"),
    "calcite": ("calcite", "calcite"),
    "basalt": ("basalt_side", "basalt_top"),
    "blackstone": ("blackstone", "blackstone_top"),
    "sandstone": ("sandstone", "sandstone_top"),
    "red_sandstone": ("red_sandstone", "red_sandstone_top"),
    "terracotta": ("terracotta", "terracotta"),
    "mossy": ("mossy_cobblestone", "mossy_cobblestone"),
}
MATERIAL_NAMES = {"red_sandstone": "Red Sandstone"}
WOODS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"]

# block -> rock material, for reading the biomes' rock palettes
BLOCK_ROCK = {
    "stone": "stone", "cobblestone": "stone", "smooth_stone": "stone", "andesite": "andesite",
    "diorite": "diorite", "granite": "granite", "tuff": "tuff", "deepslate": "deepslate", "calcite": "calcite",
    "basalt": "basalt", "smooth_basalt": "basalt", "blackstone": "blackstone", "sandstone": "sandstone",
    "smooth_sandstone": "sandstone", "cut_sandstone": "sandstone", "red_sandstone": "red_sandstone",
    "smooth_red_sandstone": "red_sandstone", "cut_red_sandstone": "red_sandstone",
    "mossy_cobblestone": "mossy", "moss_block": "mossy",
}


# ---------------------------------------------------------------------------
# Shapes (1/16 block). Each element: (from, to, y-rotation or 0, end axis for log-like pieces or None)
# ---------------------------------------------------------------------------

def el(frm, to, rot=0.0, ends=None):
    return (frm, to, rot, ends)


SHAPES = {
    "pebbles_a": [el((4, 0, 5), (6.5, 1.5, 7.5)), el((8, 0, 9), (10, 1, 11.5)), el((10.5, 0, 4), (12, 1.2, 5.5))],
    "pebbles_b": [el((5, 0, 8), (8, 1.5, 10.5), 22.5), el((5.8, 1.5, 8.6), (7.4, 2, 10)),
                  el((9.5, 0, 5), (11, 1, 6.5))],
    "pebbles_c": [el((6, 0, 6), (9, 1, 8.5), -22.5), el((10, 0, 10), (11.5, 1, 11.5)), el((4, 0, 10.5), (5.5, 0.8, 12))],
    "rock_a": [el((4.5, 0, 5), (11.5, 3, 11)), el((5.5, 3, 6), (10, 4.5, 10)), el((11.5, 0, 6.5), (12.5, 2, 9))],
    "rock_b": [el((5, 0, 4.5), (11, 2.5, 12), 22.5), el((6, 2.5, 6), (9.5, 4, 10), 22.5), el((4, 0, 9), (5.5, 1.5, 11))],
    "boulder_a": [el((1.5, 0, 2), (14, 6, 14)), el((3, 6, 3.5), (12, 9, 12.5)), el((12, 0, 5), (15, 4, 11)),
                  el((4, 9, 5), (9, 10, 10))],
    "boulder_b": [el((2, 0, 1.5), (13, 5, 13.5)), el((2.5, 5, 3), (11, 8, 11)), el((9, 0, 9), (15, 3.5, 15)),
                  el((6, 8, 5), (10, 8.8, 9))],
    "sticks_a": [el((2, 0, 7.5), (14, 1, 8.5), 22.5, "x"), el((7, 0, 3), (8, 1, 11), -22.5, "z"),
                 el((9, 1, 6), (13, 1.8, 6.8), 45, "x")],
    "sticks_b": [el((3, 0, 5), (13, 1, 6), 22.5, "x"), el((4, 0, 9.5), (11.5, 1, 10.5), -22.5, "x"),
                 el((10, 0, 7), (11, 0.8, 9.5), 0, "z")],
    "pinecone_a": [el((6, 0, 6.5), (10, 3, 9.5), 22.5, "x"), el((10, 0.5, 7), (11.5, 2.5, 9), 22.5, "x"),
                   el((5.2, 0.6, 7.2), (6, 2.4, 8.8), 22.5, "x"), el((6.5, 3, 7), (9.5, 3.5, 9), 22.5, "x")],
    "pinecone_b": [el((6.5, 0, 6.5), (9.5, 3, 9.5)), el((7, 3, 7), (9, 4.5, 9)), el((7.5, 4.5, 7.5), (8.5, 5, 8.5)),
                   el((3, 0, 10), (5.5, 1.8, 11.8), 45, "x")],
    "seashell_a": [el((5, 0, 6), (10, 1, 10)), el((6, 1, 6.5), (9, 1.8, 9.5)), el((10, 0, 7), (11, 0.6, 9))],
    "seashell_b": [el((5, 0, 6.5), (10, 2, 9.5), 22.5), el((10, 0, 7), (12, 1.5, 9), 22.5), el((6, 2, 7), (9, 2.8, 9), 22.5)],
    "seashell_c": [el((4, 0, 4), (7, 0.8, 6.5), -22.5), el((9, 0, 9), (11.5, 0.8, 11.5), 22.5),
                   el((4.6, 0.8, 4.5), (6.4, 1.3, 6))],
    "driftwood_a": [el((1, 0, 6), (15, 3, 9.5), 22.5, "x"), el((6, 0, 9.5), (7.5, 1.5, 13.5), 22.5, "z"),
                    el((10, 1, 3.5), (11.2, 2.2, 6), 22.5, "z")],
    "driftwood_b": [el((2, 0, 5), (13, 2.5, 8), -22.5, "x"), el((10, 0, 8), (14.5, 2, 10), -22.5, "x"),
                    el((4, 0, 8.5), (5.2, 1.2, 12), 0, "z")],
    "bones_a": [el((3, 0, 7.5), (12, 1.2, 8.7), 0, "x"), el((2, 0, 7), (3.5, 2, 9.2)), el((11.5, 0, 7), (13, 2, 9.2)),
                el((6, 0, 10), (11, 1, 11), 45, "x")],
    "bones_b": [el((3, 0, 8), (13, 1.5, 9), 0, "x"), el((4.5, 0, 5), (5.5, 1, 12), 0, "z"),
                el((7, 0, 4.5), (8, 1.2, 12.5), 0, "z"), el((9.5, 0, 5), (10.5, 1, 12), 0, "z")],
}
KIND_SHAPES = {"pebbles": ["pebbles_a", "pebbles_b", "pebbles_c"], "rock": ["rock_a", "rock_b"],
               "boulder": ["boulder_a", "boulder_b"], "sticks": ["sticks_a", "sticks_b"],
               "pinecone": ["pinecone_a", "pinecone_b"], "seashell": ["seashell_a", "seashell_b", "seashell_c"],
               "driftwood": ["driftwood_a", "driftwood_b"], "bones": ["bones_a", "bones_b"]}
SMALL = {"pebbles", "sticks", "pinecone", "seashell", "bones"}


def element(frm, to, rot, ends):
    x1, y1, z1 = frm
    x2, y2, z2 = to
    side, top = "#side", "#top"

    def tex(face):
        if ends == "x":
            return top if face in ("east", "west") else side
        if ends == "z":
            return top if face in ("north", "south") else side
        return top if face in ("up", "down") else side

    faces = {
        "north": [16 - x2, 16 - y2, 16 - x1, 16 - y1], "south": [x1, 16 - y2, x2, 16 - y1],
        "east": [16 - z2, 16 - y2, 16 - z1, 16 - y1], "west": [z1, 16 - y2, z2, 16 - y1],
        "up": [x1, z1, x2, z2], "down": [x1, 16 - z2, x2, 16 - z1],
    }
    if ends == "x":   # log end grain on the ends, bark along the piece
        faces["up"] = faces["down"] = [x1, 6, x2, 6 + (z2 - z1)]
        faces["north"] = faces["south"] = [x1, 6, x2, 6 + (y2 - y1)]
        faces["east"] = faces["west"] = [6, 6, 6 + (z2 - z1), 6 + (y2 - y1)]
    elif ends == "z":
        faces["up"] = faces["down"] = [6, z1, 6 + (x2 - x1), z2]
        faces["east"] = faces["west"] = [z1, 6, z2, 6 + (y2 - y1)]
        faces["north"] = faces["south"] = [6, 6, 6 + (x2 - x1), 6 + (y2 - y1)]
    r = lambda v: round(v, 3)
    out = {"from": [r(v) for v in frm], "to": [r(v) for v in to],
           "faces": {f: {"uv": [r(v) for v in uv], "texture": tex(f)} | ({"cullface": "down"} if f == "down" and y1 == 0 and not rot else {})
                     for f, uv in faces.items()}}
    if rot:
        out["rotation"] = {"origin": [8, 0, 8], "axis": "y", "angle": rot}
    return out


def template(shape, small):
    gui = [1.6, 1.6, 1.6] if small else [0.9, 0.9, 0.9]
    return {
        "parent": "minecraft:block/block",
        "textures": {"particle": "#side"},
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 3 if small else 1.5, 0], "scale": gui},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.6, 0.6, 0.6]},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 3, 0], "scale": [0.8, 0.8, 0.8]},
        },
        "elements": [element(*e) for e in SHAPES[shape]],
    }


# ---------------------------------------------------------------------------
# Block list: id -> (kind, [(model suffix, side texture, top texture)], English name)
# ---------------------------------------------------------------------------

def block_list():
    out = {}
    for m, (side, top) in MATERIALS.items():
        nm = MATERIAL_NAMES.get(m, m.replace("_", " ").title())
        for kind, label in (("pebbles", "Pebbles"), ("rock", "Rock"), ("boulder", "Boulder")):
            out[f"{m}_{kind}"] = (kind, [(s, side, top) for s in KIND_SHAPES[kind]], f"{nm} {label}")
    for w in WOODS:
        nm = w.replace("_", " ").title()
        out[f"{w}_sticks"] = ("sticks", [(s, f"{w}_log", f"{w}_log_top") for s in KIND_SHAPES["sticks"]], f"{nm} Sticks")
    out["pinecone"] = ("pinecone", [("pinecone_a", "spruce_log", "stripped_spruce_log_top"),
                                    ("pinecone_b", "spruce_log", "spruce_log_top")], "Pinecone")
    out["seashell"] = ("seashell", [("seashell_a", "calcite", "calcite"),
                                    ("seashell_b", "pink_terracotta", "white_terracotta"),
                                    ("seashell_c", "white_terracotta", "calcite")], "Seashell")
    out["driftwood"] = ("driftwood", [(s, "stripped_pale_oak_log", "stripped_pale_oak_log_top")
                                      for s in KIND_SHAPES["driftwood"]], "Driftwood")
    out["bones"] = ("bones", [(s, "bone_block_side", "bone_block_top") for s in KIND_SHAPES["bones"]], "Bones")
    return out


def write_assets(res_root: str, lang: dict):
    """Blockstates, models, item models, names (merged into `lang`), loot tables."""
    import shutil
    assets = os.path.join(res_root, "assets", NS)
    for d in ("blockstates", os.path.join("models", "block", "decor"), "items",
              os.path.join("..", "..", "data", NS, "loot_table", "blocks")):
        p = os.path.normpath(os.path.join(assets, d))
        if os.path.isdir(p):
            shutil.rmtree(p)
    for shape in SHAPES:
        kind = shape.rsplit("_", 1)[0]
        write_json(os.path.join(assets, "models", "block", "decor", f"template_{shape}.json"),
                   template(shape, kind in SMALL))
    loot_dir = os.path.join(res_root, "data", NS, "loot_table", "blocks")
    for bid, (kind, models, name) in block_list().items():
        refs = []
        for shape, side, top in models:
            mid = f"{bid}_{shape.rsplit('_', 1)[1]}"
            write_json(os.path.join(assets, "models", "block", "decor", mid + ".json"),
                       {"parent": f"{NS}:block/decor/template_{shape}",
                        "textures": {"side": f"minecraft:block/{side}", "top": f"minecraft:block/{top}"}})
            refs.append(f"{NS}:block/decor/{mid}")
        variants = [{"model": m} | ({"y": y} if y else {}) for m in refs for y in (0, 90, 180, 270)]
        write_json(os.path.join(assets, "blockstates", bid + ".json"),
                   {"variants": {"waterlogged=false": variants, "waterlogged=true": variants}})
        write_json(os.path.join(assets, "items", bid + ".json"),
                   {"model": {"type": "minecraft:model", "model": refs[0]}})
        lang[f"block.{NS}.{bid}"] = name
        write_json(os.path.join(loot_dir, bid + ".json"), {
            "type": "minecraft:block",
            "pools": [{"bonus_rolls": 0.0, "conditions": [{"condition": "minecraft:survives_explosion"}],
                       "entries": [{"type": "minecraft:item", "name": f"{NS}:{bid}"}], "rolls": 1.0}],
            "random_sequence": f"{NS}:blocks/{bid}"})
    lang[f"itemGroup.{NS}.ground_decorations"] = "Terrain Diffusion: Ground Decorations"


# ---------------------------------------------------------------------------
# Per-biome configuration
# ---------------------------------------------------------------------------

ROCKY = {"alpine_scree", "nunataks", "alpine_tundra", "alpine_steppe", "sea_cliffs", "inselbergs", "puna_desert",
         "alluvial_fan", "karst_stone_forest", "slot_canyons", "badlands", "basalt_plains", "geothermal_fields",
         "lava_tubes", "montane_chaparral", "subalpine_meadow"}
DESERT = {"hot_desert", "coastal_desert", "cold_desert", "desert_chaparral"}
POLAR = {"polar_desert": (8, 3, 0.6), "high_arctic_tundra": (7, 3, 0.8), "shrub_tundra": (4, 2, 0.5),
         "forest_tundra": (3, 1.5, 0.4), "lichen_woodland": (4, 2, 0.6)}
ICE = {"ice_sheet", "ice_shelf", "pack_ice", "alpine_glacier"}
OPEN = {"cold_steppe", "shortgrass_prairie", "warm_steppe", "shrub_steppe", "tallgrass_prairie", "mixed_grass_prairie",
        "open_savanna", "wooded_savanna", "thorn_savanna", "montane_savanna", "oak_savanna", "aspen_parkland",
        "heathland"}
SCRUB = {"coastal_sage_scrub", "chamise_chaparral", "maritime_chaparral", "fynbos", "mallee",
         "mediterranean_woodland", "pinyon_juniper_woodland"}
WET = {"peat_bog", "freshwater_marsh", "deepwater_swamp", "fen", "wet_meadow", "flooded_grassland",
       "flooded_savanna", "mangrove_forest", "salt_marsh"}
SEA = {"coral_reef": (1, 0.3, 0, 3), "tropical_sea": (1, 0.3, 0, 3), "temperate_sea": (2, 0.6, 0.1, 1.5),
       "cold_sea": (3, 1, 0.2, 0.5), "polar_sea": (3, 1.2, 0.3, 0)}
MOSS = {"perhumid_rainforest": 0.6, "redwood_rainforest": 0.5, "boreal_rainforest": 0.6, "valdivian_rainforest": 0.6,
        "cloud_forest": 0.6, "tropical_rainforest": 0.4, "subtropical_evergreen_forest": 0.3,
        "temperate_deciduous_forest": 0.25, "hemiboreal_forest": 0.2, "boreal_forest": 0.2, "riparian_forest": 0.3,
        "monsoon_forest": 0.15, "montane_conifer_forest": 0.15, "subalpine_forest": 0.15, "fen": 0.3,
        "peat_bog": 0.3, "eucalypt_forest": 0.05}
BONES = {"hot_desert": 0.25, "coastal_desert": 0.15, "cold_desert": 0.1, "salt_flats": 0.08, "thorn_savanna": 0.05,
         "open_savanna": 0.05, "desert_chaparral": 0.05}


def wood_of(block: str) -> str | None:
    n = block.split(":", 1)[-1].replace("stripped_", "")
    for suf in ("_log", "_wood", "_stem"):
        if n.endswith(suf):
            n = n[: -len(suf)]
    return n if n in WOODS else None


def rock_materials(steep) -> list[str]:
    """The rock materials named in a rock palette, the base (last, most common) one twice."""
    import re
    if steep is None:
        return ["stone", "stone", "andesite"]
    names = re.findall(r"'minecraft:([a-z_]+)'", repr(steep))
    mats = [BLOCK_ROCK[n] for n in names if n in BLOCK_ROCK]
    if any("terracotta" in n for n in names):
        mats += ["terracotta", "terracotta"]
    if not mats:
        return ["stone", "stone", "andesite"]
    return mats + [mats[-1]]


def biome_config(b) -> dict | None:
    import surface as SF
    key = b.base
    surf = b.surface
    steep = surf.steep if surf is not None else None
    own = surf is not None and SF._keeps_own_rock(steep, getattr(surf, "own_rock", False))
    cfg = {"biome": b.id}

    # trees -> woods, conifer share, stick and pinecone densities
    woods: dict[str, float] = {}
    conifer = total = 0.0
    for name, n in b.sink.tree_mix:
        trunk, leaf = F.TREE_BLOCKS.get(name, ("minecraft:oak_log", "minecraft:oak_leaves"))
        w = wood_of(trunk)
        if w is None or n <= 0:
            continue
        woods[w] = woods.get(w, 0.0) + n
        total += n
        if leaf.endswith("spruce_leaves"):
            conifer += n

    if key in ICE:
        return None
    if key in ROCKY:
        peb, rock, boul = 10, 5, 1.5
    elif key in DESERT:
        peb, rock, boul = 4, 1.5, 0.3
    elif key == "salt_flats":
        peb, rock, boul = 0.6, 0.2, 0
    elif key in POLAR:
        peb, rock, boul = POLAR[key]
    elif key in OPEN:
        peb, rock, boul = 2.5, 0.8, 0.15
    elif key in SCRUB:
        peb, rock, boul = 4, 1.6, 0.35
    elif key in WET:
        peb, rock, boul = 0.3, 0.1, 0
    elif key == "sandy_beach":
        peb, rock, boul = 1.5, 0.2, 0
    elif key == "shingle_beach":
        peb, rock, boul = 20, 5, 0.5
    elif key in SEA:
        peb, rock, boul, _ = SEA[key]
    else:
        peb, rock, boul = 1.5, 0.7, 0.2
    if b.mountain and key not in ROCKY:
        peb, rock, boul = peb * 1.6, rock * 1.6, boul * 1.6

    sticks = cones = 0.0
    if total > 0:
        sticks = min(7.0, 0.15 * total + 0.5 * min(1.0, total))
        cones = (conifer / total) * min(5.0, 0.4 + 0.12 * total)
        if key in WET:
            sticks *= 0.5
    shells = {"sandy_beach": 7, "shingle_beach": 1.5}.get(key, SEA.get(key, (0, 0, 0, 0))[3])
    drift = {"sandy_beach": 1.2, "shingle_beach": 1.0}.get(key, 0.0)
    cfg.update({k: round(float(v), 3) for k, v in (
        ("pebbles", peb), ("rocks", rock), ("boulders", boul), ("sticks", sticks), ("pinecones", cones),
        ("shells", shells), ("bones", BONES.get(key, 0)), ("driftwood", drift), ("moss", MOSS.get(key, 0)))
        if v})

    mats = rock_materials(steep)
    if key in POLAR or key in ROCKY and "alpine" in key:
        mats = mats  # the palette as it is
    cfg["rock_materials"] = mats
    if not own and steep is not None:
        cfg["geology"] = True
    if woods:
        top = max(woods.values())
        lst = []
        for w, n in sorted(woods.items(), key=lambda kv: -kv[1]):
            if n >= 0.1 * top:
                lst += [w] * max(1, round(4 * n / top))
        cfg["woods"] = lst
    elif key in ("sandy_beach", "shingle_beach") or key in SEA:
        cfg["woods"] = ["oak", "birch"]
    # the hand-built trees added to this biome (palm and cypress trunks)
    for _label, entries, _avg, _water in NEW_TREE_PLACEMENTS.get(key, []):
        for tree, _w in entries:
            w = NEW_TREE_WOODS.get(tree)
            if w and w not in cfg.get("woods", []):
                cfg["woods"] = cfg.get("woods", []) + [w]
    if key in DESERT or key == "salt_flats":
        cfg["water"] = 0.5
    if key in WET:
        cfg["river"] = 0.6
    elif key in ROCKY or key in POLAR:
        cfg["river"] = 1.3
    return cfg


def add_biome_decor(b):
    """The biome's ground_decor feature, in the top-layer step before freeze_top_layer (which build_all
    moves to the end; it uses no randomness), so no feature index of the steps before moves (old worlds'
    new chunks keep their decoration seeds) and snow lies around the decorations."""
    cfg = biome_config(b)
    if cfg is None:
        return None
    cf = REG.cf(f"{b.id}/ground_decor", td("ground_decor"), cfg)
    pid = REG.pf(f"{b.id}/ground_decor", cf, [])
    b.sink.add(F.TOP, pid)
    return pid


# ---------------------------------------------------------------------------
# Palms and cypresses (Java: PalmFeature, CypressFeature)
# ---------------------------------------------------------------------------

TROPICAL = {"tropical_rainforest", "monsoon_forest", "mangrove_forest", "coral_reef", "tropical_sea"}


# hand-built tree -> the wood its sticks look like (its trunk)
NEW_TREE_WOODS = {"beach_palm": "jungle", "riverside_date_palm": "jungle", "fan_palm": "jungle",
                  "med_cypress": "spruce"}


def _palm(style, trunk, leaf, height, lean=0.0, fruit=0.0, legacy=None, near=None, near_radius=48, near_water=0):
    from wg import log, leaves, uniform
    cfg = {"style": style, "trunk": log(trunk), "wood": log(trunk.replace("_log", "_wood")), "leaves": leaves(leaf),
           "height": uniform(*height)}
    if lean:
        cfg["lean"] = lean
    if fruit:
        cfg["fruit"] = fruit
    if near:
        cfg["near_biomes"] = near
        cfg["near_radius"] = near_radius
    if near_water:
        cfg["near_water"] = near_water
    if legacy:
        cfg["legacy"] = legacy
    return cfg


def _cypress(style, height, leaf, moss=0.0, max_water=0, legacy=None):
    from wg import log, leaves, uniform, S
    cfg = {"style": style, "trunk": log("spruce_log"), "wood": S("spruce_wood", axis="y"), "leaves": leaves(leaf),
           "height": uniform(*height)}
    if moss:
        cfg["moss"] = moss
    if max_water:
        cfg["max_water"] = max_water
    if legacy:
        cfg["legacy"] = legacy
    return cfg


def _swap(name, ftype, cfg):
    """Gives tree `name` a new shape in new worlds: its placed feature (same id, same placement, so the
    biome lists and feature indices stay as they are) runs `ftype`, which places the old configured
    feature (kept unchanged as the legacy) in worlds made before decor version 1."""
    old_cf = td("tree/" + name)
    cfg = dict(cfg, legacy=old_cf)
    new_cf = REG.cf(f"tree/{name}_v2", td(ftype), cfg)
    REG.placed[td("tree/" + name)]["feature"] = new_cf


def _new(name, ftype, cfg):
    from wg import filt, p_tag
    cf = REG.cf("tree/" + name, td(ftype), cfg)
    F.TREES[name] = REG.pf("tree/" + name, cf, [filt(p_tag(F.SOIL_TAG, (0, -1, 0)))])


def build_new_trees(biome_list):
    tropical = sorted(b.id for b in biome_list if b.base in TROPICAL)
    # the existing palms and the bald cypress, rebuilt with fronds / buttresses (new worlds only)
    _swap("palm", "palm", _palm("coconut", "jungle_log", "jungle_leaves", (9, 14), lean=2.5, fruit=0.35))
    _swap("date_palm", "palm", _palm("date", "jungle_log", "jungle_leaves", (6, 10), lean=1.0, fruit=0.5))
    _swap("fan_palm", "palm", _palm("fan", "jungle_log", "jungle_leaves", (7, 12), lean=0.6))
    _swap("bald_cypress", "cypress", _cypress("bald", (11, 16), "mangrove_leaves", moss=0.12, max_water=3))
    # new: coconut palms leaning over tropical beaches, date palms along desert rivers and hot dry
    # coasts, and the columnar Mediterranean cypress
    _new("beach_palm", "palm", _palm("coconut", "jungle_log", "jungle_leaves", (8, 13), lean=4.0, fruit=0.4,
                                     near=tropical, near_radius=48))
    _new("riverside_date_palm", "palm", _palm("date", "jungle_log", "jungle_leaves", (6, 10), lean=1.0,
                                              fruit=0.5, near_water=5))
    _new("med_cypress", "cypress", _cypress("columnar", (8, 14), "spruce_leaves"))


# base biome -> [(label, [(tree, weight)], attempts per chunk, max water depth)]
NEW_TREE_PLACEMENTS = {
    "sandy_beach": [("beach_palms", [("beach_palm", 1)], 1.5, 0)],
    "hot_desert": [("riverside_date_palms", [("riverside_date_palm", 1)], 3, 0)],
    "coastal_desert": [("riverside_date_palms", [("riverside_date_palm", 1)], 3, 0)],
    "mediterranean_woodland": [("cypresses", [("med_cypress", 1)], 1.5, 0)],
    "maritime_chaparral": [("cypresses", [("med_cypress", 1)], 0.3, 0)],
    "deepwater_swamp": [("cabbage_palms", [("fan_palm", 1)], 1.0, 0)],
}


def add_biome_trees(b):
    """New tree placements, in the top-layer step before the decorations and freeze_top_layer (no
    feature index of the earlier steps moves). The trees themselves do nothing in worlds made before decor version 1.
    They do not count as the biome's own trees for the ground decorations (beach sticks stay driftwood)."""
    keep = list(b.sink.tree_mix)
    for label, entries, avg, water in NEW_TREE_PLACEMENTS.get(b.base, []):
        F.trees(b.sink, label, entries, avg, max_water=water, step=F.TOP)
    b.sink.tree_mix[:] = keep

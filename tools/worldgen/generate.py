#!/usr/bin/env python3
"""
Generate all Terrain Diffusion worldgen data:

  data/terrain-diffusion-mc/worldgen/{biome,configured_feature,placed_feature,noise}/...
  data/terrain-diffusion-mc/worldgen/noise_settings/terrain_diffusion.json  (surface rule rewritten)
  data/terrain-diffusion-mc/worldgen/noise_settings/terrain_diffusion_scale_{7,8}.json  (lowered sea level)
  data/terrain-diffusion-mc/tags/block/*.json
  data/minecraft/tags/worldgen/biome/**.json      (structure / behaviour tags)
  data/minecraft/wolf_variant/*.json              (regional wolf coats in the new biomes)
  assets/terrain-diffusion-mc/lang/en_us.json     (biome names merged in)
  src/main/java/.../worldgen/TDBiome.java         (numeric ids used by the classifier)

Run from anywhere:  python3 tools/worldgen/generate.py
The output is deterministic; generated files are committed.
"""
from __future__ import annotations

import json
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

from wg import REG, NS, write_json, id_to_path, mc, td  # noqa: E402
import surface as SF  # noqa: E402
import biomes as BI  # noqa: E402
import convention_tags as CT  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RES = os.path.join(ROOT, "src", "main", "resources")
JAVA_PKG_DIR = os.path.join(ROOT, "src", "main", "java", "com", "github", "xandergos", "terraindiffusionmc", "worldgen")

STEP_NAMES = ["raw_generation", "lakes", "local_modifications", "underground_structures", "surface_structures",
              "strongholds", "underground_ores", "underground_decoration", "fluid_springs", "vegetal_decoration",
              "top_layer_modification"]


def clean_generated():
    """Remove previously generated namespace worldgen data (keeps hand-written files elsewhere)."""
    wg_root = os.path.join(RES, "data", NS, "worldgen")
    for kind in ("biome", "configured_feature", "placed_feature", "noise"):
        p = os.path.join(wg_root, kind)
        if os.path.isdir(p):
            shutil.rmtree(p)
    for p in (os.path.join(RES, "data", NS, "tags"),
              os.path.join(RES, "data", "minecraft", "tags", "worldgen", "biome"),
              os.path.join(RES, "data", "minecraft", "wolf_variant"),
              os.path.join(RES, "data", "c", "tags", "worldgen", "biome")):
        if os.path.isdir(p):
            shutil.rmtree(p)
    # the old vanilla-biome override is superseded
    grove = os.path.join(RES, "data", "minecraft", "worldgen", "biome")
    if os.path.isdir(grove):
        shutil.rmtree(grove)


def music(sound):
    return {"default": {"max_delay": 24000, "min_delay": 12000, "sound": sound}}


OCEAN_MUSIC = {
    "creative": {"max_delay": 24000, "min_delay": 12000, "sound": "minecraft:music.creative"},
    "default": {"max_delay": 24000, "min_delay": 12000, "sound": "minecraft:music.game"},
    "underwater": {"max_delay": 24000, "min_delay": 12000, "sound": "minecraft:music.under_water"},
}


def biome_json(b: BI.Biome):
    attrs = {"minecraft:visual/sky_color": b.sky, "minecraft:visual/fog_color": b.fog,
             "minecraft:visual/water_fog_color": b.water[1]}
    if b.fog_end is not None:
        attrs["minecraft:visual/fog_end_distance"] = float(b.fog_end)
    if b.fog_start is not None:
        attrs["minecraft:visual/fog_start_distance"] = float(b.fog_start)
    if b.water_fog_mul is not None:
        attrs["minecraft:visual/water_fog_end_distance"] = {"argument": float(b.water_fog_mul), "modifier": "multiply"}
    if b.particles:
        attrs["minecraft:visual/ambient_particles"] = [{"particle": {"type": p}, "probability": pr} for p, pr in b.particles]
    if b.music:
        attrs["minecraft:audio/background_music"] = music(b.music)
    elif b.ocean:
        attrs["minecraft:audio/background_music"] = OCEAN_MUSIC
    if b.golem_melts:
        attrs["minecraft:gameplay/snow_golem_melts"] = True
    if b.burnout:
        attrs["minecraft:gameplay/increased_fire_burnout"] = True

    effects = {"water_color": b.water[0], "grass_color": b.grass, "foliage_color": b.foliage}
    if b.dry:
        effects["dry_foliage_color"] = b.dry
    if b.grass_mod:
        effects["grass_color_modifier"] = b.grass_mod

    feats = []
    for step in range(11):
        feats.append(REG.sort(b.sink.steps[step]))
    out = {
        "attributes": dict(sorted(attrs.items())),
        "carvers": b.carvers,
        "downfall": b.downfall,
        "effects": effects,
        "features": feats,
        "has_precipitation": b.precip,
        "spawn_costs": {},
        "spawners": b.spawns,
        "temperature": b.temp,
    }
    if b.frozen:
        out["temperature_modifier"] = "frozen"
    if b.creature_prob is not None:
        out["creature_spawn_probability"] = b.creature_prob
    return out


def check_steps(biome_list):
    """A placed feature must live in exactly one generation step across all biomes."""
    where = {}
    for b in biome_list:
        for step, ids in enumerate(b.sink.steps):
            for i in ids:
                prev = where.setdefault(i, step)
                if prev != step:
                    raise ValueError(f"feature {i} used in steps {STEP_NAMES[prev]} and {STEP_NAMES[step]}")


def check_refs():
    """Every feature id referenced from a placed feature or a selector must exist (ours) or be vanilla."""
    known_placed = set(REG.placed)
    known_conf = set(REG.configured)

    def walk(o, path):
        if isinstance(o, dict):
            for k, v in o.items():
                if k == "feature" and isinstance(v, str):
                    if v.startswith(NS + ":") and v not in known_conf:
                        raise KeyError(f"{path}: unknown configured feature {v}")
                elif k == "data" and isinstance(v, str) and v.startswith(NS + ":"):
                    if v not in known_placed:
                        raise KeyError(f"{path}: unknown placed feature {v}")
                walk(v, path)
        elif isinstance(o, list):
            for v in o:
                walk(v, path)

    for k, v in REG.configured.items():
        walk(v["config"], k)
    for k, v in REG.placed.items():
        if isinstance(v["feature"], str) and v["feature"].startswith(NS + ":") and v["feature"] not in known_conf:
            raise KeyError(f"{k}: unknown configured feature {v['feature']}")


def check_tree_soil():
    """Any placed feature that runs a tree configured feature directly must test for soil
    under the stem itself. Without it a stem positioned on a heightmap that sees leaves grows
    out of the crown below, and clumps stack into towers of trees."""
    tree_prefix = NS + ":tree/"
    for k, v in REG.placed.items():
        f = v["feature"]
        if not (isinstance(f, str) and f.startswith(tree_prefix)):
            continue
        pl = json.dumps(v["placement"])
        if NS + ":tree_soil" not in pl and "minecraft:leaves" not in pl:
            raise ValueError(f"{k}: places {f} without a soil (or not-on-leaves) check")
    # 26.x narrowed #minecraft:dirt to dirt/coarse/rooted dirt: grass is not in it any more
    blob = json.dumps([REG.configured, REG.placed, BLOCK_TAGS])
    for bad in ('"tag": "minecraft:dirt"', '"#minecraft:dirt"'):
        if bad in blob:
            raise ValueError(f"{bad} excludes grass blocks in 26.x; use #minecraft:substrate_overworld")


# ---------------------------------------------------------------------------
# Tags
# ---------------------------------------------------------------------------

# In 26.x vanilla #minecraft:dirt holds only dirt, coarse dirt and rooted dirt; grass, podzol,
# mycelium, moss and mud moved to their own tags, gathered in #minecraft:substrate_overworld.
SOIL = "#minecraft:substrate_overworld"

BLOCK_TAGS = {
    "tree_soil": [SOIL, "#minecraft:sand", "minecraft:gravel", "#minecraft:terracotta",
                  "minecraft:packed_mud", "minecraft:clay", "minecraft:snow_block"],
    "boulder_base": [SOIL, "#minecraft:sand", "minecraft:gravel", "#minecraft:base_stone_overworld",
                     "#minecraft:terracotta", "minecraft:calcite", "minecraft:snow_block", "minecraft:smooth_basalt",
                     "minecraft:basalt", "minecraft:cobblestone", "minecraft:packed_mud"],
    "ground_replaceable": [SOIL, "#minecraft:sand", "minecraft:gravel", "#minecraft:base_stone_overworld",
                           "#minecraft:terracotta", "minecraft:calcite", "minecraft:clay", "minecraft:packed_mud",
                           "minecraft:smooth_basalt", "minecraft:basalt"],
    # natural ground a pebble, rock, stick or shell may lie on (GroundDecorFeature): not snow, ice,
    # paths, planks or anything built
    "decor_ground": [SOIL, "#minecraft:sand", "minecraft:gravel", "#minecraft:base_stone_overworld",
                     "#minecraft:terracotta", "minecraft:calcite", "minecraft:clay", "minecraft:packed_mud",
                     "minecraft:mud", "minecraft:smooth_basalt", "minecraft:basalt", "minecraft:blackstone",
                     "minecraft:cobblestone", "minecraft:mossy_cobblestone", "minecraft:sandstone",
                     "minecraft:smooth_sandstone", "minecraft:red_sandstone", "minecraft:smooth_red_sandstone",
                     "minecraft:moss_block", "minecraft:coarse_dirt", "minecraft:rooted_dirt"],
}

# Vanilla biome tags that also exist for vanilla biomes: written with replace=false so they merge.
TAG_ALIASES = {"has_structure/stronghold": None}  # stronghold uses #is_overworld already


def write_tags(biome_list):
    for name, values in BLOCK_TAGS.items():
        write_json(os.path.join(RES, "data", NS, "tags", "block", name + ".json"), {"replace": False, "values": values})
    # merged into vanilla's tag: hanging moss under one crown must not stop the next tree's trunk
    # (vines already are replaceable and every tree here ignores them); nor must a pebble or a stick
    # on the ground (a tree grown from a neighbouring chunk or a sapling takes its place)
    import decor
    write_json(os.path.join(RES, "data", "minecraft", "tags", "block", "replaceable_by_trees.json"),
               {"replace": False, "values": ["minecraft:pale_hanging_moss"]
                + [f"{NS}:{name}" for name in decor.block_list()]})

    groups: dict[str, list[str]] = {}
    for b in biome_list:
        for t in sorted(b.tags):
            if t in TAG_ALIASES:
                continue
            groups.setdefault(t, []).append(b.id)
    # there is no deep dark under this world, so ancient cities are placed under the mountain biomes instead
    for b in biome_list:
        if b.mountain and not b.ocean:
            groups.setdefault("has_structure/ancient_city", []).append(b.id)
    # pillager outposts appear wherever villages do
    for t in ("has_structure/village_plains", "has_structure/village_desert", "has_structure/village_savanna",
              "has_structure/village_snowy", "has_structure/village_taiga"):
        for bid in groups.get(t, []):
            lst = groups.setdefault("has_structure/pillager_outpost", [])
            if bid not in lst:
                lst.append(bid)
    for t, ids in sorted(groups.items()):
        write_json(os.path.join(RES, "data", "minecraft", "tags", "worldgen", "biome", t + ".json"),
                   {"replace": False, "values": ids})
    # our own convenience tag: every biome of the mod
    write_json(os.path.join(RES, "data", NS, "tags", "worldgen", "biome", "all.json"),
               {"replace": False, "values": [b.id for b in biome_list]})
    # convention tags (c:) read by other mods: ambient sound mods, seasons, mob and structure mods
    for t, ids in sorted(CT.all_convention_tags(biome_list).items()):
        write_json(os.path.join(RES, "data", "c", "tags", "worldgen", "biome", t + ".json"),
                   {"replace": False, "values": ids})


WOLF_EXTRA = {
    "woods": ("minecraft:forest", ["temperate_deciduous_forest", "hemiboreal_forest", "riparian_forest"]),
    "ashen": ("minecraft:snowy_taiga", ["forest_tundra", "shrub_tundra"]),
    "black": ("minecraft:old_growth_pine_taiga", ["perhumid_rainforest", "redwood_rainforest"]),
    "chestnut": ("minecraft:old_growth_spruce_taiga", ["boreal_rainforest", "montane_conifer_forest", "boreal_forest"]),
    "snowy": ("minecraft:grove", ["subalpine_forest", "high_arctic_tundra"]),
}


def write_wolf_variants(biome_list):
    for variant, (vanilla, bases) in WOLF_EXTRA.items():
        ours = [b.key for b in biome_list if b.base in bases]   # a variant keeps its parent's wolves
        obj = {
            "assets": {"angry": f"minecraft:entity/wolf/wolf_{variant}_angry",
                       "tame": f"minecraft:entity/wolf/wolf_{variant}_tame",
                       "wild": f"minecraft:entity/wolf/wolf_{variant}"},
            "baby_assets": {"angry": f"minecraft:entity/wolf/wolf_{variant}_angry_baby",
                            "tame": f"minecraft:entity/wolf/wolf_{variant}_tame_baby",
                            "wild": f"minecraft:entity/wolf/wolf_{variant}_baby"},
            "spawn_conditions": [{"condition": {"type": "minecraft:biome", "biomes": [vanilla] + [td(o) for o in ours]},
                                  "priority": 1}],
        }
        write_json(os.path.join(RES, "data", "minecraft", "wolf_variant", variant + ".json"), obj)


# ---------------------------------------------------------------------------
# Lang + Java enum
# ---------------------------------------------------------------------------

def write_lang(biome_list):
    p = os.path.join(RES, "assets", NS, "lang", "en_us.json")
    with open(p, encoding="utf-8") as f:
        lang = json.load(f)
    lang = {k: v for k, v in lang.items() if not k.startswith(f"biome.{NS}.") and not k.startswith(f"block.{NS}.")}
    import decor
    decor.write_assets(RES, lang)
    for b in biome_list:
        lang[f"biome.{NS}.{b.key}"] = b.name
    write_json(p, lang)


GROUP_NAMES = {1: "MEDITERRANEAN", 2: "TEMPERATE_RAINFOREST", 3: "STEPPE", 4: "DESERT", 5: "FOREST", 6: "PLAINS",
               7: "TUNDRA", 8: "SAVANNA", 9: "WETLAND", 10: "POLAR", 11: "AZONAL", 12: "TRANSITIONAL"}


# Map colours for the explorer's biome map: one hue family per group, members spread in hue and
# lightness so neighbours stay distinguishable; natural colours for water, ice, sand and rock.
GROUP_HSV = {1: (32, 0.62, 0.78, 22), 2: (162, 0.62, 0.62, 26), 3: (50, 0.55, 0.82, 16), 4: (38, 0.42, 0.93, 14),
             5: (112, 0.65, 0.62, 34), 6: (78, 0.62, 0.80, 26), 7: (255, 0.22, 0.78, 30), 8: (24, 0.70, 0.86, 20),
             9: (188, 0.70, 0.72, 26), 10: (210, 0.10, 0.97, 18), 11: (318, 0.62, 0.84, 90), 12: (140, 0.45, 0.70, 60)}
MAP_COLOR_OVERRIDES = {
    "tropical_sea": "#1f5fa8", "temperate_sea": "#22508f", "cold_sea": "#253f72", "polar_sea": "#3a4a6e",
    "coral_reef": "#2fc4c4", "pack_ice": "#bfd0e6", "ice_shelf": "#e3ecfa", "ice_sheet": "#fafcff",
    "nunataks": "#8d8f99", "alpine_glacier": "#d4e7f7", "sandy_beach": "#efe0a0", "shingle_beach": "#aaa595",
    "sea_cliffs": "#8a7f70", "alpine_scree": "#9a9a92", "subalpine_forest": "#2f6b4a",
    "hemiboreal_forest": "#4e8a3c", "montane_conifer_forest": "#2e5e5a", "mediterranean_woodland": "#8a8a3a",
    "pinyon_juniper_woodland": "#9a8058", "mixed_grass_prairie": "#c2cf6a", "salt_marsh": "#5aa59a",
    "hot_desert": "#f2d39a", "cold_desert": "#d9c7a0", "coastal_desert": "#e8dcb8", "polar_desert": "#d8d8d0",
    "puna_desert": "#c9b28c", "salt_flats": "#f4f4ee", "badlands": "#c8643c", "slot_canyons": "#b4502a",
    "basalt_plains": "#4a4650", "lava_tubes": "#6a3a3a", "geothermal_fields": "#d9d24a",
    "oak_savanna": "#a9b84c", "aspen_parkland": "#b5c77e", "lichen_woodland": "#8ca08a", "eucalypt_forest": "#5c8a6a",
}


def map_color(b, index_in_group, group_size, parent_color=None):
    import colorsys
    if b.key in MAP_COLOR_OVERRIDES:
        return int(MAP_COLOR_OVERRIDES[b.key][1:], 16)
    if parent_color is not None:
        # a variant: its parent's colour, shifted in hue and lightness so the two stay apart on the map
        r, g, bl = ((parent_color >> s) & 255 for s in (16, 8, 0))
        h, sat, v = colorsys.rgb_to_hsv(r / 255, g / 255, bl / 255)
        h = (h + (0.03 if sat > 0.15 else 0.0)) % 1.0
        v = v - 0.16 if v > 0.6 else v + 0.18
        sat = min(1.0, sat * 1.1 + (0.05 if sat < 0.15 else 0.0))
        r, g, bl = colorsys.hsv_to_rgb(h, sat, max(0.15, min(1.0, v)))
        return (int(r * 255) << 16) | (int(g * 255) << 8) | int(bl * 255)
    h, sat, val, spread = GROUP_HSV[b.group]
    f = 0.0 if group_size <= 1 else index_in_group / (group_size - 1) - 0.5
    hue = ((h + f * spread) % 360) / 360.0
    v = max(0.25, min(1.0, val + (0.12 if index_in_group % 2 else -0.08)))
    r, g, bl = colorsys.hsv_to_rgb(hue, sat, v)
    return (int(r * 255) << 16) | (int(g * 255) << 8) | int(bl * 255)


def write_java_enum(biome_list):
    lines = [
        "package com.github.xandergos.terraindiffusionmc.worldgen;",
        "",
        "// GENERATED by tools/worldgen/generate.py - do not edit by hand.",
        "",
        "import net.minecraft.core.registries.Registries;",
        "import net.minecraft.resources.Identifier;",
        "import net.minecraft.resources.ResourceKey;",
        "import net.minecraft.world.level.biome.Biome;",
        "",
        "/**",
        " * The Terrain Diffusion biome set. The numeric id (ordinal + 1) is what",
        " * {@code BiomeClassifier} writes into the biome map; 0 means \"unset\".",
        " */",
        "public enum TDBiome {",
    ]
    body = []
    members = {}
    for b in biome_list:
        if b.base == b.key:          # spread over the original biomes only, so their colours never move
            members.setdefault(b.group, []).append(b.key)
    colors = {}
    for b in biome_list:
        grp = members[b.group]
        if b.base == b.key:
            colors[b.key] = map_color(b, grp.index(b.key), len(grp))
        else:
            colors[b.key] = map_color(b, 0, 1, parent_color=colors[b.base])
        color = colors[b.key]
        name = b.name.replace("\\", "\\\\").replace('"', '\\"')
        body.append(f'    {b.key.upper()}("{b.key}", Group.{GROUP_NAMES[b.group]}, {str(b.ocean).lower()}, '
                    f'"{name}", 0x{color:06X}, "{b.base}")')
    lines.append(",\n".join(body) + ";")
    lines += [
        "",
        "    public enum Group { " + ", ".join(GROUP_NAMES[g] for g in sorted(GROUP_NAMES)) + " }",
        "",
        "    private static final TDBiome[] BY_ID;",
        "",
        "    static {",
        "        TDBiome[] values = values();",
        "        BY_ID = new TDBiome[values.length + 1];",
        "        for (TDBiome b : values) BY_ID[b.id()] = b;",
        "    }",
        "",
        "    public final String path;",
        "    public final Group group;",
        "    public final boolean ocean;",
        "    public final ResourceKey<Biome> key;",
        "    /** English display name. */",
        "    public final String displayName;",
        "    /** RGB colour used for this biome on the explorer's biome map. */",
        "    public final int mapColor;",
        "    private final String basePath;",
        "",
        "    TDBiome(String path, Group group, boolean ocean, String displayName, int mapColor, String basePath) {",
        "        this.path = path;",
        "        this.basePath = basePath;",
        "        this.group = group;",
        "        this.ocean = ocean;",
        "        this.displayName = displayName;",
        "        this.mapColor = mapColor;",
        f'        this.key = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("{NS}", path));',
        "    }",
        "",
        "    /** Numeric id stored in biome maps (never 0). */",
        "    public short id() {",
        "        return (short) (ordinal() + 1);",
        "    }",
        "",
        "    /** Biome for a numeric id, or {@code null} for 0 / out of range. */",
        "    public static TDBiome byId(int id) {",
        "        return id > 0 && id < BY_ID.length ? BY_ID[id] : null;",
        "    }",
        "",
        "    /** The biome this one is a regional variant of; itself for the original biomes. */",
        "    public TDBiome base() {",
        "        return valueOf(basePath.toUpperCase(java.util.Locale.ROOT));",
        "    }",
        "",
        "    /** True for a regional variant of another biome. */",
        "    public boolean isVariant() {",
        "        return !basePath.equals(path);",
        "    }",
        "",
        "    public static int count() {",
        "        return BY_ID.length - 1;",
        "    }",
        "}",
        "",
    ]
    os.makedirs(JAVA_PKG_DIR, exist_ok=True)
    with open(os.path.join(JAVA_PKG_DIR, "TDBiome.java"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines))


# ---------------------------------------------------------------------------

def write_riverbed():
    """The riverbed feature (Java: RiverbedFeature), added to every biome of the namespace at run time."""
    wg_root = os.path.join(RES, "data", NS, "worldgen")
    write_json(os.path.join(wg_root, "configured_feature", "riverbed.json"),
               {"type": NS + ":riverbed", "config": {}})
    write_json(os.path.join(wg_root, "placed_feature", "riverbed.json"),
               {"feature": NS + ":riverbed", "placement": []})


def main():
    clean_generated()
    write_riverbed()
    biome_list = BI.build_all()
    check_steps(biome_list)
    check_refs()
    check_tree_soil()

    for fid, body in REG.configured.items():
        write_json(id_to_path(RES, "configured_feature", fid), body)
    for pid, body in REG.placed.items():
        write_json(id_to_path(RES, "placed_feature", pid), body)
    for nid, body in SF.CUSTOM_NOISES.items():
        write_json(id_to_path(RES, "noise", nid), body)
    for b in biome_list:
        write_json(id_to_path(RES, "biome", b.id), biome_json(b))

    ns_path = os.path.join(RES, "data", NS, "worldgen", "noise_settings", "terrain_diffusion.json")
    with open(ns_path, encoding="utf-8") as f:
        settings = json.load(f)
    settings["surface_rule"] = SF.full_rule([(b.id, b.surface, b.base, b.group) for b in biome_list])
    # Scales 1-6 share these settings: sea level 63, generation from Y -64 up to the Y 2031 limit.
    settings["sea_level"] = 63
    settings["noise"]["min_y"], settings["noise"]["height"] = -64, 2096
    write_json(ns_path, settings)
    # Scales 7 and 8 lower the sea level so 10 km of relief fits under Y 2031; the floor stays
    # 128 blocks below sea level (see world/HeightConverter.java and world/SeaLevelShift.java).
    for scale, sea, min_y in ((7, -320, -448), (8, -656, -784)):
        variant = json.loads(json.dumps(settings))
        variant["sea_level"] = sea
        variant["noise"]["min_y"], variant["noise"]["height"] = min_y, 2032 - min_y
        write_json(os.path.join(os.path.dirname(ns_path), f"terrain_diffusion_scale_{scale}.json"), variant)

    write_tags(biome_list)
    write_wolf_variants(biome_list)
    write_lang(biome_list)
    write_java_enum(biome_list)

    n_cf, n_pf = len(REG.configured), len(REG.placed)
    print(f"biomes={len(biome_list)} configured={n_cf} placed={n_pf} noises={len(SF.CUSTOM_NOISES)}")


if __name__ == "__main__":
    main()

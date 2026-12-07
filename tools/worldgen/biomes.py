"""
The biome catalogue: 60 biomes requested by the user (in 11 groups) plus 17
transitional/support biomes (seas, beaches, cliffs, glaciers, ecotones).

Every biome declares
  * climate fields (temperature / downfall / precipitation) used by vanilla
    for rain vs snow, freezing and a few mob behaviours,
  * photographic colours: grass, foliage, dry foliage, water, underwater fog,
    sky and horizon fog (muted, natural hues instead of vanilla's saturated
    colour-map greens),
  * a ground profile (surface.Surface),
  * vegetation / decoration built from the flora library,
  * mob spawns, music, ambient particles and tags.

The order of BIOMES is the numeric id order used by the Java classifier
(id = index + 1); the generator writes a matching Java enum.
"""
from __future__ import annotations

from wg import S, log, leaves, uniform, biased, wlist, p_tag, p_blocks, p_fluids, p_all, p_any, p_not, p_solid, \
    P_AIR, P_TRUE, IN_SQUARE, BIOME, count, rarity, heightmap, water_depth, offset_spread, filt, density, \
    simple, weighted, provider, inline, td, mc, REG, facing4
import flora as F
from flora import (RAW, LAKES, LOCAL, UG_STRUCT, SURF_STRUCT, ORES, UG_DECOR, SPRINGS, VEG, TOP,
                   PLANT, TREES, tree, patch, water_patch, trees, tree_clusters, boulders, stones, fallen_logs,
                   columns, ground_patch, disk, pools, custom, use, flowers)
from surface import (Surface, BANDS, fine, mid, broad, pool, rockmix, stripe, water, c_not, y_above)

# ---------------------------------------------------------------------------
# Shared palettes
# ---------------------------------------------------------------------------

# skies (zenith) and horizon fog
SKY = {
    "temperate": "#77a3e4", "humid": "#86abdc", "tropic": "#82aadf", "dry": "#5f99e6", "desert": "#5a95e8",
    "alpine": "#4f88e2", "polar": "#86aee8", "coast": "#86acdf", "fog": "#9fb4cc", "volcanic": "#8aa4c6",
    "boreal": "#7ba5e6",
}
FOG = {
    "temperate": "#c4d7ee", "humid": "#c8d8de", "tropic": "#c9d9da", "dry": "#d4d6d0", "desert": "#dcd4c2",
    "alpine": "#bcd2f0", "polar": "#dfe9f6", "coast": "#cddbe6", "fog": "#d6dde2", "volcanic": "#c4c0ba",
    "boreal": "#c6d6ea", "wet": "#c6d2c8",
}
# surface water and underwater fog
WATER = {
    "temperate": ("#3d6b86", "#10303f"), "lake": ("#3a6475", "#0f2b33"), "boreal": ("#35586a", "#0c2128"),
    "tannin": ("#4c4229", "#251c0c"), "swamp": ("#4c5c3c", "#1d2314"), "marsh": ("#47614e", "#17261c"),
    "tropic_fresh": ("#3a7465", "#10302a"), "glacial": ("#4796ad", "#1c4a58"), "desert": ("#4f8aa3", "#163a48"),
    "salt": ("#6fa8b8", "#2b5a66"), "hot_spring": ("#36aec2", "#0d4f5c"), "mangrove": ("#3d6e5f", "#15302a"),
    "reef": ("#36cfd6", "#0a6573"), "tropic_sea": ("#2b9fc6", "#0a4560"), "temp_sea": ("#2d6690", "#0e2c42"),
    "cold_sea": ("#2a5476", "#0b2234"), "polar_sea": ("#2c4a68", "#0a1c2c"), "silty": ("#5b7a6a", "#24342c"),
}

# rock outcrop palettes for steep ground
ROCK = {
    "grey": [(S("andesite"), rockmix(0.25)), (S("tuff"), rockmix(-1.0, -0.5)), S("stone")],
    "granite": [(S("granite"), rockmix(0.35)), (S("diorite"), rockmix(-1.0, -0.55)), (S("andesite"), rockmix(-0.55, -0.2)), S("stone")],
    "alpine": [(S("andesite"), rockmix(0.2)), (S("tuff"), rockmix(-1.0, -0.55)), (S("cobblestone"), fine(0.55)), S("stone")],
    "dark": [(S("deepslate", axis="y"), rockmix(0.0)), (S("tuff"), rockmix(-1.0, -0.45)), S("andesite")],
    "limestone": [(S("calcite"), rockmix(0.3)), (S("diorite"), rockmix(-1.0, -0.35)), S("stone")],
    "karst": [(S("andesite"), rockmix(0.3)), (S("calcite"), rockmix(-1.0, -0.5)), S("stone")],
    "sandstone": [(S("smooth_sandstone"), rockmix(0.25)), (S("cut_sandstone"), rockmix(-1.0, -0.5)), S("sandstone")],
    "redrock": [(S("smooth_red_sandstone"), rockmix(0.3)), (S("orange_terracotta"), rockmix(-1.0, -0.45)), S("red_sandstone")],
    "ironstone": [(S("red_terracotta"), rockmix(0.2)), (S("brown_terracotta"), rockmix(-1.0, -0.4)), S("terracotta")],
    "basalt": [(S("smooth_basalt"), rockmix(0.15)), (S("blackstone"), rockmix(-1.0, -0.5)), S("basalt", axis="y")],
    "volcanic": [(S("tuff"), rockmix(0.25)), (S("smooth_basalt"), rockmix(-1.0, -0.35)), S("andesite")],
    "chalk": [(S("diorite"), rockmix(0.35)), S("calcite")],
    "quartzite": [(S("smooth_sandstone"), rockmix(0.3)), (S("andesite"), rockmix(-1.0, -0.2)), S("stone")],
    "laterite": [(S("red_terracotta"), rockmix(0.1)), (S("orange_terracotta"), rockmix(-0.4, 0.1)), S("stone")],
    "ice": [(S("blue_ice"), rockmix(0.35)), S("packed_ice")],
    "mossy": [(S("mossy_cobblestone"), rockmix(0.3)), (S("andesite"), rockmix(-1.0, -0.3)), S("stone")],
    "mountain": [  # regional geology varies on a ~kilometre scale
        ([(S("granite"), rockmix(0.4)), (S("diorite"), rockmix(-1.0, -0.5)), S("stone")], broad(0.35)),
        ([(S("calcite"), rockmix(0.35)), (S("diorite"), rockmix(-1.0, -0.4)), S("stone")], broad(-1.0, -0.45)),
        ([(S("deepslate", axis="y"), rockmix(0.25)), (S("tuff"), rockmix(-1.0, -0.4)), S("andesite")], broad(-0.45, -0.2)),
        [(S("andesite"), rockmix(0.2)), (S("tuff"), rockmix(-1.0, -0.55)), S("stone")],
    ],
}

SEA_FLOOR = {
    "temperate": [(S("gravel"), fine(0.3)), (S("clay"), fine(-1.0, -0.55)), S("sand")],
    "cold": [(S("sand"), fine(0.35)), (S("clay"), fine(-1.0, -0.6)), S("gravel")],
    "tropic": [(S("gravel"), fine(0.62)), S("sand")],
    "mud": [(S("clay"), fine(0.3)), S("mud")],
    "lake": [(S("gravel"), fine(0.25)), (S("sand"), fine(-1.0, -0.35)), (S("clay"), fine(-0.35, -0.1)), S("mud")],
    "peat": [(S("clay"), fine(0.45)), S("mud")],
    "rocky": [(S("gravel"), fine(0.0)), S("cobblestone")],
}

GRASS = S("grass_block", snowy=False)
PODZOL = S("podzol", snowy=False)
DIRT, COARSE, ROOTED = S("dirt"), S("coarse_dirt"), S("rooted_dirt")
SAND, RSAND, GRAVEL, CLAY, MUD, PMUD = S("sand"), S("red_sand"), S("gravel"), S("clay"), S("mud"), S("packed_mud")
SNOW_BLOCK, POWDER, PICE, BICE = S("snow_block"), S("powder_snow"), S("packed_ice"), S("blue_ice")
MOSS = S("moss_block")

# ---------------------------------------------------------------------------
# Mob spawn presets
# ---------------------------------------------------------------------------


def m(t, w, lo, hi):
    return {"type": mc(t), "weight": w, "minCount": lo, "maxCount": hi}


def monsters(kind="std"):
    base = {"spider": (100, 4, 4), "zombie": (95, 4, 4), "zombie_villager": (5, 1, 1), "skeleton": (100, 4, 4),
            "creeper": (100, 4, 4), "slime": (100, 4, 4), "enderman": (10, 1, 4), "witch": (5, 1, 1)}
    extra = {}
    if kind == "desert":
        base["zombie"] = (19, 4, 4); base["zombie_villager"] = (1, 1, 1); base["skeleton"] = (50, 4, 4)
        extra = {"husk": (80, 4, 4), "parched": (50, 4, 4)}
    elif kind == "cold":
        base["skeleton"] = (20, 4, 4)
        extra = {"stray": (80, 4, 4)}
    elif kind == "swamp":
        base["skeleton"] = (70, 4, 4)
        extra = {"bogged": (30, 4, 4)}
    elif kind == "ocean":
        extra = {"drowned": (5, 1, 1)}
    elif kind == "river":
        extra = {"drowned": (60, 1, 1)}
    out = [m(k, *v) for k, v in base.items()]
    out += [m(k, *v) for k, v in extra.items()]
    return out


FARM = [("sheep", 12, 4, 4), ("pig", 10, 4, 4), ("chicken", 10, 4, 4), ("cow", 8, 4, 4)]

CREATURES = {
    "grassland": FARM + [("horse", 5, 2, 6), ("donkey", 1, 1, 3), ("rabbit", 4, 2, 3)],
    "steppe": [("sheep", 12, 4, 4), ("cow", 6, 2, 4), ("horse", 8, 2, 6), ("donkey", 2, 1, 3), ("rabbit", 6, 2, 3)],
    "forest": FARM + [("wolf", 5, 4, 4), ("rabbit", 4, 2, 3)],
    "deciduous": FARM + [("wolf", 3, 2, 4), ("rabbit", 4, 2, 3), ("fox", 2, 2, 3)],
    "boreal": FARM + [("wolf", 8, 4, 4), ("rabbit", 4, 2, 3), ("fox", 8, 2, 4)],
    "rainforest": FARM + [("wolf", 4, 2, 4), ("fox", 3, 2, 3), ("rabbit", 2, 2, 3)],
    "tundra": [("rabbit", 10, 2, 3), ("fox", 4, 2, 3), ("sheep", 4, 2, 4)],
    "arctic": [("rabbit", 10, 2, 3), ("fox", 4, 1, 2), ("polar_bear", 1, 1, 2)],
    "alpine": [("goat", 10, 1, 3), ("sheep", 6, 2, 4), ("rabbit", 4, 2, 3)],
    "highland": [("llama", 8, 2, 6), ("goat", 4, 1, 3), ("rabbit", 4, 2, 3)],
    "savanna": FARM + [("horse", 3, 2, 6), ("donkey", 2, 1, 2), ("armadillo", 10, 2, 3)],
    "desert": [("rabbit", 12, 2, 3), ("camel", 1, 1, 1)],
    "scrub": [("rabbit", 10, 2, 3), ("armadillo", 4, 1, 2), ("sheep", 4, 2, 4), ("goat", 2, 1, 2)],
    "jungle": FARM + [("parrot", 40, 1, 2), ("ocelot", 2, 1, 3)],
    "bamboo": FARM + [("parrot", 30, 1, 2), ("panda", 3, 1, 2), ("ocelot", 2, 1, 3)],
    "wetland": FARM + [("frog", 10, 2, 5)],
    "marsh": [("frog", 12, 2, 5), ("cow", 4, 2, 4), ("sheep", 4, 2, 4)],
    "beach": [("turtle", 5, 2, 5)],
    "none": [],
    "polar_ice": [("polar_bear", 1, 1, 2)],
    "badlands": FARM + [("armadillo", 6, 1, 2)],
}

WATER_LIFE = {
    "reef": ([("pufferfish", 15, 1, 3), ("tropical_fish", 30, 8, 8)], [("nautilus", 5, 1, 1), ("squid", 6, 1, 4), ("dolphin", 2, 1, 2)]),
    "tropic": ([("pufferfish", 10, 1, 3), ("tropical_fish", 25, 8, 8)], [("nautilus", 4, 1, 1), ("squid", 10, 4, 4), ("dolphin", 2, 1, 2)]),
    "temperate": ([("cod", 15, 3, 6)], [("squid", 10, 1, 4), ("dolphin", 1, 1, 2)]),
    "cold": ([("cod", 15, 3, 6), ("salmon", 15, 1, 5)], [("squid", 3, 1, 4), ("nautilus", 2, 1, 1)]),
    "polar": ([("salmon", 15, 1, 5)], [("squid", 1, 1, 4)]),
    "fresh": ([("salmon", 5, 1, 5)], [("squid", 1, 1, 2)]),
    "fresh_warm": ([("tropical_fish", 15, 4, 6)], []),
    "mangrove": ([("tropical_fish", 25, 8, 8)], []),
    "none": ([], []),
}


def spawners(creature="grassland", monster="std", water="none", axolotls=False):
    amb, wcr = WATER_LIFE[water]
    return {
        "ambient": [m("bat", 10, 8, 8)],
        "axolotls": [m("axolotl", 10, 4, 6)] if axolotls else [],
        "creature": [m(*c) for c in CREATURES[creature]],
        "misc": [],
        "monster": monsters(monster),
        "underground_water_creature": [m("glow_squid", 10, 4, 6)],
        "water_ambient": [m(*c) for c in amb],
        "water_creature": [m(*c) for c in wcr],
    }


# ---------------------------------------------------------------------------
# Biome record
# ---------------------------------------------------------------------------

class Biome:
    def __init__(self, key, name, group, *, temp, downfall, precip=True, frozen=False,
                 grass, foliage, dry=None, water="temperate", sky="temperate", fog="temperate",
                 grass_mod=None, fog_end=None, fog_start=None, water_fog_mul=None, particles=None,
                 music=None, surface=None, spawns=None, tags=(), creature_prob=None,
                 burnout=False, golem_melts=False, carvers=("cave", "cave_extra_underground", "canyon"),
                 ocean=False, mountain=False, notes=""):
        self.key, self.name, self.group = key, name, group
        self.id = td(key)
        self.temp, self.downfall, self.precip, self.frozen = temp, downfall, precip, frozen
        self.grass, self.foliage, self.dry = grass, foliage, dry
        self.water = WATER[water] if isinstance(water, str) else water
        self.sky = SKY.get(sky, sky)
        self.fog = FOG.get(fog, fog)
        self.grass_mod = grass_mod
        self.fog_end, self.fog_start, self.water_fog_mul = fog_end, fog_start, water_fog_mul
        self.particles = particles or []
        self.music = music
        self.surface = surface
        self.spawns = spawns or spawners()
        self.tags = set(tags)
        self.creature_prob = creature_prob
        self.burnout, self.golem_melts = burnout, golem_melts
        self.carvers = [mc(c) for c in carvers]
        self.ocean, self.mountain = ocean, mountain
        self.sink = F.FeatureSink(self.id)


BIOMES: list[Biome] = []
VEG_FUNCS = {}


def B(*a, **k):
    b = Biome(*a, **k)
    b.ctor = (a, dict(k))
    b.base = b.key            # the biome this one is a variant of (itself for the original set)
    BIOMES.append(b)
    return b


def V(parent, key, name, *, surface=None, surf=None, tags_add=(), tags_remove=(), **over):
    """A regional variant of `parent`: the parent's record (climate, colours, music, spawns, tags,
    ground) with the given fields replaced. `surf` replaces single ground layers of the parent's
    Surface (top, under, steep, ...); `surface` replaces the whole Surface."""
    import copy
    p = next(b for b in BIOMES if b.key == parent)
    a, k = p.ctor
    k = dict(k)
    k.update(over)
    if surface is None:
        surface = copy.copy(p.surface)
        for attr, val in (surf or {}).items():
            setattr(surface, attr, val)
    k["surface"] = surface
    k["tags"] = (set(k.get("tags", ())) | set(tags_add)) - set(tags_remove)
    b = Biome(key, name, p.group, **k)
    b.ctor = ((key, name, p.group), k)
    b.base = parent
    BIOMES.append(b)
    return b


def veg(key):
    def deco(f):
        VEG_FUNCS[key] = f
        return f
    return deco


# Tags shorthands
LAND = {"is_overworld", "stronghold_biased_to", "has_structure/mineshaft", "has_structure/trial_chambers",
        "has_structure/stronghold"}
SEA = {"is_overworld", "is_ocean", "water_on_map_outlines", "has_structure/shipwreck",
       "has_structure/ruined_portal_ocean", "has_structure/trial_chambers", "required_ocean_monument_surrounding",
       "has_structure/stronghold"}
STD_PORTAL = {"has_structure/ruined_portal_standard"}


def tags(*groups, extra=()):
    out = set()
    for g in groups:
        out |= set(g)
    out |= set(extra)
    return out


# Music shorthands
MUS = lambda n: f"minecraft:music.overworld.{n}"


# ===========================================================================
# 1. Mediterranean & Shrublands
# ===========================================================================

B("desert_chaparral", "Desert Chaparral", 1, temp=1.4, downfall=0.2,
  grass="#ada062", foliage="#7f8656", dry="#9a7f50", water="desert", sky="dry", fog="dry",
  music=MUS("badlands"), golem_melts=True,
  surface=Surface(
      top=[(SAND, mid(0.3)), (GRASS, fine(-0.15, 0.2)), (GRAVEL, fine(0.6)), COARSE],
      under=[(SAND, mid(0.3)), COARSE], deep=S("sandstone"), deep_depth=4, steep=ROCK["granite"],
      wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("scrub", "desert"),
  tags=tags(LAND, STD_PORTAL, extra={"spawns_warm_variant_farm_animals", "has_structure/village_desert",
                                     "has_structure/pillager_outpost", "spawns_gold_rabbits"}))

B("coastal_sage_scrub", "Coastal Sage Scrub", 1, temp=1.0, downfall=0.35,
  grass="#a9a466", foliage="#8e9b80", dry="#94845b", water="temperate", sky="coast", fog="coast",
  fog_end=420.0,
  surface=Surface(top=[(COARSE, fine(0.25)), (S("sand"), mid(0.5)), GRASS], under=DIRT,
                  steep=[(S("smooth_sandstone"), rockmix(0.2)), (S("diorite"), rockmix(-1.0, -0.4)), S("sandstone")],
                  wet_top=SEA_FLOOR["temperate"]),
  spawns=spawners("scrub"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "has_structure/pillager_outpost"}))

B("chamise_chaparral", "Interior (Chamise) Chaparral", 1, temp=1.2, downfall=0.3,
  grass="#a59a5c", foliage="#5f6d40", dry="#8a7449", water="lake", sky="dry", fog="dry", burnout=True,
  surface=Surface(top=[(COARSE, fine(0.0)), (GRAVEL, fine(-1.0, -0.6)), GRASS], under=COARSE,
                  steep=ROCK["granite"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("scrub"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_savanna", "has_structure/pillager_outpost"}))

B("maritime_chaparral", "Maritime Chaparral", 1, temp=0.9, downfall=0.5,
  grass="#8f9a5a", foliage="#5d6e44", dry="#86704a", water="temperate", sky="fog", fog="fog",
  fog_end=230.0, fog_start=20.0,
  surface=Surface(top=[(SAND, mid(0.15)), (COARSE, fine(0.35)), GRASS], under=[(SAND, mid(0.15)), DIRT],
                  deep=SAND, deep_depth=2, steep=ROCK["sandstone"], wet_top=SEA_FLOOR["temperate"]),
  spawns=spawners("scrub"),
  tags=tags(LAND, STD_PORTAL))

B("montane_chaparral", "Montane Chaparral", 1, temp=0.7, downfall=0.4,
  grass="#949a5e", foliage="#5c6c42", dry="#8a7449", water="glacial", sky="alpine", fog="alpine",
  music=MUS("stony_peaks"), mountain=True,
  surface=Surface(top=[(COARSE, fine(0.15)), (GRAVEL, fine(-1.0, -0.55)), GRASS], under=COARSE,
                  steep=ROCK["granite"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("alpine"),
  tags=tags(LAND, extra={"is_mountain", "has_structure/ruined_portal_mountain"}))

B("fynbos", "Fynbos", 1, temp=1.0, downfall=0.45,
  grass="#9c9c5b", foliage="#6d7b51", dry="#8d7b52", water="tannin", sky="coast", fog="coast",
  surface=Surface(top=[(SAND, mid(0.1)), (COARSE, fine(0.3)), GRASS], under=[(SAND, mid(0.1)), COARSE],
                  steep=ROCK["quartzite"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("scrub"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains"}))

B("mallee", "Mallee", 1, temp=1.3, downfall=0.25,
  grass="#b19f60", foliage="#8a9a72", dry="#9a7d4e", water="silty", sky="dry", fog="desert", golem_melts=True,
  surface=Surface(top=[(RSAND, mid(-0.1)), (COARSE, fine(0.4)), GRASS], under=[(RSAND, mid(-0.1)), COARSE],
                  deep=S("red_sandstone"), deep_depth=3, steep=ROCK["ironstone"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("scrub"),
  tags=tags(LAND, STD_PORTAL, extra={"spawns_warm_variant_farm_animals", "has_structure/village_savanna"}))

# ===========================================================================
# 2. Temperate rainforests
# ===========================================================================

B("perhumid_rainforest", "Perhumid (Classic) Rainforest", 2, temp=0.45, downfall=1.0,
  grass="#5d8a3d", foliage="#4b7a34", dry="#7a6a44", water="boreal", sky="humid", fog="humid",
  fog_end=190.0, fog_start=12.0, music=MUS("old_growth_taiga"),
  surface=Surface(top=[(PODZOL, fine(0.05)), (MOSS, fine(-1.0, -0.4)), GRASS], under=DIRT,
                  steep=ROCK["mossy"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("rainforest"),
  tags=tags(LAND, STD_PORTAL, extra={"is_forest", "is_taiga", "has_structure/trail_ruins",
                                     "has_structure/village_taiga"}))

B("redwood_rainforest", "Seasonal (Redwood) Rainforest", 2, temp=0.48, downfall=0.85,
  grass="#64913f", foliage="#4e7d35", dry="#7d6a42", water="lake", sky="fog", fog="fog",
  fog_end=240.0, fog_start=16.0, music=MUS("old_growth_taiga"),
  surface=Surface(top=[(PODZOL, fine(-0.25)), (COARSE, fine(-1.0, -0.65)), GRASS], under=DIRT,
                  steep=ROCK["dark"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("rainforest"),
  tags=tags(LAND, STD_PORTAL, extra={"is_forest", "is_taiga", "has_structure/trail_ruins"}))

B("boreal_rainforest", "Boreal (Cold) Rainforest", 2, temp=0.3, downfall=0.95,
  grass="#5f8642", foliage="#4f7638", dry="#786846", water="boreal", sky="humid", fog="humid",
  fog_end=210.0, fog_start=12.0, music=MUS("old_growth_taiga"),
  surface=Surface(top=[(MOSS, fine(0.15)), (PODZOL, fine(-1.0, -0.2)), GRASS], under=DIRT,
                  steep=ROCK["mossy"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("boreal"),
  tags=tags(LAND, STD_PORTAL, extra={"is_forest", "is_taiga", "spawns_cold_variant_farm_animals",
                                     "has_structure/trail_ruins"}))

B("valdivian_rainforest", "Warm-Temperate (Valdivian/Kiwi) Rainforest", 2, temp=0.48, downfall=1.0,
  grass="#5a8f3a", foliage="#3f7a2e", dry="#77683f", water="tannin", sky="humid", fog="humid",
  fog_end=210.0, fog_start=14.0, music=MUS("jungle"), burnout=True,
  surface=Surface(top=[(MOSS, fine(0.3)), (PODZOL, fine(-1.0, -0.35)), GRASS], under=DIRT,
                  steep=ROCK["mossy"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("rainforest"),
  tags=tags(LAND, extra={"is_forest", "has_structure/ruined_portal_jungle"}))

B("cloud_forest", "Montane (Cloud) Rainforest", 2, temp=0.75, downfall=1.0,
  grass="#5b9440", foliage="#457f31", dry="#76683e", water="glacial", sky="#a8b8c4", fog="#d4dbdc",
  fog_end=112.0, fog_start=0.0, music=MUS("lush_caves"), burnout=True, mountain=True,
  particles=[("minecraft:spore_blossom_air", 0.004)],
  surface=Surface(top=[(MOSS, fine(-0.1)), (PODZOL, fine(-1.0, -0.5)), GRASS], under=DIRT,
                  steep=ROCK["mossy"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("jungle"),
  tags=tags(LAND, extra={"is_forest", "is_jungle", "is_mountain", "has_structure/ruined_portal_jungle"}))

# ===========================================================================
# 3. Steppes & shortgrass prairies
# ===========================================================================

B("cold_steppe", "Cold Steppe", 3, temp=0.45, downfall=0.25,
  grass="#a1a061", foliage="#8a8f57", dry="#9b875a", water="lake", sky="dry", fog="dry",
  surface=Surface(top=[(COARSE, fine(0.35)), (GRAVEL, fine(-1.0, -0.7)), GRASS], under=DIRT,
                  steep=ROCK["grey"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("steppe"),
  tags=tags(LAND, STD_PORTAL, extra={"spawns_cold_variant_farm_animals", "has_structure/village_plains",
                                     "has_structure/pillager_outpost"}))

B("shortgrass_prairie", "Temperate Shortgrass Prairie", 3, temp=0.8, downfall=0.3,
  grass="#a19f5e", foliage="#8b9256", dry="#9a8454", water="lake", sky="dry", fog="dry",
  surface=Surface(top=[(COARSE, fine(0.55)), GRASS], under=DIRT, steep=ROCK["sandstone"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("grassland"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "has_structure/pillager_outpost"}))

B("warm_steppe", "Subtropical (Warm) Steppe", 3, temp=1.5, downfall=0.2,
  grass="#b2a25f", foliage="#8f9050", dry="#a0814f", water="silty", sky="dry", fog="desert", golem_melts=True,
  surface=Surface(top=[(COARSE, fine(0.2)), (RSAND, mid(0.4)), GRASS], under=[(RSAND, mid(0.4)), COARSE],
                  steep=ROCK["sandstone"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("savanna"),
  tags=tags(LAND, STD_PORTAL, extra={"spawns_warm_variant_farm_animals", "has_structure/village_savanna",
                                     "has_structure/pillager_outpost"}))

B("alpine_steppe", "Alpine Steppe", 3, temp=0.3, downfall=0.2,
  grass="#a2a064", foliage="#868e58", dry="#94825a", water="glacial", sky="alpine", fog="alpine",
  music=MUS("stony_peaks"), mountain=True,
  surface=Surface(top=[(GRAVEL, fine(0.4)), (COARSE, fine(-1.0, -0.4)), GRASS], under=COARSE,
                  steep=ROCK["alpine"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("highland"),
  tags=tags(LAND, extra={"is_mountain", "spawns_cold_variant_farm_animals", "has_structure/ruined_portal_mountain"}))

B("shrub_steppe", "Shrub-Steppe", 3, temp=0.6, downfall=0.25,
  grass="#a9a46b", foliage="#97a088", dry="#9b8a60", water="lake", sky="dry", fog="dry",
  surface=Surface(top=[(COARSE, fine(0.1)), GRASS], under=DIRT, steep=ROCK["basalt"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("steppe"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "has_structure/pillager_outpost"}))

# ===========================================================================
# 4. Deserts
# ===========================================================================

B("hot_desert", "Subtropical (Hot) Desert", 4, temp=2.0, downfall=0.0, precip=False,
  grass="#b9a46a", foliage="#9c9862", dry="#a8864f", water="desert", sky="desert", fog="desert",
  music=MUS("desert"), golem_melts=True,
  surface=Surface(
      top=[(GRAVEL, broad(0.45)), (RSAND, broad(-1.0, -0.25)), SAND],
      under=[(GRAVEL, broad(0.45)), (RSAND, broad(-1.0, -0.25)), SAND],
      deep=[(S("red_sandstone"), broad(-1.0, -0.25)), S("sandstone")], deep_depth=6,
      steep=[(ROCK["redrock"], broad(-1.0, -0.2)), ROCK["sandstone"]], wet_top=[SAND]),
  spawns=spawners("desert", "desert"),
  tags=tags(LAND, extra={"has_structure/desert_pyramid", "has_structure/village_desert",
                         "has_structure/pillager_outpost", "has_structure/ruined_portal_desert",
                         "spawns_gold_rabbits", "spawns_warm_variant_farm_animals"}))

B("cold_desert", "Cold Desert", 4, temp=0.6, downfall=0.05, precip=False,
  grass="#ad9f6c", foliage="#939164", dry="#9c8458", water="desert", sky="desert", fog="dry",
  music=MUS("desert"),
  surface=Surface(
      top=[(SAND, broad(0.3)), (RSAND, mid(-1.0, -0.45)), (COARSE, fine(0.35)), GRAVEL],
      under=[(SAND, broad(0.3)), COARSE], deep=S("sandstone"), deep_depth=2,
      steep=[(ROCK["redrock"], broad(-1.0, -0.3)), ROCK["grey"]], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("desert", "desert"),
  tags=tags(LAND, extra={"has_structure/village_desert", "has_structure/ruined_portal_desert",
                         "spawns_gold_rabbits"}))

B("coastal_desert", "Coastal Desert", 4, temp=1.2, downfall=0.0, precip=False,
  grass="#ad9e6c", foliage="#94946a", dry="#9c8458", water="temperate", sky="fog", fog="#d9dcdc",
  fog_end=300.0, fog_start=24.0, music=MUS("desert"),
  surface=Surface(
      top=[(RSAND, broad(0.35)), (GRAVEL, mid(-1.0, -0.4)), (S("light_gray_terracotta"), fine(0.6)), SAND],
      under=[(RSAND, broad(0.35)), SAND], deep=S("sandstone"), deep_depth=4,
      steep=[(ROCK["granite"], broad(0.0)), ROCK["sandstone"]], wet_top=SEA_FLOOR["temperate"]),
  spawns=spawners("desert", "desert"),
  tags=tags(LAND, extra={"has_structure/desert_pyramid", "has_structure/ruined_portal_desert", "spawns_gold_rabbits"}))

B("polar_desert", "Polar Desert", 4, temp=-0.3, downfall=0.1,
  grass="#9d9a78", foliage="#8b8f6d", dry="#8f8466", water="cold_sea", sky="polar", fog="polar",
  music=MUS("snowy_slopes"),
  surface=Surface(
      top=[(SNOW_BLOCK, mid(0.4)), (COARSE, fine(0.3)), (S("stone"), fine(-1.0, -0.55)), GRAVEL],
      under=GRAVEL, steep=ROCK["grey"], wet_top=SEA_FLOOR["cold"]),
  spawns=spawners("arctic", "cold"), creature_prob=0.05,
  tags=tags(LAND, extra={"spawns_snow_foxes", "spawns_white_rabbits", "spawns_cold_variant_farm_animals",
                         "spawns_cold_variant_frogs", "has_structure/igloo", "has_structure/ruined_portal_mountain"}))

B("puna_desert", "High-Altitude (Puna) Desert", 4, temp=0.3, downfall=0.05, precip=False,
  grass="#ae9d68", foliage="#8e8f5c", dry="#9a8257", water="salt", sky="#3f80e2", fog="alpine",
  music=MUS("stony_peaks"), mountain=True,
  surface=Surface(
      top=[(RSAND, broad(0.3)), (GRAVEL, fine(0.25)), (S("tuff"), fine(-1.0, -0.6)), COARSE],
      under=COARSE, steep=ROCK["volcanic"], wet_top=[(S("calcite"), fine(0.0)), MUD]),
  spawns=spawners("highland"),
  tags=tags(LAND, extra={"is_mountain", "has_structure/ruined_portal_mountain"}))

# ===========================================================================
# 5. Forests
# ===========================================================================

B("tropical_rainforest", "Tropical Moist Forest (True Jungle)", 5, temp=0.95, downfall=0.95,
  grass="#5aa03a", foliage="#3c8c2b", dry="#7b6a37", water="tropic_fresh", sky="tropic", fog="tropic",
  fog_end=300.0, fog_start=24.0, music=MUS("jungle"), burnout=True,
  surface=Surface(top=[(PODZOL, fine(0.2)), (MUD, fine(-1.0, -0.65)), GRASS], under=DIRT,
                  deep=[(S("red_terracotta"), rockmix(0.0)), S("orange_terracotta")], deep_depth=3,
                  steep=ROCK["laterite"], wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("jungle"),
  tags=tags(LAND, extra={"is_jungle", "is_forest", "has_structure/jungle_temple", "has_structure/ruined_portal_jungle",
                         "has_structure/trail_ruins", "spawns_warm_variant_farm_animals", "spawns_warm_variant_frogs"}))

B("monsoon_forest", "Tropical Dry (Monsoon) Forest", 5, temp=1.1, downfall=0.6,
  grass="#8ea044", foliage="#6f9637", dry="#94733c", water="silty", sky="tropic", fog="dry",
  music=MUS("bamboo_jungle"), burnout=True,
  surface=Surface(top=[(COARSE, fine(0.25)), GRASS], under=DIRT,
                  deep=S("red_terracotta"), deep_depth=2, steep=ROCK["laterite"], wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("bamboo"),
  tags=tags(LAND, extra={"is_jungle", "is_forest", "has_structure/jungle_temple", "has_structure/ruined_portal_jungle",
                         "spawns_warm_variant_farm_animals"}))

B("temperate_deciduous_forest", "Temperate Deciduous Forest", 5, temp=0.7, downfall=0.8,
  grass="#6b9a42", foliage="#5a8d38", dry="#8c6b3e", water="lake", sky="temperate", fog="temperate",
  music=MUS("forest"),
  surface=Surface(top=[(PODZOL, fine(0.5)), (COARSE, fine(-1.0, -0.7)), GRASS], under=DIRT,
                  steep=ROCK["limestone"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("deciduous"),
  tags=tags(LAND, STD_PORTAL, extra={"is_forest", "has_structure/woodland_mansion", "has_structure/village_plains"}))

B("boreal_forest", "Boreal Forest (True Taiga)", 5, temp=0.25, downfall=0.6,
  grass="#78904f", foliage="#5d7d42", dry="#7f6c49", water="boreal", sky="boreal", fog="boreal",
  music=MUS("old_growth_taiga"),
  surface=Surface(top=[(PODZOL, fine(-0.1)), (MOSS, fine(-1.0, -0.6)), (COARSE, fine(0.6)), GRASS], under=DIRT,
                  steep=ROCK["granite"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("boreal"),
  tags=tags(LAND, STD_PORTAL, extra={"is_taiga", "is_forest", "has_structure/village_taiga", "has_structure/trail_ruins",
                                     "has_structure/pillager_outpost", "spawns_cold_variant_farm_animals",
                                     "spawns_cold_variant_frogs"}))

B("subtropical_evergreen_forest", "Subtropical Evergreen (Humid) Forest", 5, temp=0.9, downfall=0.9,
  grass="#64983e", foliage="#4b8a31", dry="#806b3c", water="lake", sky="humid", fog="humid",
  fog_end=360.0, fog_start=32.0, music=MUS("cherry_grove"), burnout=True,
  surface=Surface(top=[(PODZOL, fine(0.3)), GRASS], under=DIRT, deep=S("red_terracotta"), deep_depth=1,
                  steep=ROCK["karst"], wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("bamboo"),
  tags=tags(LAND, STD_PORTAL, extra={"is_forest", "has_structure/woodland_mansion"}))

# ===========================================================================
# 6. Plains & tallgrass
# ===========================================================================

B("tallgrass_prairie", "Tallgrass Prairie", 6, temp=0.8, downfall=0.6,
  grass="#82a04b", foliage="#6f9442", dry="#977c4b", water="lake", sky="temperate", fog="temperate",
  music=MUS("meadow"),
  surface=Surface(top=GRASS, under=DIRT, steep=ROCK["limestone"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("grassland"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "has_structure/pillager_outpost"}))

B("wet_meadow", "Wet Meadow", 6, temp=0.6, downfall=0.85,
  grass="#6a9c45", foliage="#5a8f3c", dry="#836b42", water="marsh", sky="temperate", fog="wet",
  music=MUS("meadow"),
  surface=Surface(top=[(MUD, pool(0.45)), (MOSS, fine(0.6)), GRASS], under=[(MUD, pool(0.3)), DIRT],
                  steep=ROCK["grey"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("wetland"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "water_on_map_outlines"}))

B("heathland", "Heathland / Moorland", 6, temp=0.45, downfall=0.8,
  grass="#8a8f55", foliage="#6e7a45", dry="#7f6a46", water="tannin", sky="fog", fog="fog",
  fog_end=380.0, fog_start=30.0,
  surface=Surface(top=[(PODZOL, fine(0.0)), (COARSE, fine(-1.0, -0.6)), GRASS], under=[(MUD, pool(0.5)), DIRT],
                  steep=ROCK["granite"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("tundra"),
  tags=tags(LAND, STD_PORTAL, extra={"is_hill", "has_structure/village_plains"}))

B("flooded_grassland", "Flooded Grassland (Pampas)", 6, temp=0.9, downfall=0.85,
  grass="#7ea347", foliage="#6c963e", dry="#917644", water="silty", sky="humid", fog="wet",
  surface=Surface(top=[(MUD, pool(0.35)), GRASS], under=[(MUD, pool(0.2)), DIRT], steep=ROCK["grey"],
                  wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("wetland"),
  tags=tags(LAND, STD_PORTAL, extra={"water_on_map_outlines", "spawns_warm_variant_frogs"}))

B("subalpine_meadow", "Subalpine Meadow", 6, temp=0.45, downfall=0.75,
  grass="#76a04b", foliage="#5f8a40", dry="#86704a", water="glacial", sky="alpine", fog="alpine",
  music=MUS("meadow"), mountain=True,
  surface=Surface(top=[(GRAVEL, fine(0.65)), GRASS], under=DIRT, steep=ROCK["mountain"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("alpine"),
  tags=tags(LAND, extra={"is_mountain", "has_structure/village_plains", "has_structure/ruined_portal_mountain"}))

# ===========================================================================
# 7. Tundras
# ===========================================================================

B("high_arctic_tundra", "High Arctic Tundra", 7, temp=0.05, downfall=0.3,
  grass="#9a9a68", foliage="#83875c", dry="#8a7c5a", water="cold_sea", sky="polar", fog="polar",
  music=MUS("snowy_slopes"), frozen=False,
  surface=Surface(
      top=[(SNOW_BLOCK, mid(0.3)), (GRAVEL, fine(0.15)), (MOSS, fine(-1.0, -0.55)), (COARSE, fine(-0.55, -0.25)), GRASS],
      under=[(GRAVEL, fine(0.15)), DIRT], steep=ROCK["grey"], wet_top=SEA_FLOOR["cold"]),
  spawns=spawners("arctic", "cold"), creature_prob=0.07,
  tags=tags(LAND, STD_PORTAL, extra={"spawns_snow_foxes", "spawns_white_rabbits", "spawns_cold_variant_farm_animals",
                                     "spawns_cold_variant_frogs", "has_structure/igloo", "has_structure/village_snowy"}))

B("shrub_tundra", "Low Arctic Tundra (Shrub Tundra)", 7, temp=0.2, downfall=0.5,
  grass="#8e9a59", foliage="#71844a", dry="#8a6f48", water="boreal", sky="polar", fog="polar",
  music=MUS("snowy_slopes"),
  surface=Surface(top=[(MOSS, fine(0.2)), (PODZOL, fine(-1.0, -0.45)), GRASS], under=[(MUD, pool(0.4)), DIRT],
                  steep=ROCK["grey"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("tundra", "cold"),
  tags=tags(LAND, STD_PORTAL, extra={"spawns_cold_variant_farm_animals", "spawns_cold_variant_frogs",
                                     "has_structure/igloo", "has_structure/village_snowy"}))

B("alpine_tundra", "Alpine Tundra", 7, temp=0.2, downfall=0.5,
  grass="#8a9d58", foliage="#6e8549", dry="#86704a", water="glacial", sky="alpine", fog="alpine",
  music=MUS("stony_peaks"), mountain=True,
  surface=Surface(top=[(SNOW_BLOCK, mid(0.5)), (GRAVEL, fine(0.35)), (MOSS, fine(-1.0, -0.6)), GRASS],
                  under=[(GRAVEL, fine(0.35)), DIRT], steep=ROCK["mountain"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("alpine", "cold"),
  tags=tags(LAND, extra={"is_mountain", "spawns_cold_variant_farm_animals", "has_structure/ruined_portal_mountain"}))

B("forest_tundra", "Forest-Tundra (Ecotone)", 7, temp=0.2, downfall=0.5,
  grass="#88975a", foliage="#68804a", dry="#86704a", water="boreal", sky="boreal", fog="boreal",
  music=MUS("snowy_slopes"),
  surface=Surface(top=[(MOSS, fine(0.35)), (PODZOL, fine(-1.0, -0.3)), GRASS], under=[(MUD, pool(0.45)), DIRT],
                  steep=ROCK["granite"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("boreal", "cold"),
  tags=tags(LAND, STD_PORTAL, extra={"is_taiga", "spawns_cold_variant_farm_animals", "spawns_cold_variant_frogs",
                                     "has_structure/igloo", "has_structure/village_taiga"}))

# ===========================================================================
# 8. Savannas
# ===========================================================================

SAV_TOP = [(COARSE, fine(0.3)), (RSAND, mid(0.5)), GRASS]

B("open_savanna", "Typical (Open) Savanna", 8, temp=1.6, downfall=0.35,
  grass="#b6a75a", foliage="#8a9a45", dry="#a07f45", water="silty", sky="tropic", fog="dry", golem_melts=True,
  surface=Surface(top=SAV_TOP, under=DIRT, deep=S("red_terracotta"), deep_depth=1, steep=ROCK["granite"],
                  wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("savanna"),
  tags=tags(LAND, STD_PORTAL, extra={"is_savanna", "has_structure/village_savanna", "has_structure/pillager_outpost",
                                     "spawns_warm_variant_farm_animals"}))

B("wooded_savanna", "Wooded Savanna", 8, temp=1.4, downfall=0.5,
  grass="#a8a656", foliage="#78953f", dry="#9a7a42", water="silty", sky="tropic", fog="dry", golem_melts=True,
  surface=Surface(top=SAV_TOP, under=DIRT, deep=S("red_terracotta"), deep_depth=1, steep=ROCK["laterite"],
                  wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("savanna"),
  tags=tags(LAND, STD_PORTAL, extra={"is_savanna", "has_structure/village_savanna", "spawns_warm_variant_farm_animals"}))

B("thorn_savanna", "Thorn Savanna (Veld)", 8, temp=1.7, downfall=0.25,
  grass="#b9a660", foliage="#8a9248", dry="#a37f47", water="silty", sky="dry", fog="desert", golem_melts=True,
  surface=Surface(top=[(RSAND, mid(0.1)), (COARSE, fine(0.2)), GRASS], under=[(RSAND, mid(0.1)), COARSE],
                  deep=S("red_sandstone"), deep_depth=2, steep=ROCK["ironstone"], wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("savanna"),
  tags=tags(LAND, STD_PORTAL, extra={"is_savanna", "has_structure/village_savanna", "spawns_warm_variant_farm_animals",
                                     "spawns_gold_rabbits"}))

B("flooded_savanna", "Flooded Savanna (Pantanal)", 8, temp=1.3, downfall=0.85,
  grass="#86a646", foliage="#62943a", dry="#8c7041", water="tropic_fresh", sky="humid", fog="wet",
  surface=Surface(top=[(MUD, pool(0.3)), GRASS], under=[(MUD, pool(0.15)), DIRT], steep=ROCK["laterite"],
                  wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("wetland"),
  tags=tags(LAND, STD_PORTAL, extra={"is_savanna", "water_on_map_outlines", "spawns_warm_variant_farm_animals",
                                     "spawns_warm_variant_frogs", "has_structure/ruined_portal_swamp"}))

B("montane_savanna", "Montane Savanna", 8, temp=1.0, downfall=0.5,
  grass="#a1a35a", foliage="#7a9148", dry="#957a48", water="glacial", sky="alpine", fog="alpine",
  mountain=True,
  surface=Surface(top=[(COARSE, fine(0.35)), (GRAVEL, fine(-1.0, -0.65)), GRASS], under=DIRT,
                  steep=ROCK["granite"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("savanna"),
  tags=tags(LAND, extra={"is_savanna", "is_mountain", "has_structure/village_savanna",
                         "has_structure/ruined_portal_mountain"}))

# ===========================================================================
# 9. Wetlands
# ===========================================================================

B("mangrove_forest", "Mangrove Forest", 9, temp=1.0, downfall=0.9,
  grass="#6b9a3c", foliage="#5d8f2c", dry="#7b5334", water="mangrove", sky="tropic", fog="tropic",
  music=MUS("swamp"), burnout=True, water_fog_mul=0.7, grass_mod="swamp",
  surface=Surface(top=[(S("muddy_mangrove_roots", axis="y"), fine(0.45)), MUD], under=MUD, deep=CLAY, deep_depth=2,
                  steep=ROCK["grey"], wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("marsh", "swamp", "mangrove"),
  tags=tags(LAND, extra={"water_on_map_outlines", "allows_surface_slime_spawns", "spawns_warm_variant_frogs",
                         "spawns_warm_variant_farm_animals", "has_structure/ruined_portal_swamp",
                         "has_structure/swamp_hut"}))

B("peat_bog", "Peat Bog", 9, temp=0.5, downfall=0.9,
  grass="#9a9046", foliage="#6c7a3a", dry="#7b6334", water="tannin", sky="fog", fog="wet",
  fog_end=260.0, fog_start=20.0, music=MUS("swamp"), water_fog_mul=0.45,
  surface=Surface(top=[(PODZOL, fine(0.25)), (MUD, pool(0.4)), (S("rooted_dirt"), fine(-1.0, -0.65)), MOSS],
                  under=MUD, deep=MUD, deep_depth=4, steep=ROCK["grey"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("marsh", "swamp", "fresh"),
  tags=tags(LAND, extra={"water_on_map_outlines", "allows_surface_slime_spawns", "spawns_cold_variant_frogs",
                         "has_structure/ruined_portal_swamp"}))

B("freshwater_marsh", "Freshwater Marsh", 9, temp=0.75, downfall=0.9,
  grass="#6c9845", foliage="#5e8a3d", dry="#7f6a40", water="marsh", sky="temperate", fog="wet",
  music=MUS("swamp"), water_fog_mul=0.6,
  surface=Surface(top=[(MUD, pool(0.2)), GRASS], under=MUD, deep=CLAY, deep_depth=2, steep=ROCK["grey"],
                  wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("marsh", "swamp", "fresh"),
  tags=tags(LAND, extra={"water_on_map_outlines", "allows_surface_slime_spawns", "has_structure/swamp_hut",
                         "has_structure/ruined_portal_swamp"}))

B("deepwater_swamp", "Deepwater Swamp", 9, temp=0.85, downfall=0.95,
  grass="#6a8a3e", foliage="#5c7d35", dry="#7b5334", water="swamp", sky="humid", fog="wet",
  fog_end=280.0, fog_start=16.0, music=MUS("swamp"), water_fog_mul=0.5, grass_mod="swamp", burnout=True,
  surface=Surface(top=[(GRASS, pool(-1.0, -0.35)), MUD], under=MUD, deep=CLAY, deep_depth=3, steep=ROCK["grey"],
                  wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("marsh", "swamp", "fresh_warm"),
  tags=tags(LAND, extra={"water_on_map_outlines", "allows_surface_slime_spawns", "has_structure/swamp_hut",
                         "has_structure/ruined_portal_swamp", "spawns_warm_variant_frogs"}))

B("fen", "Fen", 9, temp=0.5, downfall=0.85,
  grass="#7c9a4c", foliage="#668a42", dry="#86704a", water="marsh", sky="temperate", fog="wet",
  music=MUS("swamp"),
  surface=Surface(top=[(MUD, pool(0.35)), (MOSS, fine(0.4)), GRASS], under=MUD, deep=CLAY, deep_depth=2,
                  steep=ROCK["limestone"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("marsh", "swamp", "fresh"),
  tags=tags(LAND, extra={"water_on_map_outlines", "allows_surface_slime_spawns", "spawns_cold_variant_frogs",
                         "has_structure/ruined_portal_swamp"}))

# ===========================================================================
# 10. Polar & ice
# ===========================================================================

B("ice_sheet", "Ice Sheet", 10, temp=-0.7, downfall=0.3,
  grass="#9aa88a", foliage="#8a9a7a", water="polar_sea", sky="polar", fog="#e4edf8",
  music=MUS("frozen_peaks"), particles=[("minecraft:snowflake", 0.0035)],
  surface=Surface(top=[(BICE, mid(0.5)), (POWDER, fine(0.62)), SNOW_BLOCK], under=[(BICE, mid(0.5)), PICE],
                  deep=PICE, deep_depth=30, steep=ROCK["ice"], wet_top=[PICE]),
  spawns=spawners("polar_ice", "cold"), creature_prob=0.02,
  tags=tags(LAND, extra={"spawns_snow_foxes", "spawns_white_rabbits", "has_structure/igloo"}))

B("ice_shelf", "Ice Shelf", 10, temp=-0.7, downfall=0.3, frozen=True,
  grass="#9aa88a", foliage="#8a9a7a", water="polar_sea", sky="polar", fog="#e4edf8",
  music=MUS("frozen_peaks"), particles=[("minecraft:snowflake", 0.0025)], ocean=True,
  surface=Surface(top=SEA_FLOOR["cold"], under=GRAVEL, wet_top=SEA_FLOOR["cold"]),
  spawns=spawners("polar_ice", "ocean", "polar"),
  tags=tags(SEA, extra={"polar_bears_spawn_on_alternate_blocks", "spawns_snow_foxes", "has_structure/ocean_ruin_cold"}))

B("pack_ice", "Pack Ice", 10, temp=-0.5, downfall=0.5, frozen=True,
  grass="#9aa88a", foliage="#8a9a7a", water="polar_sea", sky="polar", fog="polar",
  music=MUS("frozen_peaks"), ocean=True,
  surface=Surface(top=SEA_FLOOR["cold"], under=GRAVEL, wet_top=SEA_FLOOR["cold"]),
  spawns=spawners("polar_ice", "ocean", "polar"),
  tags=tags(SEA, extra={"polar_bears_spawn_on_alternate_blocks", "has_structure/ocean_ruin_cold"}))

B("nunataks", "Nunataks", 10, temp=-0.5, downfall=0.3,
  grass="#9a9a7a", foliage="#8a8f6d", water="polar_sea", sky="polar", fog="polar",
  music=MUS("jagged_peaks"), mountain=True,
  surface=Surface(top=[(SNOW_BLOCK, mid(0.1)), (GRAVEL, fine(0.5)), (S("andesite"), fine(-1.0, -0.4)), S("stone")],
                  under=S("stone"), steep=ROCK["dark"], wet_top=[PICE]),
  spawns=spawners("alpine", "cold"), creature_prob=0.03,
  tags=tags(LAND, extra={"is_mountain", "spawns_snow_foxes", "has_structure/ruined_portal_mountain"}))

# ===========================================================================
# 11. Azonal & geological anomalies
# ===========================================================================

B("geothermal_fields", "Geothermal Fields", 11, temp=0.9, downfall=0.4,
  grass="#9a9a52", foliage="#7a8746", dry="#8c7848", water="hot_spring", sky="volcanic", fog="#d7d6cc",
  fog_end=360.0, fog_start=24.0, music=MUS("sulfur_caves"),
  particles=[("minecraft:white_ash", 0.006)],
  surface=Surface(
      top=[(S("calcite"), mid(0.3)), (S("white_terracotta"), mid(0.1, 0.3)), (S("yellow_terracotta"), fine(0.55)),
           (S("orange_terracotta"), fine(-1.0, -0.65)), (S("tuff"), fine(-0.65, -0.4)), GRASS],
      under=[(S("calcite"), mid(0.1)), S("tuff")], deep=S("tuff"), deep_depth=6, steep=ROCK["volcanic"],
      wet_top=[(S("calcite"), fine(0.0)), (S("yellow_terracotta"), fine(-1.0, -0.5)), S("tuff")]),
  spawns=spawners("none"),
  tags=tags(LAND, extra={"has_structure/ruined_portal_mountain"}))

B("basalt_plains", "Basalt / Ash Plains", 11, temp=0.8, downfall=0.3,
  grass="#8f9558", foliage="#6f7c48", dry="#7d6c4a", water="lake", sky="volcanic", fog="volcanic",
  particles=[("minecraft:ash", 0.008)], music=MUS("stony_peaks"),
  surface=Surface(
      top=[(S("tuff"), mid(0.35)), (S("smooth_basalt"), fine(0.1)), (MOSS, fine(-1.0, -0.6)), (GRAVEL, fine(-0.6, -0.45)),
           S("basalt", axis="y")],
      under=[(S("tuff"), mid(0.35)), S("smooth_basalt")], deep=S("basalt", axis="y"), deep_depth=8,
      steep=ROCK["basalt"], wet_top=[(GRAVEL, fine(0.0)), S("smooth_basalt")]),
  spawns=spawners("none"),
  tags=tags(LAND, extra={"has_structure/ruined_portal_mountain"}))

B("lava_tubes", "Lava Tubes", 11, temp=0.8, downfall=0.4,
  grass="#879456", foliage="#657a45", dry="#7d6c4a", water="lake", sky="volcanic", fog="volcanic",
  music=MUS("dripstone_caves"),
  surface=Surface(
      top=[(S("smooth_basalt"), fine(-0.2)), (MOSS, fine(-1.0, -0.65)), (S("tuff"), mid(0.5)), S("basalt", axis="y")],
      under=S("smooth_basalt"), deep=[(S("blackstone"), rockmix(0.35)), S("basalt", axis="y")], deep_depth=14,
      steep=ROCK["basalt"], wet_top=[S("smooth_basalt")]),
  spawns=spawners("none"),
  tags=tags(LAND, extra={"has_structure/ruined_portal_mountain"}))

B("riparian_forest", "Riparian Forest", 11, temp=0.9, downfall=0.75,
  grass="#6c9a43", foliage="#5f9039", dry="#86704a", water="silty", sky="temperate", fog="wet",
  music=MUS("forest"),
  surface=Surface(top=[(SAND, pool(0.5)), (GRAVEL, stripe(0.45)), (MUD, fine(0.6)), GRASS], under=DIRT,
                  deep=SAND, deep_depth=2, steep=ROCK["sandstone"], wet_top=[(GRAVEL, fine(0.0)), SAND]),
  spawns=spawners("deciduous"),
  tags=tags(LAND, STD_PORTAL, extra={"is_forest", "water_on_map_outlines"}))

B("alluvial_fan", "Alluvial Fan", 11, temp=1.2, downfall=0.15, precip=False,
  grass="#ad9f62", foliage="#8b8f58", dry="#9a8257", water="desert", sky="desert", fog="desert",
  music=MUS("desert"), golem_melts=True,
  surface=Surface(top=[(GRAVEL, stripe(0.25)), (SAND, stripe(0.05, 0.25)), (S("cobblestone"), fine(0.6)), COARSE],
                  under=[(GRAVEL, stripe(0.0)), COARSE], deep=GRAVEL, deep_depth=6, steep=ROCK["granite"],
                  wet_top=[GRAVEL]),
  spawns=spawners("desert", "desert"),
  tags=tags(LAND, extra={"has_structure/ruined_portal_desert", "spawns_gold_rabbits"}))

B("badlands", "Badlands", 11, temp=2.0, downfall=0.0, precip=False,
  grass="#90814d", foliage="#9e814d", dry="#a2804a", water="silty", sky="desert", fog="desert",
  music=MUS("badlands"), golem_melts=True,
  surface=Surface(top=[(RSAND, fine(0.45)), (COARSE, fine(-1.0, -0.7)), BANDS], under=BANDS, deep=BANDS,
                  deep_depth=40, steep=BANDS, wet_top=[RSAND]),
  spawns=spawners("badlands", "std"), creature_prob=0.03,
  tags=tags(LAND, extra={"is_badlands", "has_structure/mineshaft_mesa", "has_structure/ruined_portal_desert",
                         "spawns_warm_variant_farm_animals"}))

B("slot_canyons", "Slot Canyons", 11, temp=1.8, downfall=0.05, precip=False,
  grass="#a8925a", foliage="#8e8452", dry="#a2804a", water="silty", sky="desert", fog="desert",
  music=MUS("badlands"), golem_melts=True,
  surface=Surface(top=[(RSAND, fine(0.3)), (S("smooth_red_sandstone"), mid(0.25)), S("red_sandstone")],
                  under=S("red_sandstone"), deep=[(BANDS, broad(0.25)), (S("orange_terracotta"), rockmix(0.3)),
                                                  S("red_sandstone")], deep_depth=60,
                  steep=[(S("orange_terracotta"), rockmix(0.25)), (S("smooth_red_sandstone"), rockmix(-1.0, -0.3)),
                         S("red_sandstone")], wet_top=[RSAND]),
  spawns=spawners("desert", "desert"),
  tags=tags(LAND, extra={"is_badlands", "has_structure/mineshaft_mesa", "has_structure/ruined_portal_desert"}))

B("karst_stone_forest", "Karst (Stone Forests)", 11, temp=0.85, downfall=0.8,
  grass="#6e9a45", foliage="#558a39", dry="#86704a", water="glacial", sky="humid", fog="humid",
  fog_end=420.0, fog_start=32.0, music=MUS("dripstone_caves"),
  surface=Surface(top=[(S("stone"), mid(0.3)), (S("andesite"), mid(0.15, 0.3)), (S("calcite"), fine(0.6)), GRASS],
                  under=[(S("stone"), mid(0.15)), DIRT], deep=S("calcite"), deep_depth=1, steep=ROCK["karst"],
                  wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("forest"),
  tags=tags(LAND, STD_PORTAL))

B("salt_flats", "Salt Flats (Playa)", 11, temp=1.6, downfall=0.0, precip=False,
  grass="#b8ab78", foliage="#a09c72", dry="#a28a5a", water="salt", sky="desert", fog="#e3e2dc",
  music=MUS("desert"), golem_melts=True,
  surface=Surface(top=[(S("white_terracotta"), fine(0.55)), (S("diorite"), fine(-1.0, -0.7)), S("calcite")],
                  under=[(S("calcite"), fine(0.0)), CLAY], deep=MUD, deep_depth=4, steep=ROCK["sandstone"],
                  wet_top=[S("calcite")]),
  spawns=spawners("none", "desert"),
  tags=tags(LAND, extra={"has_structure/ruined_portal_desert"}))

B("inselbergs", "Inselbergs (Monadnocks)", 11, temp=1.5, downfall=0.3,
  grass="#ab9e5e", foliage="#839248", dry="#9a7d4e", water="silty", sky="dry", fog="desert", golem_melts=True,
  music=MUS("badlands"), mountain=True,
  surface=Surface(top=[([(S("granite"), rockmix(0.0)), S("diorite")], broad(0.25)),
                       ([(S("red_terracotta"), rockmix(0.1)), S("orange_terracotta")], broad(-1.0, -0.25)),
                       (COARSE, fine(0.55)), [(S("granite"), rockmix(0.2)), S("stone")]],
                  under=[([S("red_terracotta")], broad(-1.0, -0.25)), S("granite")],
                  deep=[(S("red_sandstone"), broad(-1.0, -0.25)), S("granite")], deep_depth=12,
                  steep=[(ROCK["ironstone"], broad(-1.0, -0.25)), ROCK["granite"]], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("savanna"),
  tags=tags(LAND, extra={"is_hill", "has_structure/ruined_portal_mountain"}))

# ===========================================================================
# Transitional & support biomes
# ===========================================================================

SEA_TAGS_WARM = {"has_structure/ocean_ruin_warm", "produces_corals_from_bonemeal", "spawns_coral_variant_zombie_nautilus",
                 "has_structure/ocean_monument"}
SEA_TAGS_COLD = {"has_structure/ocean_ruin_cold", "has_structure/ocean_monument"}

B("coral_reef", "Coral Reef", 12, temp=0.8, downfall=0.6, water="reef", sky="tropic", fog="tropic",
  grass="#6aa042", foliage="#4f9634", water_fog_mul=1.6, ocean=True,
  music=None, surface=Surface(top=SEA_FLOOR["tropic"], under=SAND, deep=S("sandstone"), deep_depth=3,
                              wet_top=SEA_FLOOR["tropic"]),
  spawns=spawners("none", "ocean", "reef"),
  tags=tags(SEA, SEA_TAGS_WARM, extra={"allows_tropical_fish_spawns_at_any_height"}))

B("tropical_sea", "Tropical Sea", 12, temp=0.8, downfall=0.6, water="tropic_sea", sky="tropic", fog="tropic",
  grass="#6aa042", foliage="#4f9634", water_fog_mul=1.25, ocean=True,
  surface=Surface(top=SEA_FLOOR["tropic"], under=SAND, deep=S("sandstone"), deep_depth=3, wet_top=SEA_FLOOR["tropic"]),
  spawns=spawners("none", "ocean", "tropic"),
  tags=tags(SEA, SEA_TAGS_WARM))

B("temperate_sea", "Temperate Sea", 12, temp=0.5, downfall=0.6, water="temp_sea", sky="coast", fog="coast",
  grass="#6f9a45", foliage="#5c8a3c", ocean=True,
  surface=Surface(top=SEA_FLOOR["temperate"], under=SAND, wet_top=SEA_FLOOR["temperate"]),
  spawns=spawners("none", "ocean", "temperate"),
  tags=tags(SEA, SEA_TAGS_COLD))

B("cold_sea", "Cold Sea", 12, temp=0.3, downfall=0.6, water="cold_sea", sky="coast", fog="coast",
  grass="#7a9450", foliage="#62804a", ocean=True,
  surface=Surface(top=SEA_FLOOR["cold"], under=GRAVEL, wet_top=SEA_FLOOR["cold"]),
  spawns=spawners("none", "ocean", "cold"),
  tags=tags(SEA, SEA_TAGS_COLD))

B("polar_sea", "Polar Sea", 12, temp=0.0, downfall=0.5, frozen=True, water="polar_sea", sky="polar", fog="polar",
  grass="#8a9a72", foliage="#7a8a66", ocean=True,
  surface=Surface(top=SEA_FLOOR["cold"], under=GRAVEL, wet_top=SEA_FLOOR["cold"]),
  spawns=spawners("polar_ice", "ocean", "polar"),
  tags=tags(SEA, {"has_structure/ocean_ruin_cold", "polar_bears_spawn_on_alternate_blocks"}))

B("sandy_beach", "Sandy Beach", 12, temp=0.8, downfall=0.4, grass="#93a05a", foliage="#7a9450", dry="#9a8257",
  water="temp_sea", sky="coast", fog="coast",
  surface=Surface(top=SAND, under=SAND, deep=S("sandstone"), deep_depth=3, steep=ROCK["sandstone"],
                  wet_top=[SAND]),
  spawns=spawners("beach"),
  tags=tags(LAND, STD_PORTAL, extra={"is_beach", "has_structure/buried_treasure", "has_structure/shipwreck_beached"}))

B("shingle_beach", "Shingle Beach", 12, temp=0.3, downfall=0.5, grass="#8a9a5a", foliage="#6f8a4a", dry="#8a7a55",
  water="cold_sea", sky="coast", fog="coast",
  surface=Surface(top=[(S("cobblestone"), fine(0.45)), (SAND, mid(-1.0, -0.6)), GRAVEL], under=GRAVEL,
                  steep=ROCK["grey"], wet_top=[GRAVEL]),
  spawns=spawners("none"),
  tags=tags(LAND, STD_PORTAL, extra={"is_beach", "has_structure/buried_treasure", "has_structure/shipwreck_beached"}))

B("sea_cliffs", "Sea Cliffs", 12, temp=0.6, downfall=0.6, grass="#7d9a4c", foliage="#668a42", dry="#8a7550",
  water="temp_sea", sky="coast", fog="coast", fog_end=480.0,
  surface=Surface(top=GRASS, under=DIRT,
                  steep=[(ROCK["chalk"], broad(0.3)), (ROCK["sandstone"], broad(-1.0, -0.35)), ROCK["grey"]],
                  wet_top=SEA_FLOOR["rocky"]),
  spawns=spawners("grassland"),
  tags=tags(LAND, STD_PORTAL))

B("alpine_scree", "Alpine Scree", 12, temp=0.0, downfall=0.4, grass="#8f9a62", foliage="#76865a",
  water="glacial", sky="alpine", fog="alpine", music=MUS("jagged_peaks"), mountain=True,
  surface=Surface(top=[(GRAVEL, fine(0.0)), (S("cobblestone"), fine(-0.4, 0.0)), (SNOW_BLOCK, mid(0.55)), S("andesite")],
                  under=[(GRAVEL, fine(0.0)), S("stone")], steep=ROCK["mountain"], wet_top=[GRAVEL]),
  spawns=spawners("alpine", "cold"), creature_prob=0.03,
  tags=tags(LAND, extra={"is_mountain", "has_structure/ruined_portal_mountain"}))

B("alpine_glacier", "Alpine Glacier", 12, temp=-0.5, downfall=0.6, grass="#9aa88a", foliage="#8a9a7a",
  water="glacial", sky="alpine", fog="#d8e6f6", music=MUS("frozen_peaks"), mountain=True,
  surface=Surface(top=[(GRAVEL, stripe(0.45)), (BICE, mid(0.45)), (POWDER, fine(0.6)), SNOW_BLOCK],
                  under=[(GRAVEL, stripe(0.45)), PICE], deep=PICE, deep_depth=18, steep=ROCK["ice"], wet_top=[PICE]),
  spawns=spawners("none", "cold"),
  tags=tags(LAND, extra={"is_mountain", "spawns_snow_foxes", "spawns_white_rabbits",
                         "has_structure/ruined_portal_mountain"}))

B("subalpine_forest", "Subalpine Forest", 12, temp=0.3, downfall=0.7, grass="#6f9447", foliage="#557d3d",
  dry="#7f6a46", water="glacial", sky="alpine", fog="alpine", music=MUS("grove"), mountain=True,
  surface=Surface(top=[(PODZOL, fine(0.1)), (GRAVEL, fine(-1.0, -0.65)), GRASS], under=DIRT, steep=ROCK["mountain"],
                  wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("boreal", "cold"),
  tags=tags(LAND, extra={"is_taiga", "is_forest", "is_mountain", "spawns_cold_variant_farm_animals",
                         "has_structure/village_taiga", "has_structure/ruined_portal_mountain"}))

B("hemiboreal_forest", "Hemiboreal Mixed Forest", 12, temp=0.5, downfall=0.7, grass="#6e9645", foliage="#5a873b",
  dry="#8a6c42", water="boreal", sky="boreal", fog="boreal", music=MUS("forest"),
  surface=Surface(top=[(PODZOL, fine(0.2)), (MOSS, fine(-1.0, -0.65)), GRASS], under=DIRT, steep=ROCK["granite"],
                  wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("boreal"),
  tags=tags(LAND, STD_PORTAL, extra={"is_taiga", "is_forest", "has_structure/village_taiga", "has_structure/trail_ruins",
                                     "has_structure/pillager_outpost"}))

B("montane_conifer_forest", "Montane Conifer Forest", 12, temp=0.5, downfall=0.5, grass="#83984f",
  foliage="#5f8040", dry="#8a7048", water="glacial", sky="alpine", fog="alpine", music=MUS("grove"), mountain=True,
  surface=Surface(top=[(COARSE, fine(0.0)), (PODZOL, fine(-1.0, -0.5)), GRASS], under=DIRT, steep=ROCK["granite"],
                  wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("forest"),
  tags=tags(LAND, extra={"is_taiga", "is_forest", "is_mountain", "has_structure/village_taiga",
                         "has_structure/ruined_portal_mountain"}))

B("mediterranean_woodland", "Mediterranean Woodland (Maquis)", 12, temp=1.0, downfall=0.4, grass="#ac9f5c",
  foliage="#5f6f3e", dry="#957a4a", water="temperate", sky="dry", fog="dry", golem_melts=True,
  surface=Surface(top=[(COARSE, fine(0.05)), (RSAND, mid(0.55)), GRASS], under=[(RSAND, mid(0.4)), DIRT],
                  steep=ROCK["limestone"], wet_top=SEA_FLOOR["temperate"]),
  spawns=spawners("scrub"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "has_structure/pillager_outpost",
                                     "spawns_warm_variant_farm_animals"}))

B("pinyon_juniper_woodland", "Pinyon-Juniper Woodland", 12, temp=0.9, downfall=0.25, grass="#a39b62",
  foliage="#76825a", dry="#9a8257", water="desert", sky="dry", fog="dry", music=MUS("badlands"),
  surface=Surface(top=[(RSAND, mid(0.15)), (COARSE, fine(-0.2)), GRASS], under=[(RSAND, mid(0.15)), COARSE],
                  deep=S("red_sandstone"), deep_depth=2, steep=ROCK["redrock"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("scrub"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_desert", "has_structure/pillager_outpost"}))

B("mixed_grass_prairie", "Mixed-Grass Prairie", 12, temp=0.75, downfall=0.45, grass="#90a050", foliage="#7a9447",
  dry="#977c4b", water="lake", sky="temperate", fog="temperate", music=MUS("meadow"),
  surface=Surface(top=[(COARSE, fine(0.65)), GRASS], under=DIRT, steep=ROCK["sandstone"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("grassland"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "has_structure/pillager_outpost"}))

B("salt_marsh", "Salt Marsh", 12, temp=0.7, downfall=0.8, grass="#86994f", foliage="#6f8a45", dry="#8c7349",
  water="silty", sky="coast", fog="coast", music=MUS("swamp"),
  surface=Surface(top=[(MUD, stripe(0.3)), (MUD, pool(0.45)), GRASS], under=MUD, deep=CLAY, deep_depth=2,
                  steep=ROCK["grey"], wet_top=SEA_FLOOR["mud"]),
  spawns=spawners("marsh", "swamp", "temperate"),
  tags=tags(LAND, extra={"water_on_map_outlines", "is_beach", "has_structure/ruined_portal_swamp"}))

# ---- ecotones and regional forests added later (ids appended so existing ids stay put) ----

B("oak_savanna", "Oak Savanna", 12, temp=0.8, downfall=0.5, grass="#8fa24e", foliage="#6c8f3f", dry="#977c4b",
  water="lake", sky="temperate", fog="temperate", music=MUS("meadow"),
  surface=Surface(top=[(COARSE, fine(0.72)), GRASS], under=DIRT, steep=ROCK["limestone"], wet_top=SEA_FLOOR["lake"]),
  spawns=spawners("grassland"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "has_structure/pillager_outpost"}))

B("aspen_parkland", "Aspen Parkland", 12, temp=0.4, downfall=0.5, grass="#8a9d52", foliage="#79a04a", dry="#8f774a",
  water="lake", sky="boreal", fog="boreal", music=MUS("meadow"),
  surface=Surface(top=[(COARSE, fine(0.7)), GRASS], under=DIRT, steep=ROCK["granite"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("forest"),
  tags=tags(LAND, STD_PORTAL, extra={"has_structure/village_plains", "has_structure/pillager_outpost",
                                     "spawns_cold_variant_farm_animals"}))

B("lichen_woodland", "Lichen Woodland (Open Taiga)", 12, temp=0.2, downfall=0.4, grass="#86955c",
  foliage="#5f7a48", dry="#7f6c49", water="boreal", sky="boreal", fog="boreal", music=MUS("snowy_slopes"),
  surface=Surface(top=[(S("pale_moss_block"), fine(0.05)), (MOSS, fine(-1.0, -0.6)), (PODZOL, fine(-0.6, -0.35)), GRASS],
                  under=DIRT, steep=ROCK["granite"], wet_top=SEA_FLOOR["peat"]),
  spawns=spawners("boreal", "cold"),
  tags=tags(LAND, STD_PORTAL, extra={"is_taiga", "is_forest", "has_structure/village_taiga", "has_structure/igloo",
                                     "spawns_cold_variant_farm_animals", "spawns_cold_variant_frogs"}))

B("eucalypt_forest", "Eucalypt Forest", 12, temp=0.85, downfall=0.7, grass="#8f9a55", foliage="#6b7f52",
  dry="#8f7449", water="temperate", sky="humid", fog="humid", music=MUS("forest"),
  surface=Surface(top=[(COARSE, fine(0.4)), (RSAND, mid(0.6)), GRASS], under=[(RSAND, mid(0.5)), DIRT],
                  steep=ROCK["sandstone"], wet_top=SEA_FLOOR["temperate"]),
  spawns=spawners("forest"),
  tags=tags(LAND, STD_PORTAL, extra={"is_forest", "has_structure/village_plains", "spawns_warm_variant_farm_animals"}))

assert len(BIOMES) == 81, len(BIOMES)
KEY = {b.key: b for b in BIOMES}

# ===========================================================================
# Extra species used only by a few biomes
# ===========================================================================

L = leaves


def extra_trees():
    t = F.tree
    # mountain ash / blue gum: very tall smooth pale trunk, open crown (eucalypt forest)
    t("eucalypt_tall", log("stripped_birch_log"), L("acacia_leaves"), F.straight(18, 8, 4), F.spread_fp(3, 4, 70),
      F.two_layers(2, 0, 2))
    # big-leaf maple draped in moss (perhumid rainforest)
    t("maple_mossy", log("oak_log"), L("dark_oak_leaves"), F.bending(7, 3, 0, 1, 2, 4), F.blob(3, 3), F.two_layers(1, 0, 1),
      decorators=[F.d_hanging_moss(0.12, 0.45, 0.0), F.d_vine_trunk()], ignore_vines=True)
    # tanoak (redwood understory)
    t("tanoak", log("oak_log"), L("jungle_leaves"), F.straight(6, 3, 0), F.blob(2, 3), F.two_layers(1, 0, 1))
    # holm / cork oak (dense dark evergreen crown)
    t("holm_oak", log("dark_oak_log"), L("dark_oak_leaves"), F.straight(4, 2, 0), F.blob(3, 2), F.two_layers(1, 0, 1),
      decorators=[F.d_litter()])
    # Aleppo / stone pine: umbrella crown
    t("stone_pine", log("spruce_log"), L("spruce_leaves"), F.forking(6, 3, 1), F.acacia_fp(3, 0), F.two_layers(1, 0, 2))
    # Monterey cypress: wind-sculpted flat top
    t("monterey_cypress", log("spruce_log"), L("spruce_leaves"), F.bending(4, 2, 0, 2, 3, 3), F.spread_fp(3, 2, 50),
      F.two_layers(1, 0, 1), decorators=[F.d_hanging_moss(0.1, 0.1, 0.0)], ignore_vines=True)
    # larch (deciduous conifer of the forest-tundra)
    t("larch", log("spruce_log"), L("birch_leaves"), F.straight(7, 3, 1), F.spruce_fp(1, 2, 0, 1, 1, 2), F.two_layers(2, 0, 1))
    # sagebrush (silver-grey through the biome foliage tint)
    t("sagebrush", log("oak_log"), L("oak_leaves"), F.straight(1, 0, 0), F.bush_fp(1, 1, 0), F.two_layers(0, 0, 0))
    # saxaul / creosote
    t("saxaul", log("stripped_acacia_log"), L("acacia_leaves"), F.bending(1, 1, 0, 1, 1, 1), F.spread_fp(1, 2, 14),
      F.two_layers(0, 0, 0))
    # carandá / buriti palm (flooded savanna, flooded grassland)
    t("fan_palm", log("jungle_log"), L("jungle_leaves"), F.straight(8, 5, 0), F.acacia_fp(2, 0), F.two_layers(1, 0, 1))
    # date palm (oases)
    t("date_palm", log("stripped_jungle_log"), L("jungle_leaves"), F.bending(6, 3, 0, 1, 1, 6), F.acacia_fp(2, 0),
      F.two_layers(1, 0, 1))
    # queñoa / polylepis (puna)
    t("polylepis", log("stripped_mangrove_log"), L("acacia_leaves"), F.bending(3, 2, 0, 1, 2, 2), F.spread_fp(2, 2, 30),
      F.two_layers(1, 0, 1))
    # dead snag (geothermal / lava fields)
    REG_snag = REG.cf("tree/snag", "block_column", {
        "allowed_placement": P_AIR, "direction": "up", "prioritize_tip": False,
        "layers": [{"height": uniform(3, 7), "provider": simple(log("stripped_spruce_log"))}]})
    TREES["snag"] = REG.pf("tree/snag", REG_snag, [filt(p_all(p_solid((0, -1, 0)), p_not(p_tag("leaves", (0, -1, 0))),
                                                              p_not(p_tag("logs", (0, -1, 0)))))])
    # whitebark / limber pine at tree line
    t("limber_pine", log("spruce_log"), L("spruce_leaves"), F.bending(4, 2, 0, 1, 2, 3), F.spread_fp(2, 2, 40),
      F.two_layers(1, 0, 1))
    # Engelmann spruce
    t("engelmann", log("spruce_log"), L("spruce_leaves"), F.straight(10, 5, 1), F.spruce_fp(1, 2, 0, 1, 1, 3),
      F.two_layers(2, 0, 1))
    # hazel: multi-stemmed understory shrub of deciduous woods
    t("shrub_hazel", log("oak_log"), L("oak_leaves"), F.straight(2, 1, 0), F.bush_fp(2, 2, 1), F.two_layers(0, 0, 0))
    # linden / ash for mixed forests
    t("linden", log("oak_log"), L("oak_leaves"), F.straight(8, 4, 0), F.blob(3, 3), F.two_layers(1, 0, 1),
      decorators=[F.d_litter(), F.d_beehive(0.01)])
    # olive (silver crown, gnarled)
    t("olive", log("dark_oak_log"), L("azalea_leaves"), F.bending(2, 1, 0, 1, 2, 1), F.spread_fp(2, 2, 34),
      F.two_layers(1, 0, 1))
    # strangler fig / gallery forest fig
    t("fig", log("jungle_log"), L("jungle_leaves"), F.dark_oak_tp(6, 3, 1), F.dark_oak_fp(),
      F.three_layers(1, 1, 0, 1, 2), decorators=[F.d_vine_trunk(), F.d_vine_leaves(0.15)], ignore_vines=True)


# ===========================================================================
# Shared vegetation building blocks
# ===========================================================================

def fl(name, *pairs):
    return flowers(name, list(pairs))


def grass(b, avg, kind="grass_mix", tries=32, label=None, noise=None):
    return patch(b, label or kind, PLANT[kind], avg, tries=tries, noise=noise)


def surface_pools(b, label, threshold, scale=0.035, depth=1, fluid=None, bed=None, ridged=False, edge=None,
                  plants=None, plant_chance=0.0):
    """Shallow pools/channels on flat ground (Java feature: checks neighbours so water never leaks)."""
    cfg = {"biome": b.id, "threshold": threshold, "scale": scale, "depth": depth, "ridged": ridged,
           "fluid": fluid or S("water", level=0), "bed": provider(bed or MUD)}
    if edge is not None:
        cfg["edge"] = provider(edge)
    if plants is not None:
        cfg["surface_plant"] = provider(plants)
        cfg["surface_plant_chance"] = plant_chance
    return custom(b, label, td("surface_pools"), cfg, [], LAKES)


def dunes(b, label, height, wavelength=48.0, block=None, coverage=0.6, top=None, lakes=None):
    """Transverse dunes heaped on the ground (Java feature). They fade out towards the sea, rivers
    and lakes; lakes=(threshold, scale) names the biome's own surface_pools, which they also keep
    clear of (pass the same values as to surface_pools)."""
    cfg = {"biome": b.id, "max_height": height, "wavelength": wavelength, "coverage": coverage,
           "block": block or SAND}
    if top is not None:
        cfg["top"] = top
    if lakes is not None:
        cfg["lakes"] = {"threshold": lakes[0], "scale": lakes[1]}
    return custom(b, label, td("dunes"), cfg, [], LOCAL)


def channels(b, label, mode, **cfg):
    cfg = dict(cfg, biome=b.id, mode=mode)
    return custom(b, label, td("channels"), cfg, [], RAW)


def ice_shelf(b, label, top=SNOW_BLOCK):
    cfg = {"biome": b.id, "top": top, "body": PICE, "base": BICE, "min_above": 2, "max_above": 6, "below": 6}
    return custom(b, label, td("ice_shelf"), cfg, [], RAW)


def snow_patches(b, avg=2):
    return patch(b, "snow_patch", PLANT["snow_layer"], avg, tries=40, xz=6, y=2)


def _deep_lava():
    """Lava springs and lava lakes, kept below absolute Y 0 (63 blocks under the sea; moved with the sea
    at scales 7 and 8). Vanilla scatters lava springs up to the top of the world, and Terrain Diffusion's
    tall cliffs expose them as lava falls down mountainsides; this deep they only ever open into caves."""
    deep = {"type": "minecraft:height_range",
            "height": {"type": "minecraft:very_biased_to_bottom", "inner": 8,
                       "min_inclusive": {"above_bottom": 0}, "max_inclusive": {"absolute": 0}}}
    spring = REG.pf("underground/spring_lava_deep", mc("spring_lava_overworld"),
                    [count(20), IN_SQUARE, deep, BIOME])
    lake = REG.pf("underground/lake_lava_deep", mc("lake_lava"), [
        rarity(9), IN_SQUARE,
        {"type": "minecraft:height_range",
         "height": {"type": "minecraft:uniform", "min_inclusive": {"above_bottom": 8}, "max_inclusive": {"absolute": 0}}},
        {"type": "minecraft:environment_scan", "direction_of_search": "down", "max_steps": 32,
         "target_condition": {"type": "minecraft:all_of", "predicates": [
             {"type": "minecraft:not", "predicate": {"type": "minecraft:matching_block_tag", "tag": "minecraft:air"}},
             {"type": "minecraft:inside_world_bounds", "offset": [0, -5, 0]}]}},
        {"type": "minecraft:surface_relative_threshold_filter", "heightmap": "OCEAN_FLOOR_WG", "max_inclusive": -12},
        BIOME])
    return spring, lake


def standard_underground(b, mountain=False, extra_ore=None, lava_surface=False, dripstone=False):
    spring_lava, lake_lava = _deep_lava()
    b.add(LAKES, lake_lava)
    if lava_surface:
        use(b, LAKES, "lake_lava_surface")
    use(b, LOCAL, "amethyst_geode")
    use(b, UG_STRUCT, "monster_room", "monster_room_deep")
    # Ores and rock types come from the bedrock geology (surface rule terrain-diffusion-mc:strata,
    # worldgen/Geology.java): seams, beds and pockets in their host rocks, in real metres. Vanilla's
    # uniform ore bands and granite/diorite/andesite/tuff blobs are therefore not placed.
    use(b, ORES, "underwater_magma", "disk_sand", "disk_clay", "disk_gravel")
    if mountain:
        use(b, UG_DECOR, "ore_infested")
    if dripstone:
        use(b, LOCAL, "large_dripstone")
        use(b, UG_DECOR, "dripstone_cluster", "pointed_dripstone")
    use(b, SPRINGS, "spring_water")
    b.add(SPRINGS, spring_lava)
    use(b, VEG, "glow_lichen")


# ===========================================================================
# Vegetation per biome
# ===========================================================================

# ---- 1. Mediterranean & shrublands ----------------------------------------

@veg("desert_chaparral")
def _(b):
    trees(b, "shrubs", [("shrub_chamise", 3), ("saxaul", 3), ("shrub_scrub_oak", 1), ("shrub_thorn", 2)], 6)
    patch(b, "cholla", PLANT["cholla"], 0.6, tries=6, pred=p_tag("sand", (0, -1, 0)))
    patch(b, "saguaro", PLANT["saguaro"], 0.15, tries=3, pred=p_any(p_tag("sand", (0, -1, 0)), p_blocks("coarse_dirt", (0, -1, 0))))
    grass(b, 1.5, "dry_grass", tries=20)
    patch(b, "dead_bush", PLANT["dead_bush"], 1, tries=6)
    patch(b, "brittlebush", fl("desert_chaparral", ("golden_dandelion", 3), ("dandelion", 2), ("orange_tulip", 1)), 0.4, tries=10)
    boulders(b, "boulders", S("granite"), 0.12)
    stones(b, "stones", [(S("cobblestone"), 1), (S("granite"), 2)], 0.5)


@veg("coastal_sage_scrub")
def _(b):
    trees(b, "shrubs", [("sagebrush", 5), ("shrub_chamise", 2), ("shrub_scrub_oak", 1), ("shrub_laurel", 1)], 12)
    patch(b, "bush", PLANT["bush"], 3, tries=24)
    grass(b, 3, "dry_grass", tries=32)
    grass(b, 1, "grass_mix", label="green_grass")
    patch(b, "prickly_pear", PLANT["cholla"], 0.3, tries=4, pred=p_solid((0, -1, 0)))
    patch(b, "flowers", fl("coastal_sage", ("orange_tulip", 4), ("cornflower", 3), ("dandelion", 1), ("pink_tulip", 1)), 0.7, tries=24)
    stones(b, "stones", [(S("cobblestone"), 1)], 0.2)


@veg("chamise_chaparral")
def _(b):
    trees(b, "shrubs", [("shrub_chamise", 8), ("shrub_manzanita", 3), ("shrub_ceanothus", 2), ("shrub_scrub_oak", 3)], 22)
    trees(b, "oaks", [("live_oak", 1), ("holm_oak", 1)], 0.2)
    grass(b, 1, "dry_grass", tries=16)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.5, tries=4)
    patch(b, "flowers", fl("chamise", ("orange_tulip", 2), ("cornflower", 2), ("white_tulip", 1)), 0.3, tries=12)
    boulders(b, "boulders", S("granite"), 0.08)


@veg("maritime_chaparral")
def _(b):
    trees(b, "shrubs", [("shrub_manzanita", 5), ("shrub_ceanothus", 3), ("shrub_laurel", 2), ("sagebrush", 2)], 14)
    trees(b, "cypress", [("monterey_cypress", 3), ("pine_twisted", 2)], 0.8)
    grass(b, 2, "grass_mix", tries=24)
    patch(b, "flowers", fl("maritime", ("cornflower", 2), ("orange_tulip", 2), ("pink_petals", 1)), 0.4, tries=12)
    patch(b, "lichen", PLANT["pale_moss_carpet"], 0.8, tries=12)


@veg("montane_chaparral")
def _(b):
    trees(b, "shrubs", [("shrub_manzanita", 4), ("shrub_scrub_oak", 4), ("shrub_ceanothus", 2), ("shrub_chamise", 1)], 11)
    trees(b, "conifers", [("ponderosa", 3), ("juniper", 2), ("limber_pine", 1)], 1.2)
    grass(b, 2, "grass_mix", tries=24)
    patch(b, "flowers", fl("montane_chap", ("cornflower", 2), ("poppy", 1), ("dandelion", 1)), 0.4, tries=12)
    boulders(b, "boulders", S("granite"), 0.25)
    stones(b, "stones", [(S("cobblestone"), 1), (S("granite"), 1)], 0.6)


@veg("fynbos")
def _(b):
    trees(b, "proteas", [("shrub_protea", 5), ("shrub_rhododendron", 1), ("shrub_laurel", 1)], 14)
    patch(b, "ericas", PLANT["heather"], 4, tries=24)
    patch(b, "restios", PLANT["dry_grass_tall"], 3, tries=32)
    grass(b, 2, "dry_grass", tries=24, label="dry_grass")
    patch(b, "flowers", fl("fynbos", ("peony", 2), ("pink_tulip", 2), ("torchflower", 2), ("poppy", 1), ("allium", 2),
                           ("wildflowers", 2)), 1.2, tries=20)
    boulders(b, "boulders", S("andesite"), 0.1)


@veg("mallee")
def _(b):
    tree_clusters(b, "mallee", "mallee_eucalypt", 3, per_cluster=(2, 5), spread=2)
    trees(b, "eucalypts", [("eucalypt", 1)], 0.3)
    patch(b, "spinifex", PLANT["dry_grass"], 6, tries=40)
    patch(b, "saltbush", PLANT["bush"], 2, tries=16)
    trees(b, "shrubs", [("saxaul", 2), ("shrub_thorn", 1)], 1.5)
    patch(b, "flowers", fl("mallee", ("golden_dandelion", 2), ("pink_tulip", 1), ("wildflowers", 2)), 0.3, tries=12)
    stones(b, "ironstone", [(S("red_terracotta"), 1), (S("brown_terracotta"), 1)], 0.4)


# ---- 2. Temperate rainforests ----------------------------------------------

def rainforest_floor(b, fern_avg=8, moss_avg=3, logs=1.5, log_block="spruce_log"):
    patch(b, "ferns", PLANT["fern"], fern_avg, tries=48)
    patch(b, "large_ferns", PLANT["large_fern"], fern_avg / 3, tries=24)
    patch(b, "moss", PLANT["moss_carpet"], moss_avg, tries=48)
    fallen_logs(b, "nurse_logs", log_block, logs, length=(6, 12))
    patch(b, "mushrooms", PLANT["mushrooms"], 1, tries=12)
    ground_patch(b, "moss_floor", MOSS, 1.5, radius=(2, 5), veg_cf=PLANT["moss_carpet"], veg_chance=0.25)


@veg("perhumid_rainforest")
def _(b):
    trees(b, "canopy", [("sitka_spruce", 3), ("hemlock", 6), ("red_cedar", 3), ("douglas_fir", 2), ("maple_mossy", 2),
                        ("alder", 1)], 36)
    trees(b, "understory", [("shrub_laurel", 2), ("shrub_hazel", 1), ("shrub_rhododendron", 1)], 3, under=True)
    rainforest_floor(b, 12, 4, 2.0)
    patch(b, "salmonberry", PLANT["berries"], 0.6, tries=12)
    grass(b, 1, "grass_mix", tries=16)


@veg("redwood_rainforest")
def _(b):
    trees(b, "redwoods", [("redwood", 4), ("redwood_young", 4), ("douglas_fir", 2), ("tanoak", 2), ("laurel", 1)], 28)
    trees(b, "understory", [("shrub_rhododendron", 1), ("shrub_laurel", 1)], 2, under=True)
    patch(b, "sword_ferns", PLANT["fern"], 10, tries=48)
    patch(b, "redwood_sorrel", fl("sorrel", ("pink_petals", 3), ("wildflowers", 1)), 2, tries=32)
    patch(b, "litter", PLANT["leaf_litter"], 3, tries=32)
    fallen_logs(b, "fallen", "mangrove_log", 0.8, length=(8, 14))
    patch(b, "mushrooms", PLANT["mushrooms"], 0.8, tries=10)


@veg("boreal_rainforest")
def _(b):
    trees(b, "canopy", [("sitka_spruce", 1), ("hemlock", 5), ("spruce_tall", 4), ("red_cedar", 1), ("birch", 1)], 32)
    rainforest_floor(b, 8, 6, 1.5)
    patch(b, "blueberries", PLANT["berries_young"], 1.2, tries=20)
    patch(b, "lichen_floor", PLANT["pale_moss_carpet"], 0.8, tries=16)


@veg("valdivian_rainforest")
def _(b):
    trees(b, "canopy", [("southern_beech", 5), ("podocarp", 2), ("laurel", 3), ("laurel_big", 1)], 28)
    trees(b, "tree_ferns", [("tree_fern", 1)], 6, under=True)
    patch(b, "chusquea", PLANT["bamboo"], 0.6, tries=10, noise=(0.0, 0, 2))
    rainforest_floor(b, 10, 5, 1.2, log_block="dark_oak_log")
    patch(b, "gunnera", PLANT["big_dripleaf"], 0.5, tries=8)
    patch(b, "fuchsia", fl("valdivian", ("rose_bush", 1), ("poppy", 2)), 0.4, tries=8)
    patch(b, "vines", PLANT["vines"], 4, tries=32, y=8, pred=P_TRUE)


@veg("cloud_forest")
def _(b):
    trees(b, "canopy", [("cloud_tree", 6), ("cloud_tree_tall", 3), ("podocarp", 1)], 44)
    trees(b, "tree_ferns", [("tree_fern", 1)], 5, under=True)
    rainforest_floor(b, 12, 8, 1.0, log_block="jungle_log")
    patch(b, "bromeliads", PLANT["small_dripleaf"], 1.5, tries=16)
    patch(b, "giant_leaves", PLANT["big_dripleaf"], 0.8, tries=10)
    patch(b, "orchids", fl("cloud", ("blue_orchid", 2), ("allium", 1), ("pink_tulip", 1)), 0.6, tries=10)
    patch(b, "vines", PLANT["vines"], 6, tries=48, y=10, pred=P_TRUE)


# ---- 3. Steppes -------------------------------------------------------------

@veg("cold_steppe")
def _(b):
    patch(b, "feather_grass", PLANT["dry_grass"], 7, tries=48)
    grass(b, 3, "short_grass", tries=32)
    patch(b, "wormwood", PLANT["bush"], 1.5, tries=16)
    patch(b, "tulips", fl("steppe_tulips", ("red_tulip", 3), ("orange_tulip", 1), ("poppy", 2), ("golden_dandelion", 1)),
          0.35, tries=16)
    trees(b, "shrubs", [("sagebrush", 1), ("shrub_juniper", 1)], 0.3)
    stones(b, "stones", [(S("cobblestone"), 1), (S("andesite"), 1)], 0.4)


@veg("shortgrass_prairie")
def _(b):
    grass(b, 10, "short_grass", tries=64)
    patch(b, "buffalo_grass", PLANT["dry_grass_short"], 4, tries=48)
    patch(b, "flowers", fl("shortgrass", ("golden_dandelion", 2), ("allium", 2), ("dandelion", 1), ("cornflower", 1)),
          0.5, tries=16)
    patch(b, "sunflowers", PLANT["sunflower"], 0.08, tries=10)
    patch(b, "prickly_pear", PLANT["cholla"], 0.06, tries=3, pred=p_solid((0, -1, 0)))
    trees(b, "cottonwood", [("cottonwood", 1)], 0.02)


@veg("warm_steppe")
def _(b):
    patch(b, "grass", PLANT["dry_grass"], 6, tries=48)
    trees(b, "shrubs", [("shrub_thorn", 3), ("saxaul", 2), ("acacia", 1)], 0.9)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.6, tries=6)
    patch(b, "flowers", fl("warm_steppe", ("golden_dandelion", 2), ("orange_tulip", 1)), 0.2, tries=8)
    stones(b, "stones", [(S("cobblestone"), 1)], 0.25)


@veg("alpine_steppe")
def _(b):
    patch(b, "stipa", PLANT["dry_grass_short"], 5, tries=48)
    grass(b, 3, "short_grass", tries=32)
    ground_patch(b, "cushions", MOSS, 0.6, radius=(1, 2))
    patch(b, "flowers", fl("alpine_steppe", ("cornflower", 2), ("oxeye_daisy", 1), ("allium", 1)), 0.3, tries=10)
    stones(b, "stones", [(S("cobblestone"), 1), (S("andesite"), 1)], 0.8)
    boulders(b, "boulders", S("andesite"), 0.08)


@veg("shrub_steppe")
def _(b):
    trees(b, "sagebrush", [("sagebrush", 6), ("saxaul", 1)], 9)
    patch(b, "bunchgrass", PLANT["dry_grass"], 4, tries=40)
    grass(b, 1, "short_grass", tries=20)
    patch(b, "flowers", fl("shrub_steppe", ("golden_dandelion", 2), ("allium", 1), ("orange_tulip", 1)), 0.3, tries=12)
    stones(b, "stones", [(S("basalt", axis="y"), 1)], 0.2)


# ---- 4. Deserts -------------------------------------------------------------

@veg("hot_desert")
def _(b):
    dunes(b, "dunes", 7, wavelength=64.0, block=SAND, coverage=0.7)
    patch(b, "dry_grass", PLANT["dry_grass"], 0.4, tries=8)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.8, tries=4)
    patch(b, "cactus", PLANT["cactus"], 1, tries=8, noise=(0.35, 0, 2))
    patch(b, "saguaro", PLANT["saguaro"], 1, tries=3, noise=(0.45, 0, 1))
    trees(b, "date_palms", [("date_palm", 1)], 0.01)


@veg("cold_desert")
def _(b):
    dunes(b, "dunes", 4, wavelength=48.0, block=SAND, coverage=0.4)
    trees(b, "saxaul", [("saxaul", 3), ("shrub_thorn", 1)], 0.8)
    patch(b, "dry_grass", PLANT["dry_grass"], 1.2, tries=16)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.6, tries=5)
    stones(b, "stones", [(S("cobblestone"), 1), (S("andesite"), 1), (S("granite"), 1)], 1.0)


@veg("coastal_desert")
def _(b):
    dunes(b, "dunes", 6, wavelength=56.0, block=SAND, coverage=0.55)
    patch(b, "lichen_fields", PLANT["pale_moss_carpet"], 1.5, tries=24, noise=(0.2, 0, 3))
    patch(b, "copiapoa", PLANT["cholla"], 0.25, tries=4, pred=p_solid((0, -1, 0)))
    patch(b, "dead_bush", PLANT["dead_bush"], 0.3, tries=3)


@veg("polar_desert")
def _(b):
    patch(b, "moss", PLANT["moss_carpet"], 0.6, tries=12)
    snow_patches(b, 2)
    stones(b, "frost_shatter", [(S("cobblestone"), 2), (S("andesite"), 1)], 1.2)


@veg("puna_desert")
def _(b):
    patch(b, "ichu", PLANT["dry_grass_tall"], 4, tries=40)
    patch(b, "tola", PLANT["bush"], 1.2, tries=16)
    ground_patch(b, "yareta", MOSS, 0.5, radius=(1, 2))
    trees(b, "quenoa", [("polylepis", 1)], 0.05)
    stones(b, "stones", [(S("tuff"), 1), (S("cobblestone"), 1)], 0.6)
    surface_pools(b, "salt_lagoons", 0.62, scale=0.012, bed=S("calcite"), edge=S("calcite"))


# ---- 5. Forests ------------------------------------------------------------

@veg("tropical_rainforest")
def _(b):
    trees(b, "emergents", [("kapok", 1)], 1.2)
    trees(b, "canopy", [("rainforest_tree", 5), ("laurel_big", 2), ("fig", 2), ("palm", 1)], 48)
    trees(b, "understory", [("rainforest_understory", 3), ("shrub_jungle", 5), ("tree_fern", 1)], 10, under=True)
    patch(b, "ferns", PLANT["fern"], 6, tries=40)
    patch(b, "large_ferns", PLANT["large_fern"], 3, tries=24)
    patch(b, "aroids", PLANT["big_dripleaf"], 1.5, tries=16)
    patch(b, "bamboo", PLANT["bamboo"], 1, tries=12, noise=(0.5, 0, 1))
    patch(b, "vines", PLANT["vines"], 12, tries=48, y=12, pred=P_TRUE)
    patch(b, "litter", PLANT["leaf_litter"], 2, tries=24)
    patch(b, "heliconia", fl("rainforest", ("torchflower", 1), ("poppy", 1), ("blue_orchid", 1)), 0.4, tries=8)


@veg("monsoon_forest")
def _(b):
    trees(b, "canopy", [("teak", 4), ("sal", 4), ("rainforest_tree", 1), ("miombo", 1)], 14)
    trees(b, "understory", [("shrub_jungle", 2), ("shrub_laurel", 1)], 3, under=True)
    patch(b, "bamboo", PLANT["bamboo"], 2, tries=24, noise=(0.2, 0, 3))
    patch(b, "litter", PLANT["leaf_litter"], 6, tries=48)
    grass(b, 3, "grass_mix", tries=32)
    patch(b, "dry_grass", PLANT["dry_grass"], 2, tries=24)


@veg("temperate_deciduous_forest")
def _(b):
    # closed canopy of tall hardwoods: oak, beech, maple, linden and hornbeam, birch in light gaps
    trees(b, "canopy", [("oak_big", 3), ("oak", 3), ("beech", 4), ("maple", 3), ("linden", 2), ("hornbeam", 2),
                        ("birch", 1)], 26)
    # understory: hazel and holly beneath the canopy
    trees(b, "understory", [("shrub_hazel", 3), ("shrub_laurel", 1)], 3, under=True)
    patch(b, "litter", PLANT["leaf_litter"], 10, tries=64)
    patch(b, "ferns", PLANT["fern"], 3, tries=24)
    # little grass under a closed canopy
    grass(b, 0.7, "grass_mix", tries=16)
    patch(b, "spring_flowers", fl("deciduous", ("lily_of_the_valley", 3), ("azure_bluet", 2), ("white_tulip", 1),
                                  ("dandelion", 1)), 0.5, tries=24)
    fallen_logs(b, "fallen", "oak_log", 0.4)
    patch(b, "mushrooms", PLANT["mushrooms"], 0.6, tries=10)


@veg("boreal_forest")
def _(b):
    trees(b, "canopy", [("spruce", 6), ("black_spruce", 4), ("pine", 2), ("birch", 1), ("aspen", 1), ("larch", 1)],
          noise=(0.0, 16, 40))  # closed spruce stands and open lichen woodland
    patch(b, "lingonberry", PLANT["berries_young"], 1.5, tries=24)
    patch(b, "ferns", PLANT["fern"], 2, tries=24)
    patch(b, "moss", PLANT["moss_carpet"], 2, tries=32)
    patch(b, "reindeer_lichen", PLANT["pale_moss_carpet"], 1.2, tries=24, noise=(0.0, 0, 3))
    fallen_logs(b, "fallen", "spruce_log", 0.6)
    patch(b, "mushrooms", PLANT["mushrooms"], 0.8, tries=10)
    grass(b, 1, "grass_mix", tries=16)


@veg("subtropical_evergreen_forest")
def _(b):
    trees(b, "canopy", [("laurel", 5), ("laurel_big", 2), ("live_oak", 2), ("pine", 1), ("fig", 1)], 24)
    trees(b, "understory", [("shrub_laurel", 3), ("shrub_rhododendron", 2), ("tree_fern", 1)], 4, under=True)
    patch(b, "bamboo", PLANT["bamboo"], 3, tries=32, noise=(0.3, 0, 3))
    patch(b, "azaleas", PLANT["heather"], 1, tries=12)
    patch(b, "ferns", PLANT["fern"], 4, tries=32)
    patch(b, "vines", PLANT["vines"], 3, tries=32, y=8, pred=P_TRUE)
    patch(b, "litter", PLANT["leaf_litter"], 2, tries=24)


# ---- 6. Plains & tallgrass -------------------------------------------------

@veg("tallgrass_prairie")
def _(b):
    patch(b, "big_bluestem", PLANT["tall_grass"], 14, tries=64)
    grass(b, 6, "short_grass", tries=48)
    patch(b, "forbs", fl("tallgrass", ("allium", 3), ("oxeye_daisy", 2), ("orange_tulip", 1), ("cornflower", 2),
                         ("golden_dandelion", 2)), 1.5, tries=32)
    patch(b, "sunflowers", PLANT["sunflower"], 0.4, tries=24, noise=(0.4, 0, 2))
    trees(b, "bur_oak", [("oak_big", 1), ("oak", 1)], 0.06)


@veg("wet_meadow")
def _(b):
    surface_pools(b, "pools", 0.48, scale=0.05, bed=MUD, edge=MUD)
    patch(b, "sedges", PLANT["tall_grass"], 8, tries=48)
    grass(b, 8, "short_grass", tries=48)
    patch(b, "flowers", fl("wet_meadow", ("blue_orchid", 3), ("dandelion", 2), ("pink_tulip", 1), ("oxeye_daisy", 2),
                           ("lily_of_the_valley", 1)), 2, tries=32)
    patch(b, "rushes", PLANT["sugar_cane"], 1, tries=16, pred=p_any(p_fluids("water", (1, -1, 0)), p_fluids("water", (-1, -1, 0)),
                                                               p_fluids("water", (0, -1, 1)), p_fluids("water", (0, -1, -1))))
    trees(b, "willows", [("shrub_willow", 3), ("willow", 1)], 0.4)
    water_patch(b, "lily_pads", PLANT["lily_pad"], 0.5, surface_plant=True)


@veg("heathland")
def _(b):
    patch(b, "heather", PLANT["heather"], 8, tries=48, noise=(-0.2, 4, 10))
    patch(b, "bracken", PLANT["fern"], 4, tries=40, noise=(0.2, 0, 6))
    patch(b, "bracken_tall", PLANT["large_fern"], 1.5, tries=24)
    patch(b, "gorse", fl("gorse", ("wildflowers", 3), ("golden_dandelion", 1)), 1, tries=24)
    grass(b, 4, "short_grass", tries=40)
    trees(b, "trees", [("birch", 2), ("pine_twisted", 2), ("shrub_juniper", 2)], 0.4)
    boulders(b, "tors", S("granite"), 0.08)
    surface_pools(b, "bog_pools", 0.6, scale=0.04, bed=MUD)


@veg("flooded_grassland")
def _(b):
    surface_pools(b, "floods", 0.35, scale=0.03, bed=MUD, edge=MUD)
    patch(b, "pampas", PLANT["tall_grass"], 12, tries=64)
    grass(b, 6, "short_grass", tries=40)
    patch(b, "reeds", PLANT["sugar_cane"], 2, tries=24, pred=p_any(p_fluids("water", (1, -1, 0)), p_fluids("water", (-1, -1, 0)),
                                                                  p_fluids("water", (0, -1, 1)), p_fluids("water", (0, -1, -1))))
    patch(b, "flowers", fl("pampas", ("blue_orchid", 1), ("oxeye_daisy", 1), ("pink_tulip", 1)), 0.4, tries=16)
    trees(b, "palms", [("fan_palm", 1)], 0.05)
    water_patch(b, "lily_pads", PLANT["lily_pad"], 1, surface_plant=True)


@veg("subalpine_meadow")
def _(b):
    grass(b, 8, "grass_mix", tries=48)
    patch(b, "wildflowers", fl("alpine_meadow", ("cornflower", 4), ("poppy", 2), ("red_tulip", 1), ("azure_bluet", 2),
                               ("allium", 2), ("dandelion", 2), ("oxeye_daisy", 2)), 3, tries=40)
    tree_clusters(b, "fir_islands", "subalpine_fir", 0.15, per_cluster=(3, 6), spread=3)
    boulders(b, "boulders", S("andesite"), 0.12)
    stones(b, "stones", [(S("cobblestone"), 1), (S("andesite"), 1)], 0.4)


# ---- 7. Tundras ------------------------------------------------------------

@veg("high_arctic_tundra")
def _(b):
    patch(b, "moss", PLANT["moss_carpet"], 1.5, tries=24)
    grass(b, 0.8, "short_grass", tries=16)
    patch(b, "flowers", fl("arctic", ("dandelion", 2), ("allium", 1), ("oxeye_daisy", 1)), 0.25, tries=10)
    trees(b, "polar_willow", [("shrub_willow", 1)], 0.1)
    snow_patches(b, 1.5)
    stones(b, "frost_heave", [(S("cobblestone"), 1), (S("andesite"), 1)], 0.8)
    surface_pools(b, "ponds", 0.65, scale=0.05, bed=GRAVEL)


@veg("shrub_tundra")
def _(b):
    trees(b, "shrubs", [("shrub_dwarf_birch", 4), ("shrub_willow", 3)], noise=(0.0, 6, 22))
    grass(b, 4, "grass_mix", tries=40)
    patch(b, "cottongrass", fl("cottongrass", ("azure_bluet", 3), ("oxeye_daisy", 1)), 1.2, tries=24)
    patch(b, "cloudberry", PLANT["berries_young"], 1, tries=16)
    patch(b, "moss", PLANT["moss_carpet"], 2, tries=32)
    surface_pools(b, "thermokarst", 0.5, scale=0.04, bed=MUD, edge=MUD)
    water_patch(b, "lily_pads", PLANT["lily_pad"], 0.15, surface_plant=True)


@veg("alpine_tundra")
def _(b):
    grass(b, 4, "short_grass", tries=40)
    ground_patch(b, "cushions", MOSS, 0.6, radius=(1, 2))
    patch(b, "flowers", fl("alpine", ("cornflower", 3), ("pink_petals", 2), ("dandelion", 2), ("oxeye_daisy", 1)), 1, tries=24)
    trees(b, "krummholz", [("krummholz", 2), ("shrub_juniper", 1)], 0.3)
    snow_patches(b, 1)
    stones(b, "stones", [(S("cobblestone"), 1), (S("andesite"), 1)], 0.8)
    boulders(b, "boulders", S("andesite"), 0.1)


@veg("forest_tundra")
def _(b):
    trees(b, "taiga_islands", [("spruce_stunted", 4), ("black_spruce", 3), ("larch", 2), ("birch", 1)], noise=(0.0, 0, 10))
    trees(b, "shrubs", [("shrub_dwarf_birch", 3), ("shrub_willow", 2)], 3)
    patch(b, "reindeer_lichen", PLANT["pale_moss_carpet"], 3, tries=40)
    patch(b, "moss", PLANT["moss_carpet"], 2, tries=32)
    patch(b, "berries", PLANT["berries_young"], 1, tries=16)
    grass(b, 2, "grass_mix", tries=24)
    surface_pools(b, "ponds", 0.58, scale=0.045, bed=MUD)


# ---- 8. Savannas -----------------------------------------------------------

def termite_mounds(b, avg):
    columns(b, "termite_mounds", [(uniform(1, 2), PMUD), (uniform(0, 2), S("coarse_dirt"))], avg, tries=2, xz=3,
            base_pred=p_tag("substrate_overworld", (0, -1, 0)))


@veg("open_savanna")
def _(b):
    trees(b, "acacias", [("acacia", 3), ("acacia_wide", 2), ("baobab", 1)], 0.8)
    patch(b, "tall_grass", PLANT["dry_grass_tall"], 10, tries=64)
    patch(b, "grass", PLANT["tall_grass"], 4, tries=48)
    grass(b, 3, "dry_grass_short", tries=32)
    termite_mounds(b, 0.15)
    boulders(b, "kopjes", S("granite"), 0.04)
    patch(b, "flowers", fl("savanna", ("orange_tulip", 1), ("golden_dandelion", 1)), 0.15, tries=8)


@veg("wooded_savanna")
def _(b):
    trees(b, "woodland", [("miombo", 5), ("acacia", 2), ("acacia_wide", 1), ("baobab", 1)], 3)
    trees(b, "shrubs", [("shrub_thorn", 2), ("shrub_jungle", 1)], 1.5)
    patch(b, "grass", PLANT["dry_grass_tall"], 6, tries=48)
    grass(b, 4, "grass_mix", tries=40)
    termite_mounds(b, 0.25)
    patch(b, "litter", PLANT["leaf_litter"], 1, tries=16)


@veg("thorn_savanna")
def _(b):
    trees(b, "thorns", [("shrub_thorn", 5), ("acacia", 2), ("saxaul", 1)], 3)
    patch(b, "grass", PLANT["dry_grass"], 6, tries=48)
    patch(b, "dead_bush", PLANT["dead_bush"], 0.5, tries=6)
    termite_mounds(b, 0.08)
    stones(b, "stones", [(S("red_terracotta"), 1), (S("cobblestone"), 1)], 0.2)


@veg("flooded_savanna")
def _(b):
    surface_pools(b, "bahias", 0.32, scale=0.025, bed=MUD, edge=MUD)
    patch(b, "grass", PLANT["tall_grass"], 10, tries=56)
    grass(b, 6, "short_grass", tries=40)
    trees(b, "cordilheiras", [("fan_palm", 3), ("fig", 1), ("laurel", 1)], noise=(0.3, 0, 8))
    water_patch(b, "water_hyacinth", PLANT["lily_pad"], 3, surface_plant=True)
    patch(b, "reeds", PLANT["sugar_cane"], 1, tries=16, pred=p_any(p_fluids("water", (1, -1, 0)), p_fluids("water", (-1, -1, 0)),
                                                                  p_fluids("water", (0, -1, 1)), p_fluids("water", (0, -1, -1))))


@veg("montane_savanna")
def _(b):
    trees(b, "trees", [("acacia", 2), ("shrub_protea", 3), ("polylepis", 1)], 0.6)
    grass(b, 8, "grass_mix", tries=48)
    patch(b, "dry_grass", PLANT["dry_grass"], 3, tries=32)
    patch(b, "flowers", fl("montane_sav", ("torchflower", 2), ("oxeye_daisy", 2), ("pink_tulip", 1)), 0.6, tries=16)
    boulders(b, "boulders", S("granite"), 0.15)


# ---- 9. Wetlands -----------------------------------------------------------

REEDS_PRED = p_any(p_fluids("water", (1, -1, 0)), p_fluids("water", (-1, -1, 0)), p_fluids("water", (0, -1, 1)),
                   p_fluids("water", (0, -1, -1)))


@veg("mangrove_forest")
def _(b):
    F.vanilla_tree("mangrove_checked", "mangrove_v")
    F.vanilla_tree("tall_mangrove_checked", "tall_mangrove_v")
    trees(b, "mangroves", [("mangrove_v", 4), ("tall_mangrove_v", 1)], 25, max_water=5)
    surface_pools(b, "creeks", 0.4, scale=0.03, bed=MUD, ridged=True)
    water_patch(b, "seagrass", PLANT["seagrass_short"], 1)
    patch(b, "grass", PLANT["short_grass"], 1, tries=16)


@veg("peat_bog")
def _(b):
    surface_pools(b, "bog_pools", 0.45, scale=0.06, bed=MUD, edge=MUD)
    patch(b, "heather", PLANT["heather"], 4, tries=40)
    patch(b, "cottongrass", fl("bog_cotton", ("azure_bluet", 3), ("lily_of_the_valley", 1)), 2, tries=32)
    patch(b, "sphagnum", PLANT["moss_carpet"], 3, tries=40)
    patch(b, "cranberry", PLANT["berries_young"], 0.8, tries=16)
    trees(b, "stunted", [("spruce_stunted", 2), ("pine_twisted", 1)], 0.6)
    water_patch(b, "lily_pads", PLANT["lily_pad"], 0.4, surface_plant=True)
    grass(b, 2, "short_grass", tries=24)


@veg("freshwater_marsh")
def _(b):
    surface_pools(b, "open_water", 0.3, scale=0.035, bed=MUD, edge=MUD)
    patch(b, "cattails", PLANT["sugar_cane"], 8, tries=48, pred=REEDS_PRED)
    patch(b, "sedges", PLANT["tall_grass"], 10, tries=56)
    grass(b, 4, "short_grass", tries=32)
    water_patch(b, "lily_pads", PLANT["lily_pad"], 4, surface_plant=True)
    water_patch(b, "pondweed", PLANT["seagrass_short"], 2)
    patch(b, "flowers", fl("marsh", ("blue_orchid", 2), ("pink_tulip", 1)), 0.4, tries=12)
    trees(b, "willows", [("willow", 1), ("shrub_willow", 2)], 0.2)


@veg("deepwater_swamp")
def _(b):
    surface_pools(b, "standing_water", 0.0, scale=0.03, depth=2, bed=MUD)
    trees(b, "cypress", [("bald_cypress", 5), ("willow", 1), ("live_oak", 1)], 18, max_water=3)
    water_patch(b, "duckweed", PLANT["lily_pad"], 10, tries=48, surface_plant=True)
    patch(b, "ferns", PLANT["fern"], 2, tries=24)
    patch(b, "vines", PLANT["vines"], 3, tries=32, y=8, pred=P_TRUE)
    patch(b, "mushrooms", PLANT["mushrooms"], 0.5, tries=8)


@veg("fen")
def _(b):
    surface_pools(b, "pools", 0.5, scale=0.05, bed=MUD)
    patch(b, "sedges", PLANT["tall_grass"], 8, tries=48)
    grass(b, 6, "short_grass", tries=40)
    patch(b, "brown_moss", PLANT["moss_carpet"], 1.5, tries=24)
    patch(b, "orchids", fl("fen", ("blue_orchid", 2), ("pink_tulip", 2), ("oxeye_daisy", 1)), 1, tries=20)
    trees(b, "carr", [("shrub_willow", 3), ("alder", 1), ("birch", 1)], 1.0)
    patch(b, "reeds", PLANT["sugar_cane"], 1, tries=16, pred=REEDS_PRED)


# ---- 10. Polar & ice ------------------------------------------------------

@veg("ice_sheet")
def _(b):
    pass


@veg("ice_shelf")
def _(b):
    ice_shelf(b, "shelf")


@veg("pack_ice")
def _(b):
    cf = REG.cf(f"{b.id}/pressure_ridges", "block_blob", {"can_place_on": p_blocks(["ice", "packed_ice"]),
                                                            "state": PICE})
    pid = REG.pf(f"{b.id}/pressure_ridges", cf, density(1.5) + [IN_SQUARE, heightmap("MOTION_BLOCKING"), BIOME])
    b.sink.add(LOCAL, pid)
    use(b, LOCAL, "iceberg_packed", "iceberg_blue")
    use(b, SURF_STRUCT, "blue_ice")


@veg("nunataks")
def _(b):
    patch(b, "lichen", PLANT["moss_carpet"], 0.2, tries=8)


# ---- 11. Azonal ------------------------------------------------------------

@veg("geothermal_fields")
def _(b):
    # hot springs (sinter-rimmed pools)
    surface_pools(b, "hot_springs", 0.55, scale=0.05, depth=2, bed=S("calcite"), edge=S("calcite"))
    # geysers: water over potent sulfur over lava (periodic) or magma (continuous)
    def geyser(label, heat, state, avg):
        seq = {"features": [
            inline("vegetation_patch", {
                "surface": "floor", "depth": 1, "vertical_range": 4, "extra_bottom_block_chance": 0.0,
                "extra_edge_column_chance": 0.4, "vegetation_chance": 0.0, "xz_radius": uniform(2, 4),
                "replaceable": "#" + td("ground_replaceable"),
                "ground_state": weighted((S("calcite"), 6), (S("white_terracotta"), 2), (S("yellow_terracotta"), 1),
                                         (S("orange_terracotta"), 1)),
                "vegetation_feature": inline("simple_block", {"to_place": simple(S("air"))})}),
            inline("simple_block", {"to_place": simple(S("water", level=0))},
                   [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}]),
            inline("simple_block", {"to_place": simple(S("potent_sulfur", potent_sulfur_state=state))},
                   [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -2}]),
            inline("simple_block", {"to_place": simple(heat)}, [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -3}]),
        ]}
        cf = REG.cf(f"{b.id}/{label}", "sequence", seq)
        pid = REG.pf(f"{b.id}/{label}", cf, density(avg) + [IN_SQUARE, heightmap("WORLD_SURFACE_WG"), BIOME,
                                                            filt(p_all(p_solid((0, -1, 0)), p_solid((1, -1, 0)), p_solid((-1, -1, 0)),
                                                                       p_solid((0, -1, 1)), p_solid((0, -1, -1))))])
        b.sink.add(LOCAL, pid)
    geyser("geysers", S("lava", level=0), "dormant", 0.35)
    geyser("steam_vents", S("magma_block"), "continuous", 0.15)
    # fumaroles: sulfur crusts with venting potent sulfur
    disk(b, "sulfur_crust", weighted((S("sulfur"), 4), (S("yellow_terracotta"), 1), (S("cinnabar"), 1)),
         ["calcite", "tuff", "white_terracotta", "grass_block", "yellow_terracotta", "orange_terracotta"], 0.6,
         radius=(1, 3), half_height=0)
    patch(b, "fumaroles", REG.cf("plant/fumarole", "simple_block", {"to_place": simple(S("potent_sulfur", potent_sulfur_state="dry"))}),
          0.1, tries=2, y=0, hm="WORLD_SURFACE_WG", pred=p_solid((0, -1, 0)), step=LOCAL)
    # mud pots
    ground_patch(b, "mud_pots", MUD, 0.5, radius=(1, 3), replaceable="#minecraft:substrate_overworld")
    grass(b, 2, "grass_mix", tries=24)
    patch(b, "dry_grass", PLANT["dry_grass"], 1, tries=16)
    trees(b, "snags", [("snag", 2), ("pine", 1)], 0.15)


@veg("basalt_plains")
def _(b):
    columns(b, "spatter_cones", [(uniform(1, 2), S("blackstone")), (uniform(0, 1), S("basalt", axis="y"))], 0.2, tries=4, xz=2)
    patch(b, "moss", PLANT["moss_carpet"], 3, tries=40, noise=(0.0, 0, 4))
    grass(b, 0.8, "short_grass", tries=16)
    patch(b, "ferns", PLANT["fern"], 0.4, tries=8)
    stones(b, "scoria", [(S("blackstone"), 1), (S("basalt", axis="y"), 1)], 0.6)


@veg("lava_tubes")
def _(b):
    channels(b, "tubes", "lava_tube", scale=0.012, width=0.07, min_depth=4, max_depth=9, height=4,
             skylight=0.62, wall=S("smooth_basalt"), floor=S("basalt", axis="y"), lava_chance=0.05)
    patch(b, "moss", PLANT["moss_carpet"], 2, tries=32, noise=(0.0, 0, 3))
    patch(b, "ferns", PLANT["fern"], 1, tries=16)
    grass(b, 0.6, "short_grass", tries=12)


@veg("riparian_forest")
def _(b):
    surface_pools(b, "backwaters", 0.55, scale=0.03, bed=MUD, ridged=True)
    trees(b, "gallery", [("cottonwood", 4), ("willow", 3), ("alder", 2), ("fig", 1)], 14)
    trees(b, "thickets", [("shrub_willow", 3)], 3)
    patch(b, "reeds", PLANT["sugar_cane"], 3, tries=24, pred=REEDS_PRED)
    # shaded floor: horsetails, ferns and sedges more than open grass
    grass(b, 3, "grass_mix", tries=40)
    patch(b, "horsetails", PLANT["fern"], 3, tries=24)
    patch(b, "fireflies", PLANT["firefly_bush"], 0.3, tries=6)
    water_patch(b, "pondweed", PLANT["seagrass_short"], 1)


@veg("alluvial_fan")
def _(b):
    trees(b, "shrubs", [("saxaul", 2), ("shrub_thorn", 1), ("sagebrush", 2)], 1.2)
    patch(b, "dry_grass", PLANT["dry_grass"], 1, tries=16)
    boulders(b, "debris_boulders", S("cobblestone"), 0.4)
    stones(b, "cobbles", [(S("cobblestone"), 2), (S("granite"), 1), (S("andesite"), 1)], 2.5, tries=10)


@veg("badlands")
def _(b):
    columns(b, "hoodoos", [(uniform(3, 7), BANDS_COLUMN), (uniform(1, 1), S("smooth_sandstone"))], 0.12, tries=6, xz=3)
    patch(b, "dead_bush", PLANT["dead_bush"], 1.2, tries=8)
    patch(b, "dry_grass", PLANT["dry_grass"], 0.8, tries=10)
    trees(b, "junipers", [("juniper", 1)], 0.05)
    patch(b, "prickly_pear", PLANT["cholla"], 0.2, tries=4, pred=p_tag("sand", (0, -1, 0)))


@veg("slot_canyons")
def _(b):
    channels(b, "slots", "slot_canyon", scale=0.006, width=0.03, min_depth=12, max_depth=40,
             floor=RSAND, wall=S("red_sandstone"), band_thickness=1.5,
             bands=[S(n) for n in ("red_sandstone", "smooth_red_sandstone", "orange_terracotta", "red_sandstone",
                                   "cut_red_sandstone", "smooth_red_sandstone", "terracotta", "red_sandstone",
                                   "orange_terracotta", "smooth_red_sandstone")])
    trees(b, "junipers", [("juniper", 3), ("pinyon", 1)], 0.15)
    patch(b, "dry_grass", PLANT["dry_grass"], 0.6, tries=8)
    trees(b, "sage", [("sagebrush", 1)], 0.4)


@veg("karst_stone_forest")
def _(b):
    columns(b, "stone_forest", [(uniform(3, 12), weighted((S("stone"), 4), (S("andesite"), 2), (S("calcite"), 1))),
                                (uniform(0, 2), S("andesite"))], 3.0, tries=14, xz=6)
    pools(b, "dolines", 24, S("stone"), fluid=S("air"))
    trees(b, "trees", [("laurel", 3), ("shrub_laurel", 3), ("oak", 1)], 2.5)
    patch(b, "bamboo", PLANT["bamboo"], 0.6, tries=12, noise=(0.4, 0, 2))
    patch(b, "ferns", PLANT["fern"], 3, tries=32)
    grass(b, 4, "grass_mix", tries=32)
    patch(b, "moss", PLANT["moss_carpet"], 1.5, tries=24)


@veg("salt_flats")
def _(b):
    surface_pools(b, "brine_sheets", 0.55, scale=0.01, bed=S("calcite"))


@veg("inselbergs")
def _(b):
    boulders(b, "tors", S("granite"), 0.35)
    trees(b, "crevice_shrubs", [("shrub_thorn", 2), ("fig", 1), ("shrub_laurel", 1)], 0.5)
    patch(b, "dry_grass", PLANT["dry_grass"], 1, tries=16)
    stones(b, "spalls", [(S("granite"), 2), (S("cobblestone"), 1)], 0.6)


# ---- Transitional ----------------------------------------------------------

@veg("coral_reef")
def _(b):
    use(b, VEG, "warm_ocean_vegetation", "seagrass_warm", "sea_pickle")


@veg("tropical_sea")
def _(b):
    use(b, VEG, "seagrass_warm", "sea_pickle")


@veg("temperate_sea")
def _(b):
    use(b, VEG, "seagrass_normal", "kelp_cold")


@veg("cold_sea")
def _(b):
    use(b, VEG, "seagrass_cold", "kelp_cold")


@veg("polar_sea")
def _(b):
    use(b, LOCAL, "iceberg_packed", "iceberg_blue")
    use(b, SURF_STRUCT, "blue_ice")
    use(b, VEG, "seagrass_cold")


@veg("sandy_beach")
def _(b):
    dunes(b, "foredunes", 2, wavelength=20.0, block=SAND, coverage=0.5)
    patch(b, "marram", PLANT["dry_grass_tall"], 2, tries=32, pred=p_tag("sand", (0, -1, 0)))
    patch(b, "beach_grass", PLANT["grass_mix"], 1, tries=16)
    cf = REG.cf(f"{b.id}/driftwood", "fallen_tree", {"trunk_provider": simple(log("stripped_oak_log")),
                                                    "log_length": uniform(3, 5), "log_decorators": [], "stump_decorators": []})
    pid = REG.pf(f"{b.id}/driftwood", cf, [rarity(6), IN_SQUARE, water_depth(0), heightmap("OCEAN_FLOOR"), BIOME])
    b.sink.add(VEG, pid)


@veg("shingle_beach")
def _(b):
    patch(b, "sea_kale", PLANT["bush"], 0.3, tries=6)
    stones(b, "pebbles", [(S("cobblestone"), 1), (S("andesite"), 1)], 1)


@veg("sea_cliffs")
def _(b):
    grass(b, 6, "short_grass", tries=40)
    patch(b, "thrift", fl("thrift", ("pink_petals", 3), ("oxeye_daisy", 1)), 1.2, tries=24)
    trees(b, "gorse", [("shrub_juniper", 1)], 0.1)


@veg("alpine_scree")
def _(b):
    patch(b, "moss", PLANT["moss_carpet"], 0.3, tries=8)
    stones(b, "talus", [(S("cobblestone"), 2), (S("andesite"), 1), (S("stone"), 1)], 3, tries=12)
    boulders(b, "boulders", S("cobblestone"), 0.3)


@veg("alpine_glacier")
def _(b):
    stones(b, "moraine", [(S("cobblestone"), 1), (S("andesite"), 1)], 0.3)


@veg("subalpine_forest")
def _(b):
    trees(b, "canopy", [("subalpine_fir", 5), ("engelmann", 4), ("limber_pine", 1), ("spruce", 1)], 26)
    tree_clusters(b, "krummholz", "krummholz", 0.3, per_cluster=(2, 4), spread=2)
    patch(b, "huckleberry", PLANT["berries_young"], 2, tries=16)
    grass(b, 1.5, "grass_mix", tries=32)
    patch(b, "beargrass", fl("subalpine", ("oxeye_daisy", 2), ("cornflower", 1), ("poppy", 1)), 0.5, tries=12)
    patch(b, "moss", PLANT["moss_carpet"], 2, tries=16)
    boulders(b, "boulders", S("andesite"), 0.1)
    fallen_logs(b, "fallen", "spruce_log", 0.3, mossy=False)


@veg("hemiboreal_forest")
def _(b):
    trees(b, "canopy", [("spruce", 4), ("pine", 3), ("birch", 3), ("aspen", 1), ("oak", 1), ("linden", 1), ("maple", 1)], 26)
    patch(b, "bilberry", PLANT["berries_young"], 1, tries=16)
    patch(b, "ferns", PLANT["fern"], 3, tries=32)
    patch(b, "moss", PLANT["moss_carpet"], 2, tries=24)
    patch(b, "lily_of_the_valley", fl("hemiboreal", ("lily_of_the_valley", 4), ("azure_bluet", 1)), 0.5, tries=20)
    grass(b, 2, "grass_mix", tries=24)
    fallen_logs(b, "fallen", "birch_log", 0.4)
    patch(b, "mushrooms", PLANT["mushrooms"], 0.8, tries=10)


@veg("montane_conifer_forest")
def _(b):
    trees(b, "canopy", [("ponderosa", 5), ("douglas_fir", 1), ("spruce_tall", 2), ("pine", 1)], 11)
    trees(b, "shrubs", [("shrub_manzanita", 2), ("shrub_ceanothus", 1)], 1.5)
    grass(b, 4, "grass_mix", tries=32)
    patch(b, "needles", PLANT["leaf_litter"], 1, tries=16)
    patch(b, "flowers", fl("montane", ("poppy", 1), ("cornflower", 1)), 0.2, tries=8)
    boulders(b, "boulders", S("granite"), 0.12)


@veg("mediterranean_woodland")
def _(b):
    trees(b, "woodland", [("holm_oak", 5), ("olive", 2), ("stone_pine", 2), ("oak", 1)], 4)
    trees(b, "maquis", [("shrub_laurel", 4), ("shrub_scrub_oak", 3), ("shrub_chamise", 2), ("sagebrush", 1)], 6)
    patch(b, "dry_grass", PLANT["dry_grass"], 3, tries=32)
    grass(b, 2, "grass_mix", tries=24)
    patch(b, "flowers", fl("mediterranean", ("poppy", 4), ("cornflower", 2), ("allium", 1), ("golden_dandelion", 1)),
          0.6, tries=20)
    stones(b, "limestone", [(S("calcite"), 1), (S("diorite"), 1)], 0.3)


@veg("pinyon_juniper_woodland")
def _(b):
    trees(b, "pj", [("juniper", 5), ("pinyon", 4)], 4.5)
    trees(b, "sage", [("sagebrush", 1)], 2)
    patch(b, "dry_grass", PLANT["dry_grass"], 2, tries=24)
    patch(b, "prickly_pear", PLANT["cholla"], 0.15, tries=4, pred=p_solid((0, -1, 0)))
    stones(b, "stones", [(S("red_sandstone"), 1), (S("cobblestone"), 1)], 0.3)


@veg("mixed_grass_prairie")
def _(b):
    patch(b, "tall", PLANT["tall_grass"], 6, tries=48)
    grass(b, 8, "short_grass", tries=56)
    patch(b, "dry", PLANT["dry_grass_short"], 2, tries=32)
    patch(b, "forbs", fl("mixed_prairie", ("allium", 2), ("golden_dandelion", 2), ("oxeye_daisy", 1), ("cornflower", 1)),
          0.8, tries=24)
    patch(b, "sunflowers", PLANT["sunflower"], 0.15, tries=12, noise=(0.4, 0, 1))
    trees(b, "lone_trees", [("oak", 2), ("oak_big", 1), ("shrub_hazel", 2)], 0.05)


@veg("oak_savanna")
def _(b):
    # open-grown bur and post oaks over tallgrass, closing into groves where fires are rarer
    trees(b, "oaks", [("oak_big", 4), ("oak", 3), ("live_oak", 1)], noise=(0.25, 1, 7))
    trees(b, "hazel", [("shrub_hazel", 1)], 0.6)
    patch(b, "big_bluestem", PLANT["tall_grass"], 10, tries=56)
    grass(b, 6, "short_grass", tries=48)
    patch(b, "forbs", fl("oak_savanna", ("allium", 2), ("oxeye_daisy", 2), ("cornflower", 2), ("golden_dandelion", 1),
                         ("orange_tulip", 1)), 1.2, tries=32)
    patch(b, "litter", PLANT["leaf_litter"], 1, tries=24)


@veg("aspen_parkland")
def _(b):
    # clonal aspen groves scattered through fescue grassland, willow round the sloughs
    trees(b, "aspen_groves", [("aspen", 6), ("birch", 1), ("spruce", 1)], noise=(0.1, 0, 16))
    trees(b, "willows", [("shrub_willow", 2), ("shrub_hazel", 1)], 1.0)
    patch(b, "tall", PLANT["tall_grass"], 4, tries=48)
    grass(b, 8, "short_grass", tries=56)
    patch(b, "forbs", fl("parkland", ("cornflower", 2), ("oxeye_daisy", 2), ("allium", 1), ("golden_dandelion", 1)),
          0.8, tries=24)
    patch(b, "berries", PLANT["berries_young"], 0.6, tries=16)
    surface_pools(b, "sloughs", 0.6, scale=0.05, bed=MUD)


@veg("lichen_woodland")
def _(b):
    # widely spaced black spruce over a pale carpet of reindeer lichen
    trees(b, "spruce", [("black_spruce", 6), ("spruce_stunted", 3), ("larch", 1), ("birch", 1)], 9)
    trees(b, "shrubs", [("shrub_dwarf_birch", 2), ("shrub_willow", 1)], 1.5)
    patch(b, "reindeer_lichen", PLANT["pale_moss_carpet"], 5, tries=48)
    patch(b, "moss", PLANT["moss_carpet"], 1, tries=24)
    patch(b, "berries", PLANT["berries_young"], 1.2, tries=16)
    grass(b, 0.8, "grass_mix", tries=16)
    surface_pools(b, "bogs", 0.6, scale=0.05, bed=MUD)


@veg("eucalypt_forest")
def _(b):
    # tall open-crowned gums; banksia, wattle and tree ferns beneath
    trees(b, "gums", [("eucalypt", 5), ("eucalypt_tall", 3), ("mallee_eucalypt", 1)], 18)
    trees(b, "understory", [("shrub_protea", 3), ("tree_fern", 2), ("shrub_laurel", 2)], 5, under=True)
    patch(b, "tussocks", PLANT["tall_grass"], 3, tries=32)
    grass(b, 3, "grass_mix", tries=32)
    patch(b, "ferns", PLANT["fern"], 3, tries=32)
    patch(b, "bark_litter", PLANT["leaf_litter"], 4, tries=40)
    fallen_logs(b, "fallen", "stripped_birch_log", 0.4, mossy=False)


@veg("salt_marsh")
def _(b):
    surface_pools(b, "tidal_creeks", 0.45, scale=0.025, bed=MUD, ridged=True)
    patch(b, "cordgrass", PLANT["tall_grass"], 6, tries=48)
    grass(b, 8, "short_grass", tries=48)
    patch(b, "sea_lavender", fl("sea_lavender", ("allium", 2), ("azure_bluet", 1)), 0.6, tries=16)
    patch(b, "samphire", PLANT["bush"], 1, tries=16)


# A hoodoo body takes terracotta colours from a weighted mix (bands are not
# available to features, only to surface rules).
BANDS_COLUMN = weighted((S("terracotta"), 3), (S("orange_terracotta"), 3), (S("red_terracotta"), 2),
                        (S("yellow_terracotta"), 1), (S("white_terracotta"), 1), (S("brown_terracotta"), 1))


# ===========================================================================
# Build
# ===========================================================================

def build_all():
    F.build_trees()
    extra_trees()
    variants.variant_trees()
    F.build_plants()
    for b in BIOMES:
        standard_underground(b.sink, mountain=b.mountain, lava_surface=b.key == "geothermal_fields",
                             dripstone=b.base in ("karst_stone_forest", "lava_tubes"))
        f = VEG_FUNCS.get(b.key)
        if f is None:
            raise KeyError(f"no vegetation for {b.key}")
        f(b.sink)
    import decor
    decor.build_new_trees(BIOMES)
    for b in BIOMES:
        decor.add_biome_trees(b)
        decor.add_biome_decor(b)
        # last: snow and ice go around the new trees and the ground decorations (freezing uses no
        # randomness, so moving it changes nothing in worlds made before them)
        use(b.sink, TOP, "freeze_top_layer")
    from wg import REG
    REG.order.remove("minecraft:freeze_top_layer")
    REG.order.append("minecraft:freeze_top_layer")
    return BIOMES


# One regional variant per biome (ids 82-162), defined in variants.py.
import variants  # noqa: E402

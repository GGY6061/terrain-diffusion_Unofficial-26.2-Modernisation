"""
Surface-rule builder. Each biome describes its ground as a few layers:

  top        the exposed surface block (may be patchy via noise)
  under      the soil layer below it (depth follows the surface-depth noise)
  deep       optional thick layer below that (sandstone under sand, ice under firn,
             basalt under lava fields, terracotta bands in badlands ...)
  steep      the biome's rock: bare on cliffs, and as outcrops in the scree band
  scree      loose talus on slopes too steep for soil but not yet cliffs (derived from
             the rock unless given)
  wet_top    the floor under water (sea/lake beds)
  wet_under  the layer below a water floor

A layer is a list of entries tried in order: (state, condition) pairs and a
final default state. States may also be "bandlands" for the vanilla
badlands terracotta banding rule.
"""
from __future__ import annotations

from wg import S, td

BANDS = "bandlands"

# Noise ids. Vanilla noises are reused where their scale fits; custom ones are
# written by the generator.
N_FINE = td("ground_fine")       # ~8-16 block blotches
N_MID = td("ground_mid")         # ~30-60 block patches
N_BROAD = td("ground_broad")     # ~150+ block regions
N_POOL = td("wet_pool")          # pools / hummocks in wetlands
N_STEEP = td("rock_mix")         # mixes rock types on cliffs
N_STRIPE = td("fan_channels")    # elongated channels (alluvial fans, tidal creeks)

CUSTOM_NOISES = {
    N_FINE: {"firstOctave": -4, "amplitudes": [1.0, 1.0, 0.5]},
    N_MID: {"firstOctave": -6, "amplitudes": [1.0, 1.0, 0.5, 0.5]},
    N_BROAD: {"firstOctave": -8, "amplitudes": [1.0, 1.0, 1.0]},
    N_POOL: {"firstOctave": -5, "amplitudes": [1.0, 0.7, 0.4]},
    N_STEEP: {"firstOctave": -3, "amplitudes": [1.0, 1.0]},
    N_STRIPE: {"firstOctave": -7, "amplitudes": [1.0, 0.0, 0.6, 0.3]},
}


# ---------------------------------------------------------------------------
# Conditions
# ---------------------------------------------------------------------------

def noise(nid, lo, hi=1e9):
    return {"type": "minecraft:noise_threshold", "noise": nid, "min_threshold": float(lo),
            "max_threshold": float(min(hi, 1000.0))}


def fine(lo, hi=1e9):
    return noise(N_FINE, lo, hi)


def mid(lo, hi=1e9):
    return noise(N_MID, lo, hi)


def broad(lo, hi=1e9):
    return noise(N_BROAD, lo, hi)


def pool(lo, hi=1e9):
    return noise(N_POOL, lo, hi)


def rockmix(lo, hi=1e9):
    return noise(N_STEEP, lo, hi)


def stripe(lo, hi=1e9):
    return noise(N_STRIPE, lo, hi)


def y_above(y):
    return {"type": "minecraft:y_above", "anchor": {"absolute": int(y)}, "surface_depth_multiplier": 0,
            "add_stone_depth": False}


def c_not(c):
    return {"type": "minecraft:not", "invert": c}


def depth(offset, add_surface=False, secondary=0):
    return {"type": "minecraft:stone_depth", "offset": int(offset), "add_surface_depth": add_surface,
            "secondary_depth_range": int(secondary), "surface_type": "floor"}


def water(offset=0):
    return {"type": "minecraft:water", "offset": int(offset), "surface_depth_multiplier": 0, "add_stone_depth": False}


# ---------------------------------------------------------------------------
# Slopes (terrain-diffusion-mc:slope, rise over run in blocks; 1.0 = 45 degrees)
# ---------------------------------------------------------------------------
# Soil holds on gentle ground; past roughly 30-40 degrees it thins to talus (scree) with rock
# outcrops, and past roughly 40-50 degrees the bedrock is bare. Wet, rooted forest soils hold
# longest; frost-shattered alpine and polar ground and dry desert ground the least.
SLOPE_JITTER = 0.12

_FOREST_GROUPS = {2, 5}
_FOREST_EXTRA = {"hemiboreal_forest", "montane_conifer_forest", "subalpine_forest", "mediterranean_woodland",
                 "riparian_forest", "wooded_savanna", "cloud_forest", "eucalypt_forest", "lichen_woodland"}
_COLD_GROUPS = {7, 10}
_COLD_EXTRA = {"alpine_scree", "alpine_glacier", "alpine_steppe", "subalpine_meadow"}
_DRY_GROUPS = {4}
_DRY_EXTRA = {"salt_flats", "alluvial_fan", "sandy_beach", "thorn_savanna"}
_ROCKY = {"badlands", "slot_canyons", "inselbergs", "karst_stone_forest", "sea_cliffs", "nunataks", "shingle_beach"}
_VOLCANIC = {"geothermal_fields", "basalt_plains", "lava_tubes"}


def slope_limits(key, group):
    """(scree_from, bare_rock_from) as rise over run."""
    if key in _ROCKY:
        return 0.42, 0.65          # 23 / 33 degrees: rock country
    if key in _VOLCANIC:
        return 0.55, 0.85
    if group in _COLD_GROUPS or key in _COLD_EXTRA:
        return 0.50, 0.80          # 27 / 39 degrees: frost-shattered, thin soils
    if group in _DRY_GROUPS or key in _DRY_EXTRA:
        return 0.58, 0.85          # 30 / 40 degrees: sand and dry soils slide at their angle of repose
    if group in _FOREST_GROUPS or key in _FOREST_EXTRA:
        return 0.80, 1.10          # 39 / 48 degrees: roots hold soil on steep ground
    return 0.70, 0.95              # 35 / 43.5 degrees: grass, shrub and wetland soils


def slope(lo, rule, hi=None, jitter=SLOPE_JITTER):
    r = {"type": "terrain-diffusion-mc:slope", "min_slope": float(lo), "jitter": float(jitter), "then_run": rule}
    if hi is not None:
        r["max_slope"] = float(hi)
    return r


# Bedrock geology (worldgen/Geology.java): province strata, basement and ores, in real metres.
STRATA = {"type": "terrain-diffusion-mc:strata"}


def strata(role):
    """The strata in one part of the ground (TDSurfaceRules.StrataRole). Classic worlds draw the same rock
    for every role but "tor"; strata version 1 shows full banding only on steep faces, may leave an
    "outcrop" or "tor" without rock (the entry after it applies), and gives tors only in crystalline
    and volcanic country."""
    return {"type": "terrain-diffusion-mc:strata", "role": role}


# Rare rock patches on gentle ground (strata version 1, crystalline and volcanic country only).
TOR_FROM = 0.25


def _keeps_own_rock(steep, own=False):
    """Glacier ice, badlands banding and biomes defined by their rock (chalk cliffs, slickrock)
    stay as they are; every other cliff shows the strata."""
    txt = repr(steep)
    return own or steep == BANDS or "packed_ice" in txt or "blue_ice" in txt


def cliff_rock(steep, forest, own=False):
    """Bare rock: the strata, with moss patches on humid cliffs."""
    from wg import S
    if _keeps_own_rock(steep, own):
        return layer(steep)
    if forest or "mossy_cobblestone" in repr(steep):
        return r_seq([r_if(fine(0.5), r_block(S("moss_block"))), strata("cliff")])
    return strata("cliff")


def auto_scree(steep, forest, own=False):
    """Talus for a rock palette: loose fragments of that rock with outcrops of the rock itself.
    Where the outcrops are the strata, the palette's first fragment covers what they leave bare."""
    from wg import S
    txt = repr(steep)
    rock = steep if _keeps_own_rock(steep, own) else strata("outcrop")
    entries = _scree_entries(steep, forest, txt, rock)
    if rock is not steep and isinstance(entries[0], tuple):
        entries.append(entries[0][0])
    return entries


def _scree_entries(steep, forest, txt, rock):
    from wg import S
    if steep == BANDS:
        return [(S("red_sand"), fine(0.05)), (S("coarse_dirt"), fine(-1.0, -0.7)), BANDS]
    if "packed_ice" in txt or "blue_ice" in txt:
        return [(S("gravel"), fine(0.45)), rock]
    if "red_sandstone" in txt or "terracotta" in txt:
        return [(S("red_sand"), fine(-0.1)), (S("coarse_dirt"), fine(-1.0, -0.6)), rock]
    if "sandstone" in txt:
        return [(S("sand"), fine(-0.1)), (S("gravel"), fine(-1.0, -0.7)), rock]
    if "basalt" in txt or "blackstone" in txt:
        return [(S("gravel"), fine(0.1)), (S("tuff"), fine(-1.0, -0.5)), rock]
    if "calcite" in txt:
        return [(S("gravel"), fine(0.2)), (S("calcite"), fine(-1.0, -0.5)), rock]
    if forest or "mossy_cobblestone" in txt:
        return [(S("coarse_dirt"), fine(0.3)), (S("moss_block"), fine(-1.0, -0.55)), (S("gravel"), fine(-0.55, -0.3)),
                rock]
    return [(S("gravel"), fine(0.2)), (S("cobblestone"), fine(-1.0, -0.6)), (S("coarse_dirt"), fine(-0.6, -0.35)), rock]


# ---------------------------------------------------------------------------
# Rules
# ---------------------------------------------------------------------------

def r_block(state):
    if state == BANDS:
        return {"type": "minecraft:bandlands"}
    if isinstance(state, dict) and "type" in state and "Name" not in state:
        return state   # already a rule (e.g. STRATA)
    return {"type": "minecraft:block", "result_state": state}


def r_seq(rules):
    return {"type": "minecraft:sequence", "sequence": list(rules)}


def r_if(cond, rule):
    return {"type": "minecraft:condition", "if_true": cond, "then_run": rule}


def layer(entries):
    """entries: list of (state, cond) ... default_state -> rule"""
    if not isinstance(entries, list):
        return r_block(entries)
    rules = []
    for e in entries:
        if isinstance(e, tuple):
            st, cond = e
            rules.append(r_if(cond, layer(st) if isinstance(st, list) else r_block(st)))
        else:
            rules.append(layer(e) if isinstance(e, list) else r_block(e))
    return rules[0] if len(rules) == 1 else r_seq(rules)


class Surface:
    def __init__(self, top, under=None, deep=None, deep_depth=0, steep=None, steep_under=True,
                 wet_top=None, wet_under=None, under_extra=0, scree=None, own_rock=False):
        self.top = top
        self.under = under if under is not None else S("dirt")
        self.deep = deep
        self.deep_depth = deep_depth
        self.steep = steep
        self.steep_under = steep_under
        self.scree = scree
        self.wet_top = wet_top if wet_top is not None else [(S("gravel"), fine(0.25)), S("sand")]
        self.wet_under = wet_under if wet_under is not None else self.wet_top
        self.under_extra = under_extra
        self.own_rock = own_rock

    def rule(self, key="", group=0):
        top_rules = [r_if(c_not(water(0)), layer(self.wet_top))]
        under_rules = [r_if(c_not(water(0)), layer(self.wet_under))]
        if self.steep is not None:
            scree_from, rock_from = slope_limits(key, group)
            forest = group in _FOREST_GROUPS or key in _FOREST_EXTRA
            own = self.own_rock
            scree = self.scree if self.scree is not None else auto_scree(self.steep, forest, own)
            top_rules.append(slope(rock_from, cliff_rock(self.steep, forest, own)))
            top_rules.append(slope(scree_from, layer(scree)))
            if self.steep_under:
                # soil is thin on steep ground: rock right under the scree
                under_rules.append(slope(scree_from, layer(self.steep) if _keeps_own_rock(self.steep, own)
                                         else strata("under")))
            if not _keeps_own_rock(self.steep, own):
                # bare rock patches on gentle ground in crystalline and volcanic country (none in classic worlds)
                top_rules.append(slope(TOR_FROM, strata("tor"), hi=scree_from))
                # ... reaching down through the soil, so a cut shows rock, not a skin over dirt
                under_rules.append(slope(TOR_FROM, strata("tor"), hi=scree_from))
        top_rules.append(layer(self.top))
        under_rules.append(layer(self.under))

        seq = [
            r_if(depth(0), r_seq(top_rules)),
            r_if(depth(self.under_extra, add_surface=True), r_seq(under_rules)),
        ]
        if self.deep is not None:
            seq.append(r_if(depth(self.deep_depth, add_surface=True, secondary=4), layer(self.deep)))
        return r_seq(seq)


def full_rule(biome_surfaces):
    """The noise-settings surface rule: bedrock floor, per-biome ground near the surface, strata everywhere below.

    biome_surfaces: (biome id, Surface, key, group) tuples."""
    per_biome = [r_if({"type": "minecraft:biome", "biome_is": [bid]}, surf.rule(key, group))
                 for bid, surf, key, group in biome_surfaces]
    return r_seq([
        r_if({"type": "minecraft:vertical_gradient", "random_name": "minecraft:bedrock_floor",
              "true_at_and_below": {"above_bottom": 0}, "false_at_and_above": {"above_bottom": 5}},
             r_block(S("bedrock"))),
        r_if({"type": "minecraft:above_preliminary_surface"}, r_seq(per_biome)),
        # rock layers, ores and the deepslate crust (which starts 63 blocks below sea level)
        STRATA,
    ])

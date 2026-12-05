"""
Surface-rule builder. Each biome describes its ground as a few layers:

  top        the exposed surface block (may be patchy via noise)
  under      the soil layer below it (depth follows the surface-depth noise)
  deep       optional thick layer below that (sandstone under sand, ice under firn,
             basalt under lava fields, terracotta bands in badlands ...)
  steep      what shows on steep slopes (bedrock outcrops instead of soil)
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


STEEP = {"type": "minecraft:steep"}


# ---------------------------------------------------------------------------
# Rules
# ---------------------------------------------------------------------------

def r_block(state):
    if state == BANDS:
        return {"type": "minecraft:bandlands"}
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
                 wet_top=None, wet_under=None, under_extra=0):
        self.top = top
        self.under = under if under is not None else S("dirt")
        self.deep = deep
        self.deep_depth = deep_depth
        self.steep = steep
        self.steep_under = steep_under
        self.wet_top = wet_top if wet_top is not None else [(S("gravel"), fine(0.25)), S("sand")]
        self.wet_under = wet_under if wet_under is not None else self.wet_top
        self.under_extra = under_extra

    def rule(self):
        top_rules = [r_if(c_not(water(0)), layer(self.wet_top))]
        if self.steep is not None:
            top_rules.append(r_if(STEEP, layer(self.steep)))
        top_rules.append(layer(self.top))

        under_rules = [r_if(c_not(water(0)), layer(self.wet_under))]
        if self.steep is not None and self.steep_under:
            under_rules.append(r_if(STEEP, layer(self.steep)))
        under_rules.append(layer(self.under))

        seq = [
            r_if(depth(0), r_seq(top_rules)),
            r_if(depth(self.under_extra, add_surface=True), r_seq(under_rules)),
        ]
        if self.deep is not None:
            seq.append(r_if(depth(self.deep_depth, add_surface=True, secondary=4), layer(self.deep)))
        return r_seq(seq)


def full_rule(biome_surfaces: list[tuple[str, Surface]]):
    """The noise-settings surface rule: bedrock floor, per-biome ground near the surface, deepslate below y=8."""
    per_biome = [r_if({"type": "minecraft:biome", "biome_is": [bid]}, surf.rule()) for bid, surf in biome_surfaces]
    return r_seq([
        r_if({"type": "minecraft:vertical_gradient", "random_name": "minecraft:bedrock_floor",
              "true_at_and_below": {"above_bottom": 0}, "false_at_and_above": {"above_bottom": 5}},
             r_block(S("bedrock"))),
        r_if({"type": "minecraft:above_preliminary_surface"}, r_seq(per_biome)),
        r_if({"type": "minecraft:vertical_gradient", "random_name": "minecraft:deepslate",
              "true_at_and_below": {"absolute": 0}, "false_at_and_above": {"absolute": 8}},
             r_block(S("deepslate", axis="y"))),
    ])

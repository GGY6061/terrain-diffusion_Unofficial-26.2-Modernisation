"""
Small JSON-building library for Minecraft 26.2 worldgen data.

Everything here returns plain dicts/lists that serialise straight to the
26.2 data-pack format (verified against the vanilla 26.2 data files).
Configured and placed features are collected in a global registry so the
generator can write them out and keep a single, stable feature order
(Minecraft rejects biome feature lists whose per-step order forms a cycle).
"""
from __future__ import annotations

import re

import json
import os
from collections import OrderedDict

NS = "terrain-diffusion-mc"


def mc(name: str) -> str:
    return name if ":" in name else "minecraft:" + name


_ID_PATH = re.compile(r"^[a-z0-9_./-]+$")


def td(name: str) -> str:
    full = name if ":" in name else f"{NS}:{name}"
    if not _ID_PATH.match(full.split(":", 1)[1]):
        raise ValueError(f"invalid identifier path: {full!r} (only a-z 0-9 _ . / - allowed)")
    return full


# ---------------------------------------------------------------------------
# Block states and providers
# ---------------------------------------------------------------------------

def S(name: str, **props) -> dict:
    d = {"Name": mc(name)}
    if props:
        d["Properties"] = {k: (str(v).lower() if isinstance(v, bool) else str(v)) for k, v in props.items()}
    return d


def log(name: str) -> dict:
    return S(name, axis="y")


def leaves(name: str, persistent: bool = False) -> dict:
    return S(name, distance=7, persistent=persistent, waterlogged=False)


def simple(state: dict) -> dict:
    return {"type": "minecraft:simple_state_provider", "state": state}


def weighted(*pairs) -> dict:
    return {"type": "minecraft:weighted_state_provider",
            "entries": [{"data": s, "weight": w} for s, w in pairs]}


def provider(x) -> dict:
    """Accept a state dict, a provider dict, or a list of (state, weight)."""
    if isinstance(x, list):
        return weighted(*x)
    if isinstance(x, dict) and "type" in x:
        return x
    return simple(x)


def noise_provider(default, low, high, threshold=-0.5, high_chance=0.33, scale=0.02, seed=2345) -> dict:
    return {"type": "minecraft:noise_threshold_provider", "seed": seed,
            "noise": {"firstOctave": 0, "amplitudes": [1.0]}, "scale": scale,
            "threshold": threshold, "high_chance": high_chance,
            "default_state": default, "low_states": low, "high_states": high}


def facing4(name: str, amount_prop: str, amounts=(1, 2, 3, 4)) -> dict:
    """Weighted provider for directional multi-segment blocks (leaf litter, petals, wildflowers)."""
    pairs = []
    for a in amounts:
        for f in ("north", "east", "south", "west"):
            pairs.append((S(name, facing=f, **{amount_prop: a}), 1))
    return weighted(*pairs)


# ---------------------------------------------------------------------------
# Int / height providers
# ---------------------------------------------------------------------------

def uniform(lo: int, hi: int) -> dict:
    return {"type": "minecraft:uniform", "min_inclusive": lo, "max_inclusive": hi}


def biased(lo: int, hi: int) -> dict:
    return {"type": "minecraft:biased_to_bottom", "min_inclusive": lo, "max_inclusive": hi}


def wlist(*pairs) -> dict:
    return {"type": "minecraft:weighted_list", "distribution": [{"data": d, "weight": w} for d, w in pairs]}


def trapezoid(lo: int, hi: int, plateau: int = 0) -> dict:
    return {"type": "minecraft:trapezoid", "min": lo, "max": hi, "plateau": plateau}


# ---------------------------------------------------------------------------
# Block predicates
# ---------------------------------------------------------------------------

def p_tag(tag: str, offset=None) -> dict:
    d = {"type": "minecraft:matching_block_tag", "tag": mc(tag) if not tag.startswith(NS) else tag}
    if offset:
        d["offset"] = list(offset)
    return d


def p_blocks(blocks, offset=None) -> dict:
    if isinstance(blocks, str):
        blocks = [blocks]
    d = {"type": "minecraft:matching_blocks", "blocks": [mc(b) for b in blocks] if len(blocks) > 1 else mc(blocks[0])}
    if offset:
        d["offset"] = list(offset)
    return d


def p_fluids(fluids, offset=None) -> dict:
    if isinstance(fluids, str):
        fluids = [fluids]
    d = {"type": "minecraft:matching_fluids", "fluids": [mc(f) for f in fluids] if len(fluids) > 1 else mc(fluids[0])}
    if offset:
        d["offset"] = list(offset)
    return d


def p_all(*ps) -> dict:
    return {"type": "minecraft:all_of", "predicates": list(ps)}


def p_any(*ps) -> dict:
    return {"type": "minecraft:any_of", "predicates": list(ps)}


def p_not(p) -> dict:
    return {"type": "minecraft:not", "predicate": p}


def p_survive(state) -> dict:
    return {"type": "minecraft:would_survive", "state": state}


def p_solid(offset=None) -> dict:
    d = {"type": "minecraft:solid"}
    if offset:
        d["offset"] = list(offset)
    return d


P_AIR = p_tag("air")
P_TRUE = {"type": "minecraft:true"}

# ---------------------------------------------------------------------------
# Placement modifiers
# ---------------------------------------------------------------------------

IN_SQUARE = {"type": "minecraft:in_square"}
BIOME = {"type": "minecraft:biome"}


def count(n) -> dict:
    return {"type": "minecraft:count", "count": n}


def rarity(n: int) -> dict:
    return {"type": "minecraft:rarity_filter", "chance": int(n)}


def heightmap(kind: str) -> dict:
    return {"type": "minecraft:heightmap", "heightmap": kind}


def water_depth(n: int) -> dict:
    return {"type": "minecraft:surface_water_depth_filter", "max_water_depth": n}


def offset_spread(xz: int, y: int) -> dict:
    return {"type": "minecraft:random_offset",
            "xz_spread": trapezoid(-xz, xz) if xz else 0,
            "y_spread": trapezoid(-y, y) if y else 0}


def filt(pred) -> dict:
    return {"type": "minecraft:block_predicate_filter", "predicate": pred}


def noise_threshold_count(level: float, below: int, above: int) -> dict:
    return {"type": "minecraft:noise_threshold_count", "noise_level": level,
            "below_noise": below, "above_noise": above}


def noise_based_count(ratio: int, factor: float, offset: float = 0.0) -> dict:
    return {"type": "minecraft:noise_based_count", "noise_to_count_ratio": ratio,
            "noise_factor": factor, "noise_offset": offset}


def height_range(lo: int, hi: int) -> dict:
    return {"type": "minecraft:height_range",
            "height": {"type": "minecraft:uniform", "min_inclusive": {"absolute": lo}, "max_inclusive": {"absolute": hi}}}


def density(avg: float) -> list:
    """Placement modifiers giving `avg` attempts per chunk on average."""
    if avg <= 0:
        raise ValueError(avg)
    if avg < 1.0:
        return [rarity(max(1, round(1.0 / avg)))]
    lo = int(avg)
    frac = avg - lo
    if frac < 0.05:
        return [count(lo)]
    w_hi = max(1, round(frac * 10))
    w_lo = max(1, 10 - w_hi)
    return [count(wlist((lo, w_lo), (lo + 1, w_hi)))]


# ---------------------------------------------------------------------------
# Feature registry
# ---------------------------------------------------------------------------

class Registry:
    def __init__(self):
        self.configured: "OrderedDict[str, dict]" = OrderedDict()
        self.placed: "OrderedDict[str, dict]" = OrderedDict()
        self.carvers: "OrderedDict[str, dict]" = OrderedDict()
        self.noises: "OrderedDict[str, dict]" = OrderedDict()
        self.order: list[str] = []          # global placed-feature order (all ids, vanilla included)

    def cf(self, name: str, ftype: str, config: dict) -> str:
        fid = td(name)
        body = {"type": mc(ftype), "config": config}
        if fid in self.configured and self.configured[fid] != body:
            raise ValueError(f"configured feature {fid} redefined differently")
        self.configured[fid] = body
        return fid

    def pf(self, name: str, feature, placement: list) -> str:
        pid = td(name)
        body = {"feature": feature, "placement": placement}
        if pid in self.placed and self.placed[pid] != body:
            raise ValueError(f"placed feature {pid} redefined differently")
        if pid not in self.placed:
            self.order.append(pid)
        self.placed[pid] = body
        return pid

    def vanilla(self, *ids: str) -> None:
        for i in ids:
            i = mc(i)
            if i not in self.order:
                self.order.append(i)

    def sort(self, ids):
        idx = {k: n for n, k in enumerate(self.order)}
        missing = [i for i in ids if i not in idx]
        if missing:
            raise KeyError(f"features not registered in global order: {missing}")
        seen, out = set(), []
        for i in sorted(ids, key=lambda k: idx[k]):
            if i not in seen:
                seen.add(i)
                out.append(i)
        return out


REG = Registry()


def inline(feature_type: str, config: dict, placement=None) -> dict:
    """An inline placed feature (used inside selectors / sequences)."""
    return {"feature": {"type": mc(feature_type), "config": config}, "placement": placement or []}


# ---------------------------------------------------------------------------
# Output helpers
# ---------------------------------------------------------------------------

def write_json(path: str, obj) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def id_to_path(root: str, kind: str, fid: str) -> str:
    ns, path = fid.split(":", 1)
    return os.path.join(root, "data", ns, "worldgen", kind, path + ".json")

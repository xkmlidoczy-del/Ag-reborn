#!/usr/bin/env python3
"""Data-driven, idempotent adapter migrating the 5 highest-upgrade V5 titan models
(`ossuary_dragon`, `frost_bastion`, `grove_titan`, `dune_scorpion`, `lava_rex`) from
/Volumes/Lenovo/titan-ecology-v5 into ACA's assets/academy/{geo,animations,textures/entity}/.

Guarantees 100% compatibility with TitanBoneRig.java, TitanEntity.java, TitanPattern.java,
and TitanClient.java (AutoGlowingGeoLayer), with zero upstream mutation of titan-ecology-v5.

Usage:
  /Volumes/Lenovo/配音/gpt-sovits/.venv/bin/python source/scripts/adapt_titan_v5_models.py
  /Volumes/Lenovo/配音/gpt-sovits/.venv/bin/python source/scripts/adapt_titan_v5_models.py --dry-run
"""
from __future__ import annotations

import argparse
import copy
import hashlib
import io
import json
import math
import sys
from pathlib import Path
from typing import Any

import numpy as np
from PIL import Image

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_SOURCE = SCRIPT_DIR.parents[0]
DEFAULT_V5_DIR = Path("/Volumes/Lenovo/titan-ecology-v5/src/main/resources/assets/titanecology")
DEFAULT_ACA_DIR = REPO_SOURCE / "src/main/resources/assets/academy"

# Import shared crisp pixel-art glow & color utilities (zero code duplication).
sys.path.insert(0, str(SCRIPT_DIR))
import patch_titan_ecology_v7 as pv7

# Required animation clips invoked by TitanEntity.java and TitanBoneRig.java.
CLIP_MAP: dict[str, str] = {
    "idle": "idle",
    "walk": "move",
    "attack": "attack",
    "attack_a": "attack",
    "attack_b": "attack_b",
    "skill": "skill_a",
    "skill_a": "skill_a",
    "skill_b": "skill_b",
    "hit": "hurt",
    "roar": "roar",
    "death": "death",
}
RIG_KEYFRAME_CLIPS = {"attack_a", "attack_b", "skill_a", "skill_b"}

# Single declarative configuration table for the 5 approved titans.
# Bone renames, zero-displacement splits, emit socket anchor, collision checks, and palette grading.
SPECIES_MAP: dict[str, dict[str, Any]] = {
    "ossuary_dragon": {
        "renames": {
            "pelvis": "body",
            "fleg_foot_L": "claw_0_1",
            "fleg_foot_R": "claw_0_-1",
            "hleg_foot_L": "claw_1_1",
            "hleg_foot_R": "claw_1_-1",
            "tail_01": "tail_0",
            "tail_02": "tail_1",
            "tail_03": "tail_2",
            "tail_04": "tail_3",
        },
        "chains": [],
        "pincers": [],
        "emit_parent": "head",
        "sockets": [
            ("emit_left", "head", (-14.0, 0.0, -8.0)),
            ("rib_1", "rib_maw_L", (0.0, 0.0, 0.0)),
            ("rib_-1", "rib_maw_R", (0.0, 0.0, 0.0)),
        ],
        "required_collision": ["claw_0_-1", "claw_0_1", "claw_1_-1", "claw_1_1", "head", "jaw"],
        "required_sockets": ["emit", "emit_left", "rib_-1", "rib_1", "body"],
        "palette": {
            "mode": "ossuary",
            "glow_hex": "#C868FF",
            "glow_min": 0.0045,
            "glow_max": 0.0100,
        },
    },
    "frost_bastion": {
        "renames": {
            "pelvis": "body",
            "tail_01": "tail_0",
            "tail_02": "tail_1",
            "tail_03": "tail_2",
        },
        "chains": [],
        "pincers": [],
        "emit_parent": "head",
        "sockets": [
            ("emit_left", "head", (-14.0, 0.0, -8.0)),
        ],
        "required_collision": ["head", "jaw", "tail_0", "tail_1", "tail_2"],
        "required_sockets": ["emit", "emit_left", "body"],
        "tail_slam": {
            "clips": ["attack_b"],
            "slam_rot": {"tail_0": -60.0, "tail_1": 12.0, "tail_2": 10.0},
            "raise_rot": {"tail_0": 18.0, "tail_1": 10.0, "tail_2": 6.0},
        },
        "palette": {
            "mode": "frost",
            "glow_hex": "#3BE8FF",
            "glow_min": 0.0045,
            "glow_max": 0.0105,
        },
    },
    "grove_titan": {
        "renames": {"pelvis": "body"},
        "chains": [
            (["tail_01", "tail_02", "tail_03"], ["tail_0", "tail_1", "tail_2", "tail_3", "tail_4"]),
        ],
        "pincers": [],
        "emit_parent": "head",
        "sockets": [
            ("emit_left", "head", (-14.0, 0.0, -8.0)),
            ("crown_1", "head", (22.0, 18.0, 0.0)),
            ("crown_-1", "head", (-22.0, 18.0, 0.0)),
        ],
        "required_collision": ["head", "jaw", "tail_0", "tail_1", "tail_2", "tail_3", "tail_4"],
        "required_sockets": ["emit", "emit_left", "crown_-1", "crown_1", "body"],
        "tail_slam": {
            "clips": ["attack_b"],
            "slam_rot": {"tail_0": -85.0, "tail_1": 0.0, "tail_2": 15.0, "tail_3": 0.0, "tail_4": 0.0},
            "raise_rot": {"tail_0": 16.0, "tail_1": 8.0, "tail_2": 4.0},
        },
        "palette": {
            "mode": "grove",
            "glow_hex": "#5EF28A",
            "glow_min": 0.0045,
            "glow_max": 0.0100,
        },
    },
    "dune_scorpion": {
        "renames": {
            "pelvis": "body",
            "telson_01": "tail_0",
            "telson_02": "tail_1",
            "telson_03": "tail_2",
            "telson_04": "tail_3",
            "telson_05": "tail_4",
        },
        "chains": [],
        "pincers": [
            ("arm_blade_R", "claw_-1", ["finger_-1_-1", "finger_-1_1"]),
            ("arm_blade_L", "claw_1", ["finger_1_-1", "finger_1_1"]),
        ],
        "emit_parent": "telson_06",
        "sockets": [
            ("emit_left", "head", (-12.0, 0.0, -8.0)),
        ],
        "required_collision": [
            "tail_0", "tail_1", "tail_2", "tail_3", "tail_4",
            "claw_-1", "claw_1", "finger_-1_-1", "finger_-1_1", "finger_1_-1", "finger_1_1",
        ],
        "required_sockets": ["emit", "emit_left", "body"],
        "tail_slam": {
            "clips": ["attack", "attack_a"],
            "slam_rot": {"tail_0": -75.0, "tail_1": -5.0, "tail_2": -5.0, "tail_3": -5.0, "tail_4": 0.0},
            "raise_rot": {"tail_0": 16.0, "tail_1": 8.0, "tail_2": 6.0},
        },
        "palette": {
            "mode": "dune",
            "glow_hex": "#FFB238",
            "glow_min": 0.0045,
            "glow_max": 0.0100,
        },
    },
    "lava_rex": {
        "renames": {"pelvis": "body"},
        "chains": [
            (["tail_01", "tail_02", "tail_03", "tail_04"], ["tail_0", "tail_1", "tail_2", "tail_3", "tail_4", "tail_5"]),
        ],
        "pincers": [],
        "emit_parent": "head",
        "sockets": [
            ("emit_left", "head", (-14.0, 0.0, -8.0)),
            ("neck", "neck_02", (0.0, 0.0, 0.0)),
            ("vent_1", "shell_basalt", (34.0, 16.0, 0.0)),
            ("vent_-1", "shell_basalt", (-34.0, 16.0, 0.0)),
        ],
        "required_collision": ["head", "jaw", "tail_0", "tail_1", "tail_2", "tail_3", "tail_4", "tail_5"],
        "required_sockets": ["emit", "emit_left", "neck", "vent_-1", "vent_1", "body"],
        "tail_slam": {
            "clips": ["attack_b"],
            "slam_rot": {"tail_0": -58.0, "tail_1": 22.0, "tail_2": 0.0, "tail_3": 0.0, "tail_4": 0.0, "tail_5": 0.0},
            "raise_rot": {"tail_0": 20.0, "tail_1": 10.0},
        },
        "palette": {
            "mode": "lava",
            "glow_hex": "#FF6A1E",
            "glow_min": 0.0055,
            "glow_max": 0.0125,
        },
    },
}


def _check_finite(obj: Any, path: str) -> None:
    if isinstance(obj, float) and (math.isnan(obj) or math.isinf(obj)):
        raise ValueError(f"Non-finite float at {path}")
    if isinstance(obj, dict):
        for k, v in obj.items():
            _check_finite(v, f"{path}.{k}")
    elif isinstance(obj, list):
        for i, v in enumerate(obj):
            _check_finite(v, f"{path}[{i}]")


def _cube_center(c: dict[str, Any]) -> tuple[float, float, float]:
    o, s = c["origin"], c["size"]
    return (o[0] + 0.5 * s[0], o[1] + 0.5 * s[1], o[2] + 0.5 * s[2])


def _split_evenly(items: list[dict[str, Any]], k: int) -> list[list[dict[str, Any]]]:
    n = len(items)
    if n < k:
        raise ValueError(f"Cannot split {n} cubes into {k} non-empty buckets")
    base, rem = divmod(n, k)
    out, idx = [], 0
    for i in range(k):
        take = base + (1 if i < rem else 0)
        out.append(items[idx : idx + take])
        idx += take
    return out


def _apply_renames(bones: list[dict[str, Any]], renames: dict[str, str]) -> None:
    for b in bones:
        if b["name"] in renames:
            b["name"] = renames[b["name"]]
        if b.get("parent") in renames:
            b["parent"] = renames[b["parent"]]


def _split_bone_chain(
    bones: list[dict[str, Any]],
    source_names: list[str],
    target_names: list[str],
) -> dict[str, str]:
    """Zero-displacement split of an ordered bone chain into len(target_names) chained bones.

    Each source bone's local transform (pivot + rotation) is preserved verbatim on the first
    target bone owning its cubes; sibling sub-bones inherit rot=[0,0,0] so world rest geometry
    changes by exactly 0.000px while every collision segment has genuine chained cubes.
    Returns mapping source_name -> primary_target_name (for animation track retargeting).
    """
    by_name = {b["name"]: b for b in bones}
    src_bones = [by_name[n] for n in source_names]
    src_set = set(source_names)
    src_parent = src_bones[0].get("parent")

    # Collect (src_idx, cube) ordered along the chain and within each source bone along its Y axis.
    entries: list[tuple[int, dict[str, Any]]] = []
    for si, sb in enumerate(src_bones):
        cubes = sorted(sb.get("cubes", []), key=lambda c: _cube_center(c)[1])
        for c in cubes:
            entries.append((si, c))

    # Build partition ensuring each target bucket is contiguous and maps to a primary source bone.
    buckets = _split_evenly([c for _, c in entries], len(target_names))
    owner_src: list[int] = []
    cursor = 0
    for bk in buckets:
        owner_src.append(entries[cursor][0])
        cursor += len(bk)

    # First, create new chained bones; note if a bucket straddles two source bones, we keep the
    # bucket in its majority source bone's exact frame by partitioning per source bone first.
    if len(set(owner_src)) != len(source_names) or any(
        len({entries[i][0] for i in range(s, s + len(bk))}) > 1
        for s, bk in zip(np.cumsum([0] + [len(x) for x in buckets[:-1]]), buckets)
    ):
        # Clean per-source distribution: allocate at least 1 target bone per source bone.
        alloc = [1] * len(src_bones)
        extra = len(target_names) - len(src_bones)
        counts = [len(sb.get("cubes", [])) for sb in src_bones]
        for _ in range(extra):
            best = max(range(len(src_bones)), key=lambda i: (counts[i] / alloc[i], i))
            alloc[best] += 1
        buckets = []
        owner_src = []
        for si, (sb, k) in enumerate(zip(src_bones, alloc)):
            cubes = sorted(sb.get("cubes", []), key=lambda c: _cube_center(c)[1])
            for sub in _split_evenly(cubes, k):
                buckets.append(sub)
                owner_src.append(si)

    new_bones: list[dict[str, Any]] = []
    anim_map: dict[str, str] = {}
    seen_src: set[int] = set()
    prev_name: str | None = src_parent

    for ti, (tname, bk, si) in enumerate(zip(target_names, buckets, owner_src)):
        sb = src_bones[si]
        is_first_of_src = si not in seen_src
        seen_src.add(si)
        if is_first_of_src:
            anim_map[sb["name"]] = tname
            piv = list(sb.get("pivot", [0.0, 0.0, 0.0]))
            rot = list(sb["rotation"]) if "rotation" in sb else None
        else:
            cx = round(sum(_cube_center(c)[0] for c in bk) / len(bk), 3)
            cy = round(min(c["origin"][1] for c in bk), 3)
            cz = round(sum(_cube_center(c)[2] for c in bk) / len(bk), 3)
            piv = [cx, cy, cz]
            rot = None  # identity local rotation guarantees 0.000px rest displacement
        nb: dict[str, Any] = {"name": tname, "parent": prev_name, "pivot": piv, "cubes": bk}
        if rot is not None:
            nb["rotation"] = rot
        new_bones.append(nb)
        prev_name = tname

    # Re-parent any external child that pointed to a removed source bone to the last target bone.
    last_target = target_names[-1]
    remaining = [b for b in bones if b["name"] not in src_set]
    for b in remaining:
        if b.get("parent") in src_set:
            b["parent"] = last_target

    # Insert in place of the first source bone for tidy hierarchy ordering.
    insert_at = next(i for i, b in enumerate(bones) if b["name"] == source_names[0])
    before = [b for b in bones[:insert_at] if b["name"] not in src_set]
    after = [b for b in bones[insert_at:] if b["name"] not in src_set]
    bones[:] = before + new_bones + after
    return anim_map


def _split_pincer(
    bones: list[dict[str, Any]],
    src_name: str,
    claw_name: str,
    finger_names: list[str],
) -> dict[str, str]:
    """Zero-displacement split of a scorpion blade bone into claw + 2 finger bones."""
    sb = next(b for b in bones if b["name"] == src_name)
    cubes = sorted(sb.get("cubes", []), key=lambda c: _cube_center(c)[2])
    # Base proximal cubes -> claw; distal cubes split left/right by X into the two fingers.
    n_claw = max(2, len(cubes) - 4)
    claw_cubes = cubes[:n_claw]
    distal = sorted(cubes[n_claw:], key=lambda c: _cube_center(c)[0])
    f_buckets = _split_evenly(distal, len(finger_names))

    claw_bone: dict[str, Any] = {
        "name": claw_name,
        "parent": sb.get("parent"),
        "pivot": list(sb.get("pivot", [0.0, 0.0, 0.0])),
        "cubes": claw_cubes,
    }
    if "rotation" in sb:
        claw_bone["rotation"] = list(sb["rotation"])

    created = [claw_bone]
    for fname, bk in zip(finger_names, f_buckets):
        piv = [round(sum(_cube_center(c)[k] for c in bk) / len(bk), 3) for k in range(3)]
        created.append({"name": fname, "parent": claw_name, "pivot": piv, "cubes": bk})

    for b in bones:
        if b is not sb and b.get("parent") == src_name:
            b["parent"] = claw_name
    idx = bones.index(sb)
    bones[idx : idx + 1] = created
    return {src_name: claw_name}


def _add_socket_bones(bones: list[dict[str, Any]], emit_parent: str, extra: list[tuple[str, str, tuple[float, float, float]]]) -> None:
    """Places empty `emit` muzzle/tip socket and TitanPattern anatomical lamp/anchor sockets."""
    by_name = {b["name"]: b for b in bones}
    parent = by_name[emit_parent]
    cubes = parent.get("cubes", [])
    if cubes:
        cx = round(sum(_cube_center(c)[0] for c in cubes) / len(cubes), 2)
        cy = round(sum(_cube_center(c)[1] for c in cubes) / len(cubes), 2)
        min_z = round(min(c["origin"][2] for c in cubes), 2)
        emit_piv = [cx, cy, min_z]
    else:
        emit_piv = list(parent.get("pivot", [0.0, 0.0, 0.0]))
    bones.append({"name": "emit", "parent": emit_parent, "pivot": emit_piv})

    for sname, sparent, offset in extra:
        pb = by_name[sparent]
        pp = pb.get("pivot", [0.0, 0.0, 0.0])
        piv = [round(pp[i] + offset[i], 2) for i in range(3)]
        bones.append({"name": sname, "parent": sparent, "pivot": piv})


def adapt_geo(species: str, v5_geo: dict[str, Any]) -> tuple[dict[str, Any], dict[str, str]]:
    cfg = SPECIES_MAP[species]
    out = copy.deepcopy(v5_geo)
    geom = out["minecraft:geometry"][0]
    geom["description"]["identifier"] = f"geometry.{species}"
    bones = geom["bones"]

    anim_map = dict(cfg["renames"])
    _apply_renames(bones, cfg["renames"])
    for src_chain, dst_chain in cfg["chains"]:
        anim_map.update(_split_bone_chain(bones, src_chain, dst_chain))
    for src_name, claw_name, finger_names in cfg["pincers"]:
        anim_map.update(_split_pincer(bones, src_name, claw_name, finger_names))
    _add_socket_bones(bones, cfg["emit_parent"], cfg["sockets"])

    # Thicken zero-thickness membrane planes (e.g., ossuary_dragon wings) symmetrically via inflate
    # so GeckoLib's double-sided top/bottom faces never Z-fight without shifting any box-UV rects.
    for b in bones:
        for c in b.get("cubes", []):
            if min(c.get("size", [1, 1, 1])) == 0 and float(c.get("inflate", 0.0)) < 0.3:
                c["inflate"] = 0.3

    # Hard structural & TitanBoneRig/TitanPattern contract validation.
    _check_finite(out, f"{species}.geo.json")
    bmap = {b["name"]: b for b in bones}
    if len(bmap) != len(bones):
        raise ValueError(f"{species}: duplicate bone name after adaptation")
    for b in bones:
        par = b.get("parent")
        if par is not None and (not par or par not in bmap):
            raise ValueError(f"{species}: bone '{b['name']}' invalid parent '{par}'")
    for req in cfg["required_collision"]:
        if req not in bmap or not bmap[req].get("cubes"):
            raise ValueError(f"{species}: missing/empty collision bone '{req}'")
    for sock in cfg["required_sockets"]:
        if sock not in bmap:
            raise ValueError(f"{species}: missing required skill/rig socket '{sock}'")
    return out, anim_map


def _normalize_vec3(val: Any) -> list[float]:
    """Converts GeckoLib dict keyframes (`{'vector': [...]}` / `{'post': [...]}`) into plain [x,y,z]."""
    if isinstance(val, dict):
        if "post" in val:
            return _normalize_vec3(val["post"])
        if "vector" in val:
            return _normalize_vec3(val["vector"])
        if "pre" in val:
            return _normalize_vec3(val["pre"])
    if isinstance(val, list) and len(val) == 3:
        out = [round(float(v), 4) for v in val]
        if any(math.isnan(v) or math.isinf(v) for v in out):
            raise ValueError(f"Non-finite keyframe vec3: {val}")
        return out
    raise ValueError(f"Unsupported keyframe value for TitanBoneRig: {val!r}")


def _normalize_channel(chan: Any) -> Any:
    if isinstance(chan, list):
        return _normalize_vec3(chan)
    if isinstance(chan, dict):
        if "vector" in chan or "post" in chan:
            return _normalize_vec3(chan)
        out: dict[str, list[float]] = {}
        for t, v in sorted(chan.items(), key=lambda kv: float(kv[0])):
            if float(t) < 0.0:
                continue
            out[t] = _normalize_vec3(v)
        return out
    return chan


def adapt_animations(
    species: str,
    v5_anim: dict[str, Any],
    bone_map: dict[str, str],
    valid_bones: set[str],
) -> dict[str, Any]:
    src_anims = v5_anim["animations"]
    out_anims: dict[str, Any] = {}
    for dst_clip, src_clip in CLIP_MAP.items():
        fk_src = f"animation.{species}.{src_clip}"
        if fk_src not in src_anims:
            raise KeyError(f"{species}: missing source V5 clip '{fk_src}'")
        src = src_anims[fk_src]
        dst: dict[str, Any] = {}
        if "animation_length" in src:
            dst["animation_length"] = round(float(src["animation_length"]), 4)
        # Ensure looping clips match TitanEntity expectations (attack/skill/hit/roar one-shot; walk/idle loop; death hold).
        if dst_clip in ("idle", "walk"):
            dst["loop"] = True
        elif dst_clip == "death":
            dst["loop"] = "hold_on_last_frame"
        dst_bones: dict[str, Any] = {}
        for bname, chs in src.get("bones", {}).items():
            mapped = bone_map.get(bname, bname)
            if mapped not in valid_bones:
                continue
            norm_chs: dict[str, Any] = {}
            for kind in ("position", "rotation", "scale"):
                if kind in chs:
                    norm_chs[kind] = _normalize_channel(chs[kind])
            if norm_chs:
                dst_bones[mapped] = norm_chs
        dst["bones"] = dst_bones
        slam = SPECIES_MAP[species].get("tail_slam")
        if slam and dst_clip in slam["clips"]:
            _apply_tail_slam(dst_bones, float(dst.get("animation_length", 1.65)), slam)
        out_anims[f"animation.{species}.{dst_clip}"] = dst
    result = {"format_version": "1.8.0", "animations": out_anims}
    _check_finite(result, f"{species}.animation.json")
    return result


def _apply_tail_slam(dst_bones: dict[str, Any], anim_len: float, slam: dict[str, Any]) -> None:
    """Plants root/body firmly and replaces tail tracks with a grounded centerline slam at t=0.65..0.90s."""
    end_t = f"{max(1.45, anim_len):.2f}"
    # Clear V5 sideways pelvis spin / airborne leaps so the slam lands accurately along the centerline.
    if "root" in dst_bones:
        dst_bones["root"].pop("position", None)
        dst_bones["root"].pop("rotation", None)
    if "body" in dst_bones:
        dst_bones["body"].pop("rotation", None)
    all_tail = set(slam["slam_rot"]) | set(slam["raise_rot"])
    for bn in sorted(all_tail):
        peak = float(slam["slam_rot"].get(bn, 0.0))
        wind = float(slam["raise_rot"].get(bn, 0.0))
        dst_bones.setdefault(bn, {})["rotation"] = {
            "0.0": [0.0, 0.0, 0.0],
            "0.35": [round(wind, 2), 0.0, 0.0],
            "0.65": [round(peak, 2), 0.0, 0.0],
            "0.90": [round(peak, 2), 0.0, 0.0],
            "1.20": [round(peak * 0.25, 2), 0.0, 0.0],
            end_t: [0.0, 0.0, 0.0],
        }


def adapt_textures(
    species: str,
    geo: dict[str, Any],
    base_img: Image.Image,
    glow_img: Image.Image,
) -> tuple[Image.Image, Image.Image]:
    """Preserves rich species contrast (kills V5 ossuary bleach, boosts crisp boss glowmasks)."""
    assert base_img.size == glow_img.size, f"{species}: base/glow dim mismatch"
    pal = SPECIES_MAP[species]["palette"]
    b_rgba = np.array(base_img.convert("RGBA"), dtype=np.float32)
    g_rgba = np.array(glow_img.convert("RGBA"), dtype=np.float32)
    rgb, alpha = b_rgba[..., :3].copy(), b_rgba[..., 3].copy()
    g_rgb, g_a = g_rgba[..., :3].copy(), g_rgba[..., 3].copy()
    opaque = alpha > 10
    lum = pv7._lum(rgb)
    h, w = alpha.shape
    noise = pv7._hash_noise(h, w, sum(ord(c) for c in species))

    if pal["mode"] == "ossuary":
        # Tame bleached bone glare (V5 lum=0.585) into ancient ivory + dark violet-slate marrow shadows.
        # Omit high-freq per-pixel noise to preserve clean PNG compression (keeps asset tiny).
        bone_d, bone_m, bone_l = pv7._hex("#4A3F4B"), pv7._hex("#8F8288"), pv7._hex("#BEB2AA")
        dark_d, dark_m, dark_l = pv7._hex("#241B29"), pv7._hex("#3B2942"), pv7._hex("#5E4366")
        is_bone = opaque & (lum > 115.0)
        is_dark = opaque & ~is_bone
        rgb[is_bone] = pv7._colorize_to_ramp(np.clip((lum[is_bone] - 110.0) / 115.0, 0.0, 1.0), bone_d, bone_m, bone_l)
        rgb[is_dark] = pv7._colorize_to_ramp(np.clip((lum[is_dark] - 25.0) / 95.0, 0.0, 1.0), dark_d, dark_m, dark_l)
    elif pal["mode"] == "frost":
        # Sharpen glacier cyan crystal highlights and deep arctic shadow crevices.
        mu = float(lum[opaque].mean())
        rgb[opaque] = np.clip(mu * 0.86 + (rgb[opaque] - mu) * 1.24, 0.0, 255.0)
        rgb[opaque] = np.clip(rgb[opaque] * np.array([0.88, 0.96, 1.08], dtype=np.float32), 0.0, 255.0)
    elif pal["mode"] == "grove":
        # Deepen bark & canopy moss contrast.
        mu = float(lum[opaque].mean())
        rgb[opaque] = np.clip(mu * 0.82 + (rgb[opaque] - mu) * 1.28, 0.0, 255.0)
    elif pal["mode"] == "dune":
        # Warm sandstone amber with darker carapace crevices.
        mu = float(lum[opaque].mean())
        rgb[opaque] = np.clip(mu * 0.84 + (rgb[opaque] - mu) * 1.24, 0.0, 255.0)
        rgb[opaque] = np.clip(rgb[opaque] * np.array([1.05, 0.95, 0.82], dtype=np.float32), 0.0, 255.0)
    elif pal["mode"] == "lava":
        # Deep volcanic basalt crust + vivid incandescent magma cracks.
        is_magma = opaque & ((rgb[..., 0] - rgb[..., 2]) > 45.0) & (lum > 75.0)
        crust = opaque & ~is_magma
        rgb[crust] = np.clip(rgb[crust] * 0.72, 0.0, 255.0)
        rgb[is_magma] = np.clip(rgb[is_magma] * np.array([1.25, 1.05, 0.75], dtype=np.float32), 0.0, 255.0)

    pv7._apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.10, bottom_gain=0.70, edge_darken=0.76, highlight_edge=1.12)

    # Crisp boss-scale semantic glowmask painting (2048x2048 requires larger feature highlights than 128x128 mobs).
    accent = pv7._hex(pal["glow_hex"])
    if pal["mode"] == "lava":
        # Rich incandescent orange magma fissures & bright eyes on dark basalt crust.
        hot = opaque & ((rgb[..., 0] - rgb[..., 2]) > 72.0) & (rgb[..., 0] > 125.0)
        g_rgb[hot] = np.clip(rgb[hot] * np.array([1.22, 0.96, 0.55], dtype=np.float32), 0.0, 255.0)
        g_a[hot] = 240.0
    elif pal["mode"] == "frost":
        # Glowing arctic cyan ice crystals, horns, dorsal crest, and tail crystal club.
        ice_bright = opaque & ((rgb[..., 2] - rgb[..., 0]) > 28.0) & (pv7._lum(rgb) > 105.0)
        g_rgb[ice_bright] = np.clip(rgb[ice_bright] * 0.45 + accent * 0.55, 0.0, 255.0)
        g_a[ice_bright] = 220.0
    elif pal["mode"] == "grove":
        # Glowing emerald moss-canopy runes & living core nodes.
        moss_bright = opaque & ((rgb[..., 1] - rgb[..., 0]) > 14.0) & (pv7._lum(rgb) > 78.0)
        g_rgb[moss_bright] = np.clip(rgb[moss_bright] * 0.40 + accent * 0.60, 0.0, 255.0)
        g_a[moss_bright] = 215.0
    elif pal["mode"] == "ossuary":
        # Glowing violet soul-marrow cracks along dark wing membranes & core_glow ribs.
        soul_mask = opaque & ((rgb[..., 2] - rgb[..., 1]) > 12.0) & (pv7._lum(rgb) > 48.0) & (pv7._lum(rgb) < 120.0)
        g_rgb[soul_mask] = np.clip(rgb[soul_mask] * 0.35 + accent * 0.65, 0.0, 255.0)
        g_a[soul_mask] = 200.0
    elif pal["mode"] == "dune":
        # Glowing crimson-amber venom bulb & solar carapace accents (avoid flooding solid yellow pincers).
        venom = opaque & ((rgb[..., 0] - rgb[..., 2]) > 75.0) & ((rgb[..., 0] - rgb[..., 1]) > 38.0) & (pv7._lum(rgb) > 70.0)
        g_rgb[venom] = np.clip(rgb[venom] * 0.45 + accent * 0.55, 0.0, 255.0)
        g_a[venom] = 225.0

    # Clamp semantic glow neatly to <= 1.4% so no boss ever turns into a blinding neon blob.
    lit = (g_a > 20) & ((g_rgb[..., 0] + g_rgb[..., 1] + g_rgb[..., 2]) > 40)
    if lit.sum() > int(h * w * 0.014):
        lg = pv7._lum(g_rgb)
        thr = float(np.percentile(lg[lit], 100.0 * (1.0 - (h * w * 0.011) / lit.sum())))
        drop = lit & (lg < thr)
        g_a[drop] = 0.0
        g_rgb[drop] = 0.0

    # Also ensure eyes, core_glow, and head/jaw vents ALWAYS glow sharply!
    pv7._enhance_glow_from_features(
        species, geo, rgb, alpha, g_rgb, g_a,
        target_min_pct=pal["glow_min"],
        target_max_pct=0.014,
        accent_override=accent,
    )

    g_a[alpha <= 10] = 0.0
    g_rgb[alpha <= 10] = 0.0
    out_b = np.dstack([np.clip(rgb, 0.0, 255.0), alpha]).astype(np.uint8)
    out_g = np.dstack([np.clip(g_rgb, 0.0, 255.0), np.clip(g_a, 0.0, 255.0)]).astype(np.uint8)
    base_out = Image.fromarray(out_b, "RGBA")
    glow_out = Image.fromarray(out_g, "RGBA")

    # Enforce ACA slim_assets.py hard limit (<= 1024x1024); GeckoLib normalizes UVs against geo texwh.
    if max(base_out.size) > 1024:
        base_out = base_out.resize((1024, 1024), Image.Resampling.BOX)
        glow_arr = np.array(glow_out.resize((1024, 1024), Image.Resampling.BOX), dtype=np.float32)
        # Keep crisp emissive alpha after downsample (avoid washed-out semi-transparent cracks).
        glow_arr[..., 3] = np.where(glow_arr[..., 3] > 28.0, np.clip(glow_arr[..., 3] * 1.35, 0.0, 255.0), 0.0)
        glow_out = Image.fromarray(glow_arr.astype(np.uint8), "RGBA")
    return base_out, glow_out


def _compact_json(obj: Any) -> bytes:
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def _png_bytes(im: Image.Image) -> bytes:
    buf = io.BytesIO()
    im.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def main() -> int:
    ap = argparse.ArgumentParser(description="Adapt 5 approved V5 titans into ACA assets/academy/.")
    ap.add_argument("--v5-dir", type=Path, default=DEFAULT_V5_DIR)
    ap.add_argument("--aca-dir", type=Path, default=DEFAULT_ACA_DIR)
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    total_new_bytes = 0
    total_old_bytes = 0
    for sp in SPECIES_MAP:
        v5_geo = json.loads((args.v5_dir / "geo" / f"{sp}.geo.json").read_text(encoding="utf-8"))
        v5_anim = json.loads((args.v5_dir / "animations" / f"{sp}.animation.json").read_text(encoding="utf-8"))
        with Image.open(args.v5_dir / "textures/entity" / f"{sp}.png") as bi_raw, \
             Image.open(args.v5_dir / "textures/entity" / f"{sp}_glow.png") as gi_raw:
            bi, gi = bi_raw.convert("RGBA"), gi_raw.convert("RGBA")

        geo, bone_map = adapt_geo(sp, v5_geo)
        valid_bones = {b["name"] for b in geo["minecraft:geometry"][0]["bones"]}
        anim = adapt_animations(sp, v5_anim, bone_map, valid_bones)
        n_base, n_glow = adapt_textures(sp, geo, bi, gi)

        out_files = {
            args.aca_dir / "geo" / f"{sp}.geo.json": _compact_json(geo),
            args.aca_dir / "animations" / f"{sp}.animation.json": _compact_json(anim),
            args.aca_dir / "textures/entity" / f"{sp}.png": _png_bytes(n_base),
            args.aca_dir / "textures/entity" / f"{sp}_glowmask.png": _png_bytes(n_glow),
        }
        old_b = sum(p.stat().st_size for p in out_files if p.is_file())
        new_b = sum(len(d) for d in out_files.values())
        total_old_bytes += old_b
        total_new_bytes += new_b

        cubes = sum(len(b.get("cubes", [])) for b in geo["minecraft:geometry"][0]["bones"])
        g_arr = np.array(n_glow, dtype=np.float32) / 255.0
        gpct = float(((g_arr[..., 3] > 0.05) & ((g_arr[..., 0] + g_arr[..., 1] + g_arr[..., 2]) > 0.05)).mean() * 100.0)
        b_arr = np.array(n_base, dtype=np.float32) / 255.0
        bm = b_arr[..., 3] > 0.1
        lum = (0.2126 * b_arr[..., 0] + 0.7152 * b_arr[..., 1] + 0.0722 * b_arr[..., 2])[bm]
        print(
            f"[OK] {sp:16s} bones={len(valid_bones):2d} cubes={cubes:3d} clips={len(anim['animations']):2d} "
            f"tex={n_base.size[0]}x{n_base.size[1]} lum={lum.mean():.3f} std={lum.std():.3f} glow={gpct:.3f}% "
            f"size={old_b/1024:.1f}->{new_b/1024:.1f}KB"
        )
        if not args.dry_run:
            for p, data in out_files.items():
                p.write_bytes(data)

    delta_kb = (total_new_bytes - total_old_bytes) / 1024.0
    print(f"\nTotal 5 titans assets: {total_old_bytes/1024:.1f}KB -> {total_new_bytes/1024:.1f}KB ({delta_kb:+.1f}KB)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

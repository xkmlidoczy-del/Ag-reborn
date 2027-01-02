#!/usr/bin/env python3
"""Reproducible surgical asset patcher for ACA's embedded Titan Ecology V6/V7 assets.

Runs in-memory on top of /Volumes/Lenovo/titan-ecology-v5 assets (never modifying upstream V5!).
1. Geometry: Removes the 21 broken floating/bloated `_ensure_worm_cuffs` (`wc_cuff_*`) cubes across
   the 11 affected WORM_CHAIN species (matched strictly by bone + origin + size + inflate).
2. Texture & AO: Fixes bleached/plastic textures (`te_flak_barrage_tortoise`, `remnant_scrap`,
   `te_walking_cranium`, `te_marrow_bore_beetle`, `te_ossuary_lamprey`, `te_drowned_rib_leviathan`,
   `te_cinder_hagfish`, `te_capacitor_medusa_drone`, `te_hyper_bloater_gastgeber`,
   `te_verwa_root_snare`, `te_lantern_mycelium_slug`, `te_deadwood_mimic_boa`,
   `te_calamity_gazen_angler`, plus subtle UV-face bevel AO on the flattest `std<0.095` alloy/mech species).
3. Glowmask: Improves night readability strictly on existing emissive pixels / eyes / cores / dorsal
   nodes / gills (target ~0.45%–1.5% on Apex/Calamity/Colony/Remnant and dim `<0.25%` species),
   keeping main body carapaces 0% emissive and preserving exact base/glow pixel dimensions.

Deterministic & idempotent (zero randomness beyond stable coordinate hashes).
"""
from __future__ import annotations

import copy
import math
from typing import Any

import numpy as np
from PIL import Image

# Exact rogue `_ensure_worm_cuffs` cubes verified against V5 WORM_CHAIN.py:72-91 and rendered 3D views.
# Format: species_id -> list of (bone_name, origin, size, inflate)
WORM_CUFF_REMOVALS: dict[str, list[tuple[str, list[float], list[int], float]]] = {
    "te_ossuary_lamprey": [
        ("seg_02", [-2.0, 7.88, -16.32], [4, 7, 4], 0.57),
        ("seg_03", [-2.0, 7.5, -9.68], [4, 7, 4], 0.555),
    ],
    "te_cinder_hagfish": [
        ("seg_01", [-2.0, 8.46, -23.24], [4, 4, 4], 0.36),
        ("seg_03", [-2.0, 7.54, -10.32], [4, 7, 5], 0.612),
    ],
    "te_deadwood_mimic_boa": [
        ("head", [-2.0, 8.6, -26.9], [4, 4, 4], 0.52),
        ("seg_03", [-2.0, 9.28, -12.68], [4, 5, 4], 0.5),
    ],
    "te_nerve_hairworm": [
        ("head", [-2.0, 5.47, -28.38], [4, 4, 5], 0.42),
        ("head", [-2.0, 5.47, -28.38], [4, 4, 5], 0.513),
    ],
    "te_lantern_mycelium_slug": [
        ("seg_01", [-2.0, 1.87, -16.19], [4, 4, 4], 0.5),
        ("seg_03", [-2.0, 1.41, -5.77], [4, 4, 4], 0.5),
    ],
    "te_hollow_reed_snail": [
        ("seg_01", [-2.0, 1.87, -14.01], [4, 4, 4], 0.5),
        ("head", [-2.0, 2.77, -16.76], [4, 4, 4], 0.632),
    ],
    "te_bark_grazer_snail": [
        ("seg_01", [-2.0, 1.87, -14.01], [4, 4, 4], 0.5),
        ("head", [-2.0, 2.69, -16.76], [4, 4, 4], 0.613),
    ],
    "te_carapace_drill_whelk": [
        ("seg_01", [-2.0, 2.98, -14.01], [4, 4, 4], 0.5),
        ("seg_02", [-2.0, 2.84, -8.79], [4, 4, 4], 0.57),
    ],
    "te_coolant_siphon_snail": [
        ("seg_01", [-2.0, 1.87, -14.01], [4, 4, 4], 0.5),
        ("head", [-2.0, 2.69, -16.76], [4, 4, 4], 0.594),
    ],
    "te_lichen_carpet_planarian": [
        ("seg_02", [-2.0, 1.4, -12.21], [4, 4, 4], 0.57),
    ],
    "te_rift_fluke_leech": [
        ("seg_02", [-2.0, 3.02, -11.42], [4, 4, 4], 0.57),
        ("seg_03", [-2.0, 3.18, -6.08], [4, 4, 4], 0.5),
    ],
}

# Flat low-contrast species (std < 0.095) that receive crisp UV-face bevel AO + edge highlight polish
FLAT_CONTRAST_SPECIES = {
    "te_coolant_siphon_snail",
    "te_amphib_torpedo_croc",
    "te_combiner_vanguard_wolf",
    "te_calamity_hindenburg_jelly",
    "te_coil_sentinel_hound",
    "te_bastion_shield_rhino",
    "te_slag_drill_mole",
    "te_cryo_emitter_crab",
    "te_rift_chimera_wyrm",
    "te_calamity_gazen_angler",
}

PRIORITY_GLOW_SPECIES = {
    "colony_flesh",
    "colony_fungal",
    "colony_parasite",
    "colony_transformer",
    "remnant_flesh",
    "remnant_litter",
    "remnant_marrow",
    "remnant_scrap",
    "te_abyss_marrow_wyrm",
    "te_aether_dreadnought_ray",
    "te_calamity_gazen_angler",
    "te_calamity_hindenburg_jelly",
    "te_calamity_hohlfresser",
    "te_calamity_sieger_hulk",
    "te_drowned_rib_leviathan",
    "te_heart_of_basalt_colossus",
    "te_ossuary_brood_archon",
    "te_ribcage_amalgam",
    "te_rift_chimera_wyrm",
    "te_twin_maw_tyrant",
    "te_basalt_frill_ceratops",
    "te_gizzard_gulper_bird",
    "te_marrow_velvet_worm",
    "te_bark_grazer_snail",
    "te_coolant_siphon_snail",
    "te_pyre_knuckle_ape",
    "te_sinew_lasher_brute",
    "te_bloat_cyst_carrier",
    "te_marrow_leech_golem",
    "te_ossuary_lamprey",
    "te_cinder_hagfish",
    "te_hyper_cordyceps_knight",
    "te_mimic_husk_host",
    "te_deadwood_mimic_boa",
    "te_gore_horn_behemoth",
    "te_carapace_drill_whelk",
    "te_hollow_reed_snail",
    "te_bone_snare_polyp",
    "te_verwa_root_snare",
    "te_flak_barrage_tortoise",
    "te_walking_cranium",
    "te_marrow_bore_beetle",
    "te_capacitor_medusa_drone",
    "te_hyper_bloater_gastgeber",
    "te_lantern_mycelium_slug",
}


def _hex(s: str) -> np.ndarray:
    s = s.lstrip("#")
    return np.array([int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)], dtype=np.float32)


def _lum(rgb: np.ndarray) -> np.ndarray:
    return 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]


def _hash_noise(h: int, w: int, seed: int) -> np.ndarray:
    y, x = np.mgrid[0:h, 0:w].astype(np.uint32)
    n = (x * np.uint32(374761393) + y * np.uint32(668265263) + np.uint32(seed * 1442695041)) & np.uint32(0xFFFFFFFF)
    n = ((n ^ (n >> np.uint32(13))) * np.uint32(1274126177)) & np.uint32(0xFFFFFFFF)
    n = n ^ (n >> np.uint32(16))
    return (n.astype(np.float32) / 4294967295.0) - 0.5


def _cube_face_rects(cube: dict[str, Any]) -> list[tuple[str, int, int, int, int]]:
    uv = cube.get("uv")
    if not isinstance(uv, list) or len(uv) != 2:
        return []
    u, v = int(uv[0]), int(uv[1])
    ix = max(1, int(round(cube["size"][0])))
    iy = max(1, int(round(cube["size"][1])))
    iz = max(1, int(round(cube["size"][2])))
    return [
        ("east", u, v + iz, u + iz, v + iz + iy),
        ("front", u + iz, v + iz, u + iz + ix, v + iz + iy),
        ("west", u + iz + ix, v + iz, u + 2 * iz + ix, v + iz + iy),
        ("back", u + 2 * iz + ix, v + iz, u + 2 * iz + 2 * ix, v + iz + iy),
        ("top", u + iz, v, u + iz + ix, v + iz),
        ("bottom", u + iz + ix, v, u + iz + 2 * ix, v + iz),
    ]


def _clamp_rgb(arr: np.ndarray) -> np.ndarray:
    return np.clip(arr, 0.0, 255.0)


def _apply_face_bevel_ao(
    rgb: np.ndarray,
    alpha: np.ndarray,
    geo: dict[str, Any],
    top_gain: float = 1.14,
    bottom_gain: float = 0.72,
    edge_darken: float = 0.80,
    highlight_edge: float = 1.12,
    bone_filter: set[str] | None = None,
) -> None:
    """Applies crisp pixel-art bevel AO and directional face shading per Bedrock UV face."""
    h, w = alpha.shape
    bones = geo["minecraft:geometry"][0]["bones"]
    for b in bones:
        if bone_filter is not None and b["name"] not in bone_filter:
            continue
        for c in b.get("cubes", []):
            for fname, x0, y0, x1, y1 in _cube_face_rects(c):
                cx0, cy0 = max(0, x0), max(0, y0)
                cx1, cy1 = min(w, x1), min(h, y1)
                if cx1 <= cx0 or cy1 <= cy0:
                    continue
                patch_a = alpha[cy0:cy1, cx0:cx1] > 10
                if not patch_a.any():
                    continue
                patch = rgb[cy0:cy1, cx0:cx1]
                fh, fw = patch.shape[:2]
                mult = np.ones((fh, fw), dtype=np.float32)
                if fname == "top":
                    mult *= top_gain
                elif fname == "bottom":
                    mult *= bottom_gain
                elif fname in ("east", "west"):
                    mult *= 0.94
                # Subtle perimeter crevice AO / upper-edge bevel on faces >= 3px
                if fh >= 3 and fw >= 3:
                    mult[-1, :] *= edge_darken
                    mult[:, 0] *= (0.5 + 0.5 * edge_darken)
                    mult[:, -1] *= (0.5 + 0.5 * edge_darken)
                    if fname in ("front", "back", "east", "west"):
                        mult[0, 1:-1] *= highlight_edge
                    if fh >= 5 and fw >= 5:
                        # Subtle recessed panel line / inner seam
                        mult[fh // 2, 1:-1] *= 0.90 if fname != "top" else 0.94
                elif fh == 2 and fw >= 2:
                    mult[-1, :] *= (0.65 + 0.35 * edge_darken)
                patch[patch_a] = _clamp_rgb(patch[patch_a] * mult[patch_a, None])


def _remap_bone_cubes(
    rgb: np.ndarray,
    alpha: np.ndarray,
    geo: dict[str, Any],
    bones_pred,
    fn,
) -> None:
    h, w = alpha.shape
    for b in geo["minecraft:geometry"][0]["bones"]:
        if not bones_pred(b["name"]):
            continue
        for c in b.get("cubes", []):
            for fname, x0, y0, x1, y1 in _cube_face_rects(c):
                cx0, cy0 = max(0, x0), max(0, y0)
                cx1, cy1 = min(w, x1), min(h, y1)
                if cx1 <= cx0 or cy1 <= cy0:
                    continue
                pm = alpha[cy0:cy1, cx0:cx1] > 10
                if not pm.any():
                    continue
                patch = rgb[cy0:cy1, cx0:cx1]
                rgb[cy0:cy1, cx0:cx1] = fn(patch, pm, b["name"], fname, c, cx0, cy0)


def _colorize_to_ramp(lum01: np.ndarray, dark: np.ndarray, mid: np.ndarray, light: np.ndarray) -> np.ndarray:
    t = np.clip(lum01, 0.0, 1.0)
    out = np.empty((*t.shape, 3), dtype=np.float32)
    lo = t <= 0.5
    f_lo = (t * 2.0)[..., None]
    f_hi = ((t - 0.5) * 2.0)[..., None]
    out = np.where(lo[..., None], dark * (1.0 - f_lo) + mid * f_lo, mid * (1.0 - f_hi) + light * f_hi)
    return out


def _pick_accent_glow_color(base_id: str, rgb: np.ndarray, alpha: np.ndarray, glow_rgb: np.ndarray, glow_a: np.ndarray) -> np.ndarray:
    # Prefer existing bright saturated glow color if present
    gm = (glow_a > 20) & ((glow_rgb[..., 0] + glow_rgb[..., 1] + glow_rgb[..., 2]) > 90)
    if gm.any():
        cand = glow_rgb[gm].mean(axis=0)
        mx = float(cand.max())
        if mx > 1.0:
            col = np.clip(cand * (245.0 / mx), 0.0, 255.0)
            # Ensure rich chromatic saturation (avoid flat pale white glow)
            lum = float(_lum(col))
            col = np.clip(lum + (col - lum) * 1.45, 0.0, 255.0)
            if float(col.max() - col.min()) >= 45.0:
                return col.astype(np.float32)

    # Otherwise infer tasteful accent hue from base palette / species name
    bm = alpha > 20
    if bm.any():
        mean = rgb[bm].mean(axis=0)
        r, g, b = float(mean[0]), float(mean[1]), float(mean[2])
        if b > r + 15 and g > r + 8:
            return _hex("#30E8D8")
        if r > g + 22 and r > b + 20:
            return _hex("#FF6A38")
        if g > r + 12 and g > b + 12:
            return _hex("#6BE088")
    if any(k in base_id for k in ("marrow", "ossuary", "bone", "rib", "skull", "cranium")):
        return _hex("#FF6842")
    if any(k in base_id for k in ("spore", "mycel", "fung", "root", "lichen", "bark", "moss")):
        return _hex("#6BE088")
    if any(k in base_id for k in ("coolant", "cryo", "arc", "coil", "rail", "aether", "vtol", "dreadnought", "capacitor")):
        return _hex("#2EE6FF")
    return _hex("#FFB03A")


def _paint_pixel_dot(glow_rgb: np.ndarray, glow_a: np.ndarray, alpha: np.ndarray, x: int, y: int, col: np.ndarray, val: int = 240) -> None:
    h, w = glow_a.shape
    if 0 <= x < w and 0 <= y < h and alpha[y, x] > 20:
        glow_rgb[y, x] = col
        glow_a[y, x] = val


def _enhance_glow_from_features(
    base_id: str,
    geo: dict[str, Any],
    base_rgb: np.ndarray,
    base_a: np.ndarray,
    glow_rgb: np.ndarray,
    glow_a: np.ndarray,
    target_min_pct: float = 0.0050,
    target_max_pct: float = 0.0150,
    accent_override: np.ndarray | None = None,
    reset_first: bool = False,
) -> None:
    h, w = base_a.shape
    total_px = h * w
    if reset_first:
        glow_rgb[...] = 0.0
        glow_a[...] = 0.0

    accent = accent_override if accent_override is not None else _pick_accent_glow_color(base_id, base_rgb, base_a, glow_rgb, glow_a)

    # Step 1: Boost existing non-zero emissive pixels (crisp, saturated, readable at night)
    existing = (glow_a > 12) & ((glow_rgb[..., 0] + glow_rgb[..., 1] + glow_rgb[..., 2]) > 30) & (base_a > 10)
    if existing.any():
        # Clamp oversized single glow blobs (> 1.8% total area) — keep hottest core
        if existing.sum() > int(total_px * 0.018):
            lum_g = _lum(glow_rgb)
            thr = float(np.percentile(lum_g[existing], 55))
            keep = existing & (lum_g >= thr)
            glow_a[~keep] = 0.0
            glow_rgb[~keep] = 0.0
            existing = keep
        glow_a[existing] = np.clip(np.maximum(glow_a[existing], 225.0), 0.0, 255.0)
        # Boost chroma so night glow pops cleanly instead of dull grey
        pix = glow_rgb[existing]
        pmx = np.maximum(pix.max(axis=1, keepdims=True), 1.0)
        pix = np.clip(pix * (235.0 / pmx), 0.0, 255.0)
        plum = _lum(pix)[:, None]
        glow_rgb[existing] = np.clip(plum + (pix - plum) * 1.35, 0.0, 255.0)

    def cur_frac() -> float:
        return float(((glow_a > 20) & ((glow_rgb[..., 0] + glow_rgb[..., 1] + glow_rgb[..., 2]) > 40)).sum()) / total_px

    # Step 2: Expand existing glow islands crisply by 1px inside valid opaque base UV regions (avoid crossing empty UV!)
    if cur_frac() < target_min_pct and existing.any():
        ys, xs = np.where(existing)
        # Limit expansion to stop right around 0.85% so we don't blow out small textures
        limit = int(total_px * min(0.0095, target_max_pct))
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if ((glow_a > 20)).sum() >= limit:
                break
            for y, x in zip(ys, xs):
                nx, ny = int(x) + dx, int(y) + dy
                if 0 <= nx < w and 0 <= ny < h and base_a[ny, nx] > 20 and glow_a[ny, nx] <= 12:
                    # Only bleed onto neighbor pixels whose brightness is reasonably close or darker (crevice/eye rim)
                    glow_rgb[ny, nx] = np.clip(glow_rgb[y, x] * 0.86 + accent * 0.14, 0.0, 255.0)
                    glow_a[ny, nx] = 195.0
                    if (glow_a > 20).sum() >= limit:
                        break

    # Step 3: Add crisp anatomical accents (eyes on head, core_glow, lure, dorsal shell nodes / vents / gills)
    # Strictly avoid painting flat main body torsos!
    if cur_frac() < target_min_pct:
        bones = geo["minecraft:geometry"][0]["bones"]
        priority_bones = []
        for rank, pred in [
            (0, lambda n: any(k in n for k in ("core_glow", "lure", "eye", "beacon", "crystal", "arc", "lamp", "lantern", "muzzle"))),
            (1, lambda n: n in ("head", "skull", "crown")),
            (2, lambda n: any(k in n for k in ("shell_back", "growth_s", "gill", "vent", "thruster", "barrel", "cannon", "antenna", "crest", "horn"))),
            (3, lambda n: n.startswith("seg_0")),
        ]:
            for b in bones:
                if pred(b["name"]) and b not in priority_bones:
                    priority_bones.append(b)

        limit = int(total_px * min(0.011, target_max_pct))
        for b in priority_bones:
            if cur_frac() >= target_min_pct:
                break
            bn = b["name"]
            cubes = b.get("cubes", [])
            if any(k in bn for k in ("core_glow", "lure", "beacon", "crystal", "lantern", "lamp")):
                for c in cubes[:4]:
                    for fname, x0, y0, x1, y1 in _cube_face_rects(c):
                        if fname == "bottom":
                            continue
                        mx, my = (x0 + x1) // 2, (y0 + y1) // 2
                        _paint_pixel_dot(glow_rgb, glow_a, base_a, mx, my, accent, 245)
                        if x1 - x0 >= 3 and y1 - y0 >= 3:
                            for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                                _paint_pixel_dot(glow_rgb, glow_a, base_a, mx + ox, my + oy, accent * 0.90, 215)
                        if (glow_a > 20).sum() >= limit:
                            break
            elif bn in ("head", "skull"):
                # Place symmetrical glowing eye pair on primary head front face + brow/side vents
                if cubes:
                    c0 = max(cubes, key=lambda c: c["size"][0] * c["size"][1])
                    for fname, x0, y0, x1, y1 in _cube_face_rects(c0):
                        if fname == "front" and (x1 - x0) >= 3 and (y1 - y0) >= 3:
                            ey = y0 + max(1, (y1 - y0) // 3)
                            lx = x0 + max(0, (x1 - x0) // 4)
                            rx = x1 - 1 - max(0, (x1 - x0) // 4)
                            _paint_pixel_dot(glow_rgb, glow_a, base_a, lx, ey, accent, 250)
                            _paint_pixel_dot(glow_rgb, glow_a, base_a, rx, ey, accent, 250)
                            if (x1 - x0) >= 6:
                                _paint_pixel_dot(glow_rgb, glow_a, base_a, lx + 1, ey, accent * 0.85, 215)
                                _paint_pixel_dot(glow_rgb, glow_a, base_a, rx - 1, ey, accent * 0.85, 215)
                            # Deepen eye-socket rim in base texture slightly for crisp day/night contrast
                            for ex in (lx, rx):
                                for sx, sy in ((0, -1), (0, 1)):
                                    px, py = ex + sx, ey + sy
                                    if 0 <= px < w and 0 <= py < h and base_a[py, px] > 20:
                                        base_rgb[py, px] = _clamp_rgb(base_rgb[py, px] * 0.58)
                        elif fname in ("east", "west") and (x1 - x0) >= 3 and (y1 - y0) >= 3:
                            mx, my = x0 + 1, y0 + max(1, (y1 - y0) // 3)
                            _paint_pixel_dot(glow_rgb, glow_a, base_a, mx, my, accent, 230)
            elif bn == "crown":
                for c in cubes[:8]:
                    for fname, x0, y0, x1, y1 in _cube_face_rects(c):
                        if fname in ("front", "east", "west", "top") and (x1 - x0) >= 2 and (y1 - y0) >= 2:
                            mx, my = (x0 + x1) // 2, (y0 + y1) // 2
                            _paint_pixel_dot(glow_rgb, glow_a, base_a, mx, my, accent, 235)
                            if (glow_a > 20).sum() >= limit:
                                break
            elif any(k in bn for k in ("shell_back", "growth_s", "vent", "gill", "thruster", "barrel", "cannon", "antenna", "crest", "horn")):
                for c in cubes[:4]:
                    for fname, x0, y0, x1, y1 in _cube_face_rects(c):
                        if fname in ("front", "top", "east", "west") and (x1 - x0) >= 1 and (y1 - y0) >= 1:
                            mx, my = (x0 + x1) // 2, (y0 + y1) // 2
                            _paint_pixel_dot(glow_rgb, glow_a, base_a, mx, my, accent, 235)
                            if (x1 - x0) >= 4 and (y1 - y0) >= 2:
                                _paint_pixel_dot(glow_rgb, glow_a, base_a, mx - 1, my, accent * 0.85, 200)
                                _paint_pixel_dot(glow_rgb, glow_a, base_a, mx + 1, my, accent * 0.85, 200)
                            if (glow_a > 20).sum() >= limit:
                                break
            elif bn.startswith("seg_0"):
                # Small lateral gill/node dots along worm segments
                if cubes:
                    c0 = cubes[0]
                    for fname, x0, y0, x1, y1 in _cube_face_rects(c0):
                        if fname in ("east", "west") and (x1 - x0) >= 2 and (y1 - y0) >= 3:
                            mx, my = (x0 + x1) // 2, (y0 + y1) // 2
                            _paint_pixel_dot(glow_rgb, glow_a, base_a, mx, my, accent, 225)
                            if (y1 - y0) >= 6:
                                _paint_pixel_dot(glow_rgb, glow_a, base_a, mx, my - 2, accent * 0.85, 205)


def patch_geo(base_id: str, geo: dict[str, Any]) -> tuple[dict[str, Any], int]:
    """Removes verified broken `_ensure_worm_cuffs` cubes from geo dict. Returns (geo, removed_count)."""
    targets = WORM_CUFF_REMOVALS.get(base_id)
    if not targets:
        return geo, 0
    out = copy.deepcopy(geo)
    bones = {b["name"]: b for b in out["minecraft:geometry"][0]["bones"]}
    removed = 0
    for bname, orig, sz, inf in targets:
        bone = bones.get(bname)
        if bone is None:
            raise ValueError(f"{base_id}: expected bone '{bname}' not found for cuff removal")
        cubes = bone.get("cubes", [])
        match_idx = None
        for i, c in enumerate(cubes):
            co = c.get("origin", [0, 0, 0])
            cs = c.get("size", [0, 0, 0])
            ci = float(c.get("inflate", 0.0))
            if (
                all(abs(float(co[k]) - orig[k]) < 0.02 for k in range(3))
                and [int(round(x)) for x in cs] == sz
                and abs(ci - inf) < 0.01
            ):
                match_idx = i
                break
        if match_idx is None:
            raise ValueError(f"{base_id}: expected rogue cuff cube not found on {bname}: orig={orig} sz={sz} inf={inf}")
        cubes.pop(match_idx)
        removed += 1
    return out, removed


def patch_textures(
    base_id: str,
    geo: dict[str, Any],
    base_img: Image.Image,
    glow_img: Image.Image,
) -> tuple[Image.Image, Image.Image, list[str]]:
    """Returns (patched_base_img, patched_glow_img, notes). Exact dimensions preserved."""
    assert base_img.size == glow_img.size, f"{base_id}: size mismatch {base_img.size} vs {glow_img.size}"
    b_rgba = np.array(base_img.convert("RGBA"), dtype=np.float32)
    g_rgba = np.array(glow_img.convert("RGBA"), dtype=np.float32)
    rgb = b_rgba[..., :3].copy()
    alpha = b_rgba[..., 3].copy()
    g_rgb = g_rgba[..., :3].copy()
    g_a = g_rgba[..., 3].copy()
    h, w = alpha.shape
    opaque = alpha > 10
    notes: list[str] = []
    noise = _hash_noise(h, w, sum(ord(ch) for ch in base_id))

    orig_lum = _lum(rgb)
    orig_glow_pct = float(((g_a > 20) & ((g_rgb[..., 0] + g_rgb[..., 1] + g_rgb[..., 2]) > 40)).sum()) / (h * w)

    # --- Species-specific palette / contrast / AO craftsmanship (per @skins-ysm #92) ---
    if base_id == "te_flak_barrage_tortoise":
        dark, mid, light = _hex("#2C333D"), _hex("#4A5462"), _hex("#6C7888")
        brass_d, brass_m, brass_l = _hex("#5B5033"), _hex("#7E714A"), _hex("#B09C62")
        lum01 = np.clip((orig_lum - 46.0) / 112.0 + noise * 0.08, 0.0, 1.0)
        # Preserve warm brass/orange accents on barrels/vents
        is_warm = opaque & ((rgb[..., 0] - rgb[..., 2]) > 18.0) & (rgb[..., 0] > 75.0)
        armor = opaque & ~is_warm
        rgb[armor] = _colorize_to_ramp(lum01[armor], dark, mid, light)
        rgb[is_warm] = _colorize_to_ramp(np.clip(lum01[is_warm] * 1.1, 0.0, 1.0), brass_d, brass_m, brass_l)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.18, bottom_gain=0.72, edge_darken=0.68, highlight_edge=1.22)
        # Warm brass accent on barrel/cannon bones
        def paint_barrel(patch, pm, bn, fn, c, cx0, cy0):
            pl = np.clip((_lum(patch) - 35.0) / 115.0, 0.0, 1.0)
            patch[pm] = _colorize_to_ramp(pl[pm], brass_d, brass_m, brass_l)
            return patch
        _remap_bone_cubes(rgb, alpha, geo, lambda n: any(k in n for k in ("cannon", "barrel", "turret", "gun", "flak", "alt_")), paint_barrel)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0055, target_max_pct=0.011, accent_override=_hex("#FF7A28"))
        # Add crisp cyan forward optical sensor dot on head/front
        for b in geo["minecraft:geometry"][0]["bones"]:
            if b["name"] == "head" and b.get("cubes"):
                for fname, x0, y0, x1, y1 in _cube_face_rects(b["cubes"][0]):
                    if fname == "front" and (x1 - x0) >= 2 and (y1 - y0) >= 2:
                        _paint_pixel_dot(g_rgb, g_a, alpha, (x0 + x1) // 2, y0 + 1, _hex("#2EE6FF"), 250)
        notes.append("gunmetal_brass_ao_glow")

    elif base_id == "remnant_scrap":
        steel_d, steel_m, steel_l = _hex("#333B46"), _hex("#4E5866"), _hex("#788494")
        rust_d, rust_m, rust_l = _hex("#5B3020"), _hex("#7B432C"), _hex("#9D5939")
        lum01 = np.clip((orig_lum - 30.0) / 160.0 + noise * 0.10, 0.0, 1.0)
        # Clustered 2x2 rust blotches (less noisy confetti, cleaner weathered metal plates!)
        y_idx, x_idx = np.mgrid[0:h, 0:w]
        cn = _hash_noise((h + 1) // 2, (w + 1) // 2, 731)[y_idx // 2, x_idx // 2]
        rust_mask = opaque & ((cn > 0.28) | ((rgb[..., 0] - rgb[..., 2]) > 14.0))
        steel_mask = opaque & ~rust_mask
        rgb[steel_mask] = _colorize_to_ramp(lum01[steel_mask] * 0.88, steel_d, steel_m, steel_l)
        rgb[rust_mask] = _colorize_to_ramp(np.clip(lum01[rust_mask] * 0.92, 0.0, 1.0), rust_d, rust_m, rust_l)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.16, bottom_gain=0.66, edge_darken=0.68, highlight_edge=1.30)
        # Reset & paint crisp exposed amber warning lamps + cyan arc-cell cracks on primary visible cubes
        g_rgb[...] = 0.0
        g_a[...] = 0.0
        painted_led = 0
        for b in geo["minecraft:geometry"][0]["bones"]:
            for ci, c in enumerate(b.get("cubes", [])[:6]):
                for fname, x0, y0, x1, y1 in _cube_face_rects(c):
                    if fname in ("front", "east", "west", "top") and (x1 - x0) >= 3 and (y1 - y0) >= 2 and painted_led < 14:
                        mx, my = (x0 + x1) // 2, (y0 + y1) // 2
                        col = _hex("#FFB03A") if (painted_led % 3 != 0) else _hex("#2EE6FF")
                        _paint_pixel_dot(g_rgb, g_a, alpha, mx, my, col, 245)
                        if (x1 - x0) >= 5:
                            _paint_pixel_dot(g_rgb, g_a, alpha, mx + 1, my, col * 0.85, 210)
                        painted_led += 1
        notes.append("debleached_steel_rust_glow")

    elif base_id == "te_walking_cranium":
        bone_d, bone_m, bone_l = _hex("#5D5046"), _hex("#9B8E7C"), _hex("#C8BCA6")
        mech_d, mech_m, mech_l = _hex("#22262D"), _hex("#343942"), _hex("#4D5562")
        mech_rust = _hex("#5E3E2E")
        lum01 = np.clip((orig_lum - 45.0) / 185.0 + noise * 0.09, 0.0, 1.0)
        # Preserve reddish tissue accents while taming bone glare
        is_red = opaque & ((rgb[..., 0] - rgb[..., 2]) > 42.0) & ((rgb[..., 0] - rgb[..., 1]) > 25.0)
        bone_mask = opaque & ~is_red
        rgb[bone_mask] = _colorize_to_ramp(lum01[bone_mask], bone_d, bone_m, bone_l)
        rgb[is_red] = _clamp_rgb(rgb[is_red] * np.array([0.82, 0.65, 0.65], dtype=np.float32))
        def paint_legs(patch, pm, bn, fn, c, cx0, cy0):
            pl = np.clip((_lum(patch) - 45.0) / 150.0, 0.0, 1.0)
            col = _colorize_to_ramp(pl, mech_d, mech_m, mech_l)
            rn = _hash_noise(patch.shape[0], patch.shape[1], cx0 * 31 + cy0 * 17)
            col = np.where((rn > 0.28)[..., None], col * 0.5 + mech_rust * 0.5, col)
            patch[pm] = _clamp_rgb(col[pm])
            return patch
        _remap_bone_cubes(rgb, alpha, geo, lambda n: any(k in n for k in ("leg", "thigh", "calf", "foot", "hip", "claw")), paint_legs)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.10, bottom_gain=0.66, edge_darken=0.68, highlight_edge=1.12)
        # Carve dark eye sockets on head front face + red pupils
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0040, target_max_pct=0.008, accent_override=_hex("#FF3B4E"))
        notes.append("aged_bone_mech_legs_ao")

    elif base_id == "te_marrow_bore_beetle":
        chitin_d, chitin_m, chitin_l = _hex("#3B312A"), _hex("#7E6D58"), _hex("#B2A085")
        lum01 = np.clip((orig_lum - 85.0) / 115.0 + noise * 0.11, 0.0, 1.0)
        is_warm = opaque & ((rgb[..., 0] - rgb[..., 2]) > 34.0)
        rgb[opaque & ~is_warm] = _colorize_to_ramp(lum01[opaque & ~is_warm], chitin_d, chitin_m, chitin_l)
        rgb[is_warm] = _clamp_rgb(rgb[is_warm] * 0.78)
        def darken_legs(patch, pm, bn, fn, c, cx0, cy0):
            patch[pm] = _clamp_rgb(patch[pm] * 0.62)
            return patch
        _remap_bone_cubes(rgb, alpha, geo, lambda n: any(k in n for k in ("leg", "foot", "tibia", "femur")), darken_legs)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.14, bottom_gain=0.62, edge_darken=0.68, highlight_edge=1.15)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0055, target_max_pct=0.010, accent_override=_hex("#FFA638"))
        notes.append("debleached_chitin_ivory_ao")

    elif base_id == "te_ossuary_lamprey":
        flesh_d, flesh_m, flesh_l = _hex("#38161E"), _hex("#5C2530"), _hex("#823845")
        bone_d, bone_m, bone_l = _hex("#6B5D4D"), _hex("#94826D"), _hex("#BBA98E")
        is_bone = opaque & (orig_lum > 140.0) & ((rgb[..., 0] - rgb[..., 2]) < 48.0)
        is_dark_maw = opaque & (orig_lum < 58.0)
        flesh_m_mask = opaque & ~is_bone & ~is_dark_maw
        lum_b = np.clip((orig_lum - 135.0) / 85.0 + noise * 0.08, 0.0, 1.0)
        lum_f = np.clip((orig_lum - 45.0) / 95.0 + noise * 0.08, 0.0, 1.0)
        rgb[is_bone] = _colorize_to_ramp(lum_b[is_bone], bone_d, bone_m, bone_l)
        rgb[flesh_m_mask] = _colorize_to_ramp(lum_f[flesh_m_mask], flesh_d, flesh_m, flesh_l)
        rgb[is_dark_maw] = _hex("#1E1216")
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.10, bottom_gain=0.70, edge_darken=0.72, highlight_edge=1.12)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0060, target_max_pct=0.011, accent_override=_hex("#FF9447"))
        notes.append("crimson_aged_ivory_gill_glow")

    elif base_id == "te_drowned_rib_leviathan":
        bone_d, bone_m, bone_l = _hex("#666B68"), _hex("#949996"), _hex("#B8BCB2")
        flesh_d, flesh_m, flesh_l = _hex("#2F1D26"), _hex("#4A242F"), _hex("#6E2F3B")
        belly = _hex("#263B42")
        is_bone = opaque & (orig_lum > 135.0) & ((rgb[..., 0] - rgb[..., 2]) < 55.0)
        flesh = opaque & ~is_bone
        lum_b = np.clip((orig_lum - 130.0) / 90.0 + noise * 0.08, 0.0, 1.0)
        lum_f = np.clip((orig_lum - 35.0) / 100.0 + noise * 0.08, 0.0, 1.0)
        rgb[is_bone] = _colorize_to_ramp(lum_b[is_bone], bone_d, bone_m, bone_l)
        rgb[flesh] = _colorize_to_ramp(lum_f[flesh], flesh_d, flesh_m, flesh_l)
        def tint_belly(patch, pm, bn, fn, c, cx0, cy0):
            if fn == "bottom" and (bn.startswith("seg_") or bn == "head"):
                patch[pm] = _clamp_rgb(patch[pm] * 0.35 + belly * 0.65)
            return patch
        _remap_bone_cubes(rgb, alpha, geo, lambda n: True, tint_belly)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.10, bottom_gain=0.68, edge_darken=0.72, highlight_edge=1.10)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0065, target_max_pct=0.012, accent_override=_hex("#30E8D8"))
        notes.append("sea_worn_rib_abyss_glow")

    elif base_id == "te_cinder_hagfish":
        bone_d, bone_m, bone_l = _hex("#5E554B"), _hex("#877A6C"), _hex("#A89A88")
        is_bone = opaque & (orig_lum > 140.0) & ((rgb[..., 0] - rgb[..., 2]) < 45.0)
        lum_b = np.clip((orig_lum - 135.0) / 85.0 + noise * 0.08, 0.0, 1.0)
        rgb[is_bone] = _colorize_to_ramp(lum_b[is_bone], bone_d, bone_m, bone_l)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.10, bottom_gain=0.72, edge_darken=0.74, highlight_edge=1.10)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0055, target_max_pct=0.011, accent_override=_hex("#FF6B2A"))
        notes.append("ash_bone_ember_glow")

    elif base_id == "te_capacitor_medusa_drone":
        teal_d, teal_m, teal_l = _hex("#12313B"), _hex("#1E4D5C"), _hex("#347182")
        copper_d, copper_m, copper_l = _hex("#5E3F22"), _hex("#9C6B3C"), _hex("#C48D52")
        lum01 = np.clip((orig_lum - 50.0) / 110.0 + noise * 0.10, 0.0, 1.0)
        is_warm = opaque & ((rgb[..., 0] - rgb[..., 2]) > 8.0)
        rgb[opaque & ~is_warm] = _colorize_to_ramp(lum01[opaque & ~is_warm], teal_d, teal_m, teal_l)
        rgb[is_warm] = _colorize_to_ramp(lum01[is_warm], copper_d, copper_m, copper_l)
        def paint_coils(patch, pm, bn, fn, c, cx0, cy0):
            if any(k in bn for k in ("tentacle", "coil", "alt_", "rim", "fin", "wing")):
                pl = np.clip((_lum(patch) - 25.0) / 120.0, 0.0, 1.0)
                patch[pm] = _colorize_to_ramp(pl[pm], copper_d, copper_m, copper_l)
            return patch
        _remap_bone_cubes(rgb, alpha, geo, lambda n: True, paint_coils)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.22, bottom_gain=0.66, edge_darken=0.62, highlight_edge=1.24)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0060, target_max_pct=0.012, accent_override=_hex("#2EE6FF"))
        notes.append("storm_teal_copper_arc")

    elif base_id == "te_hyper_bloater_gastgeber":
        moss_d, moss_m, moss_l = _hex("#32422C"), _hex("#506646"), _hex("#749068")
        cap_d, cap_m, cap_l = _hex("#432F21"), _hex("#644632"), _hex("#8A6244")
        lum01 = np.clip((orig_lum - 50.0) / 115.0 + noise * 0.10, 0.0, 1.0)
        is_brown = opaque & ((rgb[..., 0] - rgb[..., 1]) > 10.0)
        rgb[opaque & ~is_brown] = _colorize_to_ramp(lum01[opaque & ~is_brown], moss_d, moss_m, moss_l)
        rgb[is_brown] = _colorize_to_ramp(lum01[is_brown], cap_d, cap_m, cap_l)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.20, bottom_gain=0.70, edge_darken=0.66, highlight_edge=1.22)
        # Replace flat giant white square eyes with dark recessed eye sockets + crisp amber pustule/pupil glow!
        g_rgb[...] = 0.0
        g_a[...] = 0.0
        # Sparse organic amber pustules on mossy mid-body (avoid confetti speckle)
        pustule = opaque & ~is_brown & (noise > 0.482)
        rgb[pustule] = _hex("#C48F38")
        # Carve compact dark-rimmed eye pupils at the previous bright eye positions (if any)
        prev_gm = (g_rgba[..., 3] > 20)
        if prev_gm.any():
            ys, xs = np.where(prev_gm)
            visited = set()
            for y, x in zip(ys, xs):
                if (int(y), int(x)) in visited:
                    continue
                stack = [(int(y), int(x))]
                comp = []
                visited.add((int(y), int(x)))
                while stack:
                    cy, cx = stack.pop()
                    comp.append((cy, cx))
                    for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        ny, nx = cy + dy, cx + dx
                        if 0 <= ny < h and 0 <= nx < w and (ny, nx) not in visited and prev_gm[ny, nx]:
                            visited.add((ny, nx))
                            stack.append((ny, nx))
                arr = np.array(comp)
                cy_m, cx_m = int(round(arr[:, 0].mean())), int(round(arr[:, 1].mean()))
                for py, px in comp:
                    rgb[py, px] = _hex("#20261D")
                _paint_pixel_dot(g_rgb, g_a, alpha, cx_m, cy_m, _hex("#E8B040"), 245)
                if len(comp) >= 4:
                    _paint_pixel_dot(g_rgb, g_a, alpha, cx_m + 1, cy_m, _hex("#C48F38"), 210)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0045, target_max_pct=0.009, accent_override=_hex("#E8B040"))
        notes.append("moss_olive_amber_recessed_eyes")

    elif base_id == "te_verwa_root_snare":
        moss_d, moss_m, moss_l = _hex("#344A2D"), _hex("#537347"), _hex("#789D66")
        bark_d, bark_m, bark_l = _hex("#2C221C"), _hex("#45362C"), _hex("#634F41")
        lum01 = np.clip((orig_lum - 48.0) / 118.0 + noise * 0.11, 0.0, 1.0)
        is_bark = opaque & ((rgb[..., 0] - rgb[..., 1]) > 8.0)
        rgb[opaque & ~is_bark] = _colorize_to_ramp(lum01[opaque & ~is_bark], moss_d, moss_m, moss_l)
        rgb[is_bark] = _colorize_to_ramp(lum01[is_bark], bark_d, bark_m, bark_l)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.20, bottom_gain=0.68, edge_darken=0.65, highlight_edge=1.22)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0055, target_max_pct=0.011, accent_override=_hex("#6BE088"))
        # Add crisp emerald bioluminescent veins on front/east/west faces of core_body/shell_dome
        for b in geo["minecraft:geometry"][0]["bones"]:
            if b["name"] in ("core_body", "shell_dome") and b.get("cubes"):
                for fname, x0, y0, x1, y1 in _cube_face_rects(b["cubes"][0]):
                    if fname in ("front", "east", "west") and (x1 - x0) >= 4 and (y1 - y0) >= 3:
                        mx, my = (x0 + x1) // 2, (y0 + y1) // 2
                        _paint_pixel_dot(g_rgb, g_a, alpha, mx, my, _hex("#6BE088"), 235)
                        _paint_pixel_dot(g_rgb, g_a, alpha, mx, my + 1, _hex("#48BE6A"), 200)
        notes.append("bark_moss_emerald_veins")

    elif base_id == "te_lantern_mycelium_slug":
        # Fix bleached pale belly (`lum=0.52, wht=2.4%`) and replace giant white eyestalk cube glow with crisp mint lantern cores on BOTH eyestalks!
        is_bright = opaque & (orig_lum > 180.0)
        rgb[is_bright] = _clamp_rgb(rgb[is_bright] * 0.72)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.10, bottom_gain=0.72, edge_darken=0.74, highlight_edge=1.12)
        g_rgb[...] = 0.0
        g_a[...] = 0.0
        prev_gm = g_rgba[..., 3] > 20
        if prev_gm.any():
            ys, xs = np.where(prev_gm)
            visited = set()
            for y, x in zip(ys, xs):
                if (int(y), int(x)) in visited:
                    continue
                stack = [(int(y), int(x))]
                comp = []
                visited.add((int(y), int(x)))
                while stack:
                    cy, cx = stack.pop()
                    comp.append((cy, cx))
                    for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        ny, nx = cy + dy, cx + dx
                        if 0 <= ny < h and 0 <= nx < w and (ny, nx) not in visited and prev_gm[ny, nx]:
                            visited.add((ny, nx))
                            stack.append((ny, nx))
                arr = np.array(comp)
                cy_m, cx_m = int(round(arr[:, 0].mean())), int(round(arr[:, 1].mean()))
                _paint_pixel_dot(g_rgb, g_a, alpha, cx_m, cy_m, _hex("#55F0C0"), 245)
                for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    _paint_pixel_dot(g_rgb, g_a, alpha, cx_m + ox, cy_m + oy, _hex("#34C49B"), 200)
        # Ensure symmetrical mint eye-tips on head/eyestalk cubes
        for b in geo["minecraft:geometry"][0]["bones"]:
            if any(k in b["name"] for k in ("stalk", "antenna", "eye", "feeler")) and b.get("cubes"):
                for fname, x0, y0, x1, y1 in _cube_face_rects(b["cubes"][-1]):
                    if fname in ("front", "top", "east", "west"):
                        _paint_pixel_dot(g_rgb, g_a, alpha, (x0 + x1) // 2, (y0 + y1) // 2, _hex("#55F0C0"), 245)
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0045, target_max_pct=0.009, accent_override=_hex("#55F0C0"))
        notes.append("tamed_slug_lantern_glow")

    elif base_id in ("te_deadwood_mimic_boa", "te_hollow_reed_snail", "te_bark_grazer_snail", "te_nerve_hairworm", "te_rift_fluke_leech"):
        # Tone down bleached ivory/white highlights slightly and boost crevice AO
        hi = opaque & (orig_lum > 165.0)
        rgb[hi] = _clamp_rgb(rgb[hi] * np.array([0.80, 0.76, 0.71], dtype=np.float32))
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.12, bottom_gain=0.72, edge_darken=0.74, highlight_edge=1.12)
        snail_tint = _hex("#58D8A4") if "snail" in base_id else (_hex("#E064FF") if base_id == "te_nerve_hairworm" else (_hex("#FF5468") if base_id == "te_rift_fluke_leech" else None))
        if base_id in ("te_hollow_reed_snail", "te_bark_grazer_snail"):
            # Shrink bloated white eyestalk glow squares into crisp emerald-cyan lantern dots
            prev_gm = g_rgba[..., 3] > 20
            if prev_gm.any():
                g_rgb[prev_gm] = np.clip(g_rgb[prev_gm] * 0.45 + _hex("#58D8A4") * 0.55, 0.0, 225.0)
                g_a[prev_gm] = 225.0
        if orig_glow_pct < 0.0045 or base_id in PRIORITY_GLOW_SPECIES or base_id in ("te_nerve_hairworm", "te_rift_fluke_leech"):
            _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0045, target_max_pct=0.010, accent_override=snail_tint)
        if base_id in ("te_nerve_hairworm", "te_rift_fluke_leech"):
            for b in geo["minecraft:geometry"][0]["bones"]:
                if b["name"] == "head" and b.get("cubes"):
                    for fname, x0, y0, x1, y1 in _cube_face_rects(b["cubes"][0]):
                        if fname == "front" and (x1 - x0) >= 3 and (y1 - y0) >= 2:
                            _paint_pixel_dot(g_rgb, g_a, alpha, x0 + 1, y0 + 1, snail_tint, 240)
                            _paint_pixel_dot(g_rgb, g_a, alpha, x1 - 2, y0 + 1, snail_tint, 240)
        notes.append("tamed_ivory_ao_glow")

    elif base_id in FLAT_CONTRAST_SPECIES:
        # Preserve original palette hue; gently deepen mid/shadow separation & apply crisp UV bevel AO
        mu = orig_lum[opaque].mean()
        rgb[opaque] = _clamp_rgb(mu + (rgb[opaque] - mu) * 1.28)
        rgb[opaque] = _clamp_rgb(rgb[opaque] * 0.90)
        _apply_face_bevel_ao(rgb, alpha, geo, top_gain=1.18, bottom_gain=0.68, edge_darken=0.68, highlight_edge=1.20)
        if base_id == "te_calamity_gazen_angler":
            _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0060, target_max_pct=0.013, accent_override=_hex("#38F0E4"))
        elif base_id == "te_coolant_siphon_snail":
            prev_gm = g_rgba[..., 3] > 20
            if prev_gm.any():
                g_rgb[prev_gm] = np.clip(g_rgb[prev_gm] * 0.45 + _hex("#4CE4F8") * 0.55, 0.0, 225.0)
                g_a[prev_gm] = 225.0
            _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0045, target_max_pct=0.010, accent_override=_hex("#4CE4F8"))
        elif orig_glow_pct < 0.0045 or base_id in PRIORITY_GLOW_SPECIES:
            _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0050, target_max_pct=0.011)
        notes.append("bevel_contrast_boost")

    elif base_id in PRIORITY_GLOW_SPECIES or orig_glow_pct < 0.0020:
        _enhance_glow_from_features(base_id, geo, rgb, alpha, g_rgb, g_a, target_min_pct=0.0050, target_max_pct=0.012)
        if base_id == "te_heart_of_basalt_colossus":
            for b in geo["minecraft:geometry"][0]["bones"]:
                if b["name"] in ("chest", "core_glow", "spine_02") and b.get("cubes"):
                    for fname, x0, y0, x1, y1 in _cube_face_rects(b["cubes"][0]):
                        if fname == "front" and (x1 - x0) >= 4 and (y1 - y0) >= 4:
                            mx, my = (x0 + x1) // 2, (y0 + y1) // 2
                            for ox, oy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                                _paint_pixel_dot(g_rgb, g_a, alpha, mx + ox, my + oy, _hex("#FF6422"), 245 if (ox == 0 and oy == 0) else 210)
        notes.append("glow_readability_boost")

    # Never emit glow on transparent pixels
    g_a[alpha <= 10] = 0.0
    g_rgb[alpha <= 10] = 0.0

    # Zero-alpha cleanup
    out_b = np.dstack([_clamp_rgb(rgb), alpha]).astype(np.uint8)
    out_g = np.dstack([_clamp_rgb(g_rgb), np.clip(g_a, 0.0, 255.0)]).astype(np.uint8)
    return Image.fromarray(out_b, "RGBA"), Image.fromarray(out_g, "RGBA"), notes


ZH_CN_BLOCK_TRANSLATIONS: dict[str, str] = {
    "block.titanecology.apex_suture_slab": "顶点缝合石板",
    "block.titanecology.armoured_grid_slab": "装甲格栅板",
    "block.titanecology.assembly_power_grid": "装配供电网格",
    "block.titanecology.basalt_heat_well_baffle": "玄武岩热井挡板",
    "block.titanecology.basalt_rib_arch": "玄武岩肋拱",
    "block.titanecology.basalt_vein_stone": "玄武岩筋脉石",
    "block.titanecology.basalt_vent_louvre": "玄武岩排气百叶",
    "block.titanecology.beckon_relay_block": "召引中继方块",
    "block.titanecology.bile_ooze_layer": "胆汁渗层",
    "block.titanecology.brood_egg_sac_block": "孵化卵囊方块",
    "block.titanecology.calcified_turf": "钙化草皮",
    "block.titanecology.capillary_ashstone": "毛细灰岩",
    "block.titanecology.cardiac_armour_basalt": "心甲玄武岩",
    "block.titanecology.cleansed_bone_grit": "净化骨砂",
    "block.titanecology.cooling_vent_grate": "冷却散热栅",
    "block.titanecology.cyst_chamber_stone": "囊腔岩",
    "block.titanecology.digestive_maw_block": "消化巨口方块",
    "block.titanecology.dormant_core_marker": "休眠核心标记",
    "block.titanecology.energy_conduit_rail": "导能轨道",
    "block.titanecology.fen_spore_slipway": "菌沼孢子滑道",
    "block.titanecology.ferrous_cargo_chute": "铁质货料滑槽",
    "block.titanecology.ferrous_gantry_saddle": "铁质龙门鞍座",
    "block.titanecology.ferrous_rail_bumper": "铁质轨端缓冲器",
    "block.titanecology.field_pylon_block": "力场塔柱方块",
    "block.titanecology.giant_hypha_stem": "巨型菌丝茎",
    "block.titanecology.glow_gill_eave": "发光菌褶檐",
    "block.titanecology.hanging_spore_curtain": "垂挂孢子帘",
    "block.titanecology.heartroot_bastion": "心根堡垒",
    "block.titanecology.host_membrane_loam": "宿主膜壤",
    "block.titanecology.humus_peat_block": "腐殖泥炭块",
    "block.titanecology.hyphal_eave_bracket": "菌丝檐托",
    "block.titanecology.industrial_beacon_panel": "工业信标面板",
    "block.titanecology.industrial_plate_floor": "工业钢板地面",
    "block.titanecology.isolation_beacon": "生态隔离信标",
    "block.titanecology.living_mycelium_mat": "活体菌丝毯",
    "block.titanecology.marrow_brood_slit": "髓巢裂隙",
    "block.titanecology.marrow_crust_soil": "骨髓壳土",
    "block.titanecology.marrow_drip_cluster": "骨髓滴簇",
    "block.titanecology.marrow_membrane": "骨髓膜",
    "block.titanecology.marrow_rib_socket": "骨髓肋槽",
    "block.titanecology.marrow_sift_crust": "骨髓筛壳",
    "block.titanecology.mimic_bark_loam": "拟态树皮壤",
    "block.titanecology.mycelial_heart_block": "菌丝核心方块",
    "block.titanecology.mycelial_mat_net": "菌丝网毯",
    "block.titanecology.neural_vein_carpet": "神经脉毯",
    "block.titanecology.ossuary_rib_railing": "骨骸肋栏",
    "block.titanecology.ossuary_wall": "骨骸壁",
    "block.titanecology.polypore_step_ledge": "多孔菌阶台",
    "block.titanecology.pulsing_flesh_wall": "搏动血肉墙",
    "block.titanecology.rib_cage_pillar": "肋笼柱",
    "block.titanecology.riveted_hull_block": "铆接船体块",
    "block.titanecology.rootbound_peat": "根结泥炭",
    "block.titanecology.salvage_gravel_pad": "回收碎石垫层",
    "block.titanecology.scorched_sinew_crust": "焦灼筋膜壳",
    "block.titanecology.scrap_compactor_block": "废料压实机",
    "block.titanecology.sinew_brood_arch": "筋络育拱",
    "block.titanecology.sinew_carpet": "筋络毯",
    "block.titanecology.sinew_conduit_elbow": "筋络导管弯头",
    "block.titanecology.sorted_ferrous_gravel": "分选铁质碎石",
    "block.titanecology.spore_drift_mud": "孢子淤泥",
    "block.titanecology.spore_vent_block": "孢子喷口方块",
    "block.titanecology.tallow_filter_slag": "脂滤炉渣",
    "block.titanecology.tendon_trap_basalt": "腱索陷阱玄武岩",
    "block.titanecology.thermal_gland_block": "热能腺体方块",
    "block.titanecology.tideguide_rib_tile": "导潮肋砖",
    "block.titanecology.tiered_polypore_shelf": "叠层多孔菌架",
    "block.titanecology.weld_seam_plate": "焊缝钢板",
    "block.titanecology.white_rot_humus": "白腐腐殖土",
}


ZH_CN_TYPO_FIXES: dict[str, str] = {
    "entity.titanecology.te_whiterot_pillbug_swarm": "白腐木食鼠妇",
    "entity.titanecology.te_suture_saw_earwig": "骨缝锯尾蠼螋",
}

EN_US_FIXES: dict[str, str] = {
    "entity.titanecology.astral_moth": "Astral Moth",
    "entity.titanecology.clockwork_rex": "Clockwork Harvester",
    "entity.titanecology.crystal_mantis": "Crystal Mantis",
    "entity.titanecology.dune_scorpion": "Dune Splitback Scorpion",
    "entity.titanecology.frost_bastion": "Frost Bastion",
    "entity.titanecology.grove_titan": "Grove Titan",
    "entity.titanecology.ironback": "Ringcore Floater",
    "entity.titanecology.lava_rex": "Lava Rex",
    "entity.titanecology.myco_frog": "Myco Crown Frog",
    "entity.titanecology.ossuary_dragon": "Ossuary Riftmaw",
    "entity.titanecology.storm_drake": "Storm Drake",
    "entity.titanecology.tidal_sail": "Abyssal Finback",
    "item.titanecology.astral_moth_spawn_egg": "Astral Moth Spawn Egg",
    "item.titanecology.clockwork_rex_spawn_egg": "Clockwork Harvester Spawn Egg",
    "item.titanecology.crystal_mantis_spawn_egg": "Crystal Mantis Spawn Egg",
    "item.titanecology.dune_scorpion_spawn_egg": "Dune Splitback Scorpion Spawn Egg",
    "item.titanecology.frost_bastion_spawn_egg": "Frost Bastion Spawn Egg",
    "item.titanecology.grove_titan_spawn_egg": "Grove Titan Spawn Egg",
    "item.titanecology.lava_rex_spawn_egg": "Lava Rex Spawn Egg",
    "item.titanecology.myco_frog_spawn_egg": "Myco Crown Frog Spawn Egg",
    "item.titanecology.ossuary_dragon_spawn_egg": "Ossuary Riftmaw Spawn Egg",
    "item.titanecology.storm_drake_spawn_egg": "Storm Drake Spawn Egg",
    "item.titanecology.tidal_sail_spawn_egg": "Abyssal Finback Spawn Egg",
}


def patch_lang(lang_file: str, data: dict[str, str]) -> tuple[dict[str, str], int]:
    """Translates all 68 English block names in zh_cn.json and cleans known zh_cn/en_us typos."""
    out = dict(data)
    replaced = 0
    fixes = (
        {**ZH_CN_BLOCK_TRANSLATIONS, **ZH_CN_TYPO_FIXES}
        if lang_file == "zh_cn.json"
        else EN_US_FIXES
        if lang_file == "en_us.json"
        else {}
    )
    for key, val in fixes.items():
        if key in out and out[key] != val:
            out[key] = val
            replaced += 1
    return out, replaced


def apply_patch(
    base_id: str,
    geo: dict[str, Any],
    base_img: Image.Image,
    glow_img: Image.Image,
) -> tuple[dict[str, Any], Image.Image, Image.Image, dict[str, Any]]:
    new_geo, cubes_removed = patch_geo(base_id, geo)
    new_base, new_glow, notes = patch_textures(base_id, new_geo, base_img, glow_img)
    return new_geo, new_base, new_glow, {"cubes_removed": cubes_removed, "notes": notes}

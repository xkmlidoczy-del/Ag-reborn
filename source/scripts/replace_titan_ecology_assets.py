#!/usr/bin/env python3
"""Idempotent replacement of Titan Ecology V6/V7 model, animation, texture & lang assets
from /Volumes/Lenovo/titan-ecology-v5 into ACA's embedded titan-ecology-expansion-0.1.0.jar.

Preserves all .class, data/, META-INF/, sounds/, block/item/particle assets unchanged.
Hard-validates GeckoLib 4.7 compatibility before writing.

Usage:
  /Volumes/Lenovo/配音/gpt-sovits/.venv/bin/python source/scripts/replace_titan_ecology_assets.py
  /Volumes/Lenovo/配音/gpt-sovits/.venv/bin/python source/scripts/replace_titan_ecology_assets.py --dry-run
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import math
import os
import sys
import zipfile
from pathlib import Path
from typing import Any

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import patch_titan_ecology_v7 as pv7

REPO_SOURCE = Path(__file__).resolve().parents[1]
DEFAULT_V5_ASSETS = Path("/Volumes/Lenovo/titan-ecology-v5/src/main/resources/assets/titanecology")
DEFAULT_JAR = REPO_SOURCE / "integration/titan-ecology/titan-ecology-expansion-0.1.0.jar"
DEFAULT_EXTRA_LANG_DIR = REPO_SOURCE / "integration/titan-ecology/lang"

# 4 species in the legacy JAR have separate _s2 / _s3 geo+texture files referenced by SpeciesGeoModel.
# V5 embeds growth_s1..s3 bones inside the unified V6/V7 model, so map base V6/V7 geo & textures to _s2/_s3
# to guarantee 100% bone/animation/glowmask compatibility across all evolution stages.
STAGE_SUFFIXES = ("_s2", "_s3")


def _check_no_nan_inf(obj: Any, path: str) -> None:
    if isinstance(obj, float):
        if math.isnan(obj) or math.isinf(obj):
            raise ValueError(f"NaN/Inf float in {path}")
    elif isinstance(obj, dict):
        for k, v in obj.items():
            _check_no_nan_inf(v, f"{path}.{k}")
    elif isinstance(obj, list):
        for i, v in enumerate(obj):
            _check_no_nan_inf(v, f"{path}[{i}]")


def validate_geo(data: dict[str, Any], name: str) -> set[str]:
    _check_no_nan_inf(data, name)
    geoms = data.get("minecraft:geometry")
    if not isinstance(geoms, list) or not geoms:
        raise ValueError(f"{name}: missing minecraft:geometry array")
    bones = geoms[0].get("bones")
    if not isinstance(bones, list) or not bones:
        raise ValueError(f"{name}: missing bones array")

    bone_parents: dict[str, str | None] = {}
    for b in bones:
        bname = b.get("name")
        if not isinstance(bname, str) or not bname:
            raise ValueError(f"{name}: bone with empty/missing name")
        if bname in bone_parents:
            raise ValueError(f"{name}: duplicate bone '{bname}'")
        if "parent" in b:
            par = b["parent"]
            if not isinstance(par, str) or par == "":
                raise ValueError(f"{name}: bone '{bname}' has empty/null parent (GeckoLib 4.7 crash risk)")
            bone_parents[bname] = par
        else:
            bone_parents[bname] = None

    for bname, par in bone_parents.items():
        if par is not None and par not in bone_parents:
            raise ValueError(f"{name}: bone '{bname}' references missing parent '{par}'")
        seen: set[str] = set()
        cur: str | None = bname
        while cur is not None:
            if cur in seen:
                raise ValueError(f"{name}: cyclic bone hierarchy involving '{bname}'")
            seen.add(cur)
            cur = bone_parents.get(cur)

    return set(bone_parents.keys())


def validate_anim(new_data: dict[str, Any], old_data: dict[str, Any], name: str) -> None:
    _check_no_nan_inf(new_data, name)
    new_anims = new_data.get("animations")
    old_anims = old_data.get("animations")
    if not isinstance(new_anims, dict) or not new_anims:
        raise ValueError(f"{name}: missing animations dict")
    if isinstance(old_anims, dict):
        missing = sorted(set(old_anims.keys()) - set(new_anims.keys()))
        if missing:
            raise ValueError(f"{name}: missing legacy animation clips: {missing}")


def compact_json_bytes(obj: Any) -> bytes:
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def optimize_png_bytes(im: Image.Image) -> tuple[bytes, tuple[int, int]]:
    buf = io.BytesIO()
    im.save(buf, format="PNG", optimize=True)
    return buf.getvalue(), im.size


def resolve_base_id(stem: str) -> str:
    for suf in STAGE_SUFFIXES:
        if stem.endswith(suf):
            return stem[: -len(suf)]
    return stem


def main() -> int:
    ap = argparse.ArgumentParser(description="Replace Titan Ecology assets in ACA embedded JAR with V6/V7 assets.")
    ap.add_argument("--v5-dir", type=Path, default=DEFAULT_V5_ASSETS)
    ap.add_argument("--jar", type=Path, default=DEFAULT_JAR)
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    v5_dir: Path = args.v5_dir
    jar_path: Path = args.jar

    if not v5_dir.is_dir():
        print(f"[FAIL] Missing V5 assets dir: {v5_dir}", file=sys.stderr)
        return 1
    if not jar_path.is_file():
        print(f"[FAIL] Missing target JAR: {jar_path}", file=sys.stderr)
        return 1

    orig_size = jar_path.stat().st_size
    orig_sha = hashlib.sha256(jar_path.read_bytes()).hexdigest()

    # Cache validated + surgically patched V5 assets by base_id
    geo_obj_cache: dict[str, dict[str, Any]] = {}
    geo_cache: dict[str, bytes] = {}
    anim_cache: dict[str, bytes] = {}
    tex_cache: dict[str, tuple[bytes, tuple[int, int]]] = {}
    glow_cache: dict[str, tuple[bytes, tuple[int, int]]] = {}
    patch_stats = {"patched_species": 0, "cubes_removed": 0, "notes_count": 0, "lang_translated": 0}

    def get_patched_bundle(base_id: str) -> tuple[dict[str, Any], bytes, tuple[bytes, tuple[int, int]], tuple[bytes, tuple[int, int]]]:
        if base_id not in geo_cache:
            g_src = v5_dir / "geo" / f"{base_id}.geo.json"
            t_src = v5_dir / "textures/entity" / f"{base_id}.png"
            gl_src = v5_dir / "textures/entity" / f"{base_id}_glow.png"
            if not g_src.is_file():
                raise FileNotFoundError(f"Missing V5 geo: {g_src}")
            if not t_src.is_file() or not gl_src.is_file():
                raise FileNotFoundError(f"Missing V5 texture/glow pair for {base_id}: {t_src}, {gl_src}")
            raw_geo = json.loads(g_src.read_text(encoding="utf-8"))
            with Image.open(t_src) as bi_raw, Image.open(gl_src) as gi_raw:
                bi = bi_raw.convert("RGBA")
                gi = gi_raw.convert("RGBA")
            if bi.size != gi.size:
                raise ValueError(f"Dimension mismatch for {base_id}: base={bi.size} != glow={gi.size}")
            p_geo, p_base, p_glow, pinfo = pv7.apply_patch(base_id, raw_geo, bi, gi)
            validate_geo(p_geo, g_src.name)
            if pinfo["cubes_removed"] or pinfo["notes"]:
                patch_stats["patched_species"] += 1
                patch_stats["cubes_removed"] += pinfo["cubes_removed"]
                patch_stats["notes_count"] += len(pinfo["notes"])
            geo_obj_cache[base_id] = p_geo
            geo_cache[base_id] = compact_json_bytes(p_geo)
            tex_cache[base_id] = optimize_png_bytes(p_base)
            glow_cache[base_id] = optimize_png_bytes(p_glow)
        return geo_obj_cache[base_id], geo_cache[base_id], tex_cache[base_id], glow_cache[base_id]

    stats = {
        "geo_base": 0,
        "geo_stage": 0,
        "anim": 0,
        "tex_base": 0,
        "tex_stage": 0,
        "glow_base": 0,
        "glow_stage": 0,
        "lang": 0,
        "preserved": 0,
    }
    preserved_hashes: dict[str, str] = {}
    new_entries: list[tuple[zipfile.ZipInfo, bytes]] = []
    seen_langs: set[str] = set()
    extra_langs: dict[str, Path] = {}
    if DEFAULT_EXTRA_LANG_DIR.is_dir():
        for lp in sorted(DEFAULT_EXTRA_LANG_DIR.glob("*.json")):
            extra_langs[lp.name] = lp

    with zipfile.ZipFile(jar_path, "r") as zin:
        for info in zin.infolist():
            fn = info.filename
            if info.is_dir():
                new_entries.append((info, b""))
                continue

            raw_old = zin.read(fn)

            # 1. Geo models
            if fn.startswith("assets/titanecology/geo/") and fn.endswith(".geo.json"):
                stem = Path(fn).name[: -len(".geo.json")]
                base_id = resolve_base_id(stem)
                _, g_bytes, _, _ = get_patched_bundle(base_id)
                new_entries.append((info, g_bytes))
                if stem == base_id:
                    stats["geo_base"] += 1
                else:
                    stats["geo_stage"] += 1
                continue

            # 2. Animations
            if fn.startswith("assets/titanecology/animations/") and fn.endswith(".animation.json"):
                stem = Path(fn).name[: -len(".animation.json")]
                src = v5_dir / "animations" / f"{stem}.animation.json"
                if not src.is_file():
                    raise FileNotFoundError(f"Missing V5 animation: {src}")
                if stem not in anim_cache:
                    new_parsed = json.loads(src.read_text(encoding="utf-8"))
                    old_parsed = json.loads(raw_old.decode("utf-8"))
                    validate_anim(new_parsed, old_parsed, src.name)
                    anim_cache[stem] = compact_json_bytes(new_parsed)
                new_entries.append((info, anim_cache[stem]))
                stats["anim"] += 1
                continue

            # 3. Entity textures + glowmask
            if fn.startswith("assets/titanecology/textures/entity/") and fn.endswith(".png"):
                fname = Path(fn).name
                is_glow = fname.endswith("_glowmask.png")
                stem = fname[: -len("_glowmask.png")] if is_glow else fname[: -len(".png")]
                base_id = resolve_base_id(stem)
                _, _, t_pair, gl_pair = get_patched_bundle(base_id)
                if is_glow:
                    new_entries.append((info, gl_pair[0]))
                    stats["glow_base" if stem == base_id else "glow_stage"] += 1
                else:
                    new_entries.append((info, t_pair[0]))
                    stats["tex_base" if stem == base_id else "tex_stage"] += 1
                continue

            # 4. Lang JSON (merge old + new + extra repo-tracked locales)
            if fn.startswith("assets/titanecology/lang/") and fn.endswith(".json"):
                lf = Path(fn).name
                seen_langs.add(lf)
                if lf in extra_langs:
                    extra_l = json.loads(extra_langs[lf].read_text(encoding="utf-8"))
                    merged_sorted = {k: extra_l[k] for k in sorted(extra_l.keys())}
                    new_entries.append((info, compact_json_bytes(merged_sorted)))
                    stats["lang"] += 1
                    continue
                src = v5_dir / "lang" / lf
                if src.is_file():
                    old_l = json.loads(raw_old.decode("utf-8"))
                    new_l = json.loads(src.read_text(encoding="utf-8"))
                    merged = {**old_l, **new_l}
                    merged, lang_repl = pv7.patch_lang(lf, merged)
                    patch_stats["lang_translated"] += lang_repl
                    merged_sorted = {k: merged[k] for k in sorted(merged.keys())}
                    new_entries.append((info, compact_json_bytes(merged_sorted)))
                    stats["lang"] += 1
                    continue

            # 5. Everything else (.class, data/, META-INF/, sounds/, block/item/particle assets) preserved byte-for-byte
            preserved_hashes[fn] = hashlib.sha256(raw_old).hexdigest()
            new_entries.append((info, raw_old))
            stats["preserved"] += 1

    # Inject any new repo-tracked locale JSON files (e.g. zh_tw.json, ja_jp.json, fr_fr.json)
    for lf, lp in sorted(extra_langs.items()):
        if lf in seen_langs:
            continue
        extra_l = json.loads(lp.read_text(encoding="utf-8"))
        merged_sorted = {k: extra_l[k] for k in sorted(extra_l.keys())}
        zi = zipfile.ZipInfo(f"assets/titanecology/lang/{lf}", date_time=(2027, 1, 2, 0, 0, 0))
        zi.external_attr = 0o644 << 16
        new_entries.append((zi, compact_json_bytes(merged_sorted)))
        stats["lang"] += 1

    print("=== VALIDATION PASSED ===")
    print(f"Replaced geo      : {stats['geo_base']} base + {stats['geo_stage']} stage (_s2/_s3) = {stats['geo_base'] + stats['geo_stage']}")
    print(f"Replaced anim     : {stats['anim']}")
    print(f"Replaced base tex : {stats['tex_base']} base + {stats['tex_stage']} stage = {stats['tex_base'] + stats['tex_stage']}")
    print(f"Replaced glowmask : {stats['glow_base']} base + {stats['glow_stage']} stage = {stats['glow_base'] + stats['glow_stage']}")
    print(f"Merged lang       : {stats['lang']}")
    print(f"Surgical V7 patch : {patch_stats['patched_species']} species patched, {patch_stats['cubes_removed']} rogue wc_cuff cubes removed, {patch_stats['notes_count']} tex/glow upgrades, {patch_stats['lang_translated']} zh_cn block names localized")
    print(f"Preserved intact  : {stats['preserved']} entries (.class, data/, META-INF/, sounds/, etc.)")

    if args.dry_run:
        print("[DRY-RUN] No JAR modified.")
        return 0

    tmp_jar = jar_path.with_suffix(".jar.tmp")
    with zipfile.ZipFile(tmp_jar, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zout:
        for info, data in new_entries:
            ni = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            ni.external_attr = info.external_attr
            if info.is_dir():
                zout.writestr(ni, b"")
            else:
                zout.writestr(ni, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)

    os.replace(tmp_jar, jar_path)

    # Post-write integrity verification
    new_bytes = jar_path.read_bytes()
    new_sha = hashlib.sha256(new_bytes).hexdigest()
    with zipfile.ZipFile(jar_path, "r") as zchk:
        dims: dict[str, tuple[int, int]] = {}
        for fn, expected_hash in preserved_hashes.items():
            actual_hash = hashlib.sha256(zchk.read(fn)).hexdigest()
            if actual_hash != expected_hash:
                raise RuntimeError(f"Preserved entry mutated: {fn}")
        for fn in zchk.namelist():
            if fn.startswith("assets/titanecology/textures/entity/") and fn.endswith(".png"):
                with Image.open(io.BytesIO(zchk.read(fn))) as im:
                    dims[fn] = im.size
        for fn, gs in dims.items():
            if fn.endswith("_glowmask.png"):
                base = fn[: -len("_glowmask.png")] + ".png"
                if base not in dims or dims[base] != gs:
                    raise RuntimeError(f"Post-write glowmask dim mismatch: {fn} {gs} vs {base} {dims.get(base)}")

    print("\n=== REPACK COMPLETE & VERIFIED ===")
    print(f"Old JAR : {orig_size:,} bytes ({orig_size/1048576:.2f} MiB) SHA256={orig_sha}")
    print(f"New JAR : {len(new_bytes):,} bytes ({len(new_bytes)/1048576:.2f} MiB) SHA256={new_sha}")
    print(f"NEW_TITAN_SHA256={new_sha}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

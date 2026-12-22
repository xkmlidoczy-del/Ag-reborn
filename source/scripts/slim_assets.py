#!/usr/bin/env python3
"""Permanent, quality-first source asset slimming & budget guard for ACA.

Usage:
  python scripts/slim_assets.py --apply   # Optimize src/*/resources/assets in-place
  python scripts/slim_assets.py --check   # Verify no bloat/regressions (exit 1 if violated)
"""
from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import io
import json
import math
import os
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path
from typing import Any

import numpy as np
from PIL import Image

REPO_SOURCE = Path(__file__).resolve().parents[1]
IMGOPT_BIN = Path("/Volumes/Lenovo/shared/tools/mamba/envs/imgopt/bin")
PNGQUANT_BIN = (
    str(IMGOPT_BIN / "pngquant")
    if (IMGOPT_BIN / "pngquant").is_file()
    else shutil.which("pngquant")
)
OXIPNG_BIN = (
    str(IMGOPT_BIN / "oxipng")
    if (IMGOPT_BIN / "oxipng").is_file()
    else shutil.which("oxipng")
)
TITAN_ECOLOGY_JAR = REPO_SOURCE / "integration/titan-ecology/titan-ecology-expansion-0.1.0.jar"
DROP_TITAN_ENTRIES = {
    "META-INF/jarjar/",
    "META-INF/jarjar/metadata.json",
    "META-INF/jarjar/geckolib-neoforge-1.21.1-4.7.jar",
}
SUBMODULES = ("main", "hum", "fauna", "omnitrix", "mech", "domain67", "infinity", "ultra", "kaiju")
OGG_MODULES = ("main", "hum", "fauna", "omnitrix", "mech", "domain67", "infinity")

DEAD_TEXTURES = (
    "src/main/resources/assets/academy/textures/models/armor/black_gold_normal.png",
    "src/main/resources/assets/academy/textures/models/armor/black_gold_roughness.png",
    "src/main/resources/assets/academy/textures/models/armor/black_gold_metallic.png",
    "src/main/resources/assets/academy/textures/models/armor/special_police_normal.png",
    "src/main/resources/assets/academy/textures/models/armor/special_police_roughness.png",
    "src/main/resources/assets/academy/textures/models/armor/special_police_metallic.png",
    "src/main/resources/assets/academy/textures/combat/energy_states.png",
)

PROTECTED_DIR_PARTS = {"guis", "media", "branding", "font", "colormap"}
PROTECTED_NAME_RE = re.compile(
    r"(_normal|_roughness|_metallic|_specular|_height|_glowmask|_emission|_flow_\d+|_[ns])\.png$",
    re.IGNORECASE,
)

DEFAULT_MAX_DIM = 2048
MIN_QUANT_DIM = 128
MIN_PSNR_DB = 38.0
MIN_QUANT_SAVINGS_RATIO = 0.15
MAX_ANIM_PRETTY_BYTES = 500_000
MAX_TOTAL_ASSETS_MB = 221.0
PNGQUANT_QUALITY = "82-98"
ANIM_SIMPLIFY_MODS = ("fauna", "kaiju")
COMPANION_SUFFIXES = ("_glowmask.png", "_emission.png", "_emissive.png")

OGG_MIN_BYTES = 12_288
OGG_MONO_MAX_BPS = 80_000
OGG_STEREO_MAX_BPS = 130_000
OGG_TARGET_SR = 32_000
OGG_MIN_SAVINGS_RATIO = 0.20


def rel_posix(path: Path) -> str:
    return path.resolve().relative_to(REPO_SOURCE.resolve()).as_posix()


def is_protected_png(path: Path) -> bool:
    rel = rel_posix(path)
    parts = set(path.parts)
    if parts & PROTECTED_DIR_PARTS:
        return True
    # In acabiohum/textures/entity, *_normal.png are neutral facial-expression skins, NOT PBR normal maps.
    if rel.startswith("src/hum/resources/assets/acabiohum/textures/entity/") and path.name.lower().endswith("_normal.png"):
        return False
    if PROTECTED_NAME_RE.search(path.name):
        return True
    return False


def max_dim_cap_for(path: Path, cur_max: int) -> int:
    rel = rel_posix(path)
    if rel == "src/hum/resources/assets/acabiohum/textures/entity/aleister_faces_090.png":
        return 1024
    if rel.startswith("src/hum/resources/assets/acabiohum/textures/entity/"):
        return 256
    if rel.startswith("src/hum/resources/assets/acabiohum/textures/skill/"):
        return 128
    if rel.startswith("src/hum/resources/assets/acabiohum/textures/life_support/") or rel.startswith(
        "src/hum/resources/assets/acabiohum/textures/phase/"
    ):
        return 288
    if rel.startswith("src/main/resources/assets/academy/textures/models/"):
        return 1024
    if rel.startswith("src/main/resources/assets/academy/textures/entity/"):
        return 1024
    if rel.startswith("src/main/resources/assets/academy/worldboss/") and path.suffix.lower() == ".png":
        return 1024
    if rel in (
        "src/main/resources/assets/academy/textures/combat/fist_shell.png",
        "src/main/resources/assets/academy/textures/combat/fist_flames.png",
    ):
        return 512
    if rel.startswith("src/main/resources/assets/academy/textures/canon_fx/"):
        return 384
    if rel.startswith("src/fauna/resources/assets/aca_fauna/textures/entity/"):
        return 256
    if rel.startswith("src/omnitrix/resources/assets/aca_omnitrix/textures/rig/"):
        return 256
    if rel.startswith("src/omnitrix/resources/assets/aca_omnitrix/textures/vfx/"):
        return 1024
    if rel.startswith("src/main/resources/assets/academy/textures/block/fish_computer/portraits/"):
        return 768
    if rel.startswith("src/omnitrix/resources/assets/aca_omnitrix/textures/effect/"):
        return 512
    return DEFAULT_MAX_DIM


def compute_rgba_psnr(a: np.ndarray, b: np.ndarray) -> float:
    """Premultiplied-alpha PSNR so invisible RGB behind alpha==0 doesn't trigger false rejections."""
    if a.shape != b.shape:
        return 0.0
    af = a.astype(np.float64)
    bf = b.astype(np.float64)
    aa = af[:, :, 3:4] / 255.0
    ba = bf[:, :, 3:4] / 255.0
    ap = np.concatenate([af[:, :, :3] * aa, af[:, :, 3:4]], axis=2)
    bp = np.concatenate([bf[:, :, :3] * ba, bf[:, :, 3:4]], axis=2)
    diff = ap - bp
    mse = float(np.mean(diff * diff))
    if mse <= 1e-12:
        return 99.9
    return 10.0 * math.log10((255.0 * 255.0) / mse)


def run_pngquant(data: bytes, quality: str = PNGQUANT_QUALITY) -> bytes | None:
    if not PNGQUANT_BIN:
        return None
    proc = subprocess.run(
        [PNGQUANT_BIN, f"--quality={quality}", "--speed=1", "--strip", "--force", "-"],
        input=data,
        capture_output=True,
    )
    if proc.returncode == 0 and proc.stdout:
        return proc.stdout
    return None


def run_oxipng(data: bytes, level: int = 4) -> bytes:
    if not OXIPNG_BIN:
        return data
    proc = subprocess.run(
        [OXIPNG_BIN, "-o", str(level), "--strip", "safe", "--stdout", "-"],
        input=data,
        capture_output=True,
    )
    if proc.returncode == 0 and proc.stdout and len(proc.stdout) < len(data):
        return proc.stdout
    return data


def _format_ts(t: float, used: set[str], fallback: str) -> str:
    s = f"{round(t, 3):.3f}".rstrip("0").rstrip(".")
    if s in ("", "-0"):
        s = "0"
    if s not in used:
        used.add(s)
        return s
    s4 = f"{round(t, 4):.4f}".rstrip("0").rstrip(".")
    if s4 in ("", "-0"):
        s4 = "0"
    if s4 not in used:
        used.add(s4)
        return s4
    used.add(fallback)
    return fallback


def _rdp_keep_indices(times: list[float], vals: list[list[float]], tol: float) -> list[int]:
    """Iterative Ramer-Douglas-Peucker simplification using linear interpolation error."""
    n = len(times)
    if n <= 2:
        return list(range(n))
    keep = [False] * n
    keep[0] = True
    keep[n - 1] = True
    stack = [(0, n - 1)]
    while stack:
        lo, hi = stack.pop()
        if hi - lo <= 1:
            continue
        t0, t1 = times[lo], times[hi]
        dt = t1 - t0
        v0, v1 = vals[lo], vals[hi]
        max_err = -1.0
        max_idx = -1
        for i in range(lo + 1, hi):
            if dt <= 1e-9:
                alpha = 0.0
            else:
                alpha = (times[i] - t0) / dt
            vi = vals[i]
            err = max(
                abs(vi[0] - (v0[0] + (v1[0] - v0[0]) * alpha)),
                abs(vi[1] - (v0[1] + (v1[1] - v0[1]) * alpha)),
                abs(vi[2] - (v0[2] + (v1[2] - v0[2]) * alpha)),
            )
            if err > max_err:
                max_err = err
                max_idx = i
        if max_err > tol and max_idx > lo:
            keep[max_idx] = True
            stack.append((lo, max_idx))
            stack.append((max_idx, hi))
    return [i for i, flag in enumerate(keep) if flag]


def simplify_animation_json(data: Any) -> tuple[Any, int, int]:
    """Safely simplify densely baked Bedrock keyframe channels."""
    if not isinstance(data, dict):
        return data, 0, 0
    anims = data.get("animations")
    if not isinstance(anims, dict):
        return data, 0, 0
    kfs_before = 0
    kfs_after = 0
    for adata in anims.values():
        if not isinstance(adata, dict):
            continue
        bones = adata.get("bones")
        if not isinstance(bones, dict):
            continue
        for bdata in bones.values():
            if not isinstance(bdata, dict):
                continue
            for ch in ("rotation", "position", "scale"):
                cdata = bdata.get(ch)
                if not isinstance(cdata, dict) or len(cdata) < 3:
                    continue
                entries: list[tuple[float, str, list[float]]] = []
                valid = True
                for tk, tv in cdata.items():
                    try:
                        tf = float(tk)
                    except (TypeError, ValueError):
                        valid = False
                        break
                    if not (
                        isinstance(tv, list)
                        and len(tv) == 3
                        and all(isinstance(x, (int, float)) and not isinstance(x, bool) and math.isfinite(x) for x in tv)
                    ):
                        valid = False
                        break
                    entries.append((tf, tk, [float(tv[0]), float(tv[1]), float(tv[2])]))
                if not valid:
                    continue
                entries.sort(key=lambda item: item[0])
                times = [e[0] for e in entries]
                vals = [e[2] for e in entries]
                tol = 0.15 if ch == "rotation" else 0.015
                ndigits = 3 if ch == "rotation" else 4
                keep_idx = _rdp_keep_indices(times, vals, tol)
                used_ts: set[str] = set()
                new_ch: dict[str, list[float]] = {}
                for idx in keep_idx:
                    tf, orig_k, vec = entries[idx]
                    tk_out = _format_ts(tf, used_ts, orig_k)
                    rvec = [round(c, ndigits) for c in vec]
                    new_ch[tk_out] = [0.0 if c == 0.0 else c for c in rvec]
                kfs_before += len(entries)
                kfs_after += len(new_ch)
                bdata[ch] = new_ch
    return data, kfs_before, kfs_after


def round_floats(obj: Any, ndigits: int = 4) -> Any:
    if isinstance(obj, float):
        if not math.isfinite(obj):
            return 0.0
        r = round(obj, ndigits)
        return 0.0 if r == 0.0 else r
    if isinstance(obj, list):
        return [round_floats(x, ndigits) for x in obj]
    if isinstance(obj, dict):
        return {k: round_floats(v, ndigits) for k, v in obj.items()}
    return obj


def iter_asset_roots() -> list[Path]:
    return [p for mod in SUBMODULES if (p := REPO_SOURCE / "src" / mod / "resources" / "assets").is_dir()]


def load_locked_sound_stems() -> set[str]:
    locked: set[str] = set()
    test_res = REPO_SOURCE / "src/test/resources"
    if test_res.is_dir():
        for fp in test_res.rglob("*"):
            if fp.is_file() and fp.suffix.lower() in (".json", ".sha256", ".txt"):
                try:
                    txt = fp.read_text(encoding="utf-8", errors="ignore")
                except Exception:
                    continue
                for m in re.finditer(r"([a-z0-9_/\-]+\.ogg)", txt):
                    locked.add(m.group(1))
                    locked.add(Path(m.group(1)).name)
    return locked


def is_locked_ogg(path: Path, locked_stems: set[str]) -> bool:
    rel = rel_posix(path)
    if "/sounds/canon/" in rel:
        return True
    if path.name in locked_stems:
        return True
    for s in locked_stems:
        if "/" in s and rel.endswith(s):
            return True
    return False


def optimize_png(path: Path) -> tuple[str, int, int, float | None]:
    orig_bytes = path.stat().st_size
    if is_protected_png(path):
        return "protected", orig_bytes, orig_bytes, None

    try:
        with Image.open(path) as raw_im:
            raw_im.load()
            w, h = raw_im.size
            if max(w, h) <= 64:
                return "pixel_art_skip", orig_bytes, orig_bytes, None
            cap = max_dim_cap_for(path, max(w, h))
            rgba = raw_im.convert("RGBA")
            has_alpha = bool(np.any(np.asarray(rgba)[:, :, 3] < 255))
            work_im = rgba if has_alpha else raw_im.convert("RGB")
            downscaled = False
            if max(w, h) > cap:
                scale = cap / float(max(w, h))
                nw = max(1, int(round(w * scale)))
                nh = max(1, int(round(h * scale)))
                work_im = work_im.resize((nw, nh), Image.Resampling.LANCZOS)
                downscaled = True
    except Exception:
        return "error_skip", orig_bytes, orig_bytes, None

    lossless_buf = io.BytesIO()
    work_im.save(lossless_buf, format="PNG", optimize=True, compress_level=9)
    lossless_data = lossless_buf.getvalue()

    chosen_data = lossless_data
    status = "downscaled_lossless" if downscaled else "lossless"
    chosen_psnr: float | None = None

    if max(work_im.size) >= MIN_QUANT_DIM:
        try:
            ref_arr = np.asarray(work_im.convert("RGBA"))
            quant_data = run_pngquant(lossless_data)
            if quant_data is None and not PNGQUANT_BIN:
                quant_im = work_im.quantize(colors=256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)
                qbuf = io.BytesIO()
                quant_im.save(qbuf, format="PNG", optimize=True, compress_level=9)
                quant_data = qbuf.getvalue()
            if quant_data is not None and len(quant_data) <= len(lossless_data) * (1.0 - MIN_QUANT_SAVINGS_RATIO):
                with Image.open(io.BytesIO(quant_data)) as check_im:
                    check_arr = np.asarray(check_im.convert("RGBA"))
                psnr = compute_rgba_psnr(ref_arr, check_arr)
                if psnr >= MIN_PSNR_DB:
                    chosen_data = quant_data
                    status = "downscaled_quant8" if downscaled else "quant8"
                    chosen_psnr = psnr
        except Exception:
            pass

    chosen_data = run_oxipng(chosen_data)
    if len(chosen_data) < orig_bytes or downscaled:
        path.write_bytes(chosen_data)
        return status, orig_bytes, len(chosen_data), chosen_psnr
    return "unchanged", orig_bytes, orig_bytes, None


def optimize_json(path: Path) -> tuple[bool, int, int, int, int]:
    orig_bytes = path.stat().st_size
    rel = rel_posix(path)
    kf_before = 0
    kf_after = 0
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        if path.name.endswith(".animation.json") and any(
            rel.startswith(f"src/{m}/resources/assets/") for m in ANIM_SIMPLIFY_MODS
        ):
            data, kf_before, kf_after = simplify_animation_json(data)
        out = json.dumps(round_floats(data, 4), separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    except Exception:
        return False, orig_bytes, orig_bytes, 0, 0
    if len(out) < orig_bytes:
        path.write_bytes(out)
        return True, orig_bytes, len(out), kf_before, kf_after
    return False, orig_bytes, orig_bytes, kf_before, kf_after


def optimize_ogg(path: Path, locked_stems: set[str], sf: Any, resample_poly: Any) -> tuple[str, int, int]:
    orig_bytes = path.stat().st_size
    if is_locked_ogg(path, locked_stems):
        return "locked", orig_bytes, orig_bytes
    if orig_bytes <= OGG_MIN_BYTES:
        return "small_skip", orig_bytes, orig_bytes
    try:
        data, sr = sf.read(str(path), dtype="float32", always_2d=True)
    except Exception:
        return "err_skip", orig_bytes, orig_bytes
    frames, channels = data.shape
    if frames <= 0 or sr <= 0:
        return "err_skip", orig_bytes, orig_bytes
    dur = frames / float(sr)
    bps = (orig_bytes * 8.0) / max(dur, 0.05)
    limit = OGG_MONO_MAX_BPS if channels == 1 else OGG_STEREO_MAX_BPS
    if bps <= limit:
        return "ok_bitrate", orig_bytes, orig_bytes

    if sr > OGG_TARGET_SR:
        g = math.gcd(OGG_TARGET_SR, sr)
        up, down = OGG_TARGET_SR // g, sr // g
        out_audio = resample_poly(data, up, down, axis=0).astype(np.float32)
        out_sr = OGG_TARGET_SR
    else:
        out_audio = data
        out_sr = sr

    buf = io.BytesIO()
    try:
        sf.write(buf, out_audio, out_sr, format="OGG", subtype="VORBIS")
        out_bytes = buf.getvalue()
    except Exception:
        return "err_skip", orig_bytes, orig_bytes
    if len(out_bytes) <= orig_bytes * (1.0 - OGG_MIN_SAVINGS_RATIO):
        path.write_bytes(out_bytes)
        return "reencoded", orig_bytes, len(out_bytes)
    return "no_gain", orig_bytes, orig_bytes


def run_apply() -> int:
    total_before = 0
    total_after = 0

    # 1. Remove .DS_Store / ._ AppleDouble files under src/
    junk_removed = 0
    src_dir = REPO_SOURCE / "src"
    for fp in list(src_dir.rglob(".DS_Store")) + list(src_dir.rglob("._*")):
        if fp.is_file():
            sz = fp.stat().st_size
            total_before += sz
            fp.unlink()
            junk_removed += 1
            print(f"[JUNK] {rel_posix(fp)} ({sz} B)")

    # 2. Remove verified dead textures
    dead_removed = 0
    for rel in DEAD_TEXTURES:
        fp = REPO_SOURCE / rel
        if fp.exists():
            sz = fp.stat().st_size
            total_before += sz
            fp.unlink()
            dead_removed += 1
            print(f"[DEAD] {rel} ({sz/1048576:.2f} MB)")

    # 3. Optimize PNGs (parallel) & JSONs
    print(f"Tools: pngquant={PNGQUANT_BIN or 'NONE'} oxipng={OXIPNG_BIN or 'NONE'}")
    png_stats: dict[str, int] = {}
    psnrs: list[float] = []
    png_saved = 0
    json_count = 0
    json_saved = 0
    kf_before_tot = 0
    kf_after_tot = 0
    all_pngs: list[Path] = []
    all_jsons: list[Path] = []
    for root in iter_asset_roots():
        all_pngs.extend(sorted(root.rglob("*.png")))
        all_jsons.extend(sorted(list(root.rglob("*.animation.json")) + list(root.rglob("*.geo.json"))))

    with ThreadPoolExecutor(max_workers=8) as ex:
        for st, before, after, psnr in ex.map(optimize_png, all_pngs):
            png_stats[st] = png_stats.get(st, 0) + 1
            total_before += before
            total_after += after
            png_saved += before - after
            if psnr is not None:
                psnrs.append(psnr)

    for js in all_jsons:
        changed, before, after, kb, ka = optimize_json(js)
        total_before += before
        total_after += after
        kf_before_tot += kb
        kf_after_tot += ka
        if changed:
            json_count += 1
            json_saved += before - after

    # 3b. Keep companion *_glowmask / *_emission / *_emissive PNGs dimension-synced with their base texture
    # (prevents GeckoLib AutoGlowingTexture / GeoGlowingTextureMeta bounds crashes!).
    companion_synced = 0
    for root in iter_asset_roots():
        for p in sorted(root.rglob("*.png")):
            low = p.name.lower()
            for suf in ("_glowmask.png", "_emission.png", "_emissive.png"):
                if low.endswith(suf):
                    base = p.with_name(p.name[: -len(suf)] + ".png")
                    if base.exists():
                        with Image.open(base) as bi:
                            bs = bi.size
                        with Image.open(p) as gi:
                            gs = gi.size
                            if gs != bs:
                                im = gi.convert("RGBA").resize(bs, Image.Resampling.LANCZOS)
                                im.save(p, format="PNG", optimize=True, compress_level=9)
                                companion_synced += 1
                                print(f"[SYNC] {rel_posix(p)}: {gs} -> {bs}")

    # 4. Safe non-locked OGG re-encoding
    ogg_stats: dict[str, int] = {}
    ogg_saved = 0
    try:
        import soundfile as sf
        from scipy.signal import resample_poly

        locked_stems = load_locked_sound_stems()
        for mod in OGG_MODULES:
            sounds_root = REPO_SOURCE / "src" / mod / "resources" / "assets"
            if not sounds_root.is_dir():
                continue
            for ogg in sorted(sounds_root.rglob("*.ogg")):
                st, before, after = optimize_ogg(ogg, locked_stems, sf, resample_poly)
                ogg_stats[st] = ogg_stats.get(st, 0) + 1
                total_before += before
                total_after += after
                ogg_saved += before - after
    except Exception as exc:
        print(f"[WARN] OGG pass skipped: {exc}", file=sys.stderr)

    saved = total_before - total_after
    print("\n=== SLIM APPLY SUMMARY ===")
    print(f"Junk removed        : {junk_removed}")
    print(f"Dead textures del   : {dead_removed}")
    print(f"PNG stats           : {png_stats}")
    print(f"PNG saved           : {png_saved/1048576:.2f} MB")
    if psnrs:
        print(f"Quantized PSNR      : count={len(psnrs)}, mean={sum(psnrs)/len(psnrs):.2f} dB, min={min(psnrs):.2f} dB")
    print(f"JSON compacted      : {json_count} files, saved {json_saved/1048576:.2f} MB")
    if kf_before_tot:
        print(f"Anim keyframes      : {kf_before_tot} -> {kf_after_tot} ({(1 - kf_after_tot / kf_before_tot) * 100:.1f}% dropped)")
    print(f"Companion synced    : {companion_synced}")
    print(f"OGG stats           : {ogg_stats}")
    print(f"OGG saved           : {ogg_saved/1048576:.2f} MB")
    print(f"Total touched       : {total_before/1048576:.2f} MB -> {total_after/1048576:.2f} MB (saved {saved/1048576:.2f} MB)")
    return 0


def run_check() -> int:
    errors: list[str] = []
    src_dir = REPO_SOURCE / "src"
    for fp in list(src_dir.rglob(".DS_Store")) + list(src_dir.rglob("._*")):
        if fp.is_file():
            errors.append(f"Junk file present: {rel_posix(fp)}")
    for rel in DEAD_TEXTURES:
        if (REPO_SOURCE / rel).exists():
            errors.append(f"Dead texture still present: {rel}")

    total_bytes = 0
    for root in iter_asset_roots():
        for fp in root.rglob("*"):
            if fp.is_file():
                total_bytes += fp.stat().st_size
        for png in root.rglob("*.png"):
            low = png.name.lower()
            for suf in ("_glowmask.png", "_emission.png", "_emissive.png"):
                if low.endswith(suf):
                    base = png.with_name(png.name[: -len(suf)] + ".png")
                    if base.exists():
                        try:
                            with Image.open(base) as bi, Image.open(png) as gi:
                                if bi.size != gi.size:
                                    errors.append(
                                        f"Mismatched companion PNG size: {rel_posix(png)} {gi.size} != base {bi.size}"
                                    )
                        except Exception:
                            pass
            if is_protected_png(png):
                continue
            try:
                with Image.open(png) as im:
                    cur_max = max(im.size)
                    cap = max_dim_cap_for(png, cur_max)
                    if cur_max > cap:
                        errors.append(
                            f"Oversized texture >{cap}px: {rel_posix(png)} ({im.size[0]}x{im.size[1]})"
                        )
            except Exception:
                pass
        for js in list(root.rglob("*.animation.json")) + list(root.rglob("*.geo.json")):
            if js.stat().st_size > MAX_ANIM_PRETTY_BYTES and b"\n  " in js.read_bytes()[:200]:
                errors.append(f"Pretty-printed bloated JSON >{MAX_ANIM_PRETTY_BYTES}B: {rel_posix(js)} ({js.stat().st_size}B)")

    total_mb = total_bytes / 1048576.0
    print(f"ASSET_BUDGET total={total_mb:.2f} MB (limit={MAX_TOTAL_ASSETS_MB:.1f} MB)")
    if total_mb > MAX_TOTAL_ASSETS_MB:
        errors.append(f"Total assets {total_mb:.2f} MB exceeds budget {MAX_TOTAL_ASSETS_MB:.1f} MB")

    if errors:
        for e in errors:
            print(f"[FAIL] {e}", file=sys.stderr)
        return 1
    print("ASSET_BUDGET_PASS")
    return 0


def _optimize_titan_png_entry(args: tuple[str, bytes]) -> tuple[str, bytes, str, float | None]:
    name, raw = args
    low = name.lower()
    is_companion = any(low.endswith(s) for s in COMPANION_SUFFIXES)
    try:
        with Image.open(io.BytesIO(raw)) as im:
            im.load()
            w, h = im.size
            if is_companion or max(w, h) < MIN_QUANT_DIM:
                opt = run_oxipng(raw)
                return name, opt if len(opt) < len(raw) else raw, "lossless_companion" if is_companion else "lossless_small", None
            ref_arr = np.asarray(im.convert("RGBA"))
    except Exception:
        return name, raw, "err_skip", None

    chosen = raw
    status = "lossless"
    psnr_out: float | None = None
    quant_data = run_pngquant(raw)
    if quant_data is not None and len(quant_data) <= len(raw) * (1.0 - MIN_QUANT_SAVINGS_RATIO):
        try:
            with Image.open(io.BytesIO(quant_data)) as cim:
                check_arr = np.asarray(cim.convert("RGBA"))
            psnr = compute_rgba_psnr(ref_arr, check_arr)
            if psnr >= MIN_PSNR_DB:
                chosen = quant_data
                status = "quant8"
                psnr_out = psnr
        except Exception:
            pass
    chosen = run_oxipng(chosen)
    if len(chosen) < len(raw):
        return name, chosen, status, psnr_out
    return name, raw, "unchanged", None


def slim_titan_ecology_jar() -> int:
    if not TITAN_ECOLOGY_JAR.is_file():
        print(f"[FAIL] Missing {TITAN_ECOLOGY_JAR}", file=sys.stderr)
        return 1
    orig_size = TITAN_ECOLOGY_JAR.stat().st_size
    entries: list[tuple[zipfile.ZipInfo, bytes]] = []
    png_tasks: list[tuple[str, bytes]] = []
    png_indices: dict[str, int] = {}
    dropped = 0
    json_saved = 0
    json_cnt = 0

    with zipfile.ZipFile(TITAN_ECOLOGY_JAR, "r") as zin:
        for info in zin.infolist():
            if info.filename in DROP_TITAN_ENTRIES:
                dropped += 1
                continue
            data = b"" if info.is_dir() else zin.read(info.filename)
            if not info.is_dir():
                if info.filename.lower().endswith(".png"):
                    png_indices[info.filename] = len(entries)
                    png_tasks.append((info.filename, data))
                elif info.filename.lower().endswith(".json"):
                    try:
                        parsed = json.loads(data.decode("utf-8"))
                        compacted = json.dumps(round_floats(parsed, 4), separators=(",", ":"), ensure_ascii=False).encode("utf-8")
                        if len(compacted) < len(data):
                            json_saved += len(data) - len(compacted)
                            json_cnt += 1
                            data = compacted
                    except Exception:
                        pass
            entries.append((info, data))

    png_stats: dict[str, int] = {}
    psnrs: list[float] = []
    png_saved = 0
    with ThreadPoolExecutor(max_workers=8) as ex:
        for name, opt_data, st, psnr in ex.map(_optimize_titan_png_entry, png_tasks):
            idx = png_indices[name]
            orig_info, orig_data = entries[idx]
            png_saved += len(orig_data) - len(opt_data)
            entries[idx] = (orig_info, opt_data)
            png_stats[st] = png_stats.get(st, 0) + 1
            if psnr is not None:
                psnrs.append(psnr)

    # Verify companion glowmask/emission dimension parity before writing
    dims: dict[str, tuple[int, int]] = {}
    for info, data in entries:
        if not info.is_dir() and info.filename.lower().endswith(".png"):
            with Image.open(io.BytesIO(data)) as im:
                dims[info.filename] = im.size
    for fn, gs in dims.items():
        low = fn.lower()
        for suf in COMPANION_SUFFIXES:
            if low.endswith(suf):
                base = fn[: -len(suf)] + ".png"
                if base in dims and dims[base] != gs:
                    print(f"[FAIL] Companion dimension mismatch in titan-ecology: {fn} {gs} != {base} {dims[base]}", file=sys.stderr)
                    return 1

    tmp_jar = TITAN_ECOLOGY_JAR.with_suffix(".jar.tmp")
    with zipfile.ZipFile(tmp_jar, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zout:
        for info, data in entries:
            ni = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            ni.external_attr = info.external_attr
            if info.is_dir():
                zout.writestr(ni, b"")
            else:
                zout.writestr(ni, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
    os.replace(tmp_jar, TITAN_ECOLOGY_JAR)

    new_bytes = TITAN_ECOLOGY_JAR.read_bytes()
    sha256 = hashlib.sha256(new_bytes).hexdigest()
    print("\n=== TITAN ECOLOGY SLIM SUMMARY ===")
    print(f"Dropped nested      : {dropped} entries (duplicate geckolib)")
    print(f"PNG stats           : {png_stats}")
    print(f"PNG raw saved       : {png_saved/1048576:.2f} MB")
    if psnrs:
        print(f"Quantized PSNR      : count={len(psnrs)}, mean={sum(psnrs)/len(psnrs):.2f} dB, min={min(psnrs):.2f} dB")
    print(f"JSON compacted      : {json_cnt} files, raw saved {json_saved/1048576:.2f} MB")
    print(f"JAR size            : {orig_size/1048576:.2f} MB -> {len(new_bytes)/1048576:.2f} MB")
    print(f"NEW_TITAN_SHA256={sha256}")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser()
    group = ap.add_mutually_exclusive_group(required=False)
    group.add_argument("--apply", action="store_true")
    group.add_argument("--check", action="store_true")
    ap.add_argument("--slim-titan-ecology", action="store_true")
    args = ap.parse_args()
    if not (args.apply or args.check or args.slim_titan_ecology):
        ap.error("Specify --apply, --check, and/or --slim-titan-ecology")
    rc = 0
    if args.apply:
        rc = run_apply()
    elif args.check:
        rc = run_check()
    if rc == 0 and args.slim_titan_ecology:
        rc = slim_titan_ecology_jar()
    return rc


if __name__ == "__main__":
    raise SystemExit(main())

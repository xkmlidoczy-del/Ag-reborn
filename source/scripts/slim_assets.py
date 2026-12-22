#!/usr/bin/env python3
"""Permanent, quality-first source asset slimming & budget guard for ACA.

Usage:
  python scripts/slim_assets.py --apply   # Optimize src/*/resources/assets in-place
  python scripts/slim_assets.py --check   # Verify no bloat/regressions (exit 1 if violated)
"""
from __future__ import annotations

import argparse
import io
import json
import math
import re
import sys
from pathlib import Path
from typing import Any

import numpy as np
from PIL import Image

REPO_SOURCE = Path(__file__).resolve().parents[1]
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
MIN_PSNR_DB = 40.0
MIN_QUANT_SAVINGS_RATIO = 0.15
MAX_ANIM_PRETTY_BYTES = 500_000
MAX_TOTAL_ASSETS_MB = 290.0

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
    if rel.startswith("src/omnitrix/resources/assets/aca_omnitrix/textures/effect/"):
        return 512
    return DEFAULT_MAX_DIM


def compute_rgba_psnr(a: np.ndarray, b: np.ndarray) -> float:
    if a.shape != b.shape:
        return 0.0
    diff = a.astype(np.float64) - b.astype(np.float64)
    mse = float(np.mean(diff * diff))
    if mse <= 1e-12:
        return 99.9
    return 10.0 * math.log10((255.0 * 255.0) / mse)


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
            quant_im = work_im.quantize(colors=256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)
            quant_buf = io.BytesIO()
            quant_im.save(quant_buf, format="PNG", optimize=True, compress_level=9)
            quant_data = quant_buf.getvalue()
            if len(quant_data) <= len(lossless_data) * (1.0 - MIN_QUANT_SAVINGS_RATIO):
                with Image.open(io.BytesIO(quant_data)) as check_im:
                    check_arr = np.asarray(check_im.convert("RGBA"))
                psnr = compute_rgba_psnr(ref_arr, check_arr)
                if psnr >= MIN_PSNR_DB:
                    chosen_data = quant_data
                    status = "downscaled_quant8" if downscaled else "quant8"
                    chosen_psnr = psnr
        except Exception:
            pass

    if len(chosen_data) < orig_bytes or downscaled:
        path.write_bytes(chosen_data)
        return status, orig_bytes, len(chosen_data), chosen_psnr
    return "unchanged", orig_bytes, orig_bytes, None


def optimize_json(path: Path) -> tuple[bool, int, int]:
    orig_bytes = path.stat().st_size
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        out = json.dumps(round_floats(data, 4), separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    except Exception:
        return False, orig_bytes, orig_bytes
    if len(out) < orig_bytes:
        path.write_bytes(out)
        return True, orig_bytes, len(out)
    return False, orig_bytes, orig_bytes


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

    # 3. Optimize PNGs & JSONs
    png_stats: dict[str, int] = {}
    psnrs: list[float] = []
    png_saved = 0
    json_count = 0
    json_saved = 0
    for root in iter_asset_roots():
        for png in sorted(root.rglob("*.png")):
            st, before, after, psnr = optimize_png(png)
            png_stats[st] = png_stats.get(st, 0) + 1
            total_before += before
            total_after += after
            png_saved += before - after
            if psnr is not None:
                psnrs.append(psnr)
        for js in sorted(list(root.rglob("*.animation.json")) + list(root.rglob("*.geo.json"))):
            changed, before, after = optimize_json(js)
            total_before += before
            total_after += after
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


def main() -> int:
    ap = argparse.ArgumentParser()
    group = ap.add_mutually_exclusive_group(required=True)
    group.add_argument("--apply", action="store_true")
    group.add_argument("--check", action="store_true")
    args = ap.parse_args()
    return run_apply() if args.apply else run_check()


if __name__ == "__main__":
    raise SystemExit(main())

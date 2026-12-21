#!/usr/bin/env python3
"""Explicit timecode SFX exporter & installer (replaces legacy blindcut script)."""
import argparse, json, re, shutil, subprocess, sys
from pathlib import Path

FFMPEG = "/Volumes/Lenovo/视频/.venv/bin/ffmpeg"
FFPROBE = "/Volumes/Lenovo/视频/.venv/bin/ffprobe"
REPO_SRC = Path("/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/repo/source")
DEFAULT_MANIFEST = Path("/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/scratch/sfx_curated_20261218/curated_cuts.json")
WORK_ROOT = Path("/Volumes/Lenovo/ACA_0.81.2/work/gemini_domain_remake_20261128/scratch/sfx_curated_20261218")

MODULE_ASSETS = {
    "academy": REPO_SRC / "src/main/resources/assets/academy",
    "aca_omnitrix": REPO_SRC / "src/omnitrix/resources/assets/aca_omnitrix",
    "aca_infinity": REPO_SRC / "src/infinity/resources/assets/aca_infinity",
    "acamech": REPO_SRC / "src/mech/resources/assets/acamech",
}


def measure_peak_rms(src: Path, start: float, end: float) -> tuple[float, float]:
    af = f"atrim=start={start:.3f}:end={end:.3f},asetpts=PTS-STARTPTS,highpass=f=28,volumedetect"
    p = subprocess.run(
        [FFMPEG, "-hide_banner", "-i", str(src), "-ac", "1", "-af", af, "-f", "null", "-"],
        capture_output=True, text=True, check=True,
    )
    max_v, mean_v = -20.0, -35.0
    m1 = re.search(r"max_volume:\s*([-\d.]+)\s*dB", p.stderr)
    m2 = re.search(r"mean_volume:\s*([-\d.]+)\s*dB", p.stderr)
    if m1:
        max_v = float(m1.group(1))
    if m2:
        mean_v = float(m2.group(1))
    return max_v, mean_v


def probe_ogg(ogg_path: Path) -> dict:
    p = subprocess.run(
        [FFPROBE, "-v", "error", "-show_entries", "stream=channels,sample_rate,codec_name:format=duration,size",
         "-of", "json", str(ogg_path)],
        capture_output=True, text=True, check=True,
    )
    d = json.loads(p.stdout)
    st = d["streams"][0]
    fmt = d["format"]
    p2 = subprocess.run(
        [FFMPEG, "-hide_banner", "-i", str(ogg_path), "-af", "volumedetect", "-f", "null", "-"],
        capture_output=True, text=True, check=True,
    )
    m1 = re.search(r"max_volume:\s*([-\d.]+)\s*dB", p2.stderr)
    m2 = re.search(r"mean_volume:\s*([-\d.]+)\s*dB", p2.stderr)
    return {
        "codec": st["codec_name"],
        "channels": int(st["channels"]),
        "sample_rate": int(st["sample_rate"]),
        "duration": round(float(fmt["duration"]), 3),
        "size_bytes": int(fmt["size"]),
        "max_db": float(m1.group(1)) if m1 else None,
        "mean_db": float(m2.group(1)) if m2 else None,
    }


def export_one(rec: dict, wav_root: Path, ogg_root: Path, target_peak_db: float = -2.0) -> dict:
    src = Path(rec["source_path"])
    st = float(rec["start_sec"])
    en = float(rec["end_sec"])
    dur = en - st
    assert dur >= 0.15, f"Duration too short for {rec['event']}: {dur}"
    max_v, _ = measure_peak_rms(src, st, en)
    # Fixed constant gain (clamped to [-12, +14] dB), NO dynaudnorm!
    gain_db = max(-12.0, min(14.0, target_peak_db - max_v))
    fade_in = min(0.008, dur * 0.08)
    fade_out = min(0.045, dur * 0.18)
    fade_out_st = max(0.0, dur - fade_out)

    af = (
        f"atrim=start={st:.3f}:end={en:.3f},asetpts=PTS-STARTPTS,"
        f"highpass=f=28,"
        f"volume={gain_db:.2f}dB,"
        f"alimiter=limit=0.89:attack=2:release=40,"
        f"afade=t=in:st=0:d={fade_in:.4f},"
        f"afade=t=out:st={fade_out_st:.4f}:d={fade_out:.4f}"
    )

    mod = rec["module"]
    out_rel = rec["output"]
    wav_path = wav_root / mod / f"{out_rel}.wav"
    ogg_path = ogg_root / mod / f"{out_rel}.ogg"
    wav_path.parent.mkdir(parents=True, exist_ok=True)
    ogg_path.parent.mkdir(parents=True, exist_ok=True)

    # 1) 48kHz mono WAV master
    subprocess.run(
        [FFMPEG, "-y", "-hide_banner", "-loglevel", "error", "-i", str(src),
         "-vn", "-ac", "1", "-ar", "48000", "-af", af, "-c:a", "pcm_s16le", str(wav_path)],
        check=True,
    )
    # 2) 44.1kHz mono OGG (libvorbis q5)
    subprocess.run(
        [FFMPEG, "-y", "-hide_banner", "-loglevel", "error", "-i", str(wav_path),
         "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "5", str(ogg_path)],
        check=True,
    )
    metrics = probe_ogg(ogg_path)
    metrics["wav_path"] = str(wav_path)
    metrics["ogg_path"] = str(ogg_path)
    metrics["gain_db"] = round(gain_db, 2)
    return metrics


def install_all(records: list[dict], ogg_root: Path) -> None:
    # Verify all verified_semantic == True
    unverified = [f"{r['module']}:{r['event']}" for r in records if not r.get("verified_semantic")]
    if unverified:
        raise RuntimeError(f"Refusing to install unverified sounds ({len(unverified)}): {unverified[:5]}")

    by_mod: dict[str, list[dict]] = {}
    for r in records:
        by_mod.setdefault(r["module"], []).append(r)

    for mod, items in by_mod.items():
        assets_dir = MODULE_ASSETS[mod]
        sj_path = assets_dir / "sounds.json"
        sj = json.loads(sj_path.read_text(encoding="utf-8"))
        for r in items:
            src_ogg = ogg_root / mod / f"{r['output']}.ogg"
            dst_ogg = assets_dir / "sounds" / f"{r['output']}.ogg"
            dst_ogg.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(src_ogg, dst_ogg)

            ev = r["event"]
            res_name = f"{mod}:{r['output']}"
            if ev not in sj:
                raise KeyError(f"Event {ev} not found in {sj_path}")
            sounds_list = sj[ev]["sounds"]
            existing_names = [s["name"] if isinstance(s, dict) else s for s in sounds_list]
            if res_name not in existing_names:
                sounds_list.append({"name": res_name, "stream": False})
        sj_path.write_text(json.dumps(sj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(f"Installed {len(items)} curated OGGs into {mod} and updated {sj_path}")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--manifest", type=Path, default=DEFAULT_MANIFEST)
    ap.add_argument("--only", nargs="*", help="Filter by event name substring")
    ap.add_argument("--install", action="store_true", help="Copy verified OGGs into repo and update sounds.json")
    ap.add_argument("--skip-export", action="store_true", help="Skip re-exporting and install existing previews")
    args = ap.parse_args()

    records = json.loads(args.manifest.read_text(encoding="utf-8"))
    wav_root = WORK_ROOT / "wav_masters"
    ogg_root = WORK_ROOT / "ogg_preview"

    report = []
    if not args.skip_export:
      for idx, rec in enumerate(records, 1):
          key = f"{rec['module']}:{rec['event']}"
          if args.only and not any(tok in key for tok in args.only):
              continue
          m = export_one(rec, wav_root, ogg_root)
          report.append({"idx": idx, "key": key, **m})
          print(f"[{idx:02d}] {key:38s} | {m['duration']:4.2f}s | peak {m['max_db']:5.1f}dB | rms {m['mean_db']:5.1f}dB | {m['size_bytes']/1024:5.1f}KB")
      (WORK_ROOT / "export_metrics.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    if args.install:
        install_all(records, ogg_root)


if __name__ == "__main__":
    main()

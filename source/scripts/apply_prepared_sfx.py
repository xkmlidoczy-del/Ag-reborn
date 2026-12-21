#!/usr/bin/env python3
"""Extract short prepared source clips and append them as in-game sound variants."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import shutil
import subprocess
from pathlib import Path
from typing import Any


REPO_SOURCE = Path(__file__).resolve().parents[1]
REPO = REPO_SOURCE.parent
FETCH_SOURCES = Path("/Volumes/Lenovo/配音/audio-fetch/sources")
FFMPEG = Path("/Volumes/Lenovo/视频/.venv/bin/ffmpeg")
FFPROBE = Path("/Volumes/Lenovo/视频/.venv/bin/ffprobe")
QUARANTINE = REPO_SOURCE.parents[1] / "scratch/sfx_blindcut_quarantine_20261218"

MODULES = {
    "academy": {
        "assets": REPO_SOURCE / "src/main/resources/assets/academy",
        "namespace": "academy",
    },
    "aca_omnitrix": {
        "assets": REPO_SOURCE / "src/omnitrix/resources/assets/aca_omnitrix",
        "namespace": "aca_omnitrix",
    },
    "aca_infinity": {
        "assets": REPO_SOURCE / "src/infinity/resources/assets/aca_infinity",
        "namespace": "aca_infinity",
    },
    "acamech": {
        "assets": REPO_SOURCE / "src/mech/resources/assets/acamech",
        "namespace": "acamech",
    },
}


# Existing files remain untouched; each new output is appended as an additional
# random variant so all original-source and SHA-256 regression tests stay valid.
TARGETS: list[dict[str, Any]] = [
    {"module": "academy", "event": "em.arc_weak", "output": "em/arc_weak_dry_1", "source": "aca/skills/electric/aca_electric_arc_collection__BV16D4y197ku.m4a", "duration": 0.36, "pick": 0},
    {"module": "academy", "event": "em.intensify_activate", "output": "em/intensify_activate_dry_1", "source": "aca/skills/electric/aca_electric_spark_hq__BV1qq4y1Z7mU.m4a", "duration": 0.52, "pick": 0},
    {"module": "academy", "event": "em.mag_manip", "output": "em/mag_manip_dry_1", "source": "aca/skills/electric/aca_electric_arc_collection__BV16D4y197ku.m4a", "duration": 0.68, "pick": 2},
    {"module": "academy", "event": "em.railgun", "output": "em/railgun_dry_1", "source": "other/arsenal-999/railgun/railgun_launch_sound_variants__BV1TP411e7aB.m4a", "duration": 1.05, "pick": 0},
    {"module": "academy", "event": "vecmanip.directed_shock", "output": "vecmanip/directed_shock_dry_1", "source": "aca/skills/combat_impact/aca_battle_explosion_pack__BV12W4y1g719.m4a", "duration": 0.78, "pick": 1},
    {"module": "academy", "event": "vecmanip.groundshock", "output": "vecmanip/groundshock_dry_1", "source": "aca/skills/combat_impact/aca_battle_explosion_pack__BV12W4y1g719.m4a", "duration": 1.15, "pick": 3},
    {"module": "academy", "event": "vecmanip.vec_accel", "output": "vecmanip/vec_accel_dry_1", "source": "aca/skills/energy/aca_energy_bolt_jet__BV1r8zDBGE13.m4a", "duration": 0.42, "pick": 0},
    {"module": "academy", "event": "vecmanip.vec_deviation", "output": "vecmanip/vec_deviation_dry_1", "source": "aca/skills/space_shield/aca_shield_pack__BV1UK6EBaEJJ.m4a", "duration": 0.54, "pick": 0},
    {"module": "academy", "event": "tp.tp_pre", "output": "tp/tp_pre_dry_1", "source": "aca/skills/space_shield/aca_teleport_fx_material__BV1tE411f74W.m4a", "duration": 0.92, "pick": 0},
    {"module": "academy", "event": "c03_activate", "output": "fleet/c03_activate_dry_1", "source": "aca/items/ui_mechanical/aca_button_switches_click_pack__BV1ckqcBPEza.m4a", "duration": 0.34, "pick": 2},
    {"module": "academy", "event": "c03_fire", "output": "fleet/c03_fire_dry_1", "source": "aca/items/firearms/aca_gunshot_sfx_pack__BV13F411J79G.m4a", "duration": 0.42, "pick": 0},
    {"module": "academy", "event": "c03_mag_in", "output": "fleet/c03_mag_in_dry_1", "source": "aca/items/firearms/aca_pistol_reload_hq__BV1ZQ4y1q7fu.m4a", "duration": 0.38, "pick": 0},
    {"module": "academy", "event": "c03_mag_out", "output": "fleet/c03_mag_out_dry_1", "source": "aca/items/firearms/aca_firearms_reload_pack__BV1GCzZB2E3E.m4a", "duration": 0.34, "pick": 1},
    {"module": "academy", "event": "arsenal.railgun_coin_flick", "output": "arsenal/railgun_coin_flick_dry_1", "source": "other/arsenal-999/railgun/railgun_launch_sound_variants__BV1TP411e7aB.m4a", "duration": 0.42, "pick": 1},
    {"module": "academy", "event": "arsenal.railgun_lorentz_fire", "output": "arsenal/railgun_lorentz_fire_dry_1", "source": "other/arsenal-999/railgun/railgun_launch_sound_variants__BV1TP411e7aB.m4a", "duration": 1.02, "pick": 2},
    {"module": "academy", "event": "arsenal.holy_blade_slash", "output": "arsenal/holy_blade_slash_dry_1", "source": "other/arsenal-999/fate/fate_excalibur_collection__BV1KW41157ba.m4a", "duration": 0.72, "pick": 2},
    {"module": "academy", "event": "arsenal.excalibur_torrent", "output": "arsenal/excalibur_torrent_dry_1", "source": "other/arsenal-999/fate/fate_excalibur_collection__BV1KW41157ba.m4a", "duration": 1.18, "pick": 3},
    {"module": "academy", "event": "arsenal.cyber_katana_slash", "output": "arsenal/cyber_katana_slash_dry_1", "source": "other/arsenal-999/star-wars/starwars_lightsaber_rare_sfx__BV1mKKozTExd.m4a", "duration": 0.42, "pick": 1},
    {"module": "academy", "event": "arsenal.lightsaber_swing", "output": "arsenal/lightsaber_swing_dry_1", "source": "other/arsenal-999/star-wars/starwars_lightsaber_sfx_material__BV1bt411j7x6.m4a", "duration": 0.48, "pick": 0},
    {"module": "academy", "event": "arsenal.babylon_gate_chime", "output": "arsenal/babylon_gate_chime_dry_1", "source": "other/arsenal-999/fate/gate_of_babylon_short_sfx__BV1dV411w7cr.m4a", "duration": 0.56, "pick": 0},
    {"module": "academy", "event": "arsenal.spatial_chronos_pulse", "output": "arsenal/spatial_chronos_pulse_dry_1", "source": "aca/skills/space_shield/aca_teleport_fx_material__BV1tE411f74W.m4a", "duration": 0.84, "pick": 0},
    {"module": "academy", "event": "arsenal.pulse_helix_fire", "output": "arsenal/pulse_helix_fire_dry_1", "source": "aca/skills/energy/aca_energy_bolt_jet__BV1r8zDBGE13.m4a", "duration": 0.44, "pick": 0},
    {"module": "academy", "event": "arsenal.facility_sci_boot", "output": "arsenal/facility_sci_boot_dry_1", "source": "aca/items/ui_mechanical/aca_sci_fi_ui_interaction__BV1WR4y1y7uN.m4a", "duration": 0.62, "pick": 0},
    {"module": "academy", "event": "arsenal.facility_sci_laser_step", "output": "arsenal/facility_sci_laser_step_dry_1", "source": "aca/skills/energy/aca_laser_energy_01__BV1uW4y1U73H.m4a", "duration": 0.38, "pick": 0},
    {"module": "academy", "event": "arsenal.facility_sci_complete", "output": "arsenal/facility_sci_complete_dry_1", "source": "aca/items/ui_mechanical/aca_sci_fi_buttons_hq__BV1gU4y1w7y8.m4a", "duration": 0.82, "pick": 0},
    {"module": "academy", "event": "arsenal.facility_mag_boot", "output": "arsenal/facility_mag_boot_dry_1", "source": "aca/items/ui_mechanical/aca_sci_fi_ui_interaction__BV1WR4y1y7uN.m4a", "duration": 0.64, "pick": 1},
    {"module": "academy", "event": "arsenal.facility_mag_chant_pulse", "output": "arsenal/facility_mag_chant_pulse_dry_1", "source": "aca/skills/combat_impact/aca_magic_arcane_forces__BV1B64y167Xb.m4a", "duration": 0.54, "pick": 0},
    {"module": "academy", "event": "arsenal.facility_mag_complete", "output": "arsenal/facility_mag_complete_dry_1", "source": "aca/skills/combat_impact/aca_magic_arcane_forces__BV1B64y167Xb.m4a", "duration": 0.96, "pick": 1},
    {"module": "academy", "event": "arsenal.facility_multiblock_lock", "output": "arsenal/facility_multiblock_lock_dry_1", "source": "aca/items/ui_mechanical/aca_button_switches_click_pack__BV1ckqcBPEza.m4a", "duration": 0.64, "pick": 3},
    {"module": "academy", "event": "arsenal.gacha_coin_lever", "output": "arsenal/gacha_coin_lever_dry_1", "source": "aca/items/ui_mechanical/aca_industrial_robot_motion__BV12v4y157Ef.m4a", "duration": 0.58, "pick": 0},
    {"module": "academy", "event": "arsenal.gacha_capsule_spin", "output": "arsenal/gacha_capsule_spin_dry_1", "source": "aca/items/ui_mechanical/aca_sci_fi_ui_interaction__BV1WR4y1y7uN.m4a", "duration": 0.44, "pick": 2},
    {"module": "academy", "event": "arsenal.gacha_reveal_standard", "output": "arsenal/gacha_reveal_standard_dry_1", "source": "aca/items/ui_mechanical/aca_sci_fi_buttons_hq__BV1gU4y1w7y8.m4a", "duration": 0.64, "pick": 1},
    {"module": "academy", "event": "arsenal.gacha_reveal_jackpot", "output": "arsenal/gacha_reveal_jackpot_dry_1", "source": "aca/items/ui_mechanical/aca_sci_fi_buttons_hq__BV1gU4y1w7y8.m4a", "duration": 1.08, "pick": 0},
    {"module": "aca_omnitrix", "event": "latch", "output": "latch_dry_1", "source": "other/omnitrix/ben10_transform_dehenshin_aliens__BV1sB4J6AEw9.m4a", "duration": 0.30, "pick": 0},
    {"module": "aca_omnitrix", "event": "select", "output": "select_dry_1", "source": "other/omnitrix/ben10_omnitrix_simulator_sfx__BV13V41117S8.m4a", "duration": 0.34, "pick": 1},
    {"module": "aca_omnitrix", "event": "classic_shift", "output": "classic_shift_dry_1", "source": "other/omnitrix/ben10_omnitrix_simulator_sfx__BV13V41117S8.m4a", "duration": 1.05, "pick": 0},
    {"module": "aca_omnitrix", "event": "x_shift", "output": "x_shift_dry_1", "source": "other/omnitrix/ben10_omnitrix_simulator_sfx__BV13V41117S8.m4a", "duration": 1.12, "pick": 2},
    {"module": "aca_omnitrix", "event": "carni_shift", "output": "carni_shift_dry_1", "source": "other/omnitrix/ben10_omnitrix_simulator_sfx__BV13V41117S8.m4a", "duration": 0.98, "pick": 3},
    {"module": "aca_omnitrix", "event": "restore", "output": "restore_dry_1", "source": "other/omnitrix/ben10_transform_dehenshin_aliens__BV1sB4J6AEw9.m4a", "duration": 0.68, "pick": 1},
    {"module": "aca_omnitrix", "event": "power", "output": "power_dry_1", "source": "other/omnitrix/ben10_omnitrix_simulator_sfx__BV13V41117S8.m4a", "duration": 0.78, "pick": 4},
    {"module": "aca_omnitrix", "event": "failsafe", "output": "failsafe_dry_1", "source": "other/omnitrix/ben10_omnitrix_simulator_sfx__BV13V41117S8.m4a", "duration": 0.58, "pick": 5},
    {"module": "aca_infinity", "event": "gauntlet_equip", "output": "gauntlet_equip_dry_1", "source": "other/infinity/infinity_gauntlet_all_gems__BV1c4411v7u1.m4a", "duration": 0.62, "pick": 0},
    {"module": "aca_infinity", "event": "stone_socket", "output": "stone_socket_dry_1", "source": "other/infinity/infinity_gauntlet_all_gems__BV1c4411v7u1.m4a", "duration": 0.52, "pick": 1},
    {"module": "aca_infinity", "event": "space_warp", "output": "space_warp_dry_1", "source": "other/infinity/infinity_thanos_collects_stones__BV1zP4y1L729.m4a", "duration": 0.88, "pick": 0},
    {"module": "aca_infinity", "event": "time_dome", "output": "time_dome_dry_1", "source": "other/infinity/infinity_gauntlet_all_gems__BV1c4411v7u1.m4a", "duration": 0.96, "pick": 3},
    {"module": "aca_infinity", "event": "power_smash", "output": "power_smash_dry_1", "source": "other/infinity/infinity_thanos_collects_stones__BV1zP4y1L729.m4a", "duration": 0.72, "pick": 1},
    {"module": "aca_infinity", "event": "snap", "output": "snap_dry_1", "source": "other/infinity/infinity_gauntlet_all_gems__BV1c4411v7u1.m4a", "duration": 0.78, "pick": 4},
    {"module": "acamech", "event": "deploy", "output": "deploy_dry_1", "source": "aca/items/ui_mechanical/aca_industrial_robot_motion__BV12v4y157Ef.m4a", "duration": 0.98, "pick": 0},
    {"module": "acamech", "event": "step", "output": "step_dry_1", "source": "aca/items/ui_mechanical/aca_industrial_robot_motion__BV12v4y157Ef.m4a", "duration": 0.44, "pick": 1},
    {"module": "acamech", "event": "land", "output": "land_dry_1", "source": "aca/items/ui_mechanical/aca_industrial_robot_motion__BV12v4y157Ef.m4a", "duration": 0.78, "pick": 2},
    {"module": "acamech", "event": "charge", "output": "charge_dry_1", "source": "aca/items/ui_mechanical/aca_industrial_robot_motion__BV12v4y157Ef.m4a", "duration": 0.68, "pick": 3},
    {"module": "acamech", "event": "servo_extend", "output": "servo_extend_dry_1", "source": "aca/items/ui_mechanical/aca_industrial_robot_motion__BV12v4y157Ef.m4a", "duration": 0.54, "pick": 4},
    {"module": "acamech", "event": "servo_retract", "output": "servo_retract_dry_1", "source": "aca/items/ui_mechanical/aca_industrial_robot_motion__BV12v4y157Ef.m4a", "duration": 0.54, "pick": 5},
    {"module": "acamech", "event": "hydraulic_punch", "output": "hydraulic_punch_dry_1", "source": "aca/skills/combat_impact/aca_battle_explosion_pack__BV12W4y1g719.m4a", "duration": 0.54, "pick": 2},
    {"module": "acamech", "event": "pulse_fire", "output": "pulse_fire_dry_1", "source": "aca/skills/energy/aca_energy_tech_cannons__BV1pE411R7UV.m4a", "duration": 0.40, "pick": 0},
]


def run(command: list[str]) -> subprocess.CompletedProcess[str]:
    return subprocess.run(command, text=True, capture_output=True, check=False)


def media_duration(path: Path) -> float:
    result = run([
        str(FFPROBE), "-v", "error", "-show_entries", "format=duration",
        "-of", "default=noprint_wrappers=1:nokey=1", str(path)
    ])
    if result.returncode != 0:
        raise RuntimeError(result.stderr.strip())
    return float(result.stdout.strip())


def non_silent_intervals(path: Path) -> list[tuple[float, float]]:
    duration = media_duration(path)
    result = run([
        str(FFMPEG), "-hide_banner", "-nostats", "-i", str(path),
        "-af", "silencedetect=noise=-35dB:d=0.12", "-f", "null", "-"
    ])
    text = result.stderr
    silences: list[tuple[float, float]] = []
    pending_start: float | None = None
    for line in text.splitlines():
        start_match = re.search(r"silence_start:\s*(-?[0-9.]+)", line)
        end_match = re.search(r"silence_end:\s*(-?[0-9.]+)", line)
        if start_match:
            pending_start = max(0.0, float(start_match.group(1)))
        if end_match and pending_start is not None:
            silences.append((pending_start, min(duration, float(end_match.group(1)))))
            pending_start = None
    if pending_start is not None:
        silences.append((pending_start, duration))
    intervals: list[tuple[float, float]] = []
    cursor = 0.0
    for start, end in silences:
        if start - cursor > 0.08:
            intervals.append((cursor, min(start, duration)))
        cursor = max(cursor, min(end, duration))
    if duration - cursor > 0.08:
        intervals.append((cursor, duration))
    return intervals or [(0.0, duration)]


def choose_segments(
    intervals: list[tuple[float, float]], duration: float, pick: int, label: str
) -> list[tuple[float, float]]:
    usable = [item for item in intervals if item[1] - item[0] >= min(duration, 0.25)]
    pool = sorted(usable or intervals, key=lambda item: item[1] - item[0], reverse=True)
    digest = hashlib.sha256(f"{label}:{pick}".encode()).digest()
    seeded = int.from_bytes(digest[:4], "big") / 0xFFFFFFFF
    fractions = [seeded, 0.10, 0.30, 0.50, 0.70, 0.90, 0.02, 0.98]
    candidates: list[tuple[float, float]] = []
    seen: set[tuple[int, int]] = set()
    rotated = pool[pick % len(pool):] + pool[:pick % len(pool)]
    for start0, end0 in rotated:
        length = min(duration, end0 - start0)
        extra = max(0.0, (end0 - start0) - length)
        for fraction in fractions:
            start = start0 + extra * fraction
            key = (round(start * 100), round(length * 100))
            if key not in seen:
                seen.add(key)
                candidates.append((start, length))
    return candidates


def verify_ogg(path: Path) -> dict[str, Any]:
    result = run([
        str(FFPROBE), "-v", "error", "-show_entries",
        "format=duration,size:stream=codec_name,channels,sample_rate",
        "-of", "json", str(path)
    ])
    if result.returncode != 0:
        raise RuntimeError(f"ffprobe failed: {result.stderr.strip()}")
    info = json.loads(result.stdout)
    stream = info["streams"][0]
    fmt = info["format"]
    duration = float(fmt["duration"])
    size = int(fmt["size"])
    if stream.get("channels") != 1 or int(stream.get("sample_rate", 0)) != 44100:
        raise RuntimeError(f"unexpected stream: {stream}")
    if size > 150 * 1024:
        raise RuntimeError(f"output too large: {size} bytes")
    decode = run([str(FFMPEG), "-v", "error", "-i", str(path), "-f", "null", "-"])
    if decode.returncode != 0:
        raise RuntimeError(f"decode failed: {decode.stderr.strip()}")
    volume = run([
        str(FFMPEG), "-hide_banner", "-nostats", "-i", str(path),
        "-af", "volumedetect", "-f", "null", "-"
    ])
    mean_match = re.search(r"mean_volume:\s*(-?[0-9.]+) dB", volume.stderr)
    peak_match = re.search(r"max_volume:\s*(-?[0-9.]+) dB", volume.stderr)
    if not mean_match or not peak_match:
        raise RuntimeError("volumedetect did not report levels")
    mean_volume = float(mean_match.group(1))
    peak_volume = float(peak_match.group(1))
    if mean_volume < -32.0:
        raise RuntimeError(f"output is effectively silent: mean {mean_volume} dB")
    if peak_volume > -1.5:
        raise RuntimeError(f"output peak too hot: {peak_volume} dB")
    return {
        "duration": duration,
        "size": size,
        "codec": stream.get("codec_name"),
        "mean_volume": mean_volume,
        "peak_volume": peak_volume,
    }


def extract(
    target: dict[str, Any], dry_run: bool, force: bool
) -> tuple[Path, float, float, str]:
    source = FETCH_SOURCES / target["source"]
    if not source.exists():
        raise FileNotFoundError(source)
    intervals = non_silent_intervals(source)
    candidates = choose_segments(
        intervals, float(target["duration"]), int(target["pick"]), target["output"]
    )
    module = MODULES[target["module"]]
    output = module["assets"] / "sounds" / f"{target['output']}.ogg"
    if dry_run:
        start, duration = candidates[0]
        return output, start, duration, "dry-run"
    output.parent.mkdir(parents=True, exist_ok=True)
    if output.exists() and not force:
        try:
            stats = verify_ogg(output)
            return output, candidates[0][0], candidates[0][1], f"kept {stats['size'] / 1024:.1f}KB"
        except Exception:
            output.unlink(missing_ok=True)
    last_error: Exception | None = None
    for start, duration in candidates:
        fade_start = max(0.0, duration - 0.04)
        audio_filter = (
            "highpass=f=24,dynaudnorm=f=150:g=5:p=0.82:m=30,"
            "alimiter=limit=0.55:level=disabled,volume=-2.0dB,"
            f"atrim=duration={duration:.3f},asetpts=PTS-STARTPTS,"
            f"afade=t=in:st=0:d=0.006,afade=t=out:st={fade_start:.3f}:d=0.040"
        )
        result = run([
            str(FFMPEG), "-y", "-v", "error", "-ss", f"{start:.3f}", "-t", f"{duration:.3f}",
            "-i", str(source), "-af", audio_filter, "-ac", "1", "-ar", "44100",
            "-c:a", "libvorbis", "-q:a", "4", str(output)
        ])
        if result.returncode != 0:
            last_error = RuntimeError(result.stderr.strip())
            output.unlink(missing_ok=True)
            continue
        try:
            stats = verify_ogg(output)
            return output, start, duration, f"created {stats['size'] / 1024:.1f}KB"
        except Exception as error:
            last_error = error
            output.unlink(missing_ok=True)
    raise RuntimeError(f"no valid non-silent segment found: {last_error}")


def add_variant(target: dict[str, Any], sounds_json_path: Path) -> None:
    data = json.loads(sounds_json_path.read_text(encoding="utf-8"))
    event = data[target["event"]]
    sounds = event.setdefault("sounds", [])
    namespace = MODULES[target["module"]]["namespace"]
    resource = f"{namespace}:{target['output']}"
    existing = [entry.get("name") if isinstance(entry, dict) else entry for entry in sounds]
    if resource in existing:
        return
    if sounds and all(isinstance(entry, dict) for entry in sounds):
        template = dict(sounds[0])
        template.pop("pitch", None)
        template["name"] = resource
        sounds.append(template)
    else:
        sounds.append(resource)
    sounds_json_path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def revert_variant(target: dict[str, Any], record: dict[str, Any]) -> str:
    """Remove an appended blind-cut variant from sounds.json and quarantine its OGG."""
    module = MODULES[target["module"]]
    sounds_json_path = module["assets"] / "sounds.json"
    data = json.loads(sounds_json_path.read_text(encoding="utf-8"))
    event = data[target["event"]]
    resource = f"{module['namespace']}:{target['output']}"
    sounds = event.get("sounds", [])
    kept = [
        entry for entry in sounds
        if (entry.get("name") if isinstance(entry, dict) else entry) != resource
    ]
    changed = len(kept) != len(sounds)
    if changed:
        event["sounds"] = kept
        sounds_json_path.write_text(
            json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
    ogg = module["assets"] / "sounds" / f"{target['output']}.ogg"
    if ogg.exists():
        destination = QUARANTINE / target["module"] / ogg.name
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.move(str(ogg), str(destination))
        record["quarantined_ogg"] = str(destination)
    return "reverted" if changed else "already-clean"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--force", action="store_true")
    parser.add_argument("--revert", action="store_true")
    args = parser.parse_args()

    if args.revert:
        QUARANTINE.mkdir(parents=True, exist_ok=True)
        records: list[dict[str, Any]] = []
        for target in TARGETS:
            record = dict(target)
            record["result"] = revert_variant(target, record)
            records.append(record)
            print(f"{target['module']:12s} {target['event']:38s} {record['result']}")
        manifest = QUARANTINE / "quarantine_manifest.json"
        manifest.write_text(
            json.dumps(records, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
        print(f"\nReverted/quarantined {len(records)} blind-cut variants -> {QUARANTINE}")
        return 0

    stats: dict[str, tuple[int, int]] = {}
    for target in TARGETS:
        module_dir = MODULES[target["module"]]["assets"]
        output, start, duration, message = extract(target, args.dry_run, args.force)
        print(f"{target['module']:12s} {target['event']:38s} {start:7.2f}s +{duration:4.2f}s -> {output.relative_to(REPO_SOURCE)} [{message}]")
        if not args.dry_run:
            add_variant(target, module_dir / "sounds.json")
            created, total = stats.get(target["module"], (0, 0))
            if message.startswith("created"):
                created += 1
            total += 1
            stats[target["module"]] = (created, total)

    if not args.dry_run:
        print("\nSummary")
        for module, (created, total) in sorted(stats.items()):
            print(f"  {module}: {total} variants wired, {created} newly extracted")
        print(f"  targets: {len(TARGETS)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

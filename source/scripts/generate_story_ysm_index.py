#!/usr/bin/env python3
"""Index appearance assets (SHA-256 digests) for ACA Story YSM releases (v20 / v18.5.1)."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile

RESOURCES = Path(__file__).resolve().parents[1] / "src/hum/resources/assets/acabiohum"
RELEASE_TARGETS = {
    "v20": ("v20", "story_ysm_v20.json"),
    "v18.5.1": ("v18.5.1", "story_ysm_v1851.json"),
    "v1851": ("v18.5.1", "story_ysm_v1851.json"),
}
RELEASE_LAYOUTS = (
    ("models/main.json", "textures/default.png"),
    ("main.json", "default.png"),
)


def detect_version(pack: Path, explicit: str | None) -> tuple[str, Path]:
    if explicit:
        ver, fname = RELEASE_TARGETS[explicit]
        return ver, RESOURCES / fname
    low = pack.name.lower()
    if "v20" in low:
        ver, fname = RELEASE_TARGETS["v20"]
    else:
        ver, fname = RELEASE_TARGETS["v18.5.1"]
    return ver, RESOURCES / fname


def read_role_pair_from_zip(zf: ZipFile, role: str) -> tuple[bytes, bytes] | None:
    names = set(zf.namelist())
    for m_rel, t_rel in RELEASE_LAYOUTS:
        # Support either multi-role archive (<role>/models/main.json) or single-role archive (models/main.json)
        for prefix in (f"{role}/", ""):
            mp, tp = prefix + m_rel, prefix + t_rel
            if mp in names and tp in names:
                if prefix == "":
                    # Confirm single-role archive only when requested explicitly or ysm.json matches
                    return zf.read(mp), zf.read(tp)
                return zf.read(mp), zf.read(tp)
    return None


def read_role_pair_from_dir(root: Path, role: str) -> tuple[bytes, bytes] | None:
    for base in (root / role, root if root.name == role else None):
        if base is None or not base.is_dir():
            continue
        for m_rel, t_rel in RELEASE_LAYOUTS:
            mp, tp = base / m_rel, base / t_rel
            if mp.is_file() and tp.is_file():
                return mp.read_bytes(), tp.read_bytes()
    return None


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pack", type=Path, help="Story YSM archive (.zip) or package directory")
    parser.add_argument(
        "--version",
        choices=sorted(RELEASE_TARGETS.keys()),
        help="Target index generation (auto-detected from filename if omitted)",
    )
    parser.add_argument("--roles", nargs="+", help="Restrict indexing to specific ACA character IDs")
    parser.add_argument(
        "--merge",
        action="store_true",
        help="Merge indexed roles into existing target JSON instead of replacing all entries",
    )
    parser.add_argument("--output", type=Path, help="Optional custom output JSON path")
    args = parser.parse_args()

    profiles = {entry["id"] for entry in json.loads((RESOURCES / "characters.json").read_text(encoding="utf-8"))}
    roles = set(args.roles) if args.roles else profiles
    if missing := roles - profiles:
        parser.error(f"Unknown ACA roles: {', '.join(sorted(missing))}")

    version_label, default_target = detect_version(args.pack, args.version)
    target = args.output or default_target

    existing_models: dict[str, dict[str, str]] = {}
    if args.merge and target.is_file():
        loaded = json.loads(target.read_text(encoding="utf-8"))
        existing_models.update(loaded.get("models", {}))

    indexed: dict[str, dict[str, str]] = {}
    if args.pack.is_dir():
        for role in sorted(roles):
            pair = read_role_pair_from_dir(args.pack, role)
            if pair is None:
                if args.roles:
                    parser.error(f"Missing model/texture files for requested role '{role}' in {args.pack}")
                continue
            indexed[role] = {
                "model": hashlib.sha256(pair[0]).hexdigest(),
                "texture": hashlib.sha256(pair[1]).hexdigest(),
            }
    else:
        with ZipFile(args.pack) as zf:
            single_role_allowed = len(roles) == 1
            names = set(zf.namelist())
            for role in sorted(roles):
                pair = None
                for m_rel, t_rel in RELEASE_LAYOUTS:
                    mp, tp = f"{role}/{m_rel}", f"{role}/{t_rel}"
                    if mp in names and tp in names:
                        pair = (zf.read(mp), zf.read(tp))
                        break
                if pair is None and single_role_allowed:
                    for m_rel, t_rel in RELEASE_LAYOUTS:
                        if m_rel in names and t_rel in names:
                            pair = (zf.read(m_rel), zf.read(t_rel))
                            break
                if pair is None:
                    if args.roles:
                        parser.error(f"Missing model/texture entries for requested role '{role}' in {args.pack}")
                    continue
                indexed[role] = {
                    "model": hashlib.sha256(pair[0]).hexdigest(),
                    "texture": hashlib.sha256(pair[1]).hexdigest(),
                }

    merged = dict(existing_models)
    merged.update(indexed)
    ordered = {k: merged[k] for k in sorted(merged)}
    target.write_text(json.dumps({"version": version_label, "models": ordered}, indent=2) + "\n", encoding="utf-8")
    print(f"{len(indexed)} role(s) updated ({len(ordered)} total) in {target} [version={version_label}]")


if __name__ == "__main__":
    main()

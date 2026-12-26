#!/usr/bin/env python3
"""Build or refresh the canonical bundled Story YSM v36 archive and SHA-256 index."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

RESOURCES = Path(__file__).resolve().parents[1] / "src/hum/resources/assets/acabiohum"
DEFAULT_INDEX = RESOURCES / "story_ysm_v36.json"
DEFAULT_BUNDLE = RESOURCES / "story_ysm_v36.zip"
FIXED_DT = (1980, 1, 1, 0, 0, 0)


def collect_role_zips(inputs: list[Path], valid_roles: set[str]) -> dict[str, Path]:
    found: dict[str, Path] = {}
    for item in inputs:
        if item.is_dir():
            candidates = sorted(item.glob("*.zip"))
        elif item.is_file() and item.suffix.lower() == ".zip":
            candidates = [item]
        else:
            raise SystemExit(f"Unsupported input path: {item}")
        for zp in candidates:
            name = zp.name
            for suf in ("_v36_boutique_YSM2.6.zip", ".zip"):
                if name.endswith(suf):
                    cid = name[: -len(suf)]
                    break
            if cid not in valid_roles:
                continue
            if cid in found:
                raise SystemExit(f"Duplicate archive for role '{cid}': {found[cid]} and {zp}")
            found[cid] = zp
    return found


def build_bundle(role_zips: dict[str, Path], bundle_out: Path, index_out: Path) -> None:
    tmp = bundle_out.with_name(f".{bundle_out.name}.tmp")
    models_meta: dict[str, dict[str, str]] = {}
    with ZipFile(tmp, "w", compression=ZIP_DEFLATED, compresslevel=9) as zout:
        for cid in sorted(role_zips):
            zp = role_zips[cid]
            with ZipFile(zp, "r") as zin:
                names = sorted(n for n in zin.namelist() if not n.endswith("/"))
                prefixes = {n.split("/")[0] for n in names if "/" in n}
                if len(prefixes) == 1:
                    old_prefix = next(iter(prefixes)) + "/"
                else:
                    old_prefix = ""
                msha = None
                tsha = None
                has_ysm = False
                for n in names:
                    rel = n[len(old_prefix):] if old_prefix and n.startswith(old_prefix) else n
                    data = zin.read(n)
                    zi = ZipInfo(f"{cid}/{rel}", date_time=FIXED_DT)
                    zi.compress_type = ZIP_DEFLATED
                    zi.external_attr = 0o644 << 16
                    zout.writestr(zi, data, compress_type=ZIP_DEFLATED, compresslevel=9)
                    if rel == "models/main.json":
                        msha = hashlib.sha256(data).hexdigest()
                    elif rel == "textures/default.png":
                        tsha = hashlib.sha256(data).hexdigest()
                    elif rel == "ysm.json":
                        has_ysm = True
                if not (msha and tsha and has_ysm):
                    raise SystemExit(f"Incomplete YSM 2.6 package for role '{cid}' in {zp}")
                models_meta[cid] = {"model": msha, "texture": tsha}
    os.replace(tmp, bundle_out)
    bundle_sha = hashlib.sha256(bundle_out.read_bytes()).hexdigest()
    index_out.write_text(
        json.dumps(
            {
                "version": "v36",
                "bundle": bundle_out.name,
                "bundleSha256": bundle_sha,
                "models": {k: models_meta[k] for k in sorted(models_meta)},
            },
            indent=2,
        )
        + "\n",
        encoding="utf-8",
    )
    print(f"Wrote {bundle_out} ({len(models_meta)} roles, sha256={bundle_sha}) and {index_out}")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("inputs", nargs="+", type=Path, help="Directories or individual YSM 2.6 role zips")
    parser.add_argument("--bundle", type=Path, default=DEFAULT_BUNDLE)
    parser.add_argument("--output", type=Path, default=DEFAULT_INDEX)
    args = parser.parse_args()

    valid_roles = {entry["id"] for entry in json.loads((RESOURCES / "characters.json").read_text(encoding="utf-8"))}
    role_zips = collect_role_zips(args.inputs, valid_roles)
    if missing := sorted(valid_roles - set(role_zips)):
        raise SystemExit(f"Missing roles ({len(missing)}): {', '.join(missing[:20])}")
    build_bundle(role_zips, args.bundle, args.output)


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Generate the original ApexStudio Drive filter/effect pack.

The script writes one JSON payload per item plus a manifest template.
It never invents Drive file ids: every `fileId` in the template is an
obvious placeholder that must be replaced after the real upload.

Run:  python3 packs/drive-studio/generate_drive_pack.py
"""
from __future__ import annotations

import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DIST = ROOT / "dist"
FOLDER_ID = "1mOmFuuGjhd5JOUXsKKe1i33Aa_tj1tys"

FILTERS = [
    {
        "id": "velvet_night",
        "name": "Velvet Night",
        "category": "Cinematic",
        "description": "Deep teal shadows, soft warm highlights and restrained chroma",
        "swatch": "0xFF6A4E86",
        "parameters": {
            "gainR": 1.06, "gainG": 0.97, "gainB": 1.12,
            "offsetR": 0.012, "offsetG": -0.004, "offsetB": 0.022,
            "contrast": 1.18, "saturation": 0.82, "gamma": 1.06,
        },
    },
    {
        "id": "coastal_film",
        "name": "Coastal Film",
        "category": "Film",
        "description": "Cool sea light, lifted black point and gentle film contrast",
        "swatch": "0xFF7FB9B3",
        "parameters": {
            "gainR": 0.94, "gainG": 1.04, "gainB": 1.08,
            "offsetR": 0.035, "offsetG": 0.045, "offsetB": 0.052,
            "contrast": 0.86, "saturation": 0.72, "gamma": 0.98,
        },
    },
    {
        "id": "sunlit_skin",
        "name": "Sunlit Skin",
        "category": "Portrait",
        "description": "Warm daylight skin with clean whites and low contrast",
        "swatch": "0xFFE8B98A",
        "parameters": {
            "gainR": 1.12, "gainG": 1.03, "gainB": 0.93,
            "offsetR": 0.02, "offsetG": 0.012, "offsetB": 0.004,
            "contrast": 0.96, "saturation": 1.04, "gamma": 0.94,
        },
    },
    {
        "id": "steel_rain",
        "name": "Steel Rain",
        "category": "Mood",
        "description": "Cold blue steel, strong contrast and almost no color",
        "swatch": "0xFF75889A",
        "parameters": {
            "gainR": 0.88, "gainG": 0.97, "gainB": 1.12,
            "offsetR": -0.02, "offsetG": -0.01, "offsetB": 0.02,
            "contrast": 1.28, "saturation": 0.38, "gamma": 1.08,
        },
    },
]

EFFECTS = [
    {
        "id": "aurora_glass",
        "name": "Aurora Glass",
        "category": "Light & Color",
        "family": "PRISM",
        "a": 2.0, "b": 0.18, "c": 0.42,
        "tint": [0.18, 0.92, 0.78],
        "animated": True, "speed": 0.8,
    },
    {
        "id": "ember_halo",
        "name": "Ember Halo",
        "category": "Light & Color",
        "family": "HALATION",
        "a": 0.32, "b": 8.5, "c": 0.7,
        "tint": [1.0, 0.58, 0.16],
        "animated": False, "speed": 1.0,
    },
    {
        "id": "violet_scan",
        "name": "Violet Scan",
        "category": "Retro Screen",
        "family": "CRT",
        "a": 160.0, "b": 0.22, "c": 0.14,
        "tint": [0.72, 0.42, 1.0],
        "animated": True, "speed": 1.2,
    },
]


def write_json(path: Path, payload: dict) -> tuple[int, str]:
    data = (json.dumps(payload, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)
    return len(data), hashlib.sha256(data).hexdigest()


def main() -> None:
    DIST.mkdir(parents=True, exist_ok=True)
    manifest_items = []

    for spec in FILTERS:
        profile = {
            "schema": "apexstudio_grade_v1",
            "version": 1,
            "id": spec["id"],
            "name": spec["name"],
            "description": spec["description"],
            "swatchArgb": int(spec["swatch"], 16) - (1 << 32),
            "parameters": spec["parameters"],
        }
        file_name = f"drive_filter_{spec['id']}.json"
        size, digest = write_json(DIST / file_name, profile)
        manifest_items.append({
            "id": spec["id"],
            "name": spec["name"],
            "kind": "filter",
            "category": spec["category"],
            "description": spec["description"],
            "fileId": f"PASTE_DRIVE_FILE_ID_{spec['id'].upper()}",
            "fileName": file_name,
            "sizeBytes": size,
            "sha256": digest,
            "format": "grade_profile_v1",
            "isNew": True,
            "preview": {
                "swatchArgb": profile["swatchArgb"],
                "parameters": spec["parameters"],
            },
        })

    for spec in EFFECTS:
        profile = {
            "schema": "apexstudio_fx_v1",
            "version": 1,
            "id": spec["id"],
            "name": spec["name"],
            "category": spec["category"],
            "family": spec["family"],
            "a": spec["a"],
            "b": spec["b"],
            "c": spec["c"],
            "tint": spec["tint"],
            "animated": spec["animated"],
            "speed": spec["speed"],
        }
        file_name = f"drive_effect_{spec['id']}.json"
        size, digest = write_json(DIST / file_name, profile)
        manifest_items.append({
            "id": spec["id"],
            "name": spec["name"],
            "kind": "effect",
            "category": spec["category"],
            "description": f"{spec['name']} real-time effect for the Effects panel",
            "fileId": f"PASTE_DRIVE_FILE_ID_{spec['id'].upper()}",
            "fileName": file_name,
            "sizeBytes": size,
            "sha256": digest,
            "format": "fx_profile_v1",
            "isNew": True,
            "preview": {
                "family": spec["family"],
                "a": spec["a"],
                "b": spec["b"],
                "c": spec["c"],
                "tint": spec["tint"],
                "animated": spec["animated"],
                "speed": spec["speed"],
            },
        })

    for item in manifest_items:
        assert item["sizeBytes"] <= 1024 * 1024, item["id"]

    manifest = {
        "schema": "apexstudio_drive_v1",
        "version": 1,
        "folderId": FOLDER_ID,
        "updatedAt": "2026-12-23",
        "items": manifest_items,
    }
    write_json(DIST / "apexstudio-drive-manifest.json", manifest)

    print(f"Wrote {len(manifest_items)} item files to {DIST}")
    for item in manifest_items:
        print(f"  {item['fileName']:40s} {item['sizeBytes']:>5d} B  {item['sha256']}")
    print("\nManifest template still has PASTE_DRIVE_FILE_ID_* placeholders.")


if __name__ == "__main__":
    main()

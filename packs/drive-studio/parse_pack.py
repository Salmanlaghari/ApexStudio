#!/usr/bin/env python3
"""Parse the FlowMusic TypeScript shader sources into a flat pack and validate them.

Outputs:
  packs/drive-studio/dist/shaders/<id>.frag   (one fragment shader per item)
  packs/drive-studio/dist/apexstudio-drive-manifest.json  (real Drive IDs only when provided)
"""
from __future__ import annotations

import json
import hashlib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SRC = ROOT / "src"
DIST = ROOT / "dist"

ALLOWED_UNIFORMS = {
    "u_tex", "u_texel", "u_strength", "u_time",
    "u_brightness", "u_contrast", "u_saturation", "u_bypass",
}
MAX_BYTES = 1024 * 1024  # 1 MiB cap


def read(name: str) -> str:
    return (SRC / name).read_text(encoding="utf-8")


def extract_template_literal(text: str, marker: str) -> str:
    """Return the raw template literal contents right after `marker`."""
    i = text.index(marker) + len(marker)
    assert text[i] == "`", f"expected backtick after {marker!r}"
    i += 1
    out = []
    depth = 0
    while i < len(text):
        c = text[i]
        if c == "\\":
            out.append(text[i:i + 2])
            i += 2
            continue
        if c == "$" and i + 1 < len(text) and text[i + 1] == "{":
            depth += 1
            out.append("${")
            i += 2
            continue
        if c == "}" and depth:
            depth -= 1
            out.append("}")
            i += 1
            continue
        if c == "`" and depth == 0:
            break
        out.append(c)
        i += 1
    raw = "".join(out)
    # Decode the JS escape sequences used in the prologue.
    return raw.replace("\\n", "\n").replace("\\`", "`").replace("\\\\", "\\")


def parse_items(name: str, prefix: str) -> list[dict]:
    text = read(name)
    prologue = extract_template_literal(text, "const H = ")
    items = []
    # Uniform arrays: U_BASE = ['u_tex', ...]; U_TIME = ['u_tex', ...];
    arrays = {}
    for m in re.finditer(r"const\s+(\w+)\s*=\s*\[([^\]]*)\];", text):
        arrays[m.group(1)] = re.findall(r"'([^']+)'", m.group(2))
    if re.search(r"\{id:'", text):
        # compact single-line object literals
        pat = re.compile(
            r"\{id:'(?P<id>[^']+)',name:'(?P<name>[^']+)',category:'(?P<category>[^']+)',"
            r"uniforms:(?P<uniforms>\w+),fragmentShader:`(?P<shader>(?:[^`\\]|\\.)*(?:\\.[^`\\]*)*)`\}"
            , re.S)
    else:
        pat = re.compile(
            r"\{\s*id:\s*'(?P<id>[^']+)',\s*\n?\s*name:\s*'(?P<name>[^']+)',\s*\n?\s*"
            r"category:\s*'(?P<category>[^']+)',\s*\n?\s*uniforms:\s*(?P<uniforms>\[[^\]]*\]|\w+),\s*\n?\s*"
            r"fragmentShader:\s*`(?P<shader>(?:[^`\\]|\\.)*(?:\\.[^`\\]*)*)`"
            , re.S)
    for m in pat.finditer(text):
        uni = m.group("uniforms").strip()
        if uni.startswith("["):
            uniforms = re.findall(r"'([^']+)'", uni)
        else:
            uniforms = arrays.get(uni, [])
        body = m.group("shader").replace("\\`", "`").replace("\\\\", "\\")
        shader = body.replace("${H}", prologue)
        items.append({
            "id": m.group("id"),
            "name": m.group("name"),
            "category": m.group("category"),
            "uniforms": uniforms,
            "fragmentShader": shader,
        })
    return items


def parse_effects() -> list[dict]:
    return parse_items("effects-batch-01.ts", "EFFECTS_BATCH_01")


def parse_filters() -> list[dict]:
    out = []
    for i in range(1, 7):
        name = f"shaders-batch-{i:02d}.ts"
        items = parse_items(name, f"BATCH_{i:02d}_FILTERS")
        print(f"  {name}: {len(items)} filters")
        out.extend(items)
    return out


def parse_shaders_ts() -> list[dict]:
    text = read("shaders.ts")
    prologue = extract_template_literal(text, "const COMMON_UNIFORMS = ")
    items = []
    pat = re.compile(
        r"\{\s*id:\s*'(?P<id>[^']+)',\s*\n?\s*name:\s*'(?P<name>[^']+)',\s*\n?\s*"
        r"uniforms:\s*\[(?P<uniforms>[^\]]*)\],\s*\n?\s*fragmentShader:\s*`(?P<shader>(?:[^`\\]|\\.)*(?:\\.[^`\\]*)*)`",
        re.S,
    )
    for m in pat.finditer(text):
        shader = m.group("shader").replace("${COMMON_UNIFORMS}", prologue)
        items.append({
            "id": m.group("id"),
            "name": m.group("name"),
            "category": "core",
            "uniforms": re.findall(r"'([^']+)'", m.group("uniforms")),
            "fragmentShader": shader,
        })
    print(f"  shaders.ts: {len(items)} core filters")
    return items


def parse_settings() -> list[dict]:
    text = read("filter-library-settings.ts")
    block = text[text.index("export const FILTER_SETTINGS"):text.index("export interface SettingsValues")]
    out = []
    for m in re.finditer(r"\{\s*id:\s*'([^']+)'", block):
        out.append(m.group(1))
    return out


def validate(item: dict) -> list[str]:
    errs = []
    s = item["fragmentShader"]
    if "gl_FragColor" not in s:
        errs.append("missing gl_FragColor")
    if "v_uv" not in s:
        errs.append("missing v_uv")
    if "void main()" not in s:
        errs.append("missing main")
    if re.search(r"TODO|placeholder|\.\.\.", s):
        errs.append("placeholder text")
    for name in re.findall(r"uniform\s+\w+\s+(u_\w+)\s*;", s):
        if name not in ALLOWED_UNIFORMS:
            errs.append(f"disallowed uniform {name}")
    # brace balance
    if s.count("{") != s.count("}"):
        errs.append("unbalanced braces")
    if s.count("(") != s.count(")"):
        errs.append("unbalanced parens")
    b = len(s.encode("utf-8"))
    if b > MAX_BYTES:
        errs.append(f"too large ({b})")
    if not (100 <= b <= 1_048_576):
        errs.append(f"suspicious size {b}")
    return errs


def main() -> int:
    print("Parsing:")
    filters = parse_filters()
    effects = parse_effects()
    print(f"  effects-batch-01.ts: {len(effects)} effects")
    core = parse_shaders_ts()
    settings = parse_settings()
    print(f"  filter-library-settings.ts: {len(settings)} settings")

    all_items = filters + effects
    ids = [i["id"] for i in all_items]
    dupes = sorted({x for x in ids if ids.count(x) > 1})
    bad = []
    for item in all_items:
        errs = validate(item)
        if errs:
            bad.append((item["id"], errs))

    print()
    print(f"Filters: {len(filters)}  Effects: {len(effects)}  Total: {len(all_items)}  Core: {len(core)}  Settings: {len(settings)}")
    print(f"Unique ids: {len(set(ids))}  Duplicates: {dupes}")
    sizes = [len(i["fragmentShader"].encode()) for i in all_items]
    print(f"Bytes min={min(sizes)} max={max(sizes)} avg={sum(sizes)//len(sizes)}")
    cats = {}
    for i in all_items:
        cats[i["category"]] = cats.get(i["category"], 0) + 1
    print(f"Categories: {len(cats)}")
    for c in sorted(cats):
        print(f"  {c}: {cats[c]}")
    print(f"Invalid items: {len(bad)}")
    for b in bad[:20]:
        print("  BAD", b)

    DIST.mkdir(parents=True, exist_ok=True)
    sdir = DIST / "shaders"
    sdir.mkdir(parents=True, exist_ok=True)
    for old in sdir.glob("*.frag"):
        old.unlink()
    manifest_items = []
    for item in all_items:
        fname = f"{item['id']}.frag"
        (sdir / fname).write_text(item["fragmentShader"], encoding="utf-8")
        manifest_items.append({
            "id": item["id"],
            "name": item["name"],
            "category": item["category"],
            "kind": "effect" if item["id"].startswith("fx_") else "filter",
            "isAnimated": item["id"].startswith("fx_"),
            "uniforms": item["uniforms"],
            "byteSize": len(item["fragmentShader"].encode()),
            "file": fname,
            "driveFileId": "",
        })
    for item in core:
        fname = f"{item['id']}.frag"
        (sdir / fname).write_text(item["fragmentShader"], encoding="utf-8")
        manifest_items.append({
            "id": item["id"],
            "name": item["name"],
            "category": item["category"],
            "kind": "filter",
            "isAnimated": False,
            "uniforms": item["uniforms"],
            "byteSize": len(item["fragmentShader"].encode()),
            "file": fname,
            "driveFileId": "",
        })
    report = {
        "schema": "apexstudio_shader_pack_v1",
        "filterCount": len(filters) + len(core),
        "effectCount": len(effects),
        "totalCount": len(filters) + len(effects) + len(core),
        "duplicateIds": dupes,
        "bytes": {"min": min(sizes), "max": max(sizes)},
        "generatedFrom": [f"shaders-batch-{i:02d}.ts" for i in range(1, 7)] + ["effects-batch-01.ts", "shaders.ts"],
    }
    (DIST / "pack-report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    (DIST / "shader-index.json").write_text(json.dumps({"settings": settings, "items": manifest_items}, indent=2), encoding="utf-8")

    # Shader files are served from GitHub raw (public repo). The manifest stays on Drive.
    ref = "main"
    if "--ref" in sys.argv:
        ref = sys.argv[sys.argv.index("--ref") + 1]
    if not re.fullmatch(r"[A-Za-z0-9._/-]+", ref):
        raise SystemExit(f"Invalid git ref: {ref!r}")
    repo = "Salmanlaghari/ApexStudio"
    raw_base = f"https://raw.githubusercontent.com/{repo}/{ref}/packs/drive-studio/dist/shaders/"
    # Stable manifest order: FlowMusic filters, FlowMusic effects, core shaders.
    ordered = ([i for i in manifest_items if i["kind"] == "filter" and i["category"] != "core"] +
               [i for i in manifest_items if i["kind"] == "effect"] +
               [i for i in manifest_items if i["kind"] == "filter" and i["category"] == "core"])
    rows = []
    final_items = []
    for item in ordered:
        fname = item["file"]
        digest = hashlib.sha256((sdir / fname).read_bytes()).hexdigest()
        final_items.append({
            "id": item["id"],
            "name": item["name"],
            "kind": item["kind"],
            "category": item["category"],
            "description": f"{item['name']} - original ApexStudio GLSL {'effect' if item['kind'] == 'effect' else 'filter'}",
            "format": "glsl_shader_v1",
            "fileName": fname,
            "url": raw_base + fname,
            "sizeBytes": item["byteSize"],
            "sha256": digest,
            "isNew": True,
            "isAnimated": item["isAnimated"],
            "uniforms": item["uniforms"],
        })
        rows.append((fname, item["byteSize"], digest))
    manifest = {
        "schema": "apexstudio_drive_v1",
        "version": 1,
        "folderId": "1mOmFuuGjhd5JOUXsKKe1i33Aa_tj1tys",
        "source": "github_raw",
        "rawBaseUrl": raw_base,
        "updatedAt": "2026-12-23",
        "items": final_items,
    }
    (DIST / "apexstudio-drive-manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")

    lines = [
        "# Shader source + manifest upload",
        "",
        "Shader files are served from GitHub raw (repo is public):",
        f"`{raw_base}<file>.frag`",
        "",
        f"Manifest items: {len(final_items)} (all with raw URLs).",
        "",
        "Upload only ONE file to the Drive folder ApexStudio Filters Effects",
        "(`1mOmFuuGjhd5JOUXsKKe1i33Aa_tj1tys`):",
        "`dist/apexstudio-drive-manifest.json`.",
        "",
        "Then set its real Drive file id in `gradle.properties` as",
        "`APEX_DRIVE_MANIFEST_ID=<REAL_ID>` (or `APEX_DRIVE_MANIFEST_URL`).",
        "",
        "URL ref: default is `main` (works after the PR is merged). Before merge,",
        "regenerate with `python3 packs/drive-studio/parse_pack.py --ref <branch>`",
        "or use the branch name in `rawBaseUrl`.",
        "",
        "| # | File | Bytes | SHA-256 |",
        "|---|------|-------|---------|",
    ]
    for idx, (fname, size, digest) in enumerate(rows, 1):
        lines.append(f"| {idx} | {fname} | {size} | `{digest}` |")
    (DIST / "UPLOAD-LIST.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Wrote {len(list(sdir.glob('*.frag')))} .frag files to {sdir}")
    print(f"Manifest items: {len(final_items)}  raw base: {raw_base}")
    return 0 if not dupes and not bad else 1


if __name__ == "__main__":
    sys.exit(main())

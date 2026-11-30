#!/usr/bin/env python3
"""Validate Bob's Bunny 3D GLB rigging, secondary bones, PBR materials, and clips."""
from __future__ import annotations

import argparse
import json
import struct
import sys
from pathlib import Path

REQUIRED_CORE_BONES = {"pelvis", "spine_1", "chest", "neck", "head"}
SECONDARY_BONE_HINTS = ("scarf", "ear", "tail", "cape", "fin", "cable", "visor", "wing")
RECOMMENDED_CLIPS = {"idle", "run", "jump", "dash", "hit"}


def read_glb_json(glb_path: Path) -> dict:
    raw = glb_path.read_bytes()
    if len(raw) < 20:
        raise ValueError("File too small to be a valid GLB")
    magic, version, total_len, chunk_len, chunk_type = struct.unpack("<4sIIII", raw[:20])
    if magic != b"glTF" or version != 2:
        raise ValueError(f"Unsupported GLB header: magic={magic!r}, version={version}")
    if total_len != len(raw) or chunk_type != 0x4E4F534A:  # 'JSON'
        raise ValueError("Invalid GLB JSON chunk header or truncated file")
    json_bytes = raw[20 : 20 + chunk_len].rstrip(b" \x00")
    return json.loads(json_bytes.decode("utf-8"))


def normalize_name(name: str) -> str:
    return name.strip().lower().replace("-", "_").replace(" ", "_")


def validate_one_glb(glb_path: Path, require_secondary: bool = True) -> list[str]:
    errors: list[str] = []
    try:
        gltf = read_glb_json(glb_path)
    except Exception as exc:
        return [f"GLB parse error: {exc}"]

    nodes = gltf.get("nodes") or []
    skins = gltf.get("skins") or []
    materials = gltf.get("materials") or []
    animations = gltf.get("animations") or []

    node_names = {normalize_name(n.get("name", "")) for n in nodes if n.get("name")}
    missing_core = [b for b in REQUIRED_CORE_BONES if not any(b in n for n in node_names)]
    if missing_core:
        errors.append(f"Missing core bone groups: {missing_core}")

    if not skins:
        errors.append("No glTF skin/skeleton found on rigged character")

    if require_secondary:
        has_secondary = any(
            hint in n for n in node_names for hint in SECONDARY_BONE_HINTS
        )
        if not has_secondary:
            errors.append("Missing secondary motion bones (scarf/ear/tail/cape/fin/visor)")

    if not materials:
        errors.append("No PBR materials defined")
    else:
        has_pbr_variation = False
        for mat in materials:
            pbr = mat.get("pbrMetallicRoughness") or {}
            rough = pbr.get("roughnessFactor", 1.0)
            metal = pbr.get("metallicFactor", 0.0)
            has_tex = (
                bool(pbr.get("baseColorTexture"))
                or bool(mat.get("normalTexture"))
                or bool(mat.get("emissiveTexture"))
            )
            if has_tex or (0.05 <= rough <= 0.95) or (metal > 0.0):
                has_pbr_variation = True
        if not has_pbr_variation:
            errors.append("Materials look uncalibrated (flat default roughness=1.0, metallic=0.0, no textures)")

    clip_names = {normalize_name(a.get("name", "")) for a in animations if a.get("name")}
    if not animations:
        errors.append("No animation clips embedded in GLB")
    else:
        missing_clips = [c for c in RECOMMENDED_CLIPS if not any(c in clip for clip in clip_names)]
        if missing_clips:
            errors.append(f"Missing recommended animation clips: {missing_clips}")

    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate Bob's Bunny 3D GLB assets.")
    parser.add_argument("asset_dir", type=Path, help="Directory containing character .glb files")
    parser.add_argument("--no-secondary-check", action="store_true", help="Skip secondary bone check for props")
    args = parser.parse_args()

    if not args.asset_dir.is_dir():
        print(f"[ERROR] Directory not found: {args.asset_dir}", file=sys.stderr)
        return 2

    glb_files = sorted(args.asset_dir.rglob("*.glb"))
    if not glb_files:
        print(f"[WARN] No .glb files found under {args.asset_dir}")
        return 1

    failures = 0
    for glb in glb_files:
        issues = validate_one_glb(glb, require_secondary=not args.no_secondary_check)
        if issues:
            failures += 1
            print(f"[FAIL] {glb.name}:")
            for item in issues:
                print(f"  - {item}")
        else:
            print(f"[PASS] {glb.name}")

    print(f"\nSummary: {len(glb_files) - failures}/{len(glb_files)} GLBs passed hero-parity validation.")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())

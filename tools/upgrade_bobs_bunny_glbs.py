#!/usr/bin/env python3
"""Upgrade Bob's Bunny 3D GLBs to Kai-Jax hero parity: skeleton, secondary bones, and PBR calibration."""
from __future__ import annotations

import argparse
import json
import struct
import subprocess
import sys
from pathlib import Path

ARCHETYPE_SECONDARY_BONES: dict[str, list[tuple[str, str, list[float]]]] = {
    "bobs": [
        ("ear_l", "head", [-0.12, 0.24, 0.0]),
        ("ear_r", "head", [0.12, 0.24, 0.0]),
        ("scarf_01", "neck", [0.0, -0.04, -0.16]),
        ("scarf_02", "scarf_01", [0.0, -0.06, -0.22]),
    ],
    "golden24k": [
        ("ear_l", "head", [-0.12, 0.24, 0.0]),
        ("ear_r", "head", [0.12, 0.24, 0.0]),
        ("scarf_01", "neck", [0.0, -0.04, -0.16]),
        ("scarf_02", "scarf_01", [0.0, -0.06, -0.22]),
    ],
    "brick": [
        ("tail_01", "pelvis", [0.0, 0.02, -0.24]),
        ("visor_rig", "head", [0.0, 0.06, 0.14]),
    ],
    "roxy": [
        ("ear_l", "head", [-0.11, 0.22, -0.02]),
        ("ear_r", "head", [0.11, 0.22, -0.02]),
        ("tail_01", "pelvis", [0.0, 0.04, -0.22]),
    ],
    "drone": [
        ("fin_l", "chest", [-0.22, 0.04, -0.06]),
        ("fin_r", "chest", [0.22, 0.04, -0.06]),
        ("visor_rig", "head", [0.0, 0.0, 0.16]),
    ],
    "volt_vixen": [
        ("cape_01", "chest", [0.0, 0.08, -0.20]),
        ("cape_02", "cape_01", [0.0, -0.14, -0.24]),
        ("visor_rig", "head", [0.0, 0.05, 0.15]),
    ],
}

DEFAULT_SECONDARY = [
    ("tail_01", "pelvis", [0.0, 0.02, -0.20]),
    ("visor_rig", "head", [0.0, 0.04, 0.14]),
]


def load_glb(path: Path) -> tuple[dict, bytes]:
    raw = path.read_bytes()
    magic, version, total_len, json_len, json_type = struct.unpack("<4sIIII", raw[:20])
    if magic != b"glTF" or version != 2 or json_type != 0x4E4F534A:
        raise ValueError(f"Invalid GLB header in {path.name}")
    gltf = json.loads(raw[20 : 20 + json_len].rstrip(b" \x00").decode("utf-8"))
    bin_offset = 20 + json_len
    bin_chunk = raw[bin_offset:] if bin_offset < len(raw) else b""
    return gltf, bin_chunk


def save_glb(path: Path, gltf: dict, bin_chunk: bytes) -> None:
    json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    pad = (4 - (len(json_bytes) % 4)) % 4
    json_padded = json_bytes + (b" " * pad)
    total_len = 12 + 8 + len(json_padded) + len(bin_chunk)
    header = struct.pack("<4sIII", b"glTF", 2, total_len, len(json_padded)) + b"JSON"
    path.write_bytes(header + json_padded + bin_chunk)


def detect_archetype(stem: str) -> str:
    s = stem.lower()
    if "golden" in s or "24k" in s:
        return "golden24k"
    for key in ARCHETYPE_SECONDARY_BONES:
        if key in s:
            return key
    if "foxone" in s or "zephyr" in s or "vixen" in s:
        return "volt_vixen"
    return "default"


def upgrade_gltf_parity(gltf: dict, archetype: str) -> list[str]:
    changes: list[str] = []
    nodes = gltf.setdefault("nodes", [])
    skins = gltf.get("skins") or []
    materials = gltf.setdefault("materials", [])

    name_to_idx = {n.get("name", "").strip().lower(): i for i, n in enumerate(nodes) if n.get("name")}

    # 1. Inject missing secondary motion bones under parent joints & register on primary skin
    specs = ARCHETYPE_SECONDARY_BONES.get(archetype, DEFAULT_SECONDARY)
    for bone_name, parent_hint, translation in specs:
        if any(bone_name in k for k in name_to_idx):
            continue
        parent_idx = next((idx for k, idx in name_to_idx.items() if parent_hint in k), None)
        if parent_idx is None and skins and skins[0].get("joints"):
            parent_idx = skins[0]["joints"][0]
        if parent_idx is not None:
            new_idx = len(nodes)
            nodes.append({"name": bone_name, "translation": translation})
            nodes[parent_idx].setdefault("children", []).append(new_idx)
            name_to_idx[bone_name] = new_idx
            if skins:
                skins[0].setdefault("joints", []).append(new_idx)
            changes.append(f"added secondary bone '{bone_name}' -> parent node {parent_idx}")

    # 2. Calibrate PBR roughness, metalness, and emissive accents (Kai-Jax shader parity)
    is_gold = archetype == "golden24k"
    for mat in materials:
        mat_name = (mat.get("name") or "").lower()
        pbr = mat.setdefault("pbrMetallicRoughness", {})
        rough = pbr.get("roughnessFactor", 1.0)
        metal = pbr.get("metallicFactor", 0.0)

        if "visor" in mat_name or "goggle" in mat_name or "thruster" in mat_name or "emp" in mat_name:
            if pbr.get("roughnessFactor") != 0.22 or pbr.get("metallicFactor") != 0.65 or not mat.get("emissiveFactor"):
                pbr["roughnessFactor"] = 0.22
                pbr["metallicFactor"] = 0.65
                if not mat.get("emissiveFactor"):
                    mat["emissiveFactor"] = [0.15, 0.72, 0.95]
                changes.append(f"calibrated emissive/metallic visor material '{mat_name or 'unnamed'}'")
        elif is_gold or "gold" in mat_name or "brass" in mat_name:
            if pbr.get("roughnessFactor") != 0.28 or pbr.get("metallicFactor") != 0.88:
                pbr["roughnessFactor"] = 0.28
                pbr["metallicFactor"] = 0.88
                changes.append(f"calibrated 24K metallic PBR on '{mat_name or 'unnamed'}'")
        elif rough == 1.0 and metal == 0.0 and not pbr.get("baseColorTexture"):
            pbr["roughnessFactor"] = 0.58
            pbr["metallicFactor"] = 0.12
            changes.append(f"replaced uncalibrated default PBR on '{mat_name or 'unnamed'}'")

    return changes


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("asset_dir", type=Path, help="Directory containing Bob's Bunny 3D character .glb files")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    glbs = sorted(args.asset_dir.rglob("*.glb"))
    if not glbs:
        print(f"[WARN] No .glb files found under {args.asset_dir}")
        return 1

    for glb in glbs:
        gltf, bin_chunk = load_glb(glb)
        archetype = detect_archetype(glb.stem)
        edits = upgrade_gltf_parity(gltf, archetype)
        print(f"[{glb.name}] archetype={archetype} | upgrades={len(edits)}")
        for e in edits:
            print(f"  + {e}")
        if edits and not args.dry_run:
            save_glb(glb, gltf, bin_chunk)

    validator = Path(__file__).with_name("validate_bobs_bunny_glbs.py")
    if validator.exists() and not args.dry_run:
        proc = subprocess.run([sys.executable, str(validator), str(args.asset_dir)])
        return proc.returncode
    return 0


if __name__ == "__main__":
    sys.exit(main())

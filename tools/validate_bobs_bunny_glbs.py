#!/usr/bin/env python3
"""Validate Bob's Bunny 3D GLB meshing, Kai-Jax parity rigging, secondary bones, PBR, and clips."""
from __future__ import annotations

import argparse
import json
import struct
import sys
from pathlib import Path

REQUIRED_CORE_BONES = {"pelvis", "spine_1", "chest", "neck", "head"}
SECONDARY_BONE_HINTS = ("scarf", "ear", "tail", "cape", "fin", "cable", "visor", "wing", "crown", "hat", "wrench")
RECOMMENDED_CLIPS = {"idle", "run", "jump", "dash", "hit"}

MIN_CHAR_VERTS = 1000
MIN_CHAR_TRIS = 1500
MIN_CHAR_JOINTS = 24
MIN_CHAR_ANIM_JOINTS = 10
MIN_CHAR_ROT_TRACKS = 10

MIN_WORLD_VERTS = 800
MIN_WORLD_TRIS = 1200
MIN_WORLD_MATS = 3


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


def mesh_stats(gltf: dict) -> tuple[int, int, bool]:
    accessors = gltf.get("accessors") or []
    meshes = gltf.get("meshes") or []
    verts = 0
    tris = 0
    has_skin_attrs = True
    prim_count = 0
    for mesh in meshes:
        for prim in mesh.get("primitives") or []:
            prim_count += 1
            attrs = prim.get("attributes") or {}
            pos_idx = attrs.get("POSITION")
            if pos_idx is not None and pos_idx < len(accessors):
                verts += int(accessors[pos_idx].get("count", 0))
            idx_acc = prim.get("indices")
            if idx_acc is not None and idx_acc < len(accessors):
                tris += int(accessors[idx_acc].get("count", 0)) // 3
            if "JOINTS_0" not in attrs or "WEIGHTS_0" not in attrs:
                has_skin_attrs = False
    return verts, tris, (prim_count > 0 and has_skin_attrs)


def validate_one_glb(glb_path: Path, worlds_mode: bool = False, require_secondary: bool = True) -> tuple[list[str], dict]:
    try:
        gltf = read_glb_json(glb_path)
    except Exception as exc:
        return [f"GLB parse error: {exc}"], {}

    errors: list[str] = []
    nodes = gltf.get("nodes") or []
    skins = gltf.get("skins") or []
    materials = gltf.get("materials") or []
    animations = gltf.get("animations") or []

    verts, tris, has_skin_attrs = mesh_stats(gltf)
    joints_count = sum(len(s.get("joints") or []) for s in skins)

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
                or bool(mat.get("emissiveFactor"))
            )
            if has_tex or (0.05 <= rough <= 0.95) or (metal > 0.0):
                has_pbr_variation = True
        if not has_pbr_variation:
            errors.append("Materials look uncalibrated (flat default roughness=1.0, metallic=0.0, no textures)")

    if worlds_mode:
        if verts < MIN_WORLD_VERTS or tris < MIN_WORLD_TRIS:
            errors.append(f"World mesh below detail floor: verts={verts} (min {MIN_WORLD_VERTS}), tris={tris} (min {MIN_WORLD_TRIS})")
        if len(materials) < MIN_WORLD_MATS:
            errors.append(f"World mesh needs >= {MIN_WORLD_MATS} calibrated materials (found {len(materials)})")
        return errors, {"verts": verts, "tris": tris, "joints": joints_count, "clips": len(animations), "mats": len(materials)}

    if verts < MIN_CHAR_VERTS or tris < MIN_CHAR_TRIS:
        errors.append(f"Character mesh below mastery density: verts={verts} (min {MIN_CHAR_VERTS}), tris={tris} (min {MIN_CHAR_TRIS})")

    node_names = {normalize_name(n.get("name", "")) for n in nodes if n.get("name")}
    missing_core = [b for b in REQUIRED_CORE_BONES if not any(b in n for n in node_names)]
    if missing_core:
        errors.append(f"Missing core bone groups: {missing_core}")

    if not skins:
        errors.append("No glTF skin/skeleton found on rigged character")
    elif joints_count < MIN_CHAR_JOINTS:
        errors.append(f"Skeleton joint count {joints_count} < Kai-Jax mastery floor ({MIN_CHAR_JOINTS})")

    if not has_skin_attrs:
        errors.append("Mesh primitives missing JOINTS_0 / WEIGHTS_0 skinning attributes")

    if require_secondary:
        has_secondary = any(hint in n for n in node_names for hint in SECONDARY_BONE_HINTS)
        if not has_secondary:
            errors.append("Missing secondary motion bones (scarf/ear/tail/cape/fin/visor/crown/hat/wrench)")

    clip_names = {normalize_name(a.get("name", "")) for a in animations if a.get("name")}
    joint_node_set = {j for s in skins for j in (s.get("joints") or [])}
    rot_channels = 0
    anim_joints = set()
    for anim in animations:
        for ch in anim.get("channels") or []:
            target = ch.get("target") or {}
            if target.get("path") == "rotation":
                rot_channels += 1
            if isinstance(target.get("node"), int) and target["node"] in joint_node_set:
                anim_joints.add(target["node"])

    if not animations:
        errors.append("No animation clips embedded in GLB")
    else:
        missing_clips = [c for c in RECOMMENDED_CLIPS if not any(c in clip for clip in clip_names)]
        if missing_clips:
            errors.append(f"Missing recommended animation clips: {missing_clips}")
        if len(anim_joints) < MIN_CHAR_ANIM_JOINTS or rot_channels < MIN_CHAR_ROT_TRACKS:
            errors.append(
                f"Insufficient skeletal rotation animation: anim_joints={len(anim_joints)}, rot_channels={rot_channels}"
            )

    return errors, {"verts": verts, "tris": tris, "joints": joints_count, "clips": len(animations), "mats": len(materials)}


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate Bob's Bunny 3D GLB assets.")
    parser.add_argument("asset_dir", type=Path, help="Directory containing character, villain, or world .glb files")
    parser.add_argument("--worlds", action="store_true", help="Validate 3D world environment diorama GLBs")
    parser.add_argument("--no-secondary-check", action="store_true", help="Skip secondary bone check")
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
        issues, stats = validate_one_glb(glb, worlds_mode=args.worlds, require_secondary=not args.no_secondary_check)
        badge = (
            f"(verts={stats.get('verts', 0)}, tris={stats.get('tris', 0)}, "
            f"joints={stats.get('joints', 0)}, clips={stats.get('clips', 0)}, mats={stats.get('mats', 0)})"
            if stats
            else ""
        )
        if issues:
            failures += 1
            print(f"[FAIL] {glb.name} {badge}:")
            for item in issues:
                print(f"  - {item}")
        else:
            print(f"[PASS] {glb.name} {badge}")

    mode_label = "world-mesh" if args.worlds else "Kai-Jax-mastery"
    print(f"\nSummary: {len(glb_files) - failures}/{len(glb_files)} GLBs passed {mode_label} validation.")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())

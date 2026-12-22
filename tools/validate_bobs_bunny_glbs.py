#!/usr/bin/env python3
"""Validate Bob's Bunny 3D GLB meshing, rigging, morphs, sockets, PBR, and 22 clips.

Supports two asset generations:
  - Legacy (procedural generator): pelvis/spine_01 bone naming, 5 morphs, 6 sockets
  - Blender-era (Meshy/Blender 4.0.2): Hips/Spine bone naming, 6 morphs, no sockets
Generation is auto-detected from node names. Binary skin integrity checks are universal.
"""
from __future__ import annotations

import argparse
import json
import math
import struct
import sys
from pathlib import Path

# --- Legacy (procedural generator) profile ---
LEGACY_REQUIRED_BONES_25 = (
    "pelvis", "spine_01", "spine_02", "chest", "neck", "head", "jaw", "ear_L", "ear_R",
    "clavicle_L", "upper_arm_L", "forearm_L", "hand_L",
    "clavicle_R", "upper_arm_R", "forearm_R", "hand_R",
    "thigh_L", "shin_L", "foot_L", "toe_L",
    "thigh_R", "shin_R", "foot_R", "toe_R",
)
REQUIRED_SOCKETS_6 = (
    "socket_head", "socket_hitbox_L", "socket_weapon_L",
    "socket_hitbox_R", "socket_weapon_R", "socket_relic",
)
LEGACY_REQUIRED_MORPHS_5 = ("blink", "snarl", "roar", "pain", "focus")
LEGACY_SECONDARY_BONE_HINTS = ("scarf", "ear_tip", "tail", "cape", "fin", "visor", "crown", "hat", "wrench", "pauldron", "halo")

# --- Blender-era (Meshy / Blender 4.0.2) profile ---
BLENDER_REQUIRED_BONES_36 = (
    "Root", "Hips", "Spine", "Spine1", "Spine2", "Neck", "Head",
    "Ear_L_Base", "Ear_L_Mid", "Ear_L_Tip",
    "Ear_R_Base", "Ear_R_Mid", "Ear_R_Tip",
    "Goggle", "Scarf_Base", "Scarf_Mid", "Scarf_Tip",
    "Shoulder_L", "UpperArm_L", "LowerArm_L", "Hand_L", "Fingers_L",
    "Shoulder_R", "UpperArm_R", "LowerArm_R", "Hand_R", "Fingers_R",
    "UpperLeg_L", "LowerLeg_L", "Foot_L", "Toe_L",
    "UpperLeg_R", "LowerLeg_R", "Foot_R", "Toe_R",
    "Tail",
)
BLENDER_REQUIRED_MORPHS_6 = ("Smile", "Frown", "Surprise", "Angry", "Smirk", "Determined")

# Backward-compat aliases used by existing code that imports these names
REQUIRED_CORE_BONES_25 = LEGACY_REQUIRED_BONES_25
REQUIRED_MORPHS_5 = LEGACY_REQUIRED_MORPHS_5
SECONDARY_BONE_HINTS = LEGACY_SECONDARY_BONE_HINTS

REQUIRED_CLIPS_22 = (
    "ability_cast", "attack_1", "attack_2", "attack_3", "breathing",
    "defeat", "dodge", "fall", "heavy_strike", "hit_reaction",
    "idle", "jump", "landing", "parry", "roar",
    "run", "sprint", "victory", "walk",
    "fall_glide", "dash_slam", "hit_stagger",
)

MIN_CHAR_VERTS = 4500
MIN_CHAR_TRIS = 9500
MIN_CHAR_JOINTS = 29
MIN_CHAR_ANIM_JOINTS = 12
MIN_CHAR_ROT_TRACKS = 100

MIN_BLENDER_CHAR_VERTS = 4000
MIN_BLENDER_CHAR_TRIS = 3000
MIN_BLENDER_CHAR_JOINTS = 36


def detect_generation(node_names: set[str]) -> str:
    if "Hips" in node_names:
        return "blender"
    if "pelvis" in node_names:
        return "legacy"
    return "unknown"

MIN_WORLD_VERTS = 2000
MIN_WORLD_TRIS = 4000
MIN_WORLD_MATS = 4


def read_glb_json(glb_path: Path) -> dict:
    raw = glb_path.read_bytes()
    if len(raw) < 20:
        raise ValueError("File too small to be a valid GLB")
    magic, version, total_len, chunk_len, chunk_type = struct.unpack("<4sIIII", raw[:20])
    if magic != b"glTF" or version != 2:
        raise ValueError(f"Unsupported GLB header: magic={magic!r}, version={version}")
    if total_len != len(raw) or chunk_type != 0x4E4F534A:
        raise ValueError("Invalid GLB JSON chunk header or truncated file")
    json_bytes = raw[20 : 20 + chunk_len].rstrip(b" \x00")
    return json.loads(json_bytes.decode("utf-8"))



def validate_skin_influences(glb_path: Path, gltf: dict, joint_count: int) -> list[str]:
    """Read actual GLB BIN accessors; reject invalid real vertex skinning.

    This intentionally does not trust JSON metadata or nominal joint counts.
    The Khronos reference validator is still required as an independent gate.
    """
    raw = glb_path.read_bytes()
    json_length = struct.unpack_from("<I", raw, 12)[0]
    bin_header = 20 + json_length
    if bin_header + 8 > len(raw):
        return ["Missing GLB binary chunk for skinning"]
    bin_length, bin_type = struct.unpack_from("<II", raw, bin_header)
    if bin_type != 0x004E4942 or bin_header + 8 + bin_length > len(raw):
        return ["Invalid or truncated GLB BIN chunk"]
    bin_start = bin_header + 8
    views = gltf.get("bufferViews") or []
    accessors = gltf.get("accessors") or []
    errors: list[str] = []

    def get_acc(index: int, expected_components: tuple[int, ...],
                element_size: int) -> tuple[dict, dict, int, int]:
        acc = accessors[index]
        if acc.get("type") != "VEC4" or acc.get("componentType") not in expected_components:
            raise ValueError("Unsupported JOINTS_0/WEIGHTS_0 accessor layout")
        bv = views[acc["bufferView"]]
        stride = int(bv.get("byteStride") or element_size)
        if stride < element_size:
            raise ValueError("Skinning accessor byte stride shorter than an element")
        off = int(bv.get("byteOffset", 0)) + int(acc.get("byteOffset", 0))
        count = int(acc["count"])
        if count < 1 or off < 0 or off + (count - 1) * stride + element_size > bin_length:
            raise ValueError("Skinning accessor outside the binary payload")
        return acc, bv, off, stride

    for mesh_index, mesh in enumerate(gltf.get("meshes") or []):
        for primitive_index, prim in enumerate(mesh.get("primitives") or []):
            attrs = prim.get("attributes") or {}
            if "JOINTS_0" not in attrs or "WEIGHTS_0" not in attrs:
                continue  # already flagged by mesh_stats
            prefix = f"mesh {mesh_index} primitive {primitive_index}"
            try:
                j_acc, _, j_off, j_stride = get_acc(attrs["JOINTS_0"], (5121, 5123), 4 if accessors[attrs["JOINTS_0"]]["componentType"] == 5121 else 8)
                w_acc, _, w_off, w_stride = get_acc(attrs["WEIGHTS_0"], (5126,), 16)
                if j_acc["count"] != w_acc["count"]:
                    raise ValueError("JOINTS_0 and WEIGHTS_0 vertex counts differ")
                joint_format = "<4B" if j_acc["componentType"] == 5121 else "<4H"
                for vertex in range(int(j_acc["count"])):
                    joint_ids = struct.unpack_from(joint_format, raw, bin_start + j_off + vertex*j_stride)
                    weights = struct.unpack_from("<4f", raw, bin_start + w_off + vertex*w_stride)
                    if any(not math.isfinite(w) or w < 0 for w in weights):
                        errors.append(f"{prefix} vertex {vertex}: invalid skin weight")
                        break
                    if abs(math.fsum(weights)-1.0) > 0.0001:
                        errors.append(f"{prefix} vertex {vertex}: weights not normalized")
                        break
                    active = [j for j, w in zip(joint_ids, weights) if w > 1e-6]
                    if len(active) != len(set(active)):
                        errors.append(f"{prefix} vertex {vertex}: duplicate active joint")
                        break
                    if any(j >= joint_count for j in active):
                        errors.append(f"{prefix} vertex {vertex}: joint outside skin")
                        break
            except (IndexError, KeyError, ValueError, struct.error) as exc:
                errors.append(f"{prefix}: cannot independently read skin data: {exc}")
    return errors

def mesh_stats(gltf: dict) -> tuple[int, int, bool, int]:
    accessors = gltf.get("accessors") or []
    meshes = gltf.get("meshes") or []
    verts = 0
    tris = 0
    has_skin_attrs = True
    prim_count = 0
    min_morphs = 999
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
            min_morphs = min(min_morphs, len(prim.get("targets") or []))
    return verts, tris, (prim_count > 0 and has_skin_attrs), (0 if prim_count == 0 else min_morphs)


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
    meshes = gltf.get("meshes") or []

    verts, tris, has_skin_attrs, min_prim_morphs = mesh_stats(gltf)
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
            errors.append("Materials look uncalibrated")

    if worlds_mode:
        if verts < MIN_WORLD_VERTS or tris < MIN_WORLD_TRIS:
            errors.append(f"World mesh below detail floor: verts={verts} (min {MIN_WORLD_VERTS}), tris={tris} (min {MIN_WORLD_TRIS})")
        if len(materials) < MIN_WORLD_MATS:
            errors.append(f"World mesh needs >= {MIN_WORLD_MATS} calibrated materials (found {len(materials)})")
        return errors, {"verts": verts, "tris": tris, "joints": joints_count, "clips": len(animations), "mats": len(materials)}

    node_names = {n.get("name", "") for n in nodes if n.get("name")}
    gen = detect_generation(node_names)

    if gen == "blender":
        # Blender / Meshy-era validation profile
        if verts < MIN_BLENDER_CHAR_VERTS or tris < MIN_BLENDER_CHAR_TRIS:
            errors.append(f"Character mesh below Blender-era density: verts={verts} (min {MIN_BLENDER_CHAR_VERTS}), tris={tris} (min {MIN_BLENDER_CHAR_TRIS})")

        missing_core = [b for b in BLENDER_REQUIRED_BONES_36 if b not in node_names]
        if missing_core:
            errors.append(f"Missing Blender-era bones: {missing_core}")

        if not skins:
            errors.append("No glTF skin/skeleton found on rigged character")
        elif joints_count < MIN_BLENDER_CHAR_JOINTS:
            errors.append(f"Skeleton joint count {joints_count} < Blender-era floor ({MIN_BLENDER_CHAR_JOINTS})")

        if not has_skin_attrs:
            errors.append("Mesh primitives missing JOINTS_0 / WEIGHTS_0 skinning attributes")

        if skins and has_skin_attrs:
            errors.extend(validate_skin_influences(glb_path, gltf, max(len(sk.get("joints") or []) for sk in skins)))

        target_names = ((meshes[0].get("extras") or {}).get("targetNames") or []) if meshes else []
        if tuple(target_names) != tuple(BLENDER_REQUIRED_MORPHS_6) or min_prim_morphs != len(BLENDER_REQUIRED_MORPHS_6):
            errors.append(f"Facial morph targets mismatch: expected {list(BLENDER_REQUIRED_MORPHS_6)}, got {target_names} (prim min={min_prim_morphs})")
    else:
        # Legacy (procedural generator) validation profile
        if verts < MIN_CHAR_VERTS or tris < MIN_CHAR_TRIS:
            errors.append(f"Character mesh below Duo-Combo mastery density: verts={verts} (min {MIN_CHAR_VERTS}), tris={tris} (min {MIN_CHAR_TRIS})")

        missing_core = [b for b in LEGACY_REQUIRED_BONES_25 if b not in node_names]
        if missing_core:
            errors.append(f"Missing core humanoid bones: {missing_core}")

        missing_sockets = [s for s in REQUIRED_SOCKETS_6 if s not in node_names]
        if missing_sockets:
            errors.append(f"Missing attachment sockets: {missing_sockets}")

        if not skins:
            errors.append("No glTF skin/skeleton found on rigged character")
        elif joints_count < MIN_CHAR_JOINTS:
            errors.append(f"Skeleton joint count {joints_count} < Duo-Combo mastery floor ({MIN_CHAR_JOINTS})")

        if not has_skin_attrs:
            errors.append("Mesh primitives missing JOINTS_0 / WEIGHTS_0 skinning attributes")

        if skins and has_skin_attrs:
            errors.extend(validate_skin_influences(glb_path, gltf, max(len(sk.get("joints") or []) for sk in skins)))

        target_names = ((meshes[0].get("extras") or {}).get("targetNames") or []) if meshes else []
        if tuple(target_names) != tuple(LEGACY_REQUIRED_MORPHS_5) or min_prim_morphs != len(LEGACY_REQUIRED_MORPHS_5):
            errors.append(f"Facial morph targets mismatch: expected {list(LEGACY_REQUIRED_MORPHS_5)}, got {target_names} (prim min={min_prim_morphs})")

        if require_secondary:
            lower_names = {n.lower() for n in node_names}
            has_secondary = any(hint in n for n in lower_names for hint in LEGACY_SECONDARY_BONE_HINTS)
            if not has_secondary:
                errors.append("Missing archetype secondary motion bones")

    # Animation checks are universal across both generations
    clip_names = {a.get("name", "") for a in animations if a.get("name")}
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

    missing_clips = [c for c in REQUIRED_CLIPS_22 if c not in clip_names]
    if missing_clips:
        errors.append(f"Missing animation clips: {missing_clips}")
    if len(anim_joints) < MIN_CHAR_ANIM_JOINTS or rot_channels < MIN_CHAR_ROT_TRACKS:
        errors.append(f"Insufficient skeletal rotation animation: anim_joints={len(anim_joints)}, rot_channels={rot_channels}")

    return errors, {"verts": verts, "tris": tris, "joints": joints_count, "clips": len(animations), "mats": len(materials), "morphs": len(target_names), "generation": gen}


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate Bob's Bunny 3D GLB assets (Duo-Combo Master Spec).")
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
            f"joints={stats.get('joints', 0)}, clips={stats.get('clips', 0)}, morphs={stats.get('morphs', 0)}, mats={stats.get('mats', 0)})"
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

    mode_label = "world-mesh" if args.worlds else "character-spec"
    print(f"\nSummary: {len(glb_files) - failures}/{len(glb_files)} GLBs passed {mode_label} validation.")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())

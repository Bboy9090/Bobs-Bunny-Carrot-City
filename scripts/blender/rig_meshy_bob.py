#!/usr/bin/env python3
"""SERAPH-ZERO Wave 2D — Rig Meshy Bob models with shared skeleton.

Run:
  blender --background --python scripts/blender/rig_meshy_bob.py -- \
    --input /path/to/meshy_model.glb \
    --variant classic \
    --lod high

Imports a Meshy-generated GLB mesh (no skeleton), rigs it onto the
canonical 36-joint Bob armature, adds 6 facial morph targets,
bakes 22 animation clips in alphabetical index order, and exports
production-ready GLBs at the requested LOD level.

Variants: classic | adventure
LOD levels: high (~15K verts) | medium (~8K verts) | low (~4K verts)
"""

import bpy
import bmesh
import math
import os
import sys
import random
from mathutils import Vector, Matrix, Euler, Quaternion

# ---------------------------------------------------------------------------
# Parse CLI args (after --)
# ---------------------------------------------------------------------------
argv = sys.argv
if "--" in argv:
    argv = argv[argv.index("--") + 1:]
else:
    argv = []

def get_arg(flag, default=None):
    if flag in argv:
        idx = argv.index(flag)
        if idx + 1 < len(argv):
            return argv[idx + 1]
    return default

INPUT_GLB = get_arg("--input")
VARIANT = get_arg("--variant", "classic")
LOD = get_arg("--lod", "high")

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

LOD_TARGETS = {
    "high": 15000,
    "medium": 8000,
    "low": 4000,
}

LOD_SUFFIX = {"high": "", "medium": "_lod1", "low": "_lod2"}

VARIANT_FILENAMES = {
    "classic": "bobs_bunny_classic",
    "adventure": "bobs_bunny_adventure",
}

OUT_DIR = os.path.join(REPO_ROOT, "assets", "models", "characters")
OUT_NAME = VARIANT_FILENAMES.get(VARIANT, f"bobs_bunny_{VARIANT}")
OUT_PATH = os.path.join(OUT_DIR, f"{OUT_NAME}{LOD_SUFFIX[LOD]}.glb")

FPS = 30

# Canonical animation clips — alphabetical order, indices 0-21
CLIP_NAMES = sorted([
    "ability_cast", "attack_1", "attack_2", "attack_3", "breathing",
    "dash_slam", "defeat", "dodge", "fall", "fall_glide",
    "heavy_strike", "hit_reaction", "hit_stagger", "idle", "jump",
    "landing", "parry", "roar", "run", "sprint",
    "victory", "walk",
])

MORPH_TARGETS = ["Smile", "Frown", "Surprise", "Angry", "Smirk", "Determined"]

# ---------------------------------------------------------------------------
# Scene utilities
# ---------------------------------------------------------------------------

def clear_scene():
    bpy.ops.object.select_all(action='SELECT')
    bpy.ops.object.delete(use_global=False)
    for block in bpy.data.meshes:
        bpy.data.meshes.remove(block)
    for block in bpy.data.materials:
        bpy.data.materials.remove(block)
    for block in bpy.data.textures:
        bpy.data.textures.remove(block)
    for block in bpy.data.images:
        bpy.data.images.remove(block)
    for block in bpy.data.armatures:
        bpy.data.armatures.remove(block)
    for block in bpy.data.actions:
        bpy.data.actions.remove(block)

# ---------------------------------------------------------------------------
# 36-Joint Canonical Armature
# ---------------------------------------------------------------------------

def build_canonical_armature():
    """Build the exact 36-joint armature the game engine expects."""
    arm = bpy.data.armatures.new("Bob_Armature")
    arm_obj = bpy.data.objects.new("Bob_Rig", arm)
    bpy.context.collection.objects.link(arm_obj)
    bpy.context.view_layer.objects.active = arm_obj
    bpy.ops.object.mode_set(mode='EDIT')

    bones = {}

    def add_bone(name, head, tail, parent_name=None, connected=False):
        b = arm.edit_bones.new(name)
        b.head = Vector(head)
        b.tail = Vector(tail)
        if parent_name and parent_name in bones:
            b.parent = bones[parent_name]
            b.use_connect = connected
        bones[name] = b
        return b

    # Spine chain
    add_bone("Root",   (0, 0, 0.3),  (0, 0, 0.35))
    add_bone("Hips",   (0, 0, 0.35), (0, 0, 0.5),  "Root")
    add_bone("Spine",  (0, 0, 0.5),  (0, 0, 0.65), "Hips", True)
    add_bone("Spine1", (0, 0, 0.65), (0, 0, 0.78), "Spine", True)
    add_bone("Spine2", (0, 0, 0.78), (0, 0, 0.9),  "Spine1", True)
    add_bone("Neck",   (0, 0, 0.9),  (0, 0, 1.0),  "Spine2", True)
    add_bone("Head",   (0, 0, 1.0),  (0, 0, 1.3),  "Neck", True)

    # Ears (secondary motion — 3 joints per ear)
    add_bone("Ear_L_Base", ( 0.10, 0, 1.35), ( 0.10, 0, 1.45), "Head")
    add_bone("Ear_L_Mid",  ( 0.10, 0, 1.45), ( 0.11, 0, 1.55), "Ear_L_Base", True)
    add_bone("Ear_L_Tip",  ( 0.11, 0, 1.55), ( 0.12, 0, 1.65), "Ear_L_Mid", True)
    add_bone("Ear_R_Base", (-0.10, 0, 1.35), (-0.10, 0, 1.45), "Head")
    add_bone("Ear_R_Mid",  (-0.10, 0, 1.45), (-0.11, 0, 1.55), "Ear_R_Base", True)
    add_bone("Ear_R_Tip",  (-0.11, 0, 1.55), (-0.12, 0, 1.65), "Ear_R_Mid", True)

    # Left arm chain
    add_bone("Shoulder_L", ( 0.15, 0, 0.88), ( 0.25, 0, 0.86), "Spine2")
    add_bone("UpperArm_L", ( 0.25, 0, 0.86), ( 0.38, 0, 0.74), "Shoulder_L", True)
    add_bone("LowerArm_L", ( 0.38, 0, 0.74), ( 0.42, 0, 0.58), "UpperArm_L", True)
    add_bone("Hand_L",     ( 0.42, 0, 0.58), ( 0.44, 0, 0.5),  "LowerArm_L", True)
    add_bone("Fingers_L",  ( 0.44, 0, 0.5),  ( 0.45, 0, 0.44), "Hand_L", True)

    # Right arm chain
    add_bone("Shoulder_R", (-0.15, 0, 0.88), (-0.25, 0, 0.86), "Spine2")
    add_bone("UpperArm_R", (-0.25, 0, 0.86), (-0.38, 0, 0.74), "Shoulder_R", True)
    add_bone("LowerArm_R", (-0.38, 0, 0.74), (-0.42, 0, 0.58), "UpperArm_R", True)
    add_bone("Hand_R",     (-0.42, 0, 0.58), (-0.44, 0, 0.5),  "LowerArm_R", True)
    add_bone("Fingers_R",  (-0.44, 0, 0.5),  (-0.45, 0, 0.44), "Hand_R", True)

    # Left leg chain
    add_bone("UpperLeg_L", ( 0.14, 0, 0.35), ( 0.15, 0, 0.2),  "Hips")
    add_bone("LowerLeg_L", ( 0.15, 0, 0.2),  ( 0.15, 0, 0.08), "UpperLeg_L", True)
    add_bone("Foot_L",     ( 0.15, 0, 0.08), ( 0.15, -0.1, 0.02), "LowerLeg_L", True)
    add_bone("Toe_L",      ( 0.15, -0.1, 0.02), ( 0.15, -0.15, 0.0), "Foot_L", True)

    # Right leg chain
    add_bone("UpperLeg_R", (-0.14, 0, 0.35), (-0.15, 0, 0.2),  "Hips")
    add_bone("LowerLeg_R", (-0.15, 0, 0.2),  (-0.15, 0, 0.08), "UpperLeg_R", True)
    add_bone("Foot_R",     (-0.15, 0, 0.08), (-0.15, -0.1, 0.02), "LowerLeg_R", True)
    add_bone("Toe_R",      (-0.15, -0.1, 0.02), (-0.15, -0.15, 0.0), "Foot_R", True)

    # Tail
    add_bone("Tail", (0, 0.2, 0.42), (0, 0.28, 0.4), "Hips")

    # Scarf secondary bones
    add_bone("Scarf_Base", (0, -0.15, 0.95), (0, -0.2, 0.9),    "Neck")
    add_bone("Scarf_Mid",  (0, -0.2, 0.9),   (0, -0.25, 0.84),  "Scarf_Base", True)
    add_bone("Scarf_Tip",  (0, -0.25, 0.84), (0, -0.3, 0.78),   "Scarf_Mid", True)

    # Goggle bone
    add_bone("Goggle", (0, -0.15, 1.35), (0, -0.18, 1.35), "Head")

    bpy.ops.object.mode_set(mode='OBJECT')

    bone_count = len(arm.bones)
    print(f"  Armature built: {bone_count} joints")
    assert bone_count == 36, f"Expected 36 joints, got {bone_count}"

    return arm_obj

# ---------------------------------------------------------------------------
# Import & normalize Meshy GLB
# ---------------------------------------------------------------------------

def import_meshy_glb(filepath):
    """Import a Meshy GLB and return the mesh object."""
    before = set(bpy.data.objects.keys())
    bpy.ops.import_scene.gltf(filepath=filepath)
    after = set(bpy.data.objects.keys())
    new_names = after - before

    mesh_obj = None
    for name in new_names:
        obj = bpy.data.objects[name]
        if obj.type == 'MESH':
            mesh_obj = obj
            break

    if mesh_obj is None:
        raise RuntimeError(f"No mesh found in {filepath}")

    # Apply transforms
    bpy.context.view_layer.objects.active = mesh_obj
    mesh_obj.select_set(True)
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)

    # Remove any imported armature/empty (Meshy models are unrigged)
    for name in new_names:
        if name == mesh_obj.name:
            continue
        obj = bpy.data.objects.get(name)
        if obj:
            bpy.data.objects.remove(obj, do_unlink=True)

    print(f"  Imported mesh: {mesh_obj.name}")
    print(f"    Vertices: {len(mesh_obj.data.vertices)}")
    print(f"    Faces: {len(mesh_obj.data.polygons)}")
    print(f"    Materials: {len(mesh_obj.material_slots)}")

    return mesh_obj

# ---------------------------------------------------------------------------
# Normalize mesh — center, scale to canonical height
# ---------------------------------------------------------------------------

def normalize_mesh(mesh_obj, target_height=1.65):
    """Center mesh at origin, scale to canonical Bob height."""
    # Get bounding box
    verts = [mesh_obj.matrix_world @ v.co for v in mesh_obj.data.vertices]
    min_v = Vector((min(v.x for v in verts), min(v.y for v in verts), min(v.z for v in verts)))
    max_v = Vector((max(v.x for v in verts), max(v.y for v in verts), max(v.z for v in verts)))
    center = (min_v + max_v) / 2
    height = max_v.z - min_v.z

    if height < 0.001:
        raise RuntimeError("Mesh has near-zero height")

    scale_factor = target_height / height

    # Move so feet are at ground level (Z=0), centered on X/Y
    offset = Vector((-center.x, -center.y, -min_v.z))
    for v in mesh_obj.data.vertices:
        v.co += offset
        v.co *= scale_factor

    mesh_obj.data.update()
    print(f"  Normalized: scale={scale_factor:.4f}, height={target_height}m")

# ---------------------------------------------------------------------------
# LOD decimation
# ---------------------------------------------------------------------------

def decimate_to_target(mesh_obj, target_verts):
    """Decimate mesh to target vertex count."""
    current = len(mesh_obj.data.vertices)
    if current <= target_verts:
        print(f"  LOD: already at {current} verts (target {target_verts}), skipping")
        return

    ratio = target_verts / current
    mod = mesh_obj.modifiers.new("Decimate", 'DECIMATE')
    mod.ratio = ratio
    mod.use_collapse_triangulate = True

    bpy.context.view_layer.objects.active = mesh_obj
    bpy.ops.object.modifier_apply(modifier=mod.name)

    final = len(mesh_obj.data.vertices)
    print(f"  LOD: decimated {current} -> {final} verts (target {target_verts})")

# ---------------------------------------------------------------------------
# Weight painting with envelope + proximity
# ---------------------------------------------------------------------------

def weight_mesh_to_armature(mesh_obj, arm_obj):
    """Assign vertex weights using proximity-based weighting."""
    bpy.context.view_layer.objects.active = mesh_obj
    mesh_obj.select_set(True)

    # Create vertex groups for all bones
    for bone in arm_obj.data.bones:
        if bone.name not in mesh_obj.vertex_groups:
            mesh_obj.vertex_groups.new(name=bone.name)

    # Parent mesh to armature
    mesh_obj.parent = arm_obj
    mod = mesh_obj.modifiers.new("Armature", 'ARMATURE')
    mod.object = arm_obj
    mod.use_vertex_groups = True

    # Proximity-based weighting: for each vertex, find the nearest bone(s)
    # and assign weights based on distance
    bone_positions = {}
    for bone in arm_obj.data.bones:
        head_world = arm_obj.matrix_world @ bone.head_local
        tail_world = arm_obj.matrix_world @ bone.tail_local
        bone_positions[bone.name] = (head_world, tail_world)

    for v in mesh_obj.data.vertices:
        v_pos = mesh_obj.matrix_world @ v.co
        distances = {}

        for bname, (bhead, btail) in bone_positions.items():
            # Point-to-segment distance
            seg = btail - bhead
            seg_len_sq = seg.length_squared
            if seg_len_sq < 1e-8:
                dist = (v_pos - bhead).length
            else:
                t = max(0, min(1, (v_pos - bhead).dot(seg) / seg_len_sq))
                closest = bhead + seg * t
                dist = (v_pos - closest).length
            distances[bname] = dist

        # Sort by distance, take top 4 influences
        sorted_bones = sorted(distances.items(), key=lambda x: x[1])[:4]

        # Convert distances to weights (inverse distance, normalized)
        min_dist = sorted_bones[0][1]
        if min_dist < 0.001:
            min_dist = 0.001

        weights = {}
        total = 0
        for bname, dist in sorted_bones:
            w = 1.0 / (dist / min_dist + 0.1)
            weights[bname] = w
            total += w

        # Normalize and assign
        for bname, w in weights.items():
            normalized = w / total
            if normalized > 0.01:
                vg = mesh_obj.vertex_groups[bname]
                vg.add([v.index], normalized, 'REPLACE')

    print(f"  Weight painting complete: {len(mesh_obj.data.vertices)} verts")

    # Apply region-specific refinements
    _refine_weights(mesh_obj, arm_obj)

def _refine_weights(mesh_obj, arm_obj):
    """Refine weights for critical deformation zones."""
    # Gather vertex positions
    verts = mesh_obj.data.vertices

    for v in verts:
        z = v.co.z
        x = v.co.x
        y = v.co.y

        # Head region: strong Head bone influence
        if z > 1.0:
            _boost_weight(mesh_obj, v.index, "Head", 0.8)
            # Ear regions
            if z > 1.3:
                if x > 0.05:
                    _boost_weight(mesh_obj, v.index, "Ear_L_Base", 0.5)
                elif x < -0.05:
                    _boost_weight(mesh_obj, v.index, "Ear_R_Base", 0.5)

        # Shoulder region: blend Spine2 and UpperArm
        elif z > 0.75 and z < 0.95 and abs(x) > 0.12:
            side = "L" if x > 0 else "R"
            _boost_weight(mesh_obj, v.index, f"Shoulder_{side}", 0.4)
            _boost_weight(mesh_obj, v.index, f"UpperArm_{side}", 0.3)

        # Hand region
        elif z > 0.42 and z < 0.6 and abs(x) > 0.35:
            side = "L" if x > 0 else "R"
            _boost_weight(mesh_obj, v.index, f"Hand_{side}", 0.6)
            _boost_weight(mesh_obj, v.index, f"Fingers_{side}", 0.3)

        # Knee region: blend upper/lower leg
        elif z > 0.15 and z < 0.25 and abs(x) > 0.08:
            side = "L" if x > 0 else "R"
            _boost_weight(mesh_obj, v.index, f"UpperLeg_{side}", 0.4)
            _boost_weight(mesh_obj, v.index, f"LowerLeg_{side}", 0.4)

        # Foot region
        elif z < 0.1 and abs(x) > 0.08:
            side = "L" if x > 0 else "R"
            _boost_weight(mesh_obj, v.index, f"Foot_{side}", 0.6)
            _boost_weight(mesh_obj, v.index, f"Toe_{side}", 0.2)

        # Scarf region (front of neck, flowing downward)
        elif z > 0.78 and z < 1.0 and y < -0.1:
            _boost_weight(mesh_obj, v.index, "Scarf_Base", 0.5)
            if z < 0.88:
                _boost_weight(mesh_obj, v.index, "Scarf_Mid", 0.3)

        # Tail region (behind hips)
        elif z > 0.35 and z < 0.5 and y > 0.15:
            _boost_weight(mesh_obj, v.index, "Tail", 0.7)

    # Normalize all vertex weights
    bpy.context.view_layer.objects.active = mesh_obj
    bpy.ops.object.mode_set(mode='WEIGHT_PAINT')
    bpy.ops.object.vertex_group_normalize_all(lock_active=False)
    bpy.ops.object.mode_set(mode='OBJECT')

    print("  Weight refinement complete")

def _boost_weight(mesh_obj, vert_idx, bone_name, target_weight):
    """Increase weight for a vertex toward target, blending with existing."""
    vg = mesh_obj.vertex_groups.get(bone_name)
    if vg is None:
        return
    try:
        current = vg.weight(vert_idx)
    except RuntimeError:
        current = 0.0
    new_w = max(current, current * 0.5 + target_weight * 0.5)
    vg.add([vert_idx], new_w, 'REPLACE')

# ---------------------------------------------------------------------------
# Shape Keys (Morph Targets) — 6 facial expressions
# ---------------------------------------------------------------------------

def add_facial_morph_targets(mesh_obj):
    """Add 6 morph targets for facial expressions on the Meshy mesh."""
    # Find face region bounds (front-facing head area)
    verts = mesh_obj.data.vertices
    face_verts = []
    for v in verts:
        if v.co.z > 0.95 and v.co.z < 1.4 and v.co.y < 0:
            face_verts.append(v.index)

    if not face_verts:
        print("  WARNING: No face-region vertices found, skipping morphs")
        return

    # Get face bounds for proportional offsets
    face_z_min = min(verts[i].co.z for i in face_verts)
    face_z_max = max(verts[i].co.z for i in face_verts)
    face_z_range = face_z_max - face_z_min
    face_y_min = min(verts[i].co.y for i in face_verts)

    # Basis shape key
    mesh_obj.shape_key_add(name="Basis", from_mix=False)

    # Mouth region: lower face, forward-facing
    mouth_z_lo = face_z_min + face_z_range * 0.1
    mouth_z_hi = face_z_min + face_z_range * 0.35
    # Eye region: upper-mid face
    eye_z_lo = face_z_min + face_z_range * 0.5
    eye_z_hi = face_z_min + face_z_range * 0.75
    # Brow region: upper face
    brow_z_lo = face_z_min + face_z_range * 0.7
    brow_z_hi = face_z_max

    def is_mouth(v):
        return mouth_z_lo < v.co.z < mouth_z_hi and v.co.y < face_y_min * 0.3

    def is_eye(v):
        return eye_z_lo < v.co.z < eye_z_hi and abs(v.co.x) > 0.02 and v.co.y < 0

    def is_brow(v):
        return brow_z_lo < v.co.z < brow_z_hi and v.co.y < 0

    def is_cheek(v):
        return mouth_z_hi < v.co.z < eye_z_lo and abs(v.co.x) > 0.05 and v.co.y < 0

    # Scale offsets proportionally to face size
    scale = face_z_range / 0.4  # normalize to reference face size

    # 1. Smile — corners up, cheeks puff
    sk = mesh_obj.shape_key_add(name="Smile", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_mouth(ov):
            sk.data[i].co.z += 0.012 * scale
            sk.data[i].co.y -= 0.006 * scale
        if is_cheek(ov):
            sk.data[i].co.y -= 0.004 * scale
            sk.data[i].co.x *= 1.0 + 0.02 * (1 if ov.co.x > 0 else -1)

    # 2. Frown — corners down
    sk = mesh_obj.shape_key_add(name="Frown", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_mouth(ov):
            sk.data[i].co.z -= 0.015 * scale
        if is_brow(ov):
            sk.data[i].co.z -= 0.005 * scale

    # 3. Surprise — wide eyes, open mouth
    sk = mesh_obj.shape_key_add(name="Surprise", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_eye(ov):
            sk.data[i].co.x *= 1.04
            sk.data[i].co.z += 0.004 * scale
        if is_mouth(ov):
            sk.data[i].co.z -= 0.018 * scale
            sk.data[i].co.y -= 0.008 * scale
        if is_brow(ov):
            sk.data[i].co.z += 0.008 * scale

    # 4. Angry — brow furrow, narrowed eyes
    sk = mesh_obj.shape_key_add(name="Angry", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_brow(ov):
            sk.data[i].co.z -= 0.012 * scale
            inner = max(0, 1 - abs(ov.co.x) * 10)
            sk.data[i].co.z -= 0.006 * inner * scale
        if is_eye(ov):
            sk.data[i].co.z -= 0.003 * scale

    # 5. Smirk — Bob's signature asymmetric smile
    sk = mesh_obj.shape_key_add(name="Smirk", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_mouth(ov):
            if ov.co.x > 0:
                sk.data[i].co.z += 0.015 * scale
                sk.data[i].co.y -= 0.008 * scale
            else:
                sk.data[i].co.z -= 0.004 * scale

    # 6. Determined — clenched jaw, set brow
    sk = mesh_obj.shape_key_add(name="Determined", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_mouth(ov):
            sk.data[i].co.y -= 0.006 * scale
            sk.data[i].co.z -= 0.003 * scale
        if is_brow(ov):
            sk.data[i].co.z -= 0.004 * scale

    n_morphs = len(mesh_obj.data.shape_keys.key_blocks) - 1
    print(f"  Morph targets added: {n_morphs}")

# ---------------------------------------------------------------------------
# Animation Generation — 22 clips
# ---------------------------------------------------------------------------

def _identity_quat():
    return (1, 0, 0, 0)

def _euler_to_quat(x, y, z):
    return Euler((math.radians(x), math.radians(y), math.radians(z))).to_quaternion()[:]

def _kf_quat(action, dp, frame, value):
    for ch in range(4):
        fc = action.fcurves.find(dp, index=ch)
        if fc is None:
            fc = action.fcurves.new(dp, index=ch)
        fc.keyframe_points.insert(frame, value[ch], options={'FAST'})

def _kf_loc(action, dp, frame, value):
    for ch in range(3):
        fc = action.fcurves.find(dp, index=ch)
        if fc is None:
            fc = action.fcurves.new(dp, index=ch)
        fc.keyframe_points.insert(frame, value[ch], options={'FAST'})

def _kf_scale(action, dp, frame, value):
    for ch in range(3):
        fc = action.fcurves.find(dp, index=ch)
        if fc is None:
            fc = action.fcurves.new(dp, index=ch)
        fc.keyframe_points.insert(frame, value[ch], options={'FAST'})

def _ensure_channels(action, arm_obj, frames):
    """Ensure every bone has rotation, location, and scale channels."""
    for bone in arm_obj.pose.bones:
        dp_rot = f'pose.bones["{bone.name}"].rotation_quaternion'
        dp_loc = f'pose.bones["{bone.name}"].location'
        dp_scl = f'pose.bones["{bone.name}"].scale'
        _kf_quat(action, dp_rot, 0, _identity_quat())
        _kf_quat(action, dp_rot, frames, _identity_quat())
        _kf_loc(action, dp_loc, 0, (0, 0, 0))
        _kf_loc(action, dp_loc, frames, (0, 0, 0))
        _kf_scale(action, dp_scl, 0, (1, 1, 1))
        _kf_scale(action, dp_scl, frames, (1, 1, 1))

# --- Individual animation implementations ---

def _anim_idle(action, arm_obj, frames):
    mid = frames // 2
    dp = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp, 0, _identity_quat())
    _kf_quat(action, dp, mid, _euler_to_quat(2, 0, 0))
    _kf_quat(action, dp, frames, _identity_quat())
    # Ear sway
    for side in ["L", "R"]:
        dp_ear = f'pose.bones["Ear_{side}_Tip"].rotation_quaternion'
        sign = 1 if side == "L" else -1
        _kf_quat(action, dp_ear, 0, _identity_quat())
        _kf_quat(action, dp_ear, mid, _euler_to_quat(0, 0, 5 * sign))
        _kf_quat(action, dp_ear, frames, _identity_quat())
    # Tail wag
    dp_tail = 'pose.bones["Tail"].rotation_quaternion'
    _kf_quat(action, dp_tail, 0, _identity_quat())
    _kf_quat(action, dp_tail, frames // 4, _euler_to_quat(0, 0, 10))
    _kf_quat(action, dp_tail, mid, _identity_quat())
    _kf_quat(action, dp_tail, 3 * frames // 4, _euler_to_quat(0, 0, -10))
    _kf_quat(action, dp_tail, frames, _identity_quat())
    # Scarf drift
    dp_scarf = 'pose.bones["Scarf_Tip"].rotation_quaternion'
    _kf_quat(action, dp_scarf, 0, _identity_quat())
    _kf_quat(action, dp_scarf, mid, _euler_to_quat(5, 3, 0))
    _kf_quat(action, dp_scarf, frames, _identity_quat())

def _anim_walk(action, arm_obj, frames):
    quarter = frames // 4
    # Leg cycling
    for i, side in enumerate(["L", "R"]):
        offset = 0 if side == "L" else frames // 2
        dp_upper = f'pose.bones["UpperLeg_{side}"].rotation_quaternion'
        dp_lower = f'pose.bones["LowerLeg_{side}"].rotation_quaternion'
        dp_foot = f'pose.bones["Foot_{side}"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = ((f + offset) % frames) / frames * 2 * math.pi
            hip_angle = math.sin(phase) * 25
            knee_angle = max(0, math.sin(phase) * 30)
            _kf_quat(action, dp_upper, f, _euler_to_quat(hip_angle, 0, 0))
            _kf_quat(action, dp_lower, f, _euler_to_quat(knee_angle, 0, 0))
            foot_angle = math.sin(phase + 0.5) * 10
            _kf_quat(action, dp_foot, f, _euler_to_quat(foot_angle, 0, 0))
    # Arm swing (opposite to legs)
    for side in ["L", "R"]:
        offset = frames // 2 if side == "L" else 0
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = ((f + offset) % frames) / frames * 2 * math.pi
            angle = math.sin(phase) * 20
            _kf_quat(action, dp_arm, f, _euler_to_quat(angle, 0, 0))
    # Spine twist
    dp_spine = 'pose.bones["Spine1"].rotation_quaternion'
    for f in range(0, frames + 1, quarter):
        phase = f / frames * 2 * math.pi
        _kf_quat(action, dp_spine, f, _euler_to_quat(0, math.sin(phase) * 3, 0))
    # Ear bounce
    for side in ["L", "R"]:
        dp_ear = f'pose.bones["Ear_{side}_Mid"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = f / frames * 4 * math.pi
            _kf_quat(action, dp_ear, f, _euler_to_quat(math.sin(phase) * 5, 0, 0))

def _anim_run(action, arm_obj, frames):
    quarter = frames // 4
    for side in ["L", "R"]:
        offset = 0 if side == "L" else frames // 2
        dp_upper = f'pose.bones["UpperLeg_{side}"].rotation_quaternion'
        dp_lower = f'pose.bones["LowerLeg_{side}"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = ((f + offset) % frames) / frames * 2 * math.pi
            _kf_quat(action, dp_upper, f, _euler_to_quat(math.sin(phase) * 40, 0, 0))
            _kf_quat(action, dp_lower, f, _euler_to_quat(max(0, math.sin(phase)) * 50, 0, 0))
    for side in ["L", "R"]:
        offset = frames // 2 if side == "L" else 0
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = ((f + offset) % frames) / frames * 2 * math.pi
            _kf_quat(action, dp_arm, f, _euler_to_quat(math.sin(phase) * 35, 0, 0))
    # Forward lean
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _euler_to_quat(10, 0, 0))
    _kf_quat(action, dp_spine, frames, _euler_to_quat(10, 0, 0))
    # Scarf stream
    dp_scarf = 'pose.bones["Scarf_Tip"].rotation_quaternion'
    for f in range(0, frames + 1, quarter):
        phase = f / frames * 4 * math.pi
        _kf_quat(action, dp_scarf, f, _euler_to_quat(15 + math.sin(phase) * 10, math.sin(phase * 2) * 5, 0))

def _anim_sprint(action, arm_obj, frames):
    quarter = frames // 4
    for side in ["L", "R"]:
        offset = 0 if side == "L" else frames // 2
        dp_upper = f'pose.bones["UpperLeg_{side}"].rotation_quaternion'
        dp_lower = f'pose.bones["LowerLeg_{side}"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = ((f + offset) % frames) / frames * 2 * math.pi
            _kf_quat(action, dp_upper, f, _euler_to_quat(math.sin(phase) * 55, 0, 0))
            _kf_quat(action, dp_lower, f, _euler_to_quat(max(0, math.sin(phase)) * 65, 0, 0))
    for side in ["L", "R"]:
        offset = frames // 2 if side == "L" else 0
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = ((f + offset) % frames) / frames * 2 * math.pi
            _kf_quat(action, dp_arm, f, _euler_to_quat(math.sin(phase) * 50, 0, 0))
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _euler_to_quat(18, 0, 0))
    _kf_quat(action, dp_spine, frames, _euler_to_quat(18, 0, 0))

def _anim_jump(action, arm_obj, frames):
    third = frames // 3
    # Crouch phase
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, third, (0, 0, -0.05))
    _kf_loc(action, dp_hips, 2 * third, (0, 0, 0.1))
    _kf_loc(action, dp_hips, frames, (0, 0, 0.05))
    # Arms up
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, third, _euler_to_quat(10, 0, 0))
        _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(-60, 0, sign * 20))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-30, 0, sign * 10))
    # Legs tuck
    for side in ["L", "R"]:
        dp_upper = f'pose.bones["UpperLeg_{side}"].rotation_quaternion'
        dp_lower = f'pose.bones["LowerLeg_{side}"].rotation_quaternion'
        _kf_quat(action, dp_upper, 0, _identity_quat())
        _kf_quat(action, dp_upper, third, _euler_to_quat(20, 0, 0))
        _kf_quat(action, dp_upper, 2 * third, _euler_to_quat(-30, 0, 0))
        _kf_quat(action, dp_upper, frames, _euler_to_quat(-15, 0, 0))
        _kf_quat(action, dp_lower, 2 * third, _euler_to_quat(45, 0, 0))
    # Ears flatten
    for side in ["L", "R"]:
        dp_ear = f'pose.bones["Ear_{side}_Base"].rotation_quaternion'
        _kf_quat(action, dp_ear, 0, _identity_quat())
        _kf_quat(action, dp_ear, 2 * third, _euler_to_quat(-20, 0, 0))
        _kf_quat(action, dp_ear, frames, _euler_to_quat(-10, 0, 0))

def _anim_landing(action, arm_obj, frames):
    third = frames // 3
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0.05))
    _kf_loc(action, dp_hips, third, (0, 0, -0.06))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))
    for side in ["L", "R"]:
        dp_upper = f'pose.bones["UpperLeg_{side}"].rotation_quaternion'
        _kf_quat(action, dp_upper, 0, _euler_to_quat(-15, 0, 0))
        _kf_quat(action, dp_upper, third, _euler_to_quat(25, 0, 0))
        _kf_quat(action, dp_upper, frames, _identity_quat())
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, third, _euler_to_quat(15, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())

def _anim_dodge(action, arm_obj, frames):
    mid = frames // 2
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, mid, (0.15, 0, -0.03))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))
    dp_spine = 'pose.bones["Spine1"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, mid, _euler_to_quat(0, -20, -15))
    _kf_quat(action, dp_spine, frames, _identity_quat())

def _anim_victory(action, arm_obj, frames):
    third = frames // 3
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        dp_low = f'pose.bones["LowerArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, third, _euler_to_quat(-120, 0, sign * 30))
        _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(-140, 0, sign * 40))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-120, 0, sign * 30))
        _kf_quat(action, dp_low, third, _euler_to_quat(0, 0, 0))
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, third, (0, 0, 0.08))
    _kf_loc(action, dp_hips, 2 * third, (0, 0, 0.12))
    _kf_loc(action, dp_hips, frames, (0, 0, 0.08))
    # Tail excited wag
    dp_tail = 'pose.bones["Tail"].rotation_quaternion'
    for f in range(0, frames + 1, frames // 8):
        phase = f / frames * 6 * math.pi
        _kf_quat(action, dp_tail, f, _euler_to_quat(0, 0, math.sin(phase) * 25))

def _anim_defeat(action, arm_obj, frames):
    third = frames // 3
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, third, _euler_to_quat(25, 0, 0))
    _kf_quat(action, dp_spine, frames, _euler_to_quat(35, 0, 0))
    dp_head = 'pose.bones["Head"].rotation_quaternion'
    _kf_quat(action, dp_head, 0, _identity_quat())
    _kf_quat(action, dp_head, frames, _euler_to_quat(20, 0, 0))
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, frames, (0, 0, -0.1))
    # Ears droop
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_ear = f'pose.bones["Ear_{side}_Base"].rotation_quaternion'
        _kf_quat(action, dp_ear, 0, _identity_quat())
        _kf_quat(action, dp_ear, frames, _euler_to_quat(30, 0, sign * 10))

def _anim_breathing(action, arm_obj, frames):
    mid = frames // 2
    dp_spine = 'pose.bones["Spine1"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, mid, _euler_to_quat(3, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    dp_spine2 = 'pose.bones["Spine2"].rotation_quaternion'
    _kf_quat(action, dp_spine2, 0, _identity_quat())
    _kf_quat(action, dp_spine2, mid, _euler_to_quat(2, 0, 0))
    _kf_quat(action, dp_spine2, frames, _identity_quat())
    # Scarf gentle sway
    dp_scarf = 'pose.bones["Scarf_Mid"].rotation_quaternion'
    _kf_quat(action, dp_scarf, 0, _identity_quat())
    _kf_quat(action, dp_scarf, mid, _euler_to_quat(3, 2, 0))
    _kf_quat(action, dp_scarf, frames, _identity_quat())

def _anim_ability(action, arm_obj, frames):
    third = frames // 3
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        dp_low = f'pose.bones["LowerArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, third, _euler_to_quat(-45, 0, sign * 60))
        _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(-60, 0, sign * 70))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-45, 0, sign * 60))
        _kf_quat(action, dp_low, third, _euler_to_quat(-30, 0, 0))
    dp_spine = 'pose.bones["Spine2"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, third, _euler_to_quat(-5, 0, 0))
    _kf_quat(action, dp_spine, 2 * third, _euler_to_quat(-10, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    # Ears perk up
    for side in ["L", "R"]:
        dp_ear = f'pose.bones["Ear_{side}_Base"].rotation_quaternion'
        _kf_quat(action, dp_ear, 0, _identity_quat())
        _kf_quat(action, dp_ear, third, _euler_to_quat(-15, 0, 0))
        _kf_quat(action, dp_ear, frames, _identity_quat())

def _anim_fall(action, arm_obj, frames):
    mid = frames // 2
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, frames, (0, 0, -0.15))
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, mid, _euler_to_quat(-30, 0, sign * 60))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-45, 0, sign * 70))
    # Ears stream upward
    for side in ["L", "R"]:
        dp_ear = f'pose.bones["Ear_{side}_Tip"].rotation_quaternion'
        _kf_quat(action, dp_ear, 0, _identity_quat())
        _kf_quat(action, dp_ear, frames, _euler_to_quat(-25, 0, 0))

def _anim_fall_glide(action, arm_obj, frames):
    quarter = frames // 4
    # Arms out wide for gliding
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _euler_to_quat(-10, 0, sign * 80))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-10, 0, sign * 80))
    # Ears helicopter
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_ear = f'pose.bones["Ear_{side}_Base"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = f / frames * 4 * math.pi
            _kf_quat(action, dp_ear, f, _euler_to_quat(math.sin(phase) * 30, 0, sign * math.cos(phase) * 15))
    # Scarf stream
    dp_scarf = 'pose.bones["Scarf_Tip"].rotation_quaternion'
    _kf_quat(action, dp_scarf, 0, _euler_to_quat(25, 0, 0))
    _kf_quat(action, dp_scarf, frames, _euler_to_quat(25, 0, 0))

def _anim_hit_reaction(action, arm_obj, frames):
    third = frames // 3
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, third, _euler_to_quat(-15, 0, 5))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, third, (0, 0.05, -0.03))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))
    dp_head = 'pose.bones["Head"].rotation_quaternion'
    _kf_quat(action, dp_head, 0, _identity_quat())
    _kf_quat(action, dp_head, third, _euler_to_quat(-10, 0, 8))
    _kf_quat(action, dp_head, frames, _identity_quat())

def _anim_hit_stagger(action, arm_obj, frames):
    quarter = frames // 4
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, quarter, (0, 0.08, -0.05))
    _kf_loc(action, dp_hips, 2 * quarter, (0, 0.04, -0.02))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, quarter, _euler_to_quat(-20, 0, 10))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    # Stumble step
    dp_leg = 'pose.bones["UpperLeg_R"].rotation_quaternion'
    _kf_quat(action, dp_leg, 0, _identity_quat())
    _kf_quat(action, dp_leg, quarter, _euler_to_quat(-15, 0, 0))
    _kf_quat(action, dp_leg, frames, _identity_quat())

def _anim_parry(action, arm_obj, frames):
    third = frames // 3
    # Arms cross for block
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        dp_low = f'pose.bones["LowerArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, third, _euler_to_quat(-60, sign * -30, 0))
        _kf_quat(action, dp_arm, frames, _identity_quat())
        _kf_quat(action, dp_low, 0, _identity_quat())
        _kf_quat(action, dp_low, third, _euler_to_quat(-45, 0, 0))
        _kf_quat(action, dp_low, frames, _identity_quat())
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, third, _euler_to_quat(-8, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())

def _anim_roar(action, arm_obj, frames):
    third = frames // 3
    dp_head = 'pose.bones["Head"].rotation_quaternion'
    _kf_quat(action, dp_head, 0, _identity_quat())
    _kf_quat(action, dp_head, third, _euler_to_quat(-15, 0, 0))
    _kf_quat(action, dp_head, 2 * third, _euler_to_quat(-25, 0, 0))
    _kf_quat(action, dp_head, frames, _identity_quat())
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(-30, 0, sign * 45))
        _kf_quat(action, dp_arm, frames, _identity_quat())
    # Ears flare
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_ear = f'pose.bones["Ear_{side}_Base"].rotation_quaternion'
        _kf_quat(action, dp_ear, 0, _identity_quat())
        _kf_quat(action, dp_ear, 2 * third, _euler_to_quat(-10, 0, sign * 20))
        _kf_quat(action, dp_ear, frames, _identity_quat())

def _anim_dash_slam(action, arm_obj, frames):
    third = frames // 3
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, third, (0, -0.2, 0.05))
    _kf_loc(action, dp_hips, 2 * third, (0, -0.3, -0.05))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _euler_to_quat(15, 0, 0))
    _kf_quat(action, dp_spine, 2 * third, _euler_to_quat(30, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _euler_to_quat(-60, 0, sign * 20))
        _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(20, 0, sign * 10))
        _kf_quat(action, dp_arm, frames, _identity_quat())

def _anim_attack(action, arm_obj, frames, style="jab"):
    third = frames // 3
    if style == "jab":
        dp_arm = 'pose.bones["UpperArm_R"].rotation_quaternion'
        dp_low = 'pose.bones["LowerArm_R"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, third, _euler_to_quat(-60, -20, 0))
        _kf_quat(action, dp_arm, frames, _identity_quat())
        _kf_quat(action, dp_low, 0, _identity_quat())
        _kf_quat(action, dp_low, third, _euler_to_quat(-30, 0, 0))
        _kf_quat(action, dp_low, frames, _identity_quat())
    elif style == "spin":
        dp_hips = 'pose.bones["Hips"].rotation_quaternion'
        _kf_quat(action, dp_hips, 0, _identity_quat())
        _kf_quat(action, dp_hips, third, _euler_to_quat(0, 120, 0))
        _kf_quat(action, dp_hips, 2 * third, _euler_to_quat(0, 240, 0))
        _kf_quat(action, dp_hips, frames, _euler_to_quat(0, 360, 0))
        for side in ["L", "R"]:
            sign = 1 if side == "L" else -1
            dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
            _kf_quat(action, dp_arm, 0, _euler_to_quat(0, 0, sign * 70))
            _kf_quat(action, dp_arm, frames, _euler_to_quat(0, 0, sign * 70))
    elif style == "uppercut":
        dp_arm = 'pose.bones["UpperArm_R"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _euler_to_quat(20, 0, 0))
        _kf_quat(action, dp_arm, third, _euler_to_quat(-100, -10, 0))
        _kf_quat(action, dp_arm, frames, _identity_quat())
        dp_hips = 'pose.bones["Hips"].location'
        _kf_loc(action, dp_hips, 0, (0, 0, 0))
        _kf_loc(action, dp_hips, third, (0, 0, 0.06))
        _kf_loc(action, dp_hips, frames, (0, 0, 0))
    elif style == "heavy":
        for side in ["L", "R"]:
            dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
            _kf_quat(action, dp_arm, 0, _identity_quat())
            _kf_quat(action, dp_arm, third, _euler_to_quat(-120, 0, 0))
            _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(20, 0, 0))
            _kf_quat(action, dp_arm, frames, _identity_quat())
        dp_spine = 'pose.bones["Spine"].rotation_quaternion'
        _kf_quat(action, dp_spine, 0, _identity_quat())
        _kf_quat(action, dp_spine, third, _euler_to_quat(-15, 0, 0))
        _kf_quat(action, dp_spine, 2 * third, _euler_to_quat(20, 0, 0))
        _kf_quat(action, dp_spine, frames, _identity_quat())

    # Spine twist for all attacks
    dp_spine1 = 'pose.bones["Spine1"].rotation_quaternion'
    _kf_quat(action, dp_spine1, 0, _identity_quat())
    _kf_quat(action, dp_spine1, third, _euler_to_quat(0, -15, 0))
    _kf_quat(action, dp_spine1, frames, _identity_quat())

# ---------------------------------------------------------------------------
# Master animation builder
# ---------------------------------------------------------------------------

def create_all_animations(arm_obj):
    """Create 22 animation clips in alphabetical order and push to NLA."""
    bpy.context.view_layer.objects.active = arm_obj
    bpy.ops.object.mode_set(mode='POSE')

    for bone in arm_obj.pose.bones:
        bone.rotation_mode = 'QUATERNION'

    anim_dispatch = {
        "idle": _anim_idle, "walk": _anim_walk, "run": _anim_run,
        "sprint": _anim_sprint, "jump": _anim_jump, "landing": _anim_landing,
        "dodge": _anim_dodge, "victory": _anim_victory, "defeat": _anim_defeat,
        "breathing": _anim_breathing, "ability_cast": _anim_ability,
        "fall": _anim_fall, "hit_reaction": _anim_hit_reaction,
        "parry": _anim_parry, "roar": _anim_roar,
        "fall_glide": _anim_fall_glide, "dash_slam": _anim_dash_slam,
        "hit_stagger": _anim_hit_stagger,
    }
    attack_styles = {
        "attack_1": "jab", "attack_2": "spin",
        "attack_3": "uppercut", "heavy_strike": "heavy",
    }

    if arm_obj.animation_data is None:
        arm_obj.animation_data_create()

    for clip_idx, clip_name in enumerate(CLIP_NAMES):
        action = bpy.data.actions.new(name=clip_name)
        action.use_fake_user = True

        clip_frames = 30

        # Ensure all bones have all 3 channel types
        _ensure_channels(action, arm_obj, clip_frames)

        # Apply clip-specific animation
        if clip_name in anim_dispatch:
            anim_dispatch[clip_name](action, arm_obj, clip_frames)
        elif clip_name in attack_styles:
            _anim_attack(action, arm_obj, clip_frames, attack_styles[clip_name])

        # Push to NLA track
        track = arm_obj.animation_data.nla_tracks.new()
        track.name = clip_name
        strip = track.strips.new(clip_name, int(clip_idx * clip_frames), action)
        strip.name = clip_name

    bpy.ops.object.mode_set(mode='OBJECT')
    print(f"  Animations created: {len(CLIP_NAMES)} clips")
    print(f"  Clip order: {CLIP_NAMES}")

# ---------------------------------------------------------------------------
# GLB Export
# ---------------------------------------------------------------------------

def export_glb(mesh_obj, arm_obj, out_path):
    """Export rigged mesh as GLB."""
    # Select only the mesh and armature
    bpy.ops.object.select_all(action='DESELECT')
    mesh_obj.select_set(True)
    arm_obj.select_set(True)
    bpy.context.view_layer.objects.active = arm_obj

    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    bpy.ops.export_scene.gltf(
        filepath=out_path,
        export_format='GLB',
        use_selection=True,
        export_animations=True,
        export_skins=True,
        export_morph=True,
        export_morph_normal=True,
        export_materials='EXPORT',
        export_colors=False,
        export_texcoords=True,
        export_normals=True,
        export_tangents=True,
        export_image_format='JPEG',
        export_jpeg_quality=85,
    )

    file_size = os.path.getsize(out_path)
    n_morphs = 0
    if mesh_obj.data.shape_keys:
        n_morphs = len(mesh_obj.data.shape_keys.key_blocks) - 1

    print(f"\n=== Export Complete ===")
    print(f"  File: {out_path}")
    print(f"  Size: {file_size / 1024:.0f} KB")
    print(f"  Vertices: {len(mesh_obj.data.vertices)}")
    print(f"  Materials: {len(mesh_obj.material_slots)}")
    print(f"  Morph targets: {n_morphs}")
    print(f"  Animation clips: {len(CLIP_NAMES)}")

# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

def main():
    if not INPUT_GLB:
        print("ERROR: --input is required")
        sys.exit(1)
    if not os.path.isfile(INPUT_GLB):
        print(f"ERROR: Input file not found: {INPUT_GLB}")
        sys.exit(1)

    print(f"=== SERAPH-ZERO Wave 2D: Rig Meshy Bob ===")
    print(f"  Input: {INPUT_GLB}")
    print(f"  Variant: {VARIANT}")
    print(f"  LOD: {LOD} (target {LOD_TARGETS[LOD]} verts)")
    print(f"  Output: {OUT_PATH}")
    print()

    # 1. Clear scene
    print("[1/7] Clearing scene...")
    clear_scene()

    # 2. Import Meshy mesh
    print("[2/7] Importing Meshy GLB...")
    mesh_obj = import_meshy_glb(INPUT_GLB)

    # 3. Normalize mesh to canonical size
    print("[3/7] Normalizing mesh...")
    normalize_mesh(mesh_obj, target_height=1.65)

    # 4. Decimate to LOD target
    print(f"[4/7] Decimating to LOD '{LOD}'...")
    decimate_to_target(mesh_obj, LOD_TARGETS[LOD])

    # 5. Build canonical armature and weight paint
    print("[5/7] Building armature and weight painting...")
    arm_obj = build_canonical_armature()
    weight_mesh_to_armature(mesh_obj, arm_obj)

    # 6. Add facial morph targets
    print("[6/7] Adding facial morph targets...")
    add_facial_morph_targets(mesh_obj)

    # 7. Create animations and export
    print("[7/7] Creating animations and exporting...")
    create_all_animations(arm_obj)
    export_glb(mesh_obj, arm_obj, OUT_PATH)

    print("\n=== Wave 2D Rigging Pipeline Complete ===")

if __name__ == "__main__":
    main()

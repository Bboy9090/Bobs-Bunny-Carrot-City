#!/usr/bin/env python3
"""Rig Roxy Sparks onto the canonical 36-joint Blender-era armature.

Run:
  blender --background --python scripts/blender/rig_roxy_sparks.py
  # or via bpy module:
  python3 scripts/blender/rig_roxy_sparks.py

Imports the existing legacy-rigged roxy_sparks.glb, strips the old
armature, builds the canonical 36-joint armature (shared with Bob),
weight-paints the mesh, adds 6 facial morph targets, bakes 22
animation clips in alphabetical index order, and exports a
production-ready GLB that passes the generation-aware validator.
"""

import bpy
import bmesh
import math
import os
import sys
from mathutils import Vector, Matrix, Euler, Quaternion

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
INPUT_GLB = os.path.join(REPO_ROOT, "assets", "models", "characters", "roxy_sparks.glb")
OUT_PATH = os.path.join(REPO_ROOT, "assets", "models", "characters", "roxy_sparks.glb")

FPS = 30

CLIP_NAMES = sorted([
    "ability_cast", "attack_1", "attack_2", "attack_3", "breathing",
    "dash_slam", "defeat", "dodge", "fall", "fall_glide",
    "heavy_strike", "hit_reaction", "hit_stagger", "idle", "jump",
    "landing", "parry", "roar", "run", "sprint",
    "victory", "walk",
])

MORPH_TARGETS = ["Smile", "Frown", "Surprise", "Angry", "Smirk", "Determined"]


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


def build_canonical_armature():
    """Build the exact 36-joint armature the game engine expects."""
    arm = bpy.data.armatures.new("Roxy_Armature")
    arm_obj = bpy.data.objects.new("Roxy_Rig", arm)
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

    add_bone("Root",   (0, 0, 0.3),  (0, 0, 0.35))
    add_bone("Hips",   (0, 0, 0.35), (0, 0, 0.5),  "Root")
    add_bone("Spine",  (0, 0, 0.5),  (0, 0, 0.65), "Hips", True)
    add_bone("Spine1", (0, 0, 0.65), (0, 0, 0.78), "Spine", True)
    add_bone("Spine2", (0, 0, 0.78), (0, 0, 0.9),  "Spine1", True)
    add_bone("Neck",   (0, 0, 0.9),  (0, 0, 1.0),  "Spine2", True)
    add_bone("Head",   (0, 0, 1.0),  (0, 0, 1.3),  "Neck", True)

    add_bone("Ear_L_Base", ( 0.10, 0, 1.35), ( 0.10, 0, 1.45), "Head")
    add_bone("Ear_L_Mid",  ( 0.10, 0, 1.45), ( 0.11, 0, 1.55), "Ear_L_Base", True)
    add_bone("Ear_L_Tip",  ( 0.11, 0, 1.55), ( 0.12, 0, 1.65), "Ear_L_Mid", True)
    add_bone("Ear_R_Base", (-0.10, 0, 1.35), (-0.10, 0, 1.45), "Head")
    add_bone("Ear_R_Mid",  (-0.10, 0, 1.45), (-0.11, 0, 1.55), "Ear_R_Base", True)
    add_bone("Ear_R_Tip",  (-0.11, 0, 1.55), (-0.12, 0, 1.65), "Ear_R_Mid", True)

    add_bone("Shoulder_L", ( 0.15, 0, 0.88), ( 0.25, 0, 0.86), "Spine2")
    add_bone("UpperArm_L", ( 0.25, 0, 0.86), ( 0.38, 0, 0.74), "Shoulder_L", True)
    add_bone("LowerArm_L", ( 0.38, 0, 0.74), ( 0.42, 0, 0.58), "UpperArm_L", True)
    add_bone("Hand_L",     ( 0.42, 0, 0.58), ( 0.44, 0, 0.5),  "LowerArm_L", True)
    add_bone("Fingers_L",  ( 0.44, 0, 0.5),  ( 0.45, 0, 0.44), "Hand_L", True)

    add_bone("Shoulder_R", (-0.15, 0, 0.88), (-0.25, 0, 0.86), "Spine2")
    add_bone("UpperArm_R", (-0.25, 0, 0.86), (-0.38, 0, 0.74), "Shoulder_R", True)
    add_bone("LowerArm_R", (-0.38, 0, 0.74), (-0.42, 0, 0.58), "UpperArm_R", True)
    add_bone("Hand_R",     (-0.42, 0, 0.58), (-0.44, 0, 0.5),  "LowerArm_R", True)
    add_bone("Fingers_R",  (-0.44, 0, 0.5),  (-0.45, 0, 0.44), "Hand_R", True)

    add_bone("UpperLeg_L", ( 0.14, 0, 0.35), ( 0.15, 0, 0.2),  "Hips")
    add_bone("LowerLeg_L", ( 0.15, 0, 0.2),  ( 0.15, 0, 0.08), "UpperLeg_L", True)
    add_bone("Foot_L",     ( 0.15, 0, 0.08), ( 0.15, -0.1, 0.02), "LowerLeg_L", True)
    add_bone("Toe_L",      ( 0.15, -0.1, 0.02), ( 0.15, -0.15, 0.0), "Foot_L", True)

    add_bone("UpperLeg_R", (-0.14, 0, 0.35), (-0.15, 0, 0.2),  "Hips")
    add_bone("LowerLeg_R", (-0.15, 0, 0.2),  (-0.15, 0, 0.08), "UpperLeg_R", True)
    add_bone("Foot_R",     (-0.15, 0, 0.08), (-0.15, -0.1, 0.02), "LowerLeg_R", True)
    add_bone("Toe_R",      (-0.15, -0.1, 0.02), (-0.15, -0.15, 0.0), "Foot_R", True)

    add_bone("Tail", (0, 0.2, 0.42), (0, 0.28, 0.4), "Hips")

    add_bone("Scarf_Base", (0, -0.15, 0.95), (0, -0.2, 0.9),    "Neck")
    add_bone("Scarf_Mid",  (0, -0.2, 0.9),   (0, -0.25, 0.84),  "Scarf_Base", True)
    add_bone("Scarf_Tip",  (0, -0.25, 0.84), (0, -0.3, 0.78),   "Scarf_Mid", True)

    add_bone("Goggle", (0, -0.15, 1.35), (0, -0.18, 1.35), "Head")

    bpy.ops.object.mode_set(mode='OBJECT')

    bone_count = len(arm.bones)
    print(f"  Armature built: {bone_count} joints")
    assert bone_count == 36, f"Expected 36 joints, got {bone_count}"

    return arm_obj


def import_roxy_glb(filepath):
    """Import the existing Roxy GLB and return the mesh object, stripping legacy rig."""
    before = set(bpy.data.objects.keys())
    bpy.ops.import_scene.gltf(filepath=filepath)
    after = set(bpy.data.objects.keys())
    new_names = after - before

    mesh_obj = None
    best_verts = 0
    for name in new_names:
        obj = bpy.data.objects[name]
        if obj.type == 'MESH' and len(obj.data.vertices) > best_verts:
            mesh_obj = obj
            best_verts = len(obj.data.vertices)

    if mesh_obj is None:
        raise RuntimeError(f"No mesh found in {filepath}")

    # Strip the legacy armature modifier and parent
    for mod in list(mesh_obj.modifiers):
        if mod.type == 'ARMATURE':
            mesh_obj.modifiers.remove(mod)
    mesh_obj.parent = None

    # Remove existing vertex groups (legacy weights)
    mesh_obj.vertex_groups.clear()

    # Remove existing shape keys if any
    if mesh_obj.data.shape_keys:
        bpy.context.view_layer.objects.active = mesh_obj
        while mesh_obj.data.shape_keys:
            mesh_obj.shape_key_remove(mesh_obj.data.shape_keys.key_blocks[0])

    # Remove legacy armature objects and empties
    for name in new_names:
        if name == mesh_obj.name:
            continue
        obj = bpy.data.objects.get(name)
        if obj:
            bpy.data.objects.remove(obj, do_unlink=True)

    # Clean up orphaned armature data
    for arm in list(bpy.data.armatures):
        if arm.users == 0:
            bpy.data.armatures.remove(arm)

    # Clear all legacy actions imported from the GLB
    for act in list(bpy.data.actions):
        bpy.data.actions.remove(act)

    # Apply transforms
    bpy.context.view_layer.objects.active = mesh_obj
    mesh_obj.select_set(True)
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)

    print(f"  Imported mesh: {mesh_obj.name}")
    print(f"    Vertices: {len(mesh_obj.data.vertices)}")
    print(f"    Faces: {len(mesh_obj.data.polygons)}")
    print(f"    Materials: {len(mesh_obj.material_slots)}")

    return mesh_obj


def normalize_mesh(mesh_obj, target_height=1.65):
    """Center mesh at origin, scale to canonical height."""
    verts = [mesh_obj.matrix_world @ v.co for v in mesh_obj.data.vertices]
    min_v = Vector((min(v.x for v in verts), min(v.y for v in verts), min(v.z for v in verts)))
    max_v = Vector((max(v.x for v in verts), max(v.y for v in verts), max(v.z for v in verts)))
    center = (min_v + max_v) / 2
    height = max_v.z - min_v.z

    if height < 0.001:
        raise RuntimeError("Mesh has near-zero height")

    scale_factor = target_height / height

    offset = Vector((-center.x, -center.y, -min_v.z))
    for v in mesh_obj.data.vertices:
        v.co += offset
        v.co *= scale_factor

    mesh_obj.data.update()
    print(f"  Normalized: scale={scale_factor:.4f}, height={target_height}m")


def subdivide_mesh(mesh_obj, min_verts=6000):
    """Subdivide mesh if below minimum vertex count for quality."""
    current = len(mesh_obj.data.vertices)
    if current >= min_verts:
        print(f"  Mesh already at {current} verts, no subdivision needed")
        return

    iterations = 0
    while len(mesh_obj.data.vertices) < min_verts and iterations < 3:
        mod = mesh_obj.modifiers.new("Subdivide", 'SUBSURF')
        mod.levels = 1
        mod.render_levels = 1
        mod.subdivision_type = 'CATMULL_CLARK'
        bpy.context.view_layer.objects.active = mesh_obj
        bpy.ops.object.modifier_apply(modifier=mod.name)
        iterations += 1
        print(f"  Subdivision pass {iterations}: {len(mesh_obj.data.vertices)} verts")

    final = len(mesh_obj.data.vertices)
    print(f"  Subdivided: {current} -> {final} verts")


def weight_mesh_to_armature(mesh_obj, arm_obj):
    """Assign vertex weights using proximity-based weighting."""
    bpy.context.view_layer.objects.active = mesh_obj
    mesh_obj.select_set(True)

    for bone in arm_obj.data.bones:
        if bone.name not in mesh_obj.vertex_groups:
            mesh_obj.vertex_groups.new(name=bone.name)

    mesh_obj.parent = arm_obj
    mod = mesh_obj.modifiers.new("Armature", 'ARMATURE')
    mod.object = arm_obj
    mod.use_vertex_groups = True

    bone_positions = {}
    for bone in arm_obj.data.bones:
        head_world = arm_obj.matrix_world @ bone.head_local
        tail_world = arm_obj.matrix_world @ bone.tail_local
        bone_positions[bone.name] = (head_world, tail_world)

    for v in mesh_obj.data.vertices:
        v_pos = mesh_obj.matrix_world @ v.co
        distances = {}

        for bname, (bhead, btail) in bone_positions.items():
            seg = btail - bhead
            seg_len_sq = seg.length_squared
            if seg_len_sq < 1e-8:
                dist = (v_pos - bhead).length
            else:
                t = max(0, min(1, (v_pos - bhead).dot(seg) / seg_len_sq))
                closest = bhead + seg * t
                dist = (v_pos - closest).length
            distances[bname] = dist

        sorted_bones = sorted(distances.items(), key=lambda x: x[1])[:4]

        min_dist = sorted_bones[0][1]
        if min_dist < 0.001:
            min_dist = 0.001

        weights = {}
        total = 0
        for bname, dist in sorted_bones:
            w = 1.0 / (dist / min_dist + 0.1)
            weights[bname] = w
            total += w

        for bname, w in weights.items():
            normalized = w / total
            if normalized > 0.01:
                vg = mesh_obj.vertex_groups[bname]
                vg.add([v.index], normalized, 'REPLACE')

    print(f"  Weight painting complete: {len(mesh_obj.data.vertices)} verts")
    _refine_weights_roxy(mesh_obj, arm_obj)


def _boost_weight(mesh_obj, vert_idx, bone_name, target_weight):
    vg = mesh_obj.vertex_groups.get(bone_name)
    if vg is None:
        return
    try:
        current = vg.weight(vert_idx)
    except RuntimeError:
        current = 0.0
    new_w = max(current, current * 0.5 + target_weight * 0.5)
    vg.add([vert_idx], new_w, 'REPLACE')


def _refine_weights_roxy(mesh_obj, arm_obj):
    """Refine weights for Roxy's body zones (adapted from Bob's)."""
    verts = mesh_obj.data.vertices

    for v in verts:
        z = v.co.z
        x = v.co.x
        y = v.co.y

        # Head region
        if z > 1.0:
            _boost_weight(mesh_obj, v.index, "Head", 0.8)
            if z > 1.3:
                if x > 0.05:
                    _boost_weight(mesh_obj, v.index, "Ear_L_Base", 0.5)
                elif x < -0.05:
                    _boost_weight(mesh_obj, v.index, "Ear_R_Base", 0.5)

        # Shoulder region
        elif z > 0.75 and z < 0.95 and abs(x) > 0.12:
            side = "L" if x > 0 else "R"
            _boost_weight(mesh_obj, v.index, f"Shoulder_{side}", 0.4)
            _boost_weight(mesh_obj, v.index, f"UpperArm_{side}", 0.3)

        # Hand/glove region
        elif z > 0.42 and z < 0.6 and abs(x) > 0.35:
            side = "L" if x > 0 else "R"
            _boost_weight(mesh_obj, v.index, f"Hand_{side}", 0.6)
            _boost_weight(mesh_obj, v.index, f"Fingers_{side}", 0.3)

        # Knee region
        elif z > 0.15 and z < 0.25 and abs(x) > 0.08:
            side = "L" if x > 0 else "R"
            _boost_weight(mesh_obj, v.index, f"UpperLeg_{side}", 0.4)
            _boost_weight(mesh_obj, v.index, f"LowerLeg_{side}", 0.4)

        # Foot/shoe region
        elif z < 0.1 and abs(x) > 0.08:
            side = "L" if x > 0 else "R"
            _boost_weight(mesh_obj, v.index, f"Foot_{side}", 0.6)
            _boost_weight(mesh_obj, v.index, f"Toe_{side}", 0.2)

        # Backpack region (behind upper spine)
        elif z > 0.6 and z < 0.95 and y > 0.1:
            _boost_weight(mesh_obj, v.index, "Spine2", 0.5)
            _boost_weight(mesh_obj, v.index, "Spine1", 0.3)

        # Tail region
        elif z > 0.35 and z < 0.5 and y > 0.15:
            _boost_weight(mesh_obj, v.index, "Tail", 0.7)

    bpy.context.view_layer.objects.active = mesh_obj
    bpy.ops.object.mode_set(mode='WEIGHT_PAINT')
    bpy.ops.object.vertex_group_normalize_all(lock_active=False)
    bpy.ops.object.mode_set(mode='OBJECT')

    print("  Weight refinement complete (Roxy)")


def add_facial_morph_targets(mesh_obj):
    """Add 6 morph targets for facial expressions."""
    verts = mesh_obj.data.vertices
    face_verts = []
    for v in verts:
        if v.co.z > 0.95 and v.co.z < 1.4 and v.co.y < 0:
            face_verts.append(v.index)

    if not face_verts:
        print("  WARNING: No face-region vertices found, skipping morphs")
        return

    face_z_min = min(verts[i].co.z for i in face_verts)
    face_z_max = max(verts[i].co.z for i in face_verts)
    face_z_range = face_z_max - face_z_min
    face_y_min = min(verts[i].co.y for i in face_verts)

    mesh_obj.shape_key_add(name="Basis", from_mix=False)

    mouth_z_lo = face_z_min + face_z_range * 0.1
    mouth_z_hi = face_z_min + face_z_range * 0.35
    eye_z_lo = face_z_min + face_z_range * 0.5
    eye_z_hi = face_z_min + face_z_range * 0.75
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

    scale = face_z_range / 0.4

    sk = mesh_obj.shape_key_add(name="Smile", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_mouth(ov):
            sk.data[i].co.z += 0.012 * scale
            sk.data[i].co.y -= 0.006 * scale
        if is_cheek(ov):
            sk.data[i].co.y -= 0.004 * scale
            sk.data[i].co.x *= 1.0 + 0.02 * (1 if ov.co.x > 0 else -1)

    sk = mesh_obj.shape_key_add(name="Frown", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_mouth(ov):
            sk.data[i].co.z -= 0.015 * scale
        if is_brow(ov):
            sk.data[i].co.z -= 0.005 * scale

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

    sk = mesh_obj.shape_key_add(name="Angry", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_brow(ov):
            sk.data[i].co.z -= 0.012 * scale
            inner = max(0, 1 - abs(ov.co.x) * 10)
            sk.data[i].co.z -= 0.006 * inner * scale
        if is_eye(ov):
            sk.data[i].co.z -= 0.003 * scale

    sk = mesh_obj.shape_key_add(name="Smirk", from_mix=False)
    for i, v in enumerate(sk.data):
        ov = verts[i]
        if is_mouth(ov):
            if ov.co.x > 0:
                sk.data[i].co.z += 0.015 * scale
                sk.data[i].co.y -= 0.008 * scale
            else:
                sk.data[i].co.z -= 0.004 * scale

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
# Animation Generation — 22 clips (identical to Bob for shared animation set)
# ---------------------------------------------------------------------------

def _identity_quat():
    return (1, 0, 0, 0)

def _euler_to_quat(x, y, z):
    return Euler((math.radians(x), math.radians(y), math.radians(z))).to_quaternion()[:]

# Animation context: the active armature object for keyframe insertion
_anim_arm_obj = None

import re as _re
_BONE_NAME_RE = _re.compile(r'pose\.bones\["(.+?)"\]')

def _resolve_bone(dp):
    m = _BONE_NAME_RE.search(dp)
    return m.group(1) if m else None

def _kf_quat(action, dp, frame, value):
    bone_name = _resolve_bone(dp)
    if bone_name is None:
        return
    bone = _anim_arm_obj.pose.bones[bone_name]
    bone.rotation_quaternion = value
    bone.keyframe_insert(data_path='rotation_quaternion', frame=frame)

def _kf_loc(action, dp, frame, value):
    bone_name = _resolve_bone(dp)
    if bone_name is None:
        return
    bone = _anim_arm_obj.pose.bones[bone_name]
    bone.location = value
    bone.keyframe_insert(data_path='location', frame=frame)

def _kf_scale(action, dp, frame, value):
    bone_name = _resolve_bone(dp)
    if bone_name is None:
        return
    bone = _anim_arm_obj.pose.bones[bone_name]
    bone.scale = value
    bone.keyframe_insert(data_path='scale', frame=frame)

def _ensure_channels(action, arm_obj, frames):
    for bone in arm_obj.pose.bones:
        bone.rotation_quaternion = (1, 0, 0, 0)
        bone.keyframe_insert(data_path='rotation_quaternion', frame=0)
        bone.keyframe_insert(data_path='rotation_quaternion', frame=frames)
        bone.location = (0, 0, 0)
        bone.keyframe_insert(data_path='location', frame=0)
        bone.keyframe_insert(data_path='location', frame=frames)
        bone.scale = (1, 1, 1)
        bone.keyframe_insert(data_path='scale', frame=0)
        bone.keyframe_insert(data_path='scale', frame=frames)


def _anim_idle(action, arm_obj, frames):
    mid = frames // 2
    dp = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp, 0, _identity_quat())
    _kf_quat(action, dp, mid, _euler_to_quat(2, 0, 0))
    _kf_quat(action, dp, frames, _identity_quat())
    for side in ["L", "R"]:
        dp_ear = f'pose.bones["Ear_{side}_Tip"].rotation_quaternion'
        sign = 1 if side == "L" else -1
        _kf_quat(action, dp_ear, 0, _identity_quat())
        _kf_quat(action, dp_ear, mid, _euler_to_quat(0, 0, 5 * sign))
        _kf_quat(action, dp_ear, frames, _identity_quat())
    dp_tail = 'pose.bones["Tail"].rotation_quaternion'
    _kf_quat(action, dp_tail, 0, _identity_quat())
    _kf_quat(action, dp_tail, frames // 4, _euler_to_quat(0, 0, 10))
    _kf_quat(action, dp_tail, mid, _identity_quat())
    _kf_quat(action, dp_tail, 3 * frames // 4, _euler_to_quat(0, 0, -10))
    _kf_quat(action, dp_tail, frames, _identity_quat())
    dp_scarf = 'pose.bones["Scarf_Tip"].rotation_quaternion'
    _kf_quat(action, dp_scarf, 0, _identity_quat())
    _kf_quat(action, dp_scarf, mid, _euler_to_quat(5, 3, 0))
    _kf_quat(action, dp_scarf, frames, _identity_quat())


def _anim_walk(action, arm_obj, frames):
    quarter = frames // 4
    for side in ["L", "R"]:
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
    for side in ["L", "R"]:
        offset = frames // 2 if side == "L" else 0
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        for f in range(0, frames + 1, quarter):
            phase = ((f + offset) % frames) / frames * 2 * math.pi
            angle = math.sin(phase) * 20
            _kf_quat(action, dp_arm, f, _euler_to_quat(angle, 0, 0))
    dp_spine = 'pose.bones["Spine1"].rotation_quaternion'
    for f in range(0, frames + 1, quarter):
        phase = f / frames * 2 * math.pi
        _kf_quat(action, dp_spine, f, _euler_to_quat(0, math.sin(phase) * 3, 0))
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
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _euler_to_quat(10, 0, 0))
    _kf_quat(action, dp_spine, frames, _euler_to_quat(10, 0, 0))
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
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, third, (0, 0, -0.05))
    _kf_loc(action, dp_hips, 2 * third, (0, 0, 0.1))
    _kf_loc(action, dp_hips, frames, (0, 0, 0.05))
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, third, _euler_to_quat(10, 0, 0))
        _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(-60, 0, sign * 20))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-30, 0, sign * 10))
    for side in ["L", "R"]:
        dp_upper = f'pose.bones["UpperLeg_{side}"].rotation_quaternion'
        dp_lower = f'pose.bones["LowerLeg_{side}"].rotation_quaternion'
        _kf_quat(action, dp_upper, 0, _identity_quat())
        _kf_quat(action, dp_upper, third, _euler_to_quat(20, 0, 0))
        _kf_quat(action, dp_upper, 2 * third, _euler_to_quat(-30, 0, 0))
        _kf_quat(action, dp_upper, frames, _euler_to_quat(-15, 0, 0))
        _kf_quat(action, dp_lower, 2 * third, _euler_to_quat(45, 0, 0))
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
    _kf_quat(action, dp_spine, 0, _euler_to_quat(5, 0, 0))
    _kf_quat(action, dp_spine, third, _euler_to_quat(15, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())


def _anim_attack_1(action, arm_obj, frames):
    mid = frames // 2
    dp_arm_r = 'pose.bones["UpperArm_R"].rotation_quaternion'
    _kf_quat(action, dp_arm_r, 0, _identity_quat())
    _kf_quat(action, dp_arm_r, mid // 2, _euler_to_quat(-80, 0, -30))
    _kf_quat(action, dp_arm_r, mid, _euler_to_quat(20, 0, -10))
    _kf_quat(action, dp_arm_r, frames, _identity_quat())
    dp_spine = 'pose.bones["Spine1"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, mid // 2, _euler_to_quat(0, -15, 0))
    _kf_quat(action, dp_spine, mid, _euler_to_quat(0, 15, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())


def _anim_attack_2(action, arm_obj, frames):
    mid = frames // 2
    dp_arm_l = 'pose.bones["UpperArm_L"].rotation_quaternion'
    _kf_quat(action, dp_arm_l, 0, _identity_quat())
    _kf_quat(action, dp_arm_l, mid // 2, _euler_to_quat(-75, 0, 25))
    _kf_quat(action, dp_arm_l, mid, _euler_to_quat(15, 0, 10))
    _kf_quat(action, dp_arm_l, frames, _identity_quat())
    dp_spine = 'pose.bones["Spine1"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, mid // 2, _euler_to_quat(0, 15, 0))
    _kf_quat(action, dp_spine, mid, _euler_to_quat(0, -15, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())


def _anim_attack_3(action, arm_obj, frames):
    third = frames // 3
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, third, _euler_to_quat(-70, 0, sign * 30))
        _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(25, 0, sign * -10))
        _kf_quat(action, dp_arm, frames, _identity_quat())
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, third, _euler_to_quat(10, 0, 0))
    _kf_quat(action, dp_spine, 2 * third, _euler_to_quat(-5, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())


def _anim_heavy_strike(action, arm_obj, frames):
    wind = frames // 3
    strike = 2 * frames // 3
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, wind, _euler_to_quat(-90, 0, sign * 20))
        _kf_quat(action, dp_arm, strike, _euler_to_quat(30, 0, sign * -15))
        _kf_quat(action, dp_arm, frames, _identity_quat())
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, wind, _euler_to_quat(-15, 0, 0))
    _kf_quat(action, dp_spine, strike, _euler_to_quat(20, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, wind, (0, 0, 0.03))
    _kf_loc(action, dp_hips, strike, (0, 0, -0.04))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))


def _anim_dodge(action, arm_obj, frames):
    mid = frames // 2
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, mid, (0.15, 0, -0.03))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, mid, _euler_to_quat(10, 0, -20))
    _kf_quat(action, dp_spine, frames, _identity_quat())


def _anim_parry(action, arm_obj, frames):
    mid = frames // 2
    for side in ["L", "R"]:
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        dp_fore = f'pose.bones["LowerArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, mid, _euler_to_quat(-45, 0, 0))
        _kf_quat(action, dp_arm, frames, _identity_quat())
        _kf_quat(action, dp_fore, 0, _identity_quat())
        _kf_quat(action, dp_fore, mid, _euler_to_quat(60, 0, 0))
        _kf_quat(action, dp_fore, frames, _identity_quat())
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, mid, _euler_to_quat(-8, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())


def _anim_hit_reaction(action, arm_obj, frames):
    hit = frames // 4
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, hit, _euler_to_quat(-15, 0, 5))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    dp_head = 'pose.bones["Head"].rotation_quaternion'
    _kf_quat(action, dp_head, 0, _identity_quat())
    _kf_quat(action, dp_head, hit, _euler_to_quat(-10, 0, 8))
    _kf_quat(action, dp_head, frames, _identity_quat())


def _anim_hit_stagger(action, arm_obj, frames):
    stagger = frames // 3
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, stagger, (0, 0.05, -0.04))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, stagger, _euler_to_quat(-25, 0, 0))
    _kf_quat(action, dp_spine, 2 * stagger, _euler_to_quat(-10, 0, 5))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    for side in ["L", "R"]:
        dp_leg = f'pose.bones["UpperLeg_{side}"].rotation_quaternion'
        _kf_quat(action, dp_leg, stagger, _euler_to_quat(10, 0, 0))


def _anim_defeat(action, arm_obj, frames):
    fall_start = frames // 4
    fall_end = 3 * frames // 4
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, fall_start, (0, 0, -0.02))
    _kf_loc(action, dp_hips, fall_end, (0, 0, -0.15))
    _kf_loc(action, dp_hips, frames, (0, 0, -0.15))
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, fall_start, _euler_to_quat(-10, 0, 0))
    _kf_quat(action, dp_spine, fall_end, _euler_to_quat(-60, 0, 0))
    _kf_quat(action, dp_spine, frames, _euler_to_quat(-60, 0, 0))
    dp_head = 'pose.bones["Head"].rotation_quaternion'
    _kf_quat(action, dp_head, fall_end, _euler_to_quat(-20, 0, 10))


def _anim_victory(action, arm_obj, frames):
    mid = frames // 2
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, mid, _euler_to_quat(-140, 0, sign * 20))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-140, 0, sign * 20))
    dp_hips = 'pose.bones["Hips"].location'
    quarter = frames // 4
    for f in range(0, frames + 1, quarter):
        phase = f / frames * 4 * math.pi
        _kf_loc(action, dp_hips, f, (0, 0, abs(math.sin(phase)) * 0.05))
    dp_tail = 'pose.bones["Tail"].rotation_quaternion'
    for f in range(0, frames + 1, quarter):
        phase = f / frames * 6 * math.pi
        _kf_quat(action, dp_tail, f, _euler_to_quat(0, 0, math.sin(phase) * 20))


def _anim_roar(action, arm_obj, frames):
    mid = frames // 2
    dp_head = 'pose.bones["Head"].rotation_quaternion'
    _kf_quat(action, dp_head, 0, _identity_quat())
    _kf_quat(action, dp_head, mid // 2, _euler_to_quat(10, 0, 0))
    _kf_quat(action, dp_head, mid, _euler_to_quat(-25, 0, 0))
    _kf_quat(action, dp_head, frames, _identity_quat())
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, mid, _euler_to_quat(-10, 0, 0))
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, mid, _euler_to_quat(-30, 0, sign * 40))
        _kf_quat(action, dp_arm, frames, _identity_quat())


def _anim_ability_cast(action, arm_obj, frames):
    third = frames // 3
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        dp_fore = f'pose.bones["LowerArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _identity_quat())
        _kf_quat(action, dp_arm, third, _euler_to_quat(-60, 0, sign * 30))
        _kf_quat(action, dp_arm, 2 * third, _euler_to_quat(-80, 0, sign * 10))
        _kf_quat(action, dp_arm, frames, _identity_quat())
        _kf_quat(action, dp_fore, third, _euler_to_quat(45, 0, 0))
        _kf_quat(action, dp_fore, 2 * third, _euler_to_quat(20, 0, 0))
    dp_spine = 'pose.bones["Spine1"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, third, _euler_to_quat(-5, 0, 0))
    _kf_quat(action, dp_spine, 2 * third, _euler_to_quat(5, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())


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
    for side in ["L", "R"]:
        dp_shoulder = f'pose.bones["Shoulder_{side}"].rotation_quaternion'
        _kf_quat(action, dp_shoulder, 0, _identity_quat())
        _kf_quat(action, dp_shoulder, mid, _euler_to_quat(-2, 0, 0))
        _kf_quat(action, dp_shoulder, frames, _identity_quat())


def _anim_fall(action, arm_obj, frames):
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _euler_to_quat(-20, 0, sign * 60))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-20, 0, sign * 60))
    for side in ["L", "R"]:
        dp_leg = f'pose.bones["UpperLeg_{side}"].rotation_quaternion'
        _kf_quat(action, dp_leg, 0, _euler_to_quat(-10, 0, 0))
        _kf_quat(action, dp_leg, frames, _euler_to_quat(-10, 0, 0))
    dp_scarf = 'pose.bones["Scarf_Tip"].rotation_quaternion'
    quarter = frames // 4
    for f in range(0, frames + 1, quarter):
        phase = f / frames * 2 * math.pi
        _kf_quat(action, dp_scarf, f, _euler_to_quat(25, math.sin(phase) * 10, 0))


def _anim_fall_glide(action, arm_obj, frames):
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, 0, _euler_to_quat(-10, 0, sign * 80))
        _kf_quat(action, dp_arm, frames, _euler_to_quat(-10, 0, sign * 80))
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _euler_to_quat(5, 0, 0))
    _kf_quat(action, dp_spine, frames, _euler_to_quat(5, 0, 0))
    for side in ["L", "R"]:
        dp_ear = f'pose.bones["Ear_{side}_Tip"].rotation_quaternion'
        _kf_quat(action, dp_ear, 0, _euler_to_quat(-15, 0, 0))
        _kf_quat(action, dp_ear, frames, _euler_to_quat(-15, 0, 0))


def _anim_dash_slam(action, arm_obj, frames):
    dash = frames // 3
    slam = 2 * frames // 3
    dp_hips = 'pose.bones["Hips"].location'
    _kf_loc(action, dp_hips, 0, (0, 0, 0))
    _kf_loc(action, dp_hips, dash, (0, -0.1, 0.05))
    _kf_loc(action, dp_hips, slam, (0, -0.15, -0.08))
    _kf_loc(action, dp_hips, frames, (0, 0, 0))
    dp_spine = 'pose.bones["Spine"].rotation_quaternion'
    _kf_quat(action, dp_spine, 0, _identity_quat())
    _kf_quat(action, dp_spine, dash, _euler_to_quat(20, 0, 0))
    _kf_quat(action, dp_spine, slam, _euler_to_quat(-30, 0, 0))
    _kf_quat(action, dp_spine, frames, _identity_quat())
    for side in ["L", "R"]:
        sign = 1 if side == "L" else -1
        dp_arm = f'pose.bones["UpperArm_{side}"].rotation_quaternion'
        _kf_quat(action, dp_arm, dash, _euler_to_quat(-40, 0, sign * 10))
        _kf_quat(action, dp_arm, slam, _euler_to_quat(30, 0, sign * -20))


ANIM_GENERATORS = {
    "ability_cast": _anim_ability_cast,
    "attack_1": _anim_attack_1,
    "attack_2": _anim_attack_2,
    "attack_3": _anim_attack_3,
    "breathing": _anim_breathing,
    "dash_slam": _anim_dash_slam,
    "defeat": _anim_defeat,
    "dodge": _anim_dodge,
    "fall": _anim_fall,
    "fall_glide": _anim_fall_glide,
    "heavy_strike": _anim_heavy_strike,
    "hit_reaction": _anim_hit_reaction,
    "hit_stagger": _anim_hit_stagger,
    "idle": _anim_idle,
    "jump": _anim_jump,
    "landing": _anim_landing,
    "parry": _anim_parry,
    "roar": _anim_roar,
    "run": _anim_run,
    "sprint": _anim_sprint,
    "victory": _anim_victory,
    "walk": _anim_walk,
}


def bake_animations(arm_obj):
    """Bake all 22 animation clips."""
    global _anim_arm_obj
    _anim_arm_obj = arm_obj

    bpy.context.view_layer.objects.active = arm_obj
    arm_obj.select_set(True)

    if not arm_obj.animation_data:
        arm_obj.animation_data_create()

    for bone in arm_obj.pose.bones:
        bone.rotation_mode = 'QUATERNION'

    clip_durations = {
        "idle": 90, "walk": 60, "run": 40, "sprint": 36,
        "jump": 30, "landing": 24, "fall": 45, "fall_glide": 60,
        "attack_1": 24, "attack_2": 24, "attack_3": 30,
        "heavy_strike": 36, "dodge": 20, "parry": 18,
        "hit_reaction": 18, "hit_stagger": 30, "defeat": 60,
        "victory": 72, "roar": 36, "ability_cast": 42,
        "breathing": 60, "dash_slam": 36,
    }

    for clip_name in CLIP_NAMES:
        frames = clip_durations.get(clip_name, 30)
        action = bpy.data.actions.new(name=clip_name)
        action.use_fake_user = True

        arm_obj.animation_data.action = action

        # Reset all pose bones to identity before each clip
        for bone in arm_obj.pose.bones:
            bone.rotation_quaternion = (1, 0, 0, 0)
            bone.location = (0, 0, 0)
            bone.scale = (1, 1, 1)

        _ensure_channels(action, arm_obj, frames)

        gen_fn = ANIM_GENERATORS.get(clip_name)
        if gen_fn:
            gen_fn(action, arm_obj, frames)

        # Set bezier interpolation on all keyframes via the layered animation system
        if action.layers:
            for strip in action.layers[0].strips:
                if hasattr(strip, 'channelbags'):
                    for cb in strip.channelbags:
                        for fc in cb.fcurves:
                            for kp in fc.keyframe_points:
                                kp.interpolation = 'BEZIER'

        print(f"  Clip: {clip_name} ({frames} frames)")

    print(f"  Total clips baked: {len(CLIP_NAMES)}")


def export_glb(mesh_obj, arm_obj, out_path):
    """Export the rigged character as GLB."""
    bpy.ops.object.select_all(action='DESELECT')
    arm_obj.select_set(True)
    mesh_obj.select_set(True)
    bpy.context.view_layer.objects.active = arm_obj

    os.makedirs(os.path.dirname(out_path), exist_ok=True)

    bpy.ops.export_scene.gltf(
        filepath=out_path,
        export_format='GLB',
        use_selection=True,
        export_animations=True,
        export_skins=True,
        export_morph=True,
        export_morph_normal=False,
        export_morph_tangent=False,
        export_yup=True,
        export_apply=False,
        export_texcoords=True,
        export_normals=True,
        export_materials='EXPORT',
    )

    size = os.path.getsize(out_path)
    print(f"\n  Exported: {out_path}")
    print(f"  File size: {size:,} bytes")


def main():
    print("=" * 60)
    print("Roxy Sparks — Blender-era Rig Pipeline")
    print("=" * 60)

    print(f"\n[1/7] Clearing scene...")
    clear_scene()

    print(f"\n[2/7] Importing Roxy mesh from legacy GLB...")
    mesh_obj = import_roxy_glb(INPUT_GLB)

    print(f"\n[3/7] Normalizing mesh...")
    normalize_mesh(mesh_obj)

    print(f"\n[4/7] Subdividing mesh for quality...")
    subdivide_mesh(mesh_obj, min_verts=6000)

    print(f"\n[5/7] Building canonical 36-joint armature and weighting...")
    arm_obj = build_canonical_armature()
    weight_mesh_to_armature(mesh_obj, arm_obj)

    print(f"\n[6/7] Adding facial morph targets...")
    add_facial_morph_targets(mesh_obj)

    print(f"\n[7/7] Baking 22 animation clips...")
    bake_animations(arm_obj)

    print(f"\n[Export] Writing production GLB...")
    export_glb(mesh_obj, arm_obj, OUT_PATH)

    print("\n" + "=" * 60)
    print("Roxy Sparks rigging complete!")
    print("=" * 60)


if __name__ == "__main__":
    main()

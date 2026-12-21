#!/usr/bin/env python3
"""Headless Blender pipeline — builds next-gen PBR-textured, armature-rigged GLB assets.

Run:  blender --background --python scripts/blender/build_nextgen_assets.py

Generates:
  assets/models/characters/bobs_bunny.glb        (rigged, 22 clips)
  assets/models/characters/roxy_sparks.glb        (rigged, 22 clips)
  assets/models/villains/sly_scout_fox.glb        (rigged, 22 clips)
  assets/models/villains/wrench_fox.glb           (rigged, 22 clips)
  assets/models/villains/don_foxone.glb           (rigged, 22 clips)
  assets/models/worlds/cosmic_court_arena.glb     (static)
  assets/models/worlds/world_01_new_carrot_city.glb (static)
  assets/models/sky/sky_dome.glb                  (static)
  assets/models/sky/cloud_ring.glb                (static)
"""

import bpy
import bmesh
import math
import os
import sys
from mathutils import Vector, Matrix, Euler, Quaternion

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS_DIR = os.path.join(REPO_ROOT, "assets", "models")
TEX_RES = 512
FPS = 30
CLIP_DURATION = 1.0
CLIP_FRAMES = int(FPS * CLIP_DURATION)

CLIP_NAMES = [
    "ability_cast", "attack_1", "attack_2", "attack_3", "breathing",
    "defeat", "dodge", "fall", "heavy_strike", "hit_reaction",
    "idle", "jump", "landing", "parry", "roar",
    "run", "sprint", "victory", "walk", "fall_glide",
    "dash_slam", "hit_stagger",
]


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
    for block in bpy.data.images:
        bpy.data.images.remove(block)
    for block in bpy.data.armatures:
        bpy.data.armatures.remove(block)
    for block in bpy.data.actions:
        bpy.data.actions.remove(block)


def setup_cycles_cpu():
    bpy.context.scene.render.engine = 'CYCLES'
    bpy.context.scene.cycles.device = 'CPU'
    bpy.context.scene.cycles.samples = 4
    bpy.context.scene.render.fps = FPS


# ---------------------------------------------------------------------------
# PBR material helper
# ---------------------------------------------------------------------------

def create_pbr_material(name, base_color, metallic=0.0, roughness=0.5,
                        emissive=None, normal_strength=0.3):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    nodes.clear()

    out = nodes.new('ShaderNodeOutputMaterial')
    out.location = (600, 0)
    bsdf = nodes.new('ShaderNodeBsdfPrincipled')
    bsdf.location = (200, 0)
    bsdf.inputs['Base Color'].default_value = (*base_color[:3], 1.0)
    bsdf.inputs['Metallic'].default_value = metallic
    bsdf.inputs['Roughness'].default_value = roughness
    links.new(bsdf.outputs['BSDF'], out.inputs['Surface'])

    if emissive:
        bsdf.inputs['Emission Color'].default_value = (*emissive[:3], 1.0)
        bsdf.inputs['Emission Strength'].default_value = 1.0

    noise = nodes.new('ShaderNodeTexNoise')
    noise.location = (-200, -200)
    noise.inputs['Scale'].default_value = 12.0
    noise.inputs['Detail'].default_value = 6.0
    bump = nodes.new('ShaderNodeBump')
    bump.location = (0, -200)
    bump.inputs['Strength'].default_value = normal_strength
    links.new(noise.outputs['Fac'], bump.inputs['Height'])
    links.new(bump.outputs['Normal'], bsdf.inputs['Normal'])

    return mat


def bake_pbr_textures(obj, mat):
    """Bake albedo, roughness, normal, and emissive maps into embedded images."""
    bpy.context.view_layer.objects.active = obj
    obj.select_set(True)
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links

    bsdf = None
    for n in nodes:
        if n.type == 'BSDF_PRINCIPLED':
            bsdf = n
            break
    if not bsdf:
        return

    baked = {}
    for map_name, bake_type, pass_filter in [
        ('albedo', 'DIFFUSE', {'COLOR'}),
        ('roughness', 'ROUGHNESS', set()),
        ('normal', 'NORMAL', set()),
        ('emit', 'EMIT', set()),
    ]:
        img_name = f"{mat.name}_{map_name}"
        img = bpy.data.images.new(img_name, TEX_RES, TEX_RES)
        tex_node = nodes.new('ShaderNodeTexImage')
        tex_node.image = img
        tex_node.location = (-400, 200)
        nodes.active = tex_node
        try:
            if bake_type == 'DIFFUSE':
                bpy.ops.object.bake(type=bake_type, pass_filter=pass_filter)
            else:
                bpy.ops.object.bake(type=bake_type)
            img.pack()
            baked[map_name] = (img, tex_node)
        except Exception:
            nodes.remove(tex_node)
            bpy.data.images.remove(img)

    if 'albedo' in baked:
        img, tex_node = baked['albedo']
        tex_node.location = (-400, 200)
        links.new(tex_node.outputs['Color'], bsdf.inputs['Base Color'])

    if 'normal' in baked:
        img, tex_node = baked['normal']
        tex_node.location = (-400, -100)
        tex_node.image.colorspace_settings.name = 'Non-Color'
        normal_map = nodes.new('ShaderNodeNormalMap')
        normal_map.location = (-100, -100)
        links.new(tex_node.outputs['Color'], normal_map.inputs['Color'])
        for n in nodes:
            if n.type == 'BUMP':
                nodes.remove(n)
                break
        links.new(normal_map.outputs['Normal'], bsdf.inputs['Normal'])

    for name in ('roughness', 'emit'):
        if name in baked:
            _, tex_node = baked[name]
            nodes.remove(tex_node)


# ---------------------------------------------------------------------------
# Mesh builders
# ---------------------------------------------------------------------------

def add_subdivided_cube(size, cuts=2, bevel_width=0.02):
    bpy.ops.mesh.primitive_cube_add(size=size)
    obj = bpy.context.active_object
    bpy.ops.object.mode_set(mode='EDIT')
    bpy.ops.mesh.subdivide(number_cuts=cuts)
    bpy.ops.mesh.select_all(action='SELECT')
    bpy.ops.transform.shrink_fatten(value=0)
    bpy.ops.object.mode_set(mode='OBJECT')
    mod = obj.modifiers.new('Subsurf', 'SUBSURF')
    mod.levels = 1
    mod.render_levels = 2
    bpy.ops.object.modifier_apply(modifier='Subsurf')
    if bevel_width > 0:
        bev = obj.modifiers.new('Bevel', 'BEVEL')
        bev.width = bevel_width
        bev.segments = 2
        bpy.ops.object.modifier_apply(modifier='Bevel')
    return obj


def add_uv_sphere(radius, segments=16, rings=12):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=radius, segments=segments, ring_count=rings)
    obj = bpy.context.active_object
    bpy.ops.object.shade_smooth()
    return obj


def add_cylinder(radius, depth, vertices=16):
    bpy.ops.mesh.primitive_cylinder_add(radius=radius, depth=depth, vertices=vertices)
    obj = bpy.context.active_object
    bpy.ops.object.shade_smooth()
    return obj


def add_torus(major_r, minor_r, major_seg=24, minor_seg=12):
    bpy.ops.mesh.primitive_torus_add(
        major_radius=major_r, minor_radius=minor_r,
        major_segments=major_seg, minor_segments=minor_seg)
    obj = bpy.context.active_object
    bpy.ops.object.shade_smooth()
    return obj


def auto_uv(obj):
    bpy.context.view_layer.objects.active = obj
    obj.select_set(True)
    bpy.ops.object.mode_set(mode='EDIT')
    bpy.ops.mesh.select_all(action='SELECT')
    bpy.ops.uv.smart_project(angle_limit=math.radians(66))
    bpy.ops.object.mode_set(mode='OBJECT')


def join_objects(objects, name):
    if not objects:
        return None
    bpy.ops.object.select_all(action='DESELECT')
    for o in objects:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objects[0]
    bpy.ops.object.join()
    result = bpy.context.active_object
    result.name = name
    result.data.name = name
    return result


# ---------------------------------------------------------------------------
# Character armature builder
# ---------------------------------------------------------------------------

BUNNY_BONES = [
    ("pelvis", None, (0, 0, 0.75), (0, 0, 0.9)),
    ("spine_01", "pelvis", (0, 0, 0.9), (0, 0, 1.1)),
    ("spine_02", "spine_01", (0, 0, 1.1), (0, 0, 1.3)),
    ("chest", "spine_02", (0, 0, 1.3), (0, 0, 1.5)),
    ("neck", "chest", (0, 0, 1.5), (0, 0, 1.6)),
    ("head", "neck", (0, 0, 1.6), (0, 0, 1.85)),
    ("jaw", "head", (0, 0.08, 1.7), (0, 0.12, 1.65)),
    ("ear_L", "head", (-0.08, -0.02, 1.85), (-0.1, -0.02, 2.15)),
    ("ear_R", "head", (0.08, -0.02, 1.85), (0.1, -0.02, 2.15)),
    ("clavicle_L", "chest", (0, 0, 1.45), (-0.15, 0, 1.45)),
    ("upper_arm_L", "clavicle_L", (-0.15, 0, 1.45), (-0.38, 0, 1.3)),
    ("forearm_L", "upper_arm_L", (-0.38, 0, 1.3), (-0.55, 0, 1.1)),
    ("hand_L", "forearm_L", (-0.55, 0, 1.1), (-0.62, 0, 1.0)),
    ("finger_01_L", "hand_L", (-0.62, 0, 1.0), (-0.68, 0, 0.97)),
    ("finger_02_L", "hand_L", (-0.62, 0.02, 1.0), (-0.68, 0.02, 0.97)),
    ("thumb_L", "hand_L", (-0.60, -0.04, 1.02), (-0.63, -0.06, 1.0)),
    ("clavicle_R", "chest", (0, 0, 1.45), (0.15, 0, 1.45)),
    ("upper_arm_R", "clavicle_R", (0.15, 0, 1.45), (0.38, 0, 1.3)),
    ("forearm_R", "upper_arm_R", (0.38, 0, 1.3), (0.55, 0, 1.1)),
    ("hand_R", "forearm_R", (0.55, 0, 1.1), (0.62, 0, 1.0)),
    ("finger_01_R", "hand_R", (0.62, 0, 1.0), (0.68, 0, 0.97)),
    ("finger_02_R", "hand_R", (0.62, 0.02, 1.0), (0.68, 0.02, 0.97)),
    ("thumb_R", "hand_R", (0.60, -0.04, 1.02), (0.63, -0.06, 1.0)),
    ("thigh_L", "pelvis", (-0.1, 0, 0.75), (-0.12, 0, 0.42)),
    ("shin_L", "thigh_L", (-0.12, 0, 0.42), (-0.12, 0, 0.1)),
    ("foot_L", "shin_L", (-0.12, 0, 0.1), (-0.12, 0.08, 0.02)),
    ("toe_L", "foot_L", (-0.12, 0.08, 0.02), (-0.12, 0.14, 0.0)),
    ("thigh_R", "pelvis", (0.1, 0, 0.75), (0.12, 0, 0.42)),
    ("shin_R", "thigh_R", (0.12, 0, 0.42), (0.12, 0, 0.1)),
    ("foot_R", "shin_R", (0.12, 0, 0.1), (0.12, 0.08, 0.02)),
    ("toe_R", "foot_R", (0.12, 0.08, 0.02), (0.12, 0.14, 0.0)),
    ("socket_head", "head", (0, 0, 1.82), (0, 0, 1.84)),
    ("socket_hand_L", "hand_L", (-0.62, 0, 1.0), (-0.63, 0, 0.99)),
    ("socket_hand_R", "hand_R", (0.62, 0, 1.0), (0.63, 0, 0.99)),
    ("socket_back", "chest", (0, -0.1, 1.4), (0, -0.11, 1.4)),
    ("socket_hip_L", "pelvis", (-0.15, 0, 0.72), (-0.16, 0, 0.72)),
    ("socket_hip_R", "pelvis", (0.15, 0, 0.72), (0.16, 0, 0.72)),
]

FOX_BONES = [b for b in BUNNY_BONES if 'ear' not in b[0]] + [
    ("tail_01", "pelvis", (0, -0.08, 0.78), (0, -0.22, 0.85)),
    ("tail_02", "tail_01", (0, -0.22, 0.85), (0, -0.38, 0.95)),
    ("tail_03", "tail_02", (0, -0.38, 0.95), (0, -0.52, 1.0)),
]


def build_armature(name, bone_defs):
    arm_data = bpy.data.armatures.new(f"{name}_Armature")
    arm_obj = bpy.data.objects.new(f"{name}_Armature", arm_data)
    bpy.context.collection.objects.link(arm_obj)
    bpy.context.view_layer.objects.active = arm_obj
    bpy.ops.object.mode_set(mode='EDIT')

    bone_map = {}
    for bname, parent_name, head, tail in bone_defs:
        eb = arm_data.edit_bones.new(bname)
        eb.head = Vector(head)
        eb.tail = Vector(tail)
        if parent_name and parent_name in bone_map:
            eb.parent = bone_map[parent_name]
            eb.use_connect = (parent_name not in ('head', 'chest', 'pelvis', 'hand_L', 'hand_R', 'foot_L', 'foot_R'))
        bone_map[bname] = eb

    bpy.ops.object.mode_set(mode='OBJECT')
    return arm_obj


# ---------------------------------------------------------------------------
# Animation clip builder
# ---------------------------------------------------------------------------

def _rot_key(bone_name, frame, angle_deg, axis='X'):
    axes = {'X': (1, 0, 0), 'Y': (0, 1, 0), 'Z': (0, 0, 1)}
    q = Quaternion(Vector(axes[axis]), math.radians(angle_deg))
    return (bone_name, frame, q)


def create_clip_keyframes(clip_name, is_fox=False):
    """Return list of (bone_name, frame, quaternion) for one clip."""
    kf = []
    mid = CLIP_FRAMES // 2

    if clip_name == "idle":
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid, 3), _rot_key("spine_01", CLIP_FRAMES, 0)]
        kf += [_rot_key("head", 0, 0), _rot_key("head", mid, -2, 'Y'), _rot_key("head", CLIP_FRAMES, 0)]
        if not is_fox:
            kf += [_rot_key("ear_L", 0, 0), _rot_key("ear_L", mid, 8), _rot_key("ear_L", CLIP_FRAMES, 0)]
            kf += [_rot_key("ear_R", 0, 0), _rot_key("ear_R", mid, -8), _rot_key("ear_R", CLIP_FRAMES, 0)]
        else:
            kf += [_rot_key("tail_01", 0, 0, 'Y'), _rot_key("tail_01", mid, 15, 'Y'), _rot_key("tail_01", CLIP_FRAMES, 0, 'Y')]
    elif clip_name == "run":
        kf += [_rot_key("thigh_L", 0, -30), _rot_key("thigh_L", mid, 30), _rot_key("thigh_L", CLIP_FRAMES, -30)]
        kf += [_rot_key("thigh_R", 0, 30), _rot_key("thigh_R", mid, -30), _rot_key("thigh_R", CLIP_FRAMES, 30)]
        kf += [_rot_key("shin_L", 0, 20), _rot_key("shin_L", mid, 60), _rot_key("shin_L", CLIP_FRAMES, 20)]
        kf += [_rot_key("shin_R", 0, 60), _rot_key("shin_R", mid, 20), _rot_key("shin_R", CLIP_FRAMES, 60)]
        kf += [_rot_key("upper_arm_L", 0, 20), _rot_key("upper_arm_L", mid, -20), _rot_key("upper_arm_L", CLIP_FRAMES, 20)]
        kf += [_rot_key("upper_arm_R", 0, -20), _rot_key("upper_arm_R", mid, 20), _rot_key("upper_arm_R", CLIP_FRAMES, -20)]
        kf += [_rot_key("spine_01", 0, 5), _rot_key("spine_01", mid, -5), _rot_key("spine_01", CLIP_FRAMES, 5)]
    elif clip_name == "jump":
        kf += [_rot_key("thigh_L", 0, 0), _rot_key("thigh_L", mid, -45), _rot_key("thigh_L", CLIP_FRAMES, 0)]
        kf += [_rot_key("thigh_R", 0, 0), _rot_key("thigh_R", mid, -45), _rot_key("thigh_R", CLIP_FRAMES, 0)]
        kf += [_rot_key("upper_arm_L", 0, 0), _rot_key("upper_arm_L", mid, -60), _rot_key("upper_arm_L", CLIP_FRAMES, 0)]
        kf += [_rot_key("upper_arm_R", 0, 0), _rot_key("upper_arm_R", mid, -60), _rot_key("upper_arm_R", CLIP_FRAMES, 0)]
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid, -10), _rot_key("spine_01", CLIP_FRAMES, 0)]
    elif clip_name == "sprint":
        kf += [_rot_key("thigh_L", 0, -40), _rot_key("thigh_L", mid, 40), _rot_key("thigh_L", CLIP_FRAMES, -40)]
        kf += [_rot_key("thigh_R", 0, 40), _rot_key("thigh_R", mid, -40), _rot_key("thigh_R", CLIP_FRAMES, 40)]
        kf += [_rot_key("shin_L", 0, 30), _rot_key("shin_L", mid, 70), _rot_key("shin_L", CLIP_FRAMES, 30)]
        kf += [_rot_key("shin_R", 0, 70), _rot_key("shin_R", mid, 30), _rot_key("shin_R", CLIP_FRAMES, 70)]
        kf += [_rot_key("upper_arm_L", 0, 30), _rot_key("upper_arm_L", mid, -30), _rot_key("upper_arm_L", CLIP_FRAMES, 30)]
        kf += [_rot_key("upper_arm_R", 0, -30), _rot_key("upper_arm_R", mid, 30), _rot_key("upper_arm_R", CLIP_FRAMES, -30)]
        kf += [_rot_key("chest", 0, 8, 'Y'), _rot_key("chest", mid, -8, 'Y'), _rot_key("chest", CLIP_FRAMES, 8, 'Y')]
    elif clip_name == "walk":
        kf += [_rot_key("thigh_L", 0, -20), _rot_key("thigh_L", mid, 20), _rot_key("thigh_L", CLIP_FRAMES, -20)]
        kf += [_rot_key("thigh_R", 0, 20), _rot_key("thigh_R", mid, -20), _rot_key("thigh_R", CLIP_FRAMES, 20)]
        kf += [_rot_key("upper_arm_L", 0, 15), _rot_key("upper_arm_L", mid, -15), _rot_key("upper_arm_L", CLIP_FRAMES, 15)]
        kf += [_rot_key("upper_arm_R", 0, -15), _rot_key("upper_arm_R", mid, 15), _rot_key("upper_arm_R", CLIP_FRAMES, -15)]
    elif clip_name == "breathing":
        kf += [_rot_key("chest", 0, 0), _rot_key("chest", mid, 4), _rot_key("chest", CLIP_FRAMES, 0)]
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid, 2), _rot_key("spine_01", CLIP_FRAMES, 0)]
    elif clip_name == "defeat":
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", CLIP_FRAMES, 60)]
        kf += [_rot_key("head", 0, 0), _rot_key("head", CLIP_FRAMES, 30)]
        kf += [_rot_key("thigh_L", 0, 0), _rot_key("thigh_L", CLIP_FRAMES, -80)]
        kf += [_rot_key("thigh_R", 0, 0), _rot_key("thigh_R", CLIP_FRAMES, -80)]
    elif clip_name in ("attack_1", "attack_2", "attack_3"):
        swing = {"attack_1": 50, "attack_2": 60, "attack_3": 70}[clip_name]
        kf += [_rot_key("upper_arm_R", 0, 0), _rot_key("upper_arm_R", mid//2, -swing),
               _rot_key("upper_arm_R", mid, swing//2), _rot_key("upper_arm_R", CLIP_FRAMES, 0)]
        kf += [_rot_key("chest", 0, 0, 'Y'), _rot_key("chest", mid//2, -20, 'Y'), _rot_key("chest", CLIP_FRAMES, 0, 'Y')]
    elif clip_name == "ability_cast":
        kf += [_rot_key("upper_arm_L", 0, 0), _rot_key("upper_arm_L", mid, -70), _rot_key("upper_arm_L", CLIP_FRAMES, 0)]
        kf += [_rot_key("upper_arm_R", 0, 0), _rot_key("upper_arm_R", mid, -70), _rot_key("upper_arm_R", CLIP_FRAMES, 0)]
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid, -15), _rot_key("spine_01", CLIP_FRAMES, 0)]
    elif clip_name == "dodge":
        kf += [_rot_key("pelvis", 0, 0, 'Y'), _rot_key("pelvis", mid, 45, 'Y'), _rot_key("pelvis", CLIP_FRAMES, 0, 'Y')]
        kf += [_rot_key("thigh_L", 0, 0), _rot_key("thigh_L", mid, -30), _rot_key("thigh_L", CLIP_FRAMES, 0)]
    elif clip_name == "fall":
        kf += [_rot_key("thigh_L", 0, 0), _rot_key("thigh_L", CLIP_FRAMES, -20)]
        kf += [_rot_key("thigh_R", 0, 0), _rot_key("thigh_R", CLIP_FRAMES, -20)]
        kf += [_rot_key("upper_arm_L", 0, 0), _rot_key("upper_arm_L", CLIP_FRAMES, -40)]
        kf += [_rot_key("upper_arm_R", 0, 0), _rot_key("upper_arm_R", CLIP_FRAMES, -40)]
    elif clip_name == "heavy_strike":
        kf += [_rot_key("upper_arm_R", 0, 20), _rot_key("upper_arm_R", mid//3, -80),
               _rot_key("upper_arm_R", mid, 10), _rot_key("upper_arm_R", CLIP_FRAMES, 0)]
        kf += [_rot_key("chest", 0, 0, 'Y'), _rot_key("chest", mid//3, -30, 'Y'), _rot_key("chest", CLIP_FRAMES, 0, 'Y')]
    elif clip_name == "hit_reaction":
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid//2, 20), _rot_key("spine_01", CLIP_FRAMES, 0)]
        kf += [_rot_key("head", 0, 0), _rot_key("head", mid//2, 15), _rot_key("head", CLIP_FRAMES, 0)]
    elif clip_name == "landing":
        kf += [_rot_key("thigh_L", 0, -30), _rot_key("thigh_L", mid, -50), _rot_key("thigh_L", CLIP_FRAMES, 0)]
        kf += [_rot_key("thigh_R", 0, -30), _rot_key("thigh_R", mid, -50), _rot_key("thigh_R", CLIP_FRAMES, 0)]
        kf += [_rot_key("shin_L", 0, 40), _rot_key("shin_L", mid, 60), _rot_key("shin_L", CLIP_FRAMES, 0)]
        kf += [_rot_key("shin_R", 0, 40), _rot_key("shin_R", mid, 60), _rot_key("shin_R", CLIP_FRAMES, 0)]
    elif clip_name == "parry":
        kf += [_rot_key("forearm_L", 0, 0), _rot_key("forearm_L", mid//2, -60), _rot_key("forearm_L", CLIP_FRAMES, 0)]
        kf += [_rot_key("upper_arm_L", 0, 0), _rot_key("upper_arm_L", mid//2, -30), _rot_key("upper_arm_L", CLIP_FRAMES, 0)]
    elif clip_name == "roar":
        kf += [_rot_key("jaw", 0, 0), _rot_key("jaw", mid, -25), _rot_key("jaw", CLIP_FRAMES, 0)]
        kf += [_rot_key("chest", 0, 0), _rot_key("chest", mid, -10), _rot_key("chest", CLIP_FRAMES, 0)]
        kf += [_rot_key("upper_arm_L", 0, 0), _rot_key("upper_arm_L", mid, -40), _rot_key("upper_arm_L", CLIP_FRAMES, 0)]
        kf += [_rot_key("upper_arm_R", 0, 0), _rot_key("upper_arm_R", mid, -40), _rot_key("upper_arm_R", CLIP_FRAMES, 0)]
    elif clip_name == "victory":
        kf += [_rot_key("upper_arm_L", 0, 0), _rot_key("upper_arm_L", mid, -90), _rot_key("upper_arm_L", CLIP_FRAMES, 0)]
        kf += [_rot_key("upper_arm_R", 0, 0), _rot_key("upper_arm_R", mid, -90), _rot_key("upper_arm_R", CLIP_FRAMES, 0)]
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid, -10), _rot_key("spine_01", CLIP_FRAMES, 0)]
    elif clip_name == "fall_glide":
        kf += [_rot_key("upper_arm_L", 0, -80), _rot_key("upper_arm_L", mid, -85), _rot_key("upper_arm_L", CLIP_FRAMES, -80)]
        kf += [_rot_key("upper_arm_R", 0, -80), _rot_key("upper_arm_R", mid, -85), _rot_key("upper_arm_R", CLIP_FRAMES, -80)]
        kf += [_rot_key("thigh_L", 0, -15), _rot_key("thigh_L", mid, -10), _rot_key("thigh_L", CLIP_FRAMES, -15)]
    elif clip_name == "dash_slam":
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid//3, -30),
               _rot_key("spine_01", mid, 15), _rot_key("spine_01", CLIP_FRAMES, 0)]
        kf += [_rot_key("upper_arm_R", 0, 0), _rot_key("upper_arm_R", mid//3, -90),
               _rot_key("upper_arm_R", mid, 20), _rot_key("upper_arm_R", CLIP_FRAMES, 0)]
    elif clip_name == "hit_stagger":
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid//2, 30), _rot_key("spine_01", CLIP_FRAMES, 10)]
        kf += [_rot_key("thigh_L", 0, 0), _rot_key("thigh_L", mid, -15), _rot_key("thigh_L", CLIP_FRAMES, 0)]

    if not kf:
        kf += [_rot_key("spine_01", 0, 0), _rot_key("spine_01", mid, 2), _rot_key("spine_01", CLIP_FRAMES, 0)]

    return kf


def apply_all_animations(arm_obj, is_fox=False):
    for clip_name in CLIP_NAMES:
        action = bpy.data.actions.new(clip_name)
        kf_list = create_clip_keyframes(clip_name, is_fox)
        bone_names_in_arm = set(b.name for b in arm_obj.data.bones)
        for bone_name, frame, quat in kf_list:
            if bone_name not in bone_names_in_arm:
                continue
            data_path = f'pose.bones["{bone_name}"].rotation_quaternion'
            for ci in range(4):
                fc = action.fcurves.find(data_path, index=ci)
                if fc is None:
                    fc = action.fcurves.new(data_path, index=ci)
                fc.keyframe_points.insert(frame, quat[ci], options={'FAST'})
            pb = arm_obj.pose.bones.get(bone_name)
            if pb:
                pb.rotation_mode = 'QUATERNION'

        for fc in action.fcurves:
            for kp in fc.keyframe_points:
                kp.interpolation = 'LINEAR'

        if not arm_obj.animation_data:
            arm_obj.animation_data_create()

    nla = arm_obj.animation_data
    for i, clip_name in enumerate(CLIP_NAMES):
        act = bpy.data.actions.get(clip_name)
        if act:
            track = nla.nla_tracks.new()
            track.name = clip_name
            strip = track.strips.new(clip_name, int(i * CLIP_FRAMES), act)
            strip.name = clip_name
            strip.frame_end = strip.frame_start + CLIP_FRAMES


# ---------------------------------------------------------------------------
# Character mesh body builder
# ---------------------------------------------------------------------------

def build_character_body(name, body_color, accent_color, is_fox=False, special_features=None):
    parts = []
    body_mat = create_pbr_material(f"{name}_body", body_color, roughness=0.65, normal_strength=0.2)
    accent_mat = create_pbr_material(f"{name}_accent", accent_color, roughness=0.5, normal_strength=0.15)

    # Torso
    torso = add_subdivided_cube(0.5, cuts=2, bevel_width=0.015)
    torso.scale = (0.6, 0.45, 0.8)
    torso.location = (0, 0, 1.1)
    bpy.ops.object.transform_apply(location=True, scale=True)
    torso.data.materials.append(body_mat)
    parts.append(torso)

    # Head
    head = add_uv_sphere(0.2, segments=20, rings=14)
    head.location = (0, 0, 1.72)
    bpy.ops.object.transform_apply(location=True)
    head.data.materials.append(body_mat)
    parts.append(head)

    # Eyes
    for sx in (-0.065, 0.065):
        eye = add_uv_sphere(0.035, segments=10, rings=8)
        eye.location = (sx, 0.16, 1.76)
        bpy.ops.object.transform_apply(location=True)
        eye_mat = create_pbr_material(f"{name}_eye_{sx:.0f}", (0.95, 0.95, 0.98), roughness=0.1)
        eye.data.materials.append(eye_mat)
        parts.append(eye)
        pupil = add_uv_sphere(0.018, segments=8, rings=6)
        pupil.location = (sx, 0.185, 1.76)
        bpy.ops.object.transform_apply(location=True)
        pupil_mat = create_pbr_material(f"{name}_pupil_{sx:.0f}", (0.02, 0.02, 0.05), roughness=0.3)
        pupil.data.materials.append(pupil_mat)
        parts.append(pupil)

    if not is_fox:
        for sx in (-0.08, 0.08):
            ear = add_subdivided_cube(0.12, cuts=1, bevel_width=0.01)
            ear.scale = (0.3, 0.2, 1.8)
            ear.location = (sx, -0.02, 2.0)
            bpy.ops.object.transform_apply(location=True, scale=True)
            ear.data.materials.append(accent_mat)
            parts.append(ear)
    else:
        for sx in (-0.1, 0.1):
            ear = add_subdivided_cube(0.08, cuts=1, bevel_width=0.008)
            ear.scale = (0.6, 0.4, 0.5)
            ear.location = (sx, -0.03, 1.9)
            bpy.ops.object.transform_apply(location=True, scale=True)
            ear.data.materials.append(accent_mat)
            parts.append(ear)
        # Tail
        for ti in range(3):
            seg_r = 0.06 - ti * 0.012
            tail = add_cylinder(seg_r, 0.15, vertices=10)
            tail.location = (0, -0.1 - ti * 0.14, 0.82 + ti * 0.08)
            tail.rotation_euler = (math.radians(50 + ti * 10), 0, 0)
            bpy.ops.object.transform_apply(location=True, rotation=True)
            tail.data.materials.append(accent_mat)
            parts.append(tail)

    # Arms
    for sx, sign in [(-1, "L"), (1, "R")]:
        upper = add_cylinder(0.045, 0.3, vertices=10)
        upper.location = (sx * 0.32, 0, 1.38)
        upper.rotation_euler = (0, 0, sx * math.radians(10))
        bpy.ops.object.transform_apply(location=True, rotation=True)
        upper.data.materials.append(body_mat)
        parts.append(upper)
        forearm = add_cylinder(0.038, 0.28, vertices=10)
        forearm.location = (sx * 0.42, 0, 1.12)
        bpy.ops.object.transform_apply(location=True)
        forearm.data.materials.append(body_mat)
        parts.append(forearm)
        hand = add_uv_sphere(0.04, segments=8, rings=6)
        hand.location = (sx * 0.48, 0, 0.96)
        bpy.ops.object.transform_apply(location=True)
        glove_mat = create_pbr_material(f"{name}_glove_{sign}", accent_color, roughness=0.4)
        hand.data.materials.append(glove_mat)
        parts.append(hand)

    # Legs
    for sx, sign in [(-1, "L"), (1, "R")]:
        thigh = add_cylinder(0.055, 0.35, vertices=10)
        thigh.location = (sx * 0.11, 0, 0.58)
        bpy.ops.object.transform_apply(location=True)
        thigh.data.materials.append(body_mat)
        parts.append(thigh)
        shin = add_cylinder(0.042, 0.32, vertices=10)
        shin.location = (sx * 0.11, 0, 0.26)
        bpy.ops.object.transform_apply(location=True)
        shin.data.materials.append(body_mat)
        parts.append(shin)
        foot = add_subdivided_cube(0.09, cuts=1, bevel_width=0.008)
        foot.scale = (0.8, 1.6, 0.4)
        foot.location = (sx * 0.11, 0.04, 0.05)
        bpy.ops.object.transform_apply(location=True, scale=True)
        shoe_mat = create_pbr_material(f"{name}_shoe_{sign}", accent_color, roughness=0.55)
        foot.data.materials.append(shoe_mat)
        parts.append(foot)

    if special_features:
        if 'backpack' in special_features:
            bp = add_subdivided_cube(0.18, cuts=1, bevel_width=0.01)
            bp.scale = (0.7, 0.5, 0.6)
            bp.location = (0, -0.18, 1.2)
            bpy.ops.object.transform_apply(location=True, scale=True)
            bp_mat = create_pbr_material(f"{name}_backpack", special_features['backpack'], metallic=0.2, roughness=0.4)
            bp.data.materials.append(bp_mat)
            parts.append(bp)
        if 'goggles' in special_features:
            gog = add_torus(0.06, 0.015, major_seg=16, minor_seg=8)
            gog.location = (0, 0.17, 1.78)
            gog.rotation_euler = (math.radians(90), 0, 0)
            bpy.ops.object.transform_apply(location=True, rotation=True)
            gog_mat = create_pbr_material(f"{name}_goggles", special_features['goggles'], metallic=0.5, roughness=0.2)
            gog.data.materials.append(gog_mat)
            parts.append(gog)
        if 'hat' in special_features:
            hat = add_cylinder(0.14, 0.08, vertices=16)
            hat.location = (0, 0, 1.92)
            bpy.ops.object.transform_apply(location=True)
            hat_mat = create_pbr_material(f"{name}_hat", special_features['hat'], roughness=0.4)
            hat.data.materials.append(hat_mat)
            brim = add_cylinder(0.19, 0.015, vertices=20)
            brim.location = (0, 0, 1.88)
            bpy.ops.object.transform_apply(location=True)
            brim.data.materials.append(hat_mat)
            parts.append(hat)
            parts.append(brim)

    mesh_obj = join_objects(parts, name)
    auto_uv(mesh_obj)
    return mesh_obj, body_mat


# ---------------------------------------------------------------------------
# Full character pipeline
# ---------------------------------------------------------------------------

def build_full_character(name, body_color, accent_color, is_fox=False, special_features=None, out_path=None):
    clear_scene()
    setup_cycles_cpu()

    mesh_obj, body_mat = build_character_body(name, body_color, accent_color, is_fox, special_features)
    bone_defs = FOX_BONES if is_fox else BUNNY_BONES
    arm_obj = build_armature(name, bone_defs)

    # Parent mesh to armature with automatic weights
    bpy.ops.object.select_all(action='DESELECT')
    mesh_obj.select_set(True)
    arm_obj.select_set(True)
    bpy.context.view_layer.objects.active = arm_obj
    bpy.ops.object.parent_set(type='ARMATURE_AUTO')

    apply_all_animations(arm_obj, is_fox)

    # Bake PBR textures
    bpy.ops.object.select_all(action='DESELECT')
    mesh_obj.select_set(True)
    bpy.context.view_layer.objects.active = mesh_obj
    for mat_slot in mesh_obj.material_slots:
        if mat_slot.material:
            try:
                bake_pbr_textures(mesh_obj, mat_slot.material)
            except Exception as e:
                print(f"  Bake warning for {mat_slot.material.name}: {e}")

    if out_path:
        export_glb(out_path)
    return arm_obj, mesh_obj


# ---------------------------------------------------------------------------
# Cosmic Court Arena
# ---------------------------------------------------------------------------

def build_cosmic_court_arena():
    clear_scene()
    setup_cycles_cpu()
    parts = []

    wood_mat = create_pbr_material("court_wood", (0.84, 0.58, 0.28), roughness=0.26, normal_strength=0.4)
    deck_mat = create_pbr_material("arena_deck", (0.08, 0.11, 0.20), metallic=0.35, roughness=0.45)
    neon_mat = create_pbr_material("neon_cyan", (0.14, 0.90, 0.98), roughness=0.2,
                                   emissive=(0.18, 0.85, 1.0))
    neon_gold = create_pbr_material("neon_gold", (1.0, 0.78, 0.18), metallic=0.4, roughness=0.25,
                                    emissive=(0.55, 0.40, 0.05))
    steel_mat = create_pbr_material("stanchion_steel", (0.18, 0.20, 0.26), metallic=0.75, roughness=0.35)
    glass_mat = create_pbr_material("glass_board", (0.82, 0.92, 1.0), metallic=0.1, roughness=0.12)
    rim_mat = create_pbr_material("rim_orange", (0.98, 0.36, 0.08), metallic=0.5, roughness=0.3)
    bleach_mat = create_pbr_material("bleacher", (0.16, 0.20, 0.32), metallic=0.15, roughness=0.65)
    line_mat = create_pbr_material("court_line", (0.96, 0.97, 1.0), roughness=0.4,
                                   emissive=(0.18, 0.18, 0.22))
    paint_mat = create_pbr_material("lane_paint", (0.14, 0.24, 0.52), roughness=0.35)
    jumbotron_mat = create_pbr_material("jumbotron", (0.05, 0.05, 0.08), metallic=0.2, roughness=0.3,
                                        emissive=(0.1, 0.4, 0.8))
    net_mat = create_pbr_material("net_white", (0.92, 0.92, 0.92), roughness=0.7)
    truss_mat = create_pbr_material("truss_steel", (0.22, 0.22, 0.25), metallic=0.65, roughness=0.4)

    # Outer deck
    deck = add_subdivided_cube(1.0, cuts=3, bevel_width=0.02)
    deck.scale = (38, 0.4, 24)
    deck.location = (0, -0.32, 0)
    bpy.ops.object.transform_apply(location=True, scale=True)
    deck.data.materials.append(deck_mat)
    parts.append(deck)

    # Continuous same-wood underlay, beneath the beveled planks and above the deck.
    bpy.ops.mesh.primitive_plane_add(size=1.0, location=(0, -0.04, 0))
    underlay=bpy.context.object
    underlay.rotation_euler=(math.radians(-90),0,0)
    underlay.scale=(28,15,1)
    bpy.ops.object.transform_apply(location=True,rotation=True,scale=True)
    underlay.data.materials.append(wood_mat)
    parts.append(underlay)

    # Hardwood court with beveled plank effect
    for plank_i in range(-7, 8):
        plank = add_subdivided_cube(1.0, cuts=1, bevel_width=0.005)
        plank.scale = (28, 0.12, 1.0)
        plank.location = (0, -0.06, plank_i * 1.0)
        bpy.ops.object.transform_apply(location=True, scale=True)
        plank.data.materials.append(wood_mat)
        parts.append(plank)

    # Neon border lines
    for z_pos in (-8.1, 8.1):
        line = add_subdivided_cube(1.0, cuts=1, bevel_width=0.008)
        line.scale = (30.2, 0.06, 0.28)
        line.location = (0, -0.11, z_pos)
        bpy.ops.object.transform_apply(location=True, scale=True)
        line.data.materials.append(neon_mat)
        parts.append(line)
    for x_pos in (-15.0, 15.0):
        line = add_subdivided_cube(1.0, cuts=1, bevel_width=0.008)
        line.scale = (0.28, 0.06, 16.4)
        line.location = (x_pos, -0.11, 0)
        bpy.ops.object.transform_apply(location=True, scale=True)
        line.data.materials.append(neon_mat)
        parts.append(line)

    # Key/lane zones
    for x_pos in (-11.2, 11.2):
        zone = add_subdivided_cube(1.0, cuts=1, bevel_width=0.003)
        zone.scale = (5.6, 0.01, 4.9)
        zone.location = (x_pos, 0.004, 0)
        bpy.ops.object.transform_apply(location=True, scale=True)
        zone.data.materials.append(paint_mat)
        parts.append(zone)

    # Court lines
    court_line_specs = [
        (0, 0.012, -7.45, 28, 0.012, 0.12),
        (0, 0.012, 7.45, 28, 0.012, 0.12),
        (-13.94, 0.012, 0, 0.12, 0.012, 15),
        (13.94, 0.012, 0, 0.12, 0.012, 15),
        (0, 0.012, 0, 0.14, 0.012, 15),
    ]
    for x, y, z, sx, sy, sz in court_line_specs:
        cl = add_subdivided_cube(1.0, cuts=0, bevel_width=0.003)
        cl.scale = (sx, sy, sz)
        cl.location = (x, y, z)
        bpy.ops.object.transform_apply(location=True, scale=True)
        cl.data.materials.append(line_mat)
        parts.append(cl)

    # Center circle
    cc = add_torus(2.35, 0.09, major_seg=32, minor_seg=8)
    cc.location = (0, 0.013, 0)
    cc.rotation_euler = (math.radians(90), 0, 0)
    bpy.ops.object.transform_apply(location=True, rotation=True)
    cc.data.materials.append(neon_mat)
    parts.append(cc)

    # Center emblem ring
    ce = add_torus(1.1, 0.14, major_seg=24, minor_seg=8)
    ce.location = (0, 0.014, 0)
    ce.rotation_euler = (math.radians(90), 0, 0)
    bpy.ops.object.transform_apply(location=True, rotation=True)
    ce.data.materials.append(neon_gold)
    parts.append(ce)

    # Free-throw circles
    for x_pos in (-8.4, 8.4):
        ftc = add_torus(1.77, 0.05, major_seg=24, minor_seg=6)
        ftc.location = (x_pos, 0.012, 0)
        ftc.rotation_euler = (math.radians(90), 0, 0)
        bpy.ops.object.transform_apply(location=True, rotation=True)
        ftc.data.materials.append(line_mat)
        parts.append(ftc)

    # Stanchions, backboards, rims, nets
    for d in (-1, 1):
        post_x = d * 13.7
        board_x = d * 12.95
        rim_x = d * 12.45
        post = add_cylinder(0.12, 3.7, vertices=12)
        post.location = (post_x, 1.85, 0)
        post.rotation_euler = (math.radians(90), 0, 0)
        bpy.ops.object.transform_apply(location=True, rotation=True)
        post.data.materials.append(steel_mat)
        parts.append(post)
        arm_cyl = add_cylinder(0.09, 0.95, vertices=8)
        arm_cyl.location = ((post_x + board_x) * 0.5, 3.45, 0)
        arm_cyl.rotation_euler = (0, math.radians(90), 0)
        bpy.ops.object.transform_apply(location=True, rotation=True)
        arm_cyl.data.materials.append(steel_mat)
        parts.append(arm_cyl)
        bb = add_subdivided_cube(1.0, cuts=1, bevel_width=0.008)
        bb.scale = (0.08, 1.25, 1.95)
        bb.location = (board_x, 3.45, 0)
        bpy.ops.object.transform_apply(location=True, scale=True)
        bb.data.materials.append(glass_mat)
        parts.append(bb)
        # Shooter square
        sq = add_subdivided_cube(1.0, cuts=0, bevel_width=0.003)
        sq.scale = (0.02, 0.48, 0.62)
        sq.location = (board_x - d * 0.045, 3.35, 0)
        bpy.ops.object.transform_apply(location=True, scale=True)
        sq.data.materials.append(rim_mat)
        parts.append(sq)
        rim = add_torus(0.31, 0.03, major_seg=20, minor_seg=8)
        rim.location = (rim_x, 3.05, 0)
        rim.rotation_euler = (math.radians(90), 0, 0)
        bpy.ops.object.transform_apply(location=True, rotation=True)
        rim.data.materials.append(rim_mat)
        parts.append(rim)
        # Net
        net = add_cylinder(0.29, 0.42, vertices=16)
        bpy.ops.object.mode_set(mode='EDIT')
        bm = bmesh.from_edit_mesh(net.data)
        for v in bm.verts:
            if v.co.z < -0.1:
                v.co.x *= 0.6
                v.co.y *= 0.6
        bmesh.update_edit_mesh(net.data)
        bpy.ops.object.mode_set(mode='OBJECT')
        net.location = (rim_x, 2.84, 0)
        net.rotation_euler = (math.radians(-90), 0, 0)
        bpy.ops.object.transform_apply(location=True, rotation=True)
        net.data.materials.append(net_mat)
        parts.append(net)

    # Tiered bleachers
    for tier in range(4):
        bl = add_subdivided_cube(1.0, cuts=1, bevel_width=0.015)
        bl.scale = (28, 0.55, 1.0)
        bl.location = (0, 0.35 + tier * 0.65, -9.8 - tier * 1.15)
        bpy.ops.object.transform_apply(location=True, scale=True)
        bl.data.materials.append(bleach_mat)
        parts.append(bl)

    # Floodlight trusses (4 corner towers)
    for lx, lz in [(-15.5, -9.5), (15.5, -9.5), (-15.5, 9.5), (15.5, 9.5)]:
        tower = add_cylinder(0.16, 7.2, vertices=8)
        tower.location = (lx, 3.6, lz)
        tower.rotation_euler = (math.radians(90), 0, 0)
        bpy.ops.object.transform_apply(location=True, rotation=True)
        tower.data.materials.append(truss_mat)
        parts.append(tower)
        flood = add_subdivided_cube(1.0, cuts=1, bevel_width=0.01)
        flood.scale = (1.15, 0.42, 0.85)
        flood.location = (lx, 7.2, lz)
        bpy.ops.object.transform_apply(location=True, scale=True)
        flood.data.materials.append(neon_mat)
        parts.append(flood)
        # Truss cross-braces
        for hy in (2.0, 4.5):
            brace = add_cylinder(0.04, 1.5, vertices=6)
            brace.location = (lx, hy, lz)
            brace.rotation_euler = (math.radians(90), 0, 0)
            bpy.ops.object.transform_apply(location=True, rotation=True)
            brace.data.materials.append(truss_mat)
            parts.append(brace)

    # Jumbotron scoreboard above center court
    jumb = add_subdivided_cube(1.0, cuts=2, bevel_width=0.02)
    jumb.scale = (4.0, 1.5, 2.5)
    jumb.location = (0, 8.5, 0)
    bpy.ops.object.transform_apply(location=True, scale=True)
    jumb.data.materials.append(jumbotron_mat)
    parts.append(jumb)

    arena = join_objects(parts, "cosmic_court_arena")
    auto_uv(arena)
    return arena


# ---------------------------------------------------------------------------
# Carrot City Plaza
# ---------------------------------------------------------------------------

def build_carrot_city():
    clear_scene()
    setup_cycles_cpu()
    parts = []

    ground_mat = create_pbr_material("ground", (0.35, 0.42, 0.28), roughness=0.75, normal_strength=0.4)
    sidewalk_mat = create_pbr_material("sidewalk", (0.72, 0.70, 0.68), roughness=0.65, normal_strength=0.5)
    road_mat = create_pbr_material("road", (0.18, 0.18, 0.20), roughness=0.7, normal_strength=0.3)
    brick_mat = create_pbr_material("brick", (0.65, 0.30, 0.22), roughness=0.75, normal_strength=0.6)
    glass_mat = create_pbr_material("building_glass", (0.6, 0.75, 0.9), metallic=0.1, roughness=0.1)
    roof_mat = create_pbr_material("roof", (0.35, 0.20, 0.15), roughness=0.6)
    lamp_mat = create_pbr_material("lamp_post", (0.12, 0.12, 0.14), metallic=0.6, roughness=0.35)
    lamp_glow = create_pbr_material("lamp_glow", (1.0, 0.85, 0.5), emissive=(0.9, 0.7, 0.3), roughness=0.2)
    tree_trunk = create_pbr_material("tree_trunk", (0.3, 0.2, 0.1), roughness=0.8, normal_strength=0.5)
    tree_canopy = create_pbr_material("tree_canopy", (0.15, 0.55, 0.18), roughness=0.65)
    fountain_mat = create_pbr_material("fountain_stone", (0.65, 0.63, 0.60), roughness=0.55, normal_strength=0.4)
    water_mat = create_pbr_material("water", (0.15, 0.4, 0.65), metallic=0.1, roughness=0.05)
    carrot_orange = create_pbr_material("carrot_tower", (1.0, 0.48, 0.06), roughness=0.35,
                                        emissive=(0.2, 0.08, 0.0), normal_strength=0.3)
    carrot_leaf = create_pbr_material("carrot_leaf", (0.18, 0.72, 0.22), roughness=0.5)

    # Ground plane
    ground = add_subdivided_cube(1.0, cuts=3, bevel_width=0.0)
    ground.scale = (56, 0.2, 56)
    ground.location = (0, -0.1, 0)
    bpy.ops.object.transform_apply(location=True, scale=True)
    ground.data.materials.append(ground_mat)
    parts.append(ground)

    # Roads (cross pattern)
    for rz in range(-24, 25, 12):
        road = add_subdivided_cube(1.0, cuts=1, bevel_width=0.0)
        road.scale = (56, 0.02, 4)
        road.location = (0, 0.01, rz)
        bpy.ops.object.transform_apply(location=True, scale=True)
        road.data.materials.append(road_mat)
        parts.append(road)
    for rx in range(-24, 25, 12):
        road = add_subdivided_cube(1.0, cuts=1, bevel_width=0.0)
        road.scale = (4, 0.02, 56)
        road.location = (rx, 0.01, 0)
        bpy.ops.object.transform_apply(location=True, scale=True)
        road.data.materials.append(road_mat)
        parts.append(road)

    # Beveled sidewalks along roads
    for rz in range(-24, 25, 12):
        for side in (-2.5, 2.5):
            sw = add_subdivided_cube(1.0, cuts=1, bevel_width=0.02)
            sw.scale = (56, 0.08, 1.2)
            sw.location = (0, 0.04, rz + side)
            bpy.ops.object.transform_apply(location=True, scale=True)
            sw.data.materials.append(sidewalk_mat)
            parts.append(sw)

    # Buildings in grid blocks
    building_positions = [
        (-18, -18, 5, 8, (0.65, 0.30, 0.22)),
        (-6, -18, 6, 10, (0.55, 0.50, 0.65)),
        (6, -18, 4, 6, (0.70, 0.35, 0.25)),
        (18, -18, 7, 12, (0.45, 0.45, 0.55)),
        (-18, -6, 5, 7, (0.60, 0.28, 0.20)),
        (18, -6, 6, 9, (0.50, 0.55, 0.70)),
        (-18, 6, 4, 6, (0.68, 0.32, 0.24)),
        (6, 6, 5, 8, (0.42, 0.42, 0.52)),
        (18, 6, 6, 11, (0.58, 0.48, 0.60)),
        (-18, 18, 7, 9, (0.62, 0.30, 0.22)),
        (-6, 18, 4, 7, (0.48, 0.52, 0.68)),
        (18, 18, 5, 8, (0.55, 0.35, 0.28)),
    ]
    for bx, bz, bw, bh, bcol in building_positions:
        bld = add_subdivided_cube(1.0, cuts=2, bevel_width=0.03)
        bld.scale = (bw, bh, bw)
        bld.location = (bx, bh * 0.5, bz)
        bpy.ops.object.transform_apply(location=True, scale=True)
        bld_mat = create_pbr_material(f"bld_{bx}_{bz}", bcol, roughness=0.6, normal_strength=0.5)
        bld.data.materials.append(bld_mat)
        parts.append(bld)
        # Windows (glass strips)
        for wy in range(1, bh - 1, 2):
            win = add_subdivided_cube(1.0, cuts=0, bevel_width=0.005)
            win.scale = (bw * 0.8, 0.8, 0.05)
            win.location = (bx, wy + 0.5, bz + bw * 0.52)
            bpy.ops.object.transform_apply(location=True, scale=True)
            win.data.materials.append(glass_mat)
            parts.append(win)
        # Roof
        roof = add_subdivided_cube(1.0, cuts=0, bevel_width=0.02)
        roof.scale = (bw * 1.05, 0.3, bw * 1.05)
        roof.location = (bx, bh + 0.15, bz)
        bpy.ops.object.transform_apply(location=True, scale=True)
        roof.data.materials.append(roof_mat)
        parts.append(roof)

    # Streetlamps
    for lx in range(-20, 21, 8):
        for lz in range(-20, 21, 8):
            if abs(lx % 12) < 4 or abs(lz % 12) < 4:
                pole = add_cylinder(0.06, 4.0, vertices=8)
                pole.location = (lx + 3.5, 2.0, lz + 3.5)
                pole.rotation_euler = (math.radians(90), 0, 0)
                bpy.ops.object.transform_apply(location=True, rotation=True)
                pole.data.materials.append(lamp_mat)
                parts.append(pole)
                bulb = add_uv_sphere(0.15, segments=10, rings=8)
                bulb.location = (lx + 3.5, 4.1, lz + 3.5)
                bpy.ops.object.transform_apply(location=True)
                bulb.data.materials.append(lamp_glow)
                parts.append(bulb)

    # Trees
    for tx, tz in [(-10, -10), (10, -10), (-10, 10), (10, 10), (0, -20), (0, 20), (-20, 0), (20, 0)]:
        trunk = add_cylinder(0.15, 2.5, vertices=8)
        trunk.location = (tx, 1.25, tz)
        trunk.rotation_euler = (math.radians(90), 0, 0)
        bpy.ops.object.transform_apply(location=True, rotation=True)
        trunk.data.materials.append(tree_trunk)
        parts.append(trunk)
        canopy = add_uv_sphere(1.5, segments=12, rings=8)
        canopy.location = (tx, 3.5, tz)
        bpy.ops.object.transform_apply(location=True)
        canopy.data.materials.append(tree_canopy)
        parts.append(canopy)

    # Fountain at city center
    basin = add_cylinder(2.0, 0.5, vertices=24)
    basin.location = (0, 0.25, 0)
    basin.rotation_euler = (math.radians(90), 0, 0)
    bpy.ops.object.transform_apply(location=True, rotation=True)
    basin.data.materials.append(fountain_mat)
    parts.append(basin)
    water_surface = add_cylinder(1.8, 0.05, vertices=24)
    water_surface.location = (0, 0.48, 0)
    water_surface.rotation_euler = (math.radians(90), 0, 0)
    bpy.ops.object.transform_apply(location=True, rotation=True)
    water_surface.data.materials.append(water_mat)
    parts.append(water_surface)
    fountain_col = add_cylinder(0.25, 1.5, vertices=12)
    fountain_col.location = (0, 1.0, 0)
    fountain_col.rotation_euler = (math.radians(90), 0, 0)
    bpy.ops.object.transform_apply(location=True, rotation=True)
    fountain_col.data.materials.append(fountain_mat)
    parts.append(fountain_col)
    spout_top = add_uv_sphere(0.35, segments=10, rings=8)
    spout_top.location = (0, 1.8, 0)
    bpy.ops.object.transform_apply(location=True)
    spout_top.data.materials.append(fountain_mat)
    parts.append(spout_top)

    # Carrot Tower landmark
    for tier_i in range(5):
        tier_r = 1.8 - tier_i * 0.3
        tier_h = 3.0
        tier_y = tier_i * tier_h + tier_h * 0.5
        tier_cyl = add_cylinder(tier_r, tier_h, vertices=20)
        tier_cyl.location = (6, tier_y, 6)
        tier_cyl.rotation_euler = (math.radians(90), 0, 0)
        bpy.ops.object.transform_apply(location=True, rotation=True)
        tier_cyl.data.materials.append(carrot_orange)
        parts.append(tier_cyl)
    # Leafy top
    for li in range(3):
        leaf = add_subdivided_cube(0.8, cuts=1, bevel_width=0.01)
        leaf.scale = (0.3, 2.0, 0.3)
        leaf.location = (6 + (li - 1) * 0.3, 16.0, 6)
        leaf.rotation_euler = (0, 0, (li - 1) * math.radians(20))
        bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
        leaf.data.materials.append(carrot_leaf)
        parts.append(leaf)

    city = join_objects(parts, "carrot_city_plaza")
    auto_uv(city)
    return city


# ---------------------------------------------------------------------------
# Sky Dome
# ---------------------------------------------------------------------------

def build_sky_dome():
    clear_scene()
    setup_cycles_cpu()

    bpy.ops.mesh.primitive_uv_sphere_add(radius=100, segments=32, ring_count=16)
    dome = bpy.context.active_object
    dome.name = "sky_dome"

    # Flip normals for inside-out rendering
    bpy.ops.object.mode_set(mode='EDIT')
    bpy.ops.mesh.select_all(action='SELECT')
    bpy.ops.mesh.flip_normals()
    bpy.ops.uv.smart_project()
    bpy.ops.object.mode_set(mode='OBJECT')
    bpy.ops.object.shade_smooth()

    mat = bpy.data.materials.new("twilight_sky")
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    nodes.clear()

    out = nodes.new('ShaderNodeOutputMaterial')
    out.location = (600, 0)
    bsdf = nodes.new('ShaderNodeBsdfPrincipled')
    bsdf.location = (200, 0)
    bsdf.inputs['Roughness'].default_value = 1.0
    bsdf.inputs['Metallic'].default_value = 0.0
    links.new(bsdf.outputs['BSDF'], out.inputs['Surface'])

    # Twilight gradient
    tex_coord = nodes.new('ShaderNodeTexCoord')
    tex_coord.location = (-600, 0)
    sep = nodes.new('ShaderNodeSeparateXYZ')
    sep.location = (-400, 0)
    links.new(tex_coord.outputs['Generated'], sep.inputs['Vector'])

    ramp = nodes.new('ShaderNodeValToRGB')
    ramp.location = (-100, 0)
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = (0.02, 0.01, 0.06, 1.0)
    ramp.color_ramp.elements[1].position = 0.5
    ramp.color_ramp.elements[1].color = (0.08, 0.04, 0.22, 1.0)
    e = ramp.color_ramp.elements.new(0.8)
    e.color = (0.18, 0.08, 0.35, 1.0)
    e2 = ramp.color_ramp.elements.new(1.0)
    e2.color = (0.4, 0.15, 0.08, 1.0)

    links.new(sep.outputs['Z'], ramp.inputs['Fac'])
    links.new(ramp.outputs['Color'], bsdf.inputs['Base Color'])

    # Stars via noise
    noise = nodes.new('ShaderNodeTexNoise')
    noise.location = (-300, -200)
    noise.inputs['Scale'].default_value = 300.0
    noise.inputs['Detail'].default_value = 0.0
    threshold = nodes.new('ShaderNodeMath')
    threshold.location = (-100, -200)
    threshold.operation = 'GREATER_THAN'
    threshold.inputs[1].default_value = 0.92
    links.new(noise.outputs['Fac'], threshold.inputs[0])

    star_mix = nodes.new('ShaderNodeMixRGB')
    star_mix.location = (0, -100)
    star_mix.inputs[1].default_value = (0, 0, 0, 1)
    star_mix.inputs[2].default_value = (1, 1, 0.9, 1)
    links.new(threshold.outputs['Value'], star_mix.inputs['Fac'])

    bsdf.inputs['Emission Color'].default_value = (1, 1, 0.95, 1)
    links.new(star_mix.outputs['Color'], bsdf.inputs['Emission Color'])
    links.new(threshold.outputs['Value'], bsdf.inputs['Emission Strength'])

    dome.data.materials.append(mat)
    return dome


# ---------------------------------------------------------------------------
# Cloud Ring
# ---------------------------------------------------------------------------

def build_cloud_ring():
    clear_scene()
    setup_cycles_cpu()
    parts = []

    cloud_mat = create_pbr_material("cloud_white", (0.92, 0.92, 0.95), roughness=0.9, normal_strength=0.15)
    cloud_dark = create_pbr_material("cloud_underbelly", (0.65, 0.65, 0.72), roughness=0.85, normal_strength=0.2)

    num_clusters = 12
    for ci in range(num_clusters):
        angle = 2.0 * math.pi * ci / num_clusters
        cx = math.cos(angle) * 50
        cz = math.sin(angle) * 50
        cy = 35 + math.sin(angle * 3) * 3

        # Main cloud blob
        main_blob = add_uv_sphere(4.0 + (ci % 3), segments=12, rings=8)
        main_blob.scale = (1.5, 0.5, 1.2)
        main_blob.location = (cx, cy, cz)
        bpy.ops.object.transform_apply(location=True, scale=True)
        # Displace for organic look
        disp = main_blob.modifiers.new('Displace', 'DISPLACE')
        tex = bpy.data.textures.new(f"cloud_disp_{ci}", 'CLOUDS')
        tex.noise_scale = 2.5
        disp.texture = tex
        disp.strength = 1.5
        bpy.ops.object.modifier_apply(modifier='Displace')
        bpy.ops.object.shade_smooth()
        main_blob.data.materials.append(cloud_mat)
        parts.append(main_blob)

        # Secondary blobs
        for si in range(3):
            sa = angle + (si - 1) * 0.08
            sx = math.cos(sa) * (50 + (si - 1) * 2)
            sz = math.sin(sa) * (50 + (si - 1) * 2)
            blob = add_uv_sphere(2.5 + si * 0.5, segments=10, rings=6)
            blob.scale = (1.3, 0.4, 1.0)
            blob.location = (sx, cy - 1.0 + si * 0.5, sz)
            bpy.ops.object.transform_apply(location=True, scale=True)
            d2 = blob.modifiers.new('Displace2', 'DISPLACE')
            t2 = bpy.data.textures.new(f"cloud_sub_{ci}_{si}", 'CLOUDS')
            t2.noise_scale = 2.0
            d2.texture = t2
            d2.strength = 0.8
            bpy.ops.object.modifier_apply(modifier='Displace2')
            bpy.ops.object.shade_smooth()
            blob.data.materials.append(cloud_dark if si == 0 else cloud_mat)
            parts.append(blob)

    ring = join_objects(parts, "cloud_ring")
    auto_uv(ring)
    return ring


# ---------------------------------------------------------------------------
# GLB Export
# ---------------------------------------------------------------------------

def export_glb(filepath):
    os.makedirs(os.path.dirname(filepath), exist_ok=True)
    bpy.ops.export_scene.gltf(
        filepath=filepath,
        export_format='GLB',
        use_selection=False,
        export_apply=True,
        export_animations=True,
        export_nla_strips=True,
        export_normals=True,
        export_materials='EXPORT',
        export_colors=False,
        export_draco_mesh_compression_enable=False,
        export_image_format='JPEG',
        export_jpeg_quality=85,
    )
    size = os.path.getsize(filepath)
    print(f"  Exported {filepath} ({size:,} bytes)")


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

def main():
    print("=" * 60)
    print("Bob's Bunny: Carrot City — Next-Gen Asset Pipeline")
    print("=" * 60)

    characters = [
        {
            "name": "bobs_bunny",
            "body_color": (0.92, 0.88, 0.80),
            "accent_color": (1.0, 0.55, 0.15),
            "is_fox": False,
            "out": os.path.join(ASSETS_DIR, "characters", "bobs_bunny.glb"),
            "features": {"goggles": (0.3, 0.6, 0.9)},
        },
        {
            "name": "roxy_sparks",
            "body_color": (0.85, 0.75, 0.90),
            "accent_color": (0.9, 0.2, 0.5),
            "is_fox": False,
            "out": os.path.join(ASSETS_DIR, "characters", "roxy_sparks.glb"),
            "features": {"backpack": (0.6, 0.3, 0.7)},
        },
        {
            "name": "sly_scout_fox",
            "body_color": (0.85, 0.50, 0.20),
            "accent_color": (0.95, 0.90, 0.80),
            "is_fox": True,
            "out": os.path.join(ASSETS_DIR, "villains", "sly_scout_fox.glb"),
            "features": {"hat": (0.2, 0.2, 0.22)},
        },
        {
            "name": "wrench_fox",
            "body_color": (0.70, 0.40, 0.18),
            "accent_color": (0.4, 0.4, 0.45),
            "is_fox": True,
            "out": os.path.join(ASSETS_DIR, "villains", "wrench_fox.glb"),
            "features": {"backpack": (0.3, 0.3, 0.32)},
        },
        {
            "name": "don_foxone",
            "body_color": (0.60, 0.35, 0.15),
            "accent_color": (0.85, 0.75, 0.10),
            "is_fox": True,
            "out": os.path.join(ASSETS_DIR, "villains", "don_foxone.glb"),
            "features": {"hat": (0.8, 0.1, 0.1)},
        },
    ]

    for ch in characters:
        print(f"\n--- Building character: {ch['name']} ---")
        build_full_character(
            ch["name"], ch["body_color"], ch["accent_color"],
            is_fox=ch["is_fox"], special_features=ch.get("features"),
            out_path=ch["out"]
        )
        print(f"  Character {ch['name']} complete.")

    print("\n--- Building Cosmic Court Arena ---")
    build_cosmic_court_arena()
    arena_path = os.path.join(ASSETS_DIR, "worlds", "cosmic_court_arena.glb")
    export_glb(arena_path)

    print("\n--- Building Carrot City Plaza ---")
    build_carrot_city()
    city_path = os.path.join(ASSETS_DIR, "worlds", "world_01_new_carrot_city.glb")
    export_glb(city_path)

    print("\n--- Building Sky Dome ---")
    build_sky_dome()
    sky_path = os.path.join(ASSETS_DIR, "sky", "sky_dome.glb")
    export_glb(sky_path)

    print("\n--- Building Cloud Ring ---")
    build_cloud_ring()
    cloud_path = os.path.join(ASSETS_DIR, "sky", "cloud_ring.glb")
    export_glb(cloud_path)

    print("\n" + "=" * 60)
    print("All assets built successfully!")
    print("=" * 60)


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""
Master 3D Meshing, Rigging & Universe Builder for Bob's Bunny: Carrot City.

Generates Kai-Jax mastery-parity glTF 2.0 binary (.glb) assets with zero
external dependencies:
  - 6 Playable/Ally Heroes   -> assets/models/characters/*.glb (26-28 joints, 7 clips)
  - 6 Villains & Bosses      -> assets/models/villains/*.glb   (26-28 joints, 7 clips)
  - 10 3D World Environments -> assets/models/worlds/*.glb     (multi-material PBR)
"""
from __future__ import annotations

import json
import math
import struct
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

Vec3 = Tuple[float, float, float]
Quat = Tuple[float, float, float, float]


def v_sub(a: Vec3, b: Vec3) -> Vec3:
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def v_add(a: Vec3, b: Vec3) -> Vec3:
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def v_norm(a: Vec3) -> Vec3:
    l = math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
    if l < 1e-8:
        return (0.0, 1.0, 0.0)
    return (a[0] / l, a[1] / l, a[2] / l)


def v_cross(a: Vec3, b: Vec3) -> Vec3:
    return (
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0],
    )


def euler_xyz_to_quat(rx: float, ry: float, rz: float) -> Quat:
    cx, sx = math.cos(rx * 0.5), math.sin(rx * 0.5)
    cy, sy = math.cos(ry * 0.5), math.sin(ry * 0.5)
    cz, sz = math.cos(rz * 0.5), math.sin(rz * 0.5)
    # q = qz * qy * qx (standard XYZ intrinsic / extrinsic composition)
    w = cx * cy * cz + sx * sy * sz
    x = sx * cy * cz - cx * sy * sz
    y = cx * sy * cz + sx * cy * sz
    z = cx * cy * sz - sx * sy * cz
    n = math.sqrt(x * x + y * y + z * z + w * w) or 1.0
    return (x / n, y / n, z / n, w / n)


class SubMesh:
    def __init__(self, mat_idx: int, skinned: bool = True) -> None:
        self.mat_idx = mat_idx
        self.skinned = skinned
        self.positions: List[float] = []
        self.normals: List[float] = []
        self.uvs: List[float] = []
        self.joints: List[int] = []
        self.weights: List[float] = []
        self.indices: List[int] = []

    def add_vert(
        self,
        pos: Vec3,
        norm: Vec3,
        uv: Tuple[float, float],
        j: Tuple[int, int, int, int] = (0, 0, 0, 0),
        w: Tuple[float, float, float, float] = (1.0, 0.0, 0.0, 0.0),
    ) -> int:
        idx = len(self.positions) // 3
        self.positions.extend(pos)
        nn = v_norm(norm)
        self.normals.extend(nn)
        self.uvs.extend(uv)
        if self.skinned:
            ws = w[0] + w[1] + w[2] + w[3]
            if ws <= 1e-6:
                w = (1.0, 0.0, 0.0, 0.0)
            else:
                w = (w[0] / ws, w[1] / ws, w[2] / ws, w[3] / ws)
            self.joints.extend(j)
            self.weights.extend(w)
        return idx

    def add_tri(self, a: int, b: int, c: int) -> None:
        self.indices.extend((a, b, c))

    def add_quad(self, a: int, b: int, c: int, d: int) -> None:
        self.indices.extend((a, b, c, a, c, d))


def add_ellipsoid(
    sm: SubMesh,
    center: Vec3,
    radii: Vec3,
    rings: int = 10,
    segs: int = 16,
    j_primary: int = 0,
    j_upper: int | None = None,
) -> None:
    cx, cy, cz = center
    rx, ry, rz = radii
    base = len(sm.positions) // 3
    for r in range(rings + 1):
        v = r / rings
        phi = v * math.pi
        sp, cp = math.sin(phi), math.cos(phi)
        w1 = max(0.0, min(1.0, 1.0 - v)) if j_upper is not None else 0.0
        w0 = 1.0 - w1
        j_tuple = (j_primary, j_upper if j_upper is not None else 0, 0, 0)
        w_tuple = (w0, w1, 0.0, 0.0)
        for s in range(segs + 1):
            u = s / segs
            theta = u * math.pi * 2.0
            ct, st = math.cos(theta), math.sin(theta)
            nx, ny, nz = sp * ct, cp, sp * st
            px, py, pz = cx + rx * nx, cy + ry * ny, cz + rz * nz
            sm.add_vert((px, py, pz), (nx / max(rx, 1e-4), ny / max(ry, 1e-4), nz / max(rz, 1e-4)), (u, v), j_tuple, w_tuple)
    stride = segs + 1
    for r in range(rings):
        for s in range(segs):
            a = base + r * stride + s
            b = a + 1
            c = a + stride + 1
            d = a + stride
            sm.add_quad(a, d, c, b)


def add_limb_tube(
    sm: SubMesh,
    p0: Vec3,
    p1: Vec3,
    r0: float,
    r1: float,
    j0: int,
    j1: int,
    stacks: int = 8,
    segs: int = 12,
    cap: bool = True,
) -> None:
    axis = v_sub(p1, p0)
    length = math.sqrt(axis[0] ** 2 + axis[1] ** 2 + axis[2] ** 2)
    if length < 1e-6:
        return
    t = v_norm(axis)
    ref = (1.0, 0.0, 0.0) if abs(t[0]) < 0.85 else (0.0, 0.0, 1.0)
    n1 = v_norm(v_cross(t, ref))
    n2 = v_norm(v_cross(t, n1))

    base = len(sm.positions) // 3
    for i in range(stacks + 1):
        frac = i / stacks
        pos_c = (
            p0[0] + axis[0] * frac,
            p0[1] + axis[1] * frac,
            p0[2] + axis[2] * frac,
        )
        # Smooth organic profile with slight mid-muscle bulge
        rad = (r0 * (1.0 - frac) + r1 * frac) * (1.0 + 0.10 * math.sin(frac * math.pi))
        w1 = frac * frac * (3.0 - 2.0 * frac)
        w0 = 1.0 - w1
        for s in range(segs + 1):
            ang = (s / segs) * math.pi * 2.0
            ca, sa = math.cos(ang), math.sin(ang)
            radial = (n1[0] * ca + n2[0] * sa, n1[1] * ca + n2[1] * sa, n1[2] * ca + n2[2] * sa)
            vx = pos_c[0] + radial[0] * rad
            vy = pos_c[1] + radial[1] * rad
            vz = pos_c[2] + radial[2] * rad
            sm.add_vert((vx, vy, vz), radial, (s / segs, frac), (j0, j1, 0, 0), (w0, w1, 0.0, 0.0))

    stride = segs + 1
    for i in range(stacks):
        for s in range(segs):
            a = base + i * stride + s
            b = a + 1
            c = a + stride + 1
            d = a + stride
            sm.add_quad(a, b, c, d)

    if cap:
        c0 = sm.add_vert(p0, (-t[0], -t[1], -t[2]), (0.5, 0.0), (j0, 0, 0, 0), (1.0, 0.0, 0.0, 0.0))
        c1 = sm.add_vert(p1, t, (0.5, 1.0), (j1, 0, 0, 0), (1.0, 0.0, 0.0, 0.0))
        for s in range(segs):
            sm.add_tri(c0, base + s + 1, base + s)
            top = base + stacks * stride
            sm.add_tri(c1, top + s, top + s + 1)


def add_beveled_box(
    sm: SubMesh,
    center: Vec3,
    half_extents: Vec3,
    joint: int = 0,
    taper_top: float = 1.0,
) -> None:
    cx, cy, cz = center
    hx, hy, hz = half_extents
    tx = hx * taper_top
    tz = hz * taper_top
    corners = [
        (cx - hx, cy - hy, cz + hz),  # 0 FLB
        (cx + hx, cy - hy, cz + hz),  # 1 FRB
        (cx + tx, cy + hy, cz + tz),  # 2 FRT
        (cx - tx, cy + hy, cz + tz),  # 3 FLT
        (cx - hx, cy - hy, cz - hz),  # 4 BLB
        (cx + hx, cy - hy, cz - hz),  # 5 BRB
        (cx + tx, cy + hy, cz - tz),  # 6 BRT
        (cx - tx, cy + hy, cz - tz),  # 7 BLT
    ]
    faces = [
        ((0, 1, 2, 3), (0.0, 0.0, 1.0)),
        ((5, 4, 7, 6), (0.0, 0.0, -1.0)),
        ((4, 0, 3, 7), (-1.0, 0.0, 0.0)),
        ((1, 5, 6, 2), (1.0, 0.0, 0.0)),
        ((3, 2, 6, 7), (0.0, 1.0, 0.0)),
        ((4, 5, 1, 0), (0.0, -1.0, 0.0)),
    ]
    j_t = (joint, 0, 0, 0)
    w_t = (1.0, 0.0, 0.0, 0.0)
    uvs = ((0.0, 0.0), (1.0, 0.0), (1.0, 1.0), (0.0, 1.0))
    for (i0, i1, i2, i3), nrm in faces:
        b = len(sm.positions) // 3
        for idx, corner_i in enumerate((i0, i1, i2, i3)):
            sm.add_vert(corners[corner_i], nrm, uvs[idx], j_t, w_t)
        sm.add_quad(b, b + 1, b + 2, b + 3)


def add_cylinder_world(
    sm: SubMesh,
    center: Vec3,
    r_bottom: float,
    r_top: float,
    height: float,
    segs: int = 16,
) -> None:
    p0 = (center[0], center[1], center[2])
    p1 = (center[0], center[1] + height, center[2])
    add_limb_tube(sm, p0, p1, r_bottom, r_top, 0, 0, stacks=3, segs=segs, cap=True)


def add_torus_arch(
    sm: SubMesh,
    center: Vec3,
    major_r: float,
    minor_r: float,
    arc_start: float,
    arc_end: float,
    arc_steps: int = 24,
    tube_segs: int = 10,
    vertical_xy: bool = True,
) -> None:
    cx, cy, cz = center
    base = len(sm.positions) // 3
    for i in range(arc_steps + 1):
        t = i / arc_steps
        theta = arc_start + (arc_end - arc_start) * t
        ct, st = math.cos(theta), math.sin(theta)
        if vertical_xy:
            ring_c = (cx + major_r * ct, cy + major_r * st, cz)
            out_dir = (ct, st, 0.0)
            side_dir = (0.0, 0.0, 1.0)
        else:
            ring_c = (cx + major_r * ct, cy, cz + major_r * st)
            out_dir = (ct, 0.0, st)
            side_dir = (0.0, 1.0, 0.0)
        for s in range(tube_segs + 1):
            ang = (s / tube_segs) * math.pi * 2.0
            ca, sa = math.cos(ang), math.sin(ang)
            nrm = (
                out_dir[0] * ca + side_dir[0] * sa,
                out_dir[1] * ca + side_dir[1] * sa,
                out_dir[2] * ca + side_dir[2] * sa,
            )
            pos = (
                ring_c[0] + nrm[0] * minor_r,
                ring_c[1] + nrm[1] * minor_r,
                ring_c[2] + nrm[2] * minor_r,
            )
            sm.add_vert(pos, nrm, (t, s / tube_segs))
    stride = tube_segs + 1
    for i in range(arc_steps):
        for s in range(tube_segs):
            a = base + i * stride + s
            b = a + 1
            c = a + stride + 1
            d = a + stride
            sm.add_quad(a, b, c, d)


def pack_glb(
    materials: List[dict],
    submeshes: List[SubMesh],
    mesh_name: str,
    joint_specs: List[Tuple[str, int, Vec3]] | None = None,
    animations: List[Tuple[str, List[float], Dict[int, List[Tuple[str, Tuple[float, ...]]]]]] | None = None,
) -> bytes:
    """
    Assemble a spec-compliant glTF 2.0 binary (.glb).
    joint_specs: list of (joint_name, parent_joint_index_or_-1, world_bind_pos)
    animations: list of (clip_name, times, {joint_idx: [(path 'rotation'|'translation', flat_values)]})
    """
    bin_buf = bytearray()
    buffer_views: List[dict] = []
    accessors: List[dict] = []

    def append_bytes(data: bytes, target: int | None = None) -> int:
        while len(bin_buf) % 4 != 0:
            bin_buf.append(0)
        offset = len(bin_buf)
        bin_buf.extend(data)
        bv: dict = {"buffer": 0, "byteOffset": offset, "byteLength": len(data)}
        if target is not None:
            bv["target"] = target
        bv_idx = len(buffer_views)
        buffer_views.append(bv)
        return bv_idx

    def add_vec3_acc(values: Sequence[float], bv_target: int = 34962, with_bounds: bool = True) -> int:
        count = len(values) // 3
        bv = append_bytes(struct.pack(f"<{len(values)}f", *values), bv_target)
        acc: dict = {"bufferView": bv, "componentType": 5126, "count": count, "type": "VEC3"}
        if with_bounds and count > 0:
            xs = values[0::3]
            ys = values[1::3]
            zs = values[2::3]
            acc["min"] = [min(xs), min(ys), min(zs)]
            acc["max"] = [max(xs), max(ys), max(zs)]
        idx = len(accessors)
        accessors.append(acc)
        return idx

    def add_vec2_acc(values: Sequence[float]) -> int:
        count = len(values) // 2
        bv = append_bytes(struct.pack(f"<{len(values)}f", *values), 34962)
        idx = len(accessors)
        accessors.append({"bufferView": bv, "componentType": 5126, "count": count, "type": "VEC2"})
        return idx

    def add_vec4f_acc(values: Sequence[float], target: int | None = 34962) -> int:
        count = len(values) // 4
        bv = append_bytes(struct.pack(f"<{len(values)}f", *values), target)
        idx = len(accessors)
        accessors.append({"bufferView": bv, "componentType": 5126, "count": count, "type": "VEC4"})
        return idx

    def add_vec4u8_acc(values: Sequence[int]) -> int:
        count = len(values) // 4
        bv = append_bytes(struct.pack(f"<{len(values)}B", *values), 34962)
        idx = len(accessors)
        accessors.append({"bufferView": bv, "componentType": 5121, "count": count, "type": "VEC4"})
        return idx

    def add_scalar_u32_acc(values: Sequence[int]) -> int:
        bv = append_bytes(struct.pack(f"<{len(values)}I", *values), 34963)
        idx = len(accessors)
        accessors.append({"bufferView": bv, "componentType": 5125, "count": len(values), "type": "SCALAR"})
        return idx

    def add_scalar_f32_acc(values: Sequence[float], with_bounds: bool = True) -> int:
        bv = append_bytes(struct.pack(f"<{len(values)}f", *values), None)
        acc: dict = {"bufferView": bv, "componentType": 5126, "count": len(values), "type": "SCALAR"}
        if with_bounds and values:
            acc["min"] = [min(values)]
            acc["max"] = [max(values)]
        idx = len(accessors)
        accessors.append(acc)
        return idx

    primitives = []
    for sm in submeshes:
        if not sm.indices:
            continue
        attrs = {
            "POSITION": add_vec3_acc(sm.positions, 34962, True),
            "NORMAL": add_vec3_acc(sm.normals, 34962, False),
            "TEXCOORD_0": add_vec2_acc(sm.uvs),
        }
        if sm.skinned:
            attrs["JOINTS_0"] = add_vec4u8_acc(sm.joints)
            attrs["WEIGHTS_0"] = add_vec4f_acc(sm.weights, 34962)
        primitives.append({
            "attributes": attrs,
            "indices": add_scalar_u32_acc(sm.indices),
            "material": sm.mat_idx,
        })

    nodes: List[dict] = []
    skins: List[dict] = []
    gltf_anims: List[dict] = []

    if joint_specs:
        # Joint nodes sit at indices 0 .. len(joint_specs)-1
        joint_children: Dict[int, List[int]] = {i: [] for i in range(len(joint_specs))}
        for i, (_, parent_idx, _) in enumerate(joint_specs):
            if parent_idx >= 0:
                joint_children[parent_idx].append(i)

        inv_mats: List[float] = []
        for i, (jname, parent_idx, wpos) in enumerate(joint_specs):
            if parent_idx >= 0:
                ppos = joint_specs[parent_idx][2]
                local_t = [round(wpos[0] - ppos[0], 6), round(wpos[1] - ppos[1], 6), round(wpos[2] - ppos[2], 6)]
            else:
                local_t = [round(wpos[0], 6), round(wpos[1], 6), round(wpos[2], 6)]
            node: dict = {"name": jname, "translation": local_t}
            if joint_children[i]:
                node["children"] = joint_children[i]
            nodes.append(node)
            # Column-major 4x4 inverse bind translation matrix
            inv_mats.extend([
                1.0, 0.0, 0.0, 0.0,
                0.0, 1.0, 0.0, 0.0,
                0.0, 0.0, 1.0, 0.0,
                -wpos[0], -wpos[1], -wpos[2], 1.0,
            ])

        ibm_bv = append_bytes(struct.pack(f"<{len(inv_mats)}f", *inv_mats), None)
        ibm_acc = len(accessors)
        accessors.append({"bufferView": ibm_bv, "componentType": 5126, "count": len(joint_specs), "type": "MAT4"})

        mesh_node_idx = len(nodes)
        nodes.append({"name": mesh_name, "mesh": 0, "skin": 0})
        armature_idx = len(nodes)
        nodes.append({"name": "Armature", "children": [0, mesh_node_idx]})

        skins.append({
            "name": f"{mesh_name}_Rig",
            "inverseBindMatrices": ibm_acc,
            "skeleton": 0,
            "joints": list(range(len(joint_specs))),
        })
        scene_roots = [armature_idx]

        if animations:
            for clip_name, times, tracks in animations:
                time_acc = add_scalar_f32_acc(times, True)
                samplers = []
                channels = []
                for joint_idx, track_list in tracks.items():
                    for path, flat_vals in track_list:
                        val_acc = add_vec4f_acc(flat_vals, None) if path == "rotation" else add_vec3_acc(flat_vals, 34962, False)
                        # Animation accessors must not belong to ARRAY_BUFFER view; remove target if set
                        bv_id = accessors[val_acc]["bufferView"]
                        buffer_views[bv_id].pop("target", None)
                        s_idx = len(samplers)
                        samplers.append({"input": time_acc, "interpolation": "LINEAR", "output": val_acc})
                        channels.append({"sampler": s_idx, "target": {"node": joint_idx, "path": path}})
                gltf_anims.append({"name": clip_name, "samplers": samplers, "channels": channels})
    else:
        nodes.append({"name": mesh_name, "mesh": 0})
        scene_roots = [0]

    while len(bin_buf) % 4 != 0:
        bin_buf.append(0)

    gltf: dict = {
        "asset": {"version": "2.0", "generator": "BluePhoenixStudio Master 3D Builder v2.0"},
        "scene": 0,
        "scenes": [{"name": f"{mesh_name}_Scene", "nodes": scene_roots}],
        "nodes": nodes,
        "meshes": [{"name": mesh_name, "primitives": primitives}],
        "materials": materials,
        "bufferViews": buffer_views,
        "accessors": accessors,
        "buffers": [{"byteLength": len(bin_buf)}],
    }
    if skins:
        gltf["skins"] = skins
    if gltf_anims:
        gltf["animations"] = gltf_anims

    json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    while len(json_bytes) % 4 != 0:
        json_bytes += b" "

    total_len = 12 + 8 + len(json_bytes) + 8 + len(bin_buf)
    header = struct.pack("<4sII", b"glTF", 2, total_len)
    json_hdr = struct.pack("<I4s", len(json_bytes), b"JSON")
    bin_hdr = struct.pack("<I4s", len(bin_buf), b"BIN\x00")
    return header + json_hdr + json_bytes + bin_hdr + bytes(bin_buf)


# ==============================================================================
# Unified 26-28 Joint Kai-Jax Mastery Skeleton & Archetype Character Builder
# ==============================================================================
def build_character_rig(spec: dict) -> Tuple[List[Tuple[str, int, Vec3]], Dict[str, int]]:
    h_scale = spec.get("height_scale", 1.0)
    w_scale = spec.get("width_scale", 1.0)
    sh_x = 0.28 * w_scale
    el_x = 0.38 * w_scale
    wr_x = 0.44 * w_scale
    hip_x = 0.14 * w_scale

    # Indices 0..23 align with both Kai-Jax findLimbs() & Bob's Bunny REQUIRED_CORE_BONES
    specs: List[Tuple[str, int, Vec3]] = [
        ("pelvis", -1, (0.0, 0.90 * h_scale, 0.0)),            # 0
        ("spine_1", 0, (0.0, 1.06 * h_scale, 0.0)),            # 1
        ("chest", 1, (0.0, 1.24 * h_scale, 0.0)),              # 2
        ("neck", 2, (0.0, 1.44 * h_scale, 0.0)),               # 3
        ("head", 3, (0.0, 1.56 * h_scale, 0.0)),               # 4
        ("head_end", 4, (0.0, 1.84 * h_scale, -0.02)),         # 5
        ("headfront", 4, (0.0, 1.66 * h_scale, 0.20)),         # 6
        ("LeftShoulder", 2, (-0.15 * w_scale, 1.38 * h_scale, 0.0)),  # 7
        ("LeftArm", 7, (-sh_x, 1.32 * h_scale, 0.0)),          # 8
        ("LeftForeArm", 8, (-el_x, 1.08 * h_scale, 0.02)),     # 9
        ("LeftHand", 9, (-wr_x, 0.86 * h_scale, 0.05)),        # 10
        ("RightShoulder", 2, (0.15 * w_scale, 1.38 * h_scale, 0.0)),  # 11
        ("RightArm", 11, (sh_x, 1.32 * h_scale, 0.0)),         # 12
        ("RightForeArm", 12, (el_x, 1.08 * h_scale, 0.02)),    # 13
        ("RightHand", 13, (wr_x, 0.86 * h_scale, 0.05)),       # 14
        ("LeftUpLeg", 0, (-hip_x, 0.84 * h_scale, 0.0)),       # 15
        ("LeftLeg", 15, (-hip_x, 0.48 * h_scale, 0.02)),       # 16
        ("LeftFoot", 16, (-hip_x, 0.12 * h_scale, 0.0)),       # 17
        ("LeftToeBase", 17, (-hip_x, 0.03 * h_scale, 0.14)),   # 18
        ("RightUpLeg", 0, (hip_x, 0.84 * h_scale, 0.0)),       # 19
        ("RightLeg", 19, (hip_x, 0.48 * h_scale, 0.02)),       # 20
        ("RightFoot", 20, (hip_x, 0.12 * h_scale, 0.0)),       # 21
        ("RightToeBase", 21, (hip_x, 0.03 * h_scale, 0.14)),   # 22
        ("visor_rig", 4, (0.0, 1.67 * h_scale, 0.16)),         # 23
    ]

    for b_name, parent_name, rel in spec.get("secondary_bones", []):
        p_idx = next(i for i, row in enumerate(specs) if row[0] == parent_name)
        p_pos = specs[p_idx][2]
        specs.append((b_name, p_idx, (p_pos[0] + rel[0], p_pos[1] + rel[1], p_pos[2] + rel[2])))

    idx_map = {row[0]: i for i, row in enumerate(specs)}
    return specs, idx_map


def build_character_animations(
    specs: List[Tuple[str, int, Vec3]],
    jmap: Dict[str, int],
) -> List[Tuple[str, List[float], Dict[int, List[Tuple[str, Tuple[float, ...]]]]]]:
    pelvis_rest = specs[0][2]
    times = [0.0, 0.25, 0.50, 0.75, 1.0]

    def qtrack(poses: List[Tuple[float, float, float]]) -> Tuple[str, Tuple[float, ...]]:
        vals: List[float] = []
        for rx, ry, rz in poses:
            vals.extend(euler_xyz_to_quat(rx, ry, rz))
        return ("rotation", tuple(vals))

    def ptrack(offsets: List[Vec3]) -> Tuple[str, Tuple[float, ...]]:
        vals: List[float] = []
        for dx, dy, dz in offsets:
            vals.extend((pelvis_rest[0] + dx, pelvis_rest[1] + dy, pelvis_rest[2] + dz))
        return ("translation", tuple(vals))

    def attach_secondary(tracks: dict, amp_x: float, amp_z: float) -> None:
        for bname, idx in jmap.items():
            if idx < 23 and bname != "visor_rig":
                continue
            if "ear" in bname:
                sign = -1.0 if bname.endswith("_l") else 1.0
                tracks[idx] = [qtrack([(amp_x, 0.0, sign * 0.06), (-amp_x, 0.0, sign * 0.14), (amp_x, 0.0, sign * 0.06), (-amp_x * 0.7, 0.0, sign * 0.10), (amp_x, 0.0, sign * 0.06)])]
            elif any(k in bname for k in ("scarf", "cape", "tail", "fin")):
                tracks[idx] = [qtrack([(amp_x, -amp_z, 0.0), (amp_x * 1.4, amp_z, amp_z * 0.5), (amp_x * 0.8, -amp_z, 0.0), (amp_x * 1.5, amp_z, -amp_z * 0.5), (amp_x, -amp_z, 0.0)])]
            elif any(k in bname for k in ("crown", "hat", "wrench", "visor")):
                tracks[idx] = [qtrack([(0.0, 0.0, amp_z * 0.4), (amp_x * 0.3, 0.0, -amp_z * 0.4), (0.0, 0.0, amp_z * 0.4), (-amp_x * 0.25, 0.0, 0.0), (0.0, 0.0, amp_z * 0.4)])]

    clips: List[Tuple[str, List[float], Dict[int, List[Tuple[str, Tuple[float, ...]]]]]] = []

    # 1. IDLE (athletic fighting/platformer stance breathing + tail/scarf sway)
    idle = {
        0: [ptrack([(0, 0, 0), (0, 0.02, 0), (0, 0.035, 0), (0, 0.015, 0), (0, 0, 0)]), qtrack([(0.03, 0.12, 0), (0.05, 0.10, 0), (0.03, 0.12, 0), (0.04, 0.14, 0), (0.03, 0.12, 0)])],
        1: [qtrack([(0.05, 0, 0), (0.02, 0, 0), (0.0, 0, 0), (0.03, 0, 0), (0.05, 0, 0)])],
        2: [qtrack([(0.06, -0.10, 0), (0.02, -0.08, 0), (-0.01, -0.10, 0), (0.03, -0.12, 0), (0.06, -0.10, 0)])],
        4: [qtrack([(-0.04, -0.05, 0), (-0.02, 0.02, 0), (-0.05, 0.05, 0), (-0.02, 0.0, 0), (-0.04, -0.05, 0)])],
        8: [qtrack([(-0.25, 0, -0.22), (-0.30, 0, -0.25), (-0.22, 0, -0.20), (-0.28, 0, -0.24), (-0.25, 0, -0.22)])],
        9: [qtrack([(-0.65, 0, 0), (-0.75, 0, 0), (-0.60, 0, 0), (-0.70, 0, 0), (-0.65, 0, 0)])],
        12: [qtrack([(-0.28, 0, 0.22), (-0.34, 0, 0.25), (-0.24, 0, 0.20), (-0.31, 0, 0.24), (-0.28, 0, 0.22)])],
        13: [qtrack([(-0.70, 0, 0), (-0.80, 0, 0), (-0.64, 0, 0), (-0.74, 0, 0), (-0.70, 0, 0)])],
        15: [qtrack([(-0.08, 0, -0.06), (-0.11, 0, -0.06), (-0.06, 0, -0.06), (-0.10, 0, -0.06), (-0.08, 0, -0.06)])],
        16: [qtrack([(0.14, 0, 0), (0.18, 0, 0), (0.10, 0, 0), (0.16, 0, 0), (0.14, 0, 0)])],
        19: [qtrack([(0.06, 0, 0.06), (0.08, 0, 0.06), (0.04, 0, 0.06), (0.07, 0, 0.06), (0.06, 0, 0.06)])],
        20: [qtrack([(0.12, 0, 0), (0.16, 0, 0), (0.09, 0, 0), (0.15, 0, 0), (0.12, 0, 0)])],
    }
    attach_secondary(idle, 0.12, 0.10)
    clips.append(("idle", times, idle))

    # 2. RUN (full forward lean, opposite arm/leg sprint stride + ear/cape trail)
    run = {
        0: [ptrack([(0, 0.02, 0), (0, -0.05, 0), (0, 0.03, 0), (0, -0.05, 0), (0, 0.02, 0)]), qtrack([(0.22, 0.12, 0), (0.24, -0.12, 0), (0.22, 0.12, 0), (0.24, -0.12, 0), (0.22, 0.12, 0)])],
        1: [qtrack([(0.16, -0.10, 0), (0.18, 0.10, 0), (0.16, -0.10, 0), (0.18, 0.10, 0), (0.16, -0.10, 0)])],
        2: [qtrack([(0.14, -0.14, 0), (0.16, 0.14, 0), (0.14, -0.14, 0), (0.16, 0.14, 0), (0.14, -0.14, 0)])],
        4: [qtrack([(-0.22, 0, 0), (-0.25, 0, 0), (-0.20, 0, 0), (-0.25, 0, 0), (-0.22, 0, 0)])],
        8: [qtrack([(-0.85, 0, -0.12), (0.75, 0, -0.12), (-0.85, 0, -0.12), (0.75, 0, -0.12), (-0.85, 0, -0.12)])],
        9: [qtrack([(-0.95, 0, 0), (-0.55, 0, 0), (-0.95, 0, 0), (-0.55, 0, 0), (-0.95, 0, 0)])],
        12: [qtrack([(0.75, 0, 0.12), (-0.85, 0, 0.12), (0.75, 0, 0.12), (-0.85, 0, 0.12), (0.75, 0, 0.12)])],
        13: [qtrack([(-0.55, 0, 0), (-0.95, 0, 0), (-0.55, 0, 0), (-0.95, 0, 0), (-0.55, 0, 0)])],
        15: [qtrack([(0.82, 0, 0), (-0.92, 0, 0), (0.82, 0, 0), (-0.92, 0, 0), (0.82, 0, 0)])],
        16: [qtrack([(0.25, 0, 0), (1.10, 0, 0), (0.25, 0, 0), (1.10, 0, 0), (0.25, 0, 0)])],
        19: [qtrack([(-0.92, 0, 0), (0.82, 0, 0), (-0.92, 0, 0), (0.82, 0, 0), (-0.92, 0, 0)])],
        20: [qtrack([(1.10, 0, 0), (0.25, 0, 0), (1.10, 0, 0), (0.25, 0, 0), (1.10, 0, 0)])],
    }
    attach_secondary(run, 0.45, 0.28)
    clips.append(("run", times, run))

    # 3. JUMP (tucked launch + apex stretch + brace)
    jump = {
        0: [ptrack([(0, -0.06, 0), (0, 0.22, 0), (0, 0.34, 0), (0, 0.16, 0), (0, 0, 0)]), qtrack([(-0.10, 0, 0), (0.08, 0, 0), (0.14, 0, 0), (0.05, 0, 0), (-0.05, 0, 0)])],
        2: [qtrack([(-0.18, 0, 0), (0.10, 0, 0), (0.16, 0, 0), (0.08, 0, 0), (-0.06, 0, 0)])],
        8: [qtrack([(-1.35, 0, -0.45), (-1.85, 0, -0.55), (-1.55, 0, -0.50), (-0.90, 0, -0.35), (-0.50, 0, -0.25)])],
        12: [qtrack([(-1.35, 0, 0.45), (-1.85, 0, 0.55), (-1.55, 0, 0.50), (-0.90, 0, 0.35), (-0.50, 0, 0.25)])],
        15: [qtrack([(-0.85, 0, 0), (-1.10, 0, 0), (-0.65, 0, 0), (-0.35, 0, 0), (-0.25, 0, 0)])],
        16: [qtrack([(1.20, 0, 0), (1.35, 0, 0), (0.85, 0, 0), (0.45, 0, 0), (0.30, 0, 0)])],
        19: [qtrack([(-0.35, 0, 0), (-0.55, 0, 0), (-0.25, 0, 0), (-0.20, 0, 0), (-0.15, 0, 0)])],
        20: [qtrack([(0.45, 0, 0), (0.70, 0, 0), (0.35, 0, 0), (0.25, 0, 0), (0.20, 0, 0)])],
    }
    attach_secondary(jump, -0.35, 0.32)
    clips.append(("jump", times, jump))

    # 4. FALL_GLIDE (Helicopter Ears spin & parachute cape/arm spread)
    glide = {
        0: [ptrack([(0, 0.14, 0), (0, 0.18, 0), (0, 0.14, 0), (0, 0.18, 0), (0, 0.14, 0)]), qtrack([(0.08, 0, -0.06), (0.08, 0, 0.06), (0.08, 0, -0.06), (0.08, 0, 0.06), (0.08, 0, -0.06)])],
        8: [qtrack([(0, 0, -1.25), (0, 0, -1.38), (0, 0, -1.25), (0, 0, -1.38), (0, 0, -1.25)])],
        12: [qtrack([(0, 0, 1.25), (0, 0, 1.38), (0, 0, 1.25), (0, 0, 1.38), (0, 0, 1.25)])],
        15: [qtrack([(-0.35, 0, -0.18), (-0.42, 0, -0.18), (-0.35, 0, -0.18), (-0.42, 0, -0.18), (-0.35, 0, -0.18)])],
        19: [qtrack([(-0.35, 0, 0.18), (-0.42, 0, 0.18), (-0.35, 0, 0.18), (-0.42, 0, 0.18), (-0.35, 0, 0.18)])],
    }
    attach_secondary(glide, -0.55, 0.85)
    clips.append(("fall_glide", times, glide))

    # 5. DASH_SLAM (explosive torpedo dash & ground punch impact)
    dash = {
        0: [ptrack([(0, 0.04, 0.08), (0, -0.10, 0.16), (0, -0.20, 0.10), (0, -0.06, 0.04), (0, 0, 0)]), qtrack([(0.45, -0.35, 0), (0.62, 0.25, 0), (0.50, 0.55, 0), (0.20, 0.18, 0), (0.08, 0, 0)])],
        2: [qtrack([(0.32, -0.42, 0), (0.48, 0.35, 0), (0.38, 0.45, 0), (0.14, 0.15, 0), (0.04, 0, 0)])],
        8: [qtrack([(-1.25, 0, -0.35), (0.65, 0, -0.30), (0.45, 0, -0.25), (-0.30, 0, -0.20), (-0.25, 0, -0.20)])],
        12: [qtrack([(0.55, 0, 0.30), (-1.45, 0, 0.20), (-1.55, 0, 0.15), (-0.65, 0, 0.20), (-0.25, 0, 0.20)])],
        13: [qtrack([(-0.45, 0, 0), (-0.15, 0, 0), (-0.20, 0, 0), (-0.50, 0, 0), (-0.65, 0, 0)])],
        15: [qtrack([(-0.65, 0, 0), (0.55, 0, 0), (-0.40, 0, 0), (-0.15, 0, 0), (0, 0, 0)])],
        19: [qtrack([(0.55, 0, 0), (-0.65, 0, 0), (0.45, 0, 0), (0.10, 0, 0), (0, 0, 0)])],
    }
    attach_secondary(dash, 0.70, 0.40)
    clips.append(("dash_slam", times, dash))

    # 6. HIT_STAGGER (cartoon knockback recoil + shake recovery)
    hit = {
        0: [ptrack([(0, 0, 0), (0, 0.05, -0.12), (0, -0.03, -0.18), (0, 0.02, -0.07), (0, 0, 0)]), qtrack([(-0.15, 0, 0), (-0.48, -0.18, 0.12), (-0.40, 0.18, -0.12), (-0.18, 0, 0), (0, 0, 0)])],
        2: [qtrack([(-0.22, 0, 0), (-0.45, 0.20, 0.15), (-0.35, -0.20, -0.15), (-0.12, 0, 0), (0, 0, 0)])],
        4: [qtrack([(-0.30, 0, 0), (-0.50, 0.25, 0), (-0.35, -0.25, 0), (-0.15, 0, 0), (0, 0, 0)])],
        8: [qtrack([(-0.60, 0, -0.75), (-1.10, 0, -1.05), (-0.90, 0, -0.85), (-0.45, 0, -0.45), (-0.25, 0, -0.22)])],
        12: [qtrack([(-0.60, 0, 0.75), (-1.10, 0, 1.05), (-0.90, 0, 0.85), (-0.45, 0, 0.45), (-0.25, 0, 0.22)])],
        15: [qtrack([(-0.30, 0, -0.15), (-0.50, 0, -0.22), (-0.35, 0, -0.15), (-0.15, 0, -0.08), (0, 0, 0)])],
        19: [qtrack([(0.20, 0, 0.15), (0.35, 0, 0.22), (0.25, 0, 0.15), (0.10, 0, 0.08), (0, 0, 0)])],
    }
    attach_secondary(hit, -0.60, 0.55)
    clips.append(("hit_stagger", times, hit))

    # 7. VICTORY (heroic fist-pump jump + confident swagger)
    victory = {
        0: [ptrack([(0, 0, 0), (0, 0.24, 0), (0, 0.04, 0), (0, 0.08, 0), (0, 0.04, 0)]), qtrack([(0, 0, 0), (0, 0.40, 0), (0, -0.25, 0), (0, 0.08, 0), (0, 0.10, 0)])],
        2: [qtrack([(0.05, 0, 0), (-0.15, 0.25, 0), (0.04, -0.15, 0), (-0.06, 0.08, 0), (-0.04, 0.05, 0)])],
        8: [qtrack([(-0.30, 0, -0.25), (-2.10, 0, -0.35), (-1.85, 0, -0.45), (-1.95, 0, -0.40), (-1.90, 0, -0.38)])],
        12: [qtrack([(-0.30, 0, 0.25), (-2.35, 0, 0.30), (-2.45, 0, 0.25), (-2.25, 0, 0.28), (-2.35, 0, 0.25)])],
        15: [qtrack([(-0.15, 0, -0.08), (-0.55, 0, -0.12), (-0.12, 0, -0.08), (-0.16, 0, -0.08), (-0.12, 0, -0.08)])],
        19: [qtrack([(-0.15, 0, 0.08), (-0.30, 0, 0.12), (0.06, 0, 0.08), (0.02, 0, 0.08), (0.04, 0, 0.08)])],
    }
    attach_secondary(victory, 0.30, 0.25)
    clips.append(("victory", times, victory))

    return clips


def pbr_mat(name: str, rgba: Tuple[float, float, float, float], metal: float, rough: float, emissive: Vec3 | None = None) -> dict:
    m: dict = {
        "name": name,
        "pbrMetallicRoughness": {
            "baseColorFactor": [round(c, 4) for c in rgba],
            "metallicFactor": round(metal, 4),
            "roughnessFactor": round(rough, 4),
        },
        "doubleSided": True,
    }
    if emissive is not None:
        m["emissiveFactor"] = [round(e, 4) for e in emissive]
    return m


CHARACTER_AND_VILLAIN_SPECS: List[Tuple[str, dict]] = [
    # ---------- 6 PLAYABLE / ALLY HEROES ----------
    ("characters/bobs_bunny.glb", {
        "name": "BobsBunnyHero",
        "height_scale": 1.0,
        "width_scale": 1.0,
        "ear_style": "bunny_long",
        "tail_style": "pom",
        "scarf_style": "scarf",
        "visor_style": "goggles",
        "headgear": "none",
        "weapon": "none",
        "secondary_bones": [
            ("ear_l", "head", (-0.11, 0.22, -0.02)),
            ("ear_r", "head", (0.11, 0.22, -0.02)),
            ("scarf_01", "neck", (0.0, -0.02, -0.14)),
            ("scarf_02", "scarf_01", (0.0, -0.12, -0.22)),
        ],
        "materials": [
            pbr_mat("bunny_fur_body", (0.94, 0.90, 0.86, 1.0), 0.08, 0.56),
            pbr_mat("hoodie_carrot_orange", (0.98, 0.44, 0.12, 1.0), 0.14, 0.44),
            pbr_mat("street_kicks_navy", (0.12, 0.16, 0.34, 1.0), 0.24, 0.42),
            pbr_mat("aviator_goggle_glow", (0.16, 0.85, 0.98, 1.0), 0.68, 0.20, (0.14, 0.72, 0.95)),
        ],
    }),
    ("characters/golden24k_bobs.glb", {
        "name": "Golden24KBobs",
        "height_scale": 1.04,
        "width_scale": 1.04,
        "ear_style": "bunny_long",
        "tail_style": "pom",
        "scarf_style": "cape",
        "visor_style": "shades",
        "headgear": "crown",
        "weapon": "none",
        "secondary_bones": [
            ("ear_l", "head", (-0.11, 0.24, -0.02)),
            ("ear_r", "head", (0.11, 0.24, -0.02)),
            ("scarf_01", "neck", (0.0, -0.02, -0.16)),
            ("scarf_02", "scarf_01", (0.0, -0.16, -0.24)),
            ("crown_rig", "head", (0.0, 0.28, 0.02)),
        ],
        "materials": [
            pbr_mat("gold_24k_fur", (0.99, 0.80, 0.22, 1.0), 0.88, 0.28, (0.28, 0.18, 0.02)),
            pbr_mat("gold_royal_jacket", (0.95, 0.62, 0.08, 1.0), 0.88, 0.28),
            pbr_mat("emerald_24k_kicks", (0.18, 0.90, 0.56, 1.0), 0.60, 0.26),
            pbr_mat("24k_visor_prism", (1.0, 0.92, 0.35, 1.0), 0.78, 0.18, (0.85, 0.68, 0.12)),
        ],
    }),
    ("characters/brick_badger.glb", {
        "name": "BrickBadgerBruiser",
        "height_scale": 1.06,
        "width_scale": 1.24,
        "ear_style": "badger_round",
        "tail_style": "bushy",
        "scarf_style": "none",
        "visor_style": "goggles",
        "headgear": "helmet",
        "weapon": "gauntlets",
        "secondary_bones": [
            ("tail_01", "pelvis", (0.0, 0.0, -0.20)),
            ("tail_02", "tail_01", (0.0, 0.08, -0.22)),
        ],
        "materials": [
            pbr_mat("badger_slate_fur", (0.28, 0.32, 0.38, 1.0), 0.14, 0.54),
            pbr_mat("brick_amber_armor", (0.90, 0.38, 0.14, 1.0), 0.52, 0.36),
            pbr_mat("iron_gauntlet_dark", (0.15, 0.17, 0.22, 1.0), 0.72, 0.32),
            pbr_mat("quake_core_visor", (1.0, 0.65, 0.15, 1.0), 0.68, 0.22, (0.95, 0.45, 0.08)),
        ],
    }),
    ("characters/roxy_sparks.glb", {
        "name": "RoxySparksFox",
        "height_scale": 0.98,
        "width_scale": 0.94,
        "ear_style": "fox_sharp",
        "tail_style": "bushy",
        "scarf_style": "scarf",
        "visor_style": "goggles",
        "headgear": "none",
        "weapon": "jetpack",
        "secondary_bones": [
            ("ear_l", "head", (-0.11, 0.18, 0.0)),
            ("ear_r", "head", (0.11, 0.18, 0.0)),
            ("tail_01", "pelvis", (0.0, 0.02, -0.20)),
            ("tail_02", "tail_01", (0.0, 0.14, -0.26)),
        ],
        "materials": [
            pbr_mat("roxy_crimson_fur", (0.92, 0.34, 0.18, 1.0), 0.10, 0.52),
            pbr_mat("roxy_teal_tech_vest", (0.12, 0.76, 0.72, 1.0), 0.32, 0.38),
            pbr_mat("roxy_carbon_boots", (0.14, 0.16, 0.25, 1.0), 0.42, 0.35),
            pbr_mat("spark_cyan_visor", (0.18, 0.95, 0.92, 1.0), 0.72, 0.18, (0.16, 0.88, 0.85)),
        ],
    }),
    ("characters/sidekick_drone.glb", {
        "name": "P2SidekickDrone",
        "height_scale": 0.92,
        "width_scale": 1.05,
        "ear_style": "antenna",
        "tail_style": "stabilizer",
        "scarf_style": "fins",
        "visor_style": "cyclops",
        "headgear": "none",
        "weapon": "thrusters",
        "secondary_bones": [
            ("fin_l", "chest", (-0.28, 0.06, -0.10)),
            ("fin_r", "chest", (0.28, 0.06, -0.10)),
            ("tail_01", "pelvis", (0.0, 0.06, -0.24)),
        ],
        "materials": [
            pbr_mat("drone_titanium_shell", (0.78, 0.84, 0.92, 1.0), 0.74, 0.24),
            pbr_mat("drone_cobalt_frame", (0.16, 0.36, 0.72, 1.0), 0.65, 0.30),
            pbr_mat("drone_graphite_joints", (0.16, 0.18, 0.22, 1.0), 0.58, 0.38),
            pbr_mat("drone_thruster_visor", (0.22, 0.86, 1.0, 1.0), 0.72, 0.18, (0.20, 0.82, 1.0)),
        ],
    }),
    ("characters/volt_vixen.glb", {
        "name": "VoltVixenHeroRival",
        "height_scale": 1.02,
        "width_scale": 0.96,
        "ear_style": "fox_sharp",
        "tail_style": "bushy",
        "scarf_style": "cape",
        "visor_style": "shades",
        "headgear": "none",
        "weapon": "gauntlets",
        "secondary_bones": [
            ("cape_01", "chest", (0.0, 0.04, -0.20)),
            ("cape_02", "cape_01", (0.0, -0.24, -0.18)),
            ("tail_01", "pelvis", (0.0, 0.02, -0.20)),
        ],
        "materials": [
            pbr_mat("volt_indigo_suit", (0.26, 0.18, 0.58, 1.0), 0.38, 0.34),
            pbr_mat("volt_magenta_cape", (0.88, 0.20, 0.58, 1.0), 0.22, 0.44),
            pbr_mat("volt_obsidian_greaves", (0.11, 0.12, 0.19, 1.0), 0.55, 0.32),
            pbr_mat("volt_emp_visor", (0.24, 0.94, 1.0, 1.0), 0.74, 0.18, (0.30, 0.85, 1.0)),
        ],
    }),

    # ---------- 6 VILLAINS & BOSSES (SAME 26-28 JOINT KAI-JAX RIG STANDARD) ----------
    ("villains/don_foxone.glb", {
        "name": "DonFoxoneBoss",
        "height_scale": 1.12,
        "width_scale": 1.18,
        "ear_style": "fox_sharp",
        "tail_style": "bushy",
        "scarf_style": "cape",
        "visor_style": "shades",
        "headgear": "fedora",
        "weapon": "gauntlets",
        "secondary_bones": [
            ("hat_rig", "head", (0.0, 0.26, 0.0)),
            ("cape_01", "chest", (0.0, 0.06, -0.22)),
            ("cape_02", "cape_01", (0.0, -0.26, -0.16)),
            ("tail_01", "pelvis", (0.0, 0.02, -0.22)),
        ],
        "materials": [
            pbr_mat("foxone_russet_fur", (0.72, 0.24, 0.12, 1.0), 0.12, 0.52),
            pbr_mat("syndicate_crimson_coat", (0.38, 0.08, 0.14, 1.0), 0.24, 0.42),
            pbr_mat("pinstripe_obsidian", (0.10, 0.10, 0.14, 1.0), 0.45, 0.36),
            pbr_mat("don_gold_monocle", (0.98, 0.78, 0.18, 1.0), 0.86, 0.22, (0.95, 0.52, 0.10)),
        ],
    }),
    ("villains/sly_scout_fox.glb", {
        "name": "SlyScoutFoxVillain",
        "height_scale": 0.96,
        "width_scale": 0.92,
        "ear_style": "fox_sharp",
        "tail_style": "bushy",
        "scarf_style": "scarf",
        "visor_style": "goggles",
        "headgear": "none",
        "weapon": "none",
        "secondary_bones": [
            ("ear_l", "head", (-0.11, 0.18, 0.0)),
            ("ear_r", "head", (0.11, 0.18, 0.0)),
            ("scarf_01", "neck", (0.0, -0.02, -0.14)),
            ("tail_01", "pelvis", (0.0, 0.02, -0.20)),
        ],
        "materials": [
            pbr_mat("sly_fox_fur", (0.85, 0.36, 0.14, 1.0), 0.10, 0.54),
            pbr_mat("bandit_plum_vest", (0.32, 0.16, 0.44, 1.0), 0.20, 0.46),
            pbr_mat("sneak_charcoal_boots", (0.12, 0.13, 0.18, 1.0), 0.35, 0.40),
            pbr_mat("bandit_amber_visor", (0.98, 0.26, 0.24, 1.0), 0.65, 0.22, (0.90, 0.18, 0.18)),
        ],
    }),
    ("villains/wrench_fox.glb", {
        "name": "WrenchFoxVillain",
        "height_scale": 1.02,
        "width_scale": 1.08,
        "ear_style": "fox_sharp",
        "tail_style": "bushy",
        "scarf_style": "none",
        "visor_style": "goggles",
        "headgear": "helmet",
        "weapon": "wrench",
        "secondary_bones": [
            ("tail_01", "pelvis", (0.0, 0.02, -0.20)),
            ("wrench_rig", "RightHand", (0.04, -0.02, 0.24)),
        ],
        "materials": [
            pbr_mat("wrench_fox_coat", (0.76, 0.34, 0.14, 1.0), 0.15, 0.50),
            pbr_mat("mechanic_cobalt_apron", (0.16, 0.38, 0.62, 1.0), 0.32, 0.44),
            pbr_mat("heavy_steel_wrench", (0.64, 0.68, 0.74, 1.0), 0.85, 0.26),
            pbr_mat("welder_lime_visor", (0.38, 0.98, 0.36, 1.0), 0.68, 0.20, (0.28, 0.92, 0.30)),
        ],
    }),
    ("villains/empress_bunzilla.glb", {
        "name": "EmpressBunzillaBoss",
        "height_scale": 1.18,
        "width_scale": 1.14,
        "ear_style": "bunny_long",
        "tail_style": "pom",
        "scarf_style": "cape",
        "visor_style": "shades",
        "headgear": "crown",
        "weapon": "gauntlets",
        "secondary_bones": [
            ("ear_l", "head", (-0.13, 0.28, -0.02)),
            ("ear_r", "head", (0.13, 0.28, -0.02)),
            ("crown_rig", "head", (0.0, 0.32, 0.02)),
            ("cape_01", "chest", (0.0, 0.08, -0.24)),
            ("cape_02", "cape_01", (0.0, -0.30, -0.18)),
        ],
        "materials": [
            pbr_mat("bunzilla_royal_obsidian", (0.20, 0.14, 0.30, 1.0), 0.44, 0.34),
            pbr_mat("bunzilla_imperial_crimson", (0.82, 0.14, 0.32, 1.0), 0.36, 0.38),
            pbr_mat("bunzilla_cosmic_gold", (0.94, 0.72, 0.18, 1.0), 0.88, 0.26),
            pbr_mat("cosmic_tyrant_visor", (0.96, 0.24, 0.98, 1.0), 0.74, 0.18, (0.90, 0.22, 0.95)),
        ],
    }),
    ("villains/great_furtini.glb", {
        "name": "TheGreatFurtiniBoss",
        "height_scale": 1.08,
        "width_scale": 1.02,
        "ear_style": "fox_sharp",
        "tail_style": "bushy",
        "scarf_style": "cape",
        "visor_style": "shades",
        "headgear": "tophat",
        "weapon": "wand",
        "secondary_bones": [
            ("hat_rig", "head", (0.0, 0.30, 0.0)),
            ("cape_01", "chest", (0.0, 0.06, -0.20)),
            ("cape_02", "cape_01", (0.0, -0.26, -0.18)),
            ("tail_01", "pelvis", (0.0, 0.02, -0.22)),
        ],
        "materials": [
            pbr_mat("furtini_midnight_fur", (0.28, 0.22, 0.36, 1.0), 0.14, 0.50),
            pbr_mat("illusionist_velvet_violet", (0.48, 0.14, 0.74, 1.0), 0.26, 0.42),
            pbr_mat("tophat_silk_black", (0.08, 0.08, 0.12, 1.0), 0.40, 0.34),
            pbr_mat("arcane_wand_glow", (0.58, 0.96, 0.82, 1.0), 0.70, 0.18, (0.42, 0.95, 0.78)),
        ],
    }),
    ("villains/zephyr_drone_boss.glb", {
        "name": "ZephyrAerialBoss",
        "height_scale": 1.06,
        "width_scale": 1.12,
        "ear_style": "antenna",
        "tail_style": "stabilizer",
        "scarf_style": "fins",
        "visor_style": "cyclops",
        "headgear": "none",
        "weapon": "thrusters",
        "secondary_bones": [
            ("fin_l", "chest", (-0.34, 0.08, -0.12)),
            ("fin_r", "chest", (0.34, 0.08, -0.12)),
            ("tail_01", "pelvis", (0.0, 0.06, -0.26)),
        ],
        "materials": [
            pbr_mat("zephyr_gunmetal_hull", (0.24, 0.28, 0.36, 1.0), 0.82, 0.24),
            pbr_mat("zephyr_crimson_wings", (0.86, 0.18, 0.26, 1.0), 0.62, 0.30),
            pbr_mat("zephyr_carbon_struts", (0.10, 0.12, 0.16, 1.0), 0.58, 0.36),
            pbr_mat("zephyr_laser_visor", (1.0, 0.22, 0.28, 1.0), 0.75, 0.16, (0.98, 0.18, 0.24)),
        ],
    }),
]


def build_character_glb(spec: dict) -> Tuple[bytes, dict]:
    specs, jmap = build_character_rig(spec)
    hs = spec["height_scale"]
    ws = spec["width_scale"]

    # 4 calibrated PBR submeshes (m0=fur/body, m1=jacket/armor, m2=boots/dark, m3=emissive/visor/gold)
    sm_body = SubMesh(0, True)
    sm_outfit = SubMesh(1, True)
    sm_gear = SubMesh(2, True)
    sm_glow = SubMesh(3, True)

    def jp(idx: int) -> Vec3:
        return specs[idx][2]

    # Spine / Pelvis / Torso / Shoulders (smooth cross-joint skinning)
    add_ellipsoid(sm_outfit, jp(0), (0.19 * ws, 0.13 * hs, 0.16 * ws), rings=8, segs=16, j_primary=0, j_upper=1)
    add_limb_tube(sm_outfit, jp(0), jp(2), 0.18 * ws, 0.24 * ws, 1, 2, stacks=6, segs=16, cap=False)
    add_ellipsoid(sm_outfit, jp(2), (0.24 * ws, 0.16 * hs, 0.18 * ws), rings=8, segs=16, j_primary=2, j_upper=3)
    # Shoulder pads / collar
    add_ellipsoid(sm_outfit, jp(7), (0.11 * ws, 0.08 * hs, 0.10 * ws), rings=6, segs=10, j_primary=7, j_upper=8)
    add_ellipsoid(sm_outfit, jp(11), (0.11 * ws, 0.08 * hs, 0.10 * ws), rings=6, segs=10, j_primary=11, j_upper=12)
    add_limb_tube(sm_body, jp(2), jp(4), 0.08 * ws, 0.09 * ws, 3, 4, stacks=4, segs=12, cap=False)

    # Sculpted Head + Cheeks + Snout/Muzzle + Brow
    h_pos = jp(4)
    head_c = (h_pos[0], h_pos[1] + 0.14 * hs, h_pos[2])
    add_ellipsoid(sm_body, head_c, (0.21 * ws, 0.21 * hs, 0.21 * ws), rings=12, segs=20, j_primary=4)
    add_ellipsoid(sm_body, (h_pos[0], h_pos[1] + 0.10 * hs, h_pos[2] + 0.18), (0.11 * ws, 0.08 * hs, 0.11), rings=8, segs=14, j_primary=6, j_upper=4)
    add_ellipsoid(sm_gear, (h_pos[0], h_pos[1] + 0.12 * hs, h_pos[2] + 0.27), (0.04, 0.03, 0.03), rings=6, segs=10, j_primary=6)

    # Arms + Gauntlets / Fists
    arm_r = 0.068 * ws
    add_limb_tube(sm_outfit, jp(7), jp(8), arm_r * 1.1, arm_r, 7, 8, stacks=4, segs=12)
    add_limb_tube(sm_body, jp(8), jp(9), arm_r, arm_r * 0.88, 8, 9, stacks=6, segs=12)
    add_limb_tube(sm_body, jp(9), jp(10), arm_r * 0.88, arm_r * 0.78, 9, 10, stacks=6, segs=12)
    fist_scale = 1.45 if spec["weapon"] == "gauntlets" else 1.0
    add_ellipsoid(sm_gear, jp(10), (0.075 * fist_scale, 0.075 * fist_scale, 0.085 * fist_scale), rings=8, segs=12, j_primary=10)

    add_limb_tube(sm_outfit, jp(11), jp(12), arm_r * 1.1, arm_r, 11, 12, stacks=4, segs=12)
    add_limb_tube(sm_body, jp(12), jp(13), arm_r, arm_r * 0.88, 12, 13, stacks=6, segs=12)
    add_limb_tube(sm_body, jp(13), jp(14), arm_r * 0.88, arm_r * 0.78, 13, 14, stacks=6, segs=12)
    add_ellipsoid(sm_gear, jp(14), (0.075 * fist_scale, 0.075 * fist_scale, 0.085 * fist_scale), rings=8, segs=12, j_primary=14)

    # Legs + High-Top Streetwear Kicks / Armored Boots
    leg_r = 0.088 * ws
    add_limb_tube(sm_body, jp(15), jp(16), leg_r, leg_r * 0.82, 15, 16, stacks=6, segs=12)
    add_limb_tube(sm_body, jp(16), jp(17), leg_r * 0.82, leg_r * 0.68, 16, 17, stacks=6, segs=12)
    add_beveled_box(sm_gear, (jp(17)[0], jp(17)[1] - 0.05, jp(17)[2] + 0.06), (0.095, 0.065, 0.145), joint=17, taper_top=0.88)
    add_ellipsoid(sm_gear, jp(18), (0.085, 0.045, 0.085), rings=6, segs=10, j_primary=18, j_upper=17)

    add_limb_tube(sm_body, jp(19), jp(20), leg_r, leg_r * 0.82, 19, 20, stacks=6, segs=12)
    add_limb_tube(sm_body, jp(20), jp(21), leg_r * 0.82, leg_r * 0.68, 20, 21, stacks=6, segs=12)
    add_beveled_box(sm_gear, (jp(21)[0], jp(21)[1] - 0.05, jp(21)[2] + 0.06), (0.095, 0.065, 0.145), joint=21, taper_top=0.88)
    add_ellipsoid(sm_gear, jp(22), (0.085, 0.045, 0.085), rings=6, segs=10, j_primary=22, j_upper=21)

    # Visor / Goggles / Cyclops bound to visor_rig (23)
    v_idx = jmap["visor_rig"]
    vp = jp(v_idx)
    if spec["visor_style"] == "goggles":
        add_ellipsoid(sm_glow, (vp[0] - 0.075, vp[1] + 0.04, vp[2] + 0.02), (0.068, 0.048, 0.036), rings=8, segs=12, j_primary=v_idx)
        add_ellipsoid(sm_glow, (vp[0] + 0.075, vp[1] + 0.04, vp[2] + 0.02), (0.068, 0.048, 0.036), rings=8, segs=12, j_primary=v_idx)
        add_beveled_box(sm_gear, (vp[0], vp[1] + 0.04, vp[2]), (0.16, 0.025, 0.028), joint=v_idx)
    elif spec["visor_style"] == "shades":
        add_beveled_box(sm_glow, (vp[0] - 0.07, vp[1] + 0.01, vp[2] + 0.03), (0.072, 0.036, 0.022), joint=v_idx)
        add_beveled_box(sm_glow, (vp[0] + 0.07, vp[1] + 0.01, vp[2] + 0.03), (0.072, 0.036, 0.022), joint=v_idx)
    else:
        add_ellipsoid(sm_glow, (vp[0], vp[1] + 0.02, vp[2] + 0.03), (0.12, 0.055, 0.045), rings=8, segs=14, j_primary=v_idx)

    # Archetype Ears / Antennae
    if spec["ear_style"] in ("bunny_long", "fox_sharp") and "ear_l" in jmap:
        el_i, er_i = jmap["ear_l"], jmap["ear_r"]
        tip_h = 0.42 if spec["ear_style"] == "bunny_long" else 0.24
        base_r = 0.058 if spec["ear_style"] == "bunny_long" else 0.068
        for side, e_i in ((-1, el_i), (1, er_i)):
            ep = jp(e_i)
            add_limb_tube(sm_body, ep, (ep[0] + side * 0.05, ep[1] + tip_h, ep[2] - 0.06), base_r, 0.025, 4, e_i, stacks=6, segs=12)
    elif spec["ear_style"] == "badger_round":
        for side in (-1, 1):
            add_ellipsoid(sm_body, (h_pos[0] + side * 0.15, h_pos[1] + 0.30, h_pos[2] - 0.02), (0.055, 0.065, 0.04), rings=6, segs=10, j_primary=4)
    elif spec["ear_style"] == "antenna":
        for side in (-1, 1):
            p_base = (h_pos[0] + side * 0.14, h_pos[1] + 0.26, h_pos[2])
            p_top = (h_pos[0] + side * 0.20, h_pos[1] + 0.44, h_pos[2] - 0.04)
            add_limb_tube(sm_gear, p_base, p_top, 0.022, 0.012, 4, 5, stacks=4, segs=8)
            add_ellipsoid(sm_glow, p_top, (0.035, 0.035, 0.035), rings=6, segs=8, j_primary=5)

    # Flowing Scarf / Cape / Thruster Fins
    if spec["scarf_style"] == "scarf" and "scarf_01" in jmap:
        s1 = jmap["scarf_01"]
        s2 = jmap.get("scarf_02", s1)
        p_n = jp(3)
        add_ellipsoid(sm_outfit, (p_n[0], p_n[1] - 0.02, p_n[2]), (0.16 * ws, 0.065, 0.16 * ws), rings=8, segs=14, j_primary=3, j_upper=s1)
        add_limb_tube(sm_outfit, jp(s1), jp(s2), 0.075, 0.055, s1, s2, stacks=6, segs=10)
        add_limb_tube(sm_outfit, jp(s2), (jp(s2)[0] + 0.06, jp(s2)[1] - 0.18, jp(s2)[2] - 0.18), 0.055, 0.03, s2, s2, stacks=5, segs=10)
    elif spec["scarf_style"] == "cape":
        c1 = jmap.get("cape_01", jmap.get("scarf_01", 2))
        c2 = jmap.get("cape_02", jmap.get("scarf_02", c1))
        add_beveled_box(sm_outfit, (jp(c1)[0], jp(c1)[1] - 0.12, jp(c1)[2] - 0.04), (0.28 * ws, 0.22 * hs, 0.028), joint=c1, taper_top=0.72)
        add_beveled_box(sm_outfit, (jp(c2)[0], jp(c2)[1] - 0.14, jp(c2)[2] - 0.04), (0.34 * ws, 0.26 * hs, 0.025), joint=c2, taper_top=0.84)
    elif spec["scarf_style"] == "fins" and "fin_l" in jmap and "fin_r" in jmap:
        for f_i, side in ((jmap["fin_l"], -1), (jmap["fin_r"], 1)):
            fp = jp(f_i)
            add_limb_tube(sm_outfit, jp(2), (fp[0] + side * 0.26, fp[1] + 0.12, fp[2] - 0.16), 0.09, 0.03, 2, f_i, stacks=6, segs=10)

    # Tail
    if "tail_01" in jmap:
        t1 = jmap["tail_01"]
        t2 = jmap.get("tail_02", t1)
        tp1 = jp(t1)
        add_limb_tube(sm_body, jp(0), tp1, 0.075, 0.10, 0, t1, stacks=5, segs=12)
        add_limb_tube(sm_body, tp1, (tp1[0], tp1[1] + 0.18, tp1[2] - 0.26), 0.11, 0.045, t1, t2, stacks=6, segs=12)
    elif spec["tail_style"] == "pom":
        add_ellipsoid(sm_body, (jp(0)[0], jp(0)[1] - 0.02, jp(0)[2] - 0.20), (0.09, 0.09, 0.09), rings=8, segs=12, j_primary=0)

    # Headgear (Crown, Fedora, Tophat, Helmet)
    hg = spec["headgear"]
    if hg == "crown" and "crown_rig" in jmap:
        cr_i = jmap["crown_rig"]
        cp = jp(cr_i)
        add_limb_tube(sm_glow, (cp[0], cp[1] - 0.04, cp[2]), (cp[0], cp[1] + 0.05, cp[2]), 0.13, 0.16, cr_i, cr_i, stacks=3, segs=14)
        for k in range(5):
            ang = k * (math.pi * 2.0 / 5.0)
            sx, sz = cp[0] + math.cos(ang) * 0.11, cp[2] + math.sin(ang) * 0.11
            add_limb_tube(sm_glow, (sx, cp[1] + 0.03, sz), (sx, cp[1] + 0.16, sz), 0.032, 0.008, cr_i, cr_i, stacks=3, segs=8)
    elif hg in ("fedora", "tophat") and "hat_rig" in jmap:
        hi = jmap["hat_rig"]
        hp = jp(hi)
        add_limb_tube(sm_gear, (hp[0], hp[1] - 0.03, hp[2]), (hp[0], hp[1], hp[2]), 0.30, 0.30, hi, hi, stacks=2, segs=18)
        top_h = 0.30 if hg == "tophat" else 0.16
        add_limb_tube(sm_gear, (hp[0], hp[1], hp[2]), (hp[0], hp[1] + top_h, hp[2]), 0.18, 0.15, hi, hi, stacks=4, segs=16)
        add_limb_tube(sm_glow, (hp[0], hp[1] + 0.01, hp[2]), (hp[0], hp[1] + 0.05, hp[2]), 0.184, 0.184, hi, hi, stacks=2, segs=16)
    elif hg == "helmet":
        add_ellipsoid(sm_outfit, (h_pos[0], h_pos[1] + 0.19 * hs, h_pos[2] - 0.01), (0.22 * ws, 0.16 * hs, 0.22 * ws), rings=8, segs=16, j_primary=4)

    # Specialty Weapon / Gear
    if spec["weapon"] == "wrench" and "wrench_rig" in jmap:
        wi = jmap["wrench_rig"]
        wp = jp(wi)
        add_limb_tube(sm_gear, jp(14), wp, 0.036, 0.036, 14, wi, stacks=5, segs=10)
        add_beveled_box(sm_gear, (wp[0], wp[1] + 0.02, wp[2] + 0.08), (0.09, 0.04, 0.09), joint=wi)
    elif spec["weapon"] == "wand":
        rh = jp(14)
        add_limb_tube(sm_gear, rh, (rh[0] + 0.04, rh[1] + 0.16, rh[2] + 0.42), 0.024, 0.016, 14, 14, stacks=4, segs=8)
        add_ellipsoid(sm_glow, (rh[0] + 0.04, rh[1] + 0.17, rh[2] + 0.44), (0.05, 0.05, 0.05), rings=8, segs=10, j_primary=14)
    elif spec["weapon"] == "jetpack":
        add_beveled_box(sm_gear, (jp(2)[0], jp(2)[1], jp(2)[2] - 0.22), (0.14, 0.18, 0.08), joint=2)
        for side in (-1, 1):
            add_ellipsoid(sm_glow, (jp(2)[0] + side * 0.09, jp(2)[1] - 0.16, jp(2)[2] - 0.24), (0.045, 0.075, 0.045), rings=6, segs=10, j_primary=2)
    elif spec["weapon"] == "thrusters":
        add_beveled_box(sm_gear, (jp(2)[0], jp(2)[1], jp(2)[2] - 0.24), (0.18, 0.16, 0.10), joint=2)
        add_ellipsoid(sm_glow, (jp(2)[0], jp(2)[1] - 0.14, jp(2)[2] - 0.26), (0.09, 0.08, 0.08), rings=6, segs=10, j_primary=2)

    anims = build_character_animations(specs, jmap)
    submeshes = [sm_body, sm_outfit, sm_gear, sm_glow]
    total_verts = sum(len(s.positions) // 3 for s in submeshes)
    total_tris = sum(len(s.indices) // 3 for s in submeshes)
    glb = pack_glb(spec["materials"], submeshes, spec["name"], specs, anims)
    meta = {
        "verts": total_verts,
        "tris": total_tris,
        "joints": len(specs),
        "clips": len(anims),
        "bytes": len(glb),
    }
    return glb, meta


# ==============================================================================
# 10 Sculpted PBR Universe 3D World Dioramas
# ==============================================================================
WORLD_SPECS: List[Tuple[str, dict]] = [
    ("worlds/world_01_new_carrot_city.glb", {
        "name": "World01_NewCarrotCity",
        "kind": "carrot_city",
        "mats": [
            pbr_mat("ground_plaza_emerald", (0.14, 0.36, 0.26, 1.0), 0.15, 0.72),
            pbr_mat("city_slate_stone", (0.20, 0.24, 0.36, 1.0), 0.28, 0.62),
            pbr_mat("carrot_tower_orange", (0.96, 0.48, 0.14, 1.0), 0.35, 0.42),
            pbr_mat("golden_statue_neon", (0.98, 0.80, 0.22, 1.0), 0.82, 0.22, (0.95, 0.65, 0.12)),
        ],
    }),
    ("worlds/world_02_san_francis_kale.glb", {
        "name": "World02_SanFrancisKale",
        "kind": "bridge_bay",
        "mats": [
            pbr_mat("bay_steel_deck", (0.14, 0.22, 0.38, 1.0), 0.32, 0.56),
            pbr_mat("cable_stone_piers", (0.28, 0.32, 0.40, 1.0), 0.40, 0.55),
            pbr_mat("kale_bridge_crimson", (0.86, 0.28, 0.20, 1.0), 0.55, 0.38),
            pbr_mat("bay_beacon_cyan", (0.24, 0.90, 0.96, 1.0), 0.68, 0.22, (0.20, 0.82, 0.95)),
        ],
    }),
    ("worlds/world_03_toky_oat.glb", {
        "name": "World03_TokyOat",
        "kind": "cyber_neon",
        "mats": [
            pbr_mat("cyber_obsidian_deck", (0.09, 0.10, 0.20, 1.0), 0.48, 0.38),
            pbr_mat("toky_indigo_towers", (0.18, 0.18, 0.38, 1.0), 0.42, 0.44),
            pbr_mat("torii_magenta_steel", (0.88, 0.20, 0.56, 1.0), 0.52, 0.34),
            pbr_mat("rhythm_holo_cyan", (0.18, 0.95, 0.92, 1.0), 0.72, 0.18, (0.18, 0.92, 0.96)),
        ],
    }),
    ("worlds/world_04_rome_aine.glb", {
        "name": "World04_RomeAine",
        "kind": "colosseum",
        "mats": [
            pbr_mat("arena_sandstone", (0.68, 0.54, 0.36, 1.0), 0.10, 0.76),
            pbr_mat("marble_columns", (0.88, 0.84, 0.76, 1.0), 0.18, 0.46),
            pbr_mat("terracotta_tiers", (0.74, 0.32, 0.22, 1.0), 0.16, 0.58),
            pbr_mat("roman_gold_brazier", (0.96, 0.72, 0.20, 1.0), 0.75, 0.24, (0.94, 0.56, 0.10)),
        ],
    }),
    ("worlds/world_05_lond_onion.glb", {
        "name": "World05_LondOnion",
        "kind": "clocktower",
        "mats": [
            pbr_mat("cobble_slate", (0.16, 0.16, 0.22, 1.0), 0.22, 0.68),
            pbr_mat("gothic_sandstone", (0.44, 0.38, 0.32, 1.0), 0.14, 0.62),
            pbr_mat("library_violet", (0.36, 0.18, 0.56, 1.0), 0.26, 0.48),
            pbr_mat("furtini_clock_glow", (0.48, 0.96, 0.76, 1.0), 0.68, 0.20, (0.40, 0.92, 0.72)),
        ],
    }),
    ("worlds/world_06_mount_vesuvi_apple.glb", {
        "name": "World06_MountVesuviApple",
        "kind": "volcano",
        "mats": [
            pbr_mat("obsidian_basalt", (0.14, 0.12, 0.14, 1.0), 0.30, 0.66),
            pbr_mat("crimson_crust", (0.48, 0.18, 0.14, 1.0), 0.24, 0.58),
            pbr_mat("trestle_iron", (0.34, 0.32, 0.36, 1.0), 0.76, 0.36),
            pbr_mat("salsa_magma_core", (1.0, 0.36, 0.08, 1.0), 0.20, 0.30, (0.98, 0.32, 0.05)),
        ],
    }),
    ("worlds/world_07_rio_de_jalapeno.glb", {
        "name": "World07_RioDeJalapeno",
        "kind": "tropical",
        "mats": [
            pbr_mat("jungle_emerald_turf", (0.14, 0.56, 0.28, 1.0), 0.12, 0.66),
            pbr_mat("cliff_limestone", (0.42, 0.38, 0.30, 1.0), 0.14, 0.72),
            pbr_mat("carnival_gold_arch", (0.96, 0.58, 0.16, 1.0), 0.45, 0.38),
            pbr_mat("cascade_aqua_glow", (0.18, 0.88, 0.96, 1.0), 0.52, 0.20, (0.16, 0.82, 0.94)),
        ],
    }),
    ("worlds/world_08_chicag_artichoke.glb", {
        "name": "World08_ChicagArtichoke",
        "kind": "industrial",
        "mats": [
            pbr_mat("concrete_platform", (0.24, 0.26, 0.30, 1.0), 0.22, 0.70),
            pbr_mat("riveted_steel_girder", (0.42, 0.48, 0.56, 1.0), 0.82, 0.32),
            pbr_mat("hazard_amber_crane", (0.94, 0.66, 0.14, 1.0), 0.55, 0.38),
            pbr_mat("turbine_weld_lime", (0.38, 0.98, 0.42, 1.0), 0.65, 0.22, (0.30, 0.92, 0.34)),
        ],
    }),
    ("worlds/world_09_cosmic_hare_fortress.glb", {
        "name": "World09_CosmicHareFortress",
        "kind": "cosmic_fortress",
        "mats": [
            pbr_mat("asteroid_slate", (0.16, 0.14, 0.26, 1.0), 0.38, 0.56),
            pbr_mat("fortress_chrome", (0.58, 0.60, 0.74, 1.0), 0.84, 0.24),
            pbr_mat("imperial_violet_hull", (0.46, 0.16, 0.68, 1.0), 0.48, 0.36),
            pbr_mat("orbital_plasma_ring", (0.94, 0.28, 0.98, 1.0), 0.70, 0.18, (0.92, 0.24, 0.96)),
        ],
    }),
    ("worlds/world_10_golden_world.glb", {
        "name": "World10_TheGoldenWorld",
        "kind": "golden_world",
        "mats": [
            pbr_mat("marble_ivory_plinth", (0.92, 0.88, 0.80, 1.0), 0.24, 0.42),
            pbr_mat("gold_24k_colonnade", (0.98, 0.78, 0.20, 1.0), 0.88, 0.26),
            pbr_mat("prismatic_arch_teal", (0.20, 0.88, 0.72, 1.0), 0.64, 0.28),
            pbr_mat("golden_portal_core", (1.0, 0.90, 0.34, 1.0), 0.85, 0.16, (0.98, 0.82, 0.22)),
        ],
    }),
]


def build_world_glb(spec: dict) -> Tuple[bytes, dict]:
    sm0 = SubMesh(0, False)
    sm1 = SubMesh(1, False)
    sm2 = SubMesh(2, False)
    sm3 = SubMesh(3, False)

    # Terraced floating universe plinth base + perimeter ring curbs
    add_cylinder_world(sm0, (0.0, -0.55, 0.0), 7.4, 7.8, 0.55, segs=24)
    add_cylinder_world(sm1, (0.0, -0.95, 0.0), 5.6, 7.2, 0.40, segs=16)
    for k in range(8):
        ang = k * (math.pi * 2.0 / 8.0)
        bx, bz = math.cos(ang) * 6.9, math.sin(ang) * 6.9
        add_cylinder_world(sm1, (bx, 0.0, bz), 0.32, 0.26, 0.65, segs=8)

    kind = spec["kind"]
    if kind == "carrot_city":
        # Central Golden Plaza Statue pedestal + Giant 24K Carrot Monument + Skyline Blocks
        add_cylinder_world(sm1, (0.0, 0.0, 0.0), 1.6, 1.3, 0.8, segs=16)
        add_cylinder_world(sm2, (0.0, 0.8, 0.0), 0.55, 0.16, 2.5, segs=14)
        add_torus_arch(sm3, (0.0, 3.3, 0.0), 1.2, 0.10, 0.0, math.pi * 2.0, arc_steps=28, tube_segs=8, vertical_xy=False)
        for bx, bz, h in ((-4.2, -3.5, 4.6), (4.2, -3.5, 5.2), (-4.5, 2.8, 3.8), (4.5, 2.8, 4.2)):
            add_cylinder_world(sm1, (bx, 0.0, bz), 1.05, 0.95, h, segs=4)
            add_cylinder_world(sm3, (bx, h, bz), 0.8, 0.15, 0.5, segs=4)
    elif kind == "bridge_bay":
        for tx in (-3.6, 3.6):
            for tz in (-0.9, 0.9):
                add_cylinder_world(sm2, (tx, 0.0, tz), 0.42, 0.32, 5.6, segs=8)
            add_torus_arch(sm2, (tx, 4.4, 0.0), 1.1, 0.16, 0.0, math.pi, arc_steps=16, tube_segs=8, vertical_xy=True)
        add_torus_arch(sm3, (0.0, 4.8, 0.0), 3.7, 0.08, math.pi * 1.08, math.pi * 1.92, arc_steps=24, tube_segs=8, vertical_xy=True)
        add_cylinder_world(sm1, (0.0, 0.15, 0.0), 6.2, 6.2, 0.25, segs=4)
    elif kind == "cyber_neon":
        for z in (-3.4, 0.0, 3.4):
            for x in (-2.4, 2.4):
                add_cylinder_world(sm2, (x, 0.0, z), 0.28, 0.22, 4.2, segs=10)
            add_torus_arch(sm3, (0.0, 4.2, z), 2.5, 0.14, 0.0, math.pi, arc_steps=20, tube_segs=8, vertical_xy=True)
        for bx, bz, h in ((-5.2, -2.5, 5.8), (5.2, -2.5, 6.4), (-5.0, 3.0, 4.8), (5.0, 3.0, 5.2)):
            add_cylinder_world(sm1, (bx, 0.0, bz), 0.95, 0.85, h, segs=4)
    elif kind == "colosseum":
        for k in range(12):
            ang = k * (math.pi * 2.0 / 12.0)
            if abs(math.sin(ang)) < 0.2 and math.cos(ang) > 0:
                continue
            px, pz = math.cos(ang) * 5.4, math.sin(ang) * 5.4
            add_cylinder_world(sm1, (px, 0.0, pz), 0.34, 0.28, 3.8, segs=12)
        add_torus_arch(sm2, (0.0, 3.9, 0.0), 5.4, 0.26, 0.0, math.pi * 2.0, arc_steps=32, tube_segs=10, vertical_xy=False)
        add_cylinder_world(sm3, (0.0, 0.0, 0.0), 1.4, 1.0, 0.9, segs=12)
    elif kind == "clocktower":
        add_cylinder_world(sm1, (0.0, 0.0, -2.8), 1.5, 1.2, 6.2, segs=4)
        add_cylinder_world(sm2, (0.0, 6.2, -2.8), 1.25, 0.12, 2.4, segs=4)
        add_torus_arch(sm3, (0.0, 4.8, -1.6), 0.95, 0.10, 0.0, math.pi * 2.0, arc_steps=24, tube_segs=8, vertical_xy=True)
        for px, pz, y in ((-3.5, 1.2, 1.4), (3.5, 1.2, 2.1), (0.0, 3.4, 1.0)):
            add_cylinder_world(sm2, (px, y, pz), 1.35, 1.35, 0.32, segs=10)
    elif kind == "volcano":
        add_cylinder_world(sm1, (0.0, 0.0, -2.2), 4.4, 1.7, 4.6, segs=20)
        add_cylinder_world(sm3, (0.0, 4.2, -2.2), 1.55, 1.45, 0.5, segs=16)
        add_torus_arch(sm3, (0.0, 0.25, 0.0), 5.8, 0.20, 0.0, math.pi * 2.0, arc_steps=28, tube_segs=8, vertical_xy=False)
        for tx in (-2.6, 0.0, 2.6):
            add_cylinder_world(sm2, (tx, 0.0, 3.2), 0.26, 0.20, 1.8, segs=6)
    elif kind == "tropical":
        for cx, cz, h in ((-3.8, -2.8, 4.4), (3.8, -2.8, 4.8), (0.0, -4.4, 5.6)):
            add_cylinder_world(sm1, (cx, 0.0, cz), 1.5, 0.9, h, segs=10)
        add_cylinder_world(sm3, (0.0, 0.0, -2.8), 0.9, 1.2, 5.2, segs=8)
        add_torus_arch(sm2, (0.0, 1.8, 2.4), 3.4, 0.16, 0.0, math.pi, arc_steps=20, tube_segs=8, vertical_xy=True)
    elif kind == "industrial":
        for gx in (-4.4, 4.4):
            for gz in (-3.6, 3.6):
                add_cylinder_world(sm1, (gx, 0.0, gz), 0.34, 0.28, 5.4, segs=4)
            add_cylinder_world(sm2, (gx, 5.4, 0.0), 0.36, 0.36, 0.6, segs=6)
        add_torus_arch(sm2, (0.0, 5.4, -3.6), 4.4, 0.18, 0.0, math.pi, arc_steps=20, tube_segs=8, vertical_xy=True)
        add_cylinder_world(sm3, (0.0, 0.0, 0.0), 1.8, 1.5, 0.7, segs=16)
    elif kind == "cosmic_fortress":
        add_cylinder_world(sm2, (0.0, 0.0, 0.0), 1.8, 0.4, 6.0, segs=8)
        add_torus_arch(sm3, (0.0, 3.2, 0.0), 3.8, 0.14, 0.0, math.pi * 2.0, arc_steps=32, tube_segs=10, vertical_xy=False)
        add_torus_arch(sm1, (0.0, 3.6, 0.0), 4.6, 0.12, 0.0, math.pi * 2.0, arc_steps=32, tube_segs=8, vertical_xy=True)
    else:  # golden_world
        for k in range(10):
            ang = k * (math.pi * 2.0 / 10.0)
            px, pz = math.cos(ang) * 5.0, math.sin(ang) * 5.0
            add_cylinder_world(sm1, (px, 0.0, pz), 0.30, 0.24, 4.6, segs=12)
        add_cylinder_world(sm3, (0.0, 0.4, 0.0), 1.2, 0.22, 4.8, segs=16)
        add_torus_arch(sm2, (0.0, 3.4, 0.0), 3.6, 0.18, 0.0, math.pi, arc_steps=24, tube_segs=10, vertical_xy=True)
        add_torus_arch(sm3, (0.0, 2.2, 0.0), 4.8, 0.12, 0.0, math.pi * 2.0, arc_steps=32, tube_segs=8, vertical_xy=False)

    submeshes = [sm0, sm1, sm2, sm3]
    total_verts = sum(len(s.positions) // 3 for s in submeshes)
    total_tris = sum(len(s.indices) // 3 for s in submeshes)
    glb = pack_glb(spec["mats"], submeshes, spec["name"], None, None)
    return glb, {"verts": total_verts, "tris": total_tris, "bytes": len(glb)}


def main() -> int:
    repo_root = Path(__file__).resolve().parents[1]
    models_root = repo_root / "assets" / "models"

    print("=== Generating 6 Heroes + 6 Villains (26-28 Joints, 7 Skeletal Clips, Master PBR Meshes) ===")
    for rel, spec in CHARACTER_AND_VILLAIN_SPECS:
        out = models_root / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        glb, meta = build_character_glb(spec)
        out.write_bytes(glb)
        print(f"  {rel:<36} verts={meta['verts']:4d} tris={meta['tris']:4d} joints={meta['joints']:2d} clips={meta['clips']} size={meta['bytes']//1024:3d}KB")

    print("\n=== Generating 10 Universe 3D World Environments (Multi-Material PBR) ===")
    for rel, spec in WORLD_SPECS:
        out = models_root / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        glb, meta = build_world_glb(spec)
        out.write_bytes(glb)
        print(f"  {rel:<36} verts={meta['verts']:4d} tris={meta['tris']:4d} size={meta['bytes']//1024:3d}KB")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())

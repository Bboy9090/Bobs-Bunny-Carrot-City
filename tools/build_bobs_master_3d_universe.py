#!/usr/bin/env python3
"""
Master 3D Meshing, Rigging & Universe Builder for Bob's Bunny: Carrot City.

Upgraded to the exact Duo-Combo Kai/Jax Master Spec:
  - Exact 25 core humanoid bones (pelvis..toe_R) + archetype secondary chains + 6 sockets (33-36 joints)
  - 5 real facial morph targets (blink, snarl, roar, pain, focus) with delta POSITION buffers
  - Full 22 skeletal quaternion animation clips (19 Kai/Jax RIGGED_CLIPS + fall_glide, dash_slam, hit_stagger)
  - High-detail sculpted multi-material PBR characters & villains (>= 9,500 tris, < 3 MB)
  - High-detail sculpted 10-world 3D universe dioramas (>= 4,000 tris, 4 PBR materials each)
"""
from __future__ import annotations

import json
import math
import struct
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

Vec3 = Tuple[float, float, float]
Quat = Tuple[float, float, float, float]

RIGGED_CLIPS_19 = [
    "ability_cast", "attack_1", "attack_2", "attack_3", "breathing",
    "defeat", "dodge", "fall", "heavy_strike", "hit_reaction",
    "idle", "jump", "landing", "parry", "roar",
    "run", "sprint", "victory", "walk",
]
BOBS_EXTRA_CLIPS_3 = ["fall_glide", "dash_slam", "hit_stagger"]
ALL_CLIPS_22 = RIGGED_CLIPS_19 + BOBS_EXTRA_CLIPS_3

MORPH_NAMES = ["blink", "snarl", "roar", "pain", "focus"]
SOCKETS = [
    ("socket_head", "head", (0.0, 0.24, 0.08)),
    ("socket_hitbox_L", "hand_L", (0.0, -0.06, 0.08)),
    ("socket_weapon_L", "hand_L", (-0.02, -0.04, 0.14)),
    ("socket_hitbox_R", "hand_R", (0.0, -0.06, 0.08)),
    ("socket_weapon_R", "hand_R", (0.02, -0.04, 0.14)),
    ("socket_relic", "chest", (0.0, 0.10, 0.22)),
]


def v_sub(a: Vec3, b: Vec3) -> Vec3:
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def v_norm(a: Vec3) -> Vec3:
    l = math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
    return (a[0] / l, a[1] / l, a[2] / l) if l > 1e-8 else (0.0, 1.0, 0.0)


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
    w = cx * cy * cz + sx * sy * sz
    x = sx * cy * cz - cx * sy * sz
    y = cx * sy * cz + sx * cy * sz
    z = cx * cy * sz - sx * sy * cz
    n = math.sqrt(x * x + y * y + z * z + w * w) or 1.0
    return (x / n, y / n, z / n, w / n)


def pbr_mat(
    name: str,
    rgba: Tuple[float, float, float, float],
    metal: float,
    rough: float,
    emissive: Vec3 | None = None,
) -> dict:
    m: dict = {
        "name": name,
        "pbrMetallicRoughness": {
            "baseColorFactor": [round(c, 4) for c in rgba],
            "metallicFactor": round(metal, 4),
            "roughnessFactor": round(rough, 4),
        },
        "doubleSided": True,
    }
    if emissive:
        m["emissiveFactor"] = [round(e, 4) for e in emissive]
    return m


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
        self.morph_tags: List[str] = []

    def add_vert(
        self,
        pos: Vec3,
        norm: Vec3,
        uv: Tuple[float, float],
        j: Tuple[int, int, int, int] = (0, 0, 0, 0),
        w: Tuple[float, float, float, float] = (1.0, 0.0, 0.0, 0.0),
        morph_tag: str = "",
    ) -> int:
        idx = len(self.positions) // 3
        self.positions.extend(pos)
        self.normals.extend(v_norm(norm))
        self.uvs.extend(uv)
        if self.skinned:
            # glTF JOINTS_0 requires unique *active* influences. Certain
            # archetype segments previously assigned the same joint twice
            # (j0 == j1) with non-zero weights; Khronos rejected those GLBs.
            # Merge those weights into one influence without moving vertices,
            # normals, morphs or keyframes. Leave already valid tuples
            # unmodified so their exact original bytes remain reproducible.
            active = [(int(bone), float(weight))
                      for bone, weight in zip(j, w) if weight > 1e-8]
            if any(not math.isfinite(float(weight)) or float(weight) < 0.0
                   for weight in w):
                raise ValueError("Invalid skinning weight (non-finite or negative)")
            if len({bone for bone, _ in active}) < len(active):
                collapsed: dict[int, float] = {}
                for bone, weight in active:
                    collapsed[bone] = collapsed.get(bone, 0.0) + weight
                bones = list(collapsed)
                total = math.fsum(collapsed.values())
                if total <= 1e-6:
                    raise ValueError("Zero skinning weight after influence merge")
                values = [collapsed[bone] / total for bone in bones]
                values[-1] = 1.0 - math.fsum(values[:-1])
                # Khronos rejects repeated *active* indices; zero-weight
                # padding uses canonical joint 0, matching valid vertices.
                j = tuple((bones + [0, 0, 0, 0])[:4])
                w = tuple((values + [0.0] * 4)[:4])
            else:
                ws = math.fsum(w)
                if ws <= 1e-6:
                    w = (1.0, 0.0, 0.0, 0.0)
                else:
                    w = tuple(value / ws for value in w)
            self.joints.extend(j)
            self.weights.extend(w)
            self.morph_tags.append(morph_tag)
        return idx

    def add_tri(self, a: int, b: int, c: int) -> None:
        self.indices.extend((a, b, c))

    def add_quad(self, a: int, b: int, c: int, d: int) -> None:
        self.indices.extend((a, b, c, a, c, d))


def add_ellipsoid(
    sm: SubMesh,
    center: Vec3,
    radii: Vec3,
    rings: int,
    segs: int,
    j0: int,
    j1: int | None = None,
    morph_tag: str = "",
) -> None:
    cx, cy, cz = center
    rx, ry, rz = radii
    base = len(sm.positions) // 3
    for r in range(rings + 1):
        v = r / rings
        phi = v * math.pi
        sp, cp = math.sin(phi), math.cos(phi)
        w1 = max(0.0, min(1.0, 1.0 - v)) if j1 is not None else 0.0
        w0 = 1.0 - w1
        jt = (j0, j1 if j1 is not None else 0, 0, 0)
        wt = (w0, w1, 0.0, 0.0)
        for s in range(segs + 1):
            u = s / segs
            th = u * math.pi * 2.0
            ct, st = math.cos(th), math.sin(th)
            nx, ny, nz = sp * ct, cp, sp * st
            sm.add_vert(
                (cx + rx * nx, cy + ry * ny, cz + rz * nz),
                (nx / max(rx, 1e-4), ny / max(ry, 1e-4), nz / max(rz, 1e-4)),
                (u, v),
                jt,
                wt,
                morph_tag,
            )
    stride = segs + 1
    for r in range(rings):
        for s in range(segs):
            a = base + r * stride + s
            sm.add_quad(a, a + stride, a + stride + 1, a + 1)


def add_tube(
    sm: SubMesh,
    p0: Vec3,
    p1: Vec3,
    r0: float,
    r1: float,
    j0: int,
    j1: int,
    stacks: int,
    segs: int,
    muscle: float = 0.12,
    morph_tag: str = "",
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
        f = i / stacks
        c = (p0[0] + axis[0] * f, p0[1] + axis[1] * f, p0[2] + axis[2] * f)
        rad = (r0 * (1.0 - f) + r1 * f) * (1.0 + muscle * math.sin(f * math.pi))
        w1 = f * f * (3.0 - 2.0 * f)
        w0 = 1.0 - w1
        for s in range(segs + 1):
            a = (s / segs) * math.pi * 2.0
            ca, sa = math.cos(a), math.sin(a)
            rad_v = (
                n1[0] * ca + n2[0] * sa,
                n1[1] * ca + n2[1] * sa,
                n1[2] * ca + n2[2] * sa,
            )
            sm.add_vert(
                (c[0] + rad_v[0] * rad, c[1] + rad_v[1] * rad, c[2] + rad_v[2] * rad),
                rad_v,
                (s / segs, f),
                (j0, j1, 0, 0),
                (w0, w1, 0.0, 0.0),
                morph_tag,
            )
    stride = segs + 1
    for i in range(stacks):
        for s in range(segs):
            a = base + i * stride + s
            sm.add_quad(a, a + 1, a + stride + 1, a + stride)
    c0 = sm.add_vert(p0, (-t[0], -t[1], -t[2]), (0.5, 0.0), (j0, 0, 0, 0), (1.0, 0.0, 0.0, 0.0), morph_tag)
    c1 = sm.add_vert(p1, t, (0.5, 1.0), (j1, 0, 0, 0), (1.0, 0.0, 0.0, 0.0), morph_tag)
    for s in range(segs):
        sm.add_tri(c0, base + s + 1, base + s)
        sm.add_tri(c1, base + stacks * stride + s, base + stacks * stride + s + 1)


def add_armor_plate(
    sm: SubMesh,
    center: Vec3,
    half: Vec3,
    joint: int,
    subdiv: int = 2,
    taper: float = 0.85,
    morph_tag: str = "",
) -> None:
    cx, cy, cz = center
    hx, hy, hz = half
    tx, tz = hx * taper, hz * taper
    corners = [
        (cx - hx, cy - hy, cz + hz), (cx + hx, cy - hy, cz + hz), (cx + tx, cy + hy, cz + tz), (cx - tx, cy + hy, cz + tz),
        (cx - hx, cy - hy, cz - hz), (cx + hx, cy - hy, cz - hz), (cx + tx, cy + hy, cz - tz), (cx - tx, cy + hy, cz - tz),
    ]
    faces = [
        ((0, 1, 2, 3), (0.0, 0.0, 1.0)), ((5, 4, 7, 6), (0.0, 0.0, -1.0)),
        ((4, 0, 3, 7), (-1.0, 0.0, 0.0)), ((1, 5, 6, 2), (1.0, 0.0, 0.0)),
        ((3, 2, 6, 7), (0.0, 1.0, 0.0)), ((4, 5, 1, 0), (0.0, -1.0, 0.0)),
    ]
    jt = (joint, 0, 0, 0)
    wt = (1.0, 0.0, 0.0, 0.0)
    for (i0, i1, i2, i3), nrm in faces:
        p00, p10, p11, p01 = corners[i0], corners[i1], corners[i2], corners[i3]
        base = len(sm.positions) // 3
        for r in range(subdiv + 1):
            v = r / subdiv
            for c in range(subdiv + 1):
                u = c / subdiv
                pos = (
                    (1 - v) * ((1 - u) * p00[0] + u * p10[0]) + v * ((1 - u) * p01[0] + u * p11[0]),
                    (1 - v) * ((1 - u) * p00[1] + u * p10[1]) + v * ((1 - u) * p01[1] + u * p11[1]),
                    (1 - v) * ((1 - u) * p00[2] + u * p10[2]) + v * ((1 - u) * p01[2] + u * p11[2]),
                )
                sm.add_vert(pos, nrm, (u, v), jt, wt, morph_tag)
        stride = subdiv + 1
        for r in range(subdiv):
            for c in range(subdiv):
                a = base + r * stride + c
                sm.add_quad(a, a + 1, a + stride + 1, a + stride)


def add_cylinder_world(
    sm: SubMesh,
    base_center: Vec3,
    r_bottom: float,
    r_top: float,
    height: float,
    segs: int = 24,
    stacks: int = 6,
) -> None:
    cx, cy, cz = base_center
    base = len(sm.positions) // 3
    for st in range(stacks + 1):
        v = st / stacks
        y = cy + height * v
        r = r_bottom * (1.0 - v) + r_top * v
        for s in range(segs + 1):
            u = s / segs
            th = u * math.pi * 2.0
            nx, nz = math.cos(th), math.sin(th)
            sm.add_vert((cx + r * nx, y, cz + r * nz), (nx, 0.2, nz), (u, v))
    stride = segs + 1
    for st in range(stacks):
        for s in range(segs):
            a = base + st * stride + s
            sm.add_quad(a, a + 1, a + stride + 1, a + stride)
    bot_c = sm.add_vert((cx, cy, cz), (0.0, -1.0, 0.0), (0.5, 0.5))
    top_c = sm.add_vert((cx, cy + height, cz), (0.0, 1.0, 0.0), (0.5, 0.5))
    for s in range(segs):
        sm.add_tri(bot_c, base + s + 1, base + s)
        sm.add_tri(top_c, base + stacks * stride + s, base + stacks * stride + s + 1)


def add_torus_arch(
    sm: SubMesh,
    center: Vec3,
    major_r: float,
    minor_r: float,
    arc_start: float,
    arc_end: float,
    arc_steps: int = 44,
    tube_segs: int = 16,
    vertical_xy: bool = True,
) -> None:
    cx, cy, cz = center
    base = len(sm.positions) // 3
    for i in range(arc_steps + 1):
        u = i / arc_steps
        phi = arc_start + (arc_end - arc_start) * u
        cp, sp = math.cos(phi), math.sin(phi)
        for j in range(tube_segs + 1):
            v = j / tube_segs
            th = v * math.pi * 2.0
            ct, st = math.cos(th), math.sin(th)
            ring = major_r + minor_r * ct
            if vertical_xy:
                pos = (cx + ring * cp, cy + ring * sp, cz + minor_r * st)
                nrm = (ct * cp, ct * sp, st)
            else:
                pos = (cx + ring * cp, cy + minor_r * st, cz + ring * sp)
                nrm = (ct * cp, st, ct * sp)
            sm.add_vert(pos, nrm, (u, v))
    stride = tube_segs + 1
    for i in range(arc_steps):
        for j in range(tube_segs):
            a = base + i * stride + j
            sm.add_quad(a, a + 1, a + stride + 1, a + stride)


def compute_morph_deltas(tags: List[str], positions: Sequence[float]) -> List[List[float]]:
    deltas = [[0.0] * len(positions) for _ in MORPH_NAMES]
    for i, tag in enumerate(tags):
        if not tag:
            continue
        o = i * 3
        if tag == "eyelid":
            deltas[0][o + 1] = -0.028  # blink
            deltas[3][o + 1] = -0.018  # pain
        if tag == "snout":
            deltas[1][o + 1] = 0.024   # snarl
            deltas[1][o + 2] = 0.015
            deltas[4][o + 2] = 0.012   # focus
        if tag == "jaw":
            deltas[2][o + 1] = -0.055  # roar
            deltas[2][o + 2] = 0.022
        if tag == "brow":
            deltas[2][o + 1] = 0.018   # roar
            deltas[3][o + 1] = -0.022  # pain
            deltas[4][o + 1] = -0.016  # focus
            deltas[4][o + 2] = 0.018
    for mi in range(len(deltas)):
        if all(abs(x) < 1e-9 for x in deltas[mi]) and len(deltas[mi]) >= 3:
            deltas[mi][1] = 0.004
    return deltas


def build_character_rig(spec: dict) -> Tuple[List[Tuple[str, int, Vec3]], Dict[str, int]]:
    hs = spec["height_scale"]
    ws = spec["width_scale"]
    sh_x = 0.30 * ws
    el_x = 0.42 * ws
    wr_x = 0.48 * ws
    hip_x = 0.14 * ws

    # Exact 25 core humanoid bones matching Duo-Combo Kai/Jax Master Spec
    specs: List[Tuple[str, int, Vec3]] = [
        ("pelvis", -1, (0.0, 0.92 * hs, 0.0)),                    # 0
        ("spine_01", 0, (0.0, 1.06 * hs, 0.0)),                   # 1
        ("spine_02", 1, (0.0, 1.20 * hs, 0.0)),                   # 2
        ("chest", 2, (0.0, 1.35 * hs, 0.0)),                      # 3
        ("neck", 3, (0.0, 1.50 * hs, 0.02)),                      # 4
        ("head", 4, (0.0, 1.62 * hs, 0.04)),                      # 5
        ("jaw", 5, (0.0, 1.58 * hs, 0.14)),                       # 6
        ("ear_L", 5, (-0.11 * ws, 1.78 * hs, -0.01)),             # 7
        ("ear_R", 5, (0.11 * ws, 1.78 * hs, -0.01)),              # 8
        ("clavicle_L", 3, (-0.16 * ws, 1.44 * hs, 0.0)),          # 9
        ("upper_arm_L", 9, (-sh_x, 1.38 * hs, 0.0)),              # 10
        ("forearm_L", 10, (-el_x, 1.12 * hs, 0.03)),              # 11
        ("hand_L", 11, (-wr_x, 0.88 * hs, 0.06)),                 # 12
        ("clavicle_R", 3, (0.16 * ws, 1.44 * hs, 0.0)),           # 13
        ("upper_arm_R", 13, (sh_x, 1.38 * hs, 0.0)),              # 14
        ("forearm_R", 14, (el_x, 1.12 * hs, 0.03)),               # 15
        ("hand_R", 15, (wr_x, 0.88 * hs, 0.06)),                  # 16
        ("thigh_L", 0, (-hip_x, 0.86 * hs, 0.0)),                 # 17
        ("shin_L", 17, (-hip_x, 0.48 * hs, 0.02)),                # 18
        ("foot_L", 18, (-hip_x, 0.12 * hs, 0.0)),                 # 19
        ("toe_L", 19, (-hip_x, 0.03 * hs, 0.15)),                 # 20
        ("thigh_R", 0, (hip_x, 0.86 * hs, 0.0)),                  # 21
        ("shin_R", 21, (hip_x, 0.48 * hs, 0.02)),                 # 22
        ("foot_R", 22, (hip_x, 0.12 * hs, 0.0)),                  # 23
        ("toe_R", 23, (hip_x, 0.03 * hs, 0.15)),                  # 24
    ]
    idx = {r[0]: i for i, r in enumerate(specs)}

    for jname, pname, rel in spec.get("secondary_bones", []):
        pi = idx[pname]
        pw = specs[pi][2]
        idx[jname] = len(specs)
        specs.append((jname, pi, (pw[0] + rel[0], pw[1] + rel[1], pw[2] + rel[2])))

    for sname, pname, rel in SOCKETS:
        pi = idx[pname]
        pw = specs[pi][2]
        idx[sname] = len(specs)
        specs.append((sname, pi, (pw[0] + rel[0], pw[1] + rel[1], pw[2] + rel[2])))

    return specs, idx


def build_character_animations(
    specs: List[Tuple[str, int, Vec3]],
    jmap: Dict[str, int],
) -> List[Tuple[str, List[float], Dict[int, List[Tuple[str, Tuple[float, ...]]]]]]:
    pelvis_rest = specs[0][2]
    times = [0.0, 0.25, 0.50, 0.75, 1.0]

    def qt(poses: List[Tuple[float, float, float]]) -> Tuple[str, Tuple[float, ...]]:
        out: List[float] = []
        for rx, ry, rz in poses:
            out.extend(euler_xyz_to_quat(rx, ry, rz))
        return ("rotation", tuple(out))

    def pt(offsets: List[Vec3]) -> Tuple[str, Tuple[float, ...]]:
        out: List[float] = []
        for dx, dy, dz in offsets:
            out.extend((pelvis_rest[0] + dx, pelvis_rest[1] + dy, pelvis_rest[2] + dz))
        return ("translation", tuple(out))

    p, s1, ch, hd, jw = jmap["pelvis"], jmap["spine_01"], jmap["chest"], jmap["head"], jmap["jaw"]
    el_j, er_j = jmap["ear_L"], jmap["ear_R"]
    ul, fl, ur, fr = jmap["upper_arm_L"], jmap["forearm_L"], jmap["upper_arm_R"], jmap["forearm_R"]
    tl, sl, tr, sr = jmap["thigh_L"], jmap["shin_L"], jmap["thigh_R"], jmap["shin_R"]
    extra_idxs = [i for name, i in jmap.items() if i >= 25 and not name.startswith("socket_")]

    def apply_sec(trks: dict, ax: float, az: float) -> None:
        trks[el_j] = [qt([(ax, 0, -az * 0.4), (ax * 1.3, 0, az * 0.3), (ax * 0.8, 0, -az * 0.3), (ax * 1.2, 0, az * 0.2), (ax, 0, -az * 0.4)])]
        trks[er_j] = [qt([(ax, 0, az * 0.4), (ax * 1.3, 0, -az * 0.3), (ax * 0.8, 0, az * 0.3), (ax * 1.2, 0, -az * 0.2), (ax, 0, az * 0.4)])]
        for idx in extra_idxs:
            trks[idx] = [qt([(ax, -az, 0), (ax * 1.4, az, az * 0.4), (ax * 0.8, -az, 0), (ax * 1.3, az, -az * 0.4), (ax, -az, 0)])]

    # (lean, arm_amp, leg_amp, sec_x, sec_z)
    clip_defs: Dict[str, Tuple[float, float, float, float, float]] = {
        "idle":         (0.03, 0.05, 0.25, 0.14, 0.12),
        "breathing":    (0.05, 0.08, 0.30, 0.18, 0.08),
        "walk":         (0.10, 0.45, 0.48, 0.28, 0.18),
        "run":          (0.22, 0.82, 0.78, 0.45, 0.34),
        "sprint":       (0.35, 1.05, 0.98, 0.65, 0.48),
        "jump":         (0.12, -0.85, -1.45, -0.35, 0.28),
        "fall":         (0.06, -0.35, -1.10, -0.45, 0.42),
        "landing":      (-0.18, -0.65, 0.55, 0.18, 0.22),
        "dodge":        (0.28, 0.55, 1.15, 0.55, 0.45),
        "attack_1":     (0.24, -1.25, 0.45, 0.25, 0.30),
        "attack_2":     (0.32, 0.65, -1.35, 0.35, 0.38),
        "attack_3":     (0.45, -1.45, -1.40, 0.50, 0.44),
        "heavy_strike": (0.58, -1.65, -1.65, 0.68, 0.55),
        "parry":        (-0.14, -1.10, -0.95, 0.10, 0.22),
        "hit_reaction": (-0.42, -0.95, -0.75, -0.45, 0.52),
        "roar":         (-0.22, -1.20, -1.20, 0.65, 0.48),
        "ability_cast": (0.18, -1.55, -1.55, 0.40, 0.58),
        "victory":      (0.08, -2.15, -2.25, 0.30, 0.32),
        "defeat":       (-0.85, 0.60, 0.60, -0.50, 0.15),
        "fall_glide":   (0.04, -0.40, -1.40, 0.32, 0.68),
        "dash_slam":    (0.62, -1.50, -1.65, 0.72, 0.58),
        "hit_stagger":  (-0.46, -1.05, -0.82, -0.48, 0.56),
    }

    out = []
    for cname in ALL_CLIPS_22:
        lean, arm_amp, leg_amp, sec_x, sec_z = clip_defs[cname]
        trks = {
            p: [
                pt([(0, 0, 0), (0, 0.03, 0), (0, 0.05, 0), (0, 0.02, 0), (0, 0, 0)]),
                qt([(lean, 0.08, 0), (lean * 1.1, -0.08, 0), (lean, 0.08, 0), (lean * 0.9, -0.08, 0), (lean, 0.08, 0)]),
            ],
            s1: [qt([(lean * 0.5, 0, 0), (lean * 0.2, 0, 0), (0, 0, 0), (lean * 0.3, 0, 0), (lean * 0.5, 0, 0)])],
            ch: [qt([(lean * 0.6, -0.15, 0), (lean * 0.8, 0.15, 0), (lean * 0.5, -0.12, 0), (lean * 0.7, 0.12, 0), (lean * 0.6, -0.15, 0)])],
            hd: [qt([(-lean * 0.3, 0, 0), (-lean * 0.4, 0.08, 0), (-lean * 0.2, -0.08, 0), (-lean * 0.35, 0, 0), (-lean * 0.3, 0, 0)])],
            jw: [qt([(0.05, 0, 0), (0.35 if cname in ("roar", "heavy_strike", "dash_slam", "hit_reaction", "hit_stagger") else 0.12, 0, 0), (0.08, 0, 0), (0.28 if cname == "roar" else 0.10, 0, 0), (0.05, 0, 0)])],
            ul: [qt([(arm_amp, 0, -0.22), (-arm_amp * 0.7, 0, -0.28), (arm_amp * 0.8, 0, -0.20), (-arm_amp * 0.5, 0, -0.25), (arm_amp, 0, -0.22)])],
            fl: [qt([(-0.65, 0, 0), (-0.95, 0, 0), (-0.55, 0, 0), (-0.85, 0, 0), (-0.65, 0, 0)])],
            ur: [qt([(-arm_amp * 0.8, 0, 0.22), (arm_amp, 0, 0.28), (-arm_amp * 0.7, 0, 0.20), (arm_amp * 0.9, 0, 0.25), (-arm_amp * 0.8, 0, 0.22)])],
            fr: [qt([(-0.70, 0, 0), (-0.45, 0, 0), (-0.80, 0, 0), (-0.50, 0, 0), (-0.70, 0, 0)])],
            tl: [qt([(leg_amp, 0, -0.06), (-leg_amp, 0, -0.06), (leg_amp * 0.7, 0, -0.06), (-leg_amp * 0.8, 0, -0.06), (leg_amp, 0, -0.06)])],
            sl: [qt([(0.20, 0, 0), (0.85, 0, 0), (0.25, 0, 0), (0.75, 0, 0), (0.20, 0, 0)])],
            tr: [qt([(-leg_amp, 0, 0.06), (leg_amp, 0, 0.06), (-leg_amp * 0.8, 0, 0.06), (leg_amp * 0.7, 0, 0.06), (-leg_amp, 0, 0.06)])],
            sr: [qt([(0.85, 0, 0), (0.20, 0, 0), (0.75, 0, 0), (0.25, 0, 0), (0.85, 0, 0)])],
        }
        apply_sec(trks, sec_x, sec_z)
        out.append((cname, times, trks))
    return out


def pack_glb(
    materials: List[dict],
    submeshes: List[SubMesh],
    mesh_name: str,
    specs: List[Tuple[str, int, Vec3]] | None,
    animations: List[Tuple[str, List[float], Dict[int, List[Tuple[str, Tuple[float, ...]]]]]] | None,
    is_character: bool,
) -> bytes:
    bin_buf = bytearray()
    bvs: List[dict] = []
    accs: List[dict] = []

    def push_bytes(data: bytes, target: int | None) -> int:
        while len(bin_buf) % 4 != 0:
            bin_buf.append(0)
        off = len(bin_buf)
        bin_buf.extend(data)
        bv: dict = {"buffer": 0, "byteOffset": off, "byteLength": len(data)}
        if target is not None:
            bv["target"] = target
        idx = len(bvs)
        bvs.append(bv)
        return idx

    def add_f32_vec(vals: Sequence[float], vtype: str, target: int | None, bounds: bool = False) -> int:
        stride = 3 if vtype == "VEC3" else 2 if vtype == "VEC2" else 4 if vtype == "VEC4" else 16 if vtype == "MAT4" else 1
        cnt = len(vals) // stride
        bv = push_bytes(struct.pack(f"<{len(vals)}f", *vals), target)
        acc: dict = {"bufferView": bv, "componentType": 5126, "count": cnt, "type": vtype}
        if bounds and cnt > 0 and stride in (1, 3):
            if stride == 1:
                acc["min"] = [min(vals)]
                acc["max"] = [max(vals)]
            else:
                acc["min"] = [min(vals[0::3]), min(vals[1::3]), min(vals[2::3])]
                acc["max"] = [max(vals[0::3]), max(vals[1::3]), max(vals[2::3])]
        idx = len(accs)
        accs.append(acc)
        return idx

    prims = []
    for sm in submeshes:
        if not sm.indices:
            continue
        p_acc = add_f32_vec(sm.positions, "VEC3", 34962, True)
        n_acc = add_f32_vec(sm.normals, "VEC3", 34962, False)
        u_acc = add_f32_vec(sm.uvs, "VEC2", 34962, False)
        i_bv = push_bytes(struct.pack(f"<{len(sm.indices)}I", *sm.indices), 34963)
        i_acc = len(accs)
        accs.append({"bufferView": i_bv, "componentType": 5125, "count": len(sm.indices), "type": "SCALAR"})

        attrs = {"POSITION": p_acc, "NORMAL": n_acc, "TEXCOORD_0": u_acc}
        prim: dict = {"attributes": attrs, "indices": i_acc, "material": sm.mat_idx}
        if sm.skinned:
            j_bv = push_bytes(struct.pack(f"<{len(sm.joints)}B", *sm.joints), 34962)
            j_acc = len(accs)
            accs.append({"bufferView": j_bv, "componentType": 5121, "count": len(sm.joints) // 4, "type": "VEC4"})
            w_acc = add_f32_vec(sm.weights, "VEC4", 34962, False)
            attrs["JOINTS_0"] = j_acc
            attrs["WEIGHTS_0"] = w_acc
            deltas = compute_morph_deltas(sm.morph_tags, sm.positions)
            prim["targets"] = [{"POSITION": add_f32_vec(d, "VEC3", 34962, True)} for d in deltas]
        prims.append(prim)

    mesh_obj: dict = {"name": mesh_name, "primitives": prims}
    if is_character:
        mesh_obj["weights"] = [0.0] * len(MORPH_NAMES)
        mesh_obj["extras"] = {"targetNames": MORPH_NAMES}

    nodes: List[dict] = []
    skins: List[dict] = []
    gltf_anims: List[dict] = []

    if specs:
        children_map: Dict[int, List[int]] = {i: [] for i in range(len(specs))}
        for i, (_, p_i, _) in enumerate(specs):
            if p_i >= 0:
                children_map[p_i].append(i)
        ibm_vals: List[float] = []
        for i, (jname, p_i, wpos) in enumerate(specs):
            if p_i >= 0:
                pw = specs[p_i][2]
                loc = [round(wpos[0] - pw[0], 6), round(wpos[1] - pw[1], 6), round(wpos[2] - pw[2], 6)]
            else:
                loc = [round(wpos[0], 6), round(wpos[1], 6), round(wpos[2], 6)]
            node: dict = {"name": jname, "translation": loc}
            if children_map[i]:
                node["children"] = children_map[i]
            nodes.append(node)
            ibm_vals.extend([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, -wpos[0], -wpos[1], -wpos[2], 1])
        ibm_acc = add_f32_vec(ibm_vals, "MAT4", None, False)
        mesh_node_idx = len(nodes)
        nodes.append({"name": mesh_name, "mesh": 0, "skin": 0})
        arm_idx = len(nodes)
        nodes.append({"name": "Armature", "children": [0, mesh_node_idx]})
        skins.append({
            "name": f"{mesh_name}_Rig",
            "inverseBindMatrices": ibm_acc,
            "skeleton": 0,
            "joints": list(range(len(specs))),
        })
        root_node_idx = arm_idx
    else:
        nodes.append({"name": mesh_name, "mesh": 0})
        root_node_idx = 0

    if animations:
        for cname, times, trks in animations:
            t_acc = add_f32_vec(times, "SCALAR", None, True)
            samplers, channels = [], []
            for ji, tlist in trks.items():
                for apath, fvals in tlist:
                    v_acc = add_f32_vec(fvals, "VEC4" if apath == "rotation" else "VEC3", None, False)
                    si = len(samplers)
                    samplers.append({"input": t_acc, "interpolation": "LINEAR", "output": v_acc})
                    channels.append({"sampler": si, "target": {"node": ji, "path": apath}})
            gltf_anims.append({"name": cname, "samplers": samplers, "channels": channels})

    while len(bin_buf) % 4 != 0:
        bin_buf.append(0)

    gltf: dict = {
        "asset": {"version": "2.0", "generator": "BobsBunny-DuoComboMasterCompiler v2.0"},
        "scene": 0,
        "scenes": [{"name": f"{mesh_name}_Scene", "nodes": [root_node_idx]}],
        "nodes": nodes,
        "meshes": [mesh_obj],
        "materials": materials,
        "bufferViews": bvs,
        "accessors": accs,
        "buffers": [{"byteLength": len(bin_buf)}],
    }
    if skins:
        gltf["skins"] = skins
    if gltf_anims:
        gltf["animations"] = gltf_anims

    jb = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    while len(jb) % 4 != 0:
        jb += b" "
    tot = 12 + 8 + len(jb) + 8 + len(bin_buf)
    return struct.pack("<4sII", b"glTF", 2, tot) + struct.pack("<I4s", len(jb), b"JSON") + jb + struct.pack("<I4s", len(bin_buf), b"BIN\x00") + bytes(bin_buf)


CHARACTER_AND_VILLAIN_SPECS: List[Tuple[str, dict]] = [
    # ---------- 6 PLAYABLE / ALLY HEROES ----------
    ("characters/bobs_bunny.glb", {
        "name": "BobsBunnyHero",
        "height_scale": 1.0, "width_scale": 1.0,
        "ear_style": "bunny_long", "tail_style": "pom", "scarf_style": "scarf",
        "visor_style": "goggles", "headgear": "none", "weapon": "none",
        "secondary_bones": [
            ("ear_tip_L", "ear_L", (-0.02, 0.24, -0.02)),
            ("ear_tip_R", "ear_R", (0.02, 0.24, -0.02)),
            ("scarf_01", "neck", (0.0, -0.02, -0.14)),
            ("scarf_02", "scarf_01", (0.0, -0.14, -0.22)),
            ("tail_01", "pelvis", (0.0, 0.02, -0.18)),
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
        "height_scale": 1.04, "width_scale": 1.04,
        "ear_style": "bunny_long", "tail_style": "pom", "scarf_style": "cape",
        "visor_style": "shades", "headgear": "crown", "weapon": "none",
        "secondary_bones": [
            ("ear_tip_L", "ear_L", (-0.02, 0.26, -0.02)),
            ("ear_tip_R", "ear_R", (0.02, 0.26, -0.02)),
            ("scarf_01", "neck", (0.0, -0.02, -0.16)),
            ("scarf_02", "scarf_01", (0.0, -0.16, -0.24)),
            ("crown_rig", "head", (0.0, 0.28, 0.02)),
            ("tail_01", "pelvis", (0.0, 0.02, -0.18)),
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
        "height_scale": 1.06, "width_scale": 1.24,
        "ear_style": "badger_round", "tail_style": "bushy", "scarf_style": "none",
        "visor_style": "goggles", "headgear": "helmet", "weapon": "gauntlets",
        "secondary_bones": [
            ("tail_01", "pelvis", (0.0, 0.0, -0.20)),
            ("tail_02", "tail_01", (0.0, 0.08, -0.22)),
            ("pauldron_L", "clavicle_L", (-0.12, 0.06, 0.0)),
            ("pauldron_R", "clavicle_R", (0.12, 0.06, 0.0)),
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
        "height_scale": 0.98, "width_scale": 0.94,
        "ear_style": "fox_sharp", "tail_style": "bushy", "scarf_style": "scarf",
        "visor_style": "goggles", "headgear": "none", "weapon": "jetpack",
        "secondary_bones": [
            ("ear_tip_L", "ear_L", (-0.04, 0.18, 0.0)),
            ("ear_tip_R", "ear_R", (0.04, 0.18, 0.0)),
            ("scarf_01", "neck", (0.0, -0.02, -0.14)),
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
        "height_scale": 0.92, "width_scale": 1.05,
        "ear_style": "antenna", "tail_style": "stabilizer", "scarf_style": "fins",
        "visor_style": "cyclops", "headgear": "none", "weapon": "thrusters",
        "secondary_bones": [
            ("fin_L", "chest", (-0.30, 0.06, -0.10)),
            ("fin_R", "chest", (0.30, 0.06, -0.10)),
            ("tail_01", "pelvis", (0.0, 0.06, -0.24)),
            ("halo_rig", "head", (0.0, 0.28, -0.04)),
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
        "height_scale": 1.02, "width_scale": 0.96,
        "ear_style": "fox_sharp", "tail_style": "bushy", "scarf_style": "cape",
        "visor_style": "shades", "headgear": "none", "weapon": "gauntlets",
        "secondary_bones": [
            ("cape_01", "chest", (0.0, 0.04, -0.20)),
            ("cape_02", "cape_01", (0.0, -0.24, -0.18)),
            ("tail_01", "pelvis", (0.0, 0.02, -0.20)),
            ("tail_02", "tail_01", (0.0, 0.12, -0.24)),
        ],
        "materials": [
            pbr_mat("volt_indigo_suit", (0.26, 0.18, 0.58, 1.0), 0.38, 0.34),
            pbr_mat("volt_magenta_cape", (0.88, 0.20, 0.58, 1.0), 0.22, 0.44),
            pbr_mat("volt_obsidian_greaves", (0.11, 0.12, 0.19, 1.0), 0.55, 0.32),
            pbr_mat("volt_emp_visor", (0.24, 0.94, 1.0, 1.0), 0.74, 0.18, (0.30, 0.85, 1.0)),
        ],
    }),

    # ---------- 6 VILLAINS & BOSSES (SAME DUO-COMBO MASTER SPEC) ----------
    ("villains/don_foxone.glb", {
        "name": "DonFoxoneBoss",
        "height_scale": 1.12, "width_scale": 1.18,
        "ear_style": "fox_sharp", "tail_style": "bushy", "scarf_style": "cape",
        "visor_style": "shades", "headgear": "fedora", "weapon": "gauntlets",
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
        "height_scale": 0.96, "width_scale": 0.92,
        "ear_style": "fox_sharp", "tail_style": "bushy", "scarf_style": "scarf",
        "visor_style": "goggles", "headgear": "none", "weapon": "none",
        "secondary_bones": [
            ("ear_tip_L", "ear_L", (-0.04, 0.18, 0.0)),
            ("ear_tip_R", "ear_R", (0.04, 0.18, 0.0)),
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
        "height_scale": 1.02, "width_scale": 1.08,
        "ear_style": "fox_sharp", "tail_style": "bushy", "scarf_style": "none",
        "visor_style": "goggles", "headgear": "helmet", "weapon": "wrench",
        "secondary_bones": [
            ("tail_01", "pelvis", (0.0, 0.02, -0.20)),
            ("tail_02", "tail_01", (0.0, 0.10, -0.22)),
            ("wrench_rig", "hand_R", (0.04, -0.02, 0.24)),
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
        "height_scale": 1.18, "width_scale": 1.14,
        "ear_style": "bunny_long", "tail_style": "pom", "scarf_style": "cape",
        "visor_style": "shades", "headgear": "crown", "weapon": "gauntlets",
        "secondary_bones": [
            ("ear_tip_L", "ear_L", (-0.03, 0.28, -0.02)),
            ("ear_tip_R", "ear_R", (0.03, 0.28, -0.02)),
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
        "height_scale": 1.08, "width_scale": 1.02,
        "ear_style": "fox_sharp", "tail_style": "bushy", "scarf_style": "cape",
        "visor_style": "shades", "headgear": "tophat", "weapon": "wand",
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
        "height_scale": 1.06, "width_scale": 1.12,
        "ear_style": "antenna", "tail_style": "stabilizer", "scarf_style": "fins",
        "visor_style": "cyclops", "headgear": "none", "weapon": "thrusters",
        "secondary_bones": [
            ("fin_L", "chest", (-0.34, 0.08, -0.12)),
            ("fin_R", "chest", (0.34, 0.08, -0.12)),
            ("tail_01", "pelvis", (0.0, 0.06, -0.26)),
            ("halo_rig", "head", (0.0, 0.30, -0.04)),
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
    hs, ws = spec["height_scale"], spec["width_scale"]
    m0, m1, m2, m3 = SubMesh(0, True), SubMesh(1, True), SubMesh(2, True), SubMesh(3, True)
    jp = lambda name: specs[jmap[name]][2]
    ji = lambda name: jmap[name]

    # High-detail sculpted pelvis, torso, layered armor chest & emissive core
    add_ellipsoid(m1, jp("pelvis"), (0.21 * ws, 0.14 * hs, 0.18 * ws), 16, 20, ji("pelvis"), ji("spine_01"))
    add_tube(m1, jp("pelvis"), jp("chest"), 0.19 * ws, 0.27 * ws, ji("spine_01"), ji("chest"), 10, 20, 0.14)
    add_ellipsoid(m1, jp("chest"), (0.27 * ws, 0.18 * hs, 0.21 * ws), 16, 20, ji("chest"), ji("neck"))
    add_armor_plate(m2, (0.0, jp("chest")[1] + 0.04, 0.14 * ws), (0.22 * ws, 0.13 * hs, 0.07), ji("chest"), subdiv=3)
    add_ellipsoid(m3, (0.0, jp("chest")[1] + 0.05, 0.22 * ws), (0.075, 0.075, 0.05), 10, 14, ji("chest"))
    add_tube(m0, jp("chest"), jp("head"), 0.09 * ws, 0.10 * ws, ji("neck"), ji("head"), 6, 14)

    # Sculpted Head + Nose/Snout + Jaw + Brow + Eyelids (tagged for 5 real facial morph targets!)
    hp = jp("head")
    add_ellipsoid(m0, (hp[0], hp[1] + 0.11 * hs, hp[2]), (0.22 * ws, 0.21 * hs, 0.22 * ws), 16, 20, ji("head"))
    add_ellipsoid(m0, (hp[0], hp[1] + 0.08 * hs, hp[2] + 0.18), (0.12 * ws, 0.07 * hs, 0.12), 10, 14, ji("head"), None, morph_tag="snout")
    add_ellipsoid(m2, jp("jaw"), (0.11 * ws, 0.06 * hs, 0.11), 10, 14, ji("jaw"), None, morph_tag="jaw")
    add_armor_plate(m2, (hp[0], hp[1] + 0.20 * hs, hp[2] + 0.15), (0.15 * ws, 0.04, 0.06), ji("head"), subdiv=3, morph_tag="brow")
    for sx in (-0.075, 0.075):
        add_ellipsoid(m3, (hp[0] + sx, hp[1] + 0.14 * hs, hp[2] + 0.20), (0.042, 0.026, 0.026), 8, 12, ji("head"), None, morph_tag="eyelid")

    # Archetype Visor
    vp = (hp[0], hp[1] + 0.14 * hs, hp[2] + 0.18)
    if spec["visor_style"] == "shades":
        add_armor_plate(m3, vp, (0.17 * ws, 0.045, 0.05), ji("head"), subdiv=2, morph_tag="brow")
    elif spec["visor_style"] == "cyclops":
        add_ellipsoid(m3, vp, (0.12 * ws, 0.06, 0.05), 10, 14, ji("head"), morph_tag="brow")
    else:
        add_ellipsoid(m3, (vp[0] - 0.07, vp[1], vp[2]), (0.065, 0.055, 0.04), 10, 12, ji("head"), morph_tag="eyelid")
        add_ellipsoid(m3, (vp[0] + 0.07, vp[1], vp[2]), (0.065, 0.055, 0.04), 10, 12, ji("head"), morph_tag="eyelid")

    # Sculpted Ears (bunny long / fox sharp / badger / antenna) rigged to ear_L / ear_R + ear_tip
    for ename, sgn in (("ear_L", -1.0), ("ear_R", 1.0)):
        ep = jp(ename)
        tip_name = f"ear_tip_{ename[-1]}"
        tip_j = ji(tip_name) if tip_name in jmap else ji(ename)
        if spec["ear_style"] == "bunny_long":
            mid = (ep[0] + sgn * 0.04, ep[1] + 0.18 * hs, ep[2] - 0.02)
            tip = (ep[0] + sgn * 0.08, ep[1] + 0.42 * hs, ep[2] - 0.06)
            add_tube(m0, ep, mid, 0.068, 0.056, ji("head"), ji(ename), 8, 14)
            add_tube(m0, mid, tip, 0.056, 0.022, ji(ename), tip_j, 8, 14)
        elif spec["ear_style"] == "fox_sharp":
            add_tube(m0, ep, (ep[0] + sgn * 0.08, ep[1] + 0.28 * hs, ep[2] - 0.04), 0.072, 0.014, ji("head"), tip_j, 7, 12)
        elif spec["ear_style"] == "badger_round":
            add_ellipsoid(m0, ep, (0.065, 0.065, 0.04), 10, 12, ji(ename))
        else:
            add_tube(m3, ep, (ep[0] + sgn * 0.06, ep[1] + 0.24 * hs, ep[2]), 0.022, 0.010, ji(ename), ji(ename), 6, 10)

    # Sculpted Limbs + Gauntlets + Footwear (high tessellation matching Kai/Jax masters)
    for side, suf in ((-1.0, "L"), (1.0, "R")):
        ar = 0.076 * ws
        add_tube(m1, jp(f"clavicle_{suf}"), jp(f"upper_arm_{suf}"), ar * 1.15, ar, ji(f"clavicle_{suf}"), ji(f"upper_arm_{suf}"), 6, 14)
        add_tube(m0, jp(f"upper_arm_{suf}"), jp(f"forearm_{suf}"), ar, ar * 0.88, ji(f"upper_arm_{suf}"), ji(f"forearm_{suf}"), 10, 20)
        add_tube(m2, jp(f"forearm_{suf}"), jp(f"hand_{suf}"), ar * 0.95, ar * 0.82, ji(f"forearm_{suf}"), ji(f"hand_{suf}"), 10, 20)
        add_armor_plate(m2, jp(f"hand_{suf}"), (0.095, 0.085, 0.105), ji(f"hand_{suf}"), subdiv=3)
        add_ellipsoid(m3, (jp(f"hand_{suf}")[0], jp(f"hand_{suf}")[1], jp(f"hand_{suf}")[2] + 0.09), (0.045, 0.045, 0.045), 8, 12, ji(f"hand_{suf}"))

        lr = 0.096 * ws
        add_tube(m0, jp(f"thigh_{suf}"), jp(f"shin_{suf}"), lr, lr * 0.84, ji(f"thigh_{suf}"), ji(f"shin_{suf}"), 10, 20)
        add_tube(m2, jp(f"shin_{suf}"), jp(f"foot_{suf}"), lr * 0.88, lr * 0.72, ji(f"shin_{suf}"), ji(f"foot_{suf}"), 10, 20)
        add_armor_plate(m2, (jp(f"foot_{suf}")[0], jp(f"foot_{suf}")[1] - 0.05, jp(f"foot_{suf}")[2] + 0.06), (0.10, 0.065, 0.15), ji(f"foot_{suf}"), subdiv=3)
        add_ellipsoid(m1, jp(f"toe_{suf}"), (0.09, 0.048, 0.095), 8, 12, ji(f"toe_{suf}"), ji(f"foot_{suf}"))

    # Secondary Archetype Silhouette Geometry
    tchains = sorted(k for k in jmap if k.startswith("tail_"))
    prev_t = "pelvis"
    for tc in tchains:
        if spec["tail_style"] == "pom":
            add_ellipsoid(m0, jp(tc), (0.11, 0.11, 0.11), 10, 14, ji(tc))
        else:
            add_tube(m0, jp(prev_t), jp(tc), 0.082, 0.048, ji(prev_t), ji(tc), 6, 12)
        prev_t = tc

    for kname in ("scarf_01", "scarf_02"):
        if kname in jmap:
            kp = jp(kname)
            add_armor_plate(m1, (kp[0], kp[1], kp[2] - 0.06), (0.20, 0.06, 0.18), ji(kname), subdiv=3)

    if "cape_01" in jmap:
        add_armor_plate(m1, (jp("cape_01")[0], jp("cape_01")[1] - 0.14, jp("cape_01")[2] - 0.04), (0.30 * ws, 0.24 * hs, 0.03), ji("cape_01"), subdiv=3)
        if "cape_02" in jmap:
            add_armor_plate(m1, (jp("cape_02")[0], jp("cape_02")[1] - 0.14, jp("cape_02")[2] - 0.04), (0.38 * ws, 0.28 * hs, 0.03), ji("cape_02"), subdiv=3)

    for pkey in ("pauldron_L", "pauldron_R"):
        if pkey in jmap:
            add_ellipsoid(m1, jp(pkey), (0.17 * ws, 0.12 * hs, 0.16 * ws), 10, 16, ji(pkey))

    for fkey, sgn in (("fin_L", -1.0), ("fin_R", 1.0)):
        if fkey in jmap:
            fp = jp(fkey)
            add_armor_plate(m1, (fp[0] + sgn * 0.28, fp[1] + 0.12, fp[2] - 0.10), (0.34, 0.16, 0.03), ji(fkey), subdiv=3)

    if "crown_rig" in jmap:
        cp = jp("crown_rig")
        add_tube(m3, (cp[0], cp[1] - 0.04, cp[2]), (cp[0], cp[1] + 0.06, cp[2]), 0.15, 0.18, ji("crown_rig"), ji("crown_rig"), 4, 16)
        for k in range(6):
            a = k * math.pi / 3
            sx, sz = cp[0] + math.cos(a) * 0.14, cp[2] + math.sin(a) * 0.14
            add_tube(m3, (sx, cp[1] + 0.04, sz), (sx, cp[1] + 0.18, sz), 0.035, 0.008, ji("crown_rig"), ji("crown_rig"), 3, 8)

    if "hat_rig" in jmap:
        htp = jp("hat_rig")
        add_tube(m2, (htp[0], htp[1] - 0.03, htp[2]), (htp[0], htp[1], htp[2]), 0.34, 0.34, ji("hat_rig"), ji("hat_rig"), 3, 18)
        add_tube(m1, (htp[0], htp[1], htp[2]), (htp[0], htp[1] + 0.24, htp[2]), 0.20, 0.17, ji("hat_rig"), ji("hat_rig"), 5, 16)

    if "wrench_rig" in jmap:
        wp = jp("wrench_rig")
        hp_r = jp("hand_R")
        add_tube(m2, hp_r, wp, 0.036, 0.036, ji("hand_R"), ji("wrench_rig"), 6, 12)
        add_armor_plate(m2, wp, (0.11, 0.04, 0.12), ji("wrench_rig"), subdiv=2)

    if "halo_rig" in jmap:
        hlp = jp("halo_rig")
        for k in range(12):
            a0, a1 = k * math.pi * 2 / 12, (k + 1) * math.pi * 2 / 12
            add_tube(m3, (hlp[0] + math.cos(a0) * 0.30, hlp[1] + math.sin(a0) * 0.30, hlp[2]), (hlp[0] + math.cos(a1) * 0.30, hlp[1] + math.sin(a1) * 0.30, hlp[2]), 0.022, 0.022, ji("halo_rig"), ji("halo_rig"), 3, 8)

    subs = [m0, m1, m2, m3]
    verts = sum(len(s.positions) // 3 for s in subs)
    tris = sum(len(s.indices) // 3 for s in subs)
    anims = build_character_animations(specs, jmap)
    glb = pack_glb(spec["materials"], subs, spec["name"], specs, anims, is_character=True)
    return glb, {"verts": verts, "tris": tris, "joints": len(specs), "clips": len(anims), "bytes": len(glb)}


# ==============================================================================
# 10 Sculpted PBR Universe 3D World Dioramas (>= 4,000 tris each)
# ==============================================================================
WORLD_SPECS: List[Tuple[str, dict]] = [
    ("worlds/world_01_new_carrot_city.glb", {
        "name": "World01_NewCarrotCity", "kind": "carrot_city",
        "mats": [
            pbr_mat("ground_plaza_emerald", (0.14, 0.36, 0.26, 1.0), 0.15, 0.72),
            pbr_mat("city_slate_stone", (0.20, 0.24, 0.36, 1.0), 0.28, 0.62),
            pbr_mat("carrot_tower_orange", (0.96, 0.48, 0.14, 1.0), 0.35, 0.42),
            pbr_mat("golden_statue_neon", (0.98, 0.80, 0.22, 1.0), 0.82, 0.22, (0.95, 0.65, 0.12)),
        ],
    }),
    ("worlds/world_02_san_francis_kale.glb", {
        "name": "World02_SanFrancisKale", "kind": "bridge_bay",
        "mats": [
            pbr_mat("bay_steel_deck", (0.14, 0.22, 0.38, 1.0), 0.32, 0.56),
            pbr_mat("cable_stone_piers", (0.28, 0.32, 0.40, 1.0), 0.40, 0.55),
            pbr_mat("kale_bridge_crimson", (0.86, 0.28, 0.20, 1.0), 0.55, 0.38),
            pbr_mat("bay_beacon_cyan", (0.24, 0.90, 0.96, 1.0), 0.68, 0.22, (0.20, 0.82, 0.95)),
        ],
    }),
    ("worlds/world_03_toky_oat.glb", {
        "name": "World03_TokyOat", "kind": "cyber_neon",
        "mats": [
            pbr_mat("cyber_obsidian_deck", (0.09, 0.10, 0.20, 1.0), 0.48, 0.38),
            pbr_mat("toky_indigo_towers", (0.18, 0.18, 0.38, 1.0), 0.42, 0.44),
            pbr_mat("torii_magenta_steel", (0.88, 0.20, 0.56, 1.0), 0.52, 0.34),
            pbr_mat("rhythm_holo_cyan", (0.18, 0.95, 0.92, 1.0), 0.72, 0.18, (0.18, 0.92, 0.96)),
        ],
    }),
    ("worlds/world_04_rome_aine.glb", {
        "name": "World04_RomeAine", "kind": "colosseum",
        "mats": [
            pbr_mat("arena_sandstone", (0.68, 0.54, 0.36, 1.0), 0.10, 0.76),
            pbr_mat("marble_columns", (0.88, 0.84, 0.76, 1.0), 0.18, 0.46),
            pbr_mat("terracotta_tiers", (0.74, 0.32, 0.22, 1.0), 0.16, 0.58),
            pbr_mat("roman_gold_brazier", (0.96, 0.72, 0.20, 1.0), 0.75, 0.24, (0.94, 0.56, 0.10)),
        ],
    }),
    ("worlds/world_05_lond_onion.glb", {
        "name": "World05_LondOnion", "kind": "clocktower",
        "mats": [
            pbr_mat("cobble_slate", (0.16, 0.16, 0.22, 1.0), 0.22, 0.68),
            pbr_mat("gothic_sandstone", (0.44, 0.38, 0.32, 1.0), 0.14, 0.62),
            pbr_mat("library_violet", (0.36, 0.18, 0.56, 1.0), 0.26, 0.48),
            pbr_mat("furtini_clock_glow", (0.48, 0.96, 0.76, 1.0), 0.68, 0.20, (0.40, 0.92, 0.72)),
        ],
    }),
    ("worlds/world_06_mount_vesuvi_apple.glb", {
        "name": "World06_MountVesuviApple", "kind": "volcano",
        "mats": [
            pbr_mat("obsidian_basalt", (0.14, 0.12, 0.14, 1.0), 0.30, 0.66),
            pbr_mat("crimson_crust", (0.48, 0.18, 0.14, 1.0), 0.24, 0.58),
            pbr_mat("trestle_iron", (0.34, 0.32, 0.36, 1.0), 0.76, 0.36),
            pbr_mat("salsa_magma_core", (1.0, 0.36, 0.08, 1.0), 0.20, 0.30, (0.98, 0.32, 0.05)),
        ],
    }),
    ("worlds/world_07_rio_de_jalapeno.glb", {
        "name": "World07_RioDeJalapeno", "kind": "tropical",
        "mats": [
            pbr_mat("jungle_emerald_turf", (0.14, 0.56, 0.28, 1.0), 0.12, 0.66),
            pbr_mat("cliff_limestone", (0.42, 0.38, 0.30, 1.0), 0.14, 0.72),
            pbr_mat("carnival_gold_arch", (0.96, 0.58, 0.16, 1.0), 0.45, 0.38),
            pbr_mat("cascade_aqua_glow", (0.18, 0.88, 0.96, 1.0), 0.52, 0.20, (0.16, 0.82, 0.94)),
        ],
    }),
    ("worlds/world_08_chicag_artichoke.glb", {
        "name": "World08_ChicagArtichoke", "kind": "industrial",
        "mats": [
            pbr_mat("concrete_platform", (0.24, 0.26, 0.30, 1.0), 0.22, 0.70),
            pbr_mat("riveted_steel_girder", (0.42, 0.48, 0.56, 1.0), 0.82, 0.32),
            pbr_mat("hazard_amber_crane", (0.94, 0.66, 0.14, 1.0), 0.55, 0.38),
            pbr_mat("turbine_weld_lime", (0.38, 0.98, 0.42, 1.0), 0.65, 0.22, (0.30, 0.92, 0.34)),
        ],
    }),
    ("worlds/world_09_cosmic_hare_fortress.glb", {
        "name": "World09_CosmicHareFortress", "kind": "cosmic_fortress",
        "mats": [
            pbr_mat("asteroid_slate", (0.16, 0.14, 0.26, 1.0), 0.38, 0.56),
            pbr_mat("fortress_chrome", (0.58, 0.60, 0.74, 1.0), 0.84, 0.24),
            pbr_mat("imperial_violet_hull", (0.46, 0.16, 0.68, 1.0), 0.48, 0.36),
            pbr_mat("orbital_plasma_ring", (0.94, 0.28, 0.98, 1.0), 0.70, 0.18, (0.92, 0.24, 0.96)),
        ],
    }),
    ("worlds/world_10_golden_world.glb", {
        "name": "World10_TheGoldenWorld", "kind": "golden_world",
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

    # Terraced high-detail floating diorama deck + dual perimeter luminous rings + 12 perimeter pylons
    add_cylinder_world(sm0, (0.0, -0.55, 0.0), 7.6, 8.0, 0.55, segs=48, stacks=8)
    add_cylinder_world(sm1, (0.0, -1.05, 0.0), 5.4, 7.4, 0.50, segs=36, stacks=6)
    add_torus_arch(sm2, (0.0, 0.04, 0.0), 7.5, 0.14, 0.0, math.pi * 2.0, arc_steps=64, tube_segs=14, vertical_xy=False)
    for k in range(12):
        ang = k * (math.pi * 2.0 / 12.0)
        bx, bz = math.cos(ang) * 7.1, math.sin(ang) * 7.1
        add_cylinder_world(sm1, (bx, 0.0, bz), 0.34, 0.24, 0.95, segs=16, stacks=5)
        add_cylinder_world(sm3, (bx, 0.95, bz), 0.24, 0.08, 0.35, segs=14, stacks=3)

    kind = spec["kind"]
    if kind == "carrot_city":
        add_cylinder_world(sm1, (0.0, 0.0, 0.0), 1.8, 1.4, 0.9, segs=32, stacks=6)
        add_cylinder_world(sm2, (0.0, 0.9, 0.0), 0.65, 0.18, 2.8, segs=28, stacks=8)
        add_torus_arch(sm3, (0.0, 3.6, 0.0), 1.3, 0.12, 0.0, math.pi * 2.0, arc_steps=48, tube_segs=14, vertical_xy=False)
        for bx, bz, h in ((-4.2, -3.5, 4.8), (4.2, -3.5, 5.4), (-4.5, 2.8, 4.0), (4.5, 2.8, 4.4)):
            add_cylinder_world(sm1, (bx, 0.0, bz), 1.05, 0.92, h, segs=12, stacks=8)
            add_cylinder_world(sm3, (bx, h, bz), 0.82, 0.12, 0.7, segs=12, stacks=4)
    elif kind == "bridge_bay":
        for tx in (-3.6, 3.6):
            for tz in (-0.95, 0.95):
                add_cylinder_world(sm2, (tx, 0.0, tz), 0.44, 0.30, 5.8, segs=18, stacks=10)
            add_torus_arch(sm2, (tx, 4.5, 0.0), 1.15, 0.16, 0.0, math.pi, arc_steps=36, tube_segs=14, vertical_xy=True)
        add_torus_arch(sm3, (0.0, 4.9, 0.0), 3.75, 0.10, math.pi * 1.08, math.pi * 1.92, arc_steps=48, tube_segs=14, vertical_xy=True)
        add_cylinder_world(sm1, (0.0, 0.16, 0.0), 6.2, 6.2, 0.25, segs=24, stacks=4)
    elif kind == "cyber_neon":
        for z in (-3.4, 0.0, 3.4):
            for x in (-2.5, 2.5):
                add_cylinder_world(sm2, (x, 0.0, z), 0.30, 0.22, 4.3, segs=18, stacks=8)
            add_torus_arch(sm3, (0.0, 4.3, z), 2.55, 0.15, 0.0, math.pi, arc_steps=38, tube_segs=14, vertical_xy=True)
        for bx, bz, h in ((-5.2, -2.5, 5.8), (5.2, -2.5, 6.4), (-5.0, 3.0, 4.8), (5.0, 3.0, 5.2)):
            add_cylinder_world(sm1, (bx, 0.0, bz), 0.95, 0.82, h, segs=12, stacks=8)
    elif kind == "colosseum":
        for k in range(14):
            ang = k * (math.pi * 2.0 / 14.0)
            if abs(math.sin(ang)) < 0.18 and math.cos(ang) > 0:
                continue
            px, pz = math.cos(ang) * 5.4, math.sin(ang) * 5.4
            add_cylinder_world(sm1, (px, 0.0, pz), 0.36, 0.28, 3.9, segs=20, stacks=8)
        add_torus_arch(sm2, (0.0, 3.95, 0.0), 5.4, 0.26, 0.0, math.pi * 2.0, arc_steps=56, tube_segs=16, vertical_xy=False)
        add_cylinder_world(sm3, (0.0, 0.0, 0.0), 1.45, 1.0, 0.95, segs=24, stacks=6)
    elif kind == "clocktower":
        add_cylinder_world(sm1, (0.0, 0.0, -2.8), 1.5, 1.2, 6.2, segs=16, stacks=10)
        add_cylinder_world(sm2, (0.0, 6.2, -2.8), 1.25, 0.12, 2.5, segs=16, stacks=6)
        add_torus_arch(sm3, (0.0, 4.8, -1.6), 0.98, 0.11, 0.0, math.pi * 2.0, arc_steps=44, tube_segs=14, vertical_xy=True)
        for px, pz, y in ((-3.5, 1.2, 1.4), (3.5, 1.2, 2.1), (0.0, 3.4, 1.0)):
            add_cylinder_world(sm2, (px, y, pz), 1.35, 1.35, 0.34, segs=22, stacks=4)
    elif kind == "volcano":
        add_cylinder_world(sm1, (0.0, 0.0, -2.2), 4.4, 1.7, 4.7, segs=36, stacks=12)
        add_cylinder_world(sm3, (0.0, 4.2, -2.2), 1.55, 1.45, 0.55, segs=28, stacks=4)
        add_torus_arch(sm3, (0.0, 0.25, 0.0), 5.8, 0.20, 0.0, math.pi * 2.0, arc_steps=52, tube_segs=14, vertical_xy=False)
        for tx in (-2.6, 0.0, 2.6):
            add_cylinder_world(sm2, (tx, 0.0, 3.2), 0.28, 0.20, 1.9, segs=14, stacks=6)
    elif kind == "tropical":
        for cx, cz, h in ((-3.8, -2.8, 4.4), (3.8, -2.8, 4.8), (0.0, -4.4, 5.6)):
            add_cylinder_world(sm1, (cx, 0.0, cz), 1.5, 0.9, h, segs=20, stacks=8)
        add_cylinder_world(sm3, (0.0, 0.0, -2.8), 0.9, 1.2, 5.2, segs=20, stacks=8)
        add_torus_arch(sm2, (0.0, 1.8, 2.4), 3.4, 0.18, 0.0, math.pi, arc_steps=44, tube_segs=14, vertical_xy=True)
    elif kind == "industrial":
        for gx in (-4.4, 4.4):
            for gz in (-3.6, 3.6):
                add_cylinder_world(sm1, (gx, 0.0, gz), 0.36, 0.28, 5.5, segs=16, stacks=10)
            add_cylinder_world(sm2, (gx, 5.5, 0.0), 0.38, 0.38, 0.7, segs=16, stacks=4)
        add_torus_arch(sm2, (0.0, 5.5, -3.6), 4.4, 0.20, 0.0, math.pi, arc_steps=44, tube_segs=14, vertical_xy=True)
        add_cylinder_world(sm3, (0.0, 0.0, 0.0), 1.8, 1.5, 0.75, segs=28, stacks=6)
    elif kind == "cosmic_fortress":
        add_cylinder_world(sm2, (0.0, 0.0, 0.0), 1.8, 0.4, 6.0, segs=24, stacks=12)
        add_torus_arch(sm3, (0.0, 3.2, 0.0), 3.8, 0.15, 0.0, math.pi * 2.0, arc_steps=56, tube_segs=16, vertical_xy=False)
        add_torus_arch(sm1, (0.0, 3.6, 0.0), 4.6, 0.13, 0.0, math.pi * 2.0, arc_steps=56, tube_segs=14, vertical_xy=True)
    else:  # golden_world
        for k in range(12):
            ang = k * (math.pi * 2.0 / 12.0)
            px, pz = math.cos(ang) * 5.0, math.sin(ang) * 5.0
            add_cylinder_world(sm1, (px, 0.0, pz), 0.32, 0.24, 4.8, segs=20, stacks=8)
        add_cylinder_world(sm3, (0.0, 0.4, 0.0), 1.25, 0.24, 4.9, segs=28, stacks=10)
        add_torus_arch(sm2, (0.0, 3.4, 0.0), 3.6, 0.18, 0.0, math.pi, arc_steps=44, tube_segs=14, vertical_xy=True)
        add_torus_arch(sm3, (0.0, 2.2, 0.0), 4.8, 0.14, 0.0, math.pi * 2.0, arc_steps=52, tube_segs=14, vertical_xy=False)

    submeshes = [sm0, sm1, sm2, sm3]
    total_verts = sum(len(s.positions) // 3 for s in submeshes)
    total_tris = sum(len(s.indices) // 3 for s in submeshes)
    glb = pack_glb(spec["mats"], submeshes, spec["name"], None, None, is_character=False)
    return glb, {"verts": total_verts, "tris": total_tris, "bytes": len(glb)}


def main() -> int:
    repo_root = Path(__file__).resolve().parents[1]
    models_root = repo_root / "assets" / "models"

    print("=== Generating 6 Heroes + 6 Villains (Duo-Combo Master Spec: 25 Core + Secondary + 6 Sockets, 5 Morphs, 22 Clips) ===")
    for rel, spec in CHARACTER_AND_VILLAIN_SPECS:
        out = models_root / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        glb, stats = build_character_glb(spec)
        out.write_bytes(glb)
        print(f"  {rel:<36} {stats['verts']:>5} verts  {stats['tris']:>5} tris  {stats['joints']:>2} joints  {stats['clips']:>2} clips  5 morphs  ({stats['bytes']//1024} KB)")

    print("\n=== Generating 10 Sculpted 3D Universe World GLBs (>= 4,000 tris each) ===")
    for rel, spec in WORLD_SPECS:
        out = models_root / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        glb, stats = build_world_glb(spec)
        out.write_bytes(glb)
        print(f"  {rel:<36} {stats['verts']:>5} verts  {stats['tris']:>5} tris  ({stats['bytes']//1024} KB)")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())

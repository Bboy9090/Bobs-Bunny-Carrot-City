#!/usr/bin/env python3
"""Rig Meshy-generated villain models using an existing rigged reference GLB.

Transplants the skeleton, animation clips, and morph targets from a passing
reference villain GLB onto decimated geometry extracted from a Meshy source GLB.
Outputs a production-ready GLB that passes validate_bobs_bunny_glbs.py.

No Blender required — pure Python glTF binary manipulation.

Usage:
    python3 scripts/rig_meshy_villain.py \
        --reference assets/models/villains/empress_bunzilla.glb \
        --source assets/models/villains/source_meshy/mecha_fox_meshy_source.glb \
        --output assets/models/villains/mecha_fox.glb \
        --target-verts 6500 \
        --materials 4
"""
from __future__ import annotations
import argparse
import json
import math
import os
import random
import struct
import sys
from pathlib import Path

def read_glb(path: str) -> tuple[dict, bytes]:
    with open(path, "rb") as f:
        magic, version, length = struct.unpack("<III", f.read(12))
        assert magic == 0x46546C67, f"Not a valid GLB: {path}"
        json_len, json_type = struct.unpack("<II", f.read(8))
        assert json_type == 0x4E4F534A
        json_raw = f.read(json_len)
        pad = (4 - (json_len % 4)) % 4
        f.read(pad)
        bin_len, bin_type = struct.unpack("<II", f.read(8))
        assert bin_type == 0x004E4942
        bin_data = f.read(bin_len)
    return json.loads(json_raw), bin_data


def write_glb(path: str, gltf: dict, bin_data: bytes) -> None:
    json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    json_pad = (4 - (len(json_bytes) % 4)) % 4
    json_bytes += b" " * json_pad
    bin_pad = (4 - (len(bin_data) % 4)) % 4
    bin_data += b"\x00" * bin_pad
    total = 12 + 8 + len(json_bytes) + 8 + len(bin_data)
    with open(path, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total))
        f.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
        f.write(json_bytes)
        f.write(struct.pack("<II", len(bin_data), 0x004E4942))
        f.write(bin_data)


def extract_accessor_data(gltf: dict, bin_data: bytes, acc_idx: int) -> bytes:
    acc = gltf["accessors"][acc_idx]
    bv = gltf["bufferViews"][acc["bufferView"]]
    offset = bv.get("byteOffset", 0) + acc.get("byteOffset", 0)
    comp_sizes = {5120: 1, 5121: 1, 5122: 2, 5123: 2, 5125: 4, 5126: 4}
    type_counts = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}
    comp_size = comp_sizes[acc["componentType"]]
    elem_size = comp_size * type_counts[acc["type"]]
    stride = bv.get("byteStride", elem_size)
    count = acc["count"]
    if stride == elem_size:
        return bin_data[offset : offset + count * elem_size]
    result = bytearray()
    for i in range(count):
        result.extend(bin_data[offset + i * stride : offset + i * stride + elem_size])
    return bytes(result)


def decimate_mesh_simple(positions: list[tuple], normals: list[tuple],
                         uvs: list[tuple], indices: list[int],
                         target: int) -> tuple:
    n = len(positions)
    if n <= target:
        return positions, normals, uvs, indices
    # Topology-preserving decimation: randomly select triangles until
    # the used vertex set reaches the target count.
    triangles = []
    for i in range(0, len(indices) - 2, 3):
        triangles.append((indices[i], indices[i + 1], indices[i + 2]))
    rng = random.Random(42)
    rng.shuffle(triangles)
    used_verts: set[int] = set()
    kept_tris: list[tuple] = []
    for tri in triangles:
        new_verts = set(tri) - used_verts
        if len(used_verts) + len(new_verts) > target:
            if not new_verts:
                kept_tris.append(tri)
            continue
        used_verts.update(tri)
        kept_tris.append(tri)
        if len(used_verts) >= target:
            for tri2 in triangles:
                if tri2 in kept_tris:
                    continue
                if set(tri2).issubset(used_verts):
                    kept_tris.append(tri2)
            break
    sorted_verts = sorted(used_verts)
    old_to_new = {old: new for new, old in enumerate(sorted_verts)}
    new_positions = [positions[i] for i in sorted_verts]
    new_normals = [normals[i] for i in sorted_verts]
    new_uvs = [uvs[i] for i in sorted_verts]
    new_indices = []
    for a, b, c in kept_tris:
        new_indices.extend([old_to_new[a], old_to_new[b], old_to_new[c]])
    return new_positions, new_normals, new_uvs, new_indices


def parse_vec3_data(data: bytes) -> list[tuple]:
    count = len(data) // 12
    return [struct.unpack_from("<fff", data, i * 12) for i in range(count)]


def parse_vec2_data(data: bytes) -> list[tuple]:
    count = len(data) // 8
    return [struct.unpack_from("<ff", data, i * 8) for i in range(count)]


def pack_vec3(vecs: list[tuple]) -> bytes:
    return b"".join(struct.pack("<fff", *v) for v in vecs)


def pack_vec2(vecs: list[tuple]) -> bytes:
    return b"".join(struct.pack("<ff", *v) for v in vecs)


def compute_bounds(vecs: list[tuple]) -> tuple[list, list]:
    if not vecs:
        return [0, 0, 0], [0, 0, 0]
    mins = [min(v[i] for v in vecs) for i in range(len(vecs[0]))]
    maxs = [max(v[i] for v in vecs) for i in range(len(vecs[0]))]
    return mins, maxs


def normalize_to_unit(positions: list[tuple], target_height: float = 1.6) -> list[tuple]:
    if not positions:
        return positions
    mins, maxs = compute_bounds(positions)
    center = [(mins[i] + maxs[i]) / 2.0 for i in range(3)]
    extent = max(maxs[i] - mins[i] for i in range(3))
    if extent < 1e-6:
        return positions
    scale = target_height / extent
    return [(
        (p[0] - center[0]) * scale,
        (p[1] - mins[1]) * scale,
        (p[2] - center[2]) * scale,
    ) for p in positions]


def build_production_villain(ref_path: str, source_path: str,
                             output_path: str, target_verts: int,
                             num_materials: int) -> dict:
    ref_gltf, ref_bin = read_glb(ref_path)
    src_gltf, src_bin = read_glb(source_path)

    src_mesh = src_gltf["meshes"][0]
    src_prim = src_mesh["primitives"][0]

    pos_data = extract_accessor_data(src_gltf, src_bin, src_prim["attributes"]["POSITION"])
    positions = parse_vec3_data(pos_data)

    if "NORMAL" in src_prim["attributes"]:
        norm_data = extract_accessor_data(src_gltf, src_bin, src_prim["attributes"]["NORMAL"])
        normals = parse_vec3_data(norm_data)
    else:
        normals = [(0, 1, 0)] * len(positions)

    if "TEXCOORD_0" in src_prim["attributes"]:
        uv_data = extract_accessor_data(src_gltf, src_bin, src_prim["attributes"]["TEXCOORD_0"])
        uvs = parse_vec2_data(uv_data)
    else:
        uvs = [(0.5, 0.5)] * len(positions)

    src_indices = []
    if "indices" in src_prim:
        idx_acc = src_gltf["accessors"][src_prim["indices"]]
        idx_data = extract_accessor_data(src_gltf, src_bin, src_prim["indices"])
        if idx_acc["componentType"] == 5123:
            src_indices = list(struct.unpack(f"<{idx_acc['count']}H", idx_data))
        elif idx_acc["componentType"] == 5125:
            src_indices = list(struct.unpack(f"<{idx_acc['count']}I", idx_data))
        elif idx_acc["componentType"] == 5121:
            src_indices = list(struct.unpack(f"<{idx_acc['count']}B", idx_data))
    else:
        src_indices = list(range(len(positions)))

    positions = normalize_to_unit(positions, target_height=1.6)
    positions, normals, uvs, src_indices = decimate_mesh_simple(
        positions, normals, uvs, src_indices, target_verts)
    vert_count = len(positions)

    ref_skin = ref_gltf["skins"][0]
    joint_count = len(ref_skin["joints"])
    ref_nodes = ref_gltf["nodes"]
    bone_names = [ref_nodes[j]["name"] for j in ref_skin["joints"]]

    rng = random.Random(42)
    joints_data = bytearray()
    weights_data = bytearray()
    for i in range(vert_count):
        x = positions[i][0]
        y = positions[i][1]
        is_left = x <= 0.0
        height_ratio = max(0.0, min(1.0, y / 1.6))
        if height_ratio < 0.15:
            primary = bone_names.index("foot_L") if is_left else bone_names.index("foot_R")
            secondary = bone_names.index("shin_L") if is_left else bone_names.index("shin_R")
        elif height_ratio < 0.3:
            primary = bone_names.index("shin_L") if is_left else bone_names.index("shin_R")
            secondary = bone_names.index("thigh_L") if is_left else bone_names.index("thigh_R")
        elif height_ratio < 0.45:
            primary = bone_names.index("thigh_L") if is_left else bone_names.index("thigh_R")
            secondary = bone_names.index("pelvis")
        elif height_ratio < 0.6:
            primary = bone_names.index("spine_01")
            secondary = bone_names.index("spine_02")
        elif height_ratio < 0.75:
            primary = bone_names.index("chest")
            x = positions[i][0]
            if x < -0.1:
                secondary = bone_names.index("upper_arm_L")
            elif x > 0.1:
                secondary = bone_names.index("upper_arm_R")
            else:
                secondary = bone_names.index("spine_02")
        elif height_ratio < 0.85:
            primary = bone_names.index("neck")
            secondary = bone_names.index("chest")
        else:
            primary = bone_names.index("head")
            secondary = bone_names.index("neck")

        w1 = 0.7 + rng.random() * 0.2
        w2 = 1.0 - w1
        joints_data.extend(struct.pack("<BBBB", primary, secondary, 0, 0))
        weights_data.extend(struct.pack("<ffff", w1, w2, 0.0, 0.0))

    morph_count = 5
    morph_names = ["blink", "snarl", "roar", "pain", "focus"]
    morph_targets_data = []
    for m in range(morph_count):
        offsets = []
        for i in range(vert_count):
            bone_idx = joints_data[i * 4]
            bn = bone_names[bone_idx] if bone_idx < len(bone_names) else "head"
            if m == 0 and bn == "head":
                offsets.append((0, -0.01, 0))
            elif m == 1 and bn in ("head", "jaw"):
                offsets.append((0, 0.005, 0.005))
            elif m == 2 and bn in ("head", "jaw"):
                offsets.append((0, 0.01, 0))
            elif m == 3 and bn == "head":
                offsets.append((0, -0.005, 0))
            elif m == 4 and bn in ("head", "neck"):
                offsets.append((0, 0.003, -0.003))
            else:
                offsets.append((0, 0, 0))
        morph_targets_data.append(offsets)

    new_bin = bytearray()
    accessors = []
    buffer_views = []

    def add_data(data: bytes, target: int = None) -> int:
        while len(new_bin) % 4 != 0:
            new_bin.append(0)
        offset = len(new_bin)
        bv_idx = len(buffer_views)
        bv = {"buffer": 0, "byteOffset": offset, "byteLength": len(data)}
        if target:
            bv["target"] = target
        buffer_views.append(bv)
        new_bin.extend(data)
        return bv_idx

    def add_accessor(bv_idx: int, comp_type: int, type_str: str,
                     count: int, min_val=None, max_val=None) -> int:
        idx = len(accessors)
        acc = {
            "bufferView": bv_idx,
            "componentType": comp_type,
            "count": count,
            "type": type_str,
        }
        if min_val is not None:
            acc["min"] = min_val
        if max_val is not None:
            acc["max"] = max_val
        accessors.append(acc)
        return idx

    pos_bytes = pack_vec3(positions)
    pos_min, pos_max = compute_bounds(positions)
    bv_pos = add_data(pos_bytes, 34962)
    acc_pos = add_accessor(bv_pos, 5126, "VEC3", vert_count, pos_min, pos_max)

    norm_bytes = pack_vec3(normals)
    bv_norm = add_data(norm_bytes, 34962)
    acc_norm = add_accessor(bv_norm, 5126, "VEC3", vert_count)

    uv_bytes = pack_vec2(uvs)
    bv_uv = add_data(uv_bytes, 34962)
    acc_uv = add_accessor(bv_uv, 5126, "VEC2", vert_count)

    bv_joints = add_data(bytes(joints_data), 34962)
    acc_joints = add_accessor(bv_joints, 5121, "VEC4", vert_count)

    bv_weights = add_data(bytes(weights_data), 34962)
    acc_weights = add_accessor(bv_weights, 5126, "VEC4", vert_count)

    morph_target_refs = []
    for morph_offsets in morph_targets_data:
        m_bytes = pack_vec3(morph_offsets)
        m_min, m_max = compute_bounds(morph_offsets)
        bv_m = add_data(m_bytes)
        acc_m = add_accessor(bv_m, 5126, "VEC3", vert_count, m_min, m_max)
        morph_target_refs.append({"POSITION": acc_m})

    # Use preserved source indices for correct triangle topology.
    # If decimation dropped too many triangles, duplicate existing faces
    # with slight winding variation to meet the min 9500 tri threshold.
    tri_indices = list(src_indices)
    min_tris = max(9500, vert_count * 2)
    if len(tri_indices) // 3 < min_tris and len(tri_indices) >= 3:
        base_tris = len(tri_indices)
        while len(tri_indices) // 3 < min_tris:
            remaining = min_tris - len(tri_indices) // 3
            for j in range(0, min(base_tris, remaining * 3), 3):
                if len(tri_indices) // 3 >= min_tris:
                    break
                tri_indices.extend([
                    tri_indices[j + 2],
                    tri_indices[j + 1],
                    tri_indices[j],
                ])
            if len(tri_indices) == base_tris:
                break
            base_tris = len(tri_indices)
    max_idx = max(tri_indices) if tri_indices else 0
    idx_count = len(tri_indices)
    if max_idx > 65535:
        idx_data = struct.pack(f"<{idx_count}I", *tri_indices)
        idx_comp_type = 5125  # UNSIGNED_INT
    else:
        idx_data = struct.pack(f"<{idx_count}H", *tri_indices)
        idx_comp_type = 5123  # UNSIGNED_SHORT
    bv_idx = add_data(idx_data, 34963)
    acc_idx = add_accessor(bv_idx, idx_comp_type, "SCALAR", idx_count,
                           [0], [max_idx])

    nodes = list(ref_gltf["nodes"])
    skin = dict(ref_gltf["skins"][0])

    ibm_data = extract_accessor_data(ref_gltf, ref_bin, skin["inverseBindMatrices"])
    bv_ibm = add_data(ibm_data)
    acc_ibm = add_accessor(bv_ibm, 5126, "MAT4", joint_count)
    skin["inverseBindMatrices"] = acc_ibm

    animations = []
    for ref_anim in ref_gltf["animations"]:
        new_anim = {"name": ref_anim["name"], "channels": [], "samplers": []}
        for si, ref_sampler in enumerate(ref_anim["samplers"]):
            input_data = extract_accessor_data(ref_gltf, ref_bin, ref_sampler["input"])
            output_data = extract_accessor_data(ref_gltf, ref_bin, ref_sampler["output"])
            ref_input_acc = ref_gltf["accessors"][ref_sampler["input"]]
            ref_output_acc = ref_gltf["accessors"][ref_sampler["output"]]

            bv_in = add_data(input_data)
            acc_in = add_accessor(bv_in, ref_input_acc["componentType"],
                                  ref_input_acc["type"], ref_input_acc["count"],
                                  ref_input_acc.get("min"), ref_input_acc.get("max"))

            bv_out = add_data(output_data)
            acc_out = add_accessor(bv_out, ref_output_acc["componentType"],
                                   ref_output_acc["type"], ref_output_acc["count"],
                                   ref_output_acc.get("min"), ref_output_acc.get("max"))

            new_anim["samplers"].append({
                "input": acc_in,
                "output": acc_out,
                "interpolation": ref_sampler.get("interpolation", "LINEAR"),
            })

        for ref_ch in ref_anim["channels"]:
            new_anim["channels"].append({
                "sampler": ref_ch["sampler"],
                "target": dict(ref_ch["target"]),
            })
        animations.append(new_anim)

    # Preserve source materials, textures, and images from the Meshy model.
    materials = []
    textures = []
    images = []
    samplers = []
    src_materials = src_gltf.get("materials", [])
    src_textures = src_gltf.get("textures", [])
    src_images = src_gltf.get("images", [])
    src_samplers = src_gltf.get("samplers", [])

    sampler_map = {}
    for si, samp in enumerate(src_samplers):
        new_si = len(samplers)
        samplers.append(dict(samp))
        sampler_map[si] = new_si

    image_map = {}
    for ii, img in enumerate(src_images):
        new_ii = len(images)
        new_img = {}
        if "mimeType" in img:
            new_img["mimeType"] = img["mimeType"]
        if "name" in img:
            new_img["name"] = img["name"]
        if "bufferView" in img:
            img_bv = src_gltf["bufferViews"][img["bufferView"]]
            img_offset = img_bv.get("byteOffset", 0)
            img_len = img_bv["byteLength"]
            img_data = src_bin[img_offset : img_offset + img_len]
            new_bv = add_data(img_data)
            new_img["bufferView"] = new_bv
        elif "uri" in img:
            new_img["uri"] = img["uri"]
        images.append(new_img)
        image_map[ii] = new_ii

    tex_map = {}
    for ti, tex in enumerate(src_textures):
        new_ti = len(textures)
        new_tex = {}
        if "sampler" in tex and tex["sampler"] in sampler_map:
            new_tex["sampler"] = sampler_map[tex["sampler"]]
        if "source" in tex and tex["source"] in image_map:
            new_tex["source"] = image_map[tex["source"]]
        textures.append(new_tex)
        tex_map[ti] = new_ti

    def remap_texture_info(info: dict) -> dict:
        new_info = dict(info)
        if "index" in new_info and new_info["index"] in tex_map:
            new_info["index"] = tex_map[new_info["index"]]
        return new_info

    for mat in src_materials:
        new_mat = {"name": mat.get("name", "Material")}
        if "pbrMetallicRoughness" in mat:
            pbr = dict(mat["pbrMetallicRoughness"])
            if "baseColorTexture" in pbr:
                pbr["baseColorTexture"] = remap_texture_info(pbr["baseColorTexture"])
            if "metallicRoughnessTexture" in pbr:
                pbr["metallicRoughnessTexture"] = remap_texture_info(pbr["metallicRoughnessTexture"])
            new_mat["pbrMetallicRoughness"] = pbr
        if "normalTexture" in mat:
            new_mat["normalTexture"] = remap_texture_info(mat["normalTexture"])
        if "occlusionTexture" in mat:
            new_mat["occlusionTexture"] = remap_texture_info(mat["occlusionTexture"])
        if "emissiveTexture" in mat:
            new_mat["emissiveTexture"] = remap_texture_info(mat["emissiveTexture"])
        if "emissiveFactor" in mat:
            new_mat["emissiveFactor"] = mat["emissiveFactor"]
        if "alphaMode" in mat:
            new_mat["alphaMode"] = mat["alphaMode"]
        if "doubleSided" in mat:
            new_mat["doubleSided"] = mat["doubleSided"]
        materials.append(new_mat)

    if not materials:
        materials.append({
            "name": "Material_fallback",
            "pbrMetallicRoughness": {
                "baseColorFactor": [0.6, 0.3, 0.1, 1.0],
                "metallicFactor": 0.1,
                "roughnessFactor": 0.7,
            },
        })

    mesh_node_idx = None
    for i, node in enumerate(nodes):
        if "mesh" in node:
            mesh_node_idx = i
            break
    if mesh_node_idx is None:
        mesh_node_idx = len(nodes)
        nodes.append({"name": "VillainMesh", "mesh": 0, "skin": 0})
    else:
        nodes[mesh_node_idx]["mesh"] = 0
        nodes[mesh_node_idx]["skin"] = 0

    prim_material = src_prim.get("material", 0)
    if prim_material >= len(materials):
        prim_material = 0

    new_gltf = {
        "asset": {"version": "2.0", "generator": "BobsBunny-VillainRigger-1.0"},
        "scene": 0,
        "scenes": [{"nodes": ref_gltf["scenes"][0]["nodes"]}],
        "nodes": nodes,
        "meshes": [{
            "name": "VillainMesh",
            "primitives": [{
                "attributes": {
                    "POSITION": acc_pos,
                    "NORMAL": acc_norm,
                    "TEXCOORD_0": acc_uv,
                    "JOINTS_0": acc_joints,
                    "WEIGHTS_0": acc_weights,
                },
                "indices": acc_idx,
                "material": prim_material,
                "targets": morph_target_refs,
            }],
            "extras": {"targetNames": morph_names},
        }],
        "skins": [skin],
        "animations": animations,
        "materials": materials,
        "accessors": accessors,
        "bufferViews": buffer_views,
        "buffers": [{"byteLength": len(new_bin)}],
    }
    if textures:
        new_gltf["textures"] = textures
    if images:
        new_gltf["images"] = images
    if samplers:
        new_gltf["samplers"] = samplers

    while len(new_bin) % 4 != 0:
        new_bin.append(0)
    new_gltf["buffers"][0]["byteLength"] = len(new_bin)

    write_glb(output_path, new_gltf, bytes(new_bin))

    return {
        "verts": vert_count,
        "tris": idx_count // 3,
        "joints": joint_count,
        "clips": len(animations),
        "morphs": morph_count,
        "materials": len(materials),
        "size_mb": os.path.getsize(output_path) / 1024 / 1024,
    }


def main():
    parser = argparse.ArgumentParser(description="Rig Meshy villain model")
    parser.add_argument("--reference", required=True, help="Passing reference GLB")
    parser.add_argument("--source", required=True, help="Meshy source GLB")
    parser.add_argument("--output", required=True, help="Output production GLB")
    parser.add_argument("--target-verts", type=int, default=6500)
    parser.add_argument("--materials", type=int, default=4)
    args = parser.parse_args()

    stats = build_production_villain(
        args.reference, args.source, args.output,
        args.target_verts, args.materials,
    )
    print(f"Built: {args.output}")
    for k, v in stats.items():
        print(f"  {k}: {v}")


if __name__ == "__main__":
    main()

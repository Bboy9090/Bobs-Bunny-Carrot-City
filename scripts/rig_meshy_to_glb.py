#!/usr/bin/env python3
"""Rig a Meshy-generated GLB onto the standard 36-joint skeleton.

Takes a template GLB (with skeleton, animations, morph targets) and a
Meshy-generated GLB (with high-poly textured mesh), decimates the mesh,
auto-skins it to the template skeleton, and produces a production-ready
GLB for mobile.

Usage:
  python3 -I scripts/rig_meshy_to_glb.py \
    --template assets/models/villains/mecha_fox.glb \
    --mesh /tmp/meshy_downloads/roxy_sparks.glb \
    --output assets/models/characters/roxy_sparks.glb \
    --target-verts 6500 --morph-count 4 --target-height 1.95
"""

import argparse
import json
import math
import os
import struct
import sys
from io import BytesIO

import numpy as np
import trimesh


def read_glb(path):
    with open(path, 'rb') as f:
        magic = f.read(4)
        assert magic == b'glTF', f"Not a GLB: {path}"
        version = struct.unpack('<I', f.read(4))[0]
        total = struct.unpack('<I', f.read(4))[0]
        json_len = struct.unpack('<I', f.read(4))[0]
        json_type = f.read(4)
        json_data = json.loads(f.read(json_len))
        bin_len = struct.unpack('<I', f.read(4))[0]
        bin_type = f.read(4)
        bin_data = f.read(bin_len)
    return json_data, bin_data


def write_glb(path, json_data, bin_data):
    json_bytes = json.dumps(json_data, separators=(',', ':')).encode('utf-8')
    while len(json_bytes) % 4 != 0:
        json_bytes += b' '
    while len(bin_data) % 4 != 0:
        bin_data += b'\x00'
    total = 12 + 8 + len(json_bytes) + 8 + len(bin_data)
    with open(path, 'wb') as f:
        f.write(b'glTF')
        f.write(struct.pack('<I', 2))
        f.write(struct.pack('<I', total))
        f.write(struct.pack('<I', len(json_bytes)))
        f.write(b'JSON')
        f.write(json_bytes)
        f.write(struct.pack('<I', len(bin_data)))
        f.write(b'BIN\x00')
        f.write(bin_data)


def read_accessor(gltf, bin_data, acc_idx):
    acc = gltf['accessors'][acc_idx]
    bv = gltf['bufferViews'][acc['bufferView']]
    offset = bv.get('byteOffset', 0) + acc.get('byteOffset', 0)
    count = acc['count']
    type_sizes = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}
    comp_types = {5120: ('b', 1), 5121: ('B', 1), 5122: ('h', 2), 5123: ('H', 2),
                  5125: ('I', 4), 5126: ('f', 4)}
    nc = type_sizes[acc['type']]
    fc, cs = comp_types[acc['componentType']]
    stride = bv.get('byteStride', nc * cs)
    result = []
    for i in range(count):
        pos = offset + i * stride
        vals = struct.unpack_from(f'<{nc}{fc}', bin_data, pos)
        result.append(vals if nc > 1 else vals[0])
    return result


def get_joint_world_positions(gltf):
    nodes = gltf['nodes']
    skins = gltf.get('skins', [])
    if not skins:
        return {}
    joint_indices = skins[0]['joints']
    parent_map = {}
    for ni, node in enumerate(nodes):
        for child in node.get('children', []):
            parent_map[child] = ni

    def world_pos(ni):
        t = list(nodes[ni].get('translation', [0, 0, 0]))
        cur = ni
        while cur in parent_map:
            cur = parent_map[cur]
            pt = nodes[cur].get('translation', [0, 0, 0])
            t[0] += pt[0]; t[1] += pt[1]; t[2] += pt[2]
        return tuple(t)

    return {ji: world_pos(ji) for ji in joint_indices}


def compute_skinning(positions, joint_world_pos, joint_indices, max_inf=4):
    joints_data = []
    weights_data = []
    for vx, vy, vz in positions:
        dists = []
        for li, jni in enumerate(joint_indices):
            if jni not in joint_world_pos:
                continue
            jx, jy, jz = joint_world_pos[jni]
            d = math.sqrt((vx-jx)**2 + (vy-jy)**2 + (vz-jz)**2)
            dists.append((d, li))
        dists.sort(key=lambda x: x[0])
        top = dists[:max_inf]
        inv = [(1.0 / max(d, 0.0005), idx) for d, idx in top]
        total = sum(w for w, _ in inv)
        norm = [(w / total, idx) for w, idx in inv]
        while len(norm) < max_inf:
            norm.append((0.0, 0))
        joints_data.append(tuple(idx for _, idx in norm))
        weights_data.append(tuple(wt for wt, _ in norm))
    return joints_data, weights_data


def pack_vec(data, fmt, nc):
    buf = BytesIO()
    for item in data:
        if isinstance(item, (tuple, list)):
            buf.write(struct.pack(f'<{nc}{fmt}', *item))
        else:
            buf.write(struct.pack(f'<{fmt}', item))
    return buf.getvalue()


def pad4(bio):
    while bio.tell() % 4:
        bio.write(b'\x00')


def add_bv(out_json, buf_offset, data_bytes, target=None):
    idx = len(out_json['bufferViews'])
    bv = {'buffer': 0, 'byteOffset': buf_offset, 'byteLength': len(data_bytes)}
    if target:
        bv['target'] = target
    out_json['bufferViews'].append(bv)
    return idx


def add_acc(out_json, bv_idx, comp_type, count, acc_type, min_vals=None, max_vals=None):
    idx = len(out_json['accessors'])
    acc = {'bufferView': bv_idx, 'componentType': comp_type, 'count': count, 'type': acc_type}
    if min_vals is not None:
        acc['min'] = min_vals
    if max_vals is not None:
        acc['max'] = max_vals
    out_json['accessors'].append(acc)
    return idx


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--template', required=True)
    parser.add_argument('--mesh', required=True)
    parser.add_argument('--output', required=True)
    parser.add_argument('--target-verts', type=int, default=6500)
    parser.add_argument('--morph-count', type=int, default=4)
    parser.add_argument('--target-height', type=float, default=0)
    args = parser.parse_args()

    print(f"Loading template: {args.template}")
    tmpl_json, tmpl_bin = read_glb(args.template)

    print(f"Loading Meshy mesh: {args.mesh}")
    scene = trimesh.load(args.mesh, force='scene')
    geometries = list(scene.geometry.values())
    if not geometries:
        print("ERROR: No geometry found")
        sys.exit(1)

    mesh = geometries[0]
    if hasattr(mesh, 'visual') and hasattr(mesh.visual, 'material'):
        orig_visual = mesh.visual
    else:
        orig_visual = None

    print(f"  Original: {len(mesh.vertices)} verts, {len(mesh.faces)} faces")

    # Decimate
    target_faces = args.target_verts * 2
    if len(mesh.faces) > target_faces:
        print(f"  Decimating to ~{target_faces} faces...")
        import fast_simplification
        target_reduction = 1.0 - (target_faces / len(mesh.faces))
        verts_out, faces_out = fast_simplification.simplify(
            mesh.vertices.astype(np.float64),
            mesh.faces.astype(np.int64),
            target_reduction=target_reduction,
        )
        mesh = trimesh.Trimesh(vertices=verts_out, faces=faces_out, process=False)
        print(f"  After decimation: {len(mesh.vertices)} verts, {len(mesh.faces)} faces")

    # Scale to target height
    if args.target_height > 0:
        bounds = mesh.bounds
        h = bounds[1][1] - bounds[0][1]
        if h > 0:
            scale = args.target_height / h
            mesh.apply_scale(scale)
            center_y = (mesh.bounds[0][1] + mesh.bounds[1][1]) / 2
            mesh.apply_translation([0, -mesh.bounds[0][1], 0])
            print(f"  Scaled to height {args.target_height}")

    # Extract texture from original Meshy GLB
    mesh_json, mesh_bin = read_glb(args.mesh)

    # Get skeleton info from template
    joint_indices = tmpl_json['skins'][0]['joints']
    joint_world_pos = get_joint_world_positions(tmpl_json)
    print(f"Template: {len(joint_indices)} joints, {len(tmpl_json['animations'])} anims")

    # Compute skinning
    positions = [(v[0], v[1], v[2]) for v in mesh.vertices]
    print("Computing skinning weights...")
    joints_data, weights_data = compute_skinning(positions, joint_world_pos, joint_indices)

    # Build output GLB
    out_json = json.loads(json.dumps(tmpl_json))
    out_bin = BytesIO()
    out_bin.write(tmpl_bin)
    pad4(out_bin)
    tmpl_end = out_bin.tell()

    # --- Write mesh position data ---
    pos_data = pack_vec(positions, 'f', 3)
    pos_offset = out_bin.tell()
    out_bin.write(pos_data)
    pad4(out_bin)
    pos_min = [min(p[i] for p in positions) for i in range(3)]
    pos_max = [max(p[i] for p in positions) for i in range(3)]

    # --- Write mesh normal data ---
    normals = [(n[0], n[1], n[2]) for n in mesh.vertex_normals]
    norm_data = pack_vec(normals, 'f', 3)
    norm_offset = out_bin.tell()
    out_bin.write(norm_data)
    pad4(out_bin)

    # --- Write UV data ---
    has_uv = hasattr(mesh.visual, 'uv') and mesh.visual.uv is not None and len(mesh.visual.uv) > 0
    if has_uv:
        uvs = [(u[0], u[1]) for u in mesh.visual.uv]
    else:
        uvs = [(0.5, 0.5)] * len(positions)
    uv_data = pack_vec(uvs, 'f', 2)
    uv_offset = out_bin.tell()
    out_bin.write(uv_data)
    pad4(out_bin)

    # --- Write index data ---
    indices = mesh.faces.flatten().tolist()
    idx_data = pack_vec(indices, 'I', 1)
    idx_offset = out_bin.tell()
    out_bin.write(idx_data)
    pad4(out_bin)

    # --- Write joint indices ---
    j_data = pack_vec(joints_data, 'H', 4)
    j_offset = out_bin.tell()
    out_bin.write(j_data)
    pad4(out_bin)

    # --- Write weights ---
    w_data = pack_vec(weights_data, 'f', 4)
    w_offset = out_bin.tell()
    out_bin.write(w_data)
    pad4(out_bin)

    # --- Write morph targets (zeros for now) ---
    morph_names = ['Smile', 'Frown', 'Surprise', 'Angry', 'Smirk', 'Determined'][:args.morph_count]
    morph_zero = bytes(len(positions) * 12)
    morph_offsets = []
    for _ in range(args.morph_count):
        morph_offsets.append(out_bin.tell())
        out_bin.write(morph_zero)
        pad4(out_bin)

    # --- Copy texture image from Meshy GLB ---
    tex_offset = None
    tex_length = 0
    tex_mime = 'image/png'
    mesh_images = mesh_json.get('images', [])
    if mesh_images:
        img = mesh_images[0]
        if 'bufferView' in img:
            ibv = mesh_json['bufferViews'][img['bufferView']]
            ioff = ibv.get('byteOffset', 0)
            ilen = ibv['byteLength']
            tex_data = mesh_bin[ioff:ioff + ilen]
            tex_offset = out_bin.tell()
            tex_length = len(tex_data)
            tex_mime = img.get('mimeType', 'image/png')
            out_bin.write(tex_data)
            pad4(out_bin)
            print(f"  Texture: {tex_length} bytes ({tex_mime})")

    final_bin = out_bin.getvalue()
    vc = len(positions)
    ic = len(indices)

    # Update buffer
    out_json['buffers'] = [{'byteLength': len(final_bin)}]

    # Clear old mesh-related buffer views/accessors but keep skeleton ones
    # We need to preserve template's animation data buffer views
    # Strategy: append new buffer views, remap mesh to them
    bv_base = len(out_json['bufferViews'])
    ac_base = len(out_json['accessors'])

    # Position BV+Acc
    pos_bv = add_bv(out_json, pos_offset, pos_data, target=34962)
    pos_ac = add_acc(out_json, pos_bv, 5126, vc, 'VEC3', pos_min, pos_max)

    # Normal BV+Acc
    norm_bv = add_bv(out_json, norm_offset, norm_data, target=34962)
    norm_ac = add_acc(out_json, norm_bv, 5126, vc, 'VEC3')

    # UV BV+Acc
    uv_bv = add_bv(out_json, uv_offset, uv_data, target=34962)
    uv_ac = add_acc(out_json, uv_bv, 5126, vc, 'VEC2')

    # Index BV+Acc
    idx_bv = add_bv(out_json, idx_offset, idx_data, target=34963)
    idx_ac = add_acc(out_json, idx_bv, 5125, ic, 'SCALAR')

    # Joint BV+Acc
    j_bv = add_bv(out_json, j_offset, j_data, target=34962)
    j_ac = add_acc(out_json, j_bv, 5123, vc, 'VEC4')

    # Weight BV+Acc
    w_bv = add_bv(out_json, w_offset, w_data, target=34962)
    w_ac = add_acc(out_json, w_bv, 5126, vc, 'VEC4')

    # Morph BV+Acc
    morph_acs = []
    for mo in morph_offsets:
        mbv = add_bv(out_json, mo, morph_zero)
        mac = add_acc(out_json, mbv, 5126, vc, 'VEC3')
        morph_acs.append(mac)

    # Texture image BV + image + sampler + texture + material
    if tex_offset is not None:
        tex_bv = add_bv(out_json, tex_offset, final_bin[tex_offset:tex_offset+tex_length])
        img_idx = len(out_json.get('images', []))
        if 'images' not in out_json:
            out_json['images'] = []
        out_json['images'].append({'bufferView': tex_bv, 'mimeType': tex_mime})

        samp_idx = len(out_json.get('samplers', []))
        if 'samplers' not in out_json:
            out_json['samplers'] = []
        out_json['samplers'].append({
            'magFilter': 9729, 'minFilter': 9987,
            'wrapS': 10497, 'wrapT': 10497
        })

        tex_idx = len(out_json.get('textures', []))
        if 'textures' not in out_json:
            out_json['textures'] = []
        out_json['textures'].append({'sampler': samp_idx, 'source': img_idx})

        mat_idx = len(out_json.get('materials', []))
        if 'materials' not in out_json:
            out_json['materials'] = []
        out_json['materials'].append({
            'name': 'meshy_pbr',
            'pbrMetallicRoughness': {
                'baseColorTexture': {'index': tex_idx},
                'metallicFactor': 0.0,
                'roughnessFactor': 0.7
            },
            'doubleSided': False
        })
    else:
        mat_idx = 0

    # Update mesh primitive
    new_prim = {
        'attributes': {
            'POSITION': pos_ac,
            'NORMAL': norm_ac,
            'TEXCOORD_0': uv_ac,
            'JOINTS_0': j_ac,
            'WEIGHTS_0': w_ac,
        },
        'indices': idx_ac,
        'material': mat_idx,
        'targets': [{'POSITION': mac} for mac in morph_acs],
    }

    out_json['meshes'][0]['primitives'] = [new_prim]
    out_json['meshes'][0]['extras'] = {'targetNames': morph_names}
    out_json['meshes'][0].pop('weights', None)

    # Update mesh node weights
    for ni, node in enumerate(out_json['nodes']):
        if 'mesh' in node:
            node['weights'] = [0.0] * len(morph_names)

    print(f"Writing: {args.output}")
    os.makedirs(os.path.dirname(args.output) or '.', exist_ok=True)
    write_glb(args.output, out_json, final_bin)

    # Verify
    sz = os.path.getsize(args.output)
    vj, vb = read_glb(args.output)
    vs = vj.get('skins', [])
    va = vj.get('animations', [])
    vm = vj.get('materials', [])
    vp = vj['meshes'][0]['primitives'][0]
    ht = any('baseColorTexture' in m.get('pbrMetallicRoughness', {}) for m in vm)
    print(f"\nVerification:")
    print(f"  Size: {sz/1024:.0f} KB")
    print(f"  Joints: {len(vs[0]['joints']) if vs else 0}")
    print(f"  Animations: {len(va)}")
    print(f"  Has texture: {ht}")
    print(f"  Has skinning: {'JOINTS_0' in vp['attributes']}")
    print(f"  Morph targets: {len(vp.get('targets', []))}")
    print("Done!")


if __name__ == '__main__':
    main()

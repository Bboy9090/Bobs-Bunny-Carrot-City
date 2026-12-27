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
    --target-verts 6500 --morph-count 4 --target-height 1.95 \
    --tex-size 512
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
from scipy.spatial import cKDTree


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


def extract_meshy_uvs(mesh_json, mesh_bin):
    """Extract UV coordinates from the original Meshy GLB."""
    meshes = mesh_json.get('meshes', [])
    if not meshes:
        return None, None
    prim = meshes[0]['primitives'][0]
    attrs = prim.get('attributes', {})
    if 'TEXCOORD_0' not in attrs:
        return None, None
    uvs = read_accessor(mesh_json, mesh_bin, attrs['TEXCOORD_0'])
    positions = read_accessor(mesh_json, mesh_bin, attrs['POSITION'])
    return np.array(positions), np.array(uvs)


def transfer_uvs(orig_positions, orig_uvs, new_positions):
    """Transfer UVs from original mesh to decimated mesh via nearest-vertex lookup."""
    tree = cKDTree(orig_positions)
    _, indices = tree.query(new_positions, k=1)
    return orig_uvs[indices]


def compress_texture(image_data, mime_type, target_size=512):
    """Resize texture to target_size x target_size, return as JPEG bytes."""
    from PIL import Image
    img = Image.open(BytesIO(image_data))
    if img.mode == 'RGBA':
        bg = Image.new('RGB', img.size, (128, 128, 128))
        bg.paste(img, mask=img.split()[3])
        img = bg
    elif img.mode != 'RGB':
        img = img.convert('RGB')
    img = img.resize((target_size, target_size), Image.LANCZOS)
    out = BytesIO()
    img.save(out, format='JPEG', quality=80, optimize=True)
    return out.getvalue()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--template', required=True)
    parser.add_argument('--mesh', required=True)
    parser.add_argument('--output', required=True)
    parser.add_argument('--target-verts', type=int, default=6500)
    parser.add_argument('--morph-count', type=int, default=4)
    parser.add_argument('--target-height', type=float, default=0)
    parser.add_argument('--tex-size', type=int, default=512)
    args = parser.parse_args()

    print(f"Loading template: {args.template}")
    tmpl_json, tmpl_bin = read_glb(args.template)

    print(f"Loading Meshy mesh: {args.mesh}")
    mesh_json, mesh_bin = read_glb(args.mesh)

    scene = trimesh.load(args.mesh, force='scene')
    geometries = list(scene.geometry.values())
    if not geometries:
        print("ERROR: No geometry found")
        sys.exit(1)

    mesh = geometries[0]
    orig_verts = np.array(mesh.vertices, copy=True)
    print(f"  Original: {len(mesh.vertices)} verts, {len(mesh.faces)} faces")

    # Extract UVs from original Meshy GLB (via raw glTF, not trimesh, for reliability)
    orig_positions_gltf, orig_uvs_gltf = extract_meshy_uvs(mesh_json, mesh_bin)
    if orig_uvs_gltf is not None:
        print(f"  Original UVs: {len(orig_uvs_gltf)} from glTF accessor")
    else:
        print("  WARNING: No UVs found in Meshy GLB")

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

    # Transfer UVs from original to decimated mesh
    if orig_uvs_gltf is not None and orig_positions_gltf is not None:
        decimated_uvs = transfer_uvs(
            orig_positions_gltf.astype(np.float64),
            orig_uvs_gltf.astype(np.float64),
            np.array(mesh.vertices, dtype=np.float64)
        )
        print(f"  Transferred {len(decimated_uvs)} UVs via nearest-vertex")
    else:
        decimated_uvs = np.full((len(mesh.vertices), 2), 0.5)
        print("  WARNING: Using fallback UVs (0.5, 0.5)")

    # Scale to target height
    if args.target_height > 0:
        bounds = mesh.bounds
        h = bounds[1][1] - bounds[0][1]
        if h > 0:
            scale = args.target_height / h
            mesh.apply_scale(scale)
            mesh.apply_translation([0, -mesh.bounds[0][1], 0])
            print(f"  Scaled to height {args.target_height}")

    # Get skeleton info from template
    joint_indices = tmpl_json['skins'][0]['joints']
    joint_world_pos = get_joint_world_positions(tmpl_json)
    print(f"Template: {len(joint_indices)} joints, {len(tmpl_json['animations'])} anims")

    # Compute skinning
    positions = [(v[0], v[1], v[2]) for v in mesh.vertices]
    print("Computing skinning weights...")
    joints_data, weights_data = compute_skinning(positions, joint_world_pos, joint_indices)

    # Compress texture from Meshy GLB
    tex_compressed = None
    mesh_images = mesh_json.get('images', [])
    if mesh_images:
        img = mesh_images[0]
        if 'bufferView' in img:
            ibv = mesh_json['bufferViews'][img['bufferView']]
            ioff = ibv.get('byteOffset', 0)
            ilen = ibv['byteLength']
            raw_tex = mesh_bin[ioff:ioff + ilen]
            print(f"  Raw texture: {len(raw_tex)/1024:.0f} KB ({img.get('mimeType', '?')})")
            tex_compressed = compress_texture(raw_tex, img.get('mimeType', 'image/jpeg'), args.tex_size)
            print(f"  Compressed texture: {len(tex_compressed)/1024:.0f} KB (JPEG {args.tex_size}x{args.tex_size})")

    # Build output GLB — keep only skeleton data from template
    # We need: nodes, skins, animations and their buffer views/accessors
    # We strip: template mesh data, materials, images, textures, samplers
    out_json = json.loads(json.dumps(tmpl_json))

    # Identify which buffer views are used by animations (keep those)
    anim_bvs = set()
    anim_accs = set()
    for anim in out_json.get('animations', []):
        for sampler in anim.get('samplers', []):
            anim_accs.add(sampler['input'])
            anim_accs.add(sampler['output'])
    # Also keep skin's inverseBindMatrices
    for skin in out_json.get('skins', []):
        if 'inverseBindMatrices' in skin:
            anim_accs.add(skin['inverseBindMatrices'])
    for acc_idx in anim_accs:
        acc = out_json['accessors'][acc_idx]
        anim_bvs.add(acc['bufferView'])

    # Copy only needed template binary data (animation + skin data)
    out_bin = BytesIO()
    bv_remap = {}
    for old_bv_idx in sorted(anim_bvs):
        bv = tmpl_json['bufferViews'][old_bv_idx]
        offset = bv.get('byteOffset', 0)
        length = bv['byteLength']
        data = tmpl_bin[offset:offset + length]
        new_offset = out_bin.tell()
        out_bin.write(data)
        pad4(out_bin)
        bv_remap[old_bv_idx] = (new_offset, length)

    # Rebuild buffer views for kept data
    new_buffer_views = []
    old_to_new_bv = {}
    for old_bv_idx in sorted(anim_bvs):
        new_offset, length = bv_remap[old_bv_idx]
        old_bv = tmpl_json['bufferViews'][old_bv_idx]
        new_bv = {'buffer': 0, 'byteOffset': new_offset, 'byteLength': length}
        if 'byteStride' in old_bv:
            new_bv['byteStride'] = old_bv['byteStride']
        old_to_new_bv[old_bv_idx] = len(new_buffer_views)
        new_buffer_views.append(new_bv)

    # Rebuild accessors for kept data
    new_accessors = []
    old_to_new_acc = {}
    for old_acc_idx in sorted(anim_accs):
        old_acc = tmpl_json['accessors'][old_acc_idx]
        new_acc = dict(old_acc)
        new_acc['bufferView'] = old_to_new_bv[old_acc['bufferView']]
        old_to_new_acc[old_acc_idx] = len(new_accessors)
        new_accessors.append(new_acc)

    # Update animation references
    for anim in out_json.get('animations', []):
        for sampler in anim.get('samplers', []):
            sampler['input'] = old_to_new_acc[sampler['input']]
            sampler['output'] = old_to_new_acc[sampler['output']]
    # Update skin references
    for skin in out_json.get('skins', []):
        if 'inverseBindMatrices' in skin:
            skin['inverseBindMatrices'] = old_to_new_acc[skin['inverseBindMatrices']]

    out_json['bufferViews'] = new_buffer_views
    out_json['accessors'] = new_accessors

    # Now append new mesh data
    vc = len(positions)

    # Position
    pos_data = pack_vec(positions, 'f', 3)
    pos_offset = out_bin.tell()
    out_bin.write(pos_data)
    pad4(out_bin)
    pos_min = [min(p[i] for p in positions) for i in range(3)]
    pos_max = [max(p[i] for p in positions) for i in range(3)]

    # Normals
    normals = [(n[0], n[1], n[2]) for n in mesh.vertex_normals]
    norm_data = pack_vec(normals, 'f', 3)
    norm_offset = out_bin.tell()
    out_bin.write(norm_data)
    pad4(out_bin)

    # UVs (transferred from original mesh)
    uvs = [(float(u[0]), float(u[1])) for u in decimated_uvs]
    uv_data = pack_vec(uvs, 'f', 2)
    uv_offset = out_bin.tell()
    out_bin.write(uv_data)
    pad4(out_bin)

    # Indices
    indices = mesh.faces.flatten().tolist()
    ic = len(indices)
    idx_data = pack_vec(indices, 'I', 1)
    idx_offset = out_bin.tell()
    out_bin.write(idx_data)
    pad4(out_bin)

    # Joint indices
    j_data = pack_vec(joints_data, 'H', 4)
    j_offset = out_bin.tell()
    out_bin.write(j_data)
    pad4(out_bin)

    # Weights
    w_data = pack_vec(weights_data, 'f', 4)
    w_offset = out_bin.tell()
    out_bin.write(w_data)
    pad4(out_bin)

    # Morph targets (zero displacements)
    morph_names = ['Smile', 'Frown', 'Surprise', 'Angry', 'Smirk', 'Determined'][:args.morph_count]
    morph_zero = bytes(vc * 12)
    morph_offsets = []
    for _ in range(args.morph_count):
        morph_offsets.append(out_bin.tell())
        out_bin.write(morph_zero)
        pad4(out_bin)

    # Compressed texture
    tex_bv_idx = None
    if tex_compressed:
        tex_offset = out_bin.tell()
        out_bin.write(tex_compressed)
        pad4(out_bin)

    final_bin = out_bin.getvalue()

    # Add buffer views and accessors for mesh data
    pos_bv = add_bv(out_json, pos_offset, pos_data, target=34962)
    pos_ac = add_acc(out_json, pos_bv, 5126, vc, 'VEC3', pos_min, pos_max)

    norm_bv = add_bv(out_json, norm_offset, norm_data, target=34962)
    norm_ac = add_acc(out_json, norm_bv, 5126, vc, 'VEC3')

    uv_bv = add_bv(out_json, uv_offset, uv_data, target=34962)
    uv_ac = add_acc(out_json, uv_bv, 5126, vc, 'VEC2')

    idx_bv = add_bv(out_json, idx_offset, idx_data, target=34963)
    idx_ac = add_acc(out_json, idx_bv, 5125, ic, 'SCALAR')

    j_bv = add_bv(out_json, j_offset, j_data, target=34962)
    j_ac = add_acc(out_json, j_bv, 5123, vc, 'VEC4')

    w_bv = add_bv(out_json, w_offset, w_data, target=34962)
    w_ac = add_acc(out_json, w_bv, 5126, vc, 'VEC4')

    morph_acs = []
    for mo in morph_offsets:
        mbv = add_bv(out_json, mo, morph_zero)
        mac = add_acc(out_json, mbv, 5126, vc, 'VEC3')
        morph_acs.append(mac)

    # Build single clean material with compressed texture
    out_json['samplers'] = [{
        'magFilter': 9729, 'minFilter': 9987,
        'wrapS': 10497, 'wrapT': 10497
    }]

    if tex_compressed:
        tex_bv_idx = add_bv(out_json, tex_offset, tex_compressed)
        out_json['images'] = [{'bufferView': tex_bv_idx, 'mimeType': 'image/jpeg'}]
        out_json['textures'] = [{'sampler': 0, 'source': 0}]
        out_json['materials'] = [{
            'name': 'Material',
            'pbrMetallicRoughness': {
                'baseColorTexture': {'index': 0, 'texCoord': 0},
                'baseColorFactor': [1.0, 1.0, 1.0, 1.0],
                'metallicFactor': 0.0,
                'roughnessFactor': 0.7
            },
            'doubleSided': False
        }]
        mat_idx = 0
    else:
        out_json['images'] = []
        out_json['textures'] = []
        out_json['materials'] = [{
            'name': 'Material',
            'pbrMetallicRoughness': {
                'baseColorFactor': [0.8, 0.8, 0.8, 1.0],
                'metallicFactor': 0.0,
                'roughnessFactor': 0.9
            }
        }]
        mat_idx = 0

    # Build mesh primitive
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

    out_json['meshes'] = [{'name': 'Mesh', 'primitives': [new_prim],
                           'extras': {'targetNames': morph_names}}]

    # Update node mesh weights
    for node in out_json['nodes']:
        if 'mesh' in node:
            node['weights'] = [0.0] * len(morph_names)

    # Update buffer size
    out_json['buffers'] = [{'byteLength': len(final_bin)}]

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
    n_mats = len(vm)
    n_imgs = len(vj.get('images', []))
    ht = any('baseColorTexture' in m.get('pbrMetallicRoughness', {}) for m in vm)
    print(f"\nVerification:")
    print(f"  Size: {sz/1024:.0f} KB")
    print(f"  Joints: {len(vs[0]['joints']) if vs else 0}")
    print(f"  Animations: {len(va)}")
    print(f"  Materials: {n_mats}, Images: {n_imgs}")
    print(f"  Has texture: {ht}")
    print(f"  Has skinning: {'JOINTS_0' in vp['attributes']}")
    print(f"  Morph targets: {len(vp.get('targets', []))}")
    print(f"  Material idx on mesh: {vp['material']}")
    print("Done!")


if __name__ == '__main__':
    main()

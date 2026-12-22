#!/usr/bin/env python3
"""Read-only character GLB qualification: real skin weights and exact buffer-view byte attribution.
Not art approval, animation playback, GPU-resident memory, or a substitute for device tests.
"""
import argparse
import collections
import hashlib
import json
import pathlib
import runpy
import struct

ROOT = pathlib.Path(__file__).resolve().parents[1]
CLIP_CONTRACT = runpy.run_path(str(ROOT / "tests/3d/test_bob_dual_skin_contract.py"))
Glb = CLIP_CONTRACT["Glb"]
EXPECTED_CLIPS = set(CLIP_CONTRACT["CLIPS"])
CATEGORIES = ("texture", "animation", "morph", "geometry", "skin")

def image_size(data):
    if data.startswith(b"\x89PNG\r\n\x1a\n") and len(data) >= 24:
        return list(struct.unpack_from(">II", data, 16))
    if data.startswith(b"\xff\xd8"):
        i = 2
        while i + 4 <= len(data):
            if data[i] != 255:
                return None
            while i < len(data) and data[i] == 255:
                i += 1
            if i >= len(data):
                break
            tag = data[i]
            i += 1
            if tag in (0xd8, 0xd9) or 0xd0 <= tag <= 0xd7:
                continue
            if i + 2 > len(data):
                break
            length = struct.unpack_from(">H", data, i)[0]
            if length < 2 or i + length > len(data):
                break
            if tag in (0xc0,0xc1,0xc2,0xc3,0xc5,0xc6,0xc7,0xc9,0xca,0xcb,0xcd,0xce,0xcf) and length >= 7:
                h,w = struct.unpack_from(">HH", data, i+3)
                return [w,h]
            i += length
    return None

def attrib(g):
    d = g.doc
    tags = collections.defaultdict(set)
    def use_view(view, category):
        tags[view].add(category)
    def use_accessor(index, category):
        a = d["accessors"][index]
        if "bufferView" in a:
            use_view(a["bufferView"], category)
        for v in a.get("sparse", {}).values():
            if isinstance(v, dict) and "bufferView" in v:
                use_view(v["bufferView"], category)
    for im in d.get("images", []):
        if "bufferView" in im:
            use_view(im["bufferView"], "texture")
    for a in d.get("animations", []):
        for s in a["samplers"]:
            use_accessor(s["input"], "animation")
            use_accessor(s["output"], "animation")
    for mesh in d.get("meshes", []):
        for prim in mesh["primitives"]:
            for a in prim["attributes"].values():
                use_accessor(a, "geometry")
            if "indices" in prim:
                use_accessor(prim["indices"], "geometry")
            for target in prim.get("targets", []):
                for a in target.values():
                    use_accessor(a, "morph")
    for skin in d.get("skins", []):
        if "inverseBindMatrices" in skin:
            use_accessor(skin["inverseBindMatrices"], "skin")
    edges = collections.defaultdict(list)
    for i,v in enumerate(d.get("bufferViews", [])):
        if v.get("buffer",0) != 0:
            raise ValueError("External/non-GLB buffer")
        lo = v.get("byteOffset",0)
        hi = lo + v["byteLength"]
        if not 0 <= lo <= hi <= len(g.bin):
            raise ValueError("Buffer view outside BIN chunk")
        if lo != hi:
            for cat in tags[i] or {"other_views"}:
                edges[lo].append((cat,1))
                edges[hi].append((cat,-1))
    edges[0]; edges[len(g.bin)]
    totals = collections.Counter({c:0 for c in CATEGORIES+("shared_views","other_views","unreferenced_or_padding")})
    active = collections.Counter()
    previous = 0
    for at in sorted(edges):
        categories = {k for k,v in active.items() if v>0}
        category = next(iter(categories)) if len(categories)==1 else ("shared_views" if categories else "unreferenced_or_padding")
        totals[category] += at-previous
        for cat,delta in edges[at]:
            active[cat] += delta
        previous = at
    assert sum(totals.values()) == len(g.bin)
    return dict(totals)

def audit(path):
    g=Glb(path);d=g.doc
    clips=[a.get("name","") for a in d.get("animations",[])]
    defects=[];vertices=weighted=invalid=unskinned=0
    mesh_nodes=[n for n in d.get("nodes",[]) if "mesh" in n]
    all_joints={i for s in d.get("skins",[]) for i in s.get("joints",[])}
    bound_meshes=set()
    for node in mesh_nodes:
        mesh=d["meshes"][node["mesh"]]
        if "skin" not in node:
            unskinned+=1
            continue
        bound_meshes.add(node["mesh"])
        joint_count=len(d["skins"][node["skin"]]["joints"])
        for p in mesh["primitives"]:
            a=p["attributes"]
            count=d["accessors"][a["POSITION"]]["count"]
            vertices+=count
            if not {"JOINTS_0","WEIGHTS_0"} <= a.keys():
                invalid+=count; continue
            js=g.read(a["JOINTS_0"]); ws=g.read(a["WEIGHTS_0"])
            wa=d["accessors"][a["WEIGHTS_0"]]
            multiplier=1
            if wa.get("normalized"):
                multiplier={5121:255,5123:65535}.get(wa["componentType"],1)
            if len(js)!=count or len(ws)!=count:
                invalid+=count; continue
            for j,w in zip(js,ws):
                w=[x/multiplier for x in w]
                if abs(sum(w)-1)>0.02 or any(x<0 or (x>0 and not 0<=idx<joint_count) for idx,x in zip(j,w)):
                    invalid+=1
                else:
                    weighted+=1
    if not bound_meshes or not all_joints: defects.append("no_bound_skin")
    if invalid: defects.append("invalid_weighted_vertices")
    if unskinned: defects.append("unskinned_mesh_nodes_review")
    missing=sorted(EXPECTED_CLIPS-set(clips))
    if missing: defects.append("missing_gameplay_clips")
    images=[]
    for i,im in enumerate(d.get("images",[])):
        if "bufferView" not in im:
            images.append({"index":i,"external":True});continue
        view=d["bufferViews"][im["bufferView"]];start=view.get("byteOffset",0)
        images.append({"index":i,"bytes":view["byteLength"],"mime":im.get("mimeType"),"size":image_size(g.bin[start:start+view["byteLength"]])})
    used={}
    for m in d.get("materials",[]):
        p=m.get("pbrMetallicRoughness",{})
        for key in ("baseColorTexture","metallicRoughnessTexture"):
            if key in p: used[key]=used.get(key,0)+1
        for key in ("normalTexture","occlusionTexture","emissiveTexture"):
            if key in m: used[key]=used.get(key,0)+1
    payload=attrib(g)
    over=path.stat().st_size-len(g.bin)
    assert sum(payload.values())+over==path.stat().st_size
    return {"path":path.relative_to(ROOT).as_posix(),"sha256":hashlib.sha256(path.read_bytes()).hexdigest(),
            "file_bytes":path.stat().st_size,"glb_container_json_bytes":over,"bin_bytes":len(g.bin),
            "payload_bytes":payload,"skins":len(d.get("skins",[])),"joints":len(all_joints),
            "skinned_vertex_instances":vertices,"valid_weights":weighted,"invalid_weights":invalid,
            "unskinned_mesh_nodes":unskinned,"clips":len(clips),"missing_clips":missing,
            "morph_targets_max":max((len(p.get("targets",[])) for m in d.get("meshes",[]) for p in m["primitives"]),default=0),
            "material_texture_references":used,"images":images,"structural_review_flags":defects}

def main():
    p=argparse.ArgumentParser();p.add_argument("--json",type=pathlib.Path,required=True);a=p.parse_args()
    paths=[]
    for category in ("characters","villains","bosses"):
        paths.extend(x for x in (ROOT/"assets/models"/category).glob("*.glb") if "backup" not in x.name)
    if not paths:
        raise SystemExit("No production character GLBs: cannot qualify")
    rows=[];errors=[]
    for path in sorted(paths):
        try:
            r=audit(path);rows.append(r)
            print(path.name, "joints",r["joints"],"clips",r["clips"],"morph",r["morph_targets_max"],"weights",r["valid_weights"],"/",r["skinned_vertex_instances"],"flags",r["structural_review_flags"])
        except (AssertionError,KeyError,ValueError,IndexError,struct.error) as e:
            errors.append({"path":path.relative_to(ROOT).as_posix(),"error":str(e) or type(e).__name__})
            print("ERROR",path.name,repr(e))
    a.json.write_text(json.dumps({"assets":rows,"errors":errors},indent=2),encoding="utf-8")
    if errors:
        raise SystemExit("Some GLBs could not be inspected; see JSON")

if __name__ == "__main__":
    main()

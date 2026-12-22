"""Restore the exact authored PBR base colors where the known failed black bake is referenced.

No geometry, normals, weights, animations, source images or BIN bytes are altered.
Palette: scripts/blender/build_nextgen_assets.py (main and build_character_body).
Not an art-bible rebake or new reference-art generation.
"""
import argparse, hashlib, json, pathlib, struct
ROOT = pathlib.Path(__file__).resolve().parents[1]
BAD = "67d36fdc0c7209d2670728dfd2eb7d9eb83da8fab3a2c33b3327e653e1b3f6a7"
PALETTES = {
 "characters/roxy_sparks": ((.85,.75,.90),(.9,.2,.5),(.6,.3,.7)),
 "villains/sly_scout_fox": ((.85,.50,.20),(.95,.90,.80),(.2,.2,.22)),
 "villains/wrench_fox": ((.70,.40,.18),(.4,.4,.45),(.3,.3,.32)),
 "villains/don_foxone": ((.60,.35,.15),(.85,.75,.10),(.8,.1,.1)),
}
def color_for(name, palette):
    body, accent, accessory = palette
    if name == "body": return body
    if name.startswith("eye_"): return (.95,.95,.98)
    if name.startswith("pupil_"): return (.02,.02,.05)
    if name == "accent" or name.startswith(("glove_","shoe_")): return accent
    if name in ("backpack","hat"): return accessory
    raise ValueError("Unqualified material: " + name)
def split(raw):
    magic,version,total,n,t=struct.unpack_from("<4sIIII",raw)
    assert (magic,version,total,t)==(b"glTF",2,len(raw),0x4e4f534a)
    bl,bt=struct.unpack_from("<II",raw,20+n)
    assert bt==0x004e4942 and 28+n+bl==len(raw)
    return json.loads(raw[20:20+n]),raw[28+n:]
def repair(raw, key):
    d,binary=split(raw); prefix=key.split("/")[-1]+"_"; changed=0
    for m in d["materials"]:
        assert m["name"].startswith(prefix)
        p=m["pbrMetallicRoughness"]
        expected=[*color_for(m["name"][len(prefix):],PALETTES[key]),1.]
        if "baseColorTexture" not in p:
            assert p["baseColorFactor"]==expected
            continue
        tex=d["textures"][p["baseColorTexture"]["index"]]
        im=d["images"][tex["source"]]; v=d["bufferViews"][im["bufferView"]]
        start=v.get("byteOffset",0)
        actual=hashlib.sha256(binary[start:start+v["byteLength"]]).hexdigest()
        if actual != BAD:
            raise ValueError(f"Unrecognized bake: {key} {m['name']} {actual}")
        del p["baseColorTexture"]; p["baseColorFactor"]=expected; changed+=1
    if not changed: return raw,0
    j=json.dumps(d,separators=(",",":")).encode(); j+=b" "*((-len(j))%4)
    result=struct.pack("<4sIIII",b"glTF",2,28+len(j)+len(binary),len(j),0x4e4f534a)+j+struct.pack("<II",len(binary),0x004e4942)+binary
    after,b=split(result); assert b==binary
    before,_=split(raw)
    untouched=lambda x:{k:v for k,v in x.items() if k!="materials"}
    assert untouched(before)==untouched(after)
    return result,changed
def main():
    args=argparse.ArgumentParser(); args.add_argument("--apply",action="store_true"); a=args.parse_args()
    updates=[]
    for key in PALETTES:
        path=ROOT/"assets/models"/(key+".glb")
        raw=path.read_bytes(); fixed,n=repair(raw,key); updates.append((path,fixed,n))
        print(key, "failed base-color references:",n,"BIN preserved",hashlib.sha256(split(raw)[1]).hexdigest())
    if a.apply:
        for p,b,n in updates:
            if n: p.write_bytes(b)
    elif any(n for _,_,n in updates):
        raise SystemExit("Black bakes remain; run --apply to repair only known images")
if __name__=="__main__": main()

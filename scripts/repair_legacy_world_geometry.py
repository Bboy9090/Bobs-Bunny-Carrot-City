#!/usr/bin/env python3
"""Deterministic repair of confirmed legacy axis/plank defects, not a re-export.

Read exact immutable source GLBs from the admitted base commit. Only selected
POSITION/NORMAL accessors and their bounds change; original topology, UVs,
materials, indices and all unrelated bytes remain intact. Court also receives
a four-vertex wood underlay, below court markings and existing planks.
"""
import argparse
import collections
import hashlib
import json
import math
import pathlib
import struct
import subprocess

ROOT = pathlib.Path(__file__).resolve().parents[1]
BASE = "e17f0cffcabc2d73f9eb1657943e4973828d2263"
SOURCES = {
    "world_01_new_carrot_city.glb": "29428a22395b71ae092c63a649b12f13e06ed8547e0880768aabfa3b7f12221f",
    "cosmic_court_arena.glb": "5bd163f65c4ef5bb9027ab633a2666872b460f4dfffc03f6fd6f284133eaf075",
}
EXPECTED = {
    "world_01_new_carrot_city.glb": {"lamp_post":20,"tree_trunk":8,"fountain_stone":2,"water":1,"carrot_tower":5},
    "cosmic_court_arena.glb": {"court_wood":1,"stanchion_steel":2,"truss_steel":12,"net_white":2},
}


def digest(x):
    return hashlib.sha256(x).hexdigest()


def decode(raw):
    magic, ver, total, jl, jt = struct.unpack_from("<5I", raw)
    assert (magic,ver,total,jt)==(0x46546C67,2,len(raw),0x4E4F534A)
    doc=json.loads(raw[20:20+jl])
    bl,bt=struct.unpack_from("<II",raw,20+jl)
    assert bt==0x004E4942 and 28+jl+bl==len(raw)
    return doc, bytearray(raw[28+jl:])


def encode(doc, data):
    js=json.dumps(doc,separators=(",",":"),ensure_ascii=False).encode()
    js+=b" "*(-len(js)%4)
    return struct.pack("<5I",0x46546C67,2,28+len(js)+len(data),len(js),0x4E4F534A)+js+struct.pack("<II",len(data),0x004E4942)+data


def accessor(doc, data, i):
    a=doc["accessors"][i]; v=doc["bufferViews"][a["bufferView"]]
    assert "sparse" not in a and v.get("buffer",0)==0
    fmt="<"+{5126:"f",5123:"H",5125:"I",5121:"B"}[a["componentType"]]*{"VEC3":3,"SCALAR":1}[a["type"]]
    st=v.get("byteStride",struct.calcsize(fmt)); start=v.get("byteOffset",0)+a.get("byteOffset",0)
    return [struct.unpack_from(fmt,data,start+j*st) for j in range(a["count"])],start,st,fmt


def components(pts, idx):
    parent=list(range(len(pts)))
    def find(i):
        while parent[i]!=i:
            parent[i]=parent[parent[i]]; i=parent[i]
        return i
    def join(a,b): parent[find(a)]=find(b)
    seen={}
    for i,p in enumerate(pts):
        k=tuple(round(x,5) for x in p)
        if k in seen: join(i,seen[k])
        else: seen[k]=i
    for i in range(0,len(idx),3):
        a,b,c=idx[i:i+3]; join(a,b); join(a,c)
    groups=collections.defaultdict(list)
    for i in range(len(pts)): groups[find(i)].append(i)
    return list(groups.values())


def bounds(pts, group):
    lo=[min(pts[j][k] for j in group) for k in range(3)]
    hi=[max(pts[j][k] for j in group) for k in range(3)]
    return [(a+b)*.5 for a,b in zip(lo,hi)], [b-a for a,b in zip(lo,hi)]


def unit(v):
    s=math.sqrt(sum(x*x for x in v))
    assert s>1e-8
    return tuple(x/s for x in v)


def rotate(p, c):
    x,y,z=(p[i]-c[i] for i in range(3))
    return (c[0]+x,c[1]+z,c[2]-y)


def repair(name, raw):
    assert digest(raw)==SOURCES[name], "unrecognized original"
    doc,data=decode(raw)
    before=bytes(data)
    counts=collections.Counter()
    spans=[]
    changed_accessors=set()
    for q in doc["meshes"][0]["primitives"]:
        mat=doc["materials"][q["material"]]["name"]
        if mat not in EXPECTED[name]: continue
        pi=q["attributes"]["POSITION"]; ni=q["attributes"]["NORMAL"]
        p,po,ps,pf=accessor(doc,data,pi); n,no,ns,nf=accessor(doc,data,ni)
        idx,_,_,_=accessor(doc,data,q["indices"])
        assert pf==nf=="<fff" and len(p)==len(n)
        groups=components(p,[x[0] for x in idx])
        for g in groups:
            c,s=bounds(p,g)
            if mat=="fountain_stone" and s[0]<.8 and s[1]<.8: continue # intact spherical spout
            if mat=="stanchion_steel" and s[1]<1: continue # horizontal support arm is correct
            if mat=="court_wood":
                assert abs(s[0]-28/15)<.001 and abs(s[1]-15)<.001
                for j in g:
                    x,y,z=p[j]; p[j]=(15*x,y,z)
                    nx,ny,nz=n[j]; n[j]=unit((nx/15,ny,nz))
            elif mat=="net_white":
                # The source applied its taper after world translation: one ring
                # was scaled about WORLD origin. Invert that, then taper locally.
                rim_x=math.copysign(12.45,c[0]); center=(rim_x,0.,-2.84)
                assert 5.3<s[0]<5.6 and abs(s[1]-.42)<.002
                for j in g:
                    x,y,z=p[j]
                    assert abs(abs(y)-.21)<.005
                    if y<0: x/=0.6; z/=0.6
                    u,v,w=rotate((x,y,z),center)
                    if y<0: u=center[0]+.6*(u-center[0]); v*=.6
                    p[j]=(u,v,w)
                    if abs(n[j][1])>.8: n[j]=(0.,0.,-math.copysign(1.,n[j][1]))
                    else:
                        # Side normals of a conical frustum, radius grows upward
                        # (negative legacy Z) by 0.116 m over 0.42 m.
                        ux,uy,_=unit((u-center[0],v,0.))
                        n[j]=unit((ux,uy,.116/.42))
            else:
                # Original cylinders' axis is GLB +Y; intended engine up is -Z.
                for j in g:
                    p[j]=rotate(p[j],c)
                    x,y,z=n[j]; n[j]=(x,z,-y)
            counts[mat]+=1
        for v,offset,stride,fmt,ai in [(p,po,ps,pf,pi),(n,no,ns,nf,ni)]:
            a=doc["accessors"][ai]
            for j,xyz in enumerate(v):
                struct.pack_into(fmt,data,offset+j*stride,*xyz)
                spans.append((offset+j*stride,offset+j*stride+12))
            # Bounds are computed on actual serialized float32 values.
            serialized=[struct.unpack_from(fmt,data,offset+j*stride) for j in range(len(v))]
            if "min" in a: a["min"]=[min(x[k] for x in serialized) for k in range(3)]
            if "max" in a: a["max"]=[max(x[k] for x in serialized) for k in range(3)]
            changed_accessors.add(ai)
    assert dict(counts)==EXPECTED[name], (name,counts)
    allowed=bytearray(len(data))
    for a,b in spans: allowed[a:b]=b"\1"*(b-a)
    assert all(a==b or allowed[i] for i,(a,b) in enumerate(zip(before,data)))
    original_doc,_=decode(raw)
    for i,a in enumerate(doc["accessors"]):
        old=original_doc["accessors"][i]
        assert {k:v for k,v in a.items() if k not in ("min","max")}=={k:v for k,v in old.items() if k not in ("min","max")}
        if i not in changed_accessors: assert a==old
    assert {k:v for k,v in original_doc.items() if k!="accessors"}=={k:v for k,v in doc.items() if k!="accessors"}
    if name=="cosmic_court_arena.glb":
        # The authored beveled planks have rounded ends exposing dark deck.
        # Preserve every original plank and add exactly one same-material
        # planar cap beneath their upper surface, above the deck.
        def add_accessor(values,fmt,kind,target,component,bounds=False):
            pad=(-len(data))%4
            data.extend(b"\0"*pad)
            start=len(data)
            for v in values: data.extend(struct.pack(fmt,*v))
            vi=len(doc["bufferViews"])
            doc["bufferViews"].append({"buffer":0,"byteOffset":start,"byteLength":len(data)-start,"target":target})
            a={"bufferView":vi,"componentType":component,"count":len(values),"type":kind}
            if bounds:
                a["min"]=[min(v[i] for v in values) for i in range(len(values[0]))]
                a["max"]=[max(v[i] for v in values) for i in range(len(values[0]))]
            ai=len(doc["accessors"]);doc["accessors"].append(a)
            return ai
        q=next(q for q in doc["meshes"][0]["primitives"] if doc["materials"][q["material"]]["name"]=="court_wood")
        points=[(-14.,-7.5,.04),(-14.,7.5,.04),(14.,7.5,.04),(14.,-7.5,.04)]
        attrs={"POSITION":add_accessor(points,"<fff","VEC3",34962,5126,True),
               "NORMAL":add_accessor([(0.,0.,-1.)]*4,"<fff","VEC3",34962,5126),
               "TEXCOORD_0":add_accessor([(0.,0.),(0.,1.),(1.,1.),(1.,0.)],"<ff","VEC2",34962,5126)}
        indices=add_accessor([(0,),(1,),(2,),(0,),(2,),(3,)],"<H","SCALAR",34963,5123)
        doc["meshes"][0]["primitives"].append({"attributes":attrs,"indices":indices,"material":q["material"]})
        data.extend(b"\0"*((-len(data))%4));doc["buffers"][0]["byteLength"]=len(data)
    result=encode(doc,data)
    print(name, "components",dict(counts),"result",digest(result))
    return result


def main():
    ap=argparse.ArgumentParser(); ap.add_argument("--apply",action="store_true"); args=ap.parse_args()
    plans=[]
    for n in SOURCES:
        p=ROOT/"assets/models/worlds"/n
        orig=subprocess.check_output(["git","show",f"{BASE}:{p.relative_to(ROOT).as_posix()}"],cwd=ROOT)
        fixed=repair(n,orig)
        actual=p.read_bytes()
        assert actual in (orig,fixed) or (n=="cosmic_court_arena.glb" and digest(actual)=="3a79ea950fc9129aca84f407b2effb6324f50263c9da0ef89e6359d2d6b5a40b"), f"unexpected divergence: {p}"
        plans.append((p,actual,fixed))
    for p,actual,fixed in plans:
        if actual==fixed: print("VERIFIED",p.name)
        elif args.apply:
            tmp=p.with_suffix(".glb.wave2h_tmp"); tmp.write_bytes(fixed); tmp.replace(p)
            assert p.read_bytes()==fixed
            print("REPAIRED",p.name)
        else: raise SystemExit(f"Pending geometry repair: {p}")
if __name__=="__main__":
    main()

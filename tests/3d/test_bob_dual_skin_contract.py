"""Exact production Bob LOD binary contract and sampled numeric deformation.
Not a visual approval, a socket test replacement, or a performance benchmark.
"""
import bisect
import json
import math
from pathlib import Path
import struct
import unittest

ROOT = Path(__file__).resolve().parents[2] / "assets/models/characters"
CLIPS = ("ability_cast attack_1 attack_2 attack_3 breathing dash_slam defeat dodge fall "
         "fall_glide heavy_strike hit_reaction hit_stagger idle jump landing parry roar "
         "run sprint victory walk").split()
MORPHS = "Smile Frown Surprise Angry Smirk Determined".split()
BONES = ("Root Hips Spine Spine1 Spine2 Neck Head Ear_L_Base Ear_L_Mid Ear_L_Tip "
         "Ear_R_Base Ear_R_Mid Ear_R_Tip Goggle Scarf_Base Scarf_Mid Scarf_Tip "
         "Shoulder_L UpperArm_L LowerArm_L Hand_L Fingers_L Shoulder_R UpperArm_R "
         "LowerArm_R Hand_R Fingers_R UpperLeg_L LowerLeg_L Foot_L Toe_L UpperLeg_R "
         "LowerLeg_R Foot_R Toe_R Tail").split()
COMP = {5121:"B", 5123:"H", 5125:"I", 5126:"f"}
WIDTH = {"SCALAR":1,"VEC2":2,"VEC3":3,"VEC4":4,"MAT4":16}

def mul(a,b):
    return tuple(sum(a[k*4+r]*b[c*4+k] for k in range(4)) for c in range(4) for r in range(4))

def point(m,p):
    return tuple(sum(m[k*4+r]*v for k,v in enumerate((*p,1))) for r in range(3))

def norm(x):
    return math.sqrt(sum(v*v for v in x))

def slerp(a,b,t):
    dot=sum(x*y for x,y in zip(a,b))
    if dot<0: b=tuple(-x for x in b); dot=-dot
    if dot>0.9995:
        q=tuple(x+t*(y-x) for x,y in zip(a,b))
        return tuple(v/norm(q) for v in q)
    theta=math.acos(max(-1,min(1,dot)))
    return tuple((x*math.sin((1-t)*theta)+y*math.sin(t*theta))/math.sin(theta) for x,y in zip(a,b))

def matrix(node,overrides):
    if "matrix" in node:
        assert not overrides
        return node["matrix"]
    tx,ty,tz=overrides.get("translation",node.get("translation",(0,0,0)))
    q=overrides.get("rotation",node.get("rotation",(0,0,0,1)))
    x,y,z,w=(v/norm(q) for v in q)
    sx,sy,sz=overrides.get("scale",node.get("scale",(1,1,1)))
    return ((1-2*y*y-2*z*z)*sx,(2*x*y+2*w*z)*sx,(2*x*z-2*w*y)*sx,0,
            (2*x*y-2*w*z)*sy,(1-2*x*x-2*z*z)*sy,(2*y*z+2*w*x)*sy,0,
            (2*x*z+2*w*y)*sz,(2*y*z-2*w*x)*sz,(1-2*x*x-2*y*y)*sz,0,
            tx,ty,tz,1)

class Glb:
    def __init__(self,path):
        raw=path.read_bytes()
        magic,ver,size,jlen,jtype=struct.unpack_from("<4sIIII",raw)
        assert (magic,ver,size,jtype)==(b"glTF",2,len(raw),0x4e4f534a)
        self.doc=json.loads(raw[20:20+jlen])
        blen,btype=struct.unpack_from("<II",raw,20+jlen)
        assert btype==0x004e4942 and 28+jlen+blen==len(raw)
        self.bin=raw[28+jlen:]
        self.cache={}
        self.nodes=self.doc["nodes"]
        self.parents={c:i for i,n in enumerate(self.nodes) for c in n.get("children",[])}
    def rows(self,view,offset,count,fmt):
        bv=self.doc["bufferViews"][view]
        stride=bv.get("byteStride",struct.calcsize(fmt)); start=bv.get("byteOffset",0)+offset
        assert stride>=struct.calcsize(fmt) and offset+(count-1)*stride+struct.calcsize(fmt)<=bv["byteLength"]
        return [struct.unpack_from(fmt,self.bin,start+i*stride) for i in range(count)]
    def read(self,i):
        if i in self.cache: return self.cache[i]
        a=self.doc["accessors"][i]; n=WIDTH[a["type"]]; fmt="<"+str(n)+COMP[a["componentType"]]
        data=self.rows(a["bufferView"],a.get("byteOffset",0),a["count"],fmt) if "bufferView" in a else [(0,)*n]*a["count"]
        if "sparse" in a:
            sp=a["sparse"]; ind=sp["indices"]; val=sp["values"]
            ids=self.rows(ind["bufferView"],ind.get("byteOffset",0),sp["count"],"<"+COMP[ind["componentType"]])
            values=self.rows(val["bufferView"],val.get("byteOffset",0),sp["count"],fmt)
            assert [r[0] for r in ids]==sorted({r[0] for r in ids})
            for (idx,),v in zip(ids,values): data[idx]=v
        assert all(math.isfinite(x) for row in data for x in row)
        self.cache[i]=data
        return data
    def joints_at(self,anim,t):
        overrides={}
        if anim is not None:
            for ch in anim["channels"]:
                src=anim["samplers"][ch["sampler"]]; attr=ch["target"]["path"]; ni=ch["target"]["node"]
                ts=[r[0] for r in self.read(src["input"])]
                vs=self.read(src["output"])
                assert len(ts)==len(vs) and all(a<b for a,b in zip(ts,ts[1:]))
                k=max(0,min(len(ts)-1,bisect.bisect_right(ts,t)-1))
                method=src.get("interpolation","LINEAR")
                assert method in ("STEP","LINEAR")
                v=vs[k]
                if method=="LINEAR" and k<len(ts)-1 and t>ts[k]:
                    u=(t-ts[k])/(ts[k+1]-ts[k])
                    v=slerp(v,vs[k+1],u) if attr=="rotation" else tuple(a+u*(b-a) for a,b in zip(v,vs[k+1]))
                overrides.setdefault(ni,{})[attr]=v
        globals={}
        def world(i):
            if i not in globals:
                m=matrix(self.nodes[i],overrides.get(i,{}))
                globals[i]=mul(world(self.parents[i]),m) if i in self.parents else m
            return globals[i]
        skin=self.doc["skins"][0]
        return [mul(world(i),ibm) for i,ibm in zip(skin["joints"],self.read(skin["inverseBindMatrices"]))]

def skin_point(mats,joints,weights,p):
    pts=[(point(mats[j],p),w) for j,w in zip(joints,weights) if w>0]
    return tuple(sum(v[k]*w for v,w in pts) for k in range(3))

class BobDualSkinContract(unittest.TestCase):
    def test_six_actual_glbs_shared_skin_animation_and_morphs(self):
        for skin in ("classic","adventure"):
            last_count=10**9
            for lod in ("","_lod1","_lod2"):
                path=ROOT/f"bobs_bunny_{skin}{lod}.glb"
                with self.subTest(asset=path.name):
                    g=Glb(path); d=g.doc
                    self.assertEqual(len(d["skins"]),1)
                    self.assertEqual([g.nodes[i]["name"] for i in d["skins"][0]["joints"]],BONES)
                    self.assertEqual([a["name"] for a in d["animations"]],CLIPS)
                    self.assertEqual(d["meshes"][0]["extras"]["targetNames"],MORPHS)
                    prim=d["meshes"][0]["primitives"][0]
                    attrs=prim["attributes"]
                    pos=g.read(attrs["POSITION"]); js=g.read(attrs["JOINTS_0"]); ws=g.read(attrs["WEIGHTS_0"])
                    self.assertEqual(len(pos),len(js)); self.assertEqual(len(pos),len(ws))
                    self.assertLess(len(pos),last_count); last_count=len(pos)
                    strongest={}
                    for idx,(j,w) in enumerate(zip(js,ws)):
                        self.assertTrue(all(0<=v<=1 for v in w))
                        self.assertAlmostEqual(sum(w),1,places=4)
                        active=[(a,b) for a,b in zip(j,w) if b>1e-6]
                        self.assertEqual(len(set(a for a,b in active)),len(active))
                        for a,b in active:
                            self.assertLess(a,len(BONES))
                            if b>strongest.get(a,(-1,-1))[0]: strongest[a]=(b,idx)
                    sample=sorted({*range(0,len(pos),max(1,len(pos)//96)),*(i for _,i in strongest.values())})
                    rest=g.joints_at(None,0)
                    for name,tgt in zip(MORPHS,prim["targets"]):
                        delta=g.read(tgt["POSITION"])
                        self.assertEqual(len(delta),len(pos))
                        idx=max(range(len(delta)),key=lambda i:norm(delta[i]))
                        moved=skin_point(rest,js[idx],ws[idx],tuple(p+v for p,v in zip(pos[idx],delta[idx])))
                        base=skin_point(rest,js[idx],ws[idx],pos[idx])
                        self.assertGreater(norm([a-b for a,b in zip(moved,base)]),1e-7,name)
                    self.assertEqual(len(prim["targets"]),6)
                    ranges=[]
                    for anim in d["animations"]:
                        end=max(g.read(s["input"])[-1][0] for s in anim["samplers"])
                        self.assertGreater(end,0)
                        sets=[]
                        for t in (0,end/4,end/2,3*end/4,end):
                            mats=g.joints_at(anim,t)
                            output=[skin_point(mats,js[i],ws[i],pos[i]) for i in sample]
                            self.assertTrue(all(math.isfinite(x) for p in output for x in p))
                            sets.append(output)
                        displacement=max(norm([a-b for a,b in zip(p,q)]) for frame in sets[1:] for p,q in zip(frame,sets[0]))
                        self.assertGreater(displacement,1e-6,anim["name"])
                        ranges.append(displacement)
                    print(f"{path.name}: {len(pos)} weighted vertices, {len(sample)} sampled vertices; "
                          f"22 clips x 5 samples, max motion range {min(ranges):.5f}..{max(ranges):.5f}; 6 morphs nonzero")

if __name__=="__main__": unittest.main()

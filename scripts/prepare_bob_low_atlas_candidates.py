#!/usr/bin/env python3
"""Build experimental lower-resolution Bob LOD2 atlas copies, never modify source GLBs.

Verify each non-image buffer view byte for byte, while retaining exact node/mesh/
skin/animation/morph/material data. Whole-atlas SSIM is not facial/readability
or runtime acceptance. Candidate outputs deliberately live outside assets/.
"""
import argparse
import copy
import hashlib
import json
import pathlib
import re
import struct
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
SOURCE = ROOT/"assets/models/characters"

def sha(b): return hashlib.sha256(b).hexdigest()

def split(raw):
    magic,ver,size,jlen,jtype=struct.unpack_from("<4sIIII",raw)
    assert (magic,ver,size,jtype)==(b"glTF",2,len(raw),0x4e4f534a)
    blen,btype=struct.unpack_from("<II",raw,20+jlen)
    assert btype==0x004e4942 and 28+jlen+blen==len(raw)
    return json.loads(raw[20:20+jlen]),raw[28+jlen:]

def encode(doc,bin_data):
    j=json.dumps(doc,separators=(",",":"),ensure_ascii=True).encode("utf-8")
    j+=b" "*((-len(j))%4)
    assert len(bin_data)%4==0
    return struct.pack("<4sIIII",b"glTF",2,28+len(j)+len(bin_data),len(j),0x4e4f534a)+j+struct.pack("<II",len(bin_data),0x004e4942)+bin_data

def segment(blob,view):
    start=view.get("byteOffset",0)
    return blob[start:start+view["byteLength"]]

def replace_atlas(raw,jpeg):
    doc,old=split(raw)
    assert len(doc.get("buffers",[]))==1 and len(doc.get("images",[]))==1
    image=doc["images"][0]
    assert image.get("mimeType")=="image/jpeg" and "bufferView" in image
    iv=image["bufferView"]; view=doc["bufferViews"][iv]
    start=view.get("byteOffset",0);end=start+view["byteLength"]
    assert start%4==0 and 0<=start<end<=len(old)
    padded_end=(end+3)&~3
    assert padded_end<=len(old)
    encoded=jpeg+b"\0"*((-len(jpeg))%4)
    shift=len(encoded)-(padded_end-start)
    changed=copy.deepcopy(doc)
    for i,v in enumerate(changed["bufferViews"]):
        lo=v.get("byteOffset",0);hi=lo+v["byteLength"]
        assert v.get("buffer",0)==0 and 0<=lo<=hi<=len(old)
        if i==iv: v["byteLength"]=len(jpeg)
        else:
            assert hi<=start or lo>=padded_end,"shared/overlapping image view: refuse"
            if lo>=padded_end: v["byteOffset"]=lo+shift
    new=old[:start]+encoded+old[padded_end:]
    changed["buffers"][0]["byteLength"]=len(new)
    candidate=encode(changed,new)
    result,body=split(candidate)
    assert result==changed and body==new
    for i,(a,b) in enumerate(zip(doc["bufferViews"],result["bufferViews"])):
        if i!=iv:
            assert segment(old,a)==segment(body,b),f"non-image buffer view {i} changed"
        else:
            assert segment(body,b)==jpeg
    # Restore only allowed metadata, then confirm semantic equality.
    result["bufferViews"]=doc["bufferViews"]
    result["buffers"]=doc["buffers"]
    assert result==doc
    return candidate,len(doc["bufferViews"])-1,view["byteLength"]

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--out",required=True,type=pathlib.Path)
    p.add_argument("--ffmpeg",required=True)
    a=p.parse_args();out=a.out.resolve()
    assert not out.is_relative_to(ROOT/"assets"),"Never write to packaged assets"
    out.mkdir(parents=True,exist_ok=False)
    rows=[]
    for skin in ("classic","adventure"):
        src=SOURCE/f"bobs_bunny_{skin}_lod2.glb";raw=src.read_bytes()
        doc,body=split(raw);view=doc["bufferViews"][doc["images"][0]["bufferView"]]
        original=segment(body,view);assert original[:2]==b"\xff\xd8"
        with tempfile.TemporaryDirectory() as t:
            base=pathlib.Path(t)/"atlas-original.jpg";base.write_bytes(original)
            for width in (1536,1024):
                jpg=pathlib.Path(t)/f"atlas-{width}.jpg"
                subprocess.run([a.ffmpeg,"-v","error","-i",str(base),"-vf",f"scale={width}:{width}:flags=lanczos","-frames:v","1","-q:v","2",str(jpg)],check=True)
                contents=jpg.read_bytes()
                candidate,preserved,old_texture=replace_atlas(raw,contents)
                target=out/f"bobs_bunny_{skin}_lod2_atlas{width}_EXPERIMENT.glb"
                target.write_bytes(candidate)
                check=subprocess.run([a.ffmpeg,"-hide_banner","-i",str(base),"-i",str(jpg),"-lavfi","[1:v]scale=2048:2048:flags=lanczos[up];[0:v][up]ssim","-f","null","-"],capture_output=True,text=True,check=True)
                found=re.search(r"All:([0-9.]+)",check.stderr)
                if not found: raise ValueError("SSIM measurement missing")
                row={"asset":target.name,"source_sha256":sha(raw),"candidate_sha256":sha(candidate),
                     "source_bytes":len(raw),"candidate_bytes":len(candidate),
                     "source_jpeg_bytes":old_texture,"candidate_jpeg_bytes":len(contents),
                     "atlas_resolution":[width,width],"non_image_buffer_views_byte_identical":preserved,
                     "whole_atlas_ssim":float(found.group(1)),
                     "theoretical_rgba8_bytes_no_mipmaps":width*width*4,
                     "candidate_not_packaged":True}
                rows.append(row);print(json.dumps(row),flush=True)
        assert src.read_bytes()==raw,"original modified"
    (out/"candidate-receipt.json").write_text(json.dumps(rows,indent=2),encoding="utf-8")
    print("EXPERIMENTS_ONLY: visual and device acceptance required")

if __name__=="__main__":
    main()

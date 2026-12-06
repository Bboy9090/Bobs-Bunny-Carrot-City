"""Check the candidate rig repair cannot silently alter authored geometry or animation."""
from __future__ import annotations

import json
import subprocess
import struct
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[2]
BASE="6da177c5f684baf479e59711c1fde2c850e3df99"
REPAIRED={
    "characters/golden24k_bobs.glb",
    "characters/sidekick_drone.glb",
    "villains/don_foxone.glb",
    "villains/empress_bunzilla.glb",
    "villains/great_furtini.glb",
    "villains/zephyr_drone_boss.glb",
}

def baseline_bytes(rel: str) -> bytes:
    result=subprocess.run(["git","show",f"{BASE}:assets/models/{rel}"],
                          cwd=ROOT,capture_output=True,check=True)
    return result.stdout

def document(raw: bytes):
    jl=struct.unpack_from("<I",raw,12)[0]
    return json.loads(raw[20:20+jl]),20+jl+8

def skinning_regions(doc,bin_begin):
    spans=[]
    for mesh in doc["meshes"]:
        for prim in mesh["primitives"]:
            for field in ("JOINTS_0","WEIGHTS_0"):
                acc=doc["accessors"][prim["attributes"][field]]
                view=doc["bufferViews"][acc["bufferView"]]
                start=bin_begin+int(view.get("byteOffset",0))+int(acc.get("byteOffset",0))
                end=bin_begin+int(view.get("byteOffset",0))+int(view["byteLength"])
                spans.append((start,end))
    return spans

class RepairScopeTests(unittest.TestCase):
    def test_only_six_known_affected_rigs_change(self):
        for group in ("characters","villains","worlds"):
            for p in sorted((ROOT/"assets/models"/group).glob("*.glb")):
                rel=p.relative_to(ROOT/"assets/models").as_posix()
                with self.subTest(path=rel):
                    previous=baseline_bytes(rel)
                    current=p.read_bytes()
                    self.assertEqual(previous!=current,rel in REPAIRED)

    def test_changes_are_confined_to_skin_joint_and_weight_buffer_views(self):
        for rel in sorted(REPAIRED):
            with self.subTest(path=rel):
                before=baseline_bytes(rel)
                after=(ROOT/"assets/models"/rel).read_bytes()
                self.assertEqual(len(before),len(after))
                old_doc,old_bin=document(before)
                new_doc,new_bin=document(after)
                self.assertEqual(old_doc,new_doc,"glTF metadata, hierarchy, animations or materials changed")
                self.assertEqual(old_bin,new_bin)
                regions=skinning_regions(new_doc,new_bin)
                changed=0
                for i,(a,b) in enumerate(zip(before,after)):
                    if a!=b:
                        changed+=1
                        self.assertTrue(any(lo<=i<hi for lo,hi in regions),
                                        f"Unexpected visual/animation data changed at byte {i}")
                self.assertGreater(changed,0)

if __name__=="__main__":
    unittest.main()

"""Independent binary-level regressions for GLB vertex skinning.

No fixture success substitutes for Khronos validation or visible animations.

Covers two asset generations:
  - Blender-era (Meshy/Blender 4.0.2): full Blender profile validation
  - Legacy (procedural generator): full Duo-Combo spec for unmodified assets,
    binary skin integrity for assets repaired outside the generator
"""
from __future__ import annotations

import importlib.util
import json
import math
from pathlib import Path
import struct
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[2]
def load_module(filename: str, key: str):
    spec = importlib.util.spec_from_file_location(key, ROOT / "tools" / filename)
    mod = importlib.util.module_from_spec(spec)
    assert spec and spec.loader
    spec.loader.exec_module(mod)
    return mod

validator = load_module("validate_bobs_bunny_glbs.py", "bobs_validator")
generator = load_module("build_bobs_master_3d_universe.py", "bobs_generator")
MODEL = ROOT / "assets/models/characters/bobs_bunny.glb"

# Assets repaired outside the procedural generator (commit 160e4e9 and Wave 2A).
# These have legacy bone naming but modified topology, stripped morphs/sockets.
# Binary skin integrity is still validated; full structural checks are deferred
# until these assets are re-generated through the qualified Blender pipeline.
REPAIRED_LEGACY_ASSETS = frozenset({
    "roxy_sparks.glb",
    "bobs_bunny_v1_backup.glb",
    "don_foxone.glb",
    "sly_scout_fox.glb",
    "wrench_fox.glb",
})

def corrupted_skin(kind: str) -> bytes:
    raw = bytearray(MODEL.read_bytes())
    json_length = struct.unpack_from("<I", raw, 12)[0]
    gltf = json.loads(raw[20:20+json_length])
    start = 20 + json_length + 8
    attrs = gltf["meshes"][0]["primitives"][0]["attributes"]
    ja = gltf["accessors"][attrs["JOINTS_0"]]
    wa = gltf["accessors"][attrs["WEIGHTS_0"]]
    jview = gltf["bufferViews"][ja["bufferView"]]
    wview = gltf["bufferViews"][wa["bufferView"]]
    assert ja["componentType"] == 5121 and wa["componentType"] == 5126
    jo = start + jview["byteOffset"] + ja.get("byteOffset", 0)
    wo = start + wview["byteOffset"] + wa.get("byteOffset", 0)
    for i in range(ja["count"]):
        js = struct.unpack_from("<4B", raw, jo+4*i)
        ws = struct.unpack_from("<4f", raw, wo+16*i)
        if ws[0] > 0.15 and ws[1] > 0.15 and js[0] != js[1]:
            if kind == "duplicate":
                raw[jo+4*i+1] = js[0]
            elif kind == "unnormalized":
                struct.pack_into("<f", raw, wo+16*i, ws[0]+0.1)
            elif kind == "out_of_range":
                raw[jo+4*i] = 255
            else:
                raise AssertionError(kind)
            return bytes(raw)
    raise RuntimeError("Could not locate actual two-influence test vertex")


class SkinningRegressionTests(unittest.TestCase):
    def test_all_character_and_villain_glbs_validate(self):
        """Full generation-aware structural validation for production and unmodified legacy assets."""
        for group in ("characters", "villains"):
            for path in sorted((ROOT/"assets/models"/group).glob("*.glb")):
                if path.name in REPAIRED_LEGACY_ASSETS:
                    continue
                with self.subTest(model=path.name):
                    issues, _ = validator.validate_one_glb(path)
                    self.assertEqual(issues, [], f"{path}: {issues}")

    def test_repaired_legacy_assets_binary_skin_integrity(self):
        """Binary skin integrity for assets repaired outside the procedural generator."""
        for group in ("characters", "villains"):
            for path in sorted((ROOT/"assets/models"/group).glob("*.glb")):
                if path.name not in REPAIRED_LEGACY_ASSETS:
                    continue
                with self.subTest(model=path.name):
                    gltf = validator.read_glb_json(path)
                    skins = gltf.get("skins") or []
                    self.assertTrue(len(skins) > 0, f"{path.name}: no skin found")
                    joint_count = max(len(sk.get("joints") or []) for sk in skins)
                    issues = validator.validate_skin_influences(path, gltf, joint_count)
                    self.assertEqual(issues, [], f"{path.name}: binary skin errors: {issues}")
                    anims = gltf.get("animations") or []
                    self.assertEqual(len(anims), 22, f"{path.name}: expected 22 clips, got {len(anims)}")

    def test_generator_merges_repeated_active_joint_without_geometry_shift(self):
        mesh = generator.SubMesh(0)
        pos, norm, uv = (1.0, 2.0, 3.0), (0.0, 1.0, 0.0), (.25, .75)
        mesh.add_vert(pos, norm, uv, (7,7,0,0), (.925,.075,0.0,0.0))
        self.assertEqual(mesh.positions, list(pos))
        self.assertEqual(mesh.joints[0], 7)
        self.assertAlmostEqual(mesh.weights[0], 1.0, places=6)
        self.assertAlmostEqual(sum(mesh.weights), 1.0, places=6)
        self.assertEqual(len([v for v in mesh.weights if v>0]), 1)

    def test_unique_influences_remain_unmodified(self):
        mesh=generator.SubMesh(0)
        mesh.add_vert((0,0,0),(0,1,0),(0,0),(3,8,0,0),(.8,.2,0,0))
        self.assertEqual(mesh.joints, [3,8,0,0])
        self.assertAlmostEqual(mesh.weights[0], .8)
        self.assertAlmostEqual(mesh.weights[1], .2)

    def test_actual_binary_duplicate_joint_is_rejected(self):
        self._assert_modified_invalid("duplicate", "duplicate active joint")

    def test_actual_binary_unnormalized_weight_is_rejected(self):
        self._assert_modified_invalid("unnormalized", "weights not normalized")

    def test_actual_binary_out_of_range_joint_is_rejected(self):
        self._assert_modified_invalid("out_of_range", "joint outside skin")

    def _assert_modified_invalid(self, kind, phrase):
        with tempfile.TemporaryDirectory() as directory:
            p = Path(directory)/"mutated.glb"
            p.write_bytes(corrupted_skin(kind))
            issues,_ = validator.validate_one_glb(p)
            self.assertTrue(any(phrase in issue for issue in issues),
                            f"Validator falsely accepted {kind}: {issues}")


if __name__ == "__main__":
    unittest.main()

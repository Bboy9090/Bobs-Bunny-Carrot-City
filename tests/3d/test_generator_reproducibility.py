"""Deterministic rebuild check: exact GLB bytes for procedurally-generated assets.

Assets replaced by Blender/Meshy-era production or external repair are validated
structurally (valid GLB, skin, 22 clips) instead of byte-identical hash comparison,
since they are no longer produced by the procedural generator.
"""
from __future__ import annotations

import hashlib
import importlib.util
import json
import struct
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]

def _load(filename, key):
    spec = importlib.util.spec_from_file_location(key, ROOT / "tools" / filename)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod

master = _load("build_bobs_master_3d_universe.py", "bobs_master")
validator = _load("validate_bobs_bunny_glbs.py", "bobs_validator")

# Assets that were replaced by Blender/Meshy-era production or external repair.
# The procedural generator still has specs for these, but the stored files no
# longer match generator output. Structural validation replaces hash comparison.
EXTERNALLY_SOURCED_CHARACTERS = frozenset({
    "characters/bobs_bunny.glb",
    "characters/roxy_sparks.glb",
    "villains/don_foxone.glb",
    "villains/sly_scout_fox.glb",
    "villains/wrench_fox.glb",
})
EXTERNALLY_SOURCED_WORLDS = frozenset({
    "worlds/world_01_new_carrot_city.glb",
})


class ReproducibleMaster3DTests(unittest.TestCase):
    def test_procedural_character_assets_rebuild_identically(self):
        for rel, cfg in master.CHARACTER_AND_VILLAIN_SPECS:
            if rel in EXTERNALLY_SOURCED_CHARACTERS:
                continue
            with self.subTest(model=rel):
                generated, _ = master.build_character_glb(cfg)
                stored = (ROOT / "assets/models" / rel).read_bytes()
                self.assertEqual(hashlib.sha256(generated).digest(),
                                 hashlib.sha256(stored).digest(),
                                 "Candidate master 3D bytes drifted")

    def test_externally_sourced_character_assets_structurally_valid(self):
        for rel, _ in master.CHARACTER_AND_VILLAIN_SPECS:
            if rel not in EXTERNALLY_SOURCED_CHARACTERS:
                continue
            path = ROOT / "assets/models" / rel
            with self.subTest(model=rel):
                self.assertTrue(path.exists(), f"{rel} missing from assets")
                raw = path.read_bytes()
                self.assertGreater(len(raw), 20, f"{rel} too small")
                magic = struct.unpack_from("<4sI", raw)
                self.assertEqual(magic, (b"glTF", 2), f"{rel} not a valid GLB")
                gltf = validator.read_glb_json(path)
                skins = gltf.get("skins") or []
                self.assertGreater(len(skins), 0, f"{rel}: no skin")
                joint_count = max(len(sk.get("joints") or []) for sk in skins)
                skin_issues = validator.validate_skin_influences(path, gltf, joint_count)
                self.assertEqual(skin_issues, [], f"{rel}: binary skin errors: {skin_issues}")
                anims = gltf.get("animations") or []
                self.assertEqual(len(anims), 22, f"{rel}: expected 22 clips, got {len(anims)}")

    def test_procedural_world_assets_rebuild_identically(self):
        for rel, cfg in master.WORLD_SPECS:
            if rel in EXTERNALLY_SOURCED_WORLDS:
                continue
            with self.subTest(world=rel):
                generated, _ = master.build_world_glb(cfg)
                stored = (ROOT / "assets/models" / rel).read_bytes()
                self.assertEqual(hashlib.sha256(generated).digest(),
                                 hashlib.sha256(stored).digest())

    def test_externally_sourced_world_assets_structurally_valid(self):
        for rel, _ in master.WORLD_SPECS:
            if rel not in EXTERNALLY_SOURCED_WORLDS:
                continue
            path = ROOT / "assets/models" / rel
            with self.subTest(world=rel):
                self.assertTrue(path.exists(), f"{rel} missing from assets")
                raw = path.read_bytes()
                self.assertGreater(len(raw), 20, f"{rel} too small")
                magic = struct.unpack_from("<4sI", raw)
                self.assertEqual(magic, (b"glTF", 2), f"{rel} not a valid GLB")
                issues, _ = validator.validate_one_glb(path, worlds_mode=True)
                self.assertEqual(issues, [], f"{rel}: {issues}")


if __name__ == "__main__":
    unittest.main()

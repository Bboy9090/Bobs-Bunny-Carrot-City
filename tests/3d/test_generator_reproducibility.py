"""Deterministic rebuild check: exact GLB bytes, without writing to assets."""
from __future__ import annotations

import hashlib
import importlib.util
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[2]
spec=importlib.util.spec_from_file_location("bobs_master", ROOT/"tools/build_bobs_master_3d_universe.py")
master=importlib.util.module_from_spec(spec)
spec.loader.exec_module(master)

class ReproducibleMaster3DTests(unittest.TestCase):
    def test_all_twelve_rigged_assets_rebuild_identically(self):
        for rel, cfg in master.CHARACTER_AND_VILLAIN_SPECS:
            with self.subTest(model=rel):
                generated, _ = master.build_character_glb(cfg)
                stored = (ROOT/"assets/models"/rel).read_bytes()
                self.assertEqual(hashlib.sha256(generated).digest(),
                                 hashlib.sha256(stored).digest(),
                                 "Candidate master 3D bytes drifted")

    def test_all_ten_worlds_rebuild_identically(self):
        for rel,cfg in master.WORLD_SPECS:
            with self.subTest(world=rel):
                generated,_ = master.build_world_glb(cfg)
                stored = (ROOT/"assets/models"/rel).read_bytes()
                self.assertEqual(hashlib.sha256(generated).digest(),
                                 hashlib.sha256(stored).digest())

if __name__=="__main__":
    unittest.main()

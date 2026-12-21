"""Validate static world GLB coordinates against the legacy basis correction.

Checks real asset accessor ranges, not gameplay or visual acceptance.
"""
import json
import struct
import unittest
from pathlib import Path


ASSETS = Path(__file__).resolve().parents[2] / "assets/models"


def load_doc(path):
    data = (ASSETS / path).read_bytes()
    magic, version, total, json_size, chunk_type = struct.unpack_from("<4sIIII", data)
    assert (magic, version, total, chunk_type) == (b"glTF", 2, len(data), 0x4E4F534A)
    return json.loads(data[20:20 + json_size])


def primitive_bounds(doc):
    # The three legacy GLBs use a single identity-transform world node.
    nodes = doc["nodes"]
    assert len(nodes) == 1 and nodes[0]["mesh"] == 0
    assert not any(key in nodes[0] for key in ("translation", "rotation", "scale", "matrix"))
    for primitive in doc["meshes"][0]["primitives"]:
        position = doc["accessors"][primitive["attributes"]["POSITION"]]
        lo, hi = position["min"], position["max"]
        yield doc["materials"][primitive["material"]]["name"], lo, hi


def corrected(box):
    # +90 degree rotation about X: (x,y,z) -> (x,-z,y).
    name, lo, hi = box
    return name, (lo[0], -hi[2], lo[1]), (hi[0], -lo[2], hi[1])


class LegacyStaticWorldBasisTest(unittest.TestCase):
    def test_ground_planes_and_cloud_height(self):
        for path, expected_width, expected_depth in (
            ("worlds/world_01_new_carrot_city.glb", 56, 56),
            ("worlds/cosmic_court_arena.glb", 38, 24),
        ):
            with self.subTest(path=path):
                source = list(primitive_bounds(load_doc(path)))
                # The broad, thin deck cannot pass a vertical-ground mistake.
                ground = [box for box in source
                          if abs(box[2][0]-box[1][0]-expected_width) < .05
                          and abs(box[2][1]-box[1][1]-expected_depth) < .05
                          and box[2][2]-box[1][2] < .6]
                self.assertTrue(ground, "legacy basis no longer matches source; do not rotate blindly")
                for box in ground:
                    _, low, high = corrected(box)
                    self.assertAlmostEqual(high[0]-low[0], expected_width, places=2)
                    self.assertAlmostEqual(high[2]-low[2], expected_depth, places=2)
                    self.assertLess(high[1]-low[1], .6)
                    self.assertLess(abs(high[1]), .6)
        clouds = list(primitive_bounds(load_doc("sky/cloud_ring.glb")))
        self.assertTrue(clouds)
        for box in clouds:
            _, low, high = corrected(box)
            self.assertGreater(low[1], 20)
            self.assertLess(high[1], 50)

    def test_unbaked_dome_is_not_a_textured_gradient(self):
        doc = load_doc("sky/sky_dome.glb")
        self.assertFalse(doc.get("images"))
        self.assertTrue(any(m.get("emissiveFactor") == [1, 1, 1]
                            and not m.get("emissiveTexture") for m in doc["materials"]))


if __name__ == "__main__":
    unittest.main()

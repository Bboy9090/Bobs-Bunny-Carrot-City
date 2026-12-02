"""Negative and positive receipt contract tests; fixtures are NOT GUI execution."""
import importlib.util
from pathlib import Path
import unittest

p = Path(__file__).with_name("qualify_windows_native_window.py")
spec = importlib.util.spec_from_file_location("native_window_contract", p)
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class NativeWindowContractTests(unittest.TestCase):
    def test_plausible_observed_window_is_labeled_narrowly(self):
        r = module.validate_native_window_receipt(
            {"opened": True, "title": "Bob's Bunny: Carrot City", "hwnd": 7123},
            "Bob's Bunny: Carrot City",
        )
        self.assertEqual(r["status"], "NATIVE_WINDOW_VISIBLE")
        self.assertFalse(r["gameplay_verified"])
        self.assertFalse(r["visual_correctness_verified"])

    def test_no_window_fails(self):
        with self.assertRaisesRegex(ValueError, "visible native window"):
            module.validate_native_window_receipt({"opened": False, "title": "", "hwnd": 0}, "Bob's Bunny")

    def test_old_fabricated_headless_pass_fails(self):
        with self.assertRaises(ValueError):
            module.validate_native_window_receipt({"opened": True, "title": "CI-headless-skipped", "hwnd": -1}, "Bob's Bunny")

    def test_wrong_game_window_fails(self):
        with self.assertRaisesRegex(ValueError, "title"):
            module.validate_native_window_receipt({"opened": True, "title": "Unrelated software", "hwnd": 456}, "Bob's Bunny")

    def test_bool_hwnd_does_not_count_as_valid_handle(self):
        with self.assertRaisesRegex(ValueError, "HWND"):
            module.validate_native_window_receipt({"opened": True, "title": "Bob's Bunny", "hwnd": True}, "Bob's Bunny")

    def test_unstructured_response_fails(self):
        with self.assertRaises(ValueError):
            module.validate_native_window_receipt(None, "Bob's Bunny")


if __name__ == "__main__":
    unittest.main()

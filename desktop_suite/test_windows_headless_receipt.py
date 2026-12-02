"""Headless CI must not turn an unobserved GUI into a claimed success."""
import copy
import importlib.util
import json
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("windows_receipt", HERE / "verify_windows_ci_receipt.py")
receipts = importlib.util.module_from_spec(spec)
spec.loader.exec_module(receipts)
builder_spec = importlib.util.spec_from_file_location("windows_builder", HERE / "build_windows_exe.py")
builder = importlib.util.module_from_spec(builder_spec)
builder_spec.loader.exec_module(builder)


def passed_receipt():
    return {
        "ok": True,
        "icon_bundled": True,
        "splash_bundled": True,
        "gui_window_verified": builder.unverified_headless_gui_receipt(),
    }


class WindowsHeadlessReceiptTests(unittest.TestCase):
    def test_true_headless_receipt_passes_and_does_not_claim_native_gui(self):
        receipt = passed_receipt()
        receipts.verify_windows_ci_receipt(receipt)
        self.assertIs(receipt["gui_window_verified"]["opened"], False)
        self.assertEqual(receipt["gui_window_verified"]["hwnd"], 0)
        self.assertEqual(receipt["gui_window_verified"]["status"], "NOT_TESTED_HEADLESS")

    def test_previously_fabricated_gui_receipt_is_rejected(self):
        receipt = passed_receipt()
        receipt["gui_window_verified"] = {"opened": True, "title": "CI-headless-skipped", "hwnd": -1}
        with self.assertRaisesRegex(ValueError, "GUI receipt invalid"):
            receipts.verify_windows_ci_receipt(receipt)

    def test_false_backend_self_test_rejected(self):
        receipt = passed_receipt()
        receipt["ok"] = False
        with self.assertRaisesRegex(ValueError, "self-test"):
            receipts.verify_windows_ci_receipt(receipt)

    def test_missing_bundle_assets_rejected(self):
        receipt = passed_receipt()
        receipt["splash_bundled"] = False
        with self.assertRaisesRegex(ValueError, "UI assets missing"):
            receipts.verify_windows_ci_receipt(receipt)

    def test_truthful_native_gui_receipt_is_not_mislabeled_as_headless(self):
        receipt = passed_receipt()
        receipt["gui_window_verified"] = {"opened": True, "title": "Bob's Bunny", "hwnd": 123}
        with self.assertRaisesRegex(ValueError, "GUI receipt invalid"):
            receipts.verify_windows_ci_receipt(receipt)

    def test_json_roundtrip_preserves_explicit_unverified_state(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / "selftest.json"
            path.write_text(json.dumps(passed_receipt()), encoding="utf-8")
            receipts.verify_windows_ci_receipt(json.loads(path.read_text(encoding="utf-8")))


if __name__ == "__main__":
    unittest.main()

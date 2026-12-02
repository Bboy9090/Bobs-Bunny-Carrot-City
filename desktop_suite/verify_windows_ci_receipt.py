#!/usr/bin/env python3
"""Validate packaged Windows CI self-test without pretending a GUI opened.

Windows desktop GUI qualification requires a visible native HWND observed by
a GUI-capable test run. Headless packaging CI can establish backend health and
bundle presence, but MUST record the native GUI as NOT_TESTED_HEADLESS.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path


def verify_windows_ci_receipt(receipt: dict) -> None:
    if receipt.get("ok") is not True:
        raise ValueError("Packaged app self-test did not pass")
    gui = receipt.get("gui_window_verified")
    if not isinstance(gui, dict):
        raise ValueError("Native GUI qualification receipt missing")
    expected = {
        "opened": False,
        "title": "",
        "hwnd": 0,
        "status": "NOT_TESTED_HEADLESS",
        "method": "none",
    }
    for key, value in expected.items():
        if type(gui.get(key)) is not type(value) or gui.get(key) != value:
            raise ValueError(f"CI headless GUI receipt invalid: {key}")
    if receipt.get("icon_bundled") is not True or receipt.get("splash_bundled") is not True:
        raise ValueError("Packaged UI assets missing")


def main() -> int:
    if len(sys.argv) != 2:
        print("usage: verify_windows_ci_receipt.py RECEIPT.json", file=sys.stderr)
        return 2
    try:
        receipt = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
        verify_windows_ci_receipt(receipt)
    except (OSError, ValueError, TypeError) as exc:
        print(f"WINDOWS_PACKAGE_RECEIPT_FAIL: {exc}", file=sys.stderr)
        return 1
    print("WINDOWS_PACKAGE_BACKEND_SELFTEST_PASS")
    print("WINDOWS_NATIVE_GUI_NOT_TESTED_HEADLESS")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

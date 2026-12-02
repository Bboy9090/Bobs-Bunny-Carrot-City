"""Real Windows native-window gate for an exact packaged executable.

This module never synthesizes a native window. A pass requires a visible Win32
HWND observed after launching the packaged binary with no --self-test flag.
It does not certify gameplay, clicks, screenshots, rendering or stores.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

from build_windows_exe import verify_real_gui_window


def validate_native_window_receipt(result: dict, expected_title: str) -> dict:
    if not isinstance(result, dict):
        raise ValueError("No native Win32 window receipt")
    if result.get("opened") is not True:
        raise ValueError("A visible native window was not observed")
    hwnd = result.get("hwnd")
    if type(hwnd) is not int or hwnd <= 0:
        raise ValueError("No positive native HWND was observed")
    title = result.get("title")
    if not isinstance(title, str) or not title.strip() or expected_title.casefold() not in title.casefold():
        raise ValueError("Observed window title does not match this game")
    return {
        "status": "NATIVE_WINDOW_VISIBLE",
        "method": "Win32 EnumWindows and process PID",
        "opened": True,
        "title": title,
        "hwnd": hwnd,
        "gameplay_verified": False,
        "visual_correctness_verified": False,
        "store_approved": False,
    }


def main() -> int:
    if sys.platform != "win32":
        print("NATIVE_WINDOW_BLOCKED: Windows host required", file=sys.stderr)
        return 2
    if len(sys.argv) != 3:
        print("Usage: qualify_windows_native_window.py APP.exe APP_META.json", file=sys.stderr)
        return 2
    exe, meta_file = map(Path, sys.argv[1:])
    if not exe.is_file() or exe.stat().st_size == 0:
        print("NATIVE_WINDOW_BLOCKED: compiled executable missing", file=sys.stderr)
        return 2
    try:
        meta = json.loads(meta_file.read_text(encoding="utf-8"))
        expected = meta["title"]
        result = verify_real_gui_window(exe, expected)
        receipt = validate_native_window_receipt(result, expected)
    except (ValueError, KeyError, OSError) as exc:
        print(f"NATIVE_WINDOW_NOT_QUALIFIED: {exc}", file=sys.stderr)
        return 1
    print(json.dumps(receipt, sort_keys=True))
    print("WINDOWS_NATIVE_GUI_WINDOW_VISIBLE_PASS")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

"""Real packaged EXE corruption-gate test with an isolated Windows APPDATA.

Writes deliberately malformed bytes into a disposable test profile, launches
the actual compiled game EXE, proves GET/POST fail closed with HTTP 409,
exports an identical evidence copy, and verifies the original is untouched.
No regular user save or production installation is accessed.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import urllib.error

from qualify_windows_packaged_save_restart import (
    APP_SLUG,
    _wait_for_api,
    _stop_owned_processes,
)

CORRUPT_BYTES = b'{"carrots": 173, "boss_rush_records": '


def request(port: int, path: str, data: dict | None = None) -> tuple[int, dict]:
    from urllib.request import Request, urlopen
    raw = None if data is None else json.dumps(data).encode("utf-8")
    req = Request(
        f"http://127.0.0.1:{port}{path}",
        data=raw,
        headers={"Content-Type": "application/json"} if raw is not None else {},
        method="POST" if data is not None else "GET",
    )
    try:
        with urlopen(req, timeout=4) as reply:
            return reply.status, json.load(reply)
    except urllib.error.HTTPError as exc:
        return exc.code, json.load(exc)


def assert_corruption_gate(port: int, save_path: Path) -> None:
    for path, data in (
        ("/api/save", None),
        ("/api/save", {"carrots": 999}),
        ("/api/boss-rush/leaderboard", None),
    ):
        status, payload = request(port, path, data)
        if status != 409 or payload.get("code") != "SAVE_PROFILE_CORRUPT" or payload.get("ok") is not False:
            raise RuntimeError(f"Corrupt save gate failed for {path}, status={status}, payload={payload}")
        if save_path.read_bytes() != CORRUPT_BYTES:
            raise RuntimeError("Corrupt original save changed during blocked request")
    print("PACKAGED_CORRUPT_SAVE_GET_POST_BLOCKED_PASS")

    status, payload = request(port, "/api/save/export-corrupt", {})
    if status != 200 or payload.get("ok") is not True:
        raise RuntimeError(f"Corrupt evidence export failed: {status}, {payload}")
    digest = hashlib.sha256(CORRUPT_BYTES).hexdigest()
    if payload.get("sha256") != digest or payload.get("bytes") != len(CORRUPT_BYTES):
        raise RuntimeError("Corrupt evidence copy hash/size does not match known original")
    if payload.get("original_preserved") is not True or payload.get("repaired") is not False:
        raise RuntimeError("Corrupt-save evidence misleadingly claims repair or loss")
    exported = Path(payload.get("export_path", ""))
    if not exported.is_file() or exported.read_bytes() != CORRUPT_BYTES:
        raise RuntimeError("Actual copied evidence missing or bytewise changed")
    if exported.parent != save_path.parent / "recovery_exports":
        raise RuntimeError("Evidence exported outside the isolated save profile")
    if save_path.read_bytes() != CORRUPT_BYTES:
        raise RuntimeError("Original save modified by evidence export")
    print("PACKAGED_CORRUPT_EVIDENCE_EXPORT_PASS")
    print("PACKAGED_CORRUPT_SOURCE_SHA256=" + digest)


def qualify(executable: Path) -> None:
    if sys.platform != "win32":
        raise RuntimeError("Requires real Windows packaged EXE")
    if not executable.is_file() or executable.stat().st_size < 1024:
        raise RuntimeError("Packaged EXE absent or invalid")
    with tempfile.TemporaryDirectory(prefix="bobs-bunny-corruption-qa-") as scratch:
        appdata = Path(scratch) / "Roaming"
        save_path = appdata / "BobbysNextWaveApps" / APP_SLUG / "save_profile.json"
        save_path.parent.mkdir(parents=True)
        save_path.write_bytes(CORRUPT_BYTES)
        env = dict(os.environ, APPDATA=str(appdata))
        proc = subprocess.Popen([str(executable)], cwd=str(executable.parent), env=env)
        try:
            port = _wait_for_api(proc)
            assert_corruption_gate(port, save_path)
        finally:
            _stop_owned_processes(proc)
        if save_path.read_bytes() != CORRUPT_BYTES:
            raise RuntimeError("Original save changed after process shutdown")
        print("PACKAGED_CORRUPT_PROFILE_PRESERVED_AFTER_EXIT_PASS")
        print("USER_PROFILE_TOUCHED=false")
        print("GUI_CORRUPTION_WARNING_VISUALLY_VERIFIED=false")
        print("PUBLISHED=false")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("executable", type=Path)
    args = parser.parse_args()
    try:
        qualify(args.executable.resolve())
    except (RuntimeError, OSError, ValueError, urllib.error.URLError) as exc:
        print(f"PACKAGED_CORRUPT_SAVE_QA_FAIL: {exc}", file=sys.stderr)
        raise SystemExit(1)

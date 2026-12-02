"""Real packaged EXE -> Flask API -> disk -> process restart qualification.

Runs the actual Windows application twice, without --self-test, in a temporary
APPDATA environment. Never accesses the user's normal game save directory.
This is a live API persistence test, NOT proof of native GUI click handling.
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
import time
import urllib.error
import urllib.request

import psutil


EXPECTED_TITLE = "Bob's Bunny: Carrot City"
APP_SLUG = "bobs-bunny-carrot-city"
TEST_CARROTS = 173
TIMEOUT = 50


def _json_request(port: int, route: str, payload: dict | None = None) -> dict:
    url = f"http://127.0.0.1:{port}{route}"
    data = None if payload is None else json.dumps(payload).encode("utf-8")
    request = urllib.request.Request(
        url,
        data=data,
        headers={"Content-Type": "application/json"} if data is not None else {},
        method="POST" if data is not None else "GET",
    )
    with urllib.request.urlopen(request, timeout=2) as response:
        if response.status != 200:
            raise RuntimeError(f"{route}: unexpected HTTP status {response.status}")
        result = json.load(response)
    if not isinstance(result, dict):
        raise RuntimeError(f"{route}: invalid JSON response")
    return result


def _descendant_pids(pid: int) -> set[int]:
    root = psutil.Process(pid)
    return {pid, *(p.pid for p in root.children(recursive=True))}


def _listening_ports(pid: int) -> set[int]:
    pids = _descendant_pids(pid)
    ports = set()
    for connection in psutil.net_connections(kind="tcp"):
        if connection.pid in pids and connection.status == psutil.CONN_LISTEN:
            if connection.laddr and connection.laddr.ip == "127.0.0.1":
                ports.add(connection.laddr.port)
    return ports


def _wait_for_api(process: subprocess.Popen) -> int:
    deadline = time.monotonic() + TIMEOUT
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"Packaged GUI process terminated early, exit={process.returncode}")
        for port in _listening_ports(process.pid):
            try:
                health = _json_request(port, "/api/health")
            except (urllib.error.URLError, TimeoutError, ValueError):
                continue
            if health.get("ok") is True and health.get("app") == EXPECTED_TITLE:
                return port
        time.sleep(0.4)
    raise RuntimeError("No verified package-owned 127.0.0.1 game API within deadline")


def _stop_owned_processes(process: subprocess.Popen) -> None:
    try:
        root = psutil.Process(process.pid)
        children = root.children(recursive=True)
    except psutil.NoSuchProcess:
        children = []
    for child in reversed(children):
        try:
            child.terminate()
        except psutil.NoSuchProcess:
            pass
    if process.poll() is None:
        process.terminate()
    _, alive = psutil.wait_procs(children, timeout=5)
    for child in alive:
        try:
            child.kill()
        except psutil.NoSuchProcess:
            pass
    try:
        process.wait(timeout=5)
    except subprocess.TimeoutExpired:
        process.kill()
        process.wait(timeout=5)


def _launch_and_run(executable: Path, appdata: Path, saved_value: int) -> None:
    env = dict(os.environ)
    env["APPDATA"] = str(appdata)
    process = subprocess.Popen([str(executable)], env=env, cwd=str(executable.parent))
    try:
        port = _wait_for_api(process)
        observed = _json_request(port, "/api/save")
        value = observed.get("save", {}).get("carrots")
        if type(value) is not int or value != saved_value:
            raise RuntimeError(f"Save read differs from required on-disk value: {value!r} != {saved_value}")
        if saved_value == 0:
            committed = _json_request(port, "/api/save", {"carrots": TEST_CARROTS})
            if committed.get("ok") is not True or committed.get("save", {}).get("carrots") != TEST_CARROTS:
                raise RuntimeError("Packaged API failed save POST commit")
            reread = _json_request(port, "/api/save")
            if reread.get("save", {}).get("carrots") != TEST_CARROTS:
                raise RuntimeError("Packaged API GET did not return the committed save")
            print("PACKAGED_HTTP_SAVE_POST_GET_PASS")
        else:
            print("PACKAGED_HTTP_SAVE_RESTART_GET_PASS")
        if process.poll() is not None:
            raise RuntimeError("GUI process died during packaged save qualification")
    finally:
        _stop_owned_processes(process)


def qualify(executable: Path) -> None:
    if sys.platform != "win32":
        raise RuntimeError("Windows OS required for native packed executable testing")
    if not executable.is_file() or executable.stat().st_size < 1024:
        raise RuntimeError("Exact packaged executable is absent or too small")
    with tempfile.TemporaryDirectory(prefix="bobs-bunny-native-persistence-") as scratch:
        root = Path(scratch)
        appdata = root / "Roaming"
        appdata.mkdir()
        save_path = appdata / "BobbysNextWaveApps" / APP_SLUG / "save_profile.json"
        if save_path.exists():
            raise RuntimeError("Test profile unexpectedly exists before first launch")
        _launch_and_run(executable, appdata, saved_value=0)
        if not save_path.is_file():
            raise RuntimeError("Actual app-data save file missing after packaged POST")
        before = save_path.read_bytes()
        saved = json.loads(before)
        if saved.get("carrots") != TEST_CARROTS:
            raise RuntimeError("Persisted JSON does not contain expected carrots")
        checksum = hashlib.sha256(before).hexdigest()
        _launch_and_run(executable, appdata, saved_value=TEST_CARROTS)
        if save_path.read_bytes() != before:
            raise RuntimeError("Packaged restart unexpectedly modified stored save bytes")
        print("PACKAGED_SAVE_DISK_SHA256=" + checksum)
        print("PACKAGED_SAVE_RESTART_PERSISTENCE_PASS")
        print("NATIVE_GUI_CLICK_INTERACTION_VERIFIED=false")
        print("GAMEPLAY_QUALIFIED=false")
        print("PUBLISHED=false")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("executable", type=Path)
    args = parser.parse_args()
    try:
        qualify(args.executable.resolve())
    except (RuntimeError, OSError, ValueError, psutil.Error, urllib.error.URLError) as exc:
        print(f"PACKAGED_SAVE_RESTART_QUALIFICATION_FAIL: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

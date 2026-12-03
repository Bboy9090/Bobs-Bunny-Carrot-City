"""Real packaged game's browser UI -> Flask purchase -> disk -> relaunch check.

This opens Microsoft Edge against the actual compiled Windows EXE's owned
localhost server. It tests real DOM clicks and backend persistence, but not
native pywebview window clicks, visual correctness, or gameplay controls.
"""
from __future__ import annotations

import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import urllib.error

from qualify_windows_packaged_save_restart import (
    APP_SLUG, EXPECTED_TITLE, _json_request, _wait_for_api, _stop_owned_processes,
)


def _launch(executable: Path, appdata: Path) -> tuple[subprocess.Popen, int]:
    env = dict(os.environ, APPDATA=str(appdata))
    proc = subprocess.Popen([str(executable)], cwd=str(executable.parent), env=env)
    try:
        port = _wait_for_api(proc)
    except Exception:
        _stop_owned_processes(proc)
        raise
    return proc, port


def qualify(executable: Path) -> None:
    if sys.platform != "win32":
        raise RuntimeError("Real packaged Windows EXE required")
    if not executable.is_file() or executable.stat().st_size < 1024:
        raise RuntimeError("Packaged Windows executable missing")
    try:
        from playwright.sync_api import sync_playwright, expect
    except ImportError as exc:
        raise RuntimeError("Actual Playwright browser driver not installed") from exc

    with tempfile.TemporaryDirectory(prefix="bobs-ui-purchase-qa-") as d:
        appdata = Path(d) / "Roaming"
        appdata.mkdir()
        proc, port = _launch(executable, appdata)
        try:
            before = _json_request(port, "/api/save").get("save")
            if not isinstance(before, dict):
                raise RuntimeError("No original packaged save payload")
            initial = before.get("carrots")
            if type(initial) is not int or initial < 0:
                raise RuntimeError("Fresh package returned invalid initial carrot count")
            if "swag_shades" in before.get("owned_swag", []):
                raise RuntimeError("Expected unowned item in clean isolated APPDATA")
            if initial < 80:
                # Deliberate test fixture setup using the ACTUAL packaged API.
                # This does not certify UI-driven earnings; only the later
                # browser purchase click can certify UI-driven spending.
                seeded = _json_request(port, "/api/save", {"carrots": 120})
                if (seeded.get("ok") is not True
                        or seeded.get("save", {}).get("carrots") != 120):
                    raise RuntimeError("Could not fund disposable test profile via real packaged save API")
                initial = 120
                print("PACKAGED_DISPOSABLE_PROFILE_SEEDED_VIA_REAL_API=120")
                if _json_request(port, "/api/save").get("save", {}).get("carrots") != initial:
                    raise RuntimeError("Test profile seed did not persist through real packaged API")
            with sync_playwright() as pw:
                try:
                    browser = pw.chromium.launch(channel="msedge", headless=True)
                except Exception as exc:
                    raise RuntimeError("Official Microsoft Edge unavailable; UI test cannot proceed") from exc
                try:
                    page = browser.new_page(viewport={"width": 1280, "height": 900})
                    errors: list[str] = []
                    page.on("pageerror", lambda e: errors.append(str(e)))
                    page.goto(f"http://127.0.0.1:{port}/", wait_until="domcontentloaded")
                    expect(page.get_by_role("heading", name=EXPECTED_TITLE)).to_be_visible(timeout=15000)
                    expect(page.locator("#save-blocker")).to_have_count(0, timeout=15000)
                    page.get_by_role("button", name="Swag Shop").click()
                    expect(page.locator("#view-swag")).to_have_class("view active")
                    card = page.locator("#swag-grid .card").filter(
                        has=page.locator("h3", has_text="24K Swag Shades"))
                    expect(card).to_be_visible()
                    card.get_by_role("button", name="Unlock (80)").click()
                    expect(card.get_by_role("button", name="Equipped")).to_be_visible(timeout=15000)
                    expect(page.locator("#hdr-carrots")).to_have_text(str(initial - 80))
                    after = _json_request(port, "/api/save").get("save")
                    if (not isinstance(after, dict) or after.get("carrots") != initial - 80
                            or "swag_shades" not in after.get("owned_swag", [])
                            or after.get("equipped", {}).get("headgear") != "swag_shades"):
                        raise RuntimeError("UI purchase did not match real Flask save result")
                    page.reload(wait_until="domcontentloaded")
                    page.get_by_role("button", name="Swag Shop").click()
                    card = page.locator("#swag-grid .card").filter(
                        has=page.locator("h3", has_text="24K Swag Shades"))
                    expect(card.get_by_role("button", name="Equipped")).to_be_visible()
                    if errors:
                        raise RuntimeError(f"Browser page errors: {errors}")
                    print("PACKAGED_BROWSER_UI_CLICK_PURCHASE_PASS")
                    print("PACKAGED_BROWSER_UI_RELOAD_PASS")
                    print(f"PACKAGED_PURCHASE_CARROTS={initial}->{initial-80}")
                finally:
                    browser.close()
        finally:
            _stop_owned_processes(proc)

        proc, port = _launch(executable, appdata)
        try:
            saved = _json_request(port, "/api/save").get("save")
            if (not isinstance(saved, dict) or saved.get("carrots") != initial - 80
                    or "swag_shades" not in saved.get("owned_swag", [])
                    or saved.get("equipped", {}).get("headgear") != "swag_shades"):
                raise RuntimeError("Purchased swag failed to persist after actual packaged EXE restart")
            savefile = appdata / "BobbysNextWaveApps" / APP_SLUG / "save_profile.json"
            disk = json.loads(savefile.read_text(encoding="utf-8"))
            if disk != saved:
                raise RuntimeError("Actual on-disk profile differs from reloaded API")
            print("PACKAGED_UI_PURCHASE_RESTART_DISK_PASS")
            print("NATIVE_WEBVIEW_CLICK_VERIFIED=false")
            print("GAMEPLAY_QUALIFIED=false")
            print("USER_APPDATA_TOUCHED=false")
            print("PUBLISHED=false")
        finally:
            _stop_owned_processes(proc)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print("usage: qualify_windows_packaged_ui_purchase.py APP.exe", file=sys.stderr)
        raise SystemExit(2)
    try:
        qualify(Path(sys.argv[1]).resolve())
    except (RuntimeError, OSError, ValueError, urllib.error.URLError) as exc:
        print(f"PACKAGED_UI_PURCHASE_QA_FAIL: {exc}", file=sys.stderr)
        raise SystemExit(1)

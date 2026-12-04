"""Real packaged Windows browser-origin regression, isolated to temp APPDATA.

Demonstrates an unrelated origin attempting a simple no-cors text/plain POST.
The local game must reject it without changing persistent save data.
"""
from __future__ import annotations

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import sys
import tempfile
import threading
import urllib.error
import urllib.request

from qualify_windows_packaged_save_restart import _json_request, _stop_owned_processes
from qualify_windows_packaged_ui_purchase import _launch


class AttackerPage(BaseHTTPRequestHandler):
    target: str = ""

    def log_message(self, *_args):
        pass

    def do_GET(self):
        content = ("""<!doctype html><html><body><script>
          fetch('""" + self.target + """/api/save', {
            method:'POST', mode:'no-cors',
            headers:{'Content-Type':'text/plain'},
            body:JSON.stringify({carrots:777})
          }).then(()=>document.body.textContent='attempted')
            .catch(e=>document.body.textContent='browser blocked');
          </script></body></html>""").encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "text/html")
        self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        self.wfile.write(content)


def post_with_headers(port, headers):
    request = urllib.request.Request(
        f"http://127.0.0.1:{port}/api/save",
        data=b'{"carrots": 777}',
        headers=headers,
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=5) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as exc:
        return exc.code, json.load(exc)


def qualify(exe: Path):
    if sys.platform != "win32":
        raise RuntimeError("Actual Windows native EXE test required")
    from playwright.sync_api import sync_playwright
    with tempfile.TemporaryDirectory(prefix="bobs-origin-qa-") as scratch:
        appdata = Path(scratch) / "Roaming"
        appdata.mkdir()
        proc, port = _launch(exe, appdata)
        try:
            initial = _json_request(port, "/api/save")["save"]["carrots"]
            if initial != 0:
                raise RuntimeError("Disposable profile unexpectedly not empty")

            site = ThreadingHTTPServer(("127.0.0.1", 0), AttackerPage)
            AttackerPage.target = f"http://127.0.0.1:{port}"
            thread = threading.Thread(target=site.serve_forever, daemon=True)
            thread.start()
            try:
                with sync_playwright() as pw:
                    browser = pw.chromium.launch(channel="msedge", headless=True)
                    try:
                        page = browser.new_page()
                        page.goto(f"http://127.0.0.1:{site.server_port}/", wait_until="domcontentloaded")
                        page.wait_for_timeout(1000)
                    finally:
                        browser.close()
            finally:
                site.shutdown()
                site.server_close()
                thread.join(timeout=5)

            if _json_request(port, "/api/save")["save"]["carrots"] != initial:
                raise RuntimeError("SECURITY FAIL: unrelated browser origin mutated save")
            print("PACKAGED_CROSS_ORIGIN_BROWSER_WRITE_BLOCKED_PASS")

            foreign = f"http://127.0.0.1:{port+1}"
            code, payload = post_with_headers(port, {
                "Origin": foreign, "Content-Type": "application/json"
            })
            if code != 403 or payload.get("code") != "CROSS_ORIGIN_WRITE_BLOCKED":
                raise RuntimeError("SECURITY FAIL: cross-origin JSON write accepted")

            code, payload = post_with_headers(port, {
                "Origin": f"http://127.0.0.1:{port}", "Content-Type": "text/plain"
            })
            if code != 415 or payload.get("code") != "JSON_CONTENT_TYPE_REQUIRED":
                raise RuntimeError("SECURITY FAIL: simple text/plain body accepted")

            code, payload = post_with_headers(port, {
                "Origin": f"http://127.0.0.1:{port}",
                "Content-Type": "application/json",
                "Host": "untrusted.invalid",
            })
            if code != 403 or payload.get("code") != "INVALID_LOCAL_HOST":
                raise RuntimeError("SECURITY FAIL: untrusted Host header accepted")

            if _json_request(port, "/api/save")["save"]["carrots"] != initial:
                raise RuntimeError("SECURITY FAIL: final persistent balance changed")
            print("PACKAGED_CROSS_ORIGIN_JSON_BLOCKED_PASS")
            print("PACKAGED_SIMPLE_CONTENT_TYPE_BLOCKED_PASS")
            print("PACKAGED_INVALID_LOCAL_HOST_BLOCKED_PASS")
            print("PACKAGED_SECURITY_PROFILE_UNCHANGED_PASS")
            print("LOCAL_PROCESS_AUTHENTICATION_VERIFIED=false")
            print("GAMEPLAY_QUALIFIED=false")
        finally:
            _stop_owned_processes(proc)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print("usage: qualify_windows_origin_security.py EXE", file=sys.stderr)
        raise SystemExit(2)
    try:
        qualify(Path(sys.argv[1]).resolve())
    except Exception as exc:
        print(f"PACKAGED_ORIGIN_SECURITY_FAIL: {type(exc).__name__}: {exc}", file=sys.stderr)
        raise SystemExit(1)

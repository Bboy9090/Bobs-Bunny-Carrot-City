"""Contract and failure tests for the packaged save QA harness.

These tests use a local loopback HTTP fixture. They are not packaged-app results.
The separate Windows Actions job performs the real EXE -> Flask -> disk test.
"""
import importlib.util
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import threading
import unittest
from unittest.mock import patch


script = Path(__file__).with_name("qualify_windows_packaged_save_restart.py")
spec = importlib.util.spec_from_file_location("native_save_qa", script)
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class Handler(BaseHTTPRequestHandler):
    mode = "ok"
    last_post = None

    def log_message(self, *_args):
        pass

    def do_GET(self):
        if self.path == "/api/health":
            payload = {"ok": True, "app": module.EXPECTED_TITLE}
        elif self.path == "/api/save":
            payload = {"save": {"carrots": 0}}
        else:
            self.send_error(404)
            return
        self._respond(payload)

    def do_POST(self):
        if self.path != "/api/save":
            self.send_error(404)
            return
        Handler.last_post = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if Handler.mode == "invalid_json_object":
            self._respond([])
        else:
            self._respond({"ok": True, "save": Handler.last_post})

    def _respond(self, payload):
        raw = json.dumps(payload).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)


class PackageSaveHarnessTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        cls.worker = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.worker.start()
        cls.port = cls.server.server_port

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.worker.join(timeout=5)

    def tearDown(self):
        Handler.mode = "ok"
        Handler.last_post = None

    def test_loopback_http_get_reads_actual_payload(self):
        self.assertEqual(module._json_request(self.port, "/api/save")["save"]["carrots"], 0)

    def test_loopback_post_sends_real_json_request(self):
        body = module._json_request(self.port, "/api/save", {"carrots": 173})
        self.assertEqual(body["save"]["carrots"], 173)
        self.assertEqual(Handler.last_post, {"carrots": 173})

    def test_invalid_json_response_fails_closed(self):
        Handler.mode = "invalid_json_object"
        with self.assertRaisesRegex(RuntimeError, "invalid JSON"):
            module._json_request(self.port, "/api/save", {"carrots": 173})

    def test_unknown_endpoint_does_not_report_success(self):
        from urllib.error import HTTPError
        with self.assertRaises(HTTPError):
            module._json_request(self.port, "/api/not-a-real-route")

    def test_untrusted_absent_executable_fails_before_launch(self):
        from unittest.mock import patch
        with patch.object(module.sys, "platform", "win32"):
            with self.assertRaisesRegex(RuntimeError, "absent"):
                module.qualify(Path("definitely-does-not-exist.exe"))


if __name__ == "__main__":
    unittest.main()

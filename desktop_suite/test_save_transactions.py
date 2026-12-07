"""Concurrent desktop save regression for Boss Rush records.

Run: cd desktop_suite && python3 -m unittest -v test_save_transactions
Uses a temporary user-data directory and real JSON disk writes.
"""
import concurrent.futures
import hashlib
import multiprocessing
import os
import json
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import patch

import app_engine


def _concurrent_process_record(save_path, payload, ready_event):
    # A spawned process gets its own RLock: only the OS file lock can prevent
    # this deliberately widened read/write race.
    import app_engine
    from unittest.mock import patch
    import time

    original = app_engine.load_save

    def slow_load():
        result = original()
        time.sleep(0.04)
        return result

    ready_event.wait(timeout=8)
    with patch.object(app_engine, "_save_path", return_value=Path(save_path)):
        with patch.object(app_engine, "load_save", side_effect=slow_load):
            ok, response = app_engine.record_boss_rush_run(payload)
    if not ok or not response.get("ok"):
        raise RuntimeError(f"Could not save independent process record: {response}")


def _interrupt_save(save_path, phase):
    # Terminate a real independent process at the replacement boundary.
    original = app_engine.os.replace
    def interrupted(src, dst):
        if phase == "before":
            os._exit(73)
        original(src, dst)
        os._exit(74)
    with patch.object(app_engine, "_save_path", return_value=Path(save_path)):
        with patch.object(app_engine.os, "replace", side_effect=interrupted):
            app_engine.write_save({**app_engine.DEFAULT_SAVE, "carrots": 101})


class SaveTransactionTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.path = Path(self.temp.name) / "save_profile.json"
        fixed = patch.object(app_engine, "_save_path", return_value=self.path)
        fixed.start()
        self.addCleanup(fixed.stop)

    def test_concurrent_hero_records_do_not_overwrite_each_other(self):
        # Delay each read AFTER capturing its disk snapshot. Without a lock,
        # simultaneous requests all read the empty save and last write wins.
        original_load = app_engine.load_save

        def slow_load():
            snapshot = original_load()
            time.sleep(0.025)
            return snapshot

        payloads = [
            {"hero": "bobs_bunny", "rank": "S", "best_ticks": 900, "full_swag": True},
            {"hero": "brick_badger", "rank": "A", "best_ticks": 1100},
            {"hero": "roxy_sparks", "rank": "B", "best_ticks": 1200},
            {"hero": "golden_bobs", "rank": "C", "best_ticks": 1800},
        ]
        with patch.object(app_engine, "load_save", side_effect=slow_load):
            with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
                results = list(pool.map(app_engine.record_boss_rush_run, payloads))
        self.assertTrue(all(ok and result["ok"] for ok, result in results))
        saved = app_engine.load_save()
        self.assertEqual(set(saved["boss_rush_records"]), {p["hero"] for p in payloads})
        self.assertEqual(saved["boss_rush_records"]["bobs_bunny"]["best_ticks"], 900)
        self.assertEqual(len(app_engine.build_boss_rush_leaderboard(saved["boss_rush_records"])), 4)

    def test_independent_processes_preserve_all_boss_rush_records(self):
        context = multiprocessing.get_context("spawn")
        ready = context.Event()
        payloads = [
            {"hero": "bobs_bunny", "rank": "A", "best_ticks": 850},
            {"hero": "brick_badger", "rank": "B", "best_ticks": 900},
            {"hero": "roxy_sparks", "rank": "S", "best_ticks": 750},
            {"hero": "golden_bobs", "rank": "C", "best_ticks": 1100},
        ]
        processes = [
            context.Process(target=_concurrent_process_record, args=(str(self.path), payload, ready))
            for payload in payloads
        ]
        for process in processes:
            process.start()
        ready.set()
        for process in processes:
            process.join(timeout=15)
            if process.is_alive():
                process.terminate()
                process.join(timeout=2)
        self.assertTrue(all(p.exitcode == 0 for p in processes),
                        [p.exitcode for p in processes])
        records = app_engine.load_save()["boss_rush_records"]
        self.assertEqual(set(records), {p["hero"] for p in payloads})

    def test_failed_replace_preserves_previous_save_and_removes_temporary_file(self):
        from unittest.mock import patch

        initial = dict(app_engine.DEFAULT_SAVE)
        initial["carrots"] = 37
        app_engine.write_save(initial)
        before = self.path.read_bytes()
        modified = dict(initial)
        modified["carrots"] = 101

        with patch.object(app_engine.os, "replace", side_effect=OSError("injected disk replacement failure")):
            with self.assertRaisesRegex(OSError, "injected disk replacement failure"):
                app_engine.write_save(modified)

        self.assertEqual(self.path.read_bytes(), before)
        self.assertEqual(app_engine.load_save()["carrots"], 37)
        self.assertEqual(list(self.path.parent.glob("bunny_save_*.tmp")), [])

    def test_corrupt_save_is_not_silently_reset_or_overwritten(self):
        malformed = b'{"carrots": 99,'
        self.path.write_bytes(malformed)
        with self.assertRaises(app_engine.SaveCorruptionError):
            app_engine.load_save()
        with self.assertRaises(app_engine.SaveCorruptionError):
            app_engine.record_boss_rush_run(
                {"hero": "bobs_bunny", "rank": "S", "best_ticks": 900}
            )
        self.assertEqual(self.path.read_bytes(), malformed)

        # A corrupt profile must surface a truthful API error for both reads
        # and writes, with no change to the original on-disk bytes.
        captured = []
        with patch.object(app_engine.Flask, "run", lambda app, **_kwargs: captured.append(app)):
            app_engine.start_server(8765, self.path.parent, {"title": "QA", "version": "test"})
        client = captured[0].test_client()
        for method, route, payload in (
            ("get", "/api/save", None),
            ("post", "/api/save", {"carrots": 150}),
            ("post", "/api/boss-rush/save", {"hero": "bobs_bunny", "rank": "A", "best_ticks": 1200}),
            ("get", "/api/boss-rush/leaderboard", None),
        ):
            kw = {"base_url": "http://127.0.0.1:8765"}
            if payload is not None:
                kw["json"] = payload
            response = getattr(client, method)(route, **kw)
            self.assertEqual(response.status_code, 409, (method, route, response.data))
            self.assertEqual(response.json["code"], "SAVE_PROFILE_CORRUPT")
            self.assertFalse(response.json["ok"])
            self.assertEqual(self.path.read_bytes(), malformed)

    def test_corrupt_save_evidence_export_preserves_original_bytes_and_hash(self):
        malformed = b'{"carrots": 99,'
        self.path.write_bytes(malformed)

        captured = []
        with patch.object(app_engine.Flask, "run", lambda app, **_kwargs: captured.append(app)):
            app_engine.start_server(8765, self.path.parent, {"title": "QA", "version": "test"})
        response = captured[0].test_client().post("/api/save/export-corrupt", base_url="http://127.0.0.1:8765")

        self.assertEqual(response.status_code, 200, response.data)
        self.assertTrue(response.json["ok"])
        self.assertFalse(response.json["repaired"])
        self.assertTrue(response.json["original_preserved"])
        self.assertEqual(response.json["bytes"], len(malformed))
        self.assertEqual(response.json["sha256"], hashlib.sha256(malformed).hexdigest())
        self.assertEqual(self.path.read_bytes(), malformed)

        exported = Path(response.json["export_path"])
        self.assertTrue(exported.is_file())
        self.assertEqual(exported.parent, self.path.parent / "recovery_exports")
        self.assertEqual(exported.read_bytes(), malformed)

    def test_valid_save_refuses_corrupt_evidence_export(self):
        app_engine.write_save({**app_engine.DEFAULT_SAVE, "carrots": 37})
        before = self.path.read_bytes()
        captured = []
        with patch.object(app_engine.Flask, "run", lambda app, **_kwargs: captured.append(app)):
            app_engine.start_server(8765, self.path.parent, {"title": "QA", "version": "test"})
        response = captured[0].test_client().post("/api/save/export-corrupt", base_url="http://127.0.0.1:8765")

        self.assertEqual(response.status_code, 409, response.data)
        self.assertEqual(response.json["code"], "SAVE_PROFILE_NOT_CORRUPT")
        self.assertFalse(response.json["ok"])
        self.assertEqual(self.path.read_bytes(), before)
        self.assertFalse((self.path.parent / "recovery_exports").exists())

    @unittest.skipUnless(os.name == "posix", "POSIX directory fsync contract")
    def test_parent_directory_synced_after_replacement(self):
        original = os.fsync
        observed = []
        import stat
        def observe(fd):
            is_directory = stat.S_ISDIR(os.fstat(fd).st_mode)
            if is_directory:
                self.assertEqual(json.loads(self.path.read_text())["carrots"], 101)
            observed.append(is_directory)
            return original(fd)
        with patch.object(app_engine.os, "fsync", side_effect=observe):
            app_engine.write_save({**app_engine.DEFAULT_SAVE, "carrots": 101})
        self.assertEqual(observed, [False, True])

    @unittest.skipUnless(os.name == "posix", "POSIX directory fsync contract")
    def test_directory_sync_failure_reports_uncertain_durability_not_rollback(self):
        app_engine.write_save({**app_engine.DEFAULT_SAVE, "carrots": 37})
        original = os.fsync
        import stat
        def fail_directory(fd):
            if stat.S_ISDIR(os.fstat(fd).st_mode):
                raise OSError("injected directory sync failure")
            return original(fd)
        captured = []
        with patch.object(app_engine.Flask, "run", lambda app, **_kwargs: captured.append(app)):
            app_engine.start_server(8765, self.path.parent, {"title": "QA", "version": "test"})
        with patch.object(app_engine.os, "fsync", side_effect=fail_directory):
            result = captured[0].test_client().post("/api/save", json={"carrots": 101}, base_url="http://127.0.0.1:8765")
        self.assertEqual(result.status_code, 503)
        self.assertEqual(result.json["code"], "SAVE_DURABILITY_UNCERTAIN")
        self.assertFalse(result.json["ok"])
        self.assertEqual(app_engine.load_save()["carrots"], 101)
        self.assertEqual(list(self.path.parent.glob("bunny_save_*.tmp")), [])

    def test_process_termination_before_and_after_atomic_replace(self):
        context = multiprocessing.get_context("spawn")
        for phase, expected, exit_code in (("before", 37, 73), ("after", 101, 74)):
            with self.subTest(phase=phase):
                app_engine.write_save({**app_engine.DEFAULT_SAVE, "carrots": 37})
                process = context.Process(target=_interrupt_save, args=(str(self.path), phase))
                process.start()
                process.join(timeout=15)
                if process.is_alive():
                    process.terminate()
                    process.join(timeout=2)
                    self.fail("Crash injection child did not terminate")
                self.assertEqual(process.exitcode, exit_code)
                self.assertEqual(json.loads(self.path.read_text())["carrots"], expected)
                self.assertEqual(app_engine.load_save()["carrots"], expected)

    def test_non_object_json_is_not_accepted_as_a_new_profile(self):
        self.path.write_text('[]', encoding="utf-8")
        with self.assertRaises(app_engine.SaveCorruptionError):
            app_engine.load_save()
        self.assertEqual(self.path.read_text(encoding="utf-8"), '[]')

    def test_invalid_boss_rush_input_leaves_disk_unchanged(self):
        app_engine.write_save(app_engine.DEFAULT_SAVE)
        before = self.path.read_bytes()
        ok, error = app_engine.record_boss_rush_run(
            {"hero": "bobs_bunny", "rank": "S", "best_ticks": float("nan")}
        )
        self.assertFalse(ok)
        self.assertIn("Invalid", error)
        self.assertEqual(self.path.read_bytes(), before)


if __name__ == "__main__":
    unittest.main()

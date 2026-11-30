"""Concurrent desktop save regression for Boss Rush records.

Run: cd desktop_suite && python3 -m unittest -v test_save_transactions
Uses a temporary user-data directory and real JSON disk writes.
"""
import concurrent.futures
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import patch

import app_engine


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

# SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
# SPDX-License-Identifier: GPL-3.0-only

"""Unit tests of the harness's parsing, comparison and view rewriting.

Run with ``python -m unittest discover -s tools/harness/tests``. Nothing here
starts the game or a device.
"""

import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))

import results
import scenes

SAMPLE = """\
bench: INITIAL label far-out tick 0
bench: WARMUP label far-out ticks 600
bench: MEASURING label=far-out tick=600 seconds=150
bench: SEC 1 frames 9 fps 8.9
bench: SHOT label=far-out
bench: RESULT label=far-out seconds 150.00 frames 1320 fps 8.80 low1_fps 6.10 ticks 750 (5.0/s) game speed 10 of 10
bench: MEASURE frame            min     90.10 avg    111.20 p50    110.00 p95    130.50 p99    150.25 low1    160.00 max    190.00
bench: MEASURE draw             min     60.00 avg     70.00 p50     70.00 p95     80.00 p99     90.00 low1    100.00 max    110.00
bench: MEASURE classic Full stage+upload min 10.00 avg 12.00 p50 12.00 p95 13.00 p99 14.00 low1 15.00 max 16.00
bench: STAGE frame                                 111.20
bench: STAGE   full draw                            70.00
bench: COUNTS units 550 (player0 275, others 275) drawn 900 vertices 123456 terrain 1000 models 400 sprites 300 particles 50 nano 2 shadows 100 crop_cells 12 projectiles 7 tick 1350 supersample 1 multisample 0 battlefield 2048x2048 atlas_rows 4 full_atlas_uploads 1 card_models 88
bench: GROUND revisions 3 in 1320 frames
bench: PATH label=far-out frames 1320 turned 1320 fallback 0
bench: STATIC tick 600 units 550 world 0123456789abcdef warmup_frames 600 verified_frames 1320
bench: RENDER accelerated 1 full 1 turned 1 drawn 900 cpu_image_bytes 100 cpu_image_sha256 abcdef
bench: FRAME 0 frame 111.00 work 100.00 draw 70.00 ground 3 terrain_packs 4 atlas_resets 0 atlas_rows 1 materials 2 stages 1.00 2.00 3.00
bench: DONE label=far-out
"""


def manifest(scene="far-out", **overrides) -> results.RunManifest:
    bench = results.parse_bench(SAMPLE)
    fields = dict(
        run_id="run-1",
        lane="host",
        scene=scene,
        label="test",
        commit="0" * 40,
        binary="game.exe",
        binary_sha256="f" * 64,
        binary_bytes=100,
        command=["game.exe"],
        environment={},
        started_at="2026-12-10T00:00:00Z",
        duration_seconds=150.0,
        exit_code=0,
        backend="sdl-dummy",
        resolution="1280x720",
        game_dir="D:/Games/Total Annihilation",
        measured=True,
        reason="",
        bench=bench,
        stdout="stdout.txt",
        log="log.txt",
    )
    fields.update(overrides)
    return results.RunManifest(**fields)


class ParseTest(unittest.TestCase):
    def test_every_line_kind(self):
        parsed = results.parse_bench(SAMPLE)
        self.assertEqual(parsed["result"]["fps"], 8.80)
        self.assertEqual(parsed["result"]["frames"], 1320)
        self.assertEqual(parsed["result"]["ticks"], 750)
        self.assertAlmostEqual(parsed["measures"]["frame"]["p99"], 150.25)
        self.assertAlmostEqual(parsed["measures"]["classic Full stage+upload"]["low1"], 15.00)
        self.assertAlmostEqual(parsed["stages"]["frame"], 111.20)
        self.assertAlmostEqual(parsed["stages"]["full draw"], 70.00)
        self.assertEqual(parsed["counts"]["models"], 400)
        self.assertEqual(parsed["counts"]["battlefield_w"], 2048)
        self.assertEqual(parsed["static"]["world"], "0123456789abcdef")
        self.assertEqual(parsed["render"]["cpu_image_sha256"], "abcdef")
        self.assertEqual(parsed["path"]["fallback"], 0)
        self.assertEqual(parsed["ground"]["revisions"], 3)
        self.assertEqual(len(parsed["frame_log"]), 1)
        self.assertEqual(parsed["frame_log"][0]["stages_ms"], [1.0, 2.0, 3.0])
        self.assertIsNotNone(parsed["done"])

    def test_no_bench_lines(self):
        parsed = results.parse_bench("ordinary game output\n")
        self.assertIsNone(parsed["result"])
        self.assertEqual(parsed["measures"], {})

    def test_measured(self):
        self.assertEqual(results.measured(results.parse_bench(SAMPLE)), (True, ""))
        away = results.parse_bench(SAMPLE + "bench: AWAY label=far-out frames 1320 of 1320\n")
        self.assertFalse(results.measured(away)[0])
        fallback = results.parse_bench(SAMPLE.replace("fallback 0", "fallback 12"))
        self.assertFalse(results.measured(fallback)[0])
        failed = results.parse_bench(SAMPLE + "bench: FAILED line 3: no stage\n")
        self.assertFalse(results.measured(failed)[0])


class CompareTest(unittest.TestCase):
    def test_same_run_is_an_ab_with_no_change(self):
        report = results.compare(manifest(), manifest(run_id="run-2"))
        self.assertTrue(report["comparable"])
        self.assertEqual(report["metrics"]["result.fps"]["change"], 0.0)

    def test_changed_digest_is_refused(self):
        other = manifest(run_id="run-2")
        other.bench["static"]["world"] = "ffffffffffffffff"
        report = results.compare(manifest(), other)
        self.assertFalse(report["comparable"])
        self.assertTrue(any("digests" in problem for problem in report["problems"]))

    def test_changed_scene_is_refused(self):
        report = results.compare(manifest(), manifest(run_id="run-2", scene="turning"))
        self.assertFalse(report["comparable"])

    def test_improvement_is_reported(self):
        faster = manifest(run_id="run-2")
        faster.bench["result"]["fps"] = 17.6
        report = results.compare(manifest(), faster)
        self.assertTrue(report["comparable"])
        self.assertAlmostEqual(report["metrics"]["result.fps"]["percent"], 100.0)

    def test_medians_of_repeats(self):
        slow = manifest(run_id="run-1")
        slow.bench["result"]["fps"] = 8.0
        middle = manifest(run_id="run-2")
        fast = manifest(run_id="run-3")
        fast.bench["result"]["fps"] = 16.0
        medians = results.medians([slow, middle, fast])
        # The middle run's value, whatever order the repeats came in.
        self.assertEqual(medians["result.fps"], 8.8)
        self.assertEqual(results.medians([]), {})


class PreferencesTest(unittest.TestCase):
    def test_a_bench_key_is_replaced_not_duplicated(self):
        import harness

        bench = harness.preferences_text([])
        text = harness.preferences_text(['"open-annihilation.anti-aliasing" "0"'])
        # The engine refuses a file that sets one key twice.
        self.assertEqual(text.count('"open-annihilation.anti-aliasing"'), 1)
        self.assertIn('"open-annihilation.anti-aliasing" "0"', text.splitlines())
        self.assertEqual(len(text.splitlines()), len(bench.splitlines()))

    def test_a_new_key_is_appended(self):
        import harness

        text = harness.preferences_text(['"open-annihilation.test-only" "1"'])
        self.assertEqual(text.splitlines()[-1], '"open-annihilation.test-only" "1"')


class DiagnoseTest(unittest.TestCase):
    def test_a_run_reads_as_its_verdict_and_heaviest_stages(self):
        import harness

        lines = harness.diagnose_lines(
            manifest(),
            {"temperature_c": {"min": 30.0, "max": 34.0}, "thermal_status_max": 2,
             "cpu_busy_percent": {"median": 42.3}, "memory_available_kb_min": 1000},
            "bench: GROUND_INDEX builds 3 hits 1\nbench: nothing here\n",
        )
        text = "\n".join(lines)
        self.assertIn("measured: yes", text)
        self.assertIn("p50 110.0", text)
        # The heaviest stage comes before the lighter ones.
        self.assertLess(text.index("frame"), text.index("full draw"))
        self.assertIn("GROUND_INDEX", text)
        self.assertNotIn("nothing here", text)
        # Thermal status 2 warns that the numbers may be throttled.
        self.assertIn("throttled", text)

    def test_an_unmeasured_run_says_why(self):
        import harness

        run = manifest()
        run.measured = False
        run.reason = "the bench did not finish"
        lines = harness.diagnose_lines(run, None, "")
        self.assertTrue(any("measured: NO - the bench did not finish" in line for line in lines))


class ViewTest(unittest.TestCase):
    def test_overrides_keep_comments_and_other_keys(self):
        text = "# a comment\nlabel far-out\nzoom 0\nturn_rate 0\n"
        written = scenes.write_view(text, {"measure_seconds": "20", "zoom": "2"})
        self.assertIn("# a comment", written)
        self.assertIn("zoom 2", written)
        self.assertIn("measure_seconds 20", written)
        self.assertIn("turn_rate 0", written)

    def test_unknown_key_is_refused(self):
        with self.assertRaises(ValueError):
            scenes.write_view("label x\n", {"not_a_key": "1"})

    def test_discover_finds_the_bench_views(self):
        found = {scene.id for scene in scenes.discover(HERE.parents[2])}
        self.assertTrue({"far-out", "turning", "close", "low-across", "low-across-idle"} <= found)
        self.assertIn("suite-quick", found)


if __name__ == "__main__":
    unittest.main()

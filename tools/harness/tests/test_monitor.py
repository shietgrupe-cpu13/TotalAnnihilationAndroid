# SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
# SPDX-License-Identifier: GPL-3.0-only

"""Unit tests of the device monitors' parsing and summary.

Run with ``python -m unittest discover -s tools/harness/tests``. Nothing here
needs a device.
"""

import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))

import monitor

BATTERY = """\
Current Battery Service state:
  AC powered: false
  status: 2
  health: 2
  temperature: 301
"""

THERMAL = """\
Thermal Status: 2
"""

STAT = """\
cpu  120 0 80 900 20 0 0 0 0 0
cpu0 60 0 40 450 10 0 0 0 0 0
cpu1 60 0 40 450 10 0 0 0 0 0
intr 100
"""

MEMINFO = """\
MemTotal:        8000000 kB
MemAvailable:    3000000 kB
"""


class MonitorTest(unittest.TestCase):
    def test_battery_temperature(self):
        self.assertEqual(monitor.parse_battery_temperature(BATTERY), 30.1)
        self.assertIsNone(monitor.parse_battery_temperature(""))
        self.assertIsNone(monitor.parse_battery_temperature("temperature: warm"))

    def test_thermal_status(self):
        self.assertEqual(monitor.parse_thermal_status(THERMAL), 2)
        self.assertIsNone(monitor.parse_thermal_status("no service"))

    def test_cpu_totals(self):
        counters = monitor.parse_cpu_totals(STAT)
        # all: busy 200, total 1120; each core: busy 100, total 560
        self.assertEqual(counters["all"], (200, 1120))
        self.assertEqual(counters["cpu1"], (100, 560))

    def test_cpu_busy_between_readings(self):
        before = {"all": (0, 0)}
        after = {"all": (200, 1120)}
        # A zero total has no share; a positive one is busy over total.
        self.assertIsNone(monitor.cpu_busy_percent(before, {"all": (0, 0)})["all"])
        self.assertAlmostEqual(monitor.cpu_busy_percent(before, after)["all"], 200 * 100 / 1120)

    def test_snapshot_reads_what_the_device_offers(self):
        answers = {
            "dumpsys battery": BATTERY,
            "dumpsys thermalservice": THERMAL,
            "cat /proc/stat": STAT,
            "cat /proc/meminfo": MEMINFO,
        }

        def shell(command):
            return answers.get(command, "")

        reading = monitor.snapshot(shell)
        self.assertEqual(reading["temperature_c"], 30.1)
        self.assertEqual(reading["thermal_status"], 2)
        self.assertEqual(reading["memory_available_kb"], 3000000.0)
        # A file the device does not offer is None, never zero.
        self.assertEqual(reading["gpu_freq_hz"], [])
        self.assertEqual(reading["cpu_freq_khz"], [])

    def test_summary_ranges(self):
        samples = [
            {"temperature_c": 30.0, "thermal_status": 0, "cpu": {"all": (0, 1000)}},
            {"temperature_c": 34.0, "thermal_status": 2, "cpu": {"all": (300, 2000)}},
            {"temperature_c": 32.0, "thermal_status": 2, "cpu": {"all": (600, 3000)}},
        ]
        summary = monitor.summarize(samples)
        self.assertEqual(summary["samples"], 3)
        self.assertEqual(summary["temperature_c"], {"min": 30.0, "median": 32.0, "max": 34.0})
        self.assertEqual(summary["thermal_status_max"], 2)
        self.assertAlmostEqual(summary["cpu_busy_percent"]["median"], 30.0)


if __name__ == "__main__":
    unittest.main()

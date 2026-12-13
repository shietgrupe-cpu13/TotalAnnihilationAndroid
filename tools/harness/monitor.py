# SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
# SPDX-License-Identifier: GPL-3.0-only

"""Device monitors sampled over ADB while a scene plays.

Each reading is optional: a sensor the device does not offer is recorded as
``None``, never as zero, so a summary never mistakes a missing reading for an
idle one. The module knows nothing of this game or its harness: it takes an
``adb``-like callable and a serial, and returns plain dictionaries, so other
Android projects can reuse it.
"""

from __future__ import annotations

import re
from statistics import median

#: Battery temperature, in tenths of a degree C, as ``dumpsys battery`` writes it.
_BATTERY_TEMPERATURE = re.compile(r"^\s*temperature:\s*(-?\d+)\s*$", re.MULTILINE)

#: The thermal service's overall status (0 none .. 6+ shutdown).
_THERMAL_STATUS = re.compile(r"Thermal Status:\s*(\d+)", re.IGNORECASE)

#: A CPU line of /proc/stat: cpuN user nice system idle iowait irq softirq ...
_CPU_LINE = re.compile(r"^cpu(\d*)\s+([\d\s]+)$", re.MULTILINE)


def _number(text: str) -> float | None:
    try:
        return float(text)
    except (TypeError, ValueError):
        return None


def parse_battery_temperature(text: str) -> float | None:
    """The battery temperature in degrees C from ``dumpsys battery``."""
    match = _BATTERY_TEMPERATURE.search(text or "")
    if not match:
        return None
    return int(match.group(1)) / 10.0


def parse_thermal_status(text: str) -> int | None:
    """The thermal service's status from ``dumpsys thermalservice``."""
    match = _THERMAL_STATUS.search(text or "")
    return int(match.group(1)) if match else None


def parse_cpu_totals(text: str) -> dict[str, tuple[int, int]]:
    """Each CPU's busy and total jiffy counters from /proc/stat ('all' for the sum)."""
    counters: dict[str, tuple[int, int]] = {}
    for match in _CPU_LINE.finditer(text or ""):
        name = f"cpu{match.group(1)}" if match.group(1) else "all"
        values = [int(value) for value in match.group(2).split()]
        if len(values) < 5:
            continue
        idle = values[3] + values[4]
        counters[name] = (sum(values) - idle, sum(values))
    return counters


def cpu_busy_percent(
    before: dict[str, tuple[int, int]], after: dict[str, tuple[int, int]]
) -> dict[str, float | None]:
    """Busy share of each CPU between two counter readings, in percent."""
    busy: dict[str, float | None] = {}
    for name, (work_after, total_after) in after.items():
        if name not in before:
            continue
        work_before, total_before = before[name]
        total = total_after - total_before
        busy[name] = (work_after - work_before) * 100.0 / total if total > 0 else None
    return busy


def _frequencies(text: str) -> list[float | None]:
    return [_number(line.strip()) for line in (text or "").splitlines() if line.strip()]


def snapshot(shell) -> dict:
    """One reading of the device's counters.

    ``shell(command)`` runs one remote shell command and returns its text
    (empty on failure). Raw counters are kept; :func:`summarize` derives the
    busy shares between consecutive readings.
    """
    battery = shell("dumpsys battery")
    thermal = shell("dumpsys thermalservice")
    stat = shell("cat /proc/stat")
    freqs = shell("cat /sys/devices/system/cpu/cpu*/cpufreq/scaling_cur_freq 2>/dev/null")
    memory = shell("cat /proc/meminfo")
    gpu = shell("cat /sys/class/devfreq/*/cur_freq 2>/dev/null")
    available = None
    for line in (memory or "").splitlines():
        if line.startswith("MemAvailable:"):
            available = _number(line.split()[1])
    return {
        "temperature_c": parse_battery_temperature(battery),
        "thermal_status": parse_thermal_status(thermal),
        "cpu": parse_cpu_totals(stat),
        "cpu_freq_khz": _frequencies(freqs),
        "memory_available_kb": available,
        "gpu_freq_hz": _frequencies(gpu),
    }


def summarize(samples: list[dict]) -> dict:
    """The ranges of a run's readings: temperature, thermal status, busy share."""
    temperatures = [s["temperature_c"] for s in samples if s.get("temperature_c") is not None]
    statuses = [s["thermal_status"] for s in samples if s.get("thermal_status") is not None]
    busy: list[float] = []
    for before, after in zip(samples, samples[1:]):
        share = cpu_busy_percent(before.get("cpu") or {}, after.get("cpu") or {}).get("all")
        if share is not None:
            busy.append(share)
    memory = [
        s["memory_available_kb"] for s in samples if s.get("memory_available_kb") is not None
    ]
    gpu = [
        frequency
        for s in samples
        for frequency in (s.get("gpu_freq_hz") or [])
        if frequency is not None
    ]
    return {
        "schema": "oa-harness.monitor/1",
        "samples": len(samples),
        "temperature_c": {
            "min": min(temperatures) if temperatures else None,
            "median": median(temperatures) if temperatures else None,
            "max": max(temperatures) if temperatures else None,
        },
        "thermal_status_max": max(statuses) if statuses else None,
        "cpu_busy_percent": {
            "min": min(busy) if busy else None,
            "median": median(busy) if busy else None,
            "max": max(busy) if busy else None,
        },
        "memory_available_kb_min": min(memory) if memory else None,
        "gpu_freq_hz_max": max(gpu) if gpu else None,
        "readings": samples,
    }

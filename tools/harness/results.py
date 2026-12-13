# SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
# SPDX-License-Identifier: GPL-3.0-only

"""Runs and their results: the manifest a run writes, the bench lines it reads.

A run's manifest is one JSON object of schema ``oa-harness.run/1`` with the
build identity (commit and executable hash), the lane and scene, the frame
times and stage times the bench printed, the exact state and image digests,
and whether the run measured. ``compare`` reads two manifests and reports
each metric's change, refusing an A/B whose scenes or digests differ.

Nothing here runs a process or touches a device; ``harness`` does that.
"""

from __future__ import annotations

import hashlib
import json
import os
import re
import tempfile
import time
from dataclasses import dataclass, field
from pathlib import Path
from statistics import median

SCHEMA = "oa-harness.run/1"

# ---------------------------------------------------------------- utilities


def utc_now() -> str:
    return time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def atomic_write_json(path: Path, data: dict) -> None:
    """Writes one JSON object to ``path`` in one step, never a half file."""
    path.parent.mkdir(parents=True, exist_ok=True)
    handle, temporary = tempfile.mkstemp(dir=path.parent, prefix=path.name, suffix=".tmp")
    try:
        with os.fdopen(handle, "w", encoding="utf-8", newline="\n") as stream:
            json.dump(data, stream, indent=2, sort_keys=False)
            stream.write("\n")
        os.replace(temporary, path)
    except BaseException:
        try:
            os.unlink(temporary)
        except OSError:
            pass
        raise


def read_json(path: Path) -> dict:
    with open(path, encoding="utf-8") as stream:
        return json.load(stream)


# ------------------------------------------------------------------ parsing

_NUMBER = r"-?(?:\d+\.\d+|\d+)"
_MEASURE = re.compile(
    rf"^bench: MEASURE (?P<name>.+?)\s+min\s+(?P<min>{_NUMBER})\s+avg\s+(?P<avg>{_NUMBER})"
    rf"\s+p50\s+(?P<p50>{_NUMBER})\s+p95\s+(?P<p95>{_NUMBER})\s+p99\s+(?P<p99>{_NUMBER})"
    rf"\s+low1\s+(?P<low1>{_NUMBER})\s+max\s+(?P<max>{_NUMBER})"
)
_RESULT = re.compile(
    rf"^bench: RESULT label=(?P<label>\S+) seconds (?P<seconds>{_NUMBER}) frames "
    rf"(?P<frames>\d+) fps (?P<fps>{_NUMBER}) low1_fps (?P<low1_fps>{_NUMBER}) ticks (?P<ticks>\d+) "
    rf"\((?P<tps>{_NUMBER})/s\) game speed (?P<speed>-?\d+) of (?P<requested>-?\d+)"
)
_STATIC = re.compile(
    r"^bench: STATIC tick (?P<tick>\d+) units (?P<units>\d+) world (?P<world>[0-9a-fA-F]+) "
    r"warmup_frames (?P<warmup>\d+) verified_frames (?P<verified>\d+)"
)
_RENDER = re.compile(
    r"^bench: RENDER accelerated (?P<accelerated>\d+) full (?P<full>\d+) turned (?P<turned>\d+) "
    r"drawn (?P<drawn>\d+) cpu_image_bytes (?P<bytes>\d+) cpu_image_sha256 (?P<sha>\S+)"
)
_PATH = re.compile(
    r"^bench: PATH label=(?P<label>\S+) frames (?P<frames>\d+) turned (?P<turned>\d+) "
    r"fallback (?P<fallback>\d+)"
)
_GROUND = re.compile(r"^bench: GROUND revisions (?P<revisions>[\d.]+) in (?P<frames>\d+) frames")
_GROUNDHOLD = re.compile(
    r"^bench: GROUNDHOLD held (?P<held>[\d.]+) contained (?P<contained>[\d.]+) in (?P<frames>\d+) frames"
)
_COUNTS = re.compile(
    r"^bench: COUNTS units (?P<units>\d+) \(player0 (?P<player0>\d+), others (?P<others>\d+)\) "
    r"drawn (?P<drawn>\d+) vertices (?P<vertices>[\d.]+) terrain (?P<terrain>[\d.]+) "
    r"models (?P<models>[\d.]+) sprites (?P<sprites>[\d.]+) particles (?P<particles>[\d.]+) "
    r"nano (?P<nano>[\d.]+) shadows (?P<shadows>[\d.]+) crop_cells (?P<crop_cells>[\d.]+) "
    r"projectiles (?P<projectiles>\d+) tick (?P<tick>\d+) supersample (?P<supersample>[\d.]+) "
    r"multisample (?P<multisample>[\d.]+) battlefield (?P<battlefield_w>\d+)x(?P<battlefield_h>\d+) "
    r"atlas_rows (?P<atlas_rows>[\d.]+) full_atlas_uploads (?P<full_atlas_uploads>[\d.]+) "
    r"card_models (?P<card_models>[\d.]+)"
)

# The MEASURE names whose percentiles a comparison reports on their own.
FRAME_MEASURES = ("frame", "draw", "sim(per frame)", "present", "work", "tick(per tick)")


def _number(text: str) -> float | int:
    value = float(text)
    return int(value) if value.is_integer() and "." not in text else value


def parse_bench(text: str) -> dict:
    """Reads the bench lines of one run (stdout or log) into a result object.

    Every line kind the bench prints is kept under its own name; a line that
    appears once keeps its last reading, and the per-frame log is a list.
    """
    parsed: dict = {
        "measures": {},
        "stages": {},
        "slow_stages": {},
        "counts": {},
        "materials": {},
        "atlas": {},
        "frame_log": [],
        "sim_frame_log": [],
        "result": None,
        "static": None,
        "render": None,
        "path": None,
        "away": None,
        "ground": None,
        "shot": None,
        "failed": None,
        "initial": None,
        "warmup": None,
        "measuring": None,
        "done": None,
    }
    for raw in text.splitlines():
        line = raw.rstrip()
        if not line.startswith("bench: "):
            continue
        if match := _MEASURE.match(line):
            parsed["measures"][match["name"].strip()] = {
                key: _number(value) for key, value in match.groupdict().items() if key != "name"
            }
        elif match := _RESULT.match(line):
            parsed["result"] = {
                key: (_number(value) if key not in ("label",) else value)
                for key, value in match.groupdict().items()
            }
        elif match := _STATIC.match(line):
            parsed["static"] = {
                "tick": int(match["tick"]),
                "units": int(match["units"]),
                "world": match["world"].lower(),
                "warmup_frames": int(match["warmup"]),
                "verified_frames": int(match["verified"]),
            }
        elif match := _RENDER.match(line):
            parsed["render"] = {
                "accelerated": int(match["accelerated"]),
                "full": int(match["full"]),
                "turned": int(match["turned"]),
                "drawn": int(match["drawn"]),
                "cpu_image_bytes": int(match["bytes"]),
                "cpu_image_sha256": match["sha"],
            }
        elif match := _PATH.match(line):
            parsed["path"] = {
                "label": match["label"],
                "frames": int(match["frames"]),
                "turned": int(match["turned"]),
                "fallback": int(match["fallback"]),
            }
        elif match := _COUNTS.match(line):
            parsed["counts"] = {
                key: _number(value) for key, value in match.groupdict().items()
            }
        elif match := _GROUND.match(line):
            parsed["ground"] = {
                "revisions": _number(match["revisions"]),
                "frames": int(match["frames"]),
            }
        elif match := _GROUNDHOLD.match(line):
            ground = parsed.setdefault("ground", {})
            ground["held"] = _number(match["held"])
            ground["contained"] = _number(match["contained"])
        elif line.startswith("bench: STAGE "):
            name, _, value = line[len("bench: STAGE ") :].rpartition(" ")
            parsed["stages"][name.strip()] = _number(value)
        elif line.startswith("bench: SLOW STAGE "):
            name, _, value = line[len("bench: SLOW STAGE ") :].rpartition(" ")
            parsed["slow_stages"][name.strip()] = _number(value)
        elif line.startswith("bench: MATERIAL "):
            parts = line.split()
            parsed["materials"][parts[2]] = {
                parts[index]: _number(parts[index + 1]) for index in range(3, len(parts) - 1, 2)
            }
        elif line.startswith("bench: ATLAS "):
            parsed["atlas"].setdefault("lines", []).append(line[len("bench: ATLAS ") :])
        elif line.startswith("bench: FRAME "):
            parsed["frame_log"].append(parse_frame_line(line))
        elif line.startswith("bench: SIM_FRAME "):
            parsed["sim_frame_log"].append(line[len("bench: SIM_FRAME ") :])
        elif line.startswith("bench: AWAY "):
            parsed["away"] = line[len("bench: AWAY ") :]
        elif line.startswith("bench: SHOT "):
            parsed["shot"] = line[len("bench: SHOT ") :]
        elif line.startswith("bench: FAILED"):
            parsed["failed"] = line
        elif line.startswith("bench: INITIAL"):
            parsed["initial"] = line
        elif line.startswith("bench: WARMUP"):
            parsed["warmup"] = line
        elif line.startswith("bench: MEASURING"):
            parsed["measuring"] = line
        elif line.startswith("bench: DONE"):
            parsed["done"] = line
    return parsed


_FRAME_KEYS = ("index", "frame", "work", "draw", "ground", "terrain_packs", "atlas_resets", "atlas_rows", "materials")


def parse_frame_line(line: str) -> dict:
    """One ``bench: FRAME`` line: its named values and its stage times."""
    match = re.match(
        r"^bench: FRAME (\d+) frame ([\d.]+) work ([\d.]+) draw ([\d.]+) ground ([\d.]+) "
        r"terrain_packs ([\d.]+) atlas_resets ([\d.]+) atlas_rows ([\d.]+) materials ([\d.]+) stages(.*)$",
        line,
    )
    if not match:
        return {"raw": line}
    values = match.groups()
    frame = {key: _number(value) for key, value in zip(_FRAME_KEYS, values[:-1])}
    frame["stages_ms"] = [_number(value) for value in values[-1].split()]
    return frame


def measured(parsed: dict) -> tuple[bool, str]:
    """Whether a run measured, and why not when it did not."""
    if parsed["failed"]:
        return False, parsed["failed"]
    if parsed["result"] is None:
        return False, "the bench printed no RESULT line"
    if parsed["done"] is None:
        return False, "the bench printed no DONE line"
    if parsed["away"] is not None:
        return False, "the window was away (AWAY line)"
    path = parsed["path"]
    if path is not None and path["fallback"]:
        return False, f"{path['fallback']} frames fell back to another draw path"
    return True, ""


# ----------------------------------------------------------------- manifests


@dataclass
class RunManifest:
    """One bench run, as written to its manifest.json."""

    run_id: str
    lane: str
    scene: str
    label: str
    commit: str
    binary: str
    binary_sha256: str
    binary_bytes: int
    command: list[str]
    environment: dict
    started_at: str
    duration_seconds: float
    exit_code: int
    backend: str
    resolution: str
    game_dir: str
    measured: bool
    reason: str
    bench: dict
    stdout: str
    log: str
    schema: str = SCHEMA
    notes: list[str] = field(default_factory=list)

    def to_json(self) -> dict:
        return {
            "schema": self.schema,
            "run_id": self.run_id,
            "lane": self.lane,
            "scene": self.scene,
            "label": self.label,
            "commit": self.commit,
            "binary": {"path": self.binary, "sha256": self.binary_sha256, "bytes": self.binary_bytes},
            "command": self.command,
            "environment": self.environment,
            "started_at": self.started_at,
            "duration_seconds": round(self.duration_seconds, 3),
            "exit_code": self.exit_code,
            "backend": self.backend,
            "resolution": self.resolution,
            "game_dir": self.game_dir,
            "measured": self.measured,
            "reason": self.reason,
            "bench": self.bench,
            "files": {"stdout": self.stdout, "log": self.log},
            "notes": self.notes,
        }

    @classmethod
    def from_json(cls, data: dict) -> "RunManifest":
        if data.get("schema") != SCHEMA:
            raise ValueError(f"not a {SCHEMA} manifest: {data.get('schema')!r}")
        binary = data.get("binary", {})
        files = data.get("files", {})
        return cls(
            run_id=data["run_id"],
            lane=data["lane"],
            scene=data["scene"],
            label=data["label"],
            commit=data["commit"],
            binary=binary.get("path", ""),
            binary_sha256=binary.get("sha256", ""),
            binary_bytes=binary.get("bytes", 0),
            command=data.get("command", []),
            environment=data.get("environment", {}),
            started_at=data.get("started_at", ""),
            duration_seconds=data.get("duration_seconds", 0.0),
            exit_code=data.get("exit_code", 0),
            backend=data.get("backend", ""),
            resolution=data.get("resolution", ""),
            game_dir=data.get("game_dir", ""),
            measured=bool(data.get("measured")),
            reason=data.get("reason", ""),
            bench=data.get("bench", {}),
            stdout=files.get("stdout", ""),
            log=files.get("log", ""),
            notes=data.get("notes", []),
        )


def digests(manifest: RunManifest) -> dict:
    """The exact digests a run proved: the simulation's world and the image."""
    bench = manifest.bench
    found = {}
    if bench.get("static"):
        found["world"] = bench["static"]["world"]
    if bench.get("render") and bench["render"]["cpu_image_sha256"] != "-":
        found["cpu_image_sha256"] = bench["render"]["cpu_image_sha256"]
    return found


# ------------------------------------------------------------------ compare


def _flatten(manifest: RunManifest) -> dict[str, float]:
    """The comparable metrics of one run, as dotted names."""
    bench = manifest.bench
    metrics: dict[str, float] = {}
    result = bench.get("result")
    if result:
        for key in ("seconds", "frames", "fps", "low1_fps", "ticks"):
            metrics[f"result.{key}"] = float(result[key])
    for name, values in bench.get("measures", {}).items():
        for key in ("min", "avg", "p50", "p95", "p99", "low1", "max"):
            metrics[f"measure.{name}.{key}"] = float(values[key])
    for name, value in bench.get("stages", {}).items():
        metrics[f"stage.{name}"] = float(value)
    counts = bench.get("counts") or {}
    for key in ("drawn", "vertices", "models", "sprites", "particles", "shadows", "card_models", "crop_cells"):
        if key in counts:
            metrics[f"counts.{key}"] = float(counts[key])
    return metrics


def metrics(manifest: RunManifest) -> dict[str, float]:
    """The comparable metrics of one run, as dotted names."""
    return _flatten(manifest)


def medians(runs: list[RunManifest]) -> dict[str, float]:
    """Each metric's median over several runs of one side of an A/B.

    The median of repeats is what an A/B compares: one run's frame time
    swings several percent with heat and scheduling, its repeats' middle
    does not.
    """
    if not runs:
        return {}
    all_metrics = [_flatten(run) for run in runs]
    names = set(all_metrics[0])
    for one in all_metrics[1:]:
        names &= set(one)
    return {name: float(median(one[name] for one in all_metrics)) for name in sorted(names)}


def compare(baseline: RunManifest, candidate: RunManifest) -> dict:
    """Baseline against candidate: every metric's change, and the verdict.

    A comparison is only an A/B when both runs are measured, play the same
    scene and resolution, and prove the same digests; otherwise it says why
    and reports no improvement.
    """
    problems = []
    if baseline.scene != candidate.scene:
        problems.append(f"different scenes: {baseline.scene} and {candidate.scene}")
    if baseline.resolution != candidate.resolution:
        problems.append(f"different resolutions: {baseline.resolution} and {candidate.resolution}")
    if baseline.backend != candidate.backend:
        problems.append(f"different backends: {baseline.backend} and {candidate.backend}")
    if not baseline.measured or not candidate.measured:
        problems.append(
            f"a run did not measure: baseline {baseline.measured} ({baseline.reason or 'ok'}), "
            f"candidate {candidate.measured} ({candidate.reason or 'ok'})"
        )
    baseline_digests = digests(baseline)
    candidate_digests = digests(candidate)
    if baseline_digests != candidate_digests:
        problems.append(f"different digests: {baseline_digests} and {candidate_digests}")
    before = _flatten(baseline)
    after = _flatten(candidate)
    metrics = {}
    for name in sorted(set(before) & set(after)):
        old, new = before[name], after[name]
        change = new - old
        ratio = new / old if old else None
        metrics[name] = {
            "baseline": old,
            "candidate": new,
            "change": change,
            "ratio": ratio,
            "percent": (ratio - 1.0) * 100.0 if ratio is not None else None,
        }
    return {
        "schema": "oa-harness.compare/1",
        "baseline": baseline.run_id,
        "candidate": candidate.run_id,
        "scene": baseline.scene,
        "comparable": not problems,
        "problems": problems,
        "digests": {"baseline": baseline_digests, "candidate": candidate_digests},
        "metrics": metrics,
    }

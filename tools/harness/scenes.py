# SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
# SPDX-License-Identifier: GPL-3.0-only

"""The scenes the harness plays, from the ones the repository already defines.

A frame bench scene is a view file under ``tools/bench`` (``far-out.bench`` and
its siblings): the battle stage, the camera and how long it measures. A suite
scene is the game's own ``--benchmark-suite`` ladder. Overrides rewrite one
key of a view, so an experiment can shorten a span or hold a camera without a
new file in the repository; ``write_view`` keeps the file's comments.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from pathlib import Path

# The suites --benchmark-suite knows, and what --benchmark-check makes of them.
SUITE_SCENES = {
    "suite-quick": ("quick", False),
    "suite-full": ("full", False),
    "suite-check": ("quick", True),
}

# Keys a view file may hold (src/app/bench.cpp); an override of any other key
# is refused before the game is started.
VIEW_KEYS = {
    "label",
    "stage",
    "players",
    "warmup_ticks",
    "measure_seconds",
    "measure_ticks",
    "measure_frames",
    "shot_at",
    "shot_ticks",
    "centre_x",
    "centre_z",
    "yaw",
    "pitch",
    "zoom",
    "turn_rate",
    "frame_log",
    "stage_timers",
    "require_paused",
    "require_gameplay",
}


@dataclass
class Scene:
    """One reproducible workload a lane can play."""

    id: str
    kind: str  # "bench" or "suite"
    source: Path | None = None
    label: str = ""
    keys: dict[str, str] = field(default_factory=dict)
    suite: str = ""
    check: bool = False
    description: str = ""

    def to_json(self) -> dict:
        return {
            "id": self.id,
            "kind": self.kind,
            "source": str(self.source) if self.source else None,
            "label": self.label,
            "suite": self.suite,
            "check": self.check,
            "keys": self.keys,
            "description": self.description,
        }


def parse_view(text: str) -> dict[str, str]:
    """The key/value pairs of a view file, comments and blank lines aside."""
    keys: dict[str, str] = {}
    for raw in text.splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split(None, 1)
        if len(parts) == 2:
            keys[parts[0]] = parts[1].strip()
    return keys


def write_view(text: str, overrides: dict[str, str]) -> str:
    """The view file's text with the overridden keys replaced or appended.

    Lines of other keys and every comment are kept as they were, so a run's
    view file reads as the repository's with the experiment's changes.
    """
    unknown = sorted(set(overrides) - VIEW_KEYS)
    if unknown:
        raise ValueError(f"not view keys: {', '.join(unknown)}")
    remaining = dict(overrides)
    lines: list[str] = []
    for raw in text.splitlines():
        line = raw.strip()
        if line and not line.startswith("#"):
            key = line.split(None, 1)[0]
            if key in remaining:
                lines.append(f"{key} {remaining.pop(key)}")
                continue
        lines.append(raw)
    for key, value in remaining.items():
        lines.append(f"{key} {value}")
    return "\n".join(lines) + "\n"


def discover(root: Path) -> list[Scene]:
    """Every scene the repository defines: the bench views, then the suites."""
    scenes: list[Scene] = []
    bench = root / "tools" / "bench"
    for view in sorted(bench.glob("*.bench")):
        keys = parse_view(view.read_text(encoding="utf-8"))
        label = keys.get("label", view.stem)
        scenes.append(
            Scene(
                id=label,
                kind="bench",
                source=view,
                label=label,
                keys=keys,
                description=(
                    f"{view.name}: zoom {keys.get('zoom', '?')}, turn {keys.get('turn_rate', '0')}"
                    f" deg/s, {keys.get('measure_seconds', '?')} s"
                ),
            )
        )
    for scene_id, (suite, check) in SUITE_SCENES.items():
        scenes.append(
            Scene(
                id=scene_id,
                kind="suite",
                suite=suite,
                check=check,
                description=f"the {suite} benchmark suite" + (" (short check runs)" if check else ""),
            )
        )
    return scenes


def find(root: Path, scene_id: str) -> Scene:
    for scene in discover(root):
        if scene.id == scene_id:
            return scene
    known = ", ".join(scene.id for scene in discover(root))
    raise ValueError(f"no scene {scene_id!r}; the repository defines {known}")

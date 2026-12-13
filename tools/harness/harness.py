# SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
# SPDX-License-Identifier: GPL-3.0-only

"""The hybrid headless harness: PC-controlled, repeatable TA workloads.

Commands
--------
``doctor``      what this machine can run: game data, host executables, ADB,
                devices, emulator images, disk space.
``list-scenes`` the scenes the repository defines (bench views and suites).
``prepare``     record a build's identity (commit, executable, SHA-256), or
                download a CI artifact, without building on this machine.
``run``         play a scene on a lane and write its manifest and logs.
``compare``     baseline against candidate: each metric's change, refusing an
                A/B whose scenes or exact digests differ.
``ab``          alternating repeated A/B of two engine argument sets on one
                APK, compared by the sides' medians.
``diagnose``    what one run says: verdict, percentiles, heaviest stages,
                thermal range, engine counters, and deltas against a baseline.
``report``      Markdown of every run under a results directory.

Lanes
-----
``host``        the desktop executable, headless on SDL's dummy drivers by
                default (a processor-side render benchmark), or windowed for
                a real GPU. PC frame rates never stand in for the phone's.
``device``      the attached Android phone over ADB (``--serial``): the lane
                whose FPS is the real authority.

The harness never builds a target on this machine; CI builds and this CLI
downloads the artifact. It never installs anything on a device without an
explicit ``--install``, and it keeps every result in its own directory.
"""

from __future__ import annotations

import argparse
import copy
import json
import os
import re
import shlex
import shutil
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
sys.path.insert(0, str(HERE))

import results  # noqa: E402
import scenes as scene_catalog  # noqa: E402
import monitor  # noqa: E402

ADB_CANDIDATES = (
    os.environ.get("ADB"),
    r"E:\Android\Sdk\platform-tools\adb.exe",
    r"C:\Users\justi\AppData\Local\Android\Sdk\platform-tools\adb.exe",
    "adb",
)

BENCH_LINE_PREFIXES = ("bench: ",)


def say(text: str = "") -> None:
    print(text, flush=True)


def find_adb() -> str | None:
    for candidate in ADB_CANDIDATES:
        if not candidate:
            continue
        if os.path.isfile(candidate):
            return candidate
        found = shutil.which(candidate)
        if found:
            return found
    return None


def git_commit(root: Path = ROOT) -> str:
    try:
        return subprocess.run(
            ["git", "rev-parse", "HEAD"],
            cwd=root,
            check=True,
            capture_output=True,
            text=True,
        ).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return "unknown"


def default_game_dir() -> str:
    return os.environ.get("OA_GAME_DIR", "")


def _print_json(data) -> None:
    print(json.dumps(data, indent=2, ensure_ascii=False))


# ------------------------------------------------------------------- doctor


def doctor_data(game_dir: str, serial: str | None) -> dict:
    report: dict = {
        "schema": "oa-harness.doctor/1",
        "host": {"os": sys.platform, "python": sys.version.split()[0], "root": str(ROOT)},
        "game_dir": {"path": game_dir, "exists": bool(game_dir) and Path(game_dir).is_dir()},
        "lanes": {"host": {}, "device": {}},
    }
    build = ROOT / "build-host" / "Debug" / "open-annihilation.exe"
    report["lanes"]["host"] = {
        "available": bool(game_dir) and Path(game_dir).is_dir(),
        "executable": str(build) if build.is_file() else None,
        "executable_note": "builds come from CI; prepare --download stages one",
        "headless": True,
    }
    adb = find_adb()
    device: dict = {"adb": adb, "available": False}
    if adb:
        listed = subprocess.run(
            [adb, "devices", "-l"], capture_output=True, text=True, timeout=60
        ).stdout
        devices = []
        for line in listed.splitlines()[1:]:
            fields = line.split()
            if len(fields) >= 2 and fields[1] == "device":
                devices.append(fields[0])
        device["devices"] = devices
        chosen = serial or (devices[0] if devices else None)
        if chosen and chosen in devices:
            def prop(name: str) -> str:
                return subprocess.run(
                    [adb, "-s", chosen, "shell", "getprop", name],
                    capture_output=True,
                    text=True,
                    timeout=60,
                ).stdout.strip()

            device.update(
                {
                    "available": True,
                    "serial": chosen,
                    "model": prop("ro.product.model"),
                    "abi": prop("ro.product.cpu.abi"),
                    "sdk": prop("ro.build.version.sdk"),
                    "build": prop("ro.build.display.id"),
                }
            )
        elif chosen:
            device["reason"] = f"{chosen} is not an authorized attached device"
        else:
            device["reason"] = "no device is attached"
    else:
        device["reason"] = "adb was not found"
    report["lanes"]["device"] = device
    free = shutil.disk_usage(ROOT.anchor or "E:\\" if os.name == "nt" else "/").free
    report["disk"] = {"root": str(ROOT), "free_bytes": free}
    return report


def command_doctor(args) -> int:
    report = doctor_data(args.game_dir or default_game_dir(), args.serial)
    if args.json:
        _print_json(report)
        return 0
    say(f"host     {report['host']['os']}, python {report['host']['python']}")
    game = report["game_dir"]
    say(f"game     {game['path'] or '(none: set OA_GAME_DIR or --game-dir)'} "
        f"{'found' if game['exists'] else 'MISSING'}")
    host = report["lanes"]["host"]
    say(f"host lane{'':2} {'ready' if host['available'] else 'blocked'}"
        f" (executable {host['executable'] or 'none staged'})")
    device = report["lanes"]["device"]
    if device["available"]:
        say(f"device   {device['serial']}: {device['model']} {device['abi']} "
            f"SDK {device['sdk']} ({device['build']})")
    else:
        say(f"device   blocked: {device.get('reason')}")
    say(f"disk     {report['disk']['free_bytes'] / (1 << 30):.1f} GiB free")
    return 0


# -------------------------------------------------------------- list-scenes


def command_list_scenes(args) -> int:
    found = scene_catalog.discover(ROOT)
    if args.json:
        _print_json([scene.to_json() for scene in found])
        return 0
    for scene in found:
        say(f"{scene.id:14} {scene.kind:6} {scene.description}")
    return 0


# ------------------------------------------------------------------ prepare


def command_prepare(args) -> int:
    """Records a build's identity, or downloads a CI artifact. Never builds."""
    destination = Path(args.out).resolve()
    if args.download:
        gh = shutil.which("gh")
        if not gh:
            say("prepare: gh is not installed, so the artifact cannot be downloaded")
            return 2
        destination.mkdir(parents=True, exist_ok=True)
        command = [gh, "run", "download", str(args.download), "--repo", args.repo]
        if args.artifact:
            command += ["--name", args.artifact]
        command += ["--dir", str(destination)]
        say("prepare: " + " ".join(command))
        completed = subprocess.run(command)
        if completed.returncode != 0:
            return completed.returncode
    executable = Path(args.exe) if args.exe else destination / args.executable
    if not executable.is_file():
        say(f"prepare: no executable at {executable} (pass --exe or --executable)")
        return 2
    identity = {
        "schema": "oa-harness.build/1",
        "commit": args.commit or git_commit(),
        "executable": str(executable),
        "sha256": results.sha256_file(executable),
        "bytes": executable.stat().st_size,
        "built_at": results.utc_now(),
        "source": (
            f"github actions run {args.download} artifact {args.artifact}"
            if args.download
            else "local executable"
        ),
    }
    results.atomic_write_json(destination / "build.json", identity)
    say(f"prepare: {identity['commit'][:8]} {identity['sha256'][:16]} "
        f"{identity['bytes']} bytes -> {destination / 'build.json'}")
    return 0


# ---------------------------------------------------------------------- run


def _bench_lines(text: str) -> str:
    return "\n".join(
        line for line in text.splitlines() if line.startswith(BENCH_LINE_PREFIXES)
    )


def _run_host(args, scene: scene_catalog.Scene) -> int:
    executable = Path(args.exe).resolve()
    if not executable.is_file():
        say(f"run: no host executable at {executable}")
        return 2
    game_dir = Path(args.game_dir or default_game_dir())
    if not (game_dir / "totala1.hpi").is_file():
        say(f"run: {game_dir} is not a TA installation (no totala1.hpi); set OA_GAME_DIR")
        return 2
    commit = args.commit or git_commit()
    out = Path(args.out).resolve()
    out.mkdir(parents=True, exist_ok=True)
    identity = {
        "sha256": results.sha256_file(executable),
        "bytes": executable.stat().st_size,
    }
    if args.view_overrides:
        overrides = {}
        for pair in args.view_overrides:
            key, _, value = pair.partition("=")
            if not _:
                say(f"run: --override wants key=value, not {pair!r}")
                return 2
            overrides[key] = value
    else:
        overrides = {}
    manifests = []
    for index in range(args.runs):
        run_dir = out / f"run-{index + 1}"
        (run_dir / "user").mkdir(parents=True, exist_ok=True)
        (run_dir / "data").mkdir(parents=True, exist_ok=True)
        (run_dir / "logs").mkdir(parents=True, exist_ok=True)
        preferences = (ROOT / "tools" / "bench" / "preferences.conf").read_text(encoding="utf-8")
        for line in args.preference:
            preferences += line.rstrip("\n") + "\n"
        (run_dir / "user" / "preferences.conf").write_text(preferences, encoding="utf-8", newline="\n")
        view = scene.source
        if overrides:
            view = run_dir / "view.bench"
            view.write_text(
                scene_catalog.write_view(scene.source.read_text(encoding="utf-8"), overrides),
                encoding="utf-8",
                newline="\n",
            )
        command = [
            str(executable),
            "--game-dir", str(game_dir),
            "--skip-intro",
            "--mute",
            "--bench", str(view),
            "--preferences-file", str(run_dir / "user" / "preferences.conf"),
            "--data-dir", str(run_dir / "data"),
            "--log-dir", str(run_dir / "logs"),
            "--hardware-acceleration=full",
            "--resolution", args.resolution,
        ]
        environment = dict(os.environ)
        if args.headless:
            environment["SDL_VIDEO_DRIVER"] = "dummy"
            environment["SDL_AUDIO_DRIVER"] = "dummy"
        backend = "sdl-dummy" if args.headless else "sdl-window"
        started = results.utc_now()
        clock = time.monotonic()
        say(f"run {index + 1}/{args.runs}: {scene.id} on {backend} ...")
        timed_out = False
        try:
            completed = subprocess.run(
                command,
                cwd=run_dir,
                env=environment,
                capture_output=True,
                text=True,
                errors="replace",
                timeout=args.timeout,
            )
            exit_code = completed.returncode
            stdout = completed.stdout
            stderr = completed.stderr
        except subprocess.TimeoutExpired as expired:
            timed_out = True
            exit_code = -1
            stdout = (expired.stdout or "").decode("utf-8", "replace") if isinstance(expired.stdout, bytes) else (expired.stdout or "")
            stderr = (expired.stderr or "").decode("utf-8", "replace") if isinstance(expired.stderr, bytes) else (expired.stderr or "")
        duration = time.monotonic() - clock
        (run_dir / "stdout.txt").write_text(stdout + stderr, encoding="utf-8", newline="\n")
        logs = sorted((run_dir / "logs").glob("*.log"))
        log_text = logs[-1].read_text(encoding="utf-8", errors="replace") if logs else ""
        if logs:
            shutil.copyfile(logs[-1], run_dir / "log.txt")
        (run_dir / "bench.txt").write_text(_bench_lines(stdout), encoding="utf-8", newline="\n")
        parsed = results.parse_bench(stdout)
        if parsed["result"] is None and log_text:
            parsed = results.parse_bench(log_text)
        ok, reason = results.measured(parsed)
        if timed_out:
            ok, reason = False, f"the run exceeded {args.timeout} s"
        elif exit_code != 0 and ok:
            ok, reason = False, f"the game exited with {exit_code}"
        manifest = results.RunManifest(
            run_id=f"{started.replace(':', '').replace('-', '')}-{scene.id}-{index + 1}",
            lane="host",
            scene=scene.id,
            label=args.label,
            commit=commit,
            binary=str(executable),
            binary_sha256=identity["sha256"],
            binary_bytes=identity["bytes"],
            command=command,
            environment={
                key: value
                for key, value in environment.items()
                if key.startswith(("SDL_", "OA_"))
            },
            started_at=started,
            duration_seconds=duration,
            exit_code=exit_code,
            backend=backend,
            resolution=args.resolution,
            game_dir=str(game_dir),
            measured=ok,
            reason=reason,
            bench=parsed,
            stdout=str(run_dir / "stdout.txt"),
            log=str(run_dir / "log.txt") if logs else "",
            notes=[f"view {view}", f"headless {args.headless}"],
        )
        results.atomic_write_json(run_dir / "manifest.json", manifest.to_json())
        manifests.append(manifest)
        if manifest.measured:
            say(f"  measured: {manifest.bench['result']['fps']:.2f} FPS, "
                f"1% low {manifest.bench['result']['low1_fps']:.2f}, "
                f"{manifest.bench['result']['frames']} frames")
        else:
            say(f"  NOT measured: {manifest.reason}")
    summary = {
        "schema": "oa-harness.summary/1",
        "scene": scene.id,
        "lane": "host",
        "label": args.label,
        "commit": commit,
        "binary_sha256": identity["sha256"],
        "runs": [manifest.run_id for manifest in manifests],
        "measured": sum(1 for manifest in manifests if manifest.measured),
        "manifests": [str(run_dir / "manifest.json") for run_dir in (out / f"run-{i + 1}" for i in range(args.runs))],
    }
    results.atomic_write_json(out / "summary.json", summary)
    say(f"run: {summary['measured']}/{len(manifests)} runs measured; results in {out}")
    return 0 if summary["measured"] == len(manifests) else 1


def _adb(adb: str, serial: str, *arguments: str, timeout: float = 120, text: bool = True):
    return subprocess.run(
        [adb, "-s", serial, *arguments],
        capture_output=True,
        text=text,
        timeout=timeout,
        errors="replace" if text else None,
    )


def _device_attached(adb: str) -> list[str]:
    listed = subprocess.run([adb, "devices"], capture_output=True, text=True, timeout=60).stdout
    devices = []
    for line in listed.splitlines()[1:]:
        fields = line.split()
        if len(fields) >= 2 and fields[1] == "device":
            devices.append(fields[0])
    return devices


def _push(adb: str, serial: str, local: Path, remote: str) -> None:
    completed = _adb(adb, serial, "push", str(local), remote, timeout=600)
    if completed.returncode != 0:
        raise RuntimeError(f"adb push {local} failed: {completed.stdout}{completed.stderr}")


def _pull(adb: str, serial: str, remote: str, local: Path) -> bool:
    local.mkdir(parents=True, exist_ok=True)
    completed = _adb(adb, serial, "pull", remote, str(local), timeout=600)
    return completed.returncode == 0


def _running(adb: str, serial: str, package: str) -> bool:
    """Whether any process of the app runs: the game lives in ``:game``."""
    for name in (package, f"{package}:game"):
        if _adb(adb, serial, "shell", "pidof", name).stdout.strip():
            return True
    return False


def preference_key(line: str) -> str:
    """The key a preferences line sets, as the quoted first word.

    @param line one preferences line, `"key" "value"`
    @return the key between its quotes, or the whole line when unquoted
    """
    line = line.strip()
    if line.startswith('"'):
        end = line.find('"', 1)
        if end > 0:
            return line[: end + 1]
    return line


def preferences_text(lines: list[str]) -> str:
    """The bench's preferences with extra lines applied over them.

    A line whose key the bench already sets replaces that line: the
    engine refuses a preferences file that sets one key twice.

    @param lines the extra preferences lines, as the command line gives them
    @return the preferences file's text
    """
    text_lines = (ROOT / "tools" / "bench" / "preferences.conf").read_text(
        encoding="utf-8"
    ).splitlines()
    for line in lines:
        line = line.rstrip("\n")
        key = preference_key(line)
        replaced = False
        for index, existing in enumerate(text_lines):
            if preference_key(existing) == key:
                text_lines[index] = line
                replaced = True
        if not replaced:
            text_lines.append(line)
    return "\n".join(text_lines) + "\n"


def _run_device(args, scene: scene_catalog.Scene) -> int:
    adb = find_adb()
    if not adb:
        say("run: adb was not found")
        return 2
    attached = _device_attached(adb)
    serial = args.serial or (attached[0] if attached else None)
    if not serial or serial not in attached:
        say(f"run: no authorized device (attached: {attached or 'none'})")
        return 2
    package = args.package
    out = Path(args.out).resolve()
    out.mkdir(parents=True, exist_ok=True)
    if args.install:
        say(f"run: installing {args.install} over the existing app (data kept) ...")
        installed = _adb(adb, serial, "install", "-r", str(Path(args.install).resolve()), timeout=900)
        if installed.returncode != 0:
            say((installed.stdout or "") + (installed.stderr or ""))
            return 1
    # The phone's own game folder: the one the launcher remembered, unless
    # the command names another.
    game_dir = args.game_dir
    if not game_dir:
        remembered = _adb(
            adb, serial, "shell", "run-as", package, "cat",
            "shared_prefs/net.coreprime.totalannihilationandroid_preferences.xml",
        ).stdout
        match = re.search(r'name="game_dir_path">([^<]+)<', remembered or "")
        game_dir = match.group(1) if match else "/sdcard/Download/Games/Total Annihilation"
    staging = f"/sdcard/Download/oa-harness/{out.name}"
    # A rerun of the same result folder must not read the old run's log.
    _adb(adb, serial, "shell", "rm", "-rf", f"{staging}/logs", f"{staging}/data")
    _adb(adb, serial, "shell", "mkdir", "-p", f"{staging}/logs", f"{staging}/data")
    view = out / "view.bench"
    overrides = {}
    for pair in args.view_overrides:
        key, _, value = pair.partition("=")
        if not _:
            say(f"run: --override wants key=value, not {pair!r}")
            return 2
        overrides[key] = value
    overrides["stage"] = f"{staging}/battle.stage"
    view_text = scene_catalog.write_view(scene.source.read_text(encoding="utf-8"), overrides)
    view.write_text(view_text, encoding="utf-8", newline="\n")
    _push(adb, serial, ROOT / "tools" / "bench" / "battle.stage", f"{staging}/battle.stage")
    preferences_file = out / "preferences.conf"
    preferences_file.write_text(preferences_text(args.preference), encoding="utf-8", newline="\n")
    _push(adb, serial, preferences_file, f"{staging}/preferences.conf")
    _push(adb, serial, view, f"{staging}/view.bench")
    engine_arguments = [
        "--skip-intro",
        "--mute",
        "--bench", f"{staging}/view.bench",
        "--preferences-file", f"{staging}/preferences.conf",
        "--data-dir", f"{staging}/data",
        "--log-dir", f"{staging}/logs",
        "--hardware-acceleration=full",
    ]
    if args.gpu_presentation:
        engine_arguments.append("--gpu-presentation")
    if args.ground_holds_contained_views:
        engine_arguments.append("--ground-holds-contained-views")
    if args.merge_planar_tiles:
        engine_arguments.append("--merge-planar-tiles")
    if args.cache_ground_cells:
        engine_arguments.append("--cache-ground-cells")
    if args.cache_ground_cuts:
        engine_arguments.append("--cache-ground-cuts")
    if args.draw_threads:
        engine_arguments.extend(["--draw-threads", str(args.draw_threads)])
    if args.engine_args:
        # Extra engine arguments, as a shell would quote them: an A/B's
        # differing flags (--no-cache-ground-cuts and the like).
        engine_arguments.extend(shlex.split(args.engine_args))
    arguments_file = out / "engine-args.txt"
    arguments_file.write_text("\n".join(engine_arguments) + "\n", encoding="utf-8", newline="\n")
    _push(adb, serial, arguments_file, f"{staging}/args.txt")
    if _running(adb, serial, package):
        say(f"run: {package} is already running; the harness does not kill a live session. "
            "Close the game on the phone and run again.")
        return 1
    started = results.utc_now()
    clock = time.monotonic()
    # adb shell joins its arguments into one remote command line, so each
    # part is quoted for the device shell: the game folder has a space.
    # The debug overlay exports MainActivity, so the shell may start it.
    launch_command = " ".join(
        shlex.quote(part)
        for part in [
            "am", "start", "-W", "-n", f"{package}/.MainActivity",
            "--es", "net.coreprime.totalannihilationandroid.extra.GAME_DIR", game_dir,
            "--es", "net.coreprime.totalannihilationandroid.extra.ARGS_FILE", f"{staging}/args.txt",
        ]
    )
    launch = _adb(adb, serial, "shell", launch_command, timeout=args.timeout)
    (out / "launch.txt").write_text((launch.stdout or "") + (launch.stderr or ""), encoding="utf-8")
    if "Error" in (launch.stdout or "") or launch.returncode != 0:
        say(f"run: the activity did not start:\n{(launch.stdout or '')[-600:]}")
        return 1
    say("run: the bench is playing on the phone ...")
    deadline = clock + args.timeout
    finished = False
    # The device's counters, read before the bench, every few seconds while
    # it plays, and once after: temperature, thermal status, CPU share,
    # frequencies and free memory, each when the device offers it.
    monitors: list[dict] = []

    def shell(command: str) -> str:
        return _adb(adb, serial, "shell", command).stdout or ""

    def sample() -> None:
        try:
            monitors.append(monitor.snapshot(shell))
        except (OSError, ValueError, subprocess.SubprocessError):
            pass

    sample()
    next_sample = time.monotonic() + 10
    while time.monotonic() < deadline:
        # The bench's own end marker, not the process: the app stays alive
        # after the bench prints DONE, so waiting on its exit never returns.
        written = _adb(adb, serial, "shell", f"cat {staging}/logs/*.log 2>/dev/null").stdout or ""
        if "bench: DONE" in written or "bench: FAILED" in written:
            finished = True
            break
        if not _running(adb, serial, package):
            break
        if time.monotonic() >= next_sample:
            sample()
            next_sample = time.monotonic() + 10
        time.sleep(5)
    sample()
    duration = time.monotonic() - clock
    # The session this harness started is stopped once its bench ended (or
    # ran too long); a player's session is never touched because the run
    # refuses to start while one is live.
    _adb(adb, serial, "shell", "am", "force-stop", package)
    if not finished:
        say(f"run: the bench did not finish within {args.timeout:.0f} s")
    logs = out / "logs"
    _pull(adb, serial, f"{staging}/logs", logs)
    diagnostics = out / "diagnostics"
    diagnostics.mkdir(parents=True, exist_ok=True)
    listed = _adb(adb, serial, "shell", "run-as", package, "ls", "files/diagnostics").stdout
    for name in (listed or "").split():
        blob = _adb(adb, serial, "exec-out", "run-as", package, "cat", f"files/diagnostics/{name}", text=False)
        (diagnostics / Path(name).name).write_bytes(blob.stdout or b"")
    text = ""
    for path in sorted(logs.rglob("*")) + sorted(diagnostics.rglob("*")):
        if path.is_file():
            try:
                text += path.read_text(encoding="utf-8", errors="replace") + "\n"
            except OSError:
                pass
    (out / "stdout.txt").write_text(text, encoding="utf-8", newline="\n")
    (out / "bench.txt").write_text(_bench_lines(text), encoding="utf-8", newline="\n")
    parsed = results.parse_bench(text)
    ok, reason = results.measured(parsed)
    if not finished:
        ok, reason = False, f"the bench did not finish within {args.timeout:.0f} s"
    monitors_summary = monitor.summarize(monitors)
    results.atomic_write_json(out / "monitors.json", monitors_summary)
    temperature = monitors_summary["temperature_c"]["max"]
    if temperature is not None:
        say(
            f"run: device {temperature:.1f} C at most, "
            f"thermal status {monitors_summary['thermal_status_max']}"
        )
    manifest = results.RunManifest(
        run_id=f"{started.replace(':', '').replace('-', '')}-{scene.id}-device",
        lane="device",
        scene=scene.id,
        label=args.label,
        commit=args.commit or git_commit(),
        binary=args.install or package,
        binary_sha256=results.sha256_file(Path(args.install)) if args.install else "",
        binary_bytes=Path(args.install).stat().st_size if args.install else 0,
        command=[adb, "-s", serial, "am", "start", "-n", f"{package}/.MainActivity"] + engine_arguments,
        environment={"serial": serial, "package": package, "game_dir": game_dir},
        started_at=started,
        duration_seconds=duration,
        exit_code=0 if finished else -1,
        backend="android-full-3d",
        resolution="device",
        game_dir=game_dir,
        measured=ok,
        reason=reason,
        bench=parsed,
        stdout=str(out / "stdout.txt"),
        log=str(logs),
        notes=[f"view {view}", f"staging {staging}"],
    )
    results.atomic_write_json(out / "manifest.json", manifest.to_json())
    if manifest.measured:
        say(f"run: measured on the phone: {manifest.bench['result']['fps']:.2f} FPS, "
            f"1% low {manifest.bench['result']['low1_fps']:.2f}")
    else:
        say(f"run: NOT measured: {manifest.reason}")
    return 0 if manifest.measured else 1


def command_run(args) -> int:
    try:
        scene = scene_catalog.find(ROOT, args.scene)
    except ValueError as error:
        say(f"run: {error}")
        return 2
    if scene.kind != "bench":
        say(f"run: {scene.id} is a {scene.kind} scene; the suite lane lands with H1's CI job")
        return 3
    if args.lane == "host":
        return _run_host(args, scene)
    return _run_device(args, scene)


# ------------------------------------------------------------------ compare


def command_compare(args) -> int:
    baseline = results.RunManifest.from_json(results.read_json(Path(args.baseline)))
    candidate = results.RunManifest.from_json(results.read_json(Path(args.candidate)))
    report = results.compare(baseline, candidate)
    if args.out:
        results.atomic_write_json(Path(args.out), report)
    if args.json:
        _print_json(report)
        return 0 if report["comparable"] else 1
    say(f"{report['baseline']} -> {report['candidate']} ({report['scene']})")
    if not report["comparable"]:
        for problem in report["problems"]:
            say(f"NOT AN A/B: {problem}")
    for name, values in report["metrics"].items():
        if name.startswith(("measure.frame.", "stage.", "result.fps", "result.low1_fps", "counts.")):
            percent = "" if values["percent"] is None else f" ({values['percent']:+.1f}%)"
            say(f"  {name:34} {values['baseline']:12.2f} -> {values['candidate']:12.2f}{percent}")
    return 0 if report["comparable"] else 1


# ------------------------------------------------------------------- report


def command_report(args) -> int:
    root = Path(args.runs).resolve()
    manifests = sorted(root.rglob("manifest.json"))
    if not manifests:
        say(f"report: no manifest.json under {root}")
        return 2
    rows = []
    for path in manifests:
        manifest = results.RunManifest.from_json(results.read_json(path))
        fps = manifest.bench.get("result", {}).get("fps") if manifest.bench.get("result") else None
        rows.append(
            f"| {manifest.label or '-'} | {manifest.lane} | {manifest.scene} | "
            f"{manifest.commit[:8]} | {manifest.backend} | "
            f"{'yes' if manifest.measured else 'no'} | "
            f"{f'{fps:.2f}' if fps is not None else '-'} | {path.parent.name} |"
        )
    markdown = "\n".join(
        [
            f"# Harness runs under {root}",
            "",
            f"{len(rows)} runs, written {results.utc_now()}.",
            "",
            "| label | lane | scene | build | backend | measured | FPS | folder |",
            "| --- | --- | --- | --- | --- | --- | ---: | --- |",
            *rows,
            "",
        ]
    )
    if args.out:
        Path(args.out).write_text(markdown, encoding="utf-8", newline="\n")
        say(f"report: {len(rows)} runs -> {args.out}")
    else:
        say(markdown)
    return 0


# ----------------------------------------------------------------------- ab


def command_ab(args) -> int:
    """Alternating repeated A/B of two engine argument sets on one APK.

    Each repeat runs the baseline side and the candidate side of the same
    scene, the order reversed on every other repeat so that heat or drift
    over the session falls on both sides alike; then the sides' medians are
    compared. Every run keeps its own manifest, logs and monitors.
    """
    if args.repeats < 1:
        say("ab: --repeats must be at least 1")
        return 2
    root = Path(args.out)
    root.mkdir(parents=True, exist_ok=True)
    sides = {"baseline": args.baseline_args, "candidate": args.candidate_args}
    order = ["baseline", "candidate"]
    for repeat in range(args.repeats):
        if repeat % 2 == 1:
            order.reverse()
        for side in order:
            run_args = copy.copy(args)
            run_args.out = str(root / f"{side}-{repeat + 1}")
            run_args.engine_args = sides[side]
            say(f"ab: {side} {repeat + 1} of {args.repeats}: {sides[side] or 'engine defaults'}")
            if command_run(run_args) != 0:
                say(f"ab: the {side} run did not measure; no A/B is claimed")
                return 1
    runs = {
        side: [
            results.RunManifest.from_json(
                results.read_json(root / f"{side}-{number + 1}" / "manifest.json")
            )
            for number in range(args.repeats)
        ]
        for side in sides
    }
    before = results.medians(runs["baseline"])
    after = results.medians(runs["candidate"])
    report = {
        "schema": "oa-harness.ab/1",
        "scene": args.scene,
        "repeats": args.repeats,
        "baseline_args": args.baseline_args,
        "candidate_args": args.candidate_args,
        "baseline": before,
        "candidate": after,
    }
    results.atomic_write_json(root / "ab.json", report)
    say(f"ab: {args.scene}, medians of {args.repeats} runs a side")
    for name in sorted(set(before) & set(after)):
        if not name.startswith(
            ("result.fps", "result.low1_fps", "measure.frame.p", "stage.")
        ):
            continue
        old, new = before[name], after[name]
        percent = f" ({(new / old - 1.0) * 100.0:+.1f}%)" if old else ""
        say(f"  {name:34} {old:12.2f} -> {new:12.2f}{percent}")
    return 0


# ----------------------------------------------------------------- diagnose


def diagnose_lines(
    manifest: results.RunManifest,
    monitors: dict | None,
    bench_text: str,
    baseline: results.RunManifest | None = None,
) -> list[str]:
    """What one run says, for reading a performance result fast.

    The verdict (measured or why not), the frame's percentiles, the heaviest
    stages, the device's thermal range, the engine's own count lines, and,
    given a baseline run, each metric's change with an A/B's refusal when the
    two are not an A/B.
    """
    lines = [
        f"{manifest.label or manifest.run_id}: {manifest.scene}, {manifest.lane}, "
        f"{manifest.commit[:8]}, {manifest.backend}"
    ]
    if manifest.measured:
        lines.append("  measured: yes")
    else:
        lines.append(f"  measured: NO - {manifest.reason or 'no reason recorded'}")
    bench = manifest.bench
    result = bench.get("result")
    if result:
        lines.append(
            f"  fps {result['fps']:.2f} (1% low {result['low1_fps']:.2f}), "
            f"{result['frames']} frames over {result['seconds']:.1f} s, {result['ticks']} ticks"
        )
    frame = bench.get("measures", {}).get("frame")
    if frame:
        lines.append(
            f"  frame ms: p50 {frame['p50']:.1f}  p95 {frame['p95']:.1f}  p99 {frame['p99']:.1f}  "
            f"max {frame['max']:.1f}"
        )
    stages = sorted(bench.get("stages", {}).items(), key=lambda entry: -entry[1])[:8]
    if stages:
        lines.append("  heaviest stages (ms):")
        for name, value in stages:
            lines.append(f"    {name:34} {value:9.2f}")
    counts = bench.get("counts") or {}
    if counts:
        lines.append(
            f"  counts: units {counts.get('units')} drawn {counts.get('drawn')} "
            f"vertices {counts.get('vertices')} models {counts.get('models')} "
            f"sprites {counts.get('sprites')} shadows {counts.get('shadows')}"
        )
    if monitors:
        temperature = monitors.get("temperature_c", {})
        busy_median = monitors.get("cpu_busy_percent", {}).get("median")
        busy_text = f"{busy_median:.1f}%" if busy_median is not None else "-"
        lines.append(
            f"  device: temperature {temperature.get('min')}-{temperature.get('max')} C, "
            f"thermal status {monitors.get('thermal_status_max')}, cpu busy median {busy_text}, "
            f"free memory at least {monitors.get('memory_available_kb_min')} kB"
        )
        if (monitors.get("thermal_status_max") or 0) >= 2:
            lines.append("  thermal status 2 or more: the numbers may be throttled")
    for line in bench_text.splitlines():
        if any(
            tag in line
            for tag in (
                "GROUND_INDEX",
                "GROUNDHOLD",
                "GROUND revisions",
                "ATLAS terrain_packs",
                "ATLAS packed by",
            )
        ):
            lines.append("  " + line.strip().removeprefix("bench: "))
    if baseline is not None:
        report = results.compare(baseline, manifest)
        if not report["comparable"]:
            lines.append("  not an A/B: " + "; ".join(report["problems"]))
        for name, values in report["metrics"].items():
            if not (
                name in ("result.fps", "result.low1_fps")
                or name.startswith(("measure.frame.", "stage."))
            ):
                continue
            percent = "" if values["percent"] is None else f" ({values['percent']:+.1f}%)"
            lines.append(
                f"  {name:34} {values['baseline']:9.2f} -> {values['candidate']:9.2f}{percent}"
            )
    return lines


def command_diagnose(args) -> int:
    folder = Path(args.run)
    manifest_path = folder / "manifest.json"
    if not manifest_path.is_file():
        say(f"diagnose: no manifest.json in {folder}")
        return 2
    manifest = results.RunManifest.from_json(results.read_json(manifest_path))
    monitors = None
    if (folder / "monitors.json").is_file():
        monitors = results.read_json(folder / "monitors.json")
    bench_text = ""
    if (folder / "bench.txt").is_file():
        bench_text = (folder / "bench.txt").read_text(encoding="utf-8", errors="replace")
    baseline = None
    if args.baseline:
        baseline_path = Path(args.baseline) / "manifest.json"
        if not baseline_path.is_file():
            say(f"diagnose: no manifest.json in {args.baseline}")
            return 2
        baseline = results.RunManifest.from_json(results.read_json(baseline_path))
    for line in diagnose_lines(manifest, monitors, bench_text, baseline):
        say(line)
    if args.out:
        Path(args.out).write_text(
            "\n".join(diagnose_lines(manifest, monitors, bench_text, baseline)) + "\n",
            encoding="utf-8",
            newline="\n",
        )
    return 0 if manifest.measured else 1


# --------------------------------------------------------------------- main


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="harness.py",
        description="Hybrid headless harness for TotalAnnihilationAndroid: repeatable host, "
        "device, emulator and ARM64 workloads with saved evidence.",
    )
    sub = parser.add_subparsers(dest="command", required=True)

    doctor = sub.add_parser("doctor", help="what this machine can run")
    doctor.add_argument("--game-dir", default="")
    doctor.add_argument("--serial", default=None)
    doctor.add_argument("--json", action="store_true")
    doctor.set_defaults(function=command_doctor)

    listing = sub.add_parser("list-scenes", help="the scenes the repository defines")
    listing.add_argument("--json", action="store_true")
    listing.set_defaults(function=command_list_scenes)

    prepare = sub.add_parser("prepare", help="record or download a build, never build")
    prepare.add_argument("--exe", default="")
    prepare.add_argument("--executable", default="open-annihilation.exe")
    prepare.add_argument("--commit", default="")
    prepare.add_argument("--download", type=int, default=0, help="a GitHub Actions run id")
    prepare.add_argument("--artifact", default="")
    prepare.add_argument("--repo", default="shietgrupe-cpu13/TotalAnnihilationAndroid")
    prepare.add_argument("--out", required=True)
    prepare.set_defaults(function=command_prepare)

    run = sub.add_parser("run", help="play a scene on a lane")
    run.add_argument("--lane", choices=("host", "device"), required=True)
    run.add_argument("--scene", required=True)
    run.add_argument("--exe", default="")
    run.add_argument("--commit", default="")
    run.add_argument("--game-dir", default="")
    run.add_argument("--serial", default=None)
    run.add_argument("--package", default="net.coreprime.totalannihilationandroid")
    run.add_argument("--install", default="", help="a signed APK to update-install first (data kept)")
    run.add_argument("--label", default="")
    run.add_argument("--runs", type=int, default=1)
    run.add_argument("--resolution", default="1280x720")
    run.add_argument("--preference", action="append", default=[], help="one more preferences line")
    run.add_argument(
        "--override",
        dest="view_overrides",
        action="append",
        default=[],
        help="key=value for the view file, e.g. measure_seconds=20",
    )
    run.add_argument("--windowed", dest="headless", action="store_false", help="a real window and GPU")
    run.set_defaults(headless=True)
    run.add_argument(
        "--gpu-presentation",
        action="store_true",
        help="experimental: present the turned view through the card even from GLES2",
    )
    run.add_argument(
        "--ground-holds-contained-views",
        action="store_true",
        help="experimental: hold the packed ground while the picture stays inside it",
    )
    run.add_argument(
        "--merge-planar-tiles",
        action="store_true",
        help="experimental: list a whole level terrain tile as one square at every distance",
    )
    run.add_argument(
        "--cache-ground-cells",
        action="store_true",
        help="experimental: list a ground cell from its earlier triangles while the source is unchanged",
    )
    run.add_argument(
        "--cache-ground-cuts",
        action="store_true",
        help="experimental: cut a ground cell from the cut it kept for the plots while cell and plots are unchanged",
    )
    run.add_argument(
        "--draw-threads",
        type=int,
        default=0,
        help="engine --draw-threads: drawing threads, 0 for the engine's own choice",
    )
    run.add_argument(
        "--engine-args",
        default="",
        help="extra engine arguments, quoted as a shell would, e.g. \"--no-cache-ground-cuts\"",
    )
    run.add_argument("--timeout", type=float, default=1800)
    run.add_argument("--out", required=True)
    run.set_defaults(function=command_run)

    ab = sub.add_parser(
        "ab",
        parents=[run],
        add_help=False,
        help="alternating repeated A/B of two engine argument sets on one APK",
    )
    ab.add_argument("--baseline-args", default="", help="engine arguments of the baseline side")
    ab.add_argument("--candidate-args", default="", help="engine arguments of the candidate side")
    ab.add_argument("--repeats", type=int, default=2, help="how many runs of each side")
    ab.set_defaults(function=command_ab)

    compare = sub.add_parser("compare", help="baseline against candidate")
    compare.add_argument("--baseline", required=True)
    compare.add_argument("--candidate", required=True)
    compare.add_argument("--out", default="")
    compare.add_argument("--json", action="store_true")
    compare.set_defaults(function=command_compare)

    report = sub.add_parser("report", help="Markdown of the runs under a directory")
    report.add_argument("--runs", required=True)
    report.add_argument("--out", default="")
    report.set_defaults(function=command_report)

    diagnose = sub.add_parser("diagnose", help="what one run says, for reading a result fast")
    diagnose.add_argument("--run", required=True, help="a run's folder")
    diagnose.add_argument("--baseline", default="", help="another run's folder to compare with")
    diagnose.add_argument("--out", default="")
    diagnose.set_defaults(function=command_diagnose)
    return parser


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    try:
        return args.function(args)
    except KeyboardInterrupt:
        return 130


if __name__ == "__main__":
    sys.exit(main())

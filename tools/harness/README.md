# The harness

`harness.py` is the PC-side orchestrator of the hybrid headless harness
described in `HEADLESS_HARNESS.md`. It never compiles the project: GitHub
Actions builds and tests, this CLI retrieves artifacts, plays scenes where a
lane exists and keeps every result as evidence.

```sh
python tools/harness/harness.py doctor
python tools/harness/harness.py list-scenes
python tools/harness/harness.py prepare --download <run-id> --artifact harness-linux-host --commit <sha> --out E:\Harness\builds\<sha>
python tools/harness/harness.py run --lane device --serial <serial> --scene turning --install app-debug.apk --gpu-presentation --out E:\TALogs\workspace\runs\<id>
python tools/harness/harness.py ab --lane device --serial <serial> --scene turning --install app-debug.apk --gpu-presentation --baseline-args "--no-cache-ground-cuts" --candidate-args "" --repeats 2 --out E:\TALogs\workspace\runs\<id>
python tools/harness/harness.py compare --baseline runs\a\run-1\manifest.json --candidate runs\b\run-1\manifest.json
python tools/harness/harness.py diagnose --run E:\TALogs\workspace\runs\<id> --baseline E:\TALogs\workspace\runs\<other>
python tools/harness/harness.py report --runs E:\TALogs\workspace\runs
```

## Lanes

- `host`: a desktop executable, headless on SDL's dummy drivers by default
  (a processor-side render benchmark), or `--windowed` for a real GPU. A PC
  number never stands in for the phone's.
- `device`: the Poco X7 Pro over ADB. It is the only authority for mobile FPS;
  it needs the app's debug-only scripted benchmark entry.

## What a run keeps

`run-N/manifest.json` (schema `oa-harness.run/1`): the build's commit and
executable SHA-256, the lane, scene, command and environment, the frame and
stage times, the exact `world` digest and `cpu_image_sha256`, and whether it
measured with the reason when it did not. Beside it: `stdout.txt`, `log.txt`, `bench.txt` and `monitors.json` (the
device's temperature, thermal status, CPU share, frequencies and free memory
while it played, when the device offers them). `summary.json` indexes the
runs of one invocation. An `ab` invocation writes each side's run folders and
`ab.json` with the sides' medians.

`compare` refuses an A/B whose scenes, resolutions, backends or exact digests
differ, so an optimization is never credited from a run of another picture.

## Tests

The harness's own unit tests need no build and no device:

```sh
python -m unittest discover -s tools/harness/tests
```

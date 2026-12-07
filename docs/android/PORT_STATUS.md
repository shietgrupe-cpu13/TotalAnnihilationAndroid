# Android port status

**Verified progress: 51%.** This estimate assigns 3% to repository setup, 20%
to the first engine-backed APK, 15% to game-file import, 25% to the real
interface and skirmish gameplay, 15% to touch/render/lifecycle/audio, 10% to
reproducible Actions artifacts, and 12% to runtime/device validation and
release preparation. The diagnostics-enabled ARM64 APK and its Java regression tests pass on Actions, and the latest device capture reaches SDL's graphics renderer. Crash recovery and gameplay still need verification.

## Verified

- Fork: [`shietgrupe-cpu13/TotalAnnihilationAndroid`](https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid), forked from `open-annihilation/open-annihilation`.
- Development branch: `android-development`; current working branch: `feature/android-game-import`.
- E: drive checkout: `E:\Projects\TAAndroid-android-importer`. `origin` is the fork and `upstream` is Open Annihilation.
- The complete development specification has been read. The architecture audit and fork/branch comparison are recorded beside this file.
- A previous GitHub Actions build linked the real `oa-game` engine into an ARM64 `app-debug.apk` at source `bf2f3bd4b9d502cedce048bf0b8af090c6095606` (run [47673798799](https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/actions/runs/47673798799)). This did not verify that it runs on a phone; the user reported a startup crash.
- Desktop game-file importer compatibility passed against the local game installation: `app-game-files-import-data` (1/1). The Android SAF importer is implemented but has not been verified on a device.
- Android diagnostics now install from `Application.attachBaseContext`, capture Java failures and app-UID logcat, detect a stalled main thread, retain separate bounded sessions, and recover `ApplicationExitInfo` traces at the next start. Documents export and internal fallback are implemented.
- Share Diagnostics ZIP, Copy Logs and Clear Logs are reachable from the existing native Game files screen on first run and in Game files management.
- Focused host regression test `ui-game-files` passed (1/1) after adding diagnostics controls to first-run and management layouts.
- Diagnostics commit `21e496898e065af52e8476a346aa738de60ce727` built successfully on Actions run [47737700340](https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/actions/runs/47737700340). `:app:testDebugUnitTest` and `:app:assembleDebug` passed. The APK contains `libmain.so`, `libSDL3.so`, and `libc++_shared.so` under `arm64-v8a`; SHA-256: `FE1750DAEDC258296DB7D2D45A1D2DD6EAA5D764B163C9E1934956EE77C5F064`.
- User-provided `TALogs` from Xiaomi Android 16 API 36 confirms `Application.attachBaseContext` diagnostics, SDL3 and `libmain.so` loading, video/audio initialization, and OpenGL ES renderer initialization. SDL then reports `Finished main function`; the activity closes without a Java exception, native fatal signal, or ANR in the provided capture. The capture does not establish why the engine returned or whether the user closed the app.

## Not yet verified

- Startup diagnostics have now been exercised on an Android device, but persistence after a crash before the native launcher appears remains unverified. The log capture did not include the engine's own file log, so the clean SDL exit has no identified cause.
- Android SAF import, skirmish gameplay, touch controls, rendered game screens, audible game output, lifecycle recovery, save/load, and Poco X7 Pro performance have not been device-tested.
- A broader local host `oa-game` build stopped when MSVC ran out of heap compiling unrelated simulation sources; the focused Game files UI build and test passed.

Next milestone: determine whether the recorded exit was user-initiated, capture the engine's native file log if it exits on its own, then validate document-picker import and a real skirmish on the device.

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
- The startup-outcome diagnostics commit `39d36bc2` built successfully on Actions run [47750184195](https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/actions/runs/47750184195). `:app:testDebugUnitTest` and `:app:assembleDebug` passed; the APK contains `libmain.so`, `libSDL3.so`, and `libc++_shared.so` under `arm64-v8a`, SHA-256 `F20D46899DCBE903310E1496AAA69D321074E2826FD7EE09CC4CF18E81CF8ACB`. After the 0/1247 first-run ccache seed in run `47746637035`, this run restored a 1.8 GB ccache archive and Gradle dependency/build caches, hit 1245/1247 native compilations, and completed the Gradle test/build command in 47 seconds (14m3s in the uncached run). This demonstrates the cache is effective.
- CI debug APKs cannot update the existing 2026-12-07 nightly install: each hosted run's default debug signing certificate differs from the nightly certificate, and Android rejects the in-place update. The nightly asset was left unchanged; replacement needs a persistent signing identity or a separate install identity.
- Commit `39d36bc2` adds Android logcat messages for the setup/Game files screen result, unresolved game-directory path, fatal startup error text, and final native exit status. This instrumentation has compiled into the APK but has not yet been exercised on the device.
- User-provided `TALogs` from Xiaomi Android 16 API 36 confirms `Application.attachBaseContext` diagnostics, SDL3 and `libmain.so` loading, video/audio initialization, and OpenGL ES renderer initialization. The 2026-12-07 12:25 capture shows `SDL_main` finishing, followed by activity close; a relaunch in the same process reports `SDL main() finished`, and a later process repeats the native startup and clean return. The diagnostics recovered exit reason 1 (`REASON_EXIT_SELF`); another session reported reason 13 (`REASON_OTHER` on Android 16). Neither capture contains a Java exception, native fatal signal, or ANR. Android defines these reasons as normal self-exit and other/non-actionable exit respectively ([ApplicationExitInfo](https://developer.android.com/reference/android/app/ApplicationExitInfo)). These logs establish a clean native return but do not identify its C++ branch; the native engine log and complete recovered exit trace were not included.

## Not yet verified

- Startup diagnostics have now been exercised on an Android device, but persistence after a crash before the native launcher appears remains unverified. The latest `TALogs` files were uploaded after the engine-file-logging build, but contain only logcat and events exports, not the native engine log or complete recovered exit trace. The exact installed APK is also not identified in the logs. Share the Diagnostics ZIP from a run of the current APK to capture the native return path.
- Android SAF import, skirmish gameplay, touch controls, rendered game screens, audible game output, lifecycle recovery, save/load, and Poco X7 Pro performance have not been device-tested.
- A broader local host `oa-game` build stopped when MSVC ran out of heap compiling unrelated simulation sources; the focused Game files UI build and test passed.

Next milestone: determine whether the recorded exit was user-initiated, capture the engine's native file log if it exits on its own, then validate document-picker import and a real skirmish on the device.

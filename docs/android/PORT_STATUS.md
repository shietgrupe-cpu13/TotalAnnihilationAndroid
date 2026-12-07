# Android port status

**Verified progress: 49%.** This estimate assigns 3% to repository setup, 20%
to the first engine-backed APK, 15% to game-file import, 25% to the real
interface and skirmish gameplay, 15% to touch/render/lifecycle/audio, 10% to
reproducible Actions artifacts, and 12% to runtime/device validation and
release preparation. The 49% reflects the earlier successful engine APK build
and current code/tests; the diagnostics APK and crash-persistence device check
are still pending.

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

## Not yet verified

- The diagnostics-enabled ARM64 APK has not yet been built by Actions.
- Startup diagnostics have not been exercised on an Android device. ADB currently lists no connected device; persistence after a crash before the native launcher appears therefore remains unverified.
- Android SAF import, skirmish gameplay, touch controls, rendering, audio, lifecycle, save/load, and Poco X7 Pro performance have not been device-tested.
- A broader local host `oa-game` build stopped when MSVC ran out of heap compiling unrelated simulation sources; the focused Game files UI build and test passed.

Next milestone: build and install the diagnostics-enabled ARM64 APK, share its session ZIP after reproducing the startup crash, and verify the pre-launch crash trace survives the next app start.

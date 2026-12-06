# Android port status

**Verified progress: 3%.** The measure assigns 3% to repository setup, 20% to
the first engine-backed APK, 15% to functional game-file import, 25% to the
real interface and skirmish gameplay, 15% to touch/render/lifecycle/audio,
10% to reproducible GitHub Actions artifacts, and 12% to runtime and device
validation and release preparation.

## Verified

- The public fork exists at
  [`shietgrupe-cpu13/TotalAnnihilationAndroid`](https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid).
- It is a fork of `open-annihilation/open-annihilation`.
- `android-development` exists on the fork at
  `0814f215809df974ebfd62c99a4029e45a4b781f`, matching upstream `main`.
- The E: drive checkout is at `E:\Projects\TotalAnnihilationAndroid`; `origin`
  points to the fork and `upstream` points to Open Annihilation.
- The complete development specification has been read. The architecture
  audit and requested fork/branch comparison are recorded beside this file.
- `D:\Games\Total Annihilation` exists and contains `totala1.hpi`,
  `rev31.gp3`, the base HPI archives, Tactics HPI archives, and CCX archives.
  The upstream importer has not run against it yet.
- An Android Gradle shell and ARM64-only CMake configuration now target the
  existing engine sources. Actions fetches the pinned SDL 3.4.16 Android AAR
  by checksum. This work earns no APK credit until the native build succeeds
  and the app launches.

## Not yet verified

- The Android Gradle/CMake path has not completed a native build.
- No APK exists and no device launch has been verified; the first milestone
  is incomplete.
- No Android document-picker import, launch, skirmish, touch, lifecycle,
  audio, save/load or device test has run.
- The new GitHub Actions workflow has not run and no downloadable artifact
  exists yet.

Next milestone: build and install an ARM64 APK that launches the actual
`oa-game` engine, then test its real game-file screen and SAF import path.

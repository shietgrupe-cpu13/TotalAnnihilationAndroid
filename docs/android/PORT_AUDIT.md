# Android port audit

Baseline: upstream `main` commit `0814f215809df974ebfd62c99a4029e45a4b781f`
(Open Annihilation 0.9.5).

## Existing pieces to reuse

- The current tree has no `platforms/android` project or Android workflow. The
  engine is C++20, SDL3 and CMake; desktop CI is in `.github/workflows/build.yml`.
- `platforms/ios` is the closest platform wrapper. It sets platform
  capabilities before adding the engine, then registers a platform extension.
  Its Apple picker code cannot be reused, but its integration boundary can.
- Touch gestures, phone/tablet layouts, controls, game-file screen, scan plan,
  staged copy, validation and recovery are shared engine code. Android should
  supply `PlatformHooks` and `GameFilesHooks`, not another launcher or importer.
- The platform layer already has Android branches for trash behavior and
  screen-reader capability detection. This is not a complete Android app port.
- The existing build pins SDL 3.4.16 in `tools/bootstrap_sdl.py`; the iOS
  wrapper also builds that pin. Keep it aligned with upstream.

## Native build and packaging gaps

- Root CMake creates `oa-game` as an executable. SDL's Android activity loads
  the app's native entry library, so the Android build needs the real `oa-game`
  sources in the shared library named `main`.
- Android needs a Gradle application, SDL activity, manifest, app resources,
  Android toolchain configuration and ARM64 packaging. None exists in this tree.
- Root CMake stages fonts, registries and extension files beside the executable.
  Android's APK stores native libraries and app assets differently; package the
  real engine's data files as app assets and put runtime-readable copies in app
  private storage before the engine starts.
- `cmake/OaTextFonts.cmake` requires the upstream fonts and a target-architecture
  FreeType. HarfBuzz is optional upstream; the Android build should include the
  pinned shaping library before claiming equivalent language support.
- `cmake/OaAccessKit.cmake` currently compiles the screen-reader bridge out on
  Android. This is a platform gap to revisit after the first engine build.

## Import, input and lifecycle

- `GameFilesHooks` already defines asynchronous picking, listing, file copying,
  free-space reporting, background time and backup handling. Android's Storage
  Access Framework must bridge document/tree URIs into those existing hooks;
  broad storage permission is unnecessary.
- The importer copies to a staging directory, checks the staged game with the
  production installation checker, and commits it only after that check passes.
  Its synthetic tests cover search, plan, stop, resume and recovery.
- The iOS wrapper enables touch-first behavior and native-density windows.
  Shared controls already handle safe areas and phone/tablet layouts. Android
  still needs landscape, system-bar insets, Back-button mapping, multi-pointer
  validation, pause/resume and audio restoration.
- The shared engine has lifecycle and away-pause checks. They do not establish
  behavior on Android hardware; an emulator and a real device remain necessary.

## Build and verification direction

- Add a single `arm64-v8a` GitHub Actions lane using pinned SDK/NDK/Gradle,
  Gradle and native build caches, a real `oa-game` link, APK inspection and an
  uploaded debug APK artifact. Do not pass local game files into the workflow.
- Keep the existing upstream CMake/desktop checks intact. Use the shared
  importer and touch checks where they answer a question; add Android-specific
  package, ABI, launch, picker, lifecycle and install checks where they do not.
- The local game path exists and contains `totala1.hpi`, `rev31.gp3`, base HPI
  archives, Battle Tactics archives and Core Contingency CCX archives. The
  actual importer has not yet validated the installation, so its exact
  compatibility and recognized content remain unconfirmed.

## Decisions still open

- Verify Android's current SDK/target and 16 KB page-size requirements when
  pinning the toolchain.
- Build and package SDL, FreeType and HarfBuzz for Android ARM64 without
  changing the desktop or iOS dependency paths.
- Implement the SAF bridge using platform APIs, persist only permissions needed
  to resume an import, and retain the import core's copy/check/commit flow.
- Run the actual app on an emulator and the Poco X7 Pro if `adb` reports it
  connected. Compilation alone is not gameplay validation.

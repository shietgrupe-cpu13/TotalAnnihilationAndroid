# TotalAnnihilationAndroid â€” progress

Last updated: 2026-12-09 (Asia/Manila)
Repository: https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid
Upstream: https://github.com/open-annihilation/open-annihilation
Branch: `android-development`
Android package: `net.coreprime.totalannihilationandroid`
Native library: `libmain.so` on Android (CMake target `oa-game`, `OUTPUT_NAME main`)

## Objective

A stable Android port of Open Annihilation with a minimal, independently
recoverable launcher in front of the untouched in-game experience:
original settings, game library, mods, maps, languages, save/load and
gameplay/multiplayer all stay inside the game.

## Delivery rule (standing instruction)

Whenever a completed APK build is ready for device testing, always
publish it to a nightly pre-release and give the user the direct APK
link â€” never leave a testable build only as a CI artifact. Each nightly
states its source commit, CI run, and SHA-256.

### Signing: persistent key, update-in-place (standing instruction)

- The user installs nightlies as in-place updates; uninstall/reinstall
  on every build is not acceptable.
- Cause: `build.gradle` declares no `signingConfig`, so each CI run
  uses a fresh ephemeral debug key and Android rejects the next APK as
  a signature mismatch.
- Correction implemented and verified with TA01 (published
  2026-12-08): every nightly is
  signed with the stable device-test key already held in the
  `OA_ANDROID_DEVICE_*` GitHub secrets (the same key the
  `feature/android-game-import` branch uses) â€” never committed to the
  repository. The workflow decodes it to the runner temp dir,
  `build.gradle` signs the debug build with it when present (local
  fallback: per-machine debug key), and `versionCode` follows the CI
  run number so updates always move forward. TA01's
  signing-certificate SHA-256 fingerprint is
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (subject `CN=Total Annihilation Android Device Test,
  OU=Development, O=Open Annihilation, C=US`); every later nightly
  must present the identical fingerprint.
- One-time cost: the first persistently-signed nightly needs a single
  uninstall of the current ephemeral-signed build; after that, every
  nightly updates in place, preserving app data, preferences and saves.
- Verify before publishing: confirm the signing-certificate SHA-256
  fingerprint is identical across consecutive nightlies and record it
  in the release notes. Before TA01, nightly notes said to uninstall
  the previous build first; from TA01 on, only the one-time
  switch-over uninstall is needed.

### Release APK name: `TA##.apk`

- Every nightly APK asset is named `TA##.apk` (never the generic
  `app-debug.apk`): `##` is a simple sequential test-build counter
  for published nightlies â€” `TA01.apk`, `TA02.apk`, â€¦ zero-padded to
  at least two digits (`TA100.apk` after `TA99.apk`).
- The counter starts at `TA01` with the first persistently-signed
  build and increases by one per published nightly. It is the
  user-facing test sequence, independent of the CI run number /
  `TA_BUILD_NUMBER` shown in the launcher (both are still recorded in
  the release notes for traceability). CI-only or failed runs do not
  consume a number, and the earlier `app-debug.apk` nightlies do not
  count.
- Counter: last published `TA##` is `TA17` â€” the next nightly is
  `TA18.apk`. Update this line after every published nightly.
- TA01 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta01`, source commit
  `fea0f96270931e0f3f44024ed9e420ac62b162da`, CI run 47867574885,
  asset `TA01.apk`, SHA-256
  `7ACF03EE247D8292D005A972C78846CEA4040C917FC630F1DF87B85DA218C23A`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`.
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta01/TA01.apk
- TA02 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta02`, source commit
  `d902a0e4636e7089bbf58a9f9726404e6f949e08`, CI run 47960101739,
  asset `TA02.apk` (versionCode 29), SHA-256
  `0589F5B3A4E33348206DA51D2832D38F2BB865B8F4CFCCEB809F22D8FD446FEF`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical to TA01 with apksigner; installs over TA01).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta02/TA02.apk
- TA03 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta03`, source commit
  `9d1dc2ba315fe5f14142a056bc53c066948f51db`, CI run 47974048483,
  asset `TA03.apk` (versionCode 30), SHA-256
  `1AE8E6AA19BB9956C57C386E07D993ABE6879C8B8861ECA8FAE7E77365CC2044`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA02).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta03/TA03.apk
- TA04 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta04`, source commit
  `2688c881d7124f54e71b7dd96c9cef18c1f49c0a`, CI run 47978482205,
  asset `TA04.apk` (versionCode 32), SHA-256
  `782538E847FBB0AD49DC3A3918AF268C7501BBA528957892276777A4CDD0AC3B`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA03).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta04/TA04.apk
- TA05 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta05`, source commit
  `7bb0d9aa20e25214f8937e598862ef84b48ec3c3`, CI run 47978851074,
  asset `TA05.apk` (versionCode 33), SHA-256
  `94C3B8F7382A06460E82F0C8FC0D2C914AFD259F597BD381EAF9EB2902F0907F`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA04).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta05/TA05.apk
- TA06 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta06`, source commit
  `fab5bec3ecd619797c74ebb484d87eea05aa3cf4`, CI run 47988911985
  attempt 2 (attempt 1 failed on Maven Central HTTP 429 during
  dependency resolution, unrelated; re-run passed),
  asset `TA06.apk` (versionCode 34), SHA-256
  `821A542CD1B9275300A3A351E60322A4556045F618AA16C6B8A8C935110A02E9`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA05).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta06/TA06.apk
- TA07 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta07`, source commit
  `1de2d00e079c16152abffc8d73e520a05e12084f`, CI run 47996019151,
  asset `TA07.apk` (versionCode 35), SHA-256
  `D323406DD6B9DC3DE38973DA7120EE631D4BE15D472140AFBE935C573014294A`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA06).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta07/TA07.apk
- TA08 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta08`, source commit
  `b9beb479c8e44b713dd24337c2c7ef15420a1be2`, CI run 48007821970,
  asset `TA08.apk` (versionCode 36), SHA-256
  `82DC581B6AE93E3CCDF0C61427C860263175103086F0F3AD324CAB24BA3CE660`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA07).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta08/TA08.apk
- TA09 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta09`, source commit
  `51e5fc45e455423343b2bfbf5d44123672914e13`, CI run 48012511284,
  asset `TA09.apk` (versionCode 38), SHA-256
  `FCE53D38DFF5BC93F0675BE8DCADF9E5F9CE7C56BDA8DE419E448FC8B913326D`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA08).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta09/TA09.apk
- TA10 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta10`, source commit
  `c3770cb4521ef446a09958a6cae4e165d1beae79`, CI run 48021934965,
  asset `TA10.apk` (versionCode 39), SHA-256
  `4841A03FB0305CBDE5B6AF2F7711D15A5BA5B970A13256694409646A5DEB136F`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA09).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta10/TA10.apk
- TA11 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta11`, source commit
  `a8f0245a6ff57d1f6064d4f5fc239f2122933390` (includes the TA11 code
  `790066f2`), CI run 48040566166, asset `TA11.apk` (versionCode 41),
  SHA-256
  `220E8AEE01C974BF5C6BC1ACD7982FEC8F7453526FE9B8C4561EC2B1220DD6BD`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA10).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta11/TA11.apk
- TA12 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta12`, source commit
  `77e41322bce6b8a2fc6df295e871f2497efa44e2`, CI run 48049179437,
  asset `TA12.apk` (versionCode 44), SHA-256
  `7A50083FEE93A7E0B01FC5002EA88B74D78252A499A0489F34F91618258578CF`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA11).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta12/TA12.apk
- TA13 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta13`, source commit
  `d33b3bbbd1890874ee808d96716854590366bdcc`, CI run 48060635831,
  asset `TA13.apk` (versionCode 45), SHA-256
  `1730E421DC791FDF0D4DC1744E12E0B875F47C900F95BBC555804BF760BCB0F9`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA12).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta13/TA13.apk
- TA14 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta14`, source commit
  `563b04b78814d7c82656cd6f8e7c7672931b822d`, CI run 48067899594,
  asset `TA14.apk` (versionCode 46), SHA-256
  `FC95A9DE4B0E9049C7253B90A1091198B034E3EEE2298402530C12363BEBCCC2`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA13).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta14/TA14.apk
- TA15 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta15`, source commit
  `d8792a76450bedb2c6205ec4810462d4eefd4497` (includes `6151bc98`),
  CI run 48079496525, asset `TA15.apk` (versionCode 48), SHA-256
  `A033914305D809E1EF71A5C4B27DA8EA75E4E8F94F014C277D4888B5B758338B`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA14).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta15/TA15.apk
- TA16 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta16`, source commit
  `788668d3a492b6097ba07184d176fa1da8df7be3`, CI run 48085998918,
  asset `TA16.apk` (versionCode 49), SHA-256
  `96888C009FED454AF7A4719CD061ECE1CA08190B110AD6D90A68BC3EDF661DE5`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA15).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta16/TA16.apk
- TA17 published 2026-12-08 (Manila): pre-release
  `android-nightly-2026.12.08-ta17`, source commit
  `6a46e28a9ff3953acf1b959840a236b7d09c921b`, CI run 48092190934,
  asset `TA17.apk` (versionCode 50), SHA-256
  `20161020D09E66F594A17D26ABA9A488D4C3272889E431DF00271E071C1F416A`,
  signing-certificate SHA-256
  `61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`
  (verified identical with apksigner; installs over TA16).
  Direct APK:
  https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/releases/download/android-nightly-2026.12.08-ta17/TA17.apk
- The release title/notes keep the source commit, CI run link,
  signing-certificate fingerprint and SHA-256 alongside the file name,
  so the user can tell exactly which test build they installed.

### Log source: Google Drive "TALogs" (standing instruction)

- When the user says to fetch/check logs, TALogs means the diagnostics
  ZIP(s) on the user's Google Drive (the "TALogs" uploads) â€” that is
  the canonical source. Do not expect a local TALogs folder on `E:\`
  (none exists) and do not treat `adb` as the primary source unless a
  device is actually attached.
- Download the ZIP to `E:\Temp`, extract, and inspect `report.txt`,
  `perf.log`, `native-log.txt`, `logcat.txt` and `game-session.log`;
  record which TALogs file/build (from `report.txt`) was analyzed.
- The Drive link must be shared as "anyone with the link": an earlier
  attempt returned a Drive sign-in page (401) instead of the ZIP. If a
  fetch returns an HTML sign-in page, say so and ask the user to fix
  the sharing or attach the file directly â€” never claim logs were
  checked when the download failed.
- Working fetch method on this PC: rclone (`gdrive:` remote,
  `E:\Tools\rclone\rclone-v1.76.0-windows-amd64\rclone.exe`) â€” list
  `gdrive:TALogs` with `lsjson`/`lsl`, then `copyto` the newest
  "Total Annihilation Android diagnostics" ZIP to `E:\Temp` (the
  three uploads share one name; verify by size/modtime). Public-link
  downloads still return the sign-in page.

### Compaction checkpoint â€” 12:45 AM Asia/Manila (standing instruction)

- At 12:45 AM Asia/Manila, compact. Before compacting, ensure this
  file's checkpoint below is current and pushed to GitHub
  (`android-development`) so the work resumes cleanly afterwards.
- Checkpoint 2026-12-08 ~00:52 Manila: TA01 published and verified.
  CI run 47867574885 for `fea0f962` succeeded (launcher unit tests +
  ARM64 build + persistent-signing restore); artifact downloaded to
  `E:\Temp`, SHA-256
  `7ACF03EE247D8292D005A972C78846CEA4040C917FC630F1DF87B85DA218C23A`
  matches the uploaded release asset digest, and the APK certificate
  is the persistent device-test key (SHA-256 fingerprint starting
  `61:DF:DC:34:â€¦:76:18:D6`, subject `CN=Total Annihilation Android
  Device Testâ€¦`) â€” not an ephemeral debug key. Published as
  pre-release `android-nightly-2026.12.08-ta01` with asset
  `TA01.apk`; the `TA##` counter now stands at TA01, next is TA02.
- Checkpoint 2026-12-08 ~09:10 Manila: TA01 TALogs analyzed (details
  under FPS diagnostics below). Headline correction: the engine
  rendered ~9â€“17 FPS in the match, not the flat 119 FPS `perf.log`
  showed â€” the Java recorder measured vsync cadence, not presented
  frames. Tick (~0.5 ms) and draw (~11â€“18 ms) are cheap; the present
  path (whole-world texture upload + swap) dominates and tracks
  construction activity. TA02 uploads only changed world bands,
  splits `upload_ms`/`present_phase_ms` in the frame stats, and
  makes the Java recorder PSS-only.
- Checkpoint 2026-12-08 ~09:28 Manila: TA02 published and verified.
  CI run 47960101739 for `d902a0e4` succeeded; artifact SHA-256
  `0589F5B3â€¦446FEF` matches the release asset digest; apksigner
  confirms the identical persistent certificate as TA01
  (versionCode 29), so it installs over TA01 in place. Published as
  pre-release `android-nightly-2026.12.08-ta02` with asset
  `TA02.apk`; the `TA##` counter now stands at TA02, next is TA03.
- Checkpoint 2026-12-08 ~11:42 Manila: TA04 published and verified.
  CI run 47978482205 for `2688c881` succeeded (16m11s); artifact
  SHA-256 `782538E8â€¦AC3B` matches the release asset digest;
  apksigner confirms the identical persistent certificate
  (versionCode 32), so it installs over TA03 in place. Published
  as pre-release `android-nightly-2026.12.08-ta04` with asset
  `TA04.apk`; the counter now stands at TA04, next is TA05.
  ccache note: TA04 restored the populated cache but scored
  0/2492 hits â€” its commit touched `runtime.hpp`, invalidating
  nearly every TU; the cache it saved should serve TA05 (one
  .cpp changed) properly. TA05 correction commit `7bb0d9aa`
  (Android direct-LINEAR, no prescale) is already pushed and
  building (run 47978851074); publish it as TA05 after TA04
  device validation, then A/B on identical protocol/zoom.
- Checkpoint 2026-12-08 ~12:01 Manila: TA05 published and verified.
  CI run 47978851074 for `7bb0d9aa` succeeded; artifact SHA-256
  `94C3B8F7â€¦0907F` matches the release asset digest; apksigner
  confirms the identical persistent certificate (versionCode 33),
  so it installs over TA04 in place. Published as pre-release
  `android-nightly-2026.12.08-ta05` with asset `TA05.apk`; the
  counter now stands at TA05, next is TA06. ccache follow-up:
  TA05 restored the TA04-saved cache but still scored 0 hits
  (cumulative 0/3738) despite only one .cpp changing â€” hash-input
  variance per run is suspected (no git-sha compile define found
  in CMake); investigate separately, builds still ~16â€“18 min.
  Awaiting TA05 TALogs on the identical protocol/zoom vs TA04.
- Checkpoint 2026-12-08 ~13:58 Manila: TA07 published and verified.
  CI run 47996019151 for `1de2d00e` succeeded; artifact SHA-256
  `D323406Dâ€¦294A` matches the release asset digest; apksigner
  confirms the identical persistent certificate (versionCode 35),
  so it installs over TA06 in place. Published as pre-release
  `android-nightly-2026.12.08-ta07` with asset `TA07.apk`; the
  counter now stands at TA07, next is TA08. TA06 TALogs (analyzed
  this push cycle) confirmed `ffx_ms` as the zoomed-in
  construction/D-gun cost (75.5 ms mean, 124 ms worst); TA07
  skips the readback distortion pass on Android when effect
  bounds exceed 1/8 of the battlefield. TA07 TALogs analyzed
  (next bullet): construction present 132â†’99 ms, ffx 75.5â†’58.3 ms
  mean, FPS 7.0â†’9.4 vs TA06 (directional, shorter session) â€”
  first measured construction improvement; worst zoomed-in
  seconds still spike 106â€“127 ms (readback sync wait at small
  bounds). TA08 (in this push) extends the light fallback to
  zoom â‰¥ 2.0 on Android. Overview fbuild/fstage regime
  (~120 ms at zoom 0.43 in TA06) follows after TA08 TALogs.
- Checkpoint 2026-12-08 ~15:31 Manila: TA08 published and verified.
  CI run 48007821970 for `b9beb479` succeeded (22m11s); artifact
  SHA-256 `82DC581Bâ€¦CE660` matches the release asset digest;
  apksigner confirms the identical persistent certificate
  (versionCode 36), so it installs over TA07 in place. Published
  as pre-release `android-nightly-2026.12.08-ta08` with asset
  `TA08.apk`; the counter now stands at TA08, next is TA09.
  Awaiting TA08 TALogs on the identical protocol (zoomed-in
  D-gun/construction): compare worst `ffx_ms` at zoom100 â‰¥200
  against TA07's 106â€“127 ms spikes, and construction FPS.
- Checkpoint 2026-12-08 ~15:50 Manila: TA09 governor build
  (CI run 48012190522) superseded before publication by the
  bulk fix in this push â€” Android skips the CPU effects pass
  outright (`ffx_ms` should go to ~0; effect sprites/stages
  still draw). The bulk build publishes as TA09 (next counter;
  governor consumes no number). Awaiting its CI, then TA09
  TALogs on the identical zoomed-in protocol: compare worst
  `ffx_ms` (TA08: 98.8 ms) and construction FPS, and whether
  losing CPU lights/distortion on Android is visually OK.
- Research 2026-12-08: "Can BAR be ported to Android?" added to
  `research.md`. Verdict: not practical near-term â€” hard GL 4.3+
  compat requirement (Android has GLES 3.x only; proven route is
  Mesa Zink translation, which on Mali/PanVK is experimental and
  feature-capped ~GL 3.1), lockstep determinism now solved
  upstream for ARM64 (streflop NEON, PR #2819) but still needs
  Bionic/libm parity certification on Android, plus lobby/input/
  perf mountains (BAR min spec: GTX 960, 12 GB RAM, CPU-bound).
  Revisit only if upstream ships a native Vulkan renderer or
  Zink-on-Mali matures. OA remains the TA-on-phone vehicle.
  TA08 TALogs analyzed (FPS section): worst ffx 126.6â†’98.8 ms
  but light-pass composition itself is ~94 ms at sustained
  zoomâ‰ˆ3.3 construction. TA09 (in this push) adds an Android
  governor: effects passes over 40 ms skip the next 30 frames.
  Awaiting TA09 TALogs on the identical zoomed-in protocol.
  TA09 TALogs analyzed (FPS section): ffx â‰ˆ0 all session,
  construction 17.1 FPS â€” bulk skip validated. TA10 (in this
  push) culls sub-pixel sprite/square emits and far-zoom water
  moved-art appends on Android for the overview regime.
- Checkpoint 2026-12-08 ~16:06 Manila: TA09 (bulk skip) published
  and verified. CI run 48012511284 for `51e5fc45` succeeded
  (23m55s; the governor run 48012190522 was cancelled before
  publication and consumed no counter). Artifact SHA-256
  `FCE53D38â€¦13326D` matches the release asset digest; apksigner
  confirms the identical persistent certificate (versionCode 38),
  so it installs over TA08 in place. Published as pre-release
  `android-nightly-2026.12.08-ta09` with asset `TA09.apk`; the
  counter now stands at TA09, next is TA10. Awaiting TA09 TALogs
  on the identical zoomed-in protocol: expect `ffx_ms`â‰ˆ0 (pass
  skipped); compare construction FPS vs TA08 (6.7 at nano>=100)
  and judge the lost CPU lights/distortion visually. Overview
  fbuild/fstage regime (~120 ms at zoom 0.43, TA06) is next.
- Checkpoint 2026-12-08 ~16:40 Manila: TA09 TALogs analyzed â€”
  **bulk skip validated**: `ffx_ms` â‰ˆ0 all session (worst
  0.08 ms), construction 6.7â†’17.1 FPS / present 129.9â†’46.5 ms
  vs TA08, corr(nano,present) â‰ˆ0. Remaining bound is the
  zoomed-out overview (fbuild+fstage ~230 ms at zoom 0.29,
  3.5 FPS worst seconds). Next: TA10 batch caching for
  terrain/fog appends at static far cameras, then far-zoom
  stage reductions. All project work stays on E: (C: 20 GB free).
- Checkpoint 2026-12-08 ~17:10 Manila: TA10 published and verified.
  CI run 48021934965 for `c3770cb4` succeeded (22m36s); artifact
  SHA-256 `4841A03Fâ€¦EB136F` matches the release asset digest;
  apksigner confirms the identical persistent certificate
  (versionCode 39), so it installs over TA09 in place. Published
  as pre-release `android-nightly-2026.12.08-ta10` with asset
  `TA10.apk`; the counter now stands at TA10, next is TA11.
  Awaiting TA10 TALogs: hold zoomed-out overview ~1 min (TA09
  worst: zoom100â‰ˆ29, fbuild+fstage ~230 ms, 3.5 FPS) and compare
  `fbuild_ms`/`fstage_ms`/FPS at the same zoom; terrain/fog batch
  caching is the following candidate if culls are insufficient.
  TA10 TALogs analyzed (FPS section): construction retained,
  overview culls unproven (no zoom-out segment), then a retest
  showed fbuild collapsed (~11 ms) with fstage+draw remaining.
  TA11 (in this push): planning-site <2 px feature cull plus
  Android scaled frame at 85%. Awaiting TA11 TALogs on both
  protocols; judge upscale softness and touch accuracy.
- Checkpoint 2026-12-08 ~18:55 Manila: TA11 published and verified.
  CI run 48040566166 for `a8f0245a` succeeded (18m22s); artifact
  SHA-256 `220E8AEEâ€¦20DD6BD` matches the release asset digest;
  apksigner confirms the identical persistent certificate
  (versionCode 41), so it installs over TA10 in place. Published
  as pre-release `android-nightly-2026.12.08-ta11` with asset
  `TA11.apk`; the counter now stands at TA11, next is TA12.
  Awaiting TA11 TALogs on both protocols: zoomed-out overview hold
  ~1 min with zoom100<100 (TA10 baselines: 7.7 FPS, fbuild ~10.6 ms,
  fstage ~59.7 ms, draw ~47.0 ms) and zoomed-in construction/D-gun
  ~2 min (TA09/TA10 baselines ~14â€“17 FPS); also judge 85% upscale
  softness and touch accuracy. ccache still 0/11214 on the TA11 run
  (restored a pre-fix cache; see Build speed note) â€” the next CI run
  adds config/before-after stats, CCACHE_LOGFILE summary,
  direct_mode=false and max_size=3G to settle it.
- Checkpoint 2026-12-08 ~19:05 Manila: TA11 TALogs analyzed
  (build 41, session 10:56:09 UTC, 86 active seconds). Overview
  (zoom100<100): mean FPS 9.27 vs TA10 retest 7.66, draw âˆ’42%,
  fstage âˆ’34% despite a denser busiest frame (56 096 sprites);
  fbuild/fexec higher but with ecalls median 3740 vs 3048
  (busier camera) â€” see FPS section. Construction retained
  (nanoâ‰¥100 zoomâ‰¥200 median 16.3 FPS, ffx â‰¤0.1 ms). Counter at
  TA11, next TA12. ccache verification run 48044528822 attempt 1
  died on a Maven 429 in the unit-test step (before any compile);
  rerun queued â€” read its before/after stats + log summary for
  the hit verdict: https://github.com/shietgrupe-cpu13/TotalAnnihilationAndroid/actions/runs/48044528822
- Checkpoint 2026-12-08 ~19:15 Manila: ccache VERIFIED hitting.
  Run 48044528822 attempt 2 (after attempt 1 died on Maven 429):
  restored TA11-saved cache, delta 1244 hits / 2 misses this run,
  Gradle build 2m48s (cold 15m49s). Workflow diagnostics trimmed
  (log-summary greps removed; before/after stats kept). Next:
  TA12 candidate is terrain/fog batch caching + far-zoom stage
  reductions (TA11 overview: fstage ~40 ms, fbuild ~22 ms at
  zoom100<100); inspect present_full_match_layers append sites
  before designing. Counter at TA11, next TA12.
- Checkpoint 2026-12-08 ~19:25 Manila: TA12 implemented:
  frame-stats sub-timers fbterr/fbfog/
  fbmov/fbworld inside fbuild and stprep/stemit/stupl inside
  fstage (runtime_full.cpp, full_presentation.hpp, runtime.hpp,
  runtime_frame_stats.cpp; syntax check clean with
  E:\Temp\ta-syntax.py). Diagnostics only, no behavior change.
  Next: push, publish TA12.apk from the fast ccache build, user
  runs both protocols, then bulk-fix the owning bucket.
  Counter still TA11 published / TA12 next.
- Checkpoint 2026-12-08 ~19:42 Manila: TA12 published and verified.
  CI run 48049179437 for `77e41322` succeeded; artifact SHA-256
  `7A50083Fâ€¦58578CF` matches the release asset digest; apksigner
  confirms the identical persistent certificate (versionCode 44),
  so it installs over TA11 in place. Published as pre-release
  `android-nightly-2026.12.08-ta12` with asset `TA12.apk`; counter
  now TA12, next TA13. Awaiting TA12 TALogs: zoomed-out **static
  hold ~30 s** (separates build cost from panning) then slow pan
  ~30 s at zoom100<100, plus zoomed-in construction ~1â€“2 min.
  Read fbterr/fbfog/fbmov/fbworld (inside fbuild) and
  stprep/stemit/stupl (inside fstage) to aim the TA13 bulk fix.
- Checkpoint 2026-12-08 ~20:35 Manila: TA12 TALogs analyzed
  (build 44, session 12:15:52 UTC, 85 active seconds). stemit
  owns fstage (43.2 of 43.5 ms overview); fbterr owns timed
  fbuild at overview (11.5 of 23.1); untimed residual scales
  with the water-art grid (~12 ms at static zoom 2.57, offsets
  empty every second). TA13 implemented: art_motion no-sea
  pre-check + fbart timer + stemit split (stspr/stmod/stwt);
  syntax check clean. Next: push, publish TA12 successor as
  TA13.apk, user tests (inland zoom-in static to see fbart
  drop; overview hold truly still, finger off screen), then
  bulk-fix the emit bucket TA13 names. Counter: TA12 published,
  next TA13.
- Checkpoint 2026-12-08 ~20:50 Manila: TA13 published and verified.
  CI run 48060635831 for `d33b3bbb` succeeded; artifact SHA-256
  `1730E421â€¦0BCB0F9` matches the release asset digest; apksigner
  confirms the identical persistent certificate (versionCode 45),
  so it installs over TA12 in place. Published as pre-release
  `android-nightly-2026.12.08-ta13` with asset `TA13.apk`;
  counter now TA13, next TA14. Awaiting TA13 TALogs: (1) zoomed-in
  inland static hold ~20 s â€” TA12 baseline fbuild ~14 ms with
  ~13.5 ms residual at zoom 2.57, so fbart_ms/fbuild_ms there
  prove or refute the art-motion skip; (2) zoomed-out static hold
  ~20 s finger-off then slow pan; (3) construction ~1 min. Read
  stspr/stmod/stwt to aim the TA14 emit fix; terrain batch
  caching queued after.
- Checkpoint 2026-12-08 ~21:05 Manila: TA13 TALogs analyzed
  (build 45, session 12:55:42 UTC, 44 active seconds). Art skip
  confirmed: zoomâ‰¥200 fbuild 14.4â†’1.6 ms, present 54.0â†’34.6 ms,
  FPS 14.1â†’19.7 (nanoâ‰¥100 zoomâ‰¥200: 19.8 FPS). stemit split:
  zoomed-in owned by stmod (18.4/22.3 ms), overview by stspr
  (24â€“28 ms) + ~3.6 ms loop overhead. TA14 implemented:
  greyed_cover single-tile fast path + sprite cell cache +
  single-pass emit when no water surface; syntax clean.
  Next: push, publish TA14.apk, user tests same protocols
  (compare stspr/stres at overview and present/FPS zoomed-in;
  watch for any sprite-stage overflow drops), then stmod
  deep pass and/or terrain batch caching. Counter: TA13
  published, next TA14.
- Checkpoint 2026-12-08 ~21:22 Manila: TA14 published and verified.
  CI run 48067899594 for `563b04b7` succeeded (5m40s job);
  artifact SHA-256 `FC95A9DEâ€¦BEBCCC2` matches the release asset
  digest; apksigner confirms the identical persistent
  certificate (versionCode 46), so it installs over TA13 in
  place. Published as pre-release
  `android-nightly-2026.12.08-ta14` with asset `TA14.apk`;
  counter now TA14, next TA15. Awaiting TA14 TALogs: overview
  static hold + slow pan (compare stspr/stres vs TA13's 24.2/3.6
  ms; watch for sprite-page overflow drops or wrong cells) and
  zoomed-in construction (TA13 baseline present 34.6 ms / 19.7
  FPS, should be unchanged). Next candidates: stmod deep pass
  (polygon gather/clip pipeline, top zoomed-in bucket) and
  terrain batch caching for static cameras (fbterr ~16.5 ms).
- Checkpoint 2026-12-08 ~21:35 Manila: TA14 TALogs analyzed
  (build 46, session 13:24:54 UTC, 33 active seconds, 0 sprite
  overflow drops). Overview stspr âˆ’24% (18.3 vs 24.2 ms mean),
  stres âˆ’18%, present mean 83.4 vs 91.3 ms, FPS 9.65 vs 8.83;
  zoom<25 subset flatter (small n, shore stwt spikes). Zoomed-in
  unchanged: present 33.7 ms / 20.3 FPS, nanoâ‰¥100 20.4 FPS;
  stmod still owns zoomed-in emit (17.1/19.9 ms). Next (TA15):
  stmod deep pass â€” read Emitter::emit/draw_model polygon
  pipeline for per-draw repeated work (scissors, gathers,
  clips, shadows) before editing; terrain batch caching for
  static cameras (fbterr ~16.5 ms) after or alongside if scoped
  safely. Counter: TA14 published, next TA15.
- Checkpoint 2026-12-08 ~22:20 Manila: TA15 implemented:
  SDL_GPU probe + optional-feature-disabled creation retries
  in open_device (SDL 3.4 properties, issue #13046 pattern),
  enh/light/rend fields in frame stats, texture-placement
  cache + prefer_body_page early-out in the model emitter;
  syntax clean on all touched files. Next: push, publish
  TA15.apk, user launches once and shares TALogs (probe lines
  log at startup; a made device lets the Full 3D check run in
  a match â€” expect either a step-down log or a working turned
  view). Counter: TA14 published, next TA15.
- Checkpoint 2026-12-08 ~21:55 Manila: TA14+settings TALogs
  analyzed (build 46, session 13:45:24 UTC, 61 active seconds).
  Renderer had switched to Software in the menu â€” Full timers
  all zero, present ~10 ms, draw ~30 ms CPU canvas; zoomâ‰¥200
  FPS 23.1 (TA14 20.3), zoom 50â€“99 FPS 17.9, but **no zoom<50
  seconds**, so Software deep-overview is unproven and the
  Enhanced/Lighter effect is confounded. Next device runs:
  (1) confirm what was changed in settings; (2) Software at
  zoom100<25 static hold ~30 s; (3) optionally Legacy 3D +
  Enhanced/Lighter isolated test. If Software holds at deep
  zoom, defaulting the Android renderer to Software (or
  Hardware 2D) becomes a TA15 candidate alongside stmod.
  Counter still TA14 published / TA15 next.
- Checkpoint 2026-12-08 ~22:05 Manila: TA14+Enhanced/Lighter
  TALogs analyzed (build 46, session 13:56:29 UTC, 69 active
  seconds, Legacy 3D). Deep overview present âˆ’12% (84.5 ms,
  stmod âˆ’13%) vs TA14 default; zoomed-in unchanged (33.5 ms /
  20.4 FPS). Enhanced/Lighter is mildly positive at deep zoom,
  not transformative; whether Enhanced was on is unconfirmed.
  Software presenter (previous session) remains fastest at
  zoomâ‰¥0.5 but floors zoom at 0.5 by design. Next (TA15):
  SDL_GPU probe build (enumerate drivers, minimal-creation
  attempts, per-driver errors on device) toward Full 3D, plus
  stmod per-draw overhead caches and terrain batch caching
  scoping. Counter: TA14 published, next TA15.
- Checkpoint 2026-12-08 ~22:28 Manila: TA15 published and verified.
  CI run 48079496525 for `d8792a76` succeeded (5m2s job);
  artifact SHA-256 `A0339143â€¦758338B` matches the release asset
  digest; apksigner confirms the identical persistent
  certificate (versionCode 48), so it installs over TA14 in
  place. Published as pre-release
  `android-nightly-2026.12.08-ta15` with asset `TA15.apk`;
  counter now TA15, next TA16. Awaiting TA15 TALogs with
  Renderer set to **Full 3D**: read the `gpu probe:` /
  `gpu device retry` lines and whether the renderer stays
  Full 3D or steps down; frame stats now end with
  enh=/light=/rend=. If a disabled-feature device is made and
  the Full 3D check passes stages, measure present/FPS vs
  TA14 baselines (zoomed-in present 33.7 ms, overview ~83 ms).
  Terrain batch caching and stmod emitter-session work queued
  behind the probe verdict.
- Checkpoint 2026-12-08 ~22:35 Manila: TA15 probe TALogs
  analyzed (build 48, session 14:30:02 UTC, 78 active seconds).
  **GPU device created** with optional features disabled;
  Full 3D self-check placement passed (1152 verts, 163 ms).
  No turned-view frame ran (Unlocked camera off/default, view
  never tilted) â€” all seconds are Full presenter. Stats prove
  `enh=0 light=1 rend=3`: Enhanced Mode was off throughout,
  so Enhanced+Lighter remains untested. Next device test:
  Renderer Full 3D (already set) + **Unlocked camera on**,
  tilt the view in-match, share TALogs; optionally also turn
  Enhanced on for the isolated LOD test. Counter: TA15
  published, next TA16.
- Checkpoint 2026-12-08 ~23:15 Manila: TA16 TALogs analyzed
  (build 49, session 15:08:03 UTC, 36 active seconds). Twist
  works: from tâ‰ˆ3.3 s, 34/36 seconds are live-renderer frames
  (present ~7â€“9 ms) â€” but draw-phase scene prep is ~430 ms
  (1282 ms first live frame), FPS ~2. GPU present is solved;
  CPU scene build (terrain mesh + model flattening per frame)
  is now the turned-view bottleneck. Next (TA17): sub-time
  the live scene build and cache static parts (terrain mesh
  per map/rect); also still outstanding: Enhanced Mode truly
  on test (enh=0 in every session so far). Counter: TA16
  published, next TA17.
- Checkpoint 2026-12-08 ~23:40 Manila: TA16 second session +
  RA2 reference analyzed. Enhanced finally on (enh=1): live
  prep still ~590 ms mean (overview live worse, present 54 ms).
  RA2 (newest branch fix/yuri-maps-powers-50) caches terrain
  draw lists â€” terrain at 0.2â€“0.6 ms/frame on the same device
  model; TA17 implements the requested twist toggle (gated on
  Unlocked camera via TouchSettingsSeen; syntax clean).
  Queued: render-scale setting (100/85/70 replacing hardcoded
  Android 85%), terrain list/segment caching + live scene-build
  sub-timers/caching (RA2 pattern), stmod emitter session.
  Counter: TA16 published, next TA17.
- Checkpoint 2026-12-09 ~00:10 Manila: TA17 published and
  verified (CI 48092190934 success after a watcher restart-
  cancellation recovery: watcher relaunched read-only, run
  itself was fine; SHA-256 `20161020â€¦71C1F416A`, versionCode 50;
  counter now TA17, next TA18). Also implemented and installed
  the global watchdog supervisor (see global AGENTS.md
  validation): stdlib-only Python daemon + Task Scheduler
  Ensure task (every 5 min; ONLOGON creation denied non-
  elevated), registry reconciliation with deduplicated pending
  events, heartbeat/health/ensure/stop verified in isolated
  tests (two defects found and fixed: pid_alive NameError,
  stop race). TA17 registry entry pruned after publishing.
  Next: user twists (Unlocked camera on) on TA17 for the
  toggle check; TA18 = render-scale setting + terrain/live
  scene caching (RA2 pattern).
- Checkpoint 2026-12-09 ~00:20 Manila: watchdog supervisor
  hardened in place (no redesign): process identity verified by
  PID + creation time + exe + cmdline (lock/state/registry
  snapshots), registry file locking with two-phase merge (agent
  edits cannot be lost), hung-daemon recovery in `ensure`
  (identity-verified terminate + respawn), unified `health`
  (all projects, lock state, tasks, pending events, heartbeat).
  Isolated validation passed: identity snapshot + mismatch
  detection, dead-proxy network failure with backoff and clean
  recovery, 4-writer concurrency (counter 100/100, valid JSON),
  events surviving daemon stop/start with ack, hung-daemon
  replacement, and scheduled Ensure trigger recovering the
  production daemon (new pid, healthy). Reboot itself untested
  (Ensure â‰¤5 min after logon is the path); official session
  prompt API verified reachable read-only but deliberately not
  wired (would fabricate user messages / duplicate native
  wake-ups). Details in global AGENTS.md. No TA code change;
  counter stays TA17 published / TA18 next.
- Checkpoint 2026-12-09 ~00:35 Manila: TA18 implemented:
  render-scale setting (100/85/70, Android default 85 via
  touch-first inputs, rscale= in stats), terrain segment cache
  in the moved-target branch (static-repeat populate, replay on
  hit), dedicated launcher icon (mipmaps + adaptive + manifest).
  Syntax clean on touched TUs (runtime_engine_settings.cpp has
  pre-existing syntax-helper define gaps unrelated to this
  change; CI validates). Next: push, publish TA18.apk, user
  checks icon + tries 100% scale and static overview hold
  (fbterr should collapse on repeats). Counter: TA17
  published, next TA18.
- Checkpoint 2026-12-09 ~00:20 Manila: supervisor made fully
  silent on Windows (no TA code change): daemon and scheduled
  tasks run under pythonw.exe, detached spawns prefer pythonw,
  and every child process (gh, PowerShell CIM, taskkill,
  schtasks, ps) goes through one `_run` wrapper setting
  CREATE_NO_WINDOW; manual status/health stay visible in
  PowerShell. Verified: tasks reinstalled (Ensure TR is
  pythonw), daemon stopped and recovered via the scheduled
  Ensure trigger as a pythonw.exe process with main window
  handle 0 and healthy heartbeat; all registries/jobs
  preserved. Counter stays TA17 published / TA18 next.
- Checkpoint 2026-12-09 ~01:10 Manila: TA18 published and verified.
  CI run 48105940619 for `7dea5ff10461c8748cd0aad27b673256182dd1cf`
  succeeded; artifact SHA-256
  `CB617DDCA03AFDDD863266FEF07E07087FF628B6625B85FD7EA4C232939CFFB9`
  matches the release asset digest; apksigner confirms the
  identical persistent certificate
  (`61:DF:DC:34:10:1E:D1:B9:AC:D9:A3:8F:80:63:AF:39:42:BF:79:32:B6:0A:E8:9A:C6:F1:EE:46:4C:76:18:D6`,
  versionCode 51), so it installs over TA17 in place. Published
  as pre-release `android-nightly-2026.12.08-ta18` with asset
  `TA18.apk`. Counter now TA18, next TA19. Awaiting TA18 TALogs:
  confirm new app icon, try Render scale 100%/85%/70%, do a
  static zoomed-out hold + slow pan (compare `fbterr`/`rscale`/
  FPS vs TA14/TA17 baselines) and normal construction; then pick
  next bulk fix from measured owner (live scene-build sub-timers/
  cache or static-terrain cache follow-up), not guesswork.
- Checkpoint 2026-12-09 ~01:55 Manila: TA19 implemented from the
  TA18 TALogs (far zoom ~9-12 FPS, present/pdraw 65-74 ms
  owning it; stemit 36-43 with stspr 14-29; fbuild 10-17 with
  fbterr 4.6-9.3): (1) the zoomed-out target is made at the
  display's density below zoom 0.5 instead of twice it, which
  quarters its texels and (2) drops the shifted-target resolve
  pass with it (double density is only attempted at zoom >=
  0.5); the level rule is clamped so the coarser target never
  asks for finer terrain levels (no extra tiles); (3) the
  terrain segment cache fills from the first build, so the
  second identical view already replays it; (4) the per-draw
  water stage is skipped whole on maps with no sea; (5) the
  Android sub-pixel sprite cull is two pixels a side below
  zoom 0.5 and four for shadow sprites. Next: CI build TA19,
  verify, publish, then TA19 TALogs to confirm pdraw and
  fbterr/stspr/stwt drops. Counter: TA18 published, next TA19.
- Checkpoint 2026-12-09 ~02:05 Manila: TA19 published and verified.
  CI run 48213380008 for `6fc6b9f5` succeeded; artifact
  SHA-256 `C65E0599AA72DA48E5A91C411E39BBB4687FAF7A56C36FC0E145099AEFCFAECA`
  matches the release asset digest; apksigner confirms the
  identical persistent certificate (versionCode 52), so it
  installs over TA18 in place. Published as pre-release
  `android-nightly-2026.12.08-ta19` and, per the new rolling
  nightly policy, the permanent `nightly` prerelease now holds the
  same APK. Counter now TA19, next TA20. Awaiting TA19 TALogs:
  far-zoom FPS and present/pdraw (moved target at display density,
  no shifted pass), static hold (`fbterr` near zero on repeats),
  no-sea map (`stwt` 0), and normal zoomed-in play.
- Checkpoint 2026-12-09 ~04:30 Manila: TA20 implemented from the
  TA19 TALogs (far zoom ~7.5 FPS, present 97 ms, pdraw 85 ms,
  fstage 47 with stemit 47/stspr 28/stmod 11, fbuild 23 with
  fbterr 14): (1) terrain LOD for the moved target is a pure
  helper `plan_moved_terrain_draw(zoom, target_factor)` that reads
  the target's real texel zoom (a denser target no longer pushes
  the rule past one and loses the mosaics); regression tests cover
  several zooms and target densities; (2) the terrain segment
  cache fills only when a view repeats again, so camera movement
  does no geometry copies, and `fbc_hit/fbc_miss/fbc_kb` now
  report its use per second; (3) the sprite stage keeps every cell
  resolved in a frame (opaque and greyed tables, cleared on page
  eviction), so repeated feature/effect frames stop re-entering
  the page lookup. TA19's far-zoom target density, dropped
  shifted-target pass, water-stage skip and sprite/shadow LOD are
  kept. No device attached: no FPS claim; next TALogs compares
  TA18/TA19/TA20 at the same views.
- Checkpoint 2026-12-09 ~04:45 Manila: TA20 published and verified.
  CI run 48228399815 for `371766ea` succeeded; artifact SHA-256
  `113B33BAD6099A409BC349ED138AE0CE44261F60B0F7EEF47EC75CA33CF27E51`
  matches the release asset digest; apksigner confirms the
  identical persistent certificate (versionCode 53), so it
  installs over TA19 in place. Published as pre-release
  `android-nightly-2026.12.09-ta20`; the permanent `nightly`
  prerelease now holds the same APK and targets `371766ea`.
  Counter now TA20, next TA21. Awaiting TA20 TALogs at the same
  views as TA18/TA19: far zoom present/pdraw, fbc_hit/fbc_miss/
  fbc_kb, stspr, fbterr, and normal play.
- Checkpoint 2026-12-09 ~13:30 Manila: TA21 implemented from the
  December 9 TALogs (build 53: far zoom 11.1 FPS, pdraw 50.9 ms,
  fstage 38.4 with stemit 38.1/stspr 21.9/stmod 10.0, fbfog 4.9,
  fbterr 0.01 - TA20's LOD keeps terrain nearly free). (1)
  `full_fog::greyed_cover` classifies the reached tiles once: a
  rectangle over wholly seen ground returns none before any edge
  work, one over wholly unseen tiles draws a single clipped box,
  and runs of unseen tiles in a mixed row merge into one box
  instead of one a tile (same pixels, fewer pieces and quads). (2)
  The executor's `ecalls`/`eswitch` are now per shown frame
  instead of per second, matching the draw-calls-a-frame gate.
  TA20's terrain LOD and segment cache are preserved. No device
  attached: the FPS gates are UNVERIFIED; published as a
  performance-unverified nightly.
- Checkpoint 2026-12-09 ~14:10 Manila: TA21 published and verified.
  CI run 48236279566 for `f4e4e983` succeeded; artifact SHA-256
  `B9C5E1A4E06ACF45D763FB66A05D908BD3BC9E76E9E06E7432716F2DFE4C5CB9`
  matches the release asset digest; apksigner confirms the
  identical persistent certificate (versionCode 54), so it
  installs over TA20 in place. Published as pre-release
  `android-nightly-2026.12.09-ta21`; the permanent `nightly`
  prerelease now holds the same APK and targets `f4e4e983`.
  Counter now TA21, next TA22. Gates needing the device are
  UNVERIFIED until TA21 TALogs arrive.
- Checkpoint 2026-12-09 ~15:10 Manila: TA22 implemented (P0
  attribution + persistent scenery, no renderer rewrite): (1) the
  sprite stage's resolved cells are kept between frames in
  FullPresentation (opaque and greyed, keyed by frame, invalidated
  by the pages' owner or eviction count, bounded at 20k entries),
  so a feature's page lookup runs once, not every frame; (2) the
  stage reports `ssmiss` (frame keys the pages were asked for)
  and `ssfogp` (greyed pieces cut) per second, so the next TALogs
  split sprite emission into page lookup vs fog geometry; (3)
  TA20's terrain LOD/segment cache and TA21's fog run merge are
  preserved. No batching reorder was attempted (painter order
  cannot be proven safe by depth buckets alone). No device
  attached: FPS/presentation gates UNVERIFIED.
- Checkpoint 2026-12-09 ~15:45 Manila: TA22 published and verified.
  CI run 48250646305 for `ca134955` succeeded; artifact SHA-256
  `39680120586FC66F7818B910C769826A1D1B51238078324FB90A5282FF33C640`
  matches the release asset digest; apksigner confirms the
  identical persistent certificate (versionCode 55), so it
  installs over TA21 in place. Published as pre-release
  `android-nightly-2026.12.09-ta22`; the permanent `nightly`
  prerelease now holds the same APK and targets `ca134955`.
  Counter now TA22, next TA23. Awaiting TA22 TALogs: `ssmiss`
  (page lookups) and `ssfogp` (fog pieces) split stspr, which
  decides the TA23 batch (batching/LOD vs fog geometry).
- Checkpoint 2026-12-09 ~16:00 Manila: TA22 TALogs analyzed
  (build 55, rscale=100, 2026-12-09 07:36 UTC): far zoom ~10 FPS
  (pdraw 52, stspr 17, stmod 6, stwt 10), mid zoom water spike
  (stwt 39.7 at zoom ~34), zoom 100 ~22.6 FPS, near ~23.3 FPS
  (stmod 10.3). New counters: `ssmiss` ~0-2.5/s everywhere (the
  persistent cell cache is working - page lookups essentially
  gone) and `ssfogp` ~15,000 pieces/s at far zoom (~1,500/frame)
  and ~22,000/s at zoom 100, so greyed fog piece geometry is now
  the sprite-stage owner. Terrain stays 0.01 ms far. No gate met
  yet (far FPS 10 < 20, far pdraw 52 > 30). TA23 plan: cut fog
  pieces in greyed_cover's partial path (one 4-point piece per
  quarter instead of two triangles - identical triangles; skip
  quarters whose four alphas are zero; one bilinear quad when a
  sprite lies inside one greyed tile), then profile the `stwt`
  water spike. Nothing implemented for TA23 yet.
- Checkpoint 2026-12-09 ~17:15 Manila: TA23 implemented, built and
  published (`4021a111`, CI run 48261124538, versionCode 56,
  SHA-256 `DF437E1D4D08FA0D9AC5DABD78E45A6D0C2DB596F0F43B296FEB6CCA5C73A182`,
  same persistent certificate). Key correction from the TA22 log:
  `swap_ms` is 0.82-1.19 and `pfinish_ms` 0.09-0.15 at every zoom,
  so the frame is CPU-bound in the Full build/stage, not waiting
  on the GPU - `pdraw_ms` spans the whole Full frame (build +
  stage + executor + effects), not just draw submission. Across
  the log, `stspr` correlates 0.79 with `ecalls` but only 0.39
  with `ssfogp`, so batch count, not fog piece count, is the
  sprite measure to chase. TA23 adds `stwts_ms`/`stwto_ms` (water
  surface vs per-draw objects), `ssbatch`, `ssfogb` and `ssfogp`,
  and makes greyed fog's fallback quarter path skip quarters whose
  four corner alphas are all clear. No visual or gameplay change;
  the water early-out reorder was prototyped and reverted because
  it could move a dry-anchor draw whose vertices reach water.
  Counter now TA23, next TA24. Gates needing the device stay
  UNVERIFIED; TA24 waits for TA23 TALogs to name the batch owner
  and the water split. The user's failed in-place update was a
  corrupted download, not a signature conflict.
- Checkpoint 2026-12-09 ~18:20 Manila: TA23 TALogs analyzed (build
  56, Full 3D session at 11:24 UTC after re-selecting the renderer,
  Mali-G720 MC7): far 12.2 FPS (stspr 14.6, stmod 4.5, stwt 1.6),
  mid 11.9 (stwt 21.3 = surface 19.7 + objects 1.5), zoom 100 18.4
  (stmod 14.3), near 19.8 (stmod 17.7, range 12.5-22.6). swap_ms
  0.6-0.9 and pfinish 0.1-0.2, so the frame is CPU-bound in the Full
  build/stage. Correlations within the session: stwt~stwts 0.99
  (water is the surface), stspr~ssbatch 0.90 but stspr~ssfogp 0.11
  and stspr~ssfogb 0.13 (sprite time tracks batches, not fog piece
  geometry), stmod~zoom 0.88. Far frames with a thinner scene reached
  16-22 FPS (ecalls ~315), so the far target is reachable. TA24
  therefore targets the water surface and the model stage, and
  deprioritizes fog piece cuts.
- Checkpoint 2026-12-09 ~18:35 Manila: TA24 implemented, host-tested
  and published (`f93a499c`, CI run 48295991818, versionCode 57,
  SHA-256 `6411439486433901BBC6323AC51A64D24CAB77CCBC0A6A7140DB0F97734D73E9`,
  same persistent certificate). (1) Water surface corners are kept
  across the cell walk (previous row's lower edge, previous cell's
  right column), so a corner shared by up to four cells is found
  once instead of four times; the cached value is exact because a
  shared corner's colour is the cell corner's own sampled colour.
  (2) The model stage is split into bodies (`stmodb_ms`), shadows
  (`stmods_ms`) and batches (`smbatch`) to name its 17.7 ms near
  hotspot. Both `oa-app-water-classic-test` and
  `oa-app-full-fog-test` pass on the host build. Counter now TA24,
  next TA25. Awaiting TA24 TALogs (far, mid over water, near base);
  FPS gates stay UNVERIFIED without a device.
- Checkpoint 2026-12-09 ~19:05 Manila: TA24 TALogs analyzed (build
  57, Full 3D session at 13:17 UTC, Mali-G720 MC7, n=39): far 5.4
  FPS (stspr 25.8, ecalls 1,015/frame, ssfogp 2,400-4,000/frame at
  that FPS), mid 7.9 (stwt 22.7 = surface 20.6 + objects 2.1),
  zoom 100 18.3 (stmod 20.1), near 17.2 (stmod 22.0 = bodies 21.2 +
  shadows 0.8; smbatch ~56/frame). swap_ms ~1.0, so still CPU-bound.
  The TA24 water corner cache showed no field drop against TA23
  (19.7 ms, different scene): provably less work, not yet proven to
  move stwts. The model stage is now clearly body emission, not
  shadows, and far zoom is draw/emission bound.
- Checkpoint 2026-12-09 ~19:20 Manila: TA25 implemented, tested and
  published (`029ff707`, CI run 48316949090, versionCode 59,
  SHA-256 `E783DB07C3F28C75451EDF01E2045AD1C302CEF407BF47E07AA9BBCD38933331`,
  same persistent certificate). Profiling diagnostics: every
  diagnostics ZIP now carries `frame-stats.csv` (a row a second,
  mean/max pairs split, a session column, a stable union header so
  older builds' missing fields stay empty) and `perf.csv` (PSS
  samples), built by the launcher's FrameStatsCsv from
  native-log.txt/native-log-prev.txt and perf.log. Frame stats also
  log the executor's `etris`, `emerge`, `eclip`, `eblend`, `esamp`,
  which decide whether the near model cost is strip triangle volume
  or draw overhead. Launcher unit tests pass after the empty-log fix
  in `029ff707` (an empty log writes an empty CSV, not a newline).
  Counter now TA25, next TA26. FPS gates UNVERIFIED; TA26 waits for a
  TA25 diagnostics ZIP with the CSV.
- Checkpoint 2026-12-09 ~20:10 Manila: TA25 TALogs analyzed from the
  new `frame-stats.csv` (build 59, Poco X7 Pro, Mali-G720): with the
  phone's game mode and multithreaded rendering on, near zoom reached
  28.5 FPS median (stmod 13.7 ms, bodies 13.2) at the same ecalls
  (163), triangles/frame (~14,000) and model batches/frame (57) as the
  earlier 17.6 FPS run - a real throughput gain, not a scene change.
  Zoom 100 also rose (7.9 -> 28.2 FPS). Remaining: far ~9 FPS with
  ~850 batches/frame, and mid over water 44.6 ms of water stage
  (41.6 surface). Within the TA25 session, `stmod` tracks model
  batches/frame (r=0.80), not triangles/frame (r=-0.63); `stspr`
  tracks sprite batches/frame (r=0.95); the executor merges nothing
  (`emerge` ~0); per frame at near there are ~100 blend changes.
- Checkpoint 2026-12-09 ~20:30 Manila: TA26 implemented, host-tested
  and published (`50350f73`, CI run 48360229034, versionCode 60,
  SHA-256 `D4974522FC002278393A35348AF9B248DE9C331FBE13FD23C41AED4FB11770D9`,
  same persistent certificate). Five exact fixes: (1) water surface
  asks visibility first and skips depth/wave/fetch/foam for corners the
  view does not show; (2) it appends one vertex per shared corner and
  indexes every cell's squares to it (the rolling corner cache now
  carries vertex indices too); (3) its buffers live in a thread-local
  scratch and are resized, not allocated and zero-filled per frame;
  (4) fog cover rejects a shape box outside the sprite before writing
  corners; (5) fog cover skips clipping for a box wholly inside the
  sprite. `oa-app-water-classic-test` and `oa-app-full-fog-test` pass
  (the water test now asserts drawn squares, indices/6, since vertex
  sharing lowers the old vertex-count proxy). Counter now TA26, next
  TA27. FPS gates UNVERIFIED; await TA26 TALogs (mid over water, far,
  near base) to measure the water vertex work.
- Checkpoint 2026-12-09 ~21:10 Manila: **TA26 is the regression
  baseline** - `50350f73`, run 48360229034, versionCode 60, SHA-256
  `D4974522FC002278393A35348AF9B248DE9C331FBE13FD23C41AED4FB11770D9`;
  the rolling `nightly` stays on it until device validation passes.
- Checkpoint 2026-12-09 ~21:40 Manila: TA27 is a diagnostics/testing
  build (`de9bfb4e`, run 48365393931, versionCode 61, SHA-256
  `A9EE34D4B932D6560FB6FF792CC652CAEE0CF5114325BC0BCFC84697F24C9861`,
  same certificate), published as a prerelease only; `nightly` was
  not touched. Frame accounting from the TA26 far CSV (~77 ms
  frame): tick 0.55, draw 27.9, present 40.5, upload 2.5, ~2 pacing
  sleep; swap 0.72 and pfinish 1.4, so no GPU wait, and paced=120 at
  13 FPS means no FPS cap is engaging. pdraw 34.8 is CPU draw
  submission spanning the Full build + stage + executor. TA27 logs
  `idle_ms` and `pgap_ms` so that decomposition is explicit, and the
  water surface reports corners found (`stwcf`), reused (`stwcr`)
  and vertices appended (`stwv`). Of the asked scopes, TA27 delivers
  the accounting and the water work split; exact sprite batching,
  the model strip replay, spatial culling and deterministic
  benchmarks stay queued for TA28+ with device data. Counter now
  TA27 (testing), next TA28.
- Checkpoint 2026-12-10 ~02:55 Manila: TA27 TALogs analyzed (build
  61, session 02:32 UTC, Poco X7 Pro): `idle_ms` is 0 in every
  bucket, swap 0.6-1.2 ms and pgap 2-4 ms, so the frame is fully
  accounted for by tick+draw+present+upload with no hidden GPU wait
  and no FPS cap. Water surface at mid: 18.24 ms with 79,696 corners
  found, 75,884 reused (44% of visits) and **0 vertices emitted** -
  the pass paid for a foam band that drew nothing. Model stage at
  near 18.0 ms for only 86 draw calls a frame (bodies 17.3). Far 9.8
  FPS with 883 batches/frame.
- Checkpoint 2026-12-10 ~03:20 Manila: TA28 implemented, host-tested
  and published as a TESTING release only (`159a69d2`, run
  48467075300, versionCode 62, SHA-256
  `BA88CD8F325B766EB151BEB565C1AC0BECC2734E64163359CDC96319C897BF8B`,
  same certificate); `nightly` stays on TA26. (1) Water surface logs
  corners outside sight (`stwcn`) and cells left before the corner
  loop (`stwsk`). (2) Exact FPS fix: a 16-pixel water cell wholly
  inside one 32-pixel visibility cell is tested with one lookup at
  its middle; unseen, the whole corner/foam loop is skipped (the
  callback is constant within a fog cell by construction;
  `oa-app-water-classic-test` passes). (3) Model stage logs `smpoly`,
  `smstrip`, `smbld` and `smfull` to decide whether the near cost is
  strip volume or mesh detail. Counter now TA28 (testing), next
  TA29.
- Checkpoint 2026-12-10 ~05:35 Manila: TA28 TALogs analyzed (build
  62, newest Full session 05:21 UTC, 128 rows, Poco X7 Pro). Far 8.8
  FPS (ecalls 825, stspr 15.4, stmod 6.8); mid 9.7 FPS (stwt 19.5 =
  surface 17.3 + objects 1.9); near 23.7 FPS (stmod 20.6 = bodies
  19.9 + shadows 0.5, ecalls 116). Water at mid: 53,214 corners found,
  49,426 reused, **53,214 not shown** (every newly found corner was
  outside sight), 8,509 cells skipped and 0 vertices emitted for 17.3
  ms. Model counters were inflated (smpoly in the millions):
  lifetime totals were added every frame, a cumulative-of-cumulative
  defect; `smbld=0` is policy (body_detail needs light=1, the logs
  say light=0), not a counter bug. idle_ms 0-2.1, swap 0.6-0.9.
- Checkpoint 2026-12-10 ~06:05 Manila: TA29 implemented, tested and
  published as a TESTING release only (`4b5eca29`, run 48483131219,
  versionCode 64, SHA-256
  `6B1E2ECB6AF3FA5012B7CDF06183F1B60B9528745F190C7C2E04A1C9FD4D57D4`,
  same certificate); `nightly` stays on TA26. Roadmap P0-A: model
  polygon/strip counts are the frame's delta of the lifetime
  counters. Roadmap P0-B: the water surface rejects a cell only when
  every visibility cell it can touch is unseen (each touched cell
  sampled once at its middle), so boundary cells are covered too; a
  new test proves the identical picture and the empty unseen view.
  `oa-app-water-classic-test` passes. Counter now TA29 (testing),
  next TA30, which attributes `draw_ms` (rebuild_surface) with the
  existing bench_timers stages and decides whether the software
  surface duplicates the Full card stage.
- Checkpoint 2026-12-08 ~22:50 Manila: TA16 implemented:
  two-finger twist orbits the live camera in normal play when
  a turned-view renderer is asked (`orbit_live_view` +
  thresholds + gesture routing; syntax clean). User couldn't
  find Photo Mode because this device classifies as tablet
  (phone-menu sheet never opens; MENU opens game menu), and
  touch has no Alt chord for the mouse orbit â€” TA16 removes
  both dead ends. Next: push, publish TA16.apk, user sets
  Renderer Full 3D, twists in-match, shares TALogs (look for
  live-renderer seconds: fbuild=0 with real present times and
  any step-down lines). Counter: TA15 published, next TA16.
- Checkpoint 2026-12-08 ~23:05 Manila: TA16 published and verified.
  CI run 48085998918 for `788668d3` succeeded; artifact SHA-256
  `96888C00â€¦EDF661DE5` matches the release asset digest;
  apksigner confirms the identical persistent certificate
  (versionCode 49), so it installs over TA15 in place. Published
  as pre-release `android-nightly-2026.12.08-ta16` with asset
  `TA16.apk`; counter now TA16, next TA17. Awaiting TA16 TALogs:
  Renderer Full 3D, in-match two-finger twist held ~20â€“30 s â€”
  look for live-renderer seconds (Full timers zero with real
  present times) and any step-down lines. If the twist does
  nothing, gesture routing is the next trace.
- Checkpoint 2026-12-08 ~22:42 Manila: user reports they cannot
  tilt the camera angle on touch. Code check: normal-mode orbit
  is Alt+drag (`pointer.camera-orbit`, Alt+MouseLeft/Middle
  defaults) with no touch chord producing Alt, so the turned
  view is unreachable that way on touch. It IS reachable via
  Photo Mode: phone menu â†’ Photo mode item
  (`PhoneMenuItem::photo_mode` â†’ `enter_photo_mode()`), then a
  **two-finger twist** turns the view (`twist_degrees` gestures
  enabled in photo mode, `runtime_touch.cpp`); any yawâ‰ 0 makes
  `live_renderer_active()` true and presents through the live
  GPU renderer. Next device test: Graphics â†’ Unlocked camera
  on, Renderer Full 3D, in-match phone menu â†’ Photo mode,
  two-finger twist, hold ~20â€“30 s, share TALogs.
- Checkpoint 2026-12-08 ~18:10 Manila: TA10 overview retest
  analyzed. fbuild collapsed at overview (~118â†’~11 ms mean,
  water/culls work); remaining overview cost is fstage ~60 ms
  (feature/unit sprite appends) + draw compose ~47 ms at
  zoom100<100 (7.7 FPS mean, worst 3.0 outlier). Next: TA11
  far-zoom feature-sprite cull at draw-list planning
  (`plan_sprite_feature`, <2 px on Android), then batch caching
  if stages still dominate. All project work stays on E:.
- Checkpoint 2026-12-08 ~17:55 Manila: TA10 TALogs analyzed.
  Construction gains retained (ffxâ‰ˆ0, corr(nano,present)â‰ˆ0,
  13.7 FPS at nano>=100); overview culls unproven â€” session
  never zoomed out below zoom100â‰ˆ218. Next device run needed:
  zoom fully out (zoom100 <100) and hold/pan ~1 min, then share
  TALogs to compare fbuild/fstage vs TA09's ~230 ms worst.
  All project work stays on E: (C: 20 GB free).
- Roadmap recorded 2026-12-08 in `research.md` ("full TA
  compatibility & optimization"): gaps are Full-3D SDL-GPU device
  creation on Android (backend verified present in libSDL3.so;
  negotiation probe next), cross-platform determinism proof
  (.oademo replay phoneâ†”desktop), content/Android-version/Adreno
  test coverage; optimization order is overview batch caching
  (fbuild/fstage), far-zoom stage budgets, thread placement,
  density option last. 16 KB .so alignment verified OK. All
  project work stays on E: (C: has only 20.1 GB free).
- Checkpoint 2026-12-08 ~13:12 Manila: TA06 published and verified.
  CI run 47988911985 attempt 2 for `fab5bec3` succeeded (attempt 1
  failed on Maven Central HTTP 429 during dependency resolution â€”
  infrastructure, unrelated; re-run passed in 19m15s). Artifact
  SHA-256 `821A542Câ€¦02E9` matches the release asset digest;
  apksigner confirms the identical persistent certificate
  (versionCode 34), so it installs over TA05 in place. Published
  as pre-release `android-nightly-2026.12.08-ta06` with asset
  `TA06.apk`; the counter now stands at TA06, next is TA07.
  TA04+TA05 TALogs were analyzed before this (see FPS section):
  presenter is `present_full_match_layers`; TA05 prescale bypass
  gave no construction improvement. Awaiting TA06 TALogs
  (`fbuild/fstage/fexec/ffx`, `ecalls/eswitch`) â€” TA07 then
  corrects build-vs-execute, whichever owns ~100 ms. ccache
  still 0 hits cumulative (0/4984) in TA06 despite restores.
- Checkpoint 2026-12-08 ~10:55 Manila: TA02 TALogs analyzed.
  Upload collapsed to ~3.3 ms flat; `present_phase_ms` (~95% of
  present) is the confirmed bound and tracks construction
  (corr 0.797). `research.md` (BAR/Recoil optimization survey,
  mapped to our candidates) added at repo root. TA03 (in this
  push) splits present into `pdraw_ms`/`pfinish_ms`/`swap_ms`
  and fixes the `up_bands=` recording; diagnostics only.
- Checkpoint 2026-12-08 ~11:07 Manila: TA03 published and verified.
  CI run 47974048483 for `9d1dc2ba` succeeded; artifact SHA-256
  `1AE8E6AAâ€¦CC2044` matches the release asset digest; apksigner
  confirms the identical persistent certificate (versionCode 30),
  so it installs over TA02 in place. Published as pre-release
  `android-nightly-2026.12.08-ta03` with asset `TA03.apk`; the
  `TA##` counter now stands at TA03, next is TA04. The ccache
  wiring commit `d436e3a3` pushed alongside it runs separately
  (run 47975632297) to populate the cache; verify its
  `ccache --show-stats` hit rate when it lands.
- Checkpoint 2026-12-08 ~11:35 Manila: TA03 TALogs analyzed.
  `pdraw_ms` owns construction cost (100 ms vs 28 ms idle);
  `swap_ms` ~1 ms (swap does not block); `up_bands` still 0/0,
  consistent with the magnified path while building. TA04 (in
  this push) logs `mag=`/`zoom100=`, times the world draw as
  `wdraw_ms`, and counts magnified overlay bands.
- Checkpoint 2026-12-08 ~12:45 Manila: TA04+TA05 TALogs analyzed.
  `mag=0` throughout: the presenter is `present_full_match_layers`
  (executor batches over the Legacy canvas), not the accelerated
  magnified path. TA05 prescale bypass only cut `pfinish_ms`
  (3.5â†’1.3â€“1.8 ms); construction `pdraw_ms` unchanged ~100 ms â€”
  no improvement claimed. Next: TA06 logs the Full presenter's
  existing `build_ns`/`execute_ns` + executor call counts, then
  corrects build-vs-execute, whichever owns the ~100 ms.
- Checkpoint 2026-12-08 ~13:45 Manila: TA06 TALogs analyzed.
  Effects pass (`ffx_ms`) confirmed as the zoomed-in
  construction/D-gun cost (75.5 ms vs 7.2 ms idle; worst 124 ms);
  overview regime is fbuild+fstage (~120 ms at zoom 0.43).
  TA07 (in this push): Android falls back to the light effects
  pass (no readback) when effect bounds exceed 1/8 of the
  battlefield. No FPS improvement claimed until TA07 TALogs.
- Awaiting the user: install TA07 when published as an in-place
  update, identical protocol (zoomed-in construction/D-gun
  ~2 min, zoom out, large battle), share TALogs; compare
  `ffx_ms` in construction seconds vs TA06 (75.5 ms mean,
  120 ms worst) at the same zoom/activity, and note whether
  heat-distortion loss on big effects is acceptable.
- Build speed: the Android workflow now caches ccache
  (`~/.cache/ccache`, keyed on sources with prefix restore) and
  `build.gradle` uses it as the CMake compiler launcher when
  `OA_ANDROID_CCACHE` is set â€” the same wiring the
  `feature/android-game-import` branch already had. First run
  after this change populates the cache at full price; later
  runs should skip most native compilation. Gradle's own
  dependency cache (setup-gradle) was already in use. ccache
  scored 0 hits through TA11 despite successful ~2 GB restores
  (100% of calls cacheable, both direct and preprocessed modes
  missing). Ruled out by inspection: per-run compile defines (the
  git SHA / run number go only into Java BuildConfig, never CMake
  arguments), `__DATE__`/`__TIME__`/`__TIMESTAMP__` (none in src/),
  and uncacheable calls (0). Leading theory: sdkmanager installs a
  fresh NDK each run, so the compiler binary's mtime changes per
  run and the default compiler_check=mtime missed every entry;
  `CCACHE_COMPILERCHECK=none` was added for the TA11 run
  (48040566166) but that run restored a cache saved *before* the
  setting existed â€” omitting the compiler hash changes every key,
  so its 0/11214 is expected and does not disprove the theory.
  **Verified fixed 2026-12-08** (run 48044528822 attempt 2,
  restored the TA11-saved cache): before 0/11214 cumulative,
  after 1244/12460 â€” delta this run **1244 hits / 2 misses**
  (preprocessed-cache-hit Ã—1244 in the log summary), Gradle
  `BUILD SUCCESSFUL in 2m48s` vs 15m49s cold. Config confirmed
  in-log (`(environment) compiler_check = none`,
  `direct_mode = false`, max 3G). Builds should now take
  ~3â€“5 minutes when sources barely change. The NDK version
  is pinned, so skipping the compiler hash is safe; if the pin
  ever changes, change the cache key prefix with it.
- Earlier baseline corrected: first device measurement (build 27 /
  `bd5f7084`) likewise showed only vsync cadence in `perf.log`; its
  true engine FPS was never measured. Full 3D still falls back
  in-match â€” TA01's error line shows the explicit-Vulkan retry is
  refused by the driver hint, so a different device-creation
  approach is needed there. No FPS improvement has been measured or
  claimed yet; TA02 upload is fixed but present_phase now bounds.
- Next measurements wanted: construction/repair-heavy play and a
  large battle (100+ units); Full 3D vs Legacy 3D once the
  turned-view device works on Android.

## Verified project identity (from source, 2026-12-07)

- Gradle root `platforms/android`, module `:app`; `compileSdk 36`,
  `minSdk 23`, NDK `28.2.13676358`, ABI `arm64-v8a`, external CMake build of
  the root `CMakeLists.txt` targeting `oa-game` with `-DOA_REQUIRE_GAME=ON`,
  `-DOA_NATIVE_FOLDER_DIALOG=OFF`, `-DOA_PROCESS_SPAWNING=OFF`.
- Engine arguments reach `SDL_main` through SDLActivity's `getArguments()`;
  `--game-dir` is the engine's highest-priority folder resolution step
  (`src/app/game_directory.cpp`).
- A playable folder holds `.hpi` / `.ufo` / `.ccx` / `rev31.gp3` archives;
  required resources live inside `totala1.hpi`.
- CI: `.github/workflows/android-apk.yml` ("Android ARM64 APK"), JDK 17,
  Gradle 8.13, pinned SDL 3.4.16 AAR by SHA-256.

## Verified device milestone (2026-12-07)

- TotalAnnihilationAndroid launched successfully on a real POCO X7 Pro.
- Independent launcher works; All Files Access works; automatic game-file
  discovery works (30 archives validated, including `totala1.hpi`).
- Native game handoff works; the game activity ran ~140 seconds and the
  launcher reopened successfully afterwards; diagnostics sharing works.
- The dedicated `:game` process architecture works as designed and is
  preserved. Device diagnostics shared by the user confirm the flow; the
  original ZIP could not be downloaded programmatically (Drive requires
  sign-in), so the milestone rests on the user's verified summary above.
- Follow-up (same day): gameplay orientation forced to landscape. SDL's
  default `setOrientationBis` derives orientation from the first window
  size and could rotate the game to portrait on an upright phone;
  `MainActivity` now overrides it to always request sensor landscape.

## Launcher redesign (this change)

- New `LauncherActivity` (`platforms/android/app`, plain `android.app.Activity`)
  holds MAIN/LAUNCHER. It never loads the native engine library: rendering
  its interface, validating files and sharing diagnostics use no SDL and no
  JNI. Only **PLAY** starts the game.
- `MainActivity` (SDLActivity) is preserved as the native game activity,
  now `exported=false` and running in its own `:game` process, so a native
  crash cannot take the launcher down. It receives the validated folder as
  `--game-dir` via `getArguments()` and records start/destroyed markers in
  `files/launcher/game-session.log`.
- Exactly three actions: **PLAY** (disabled until validation passes),
  **LOCATE GAME FILES**, **SHARE DIAGNOSTICS** â€” plus validation status,
  selected folder and build version text. No settings screens in the
  launcher; upstream in-game settings are untouched.
- File handling (RA3-Native-inspired, reference only): persisted selection
  in launcher preferences; RA3-style storage-root enumeration (internal
  storage, then StorageManager volumes, then `/storage/*`) and bounded
  breadth-first auto-discovery (depth 3, 20 000-folder cap, dot-folders and
  `Android/` skipped, `totala1.hpi` preferred). All-files access
  (`MANAGE_EXTERNAL_STORAGE`) is the primary direct-filesystem path for
  sideloaded builds; the SAF tree picker (`ACTION_OPEN_DOCUMENT_TREE` with
  persistable permission) is the fallback locator, mapped to a real device
  path for the engine.
- Diagnostics begin in the launcher (bounded rotating log in
  `files/launcher/launcher.log`, independent of the engine). SHARE builds a
  small ZIP (report with redacted paths, launcher logs, game-session log â€”
  so previous crashed sessions are included) and shares it through a
  framework-only `DiagnosticsProvider`.

## Native diagnostics restoration

- The engine already persists its stdout/stderr (unbuffered) to
  `files/logs/open-annihilation-<stamp>.log` via
  `oa::platform::log_files` under SDL's pref path. The launcher now
  harvests the newest two such logs (tail-capped at 1 MiB each) into the
  diagnostics ZIP as `native-log.txt` / `native-log-prev.txt`, so native
  evidence survives a crash of the `:game` process.
- `report.txt` gains a bounded digest of the newest native log: timing
  marks, first-frame evidence, archive-mount lines, renderer/GPU lines,
  audio lines, error/fatal lines and any `bench: RESULT/SEGMENT` lines
  (the engine's benchmark output; no per-frame instrumentation was added,
  keeping gameplay overhead at zero).
- At SHARE time only, the launcher also dumps its own-UID logcat
  (`logcat -d`, main/system/crash buffers, last 6000 lines, ~1 MiB tail)
  as `logcat.txt` â€” fatal-signal and tombstone headers from a crashed game
  process live there, not in the log file. No Java-side capture runs
  during gameplay beyond the existing session markers, plus a one-time
  uncaught-exception marker in the game activity.
- **Preferences mystery solved:** SDL's Android `GetPrefPath` returns the
  internal files directory itself (org/app ignored), so the engine's
  preferences file is `files/preferences.conf` â€” the earlier report
  checked invented subpaths and wrongly said "absent". The report now
  checks the real location (existence, size, and whether the stored
  game-directory key is present, without dumping values). Settings
  therefore persist across launches in app-private storage.
- The report also records the build number (CI run number locally
  "local") and the checkout git SHA via generated `BuildConfig` fields.

## Gameplay performance diagnostics (2026-12-07)

Objective: measured FPS on the POCO X7 Pro (Mali-G720 MC7), stable 30 FPS
first, then 60 where the device allows â€” with no fabricated numbers.

- **TALogs access:** the latest device diagnostics ZIP on Google Drive
  could not be downloaded from the build environment (Drive returns a
  sign-in page; no TALogs folder exists on E: either). Measurement
  therefore starts from source evidence plus the user's verified device
  summary, and the next TALogs share carries the data below.
- **New frame recorder** (`FramePerfRecorder`, game process only): driven
  by Choreographer vsync callbacks, it appends one line per 10 s window
  to `files/launcher/perf.log` â€” frames, span, avg FPS, avg ms, 1% low
  FPS, P95/P99 frame ms, stutter counts (>50 ms, >100 ms), worst frame,
  cumulative average, and a PSS memory sample. Pauses/background gaps are
  excluded as discontinuities. Cost during gameplay: one timestamp diff
  per vsync plus a ~150-byte append every 10 s; no engine hooks.
  `GameFrameStats` holds the pure math (ring buffer, nearest-rank
  percentiles, worst-1% low) with host unit tests.
- **SHARE DIAGNOSTICS** now includes `perf.log` whole and the newest 12
  windows verbatim in `report.txt` under the memory-recorder heading
  (since TA02; before that, "gameplay performance").
- **Existing native evidence** (already harvested): the engine log's
  timing marks (`window first frame`, `screen main menu first frame`,
  spans for mounting/fonts/sources/sounds), archive mounts, audio init,
  and renderer/acceleration-status lines identifying the asked/active
  renderer (`full-3d` vs `legacy-3d`, incl. fallbacks) and GPU lines.
- **Benchmark paths on Android:** the engine's `--bench` stage timers
  and benchmark suite exist, but the suite spawns child processes
  (`OA_PROCESS_SPAWNING=OFF` here), so single `--bench` runs or sustained
  real gameplay windows are the device path. Full 3D vs Legacy 3D is
  compared by toggling the in-game renderer setting
  (`open-annihilation.renderer`) and replaying the same scene.
- **Device measurement plan (next TALogs):** main menu idle ~60 s;
  Canal Crossing skirmish growing to a large battle; record settings,
  battery/thermal state notes with each share. Optimization targets
  only what those measurements confirm; the 30â†’60 FPS path is decided
  by the numbers, not assumed.
- Status: recorder implemented and CI-verified (unit tests + APK).
- **First device measurement** (TALogs fetched via rclone
  `gdrive:TALogs`, 2026-12-08 00:06 Manila; build 27 / `bd5f7084`):
  ~5 min 4 s session (menu ~75 s, screens, Canal Crossing skirmish).
  Presentation held ~119 FPS average (120 Hz panel; P95/P99
  8.3/8.4 ms, vsync-bound), 1% low mostly 65â€“84 FPS, usually 0â€“1
  stutters over 50 ms per 10 s window, worst frames mostly 66â€“92 ms
  (first window 491 ms during startup). PSS rose 248 MB â†’ ~850â€“874 MB
  in the match, 216 MB after exit. No error/fatal mentions; audio
  AAudio low-latency OK. Caveats: Choreographer measures presented
  vsync intervals, and the busiest frame was only 31,816 vertices
  (early game, 8 units per slot snapshot) â€” not a large-battle result.
- **Full 3D was not active in the match.** The renderer asked/starts
  as Full 3D in menus, but the match fell back: "Full 3D stops (no
  graphics device for the turned view: no graphics device could be
  made); the game uses Legacy 3D" (Mali-G720 MC7, OpenGL ES 2). The
  ~119 FPS above is therefore Legacy 3D gameplay; a Full 3D vs
  Legacy 3D comparison still needs the turned-view device to work on
  Android.
- **Suspected build-beam cost (user report, 2026-12-08):** FPS drops
  worst while the commander/builders construct â€” the nano-stream
  particles reused for building and repairing. Diagnostics expanded
  to pinpoint it (in TA01): the classic draw now counts drawn
  nano-stream pixel effects per frame, and on Android each completed
  statistics second logs one `frame stats` line to the native log
  (frame/work/tick/draw/present mean+max ms, units drawn, nano count,
  paced rate). The launcher digest surfaces the newest 12 such lines;
  `perf.log` windows now carry an epoch timestamp and a >33 ms
  stutter count for cross-correlation. Also, a failed turned-view
  GPU device creation now logs the SDL error and retries once with
  an explicit named Vulkan/SPIR-V device before falling back.
- **Next measurement protocol:** build a sizable base with the
  commander + several builders constructing/repairing for ~2 min,
  then a large battle; share TALogs and correlate `nano=` against
  `draw_ms`/`tick_ms` spikes second-by-second.
- **TA01 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 09:01 Manila; build 28 / `fea0f962`; game session
  08:54:32â€“09:01:36, Canal Crossing match ~392 s, window 2712x1220):
  - **True engine FPS was ~9â€“17, not 119.** 349 native `frame stats`
    seconds: match seconds averaged ~11â€“16 FPS early, ~9â€“12 later.
    `perf.log` stayed flat at 119.3 FPS because its Choreographer
    callback reposts every vsync whether a frame was presented or
    not â€” it measured the panel's refresh cadence. The same flaw
    applies to the build-27 "~119 FPS" reading above; both are
    superseded by the native stats.
  - **Split:** tick ~0.4â€“0.6 ms mean; draw (CPU painters) ~11â€“18 ms
    and flat through construction; present (measured from
    `upload_start`: world/HUD texture upload + quad draws +
    `SDL_RenderPresent`) dominates. Seconds sampled with no
    construction (`nano=0`): present 44.6 ms mean, 17.3 FPS.
    Seconds sampled mid-construction (`nano>=150`): present
    117.2 ms mean, 8.1 FPS. corr(nano, present) = 0.71;
    corr(nano, draw) = 0.08 â€” the nano particles are not the draw
    cost; construction activity tracks the present path.
  - **Code cause in the present path:** the Legacy/accelerated tier
    re-uploaded the whole world texture every presented frame
    (`upload_rgb24_tiles` locked and converted every tile
    unconditionally), unlike the HUD's dirty-band upload.
  - Scene was modest (units drawn 1â†’12 max; busiest frame 129,136
    vertices at zoom 0.50; PSS 248 MB â†’ ~830â€“1004 MB in match). No
    large battle yet. Full 3D fell back again; TA01's device error
    reads "No supported SDL_GPU backend found!; explicit vulkan
    device: SDL_HINT_GPU_DRIVER vulkan unsupported!", so the
    named-device retry as hinted cannot work here.
- **TA02 changes (this push):** `TiledTexture::upload_rgb24_bands`
  uploads only the 32-row bands that differ from the last uploaded
  picture (full upload on first use or size/gamma change; forgotten
  whenever tiles are remade) and `upload_rgb24_tiles` uses it;
  `frame stats` lines now also carry per-frame `upload_ms` and
  `present_phase_ms` (from the engine's accumulated phase times)
  plus `up_bands=changed/total`; the Java recorder is PSS-only.
  Touched native files syntax-checked locally with the NDK clang
  and the Java with javac; CI is authoritative. Success criterion
  on the next TALogs: `upload_ms` collapses and construction-second
  FPS rises; if not, `present_phase_ms` names the next suspect.
- **TA02 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 10:46 Manila; build 29 / `d902a0e4`; game session
  10:42:31â€“10:46:30, Canal Crossing match ~217 s at zoom 0.49,
  busiest frame 98 508 vertices, units drawn max 8):
  - **Upload collapsed; it was never the dominant cost.**
    `upload_ms` mean 3.30 ms, flat vs construction
    (corr(nano, upload) = âˆ’0.05). Dirty-band upload works.
  - **`present_phase_ms` is ~95% of present and is the bound:**
    72.7 ms mean over active seconds; 34.1 ms at `nano=0`
    (20.0 FPS) vs 132.4 ms at `nano>=150` (6.8 FPS);
    corr(nano, present_phase) = 0.797, corr(nano, draw) = âˆ’0.13,
    tick 0.40 ms, draw ~11 ms flat. Overall FPS ~14.4 avg â€” no
    improvement vs TA01, as expected once upload is excluded.
  - `up_bands=` logged `0/0` all session (recording bug: the
    per-frame band counts were reset between present and the
    statistics roll). The PSS-only recorder and corrected report
    heading worked as intended (`perf.log` appended new-format
    windows; PSS ~838â€“1017 MB in match). Native log file is
    appended across sessions (TA01 + TA02 in one file, new header
    per process) â€” segment by header/format when analyzing.
  - Research into BAR/Recoil optimization is recorded in
    `research.md` (repo root): presets/budgets, `MaxNanoParticles`,
    potato detection, ROAM, icon LOD, CUS GL4 batching, half-res
    distortion with skip-when-empty, profilers read back
    non-blockingly â€” mapped to our candidates in priority order.
- **TA03 changes (this push):** split `present_phase_ms` into
  `pdraw_ms` (layer draws before finish), `pfinish_ms`
  (touch/placed/OA/cursor/capture to the swap) and `swap_ms`
  (`SDL_RenderPresent` itself) via new accumulated phase times in
  `finish_match_layers`; fixed `up_bands=` recording with
  persistent members reset at match-present entry (magnified
  presents honestly log `0/0`). Diagnostics only â€” no behavior
  change. Touched files syntax-checked with the NDK clang; CI is
  authoritative. Next TALogs read: which sub-phase owns the
  ~130 ms construction-second present.
- **TA03 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 11:19 Manila; build 30 / `9d1dc2ba`; session from
  03:16:12 UTC, match ~140 s of stats, busiest frame 247 448
  vertices â€” 49 964 sprites â€” at zoom 0.25, units drawn max 5):
  - **`pdraw_ms` owns construction cost:** 27.7 ms mean at
    `nano=0` (27.3 FPS) vs 100.5 ms at `nano>=150` (7.7 FPS);
    corr(nano, pdraw) = 0.702, corr(nano, draw) = 0.184.
  - `pfinish_ms` small (2.52 ms mean; 10.2 ms in the nano>=150
    subset) and **`swap_ms` ~1.1 ms flat â€” the swap does not
    block.** Upload ~2.8 ms, tick 0.40 ms, draw ~10 ms.
  - `up_bands=` still `0/0` all session: consistent with the
    magnified accelerated path (zoom > 1 while building) uploading
    no world tiles; the zoom 0.25 busiest frame is only a snapshot
    (overview seconds show ~0.25-style cheap presents too).
    `pdraw` covers clear + scale modes + HUD strips + the world
    draw (`draw_scaled_world` incl. prescale target switches in
    the magnified path) â€” TA04 splits the world draw out.
- **TA04 changes (this push):** log `mag=`/`zoom100=` per second;
  time the world draw itself as `wdraw_ms` (both accelerated and
  standard present paths); magnified presents now report their
  overlay-stale-band count in `up_bands=`. Diagnostics only.
  Also recorded: ccache populated by run 47975632297 (1 246
  compilations cached, 0% hits cold as expected); TA04 is the
  first run that should hit it.
- **TA05 correction (next push, built in parallel with TA04):**
  Android draws the accelerated card's pictures directly with
  LINEAR instead of sharp-bilinear prescaling
  (`accelerated_card_scale` returns linear on `__ANDROID__`).
  Inspection of the magnified path: at fractional scales the
  prescale path fills an enlarged render target (target switches
  per tile, factorÂ² texels) and draws it back scaled, for both
  the world (`draw_scaled_world`) and HUD strips (`sharp_draw`),
  every frame â€” the only structural difference between the
  ~20 ms overview presents and the ~100 ms construction presents
  in TA03, and the Recoil lesson (separate, cheaper auxiliary
  passes; potato budgets) applied. Scene/overlay uploads measured
  ~3 ms and nano draw is flat, so no upload or particle changes
  are justified yet. Tradeoff is explicit: slightly softer
  fractional-scale scaling on Android for frame time; desktop
  prescale unchanged. Publish order: TA04 (diagnostics) first
  for device validation, then TA05 on identical protocol â€”
  compare `wdraw_ms`/`pdraw_ms`/FPS at the same zoom/activity.
  No improvement claimed without TA05 TALogs.
- **TA04+TA05 device measurements** (TALogs via rclone
  `gdrive:TALogs`, shares 2026-12-08 11:45â€“12:38 Manila; TA04
  session 03:43:10 UTC, TA05 sessions 04:32:29 + 04:36:47 UTC â€”
  all in the newest ZIP's appended native log):
  - **The magnified accelerated path never ran** (`mag=0` in every
    TA04/TA05 second, even at zoom100 260â€“340 while building).
    The actual presenter is `present_full_match_layers`
    (Full presenter over the Legacy CPU canvas): it uploads the
    keyed overlay (not world tiles â€” hence `up_bands=0/0`), and
    its executor world draw is not covered by TA04's `wdraw`
    timing in the accelerated/standard paths (`wdraw_ms=0.00`
    throughout). The TA03 "magnified prescale" hypothesis is
    superseded by this presenter identification.
  - **TA05 verdict: no construction improvement.** TA04
    construction (`nano>=100`): present 91.8 ms, pdraw 84.7 ms,
    10.6 FPS. TA05a: 107.4 / 100.8 ms, 8.6 FPS. TA05b: 107.8 /
    99.8 ms, 8.4 FPS. Prescale bypass only shrank `pfinish_ms`
    (3.5 â†’ 1.3â€“1.8 ms mean; HUD strips were its only real cost).
    Sessions differ in length/scene, so small deltas are not
    claimed either way; the ~100 ms construction `pdraw` is
    unchanged. The correction is kept (small finish gain, no
    measured harm) but was not the bound.
  - **Remaining owner, precisely:** inside
    `present_full_match_layers`, between `present_start` and
    `finish_match_layers`: batch build (terrain/fog/water/
    model-stage appends into `full.frame`) + `executor.execute`
    (SDL_RenderGeometryRaw runs over those batches) + overlay
    draw. `swap_ms` ~1 ms and `pfinish_ms` small in all sessions.
  - **Next (TA06 candidate, one batched change):** log the Full
    presenter's existing accumulated `build_ns`/`execute_ns`
    (and executor draw-call/target-switch count deltas) in the
    Android frame stats, then attack the larger of build vs
    execute (batch coalescing/cache, target-switch reduction,
    or quad-count reduction at zoom) â€” a correction, not another
    broad diagnostic expansion. Identical protocol/zoom A/B.
- **TA06 changes (this push):** log the Full presenter's
  already-accumulated per-frame times as per-second means â€”
  `fbuild_ms` (terrain/fog/painters batch build), `fstage_ms`
  (sprite/model stages), `fexec_ms` (card executor call),
  `ffx_ms` (effects pass) â€” plus executor `ecalls=`/`eswitch=`
  (draw calls and target switches per second) from
  `Executor::counts()`. No new hot-path timing; the accumulators
  already existed in `FullPresentation`. This is the last
  diagnostic split: TA07 corrects whichever of build/execute
  owns the ~100 ms construction `pdraw`.
- **TA06 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 13:36 Manila; build 34 / `fab5bec3`; session from
  05:33:02 UTC, 163 active seconds, busiest frame 105 217 vertices):
  - **Effects pass (`ffx_ms`) is the zoomed-in construction/D-gun
    cost â€” the user's particle discovery, confirmed:** at
    `nano>=100`, ffx mean 75.5 ms vs 7.2 ms at `nano=0`
    (corr(nano, ffx) = 0.763, the strongest correlation);
    worst seconds 120â€“124 ms at zoom100=400 with fbuild ~8 ms,
    fstage ~6â€“19 ms, fexec ~2 ms. Mechanism in code: distortion
    pass (`Pass::world`) does `SDL_RenderReadPixels` of the
    effect bounds (**waiting for the card**), converts, processes
    pixels on CPU, re-uploads â€” cost âˆ bounds area. D-gun fire
    and nano lathes are heat sources, so they trigger it.
  - **Second regime at zoomed-out overview** (tâ‰ˆ90â€“110 s,
    zoom100â‰ˆ43): fbuild ~55â€“59 ms + fstage ~57â€“65 ms dominate
    (~120 ms combined) even at `nano=0`; fexec ~10 ms,
    ecalls ~2 400â€“2 800/s. Executor execution itself is cheap
    in both regimes (fexec 1.5â€“11 ms throughout).
  - Overall TA06: 13.1 FPS avg; construction 7.0 FPS. No
    improvement claimed (diagnostics build, as designed).
- **TA07 correction (this push):** on Android, when the effects
  bounds exceed 1/8 of the battlefield, the Full present falls
  back from the distortion world pass to the light pass (no
  readback; additive lights kept, heat distortion dropped for
  that frame). Small localized effects keep distortion.
  Desktop unchanged. Overview fbuild/fstage regime is the
  next target (TA08 candidate: batch caching keyed by
  camera/zoom/fog, or far-zoom quad reduction) after TA07
  TALogs confirm the ffx drop on the identical protocol.
- **TA07 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 15:04 Manila; build 35 / `1de2d00e`; session from
  07:02:38 UTC, 69 active seconds, busiest frame 75 797 vertices):
  - **Construction seconds improved:** `nano>=100` present
    132.3 â†’ 98.6 ms, `pdraw` 121.9 â†’ 90.3 ms, `ffx` 75.5 â†’ 58.3 ms
    mean, FPS 7.0 â†’ 9.4 (TA06 â†’ TA07, different session lengths/
    scenes, so treat as directional). Idle also better
    (present 60.5 â†’ 39.0 ms). This is the first measured
    construction-present improvement in the series.
  - **But worst zoomed-in seconds still spike:** ffx 106â€“127 ms
    at zoom100 343â€“400 with small bounds (below the 1/8 area
    threshold) â€” the readback *sync wait*, not area, dominates
    there. corr(nano, ffx) still 0.775.
- **TA08 correction (this push):** on Android the light-pass
  fallback also applies whenever zoom â‰¥ 2.0 (distortion readback
  only survives at low zoom with small bounds). Same fidelity
  tradeoff as TA07, extended to close-up views where TA07
  TALogs still spiked. Overview fbuild/fstage (~120 ms at
  zoom 0.43 in TA06; milder in TA07's shorter session) remains
  the following target. No improvement claimed until TA08 TALogs.
- **TA08 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 15:35 Manila; build 36 / `b9beb479`; session from
  07:32:47 UTC, 95 active seconds, busiest frame only 22 106
  vertices â€” a focused zoomed-in test):
  - **Worst-case ffx fell, means are not comparable:** worst
    construction second ffx 126.6 (TA07) â†’ 98.8 ms (TA08);
    `nano>=100` means ffx 58.3 â†’ 94.0 ms and FPS 9.4 â†’ 6.7 are
    *not* an apples-to-apples regression claim â€” TA08's session
    was sustained zoomâ‰ˆ3.3 construction (zoom100 326â€“331 in
    nearly every bucket) vs TA07's mixed zoom. corr(nano, ffx)
    = 0.913, the strongest yet. Idle seconds: 20.1 FPS.
  - **Light pass is still expensive at close zoom:** ffx ~94 ms
    mean in construction seconds even with no readback â€” the
    per-pixel composition over the bounds (plus surface fill +
    texture upload) dominates once the sync wait is removed.
- **TA09 correction (this push):** Android effects-pass governor
  â€” if the previous frame's effects pass took >40 ms, skip the
  pass for the next 30 frames, then probe again
  (`effects_cooldown` in `FullPresentation`). Heavy effect
  moments thus cost occasional skipped lighting frames instead
  of sustained 90â€“125 ms frames; light moments are unaffected.
  Desktop unchanged. Overview fbuild/fstage follows after TA09
  TALogs. No improvement claimed until measured.
- **TA09 governor superseded same day by the bulk fix (next
  bullet):** TA07 (area cap) â†’ TA08 (zoom gate) â†’ TA09 (skip
  governor) were incremental thresholds chasing one root cost:
  the CPU effects pass itself (readback + per-pixel composition
  over the bounds, 75â€“124 ms at zoomed-in views). The user
  correctly flagged these as inefficient piecemeal fixes.
- **Bulk fix (this push, published as TA09):** on Android the
  Full presenter's effects pass is skipped outright
  (`skip_effects_pass` always true under `__ANDROID__`; the
  governor cooldown field/arming removed). Effect sprites and
  stages still draw via the normal batches; only the CPU
  lighting/heat-distortion overlay is dropped on Android, as
  a lowest-preset mobile port drops it. Desktop unchanged.
  Expected: `ffx_ms` â‰ˆ 0 at all zooms on Android. Published
  as the next counter number (TA09) â€” the governor build
  (commit `abd5df8a`, CI run 48012190522) is not published and
  consumes no number. No improvement claimed until TALogs.
- **TA10 changes (this push):** far-zoom append culls on Android â€”
  sprite/lit-sprite emits whose screen size is under 1Ã—1 px are
  skipped (saves fog-cover work and page lookups per sprite),
  particle pixel-squares under 1 px are skipped, and water
  moved-art terrain re-appends are skipped below zoom 0.75
  (ripples are sub-pixel there). All invisible at those zooms;
  desktop unchanged. Targets the TA06/TA09 overview regime
  (`fbuild`+`fstage` ~120â€“230 ms at zoom 0.29â€“0.47). Terrain/fog
  batch caching proper remains the following candidate if
  culls are insufficient. No improvement claimed until TALogs.
- **TA09 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 16:35 Manila; build 38 / `51e5fc45`; session from
  08:31:33 UTC, 171 active seconds, busiest frame 191 606
  vertices / 41 372 sprites):
  - **Bulk skip confirmed:** `ffx_ms` â‰ˆ 0.0â€“0.1 ms in all seconds
    (worst second in session: 0.08 ms). Construction
    (`nano>=100`): present 129.9 â†’ **46.5 ms**, pdraw
    121.1 â†’ 38.6 ms, **FPS 6.7 â†’ 17.1** vs TA08 (and 7.0 in TA06).
    corr(nano, present) = âˆ’0.008 (was 0.73â€“0.91): construction
    no longer costs present time at zoomed-in views. This is
    the largest measured improvement in the series, with the
    honest caveat of differing session composition (TA09 ran
    zoomâ‰ˆ3.0 construction throughout vs TA08's sustained zoom).
  - **Remaining bound is the zoomed-out overview:** at
    zoom100â‰ˆ29â€“47 (tâ‰ˆ80â€“90 s) fbuild+fstage reach ~230 ms
    combined (present up to 257 ms, 3.5 FPS) even at `nano=0`.
    Next correction (TA10): cache terrain/fog batch appends
    keyed by camera/zoom/fog state (static overview rebuilds
    identical batches every frame), and/or far-zoom stage
    reductions â€” targeted after inspecting the append sites.
- **TA10 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 17:54 Manila; build 39 / `c3770cb4`; session from
  09:50:29 UTC, 205 active seconds, busiest frame 36 257 vertices):
  - **Construction gains from TA09 retained:** `ffx_ms` â‰ˆ0.1 ms
    throughout; `nano>=100` present 54.0 ms / 13.7 FPS (TA09:
    46.5 ms / 17.1 FPS â€” different session, units_drawn grew to
    12 and draw/upload rose slightly); corr(nano, present)
    = 0.059. No construction regression from the culls.
  - **Overview culls unproven:** the session never zoomed out
    (zoom100 stayed 218â€“361; no zoom<100 segment), so the TA09
    overview worst case (fbuild+fstage ~230 ms at zoom100â‰ˆ29)
    has no TA10 comparison. Worst TA10 fbuild/fstage seconds
    are ~30/38 ms at zoom â‰ˆ2.5.
  - A zoomed-out hold segment (~1 min at zoom100 <100) is
    needed to validate TA10; terrain/fog batch caching remains
    the following candidate if culls prove insufficient there.
- **TA11 changes (this push):** (1) planning-site cull â€” feature
  sprites under 2Ã—2 screen px at the current scale are not
  planned on Android (saves compose blits *and* stage emits/
  uploads, unlike TA10's presenter-side cull); (2) Android
  scaled frame at 85% of the window (`scaled_frame_size` no
  longer returns empty under `OA_TOUCH_FIRST` on Android; safe
  insets now always applied) â€” every pixel-proportional cost
  (compose draw, batch spans, uploads, fragments) shrinks ~28%,
  at slight upscale softness. Desktop unchanged. Batch caching
  of terrain/fog appends deferred: fbuild already fell to
  ~11 ms after TA10 culls, and its key (fog/water/target state)
  is correctness-risky for ~10 ms. No improvement claimed
  until TA11 TALogs on identical protocols.
- **TA10 overview retest** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 18:08 Manila; build 39 / `c3770cb4`; session from
  10:06:57 UTC, 26 active seconds all at zoom100<100, busiest
  frame 210 914 vertices / 45 623 sprites):
  - **fbuild collapsed at overview:** mean 10.6 ms (TA09 overview
    worst seconds ~118 ms) â€” water moved-art skip + sprite
    culls removed most batch-build work at far zoom.
  - **Remaining overview cost is stages + CPU compose:**
    `fstage_ms` mean 59.7 ms (worst 102 ms), `draw_ms` mean
    47.0 ms, `fexec` 7.6 ms, `ffx` 0.1 ms. Overview mean FPS
    7.7 (worst second 3.0, a pfinish spike 90 ms outlier).
    Feature/unit sprite appends at sub-2px sizes still dominate
    fstage; TA11 candidate: cull feature sprites under ~2 px
    at the draw-list planning site (`plan_sprite_feature`),
    Android-only, which saves both compose blits and stage
    emits; terrain/fog batch caching after that if needed.
- **TA11 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 18:59 Manila; build 41 / `a8f0245a`; session from
  10:56:09 UTC, 86 active seconds, busiest frame 252 415 vertices
  / 56 096 sprites at zoom 0.17):
  - **Overview improved on the cull/scale targets:** at
    zoom100<100 (n=20 vs TA10 retest n=22), mean FPS 9.27 vs 7.66
    (median 8.2 vs 7.1), `draw_ms` mean 27.2 vs 47.0 (median 28.9
    vs 49.1, âˆ’41%), `fstage_ms` mean 39.6 vs 59.7 (median 39.6 vs
    62.7, âˆ’37%) â€” despite TA11â€™s busiest frame being denser
    (56 096 vs 45 623 sprites).
  - **`fbuild`/`fexec` higher at overview, scene-confounded:**
    mean 22.1/12.2 vs TA10 retest 10.6/7.6, with `ecalls` median
    3740 vs 3048 (busier camera/panning, denser area), so
    `present_ms` median is ~flat (82.6 vs 84.9). Not attributed
    to the TA11 changes; terrain/fog batch caching during pans
    is the next candidate if a static-hold comparison confirms
    build cost.
  - **Construction retained:** nanoâ‰¥100 at zoomâ‰¥200 median
    16.3 FPS (TA10 session mean 13.7, TA09 17.5), `ffx_ms` â‰¤0.1
    throughout, corr(nano, present) = 0.059. No regression.
  - Physical window still logs 2712Ã—1220 (scaled frame is the
    render target underneath); touch accuracy / 85% upscale
    softness are user judgments, not in the logs.
- **TA12 changes (this push): diagnostics sub-split, no behavior
  change.** TA11 overview left `fbuild` (~22 ms, camera-confounded)
  and `fstage` (~40 ms) un-split, so the next bulk fix cannot be
  aimed yet. The Android frame-stats line gains seven sub-timers:
  `fbterr_ms` (terrain appends), `fbfog_ms` (unseen/masked/fog-over
  appends), `fbmov_ms` (moved-art appends), `fbworld_ms` (painter
  quads) inside `fbuild_ms`, and `stprep_ms` (stage prepare),
  `stemit_ms` (sprite/model emit), `stupl_ms` (page uploads)
  inside `fstage_ms`. Timers only; desktop behavior unchanged.
  TA12 TALogs on the same two protocols will name the owning
  bucket, and the following build bulk-fixes that bucket
  (fog-append caching, terrain batch caching, stage-emit or
  upload work) instead of guessing.
- **TA12 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 20:18 Manila; build 44 / `77e41322`; session from
  12:15:52 UTC, 85 active seconds, busiest frame 256 468 vertices
  / 55 910 sprites at zoom 0.17):
  - **`stemit` owns `fstage`:** overview `fstage_ms` mean 43.5 =
    emit 43.2 + prep 0.22 + uploads 0.09. Page uploads are already
    incremental and negligible at every zoom; the emit loop
    (per-sprite page lookup, fog cover, quad; model emits; water
    objects per draw) is the stage cost.
  - **`fbterr` owns the timed build at overview:** `fbuild_ms`
    mean 23.1 = terrain 11.5 + fog 4.0 + residual 7.4 (moved-art
    and painter quads ~0). The moved-target path replans at
    texel zoom â‰¥1, so far levels/mosaics do not apply and level-0
    tiles append over the whole visible map (~25k tiles at
    zoom 0.16).
  - **Residual scales with the water-art grid:** at zoomâ‰¥200 the
    untimed residual is 13.5 of fbuild's 14.4 ms â€” ~12.0 ms
    constant at static zoom 257, less at zoom 397 (smaller rect),
    ~5.5 median at overview. `art_motion` runs every frame in the
    build region untimed, and its result was empty in every TA12
    second (`fbmov_ms` = 0.00 throughout): computed for views
    with no sea in rect, and at zooms where Android already culls
    its only terrain consumer.
  - Timers caused no regression (same scene scale as TA11;
    session variance only). `ffx_ms` still â‰ˆ0.06.
- **TA13 changes (this push):** (1) `art_motion` pre-check in
  `renderer_water_classic.cpp` â€” if no attribute cell in the rect
  (widened by grid spacing, cell, and the depth row's sea offset)
  is below sea level, return the empty motion without building
  the sine/depth grid. Semantics-preserving: those points' depth
  weights are all 0 and the old code returned the same empty
  motion after computing them. (2) `fbart_ms` timer around the
  `art_motion` call so TALogs prove the residual owner and the
  saving. (3) `stemit` split into `stspr_ms` (sprite emits),
  `stmod_ms` (model emits + shadows), `stwt_ms` (water objects +
  surface) to aim the following emit-loop fix. Terrain batch
  caching remains a candidate after the emit split lands.
- **TA13 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 20:57 Manila; build 45 / `d33b3bbb`; session from
  12:55:42 UTC, 44 active seconds, busiest frame 249 218 vertices
  / 54 100 sprites at zoom 0.17):
  - **Art-motion skip confirmed, residual owned:** at zoomâ‰¥200
    `fbart_ms` is 0.02â€“0.03 (pre-check only), `fbuild_ms` fell
    14.42 â†’ 1.57 mean and the untimed residual 13.5 â†’ 0.67;
    present 54.0 â†’ 34.6 ms, FPS 14.1 â†’ 19.7 (nanoâ‰¥100 at zoomâ‰¥200:
    13.9 â†’ 19.8 FPS). Where the rect has sea and zoom >0.25 the
    grid still computes (`fbart` up to 4.5 ms at zoom 0.77) â€”
    intended, the stages use it there.
  - **`stemit` split:** zoomed-in stage cost is model emit
    (`stmod` 18.4 of 22.3 ms at zoomâ‰¥200; sprites 3.0, water 0.7).
    At overview sprites own it (`stspr` mean 24.2 / median 28.2,
    `stmod` 11.4, `stwt` median 2.1 with shore-second spikes to
    ~27 ms), plus ~3.6 ms loop overhead (`stres`: the extra
    sea-bed scan over the whole draw list when no surface draws).
  - Overview totals like TA12 (present ~91 ms; the art saving
    there is small because detail=0 already skipped the grid at
    zoomâ‰¤0.25 and the remaining grid seconds are sea views).
- **TA14 changes (this push): emit-loop fast paths, all
  semantics-preserving.** (1) `greyed_cover` single-tile fast
  path in `full_fog.cpp`: a rect inside one wholly seen tile
  returns `Cover::none` without placing tile edges/pieces (the
  loop reached the same result through its one iteration). (2)
  Sprite cell cache in `SpriteFrame::Impl`: the last resolved
  (key, mode) cell is reused while no page was evicted since it
  was placed â€” feature rows repeat frames, so the page hash
  lookup, card-page hook, and duplicate `placed` record happen
  once; finish()'s eviction take-back makes a stale reuse
  unable to draw. (3) Emit loop single pass when no water
  surface is drawn: sea-bed draws are then impossible by
  construction, so the list emits in order with shadows/surface
  inserted at the ground-pass boundary instead of scanning the
  whole list beforehand. `stmod` deep work (polygon gather/
  clip pipeline) and terrain batch caching remain queued â€”
  stmod is now the top zoomed-in bucket and needs its own
  measured pass.
- **TA14 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 21:26 Manila; build 46 / `563b04b7`; session from
  13:24:54 UTC, 33 active seconds, busiest frame 253 487 vertices
  / 56 198 sprites at zoom 0.17, **zero sprite-page overflow
  drops**):
  - **Sprite fast paths work at overview:** zoom<100 `stspr_ms`
    mean 18.31 (median 21.66) vs TA13 24.23 (28.20), âˆ’24%;
    `stres` 2.99 vs 3.64 mean (single-pass loop); present mean
    83.4 vs 91.3 ms, FPS mean 9.65 vs 8.83. Cleanest subset
    zoom<25 is flatter (stspr 26.4 vs 29.0, present ~96 vs ~99)
    â€” small n and shore seconds (`stwt` spikes to 28.8 ms at
    zoom 0.39 near sea) dominate the variance there.
  - **Zoomed-in unchanged as designed:** present 33.7 ms / FPS
    20.3 at zoomâ‰¥200 (TA13: 34.6 / 19.7); nanoâ‰¥100 zoomâ‰¥200
    20.4 FPS. `stmod` still owns it: 17.1 of 19.9 ms `stemit`.
  - No wrong-cell or overflow artifacts in the log (0 overflow
    lines); cell-cache eviction guard held.
- **TA14 + Enhanced/Lighter settings test** (TALogs via rclone
  `gdrive:TALogs`, 2026-12-08 21:48 Manila; build 46; session
  from 13:45:24 UTC, 61 active seconds; preferences file grew
  10653 â†’ 10806 bytes): the log shows the renderer switched to
  **Software** in the menu (`graphics: renderer Software` at
  ~83 s in, before the match), so the Full presenter never ran
  (`fbuild/fstage/fexec/ecalls` all 0; `present_ms` ~10 ms from
  dirty-band upload + finishing, `draw_ms` ~30 ms CPU canvas).
  Whether by the user's hand or the settings dialog flow, this
  is a presenter A/B, not a clean Enhanced-only test:
  - Zoomâ‰¥200 (n=33): present 10.0 vs TA14 33.7 ms, FPS 23.1 vs
    20.3 despite `draw_ms` 30.0 vs 11.3 â€” net frame faster.
  - Zoom 50â€“99 (n=13, the deepest this session went; **no
    zoom<50 seconds**): present 12.6 ms, FPS 17.9 vs TA14's
    ~47â€“71 ms present at the same zooms.
  - Deep overview (zoomâ‰ˆ16) on Software is **untested** â€” the
    next device run must hold zoom100<25 on Software before
    any default-renderer change. Enhanced/Lighter's own effect
    is confounded by the presenter switch (body LOD also
    disables thread-gather); retest with renderer left on
    Legacy 3D to isolate it.
- **User clarification (2026-12-08 ~21:55 Manila):** the
  Software renderer, Lighter far units, and an FPS limit of 65
  were set deliberately in that session; full zoom-out is
  unavailable on Software. Confirmed in code:
  `detail_zoom_floor()` (`runtime_camera.cpp`) returns
  `kMinFullBattlefieldZoom` (0.5/3 â‰ˆ 0.167) only under
  `full_presentation()`, else `kMinBattlefieldZoom` (0.5) â€”
  Software and Hardware 2D both floor at zoom 0.5, so neither
  can replace the Full presenter for deep overview. Software
  remains a valid user preference for zoomâ‰¥0.5 play (faster
  present), just not a default. Defaults already use dots for
  far units (`zoomed_out_units{dots}`,
  `zoomed_out_after{unit_size}`), so the untested lever is
  Enhanced + Lighter (body LOD) on the Legacy 3D presenter.
  Next device test: renderer back to Legacy 3D, Enhanced Mode
  on, Lighter far units on, both protocols.
- **TA14 + Enhanced/Lighter on Legacy 3D** (TALogs via rclone
  `gdrive:TALogs`, 2026-12-08 21:58 Manila; build 46; session
  from 13:56:29 UTC, 69 active seconds, busiest frame 253 119
  vertices / 55 809 sprites at zoom 0.17; renderer asked and
  started as Legacy 3D; a 13:55:32 UTC stub session had 0
  active seconds):
  - **Deep overview (zoom<25, n=11):** present mean 84.5 vs
    TA14-default 96.5 ms (âˆ’12%), FPS 8.79 vs 7.55, `stmod`
    9.61 vs 11.07 (âˆ’13%), `stemit` total 37.8 vs 46.6 ms.
    Directionally positive for body LOD, within scene variance.
  - **Zoomed-in unchanged:** present 33.5 vs 33.7 ms, FPS
    20.4 vs 20.3 at zoomâ‰¥200 (large units â†’ full-quality LOD;
    thread-gather tradeoff not visible either way).
  - Overview <100 overall: present 78.3 vs 83.4 ms. Remaining
    deep-zoom costs: `stspr` ~21.5, `fbterr` ~14.2, `fexec`
    ~13.4, `stmod` ~9.6 ms â€” Enhanced/Lighter alone does not
    reach 30 FPS at overview. Whether Enhanced was actually
    on in this session is unconfirmed (no settings lines in
    the log; prefs 10806 â†’ 10807 bytes).
- **TA15 changes (this push): SDL_GPU probe + settings in stats +
  texture cache.** (1) `open_device` (`renderer_live_gpu.cpp`):
  after the two existing creation failures, log the SDL GPU
  driver list, then retry device creation with the SDL 3.4
  optional-feature properties disabled (clip distance, depth
  clamping, indirect-first-instance, anisotropy â€” all-off, then
  clip+depth only). This is the documented workaround for
  Android Vulkan drivers lacking those features (SDL issue
  #13046; PR #13016 in SDL 3.4, bundled here). A device made
  this way is used as-is; stages needing a disabled feature
  fail their own checks and the tier steps down to Legacy as
  today. The same retry also lives in the shared
  `create_gpu_device` (`render-probe/graphics_cards.cpp`), so
  the startup probe path gets it even when a cached step-down
  record keeps the turned-view check from running. (2) Frame stats gain `enh=`/`light=`/`rend=` (Enhanced
  Mode, Lighter far units, asked renderer enum) so TALogs
  self-describe settings. (3) Texture placement cache in
  `ModelDrawScratch` (last sprite+flat+bright reused while no
  page evicted) + `prefer_body_page` already-preferred early
  out â€” a unit's polygons share one texture, so placement runs
  once per run of repeats instead of per polygon. Scissor/mesh
  caches were scoped and dropped (~0.1 ms class, not worth the
  churn); terrain batch caching waits on the probe verdict.
- **TA15 probe result** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 22:32 Manila; build 48 / `d8792a76`; session from
  14:30:02 UTC, 78 active seconds; a 14:29:39 stub preceded it):
  - **GPU device created:** `gpu device retry with optional
    features disabled: created`, renderer asked and started as
    Full 3D, and `Full 3D self-check: 1152 vertices placed in
    163 ms, as the processor places them` â€” placement matches.
    The Mali driver lacked an optional feature; disabling
    features unblocked creation (SDL issue #13046 pattern).
  - **But no turned-view frame ran:** all 78 active seconds
    have `fbuild>0` (Full presenter over Legacy canvas); the
    live GPU renderer only presents turned views, which need
    the **Unlocked camera** setting + a tilted angle. Next
    device test: Graphics â†’ Unlocked camera on (Renderer Full
    3D already set), tilt the view, share TALogs.
  - **Settings now self-describe:** every stats line reads
    `enh=0 light=1 rend=3` â€” **Enhanced Mode was off** in all
    recent tests (Lighter far units on but inert without it),
    so the TA14-enhanced deep-zoom delta was variance, and
    the Enhanced+Lighter test is still outstanding.
  - TA15 build vs TA14 (same settings, Full presenter):
    zoomâ‰¥200 present 30.8 vs 33.7 ms, FPS 23.1 vs 20.3
    (texture cache + variance); overview present 83.7 ms
    (n=15) vs 83.4 â€” texture cache is minor at overview as
  scoped. No overflow drops.
- **TA15 long session, twist attempt** (TALogs via rclone
  `gdrive:TALogs`, 2026-12-08 22:50 Manila; build 48; session
  from 14:35:59 UTC, 207 active seconds, `enh=0 light=1
  rend=3`): device retry created again, renderer Full 3D, but
  **zero turned-view seconds** (all 207 active seconds are
  Full presenter, `fbuild>0`) â€” on TA15 the two-finger twist
  is ignored outside photo mode and the tablet layout has no
  photo-mode entry, exactly the gap TA16 closes. Session
  otherwise matches TA15 baselines (zoomâ‰¥200 present ~31 ms).
  Awaiting TA16 (twist â†’ `orbit_live_view`) TALogs with the
  view actually turned.
- **TA16 device measurement** (TALogs via rclone `gdrive:TALogs`,
  2026-12-08 23:09 Manila; build 49 / `788668d3`; session from
  15:08:03 UTC, 36 active seconds, `enh=0 light=1 rend=3`):
  - **Twist works:** device created again via retry, self-check
    passed (1152 verts, 146 ms), and from tâ‰ˆ3.3 s the user
    twisted â€” 34 of 36 active seconds are live-renderer frames
    (`fbuild=0`, `ecalls=0`, `present_ms` ~7â€“9 ms).
  - **But CPU scene prep is catastrophic on phone:**
    `draw_ms` ~420â€“520 ms every live frame (1282 ms first live
    frame), FPS ~2. The live path builds its GPU scene
    (terrain mesh + flattened models) on the CPU per frame in
    the draw phase; present itself is cheap. Full-presenter
    seconds before the twist: present ~30 ms, FPS ~20â€“25.
  - Next: sub-time the live scene build (terrain generation vs
    model flattening vs uploads) and cache what's static
    (terrain mesh per map/rect); the turned view is unusable
    at 2 FPS regardless of the fast present.
- **TA16 second session + RA2 reference inspection**
  (2026-12-08 ~23:15 Manila): the 15:13:22 UTC session (build
  49, 33 active seconds, `enh=1 light=1 rend=3` â€” Enhanced
  finally on) twisted at tâ‰ˆ3.3 s; 32/33 seconds live, `draw_ms`
  mean 590 ms (worse at overview: live zoom<100 present 54 ms),
  FPS ~1.6. Enhanced did not rescue live prep. RA2 reference
  (user's `RA2AndroidPort-private`, newest branch
  `fix/yuri-maps-powers-50` @2df49708, cloned read-only to
  `E:\Temp\ra2-inspect`): their FPS audit + `iso_renderer.cpp`
  show a **cached terrain draw list** (painter order, projected
  positions, texture slots resolved once per map/palette;
  per frame only viewport culling + `SDL_RenderCopy` per
  visible tile: 0.2â€“0.6 ms/frame on the same POCO model),
  prewarmed/pinned texture cache, and stage timers everywhere.
  Their known remaining cost is per-frame dynamic draw-order
  sort/allocations. TA17+ candidates from this: terrain list /
  segment caching (static parts), live scene-build sub-timers
  with static terrain caching, and allocation-free emit lists.
- **TA17 changes (this push): twist gated on Unlocked camera.**
  The two-finger twist now only turns the view in normal play
  when the Unlocked camera setting is on (snapshot via
  `TouchSettingsSeen.unlocked_camera`) with a turned-view
  renderer asked â€” the setting is the toggle the user asked
  for (off = no angle changing in normal play; photo mode
  twist unchanged). Render-scale as a user setting (100/85/70,
  replacing the hardcoded Android 85%) is queued next with the
  terrain cache work, since optimizing the engine instead of
  resolution is the user's stated preference.
- **TA16 changes (this push): two-finger twist orbits in normal
  play.** User cannot tilt on touch: normal-mode orbit is an
  Alt+drag chord (`pointer.camera-orbit` defaults
  Alt+MouseLeft/Middle) and no touch gesture produces Alt;
  Photo Mode (two-finger twist) is only in the phone-menu sheet,
  which the tablet layout (this device classifies tablet) never
  opens. Fix: `TouchDispatchAccess::thresholds` now enables
  `twist_degrees` outside photo mode when a turned-view
  renderer is asked (Legacy 3D / Full 3D), and normal-mode
  `twist_moved` routes to the new `Runtime::orbit_live_view`
  (same orbit + place pull/restore transitions as the mouse
  drag; locked/unlocked angle limits apply inside `orbit()`).
  Yaw twist alone activates `live_renderer_active()`, so the
  GPU turned view TA15 unblocked is reachable on touch. Pitch
  on touch remains photo-panel territory.
- **Upstream-path analysis (2026-12-08 ~21:40, requested
  inspection): why an old game still drops frames here.** The
  Android port never takes upstream's fast paths:
  - **Full 3D (turned-view SDL_GPU) never starts:** `open_device`
    (`renderer_live_gpu.cpp`) tries properties-based creation
    then explicit Vulkan/SPIR-V; both fail on device
    (`No supported SDL_GPU backend found!; explicit vulkan
    device: SDL_HINT_GPU_DRIVER vulkan unsupported!`), so the
    game falls back to Legacy 3D + Full presenter over the CPU
    canvas (`present_full_match_layers`): every frame CPU-builds
    terrain/fog/sprite/model batches, then the executor plays
    them through SDL. Desktop-class CPUs absorb that rebuild;
    the phone's does not (overview present ~83-91 ms).
  - The bundled `libSDL3.so` *does* contain the Vulkan GPU
    backend (loader strings `vkCreateInstance`,
    `vkEnumeratePhysicalDevices`, `libvulkan`), so creation
    fails at runtime negotiation on the Mali driver, not from
    missing code. A device probe (enumerate
    `SDL_GetGPUDrivers()`, per-driver `SDL_GPUSupportsProperties`
    + minimal-creation attempts, logged) is the next diagnostic.
  - **Enhanced Mode weak-hardware features are off by default:**
    `lighter_far_units{false}` (`engine_settings.hpp`), and
    `presentation_policy` gates body LOD on
    `enhanced && lighter_far_units`, distance markers on
    Enhanced. So full-detail models/sprites draw at every zoom.
    Note the tradeoff: body LOD on disables thread-gather
    (`prepare_start`/`take_prepared` return false), so net
    effect must be measured, not assumed.
  - Ranked next steps: (A) zero-code device test â€” enable
    Enhanced Mode + Graphics â†’ Lighter far units, TALogs
    compare `stmod`/`stspr` (expected overview win, zoomed-in
    neutral); (B) SDL_GPU probe build toward the Full 3D path
    (structural fix if the Mali driver negotiates); (C) queued
    local work â€” `stmod` per-draw overhead caches, terrain
    batch caching for static cameras; (D) only after A
    measures well, consider defaulting Enhanced+Lighter on for
    Android (picture-changing: markers/LOD are visible).

- **TA18 changes (this push): render-scale setting, terrain segment
  cache, dedicated app icon.** (1) New Graphics setting **Render
  scale** (100% / 85% / 70%) replacing the hardcoded Android 85%:
  `RenderScale` enum + stored word + dialog strip (LevelStrip after
  Lighter far units, enum position) + `rscale=` in frame stats;
  touch-first players' own file defaults to 85% (named files and
  desktop stay 100%, so existing behavior is preserved until the
  user changes it â€” engine optimization instead of a forced
  resolution cut, per user request). (2) Terrain segment cache in
  the moved-target branch of `present_full_match_layers` (RA2
  draw-list pattern): a repeated identical key (map/atlas/camera/
  zoom/origin/plan/target/scissor) replays the cached batches +
  vertices + indices instead of re-appending every tile; the cache
  only populates on a repeat, so pans pay nothing beyond the key
  compare. Cache cleared in `free_full_presentation`. (3) Dedicated
  launcher icon: PIL-generated star/chevron mipmaps (mdpiâ€“xxxhdpi,
  round + square), adaptive icon (color background + vector star
  foreground), manifest `android:icon`/`roundIcon` (none before).
  Live scene-build caching remains queued behind its sub-timers.

## TALogs issues addressed

- **User home unavailable for preferences:** `preferences.cpp`'s
  non-Windows branch required `$HOME` (XDG), which Android does not provide.
  Added an `__ANDROID__` branch using `SDL_GetPrefPath` (internal files
  directory) for the preferences file, data folder and documents folder;
  `oa-platform-preferences` links `SDL3::SDL3` on Android only.
- **Document-picker delivery crash:** the picker result is null-checked
  (`data == null`, `data.getData() == null`, cancelled result) before any
  use; no extras bundle is dereferenced.
- **No confirmation after folder selection:** a valid pick shows
  "Game files confirmed: N archive(s), including totala1.hpi"; an invalid
  one names exactly what is missing.
- **SDLActivity lifecycle interrupted by picking:** picking now happens in
  the launcher activity while the game is not running; the game activity
  is separate and never recreated by picker results.
- **Native startup failures invisible:** the handoff is logged; leftover
  `start` markers without `destroyed` are detected on the next launcher
  visit and surfaced ("previous game session ended unexpectedly") with the
  launcher fully usable. Successful rendering evidence still requires a
  device run â€” SDL/renderer init alone is not claimed as gameplay.
- **Revoked permission / moved folder:** the stored selection is
  re-validated on every resume; PLAY disables itself when validation fails.

## Tests

- Host JVM unit tests (`GameFilesTest`, JUnit 4) cover archive recognition,
  validation outcomes, discovery preference/depth/skip rules,
  tree-document-id â†’ device-path mapping (including unmappable provider
  ids), path redaction and incomplete-session detection. CI runs
  `:app:testDebugUnitTest` before the APK build.
- CI results for this change (verified 2026-12-07): "Android ARM64 APK" run
  `47832413414` on `android-development` (`a84eed7a`) â€” **success**:
  launcher unit tests pass, ARM64 debug APK builds and is published as
  artifact `total-annihilation-android-arm64-debug` (id 16065714206,
  expires 2026-12-21). The first attempt (`47831469078`) failed on
  `SDL_GetBasePath` returning `const char*` in SDL3; fixed in `a84eed7a`.
- The upstream "Portable build" workflow fails at its Configure step
  (AccessKit not bootstrapped, `cmake/OaAccessKit.cmake`) on this branch
  and on `main` alike; pre-existing and unrelated to this change.
- **Verified on device (2026-12-07, POCO X7 Pro):** launcher, All Files
  Access, auto-discovery (30 archives incl. `totala1.hpi`), native handoff,
  ~140 s game session, launcher reopen, diagnostics sharing. Still to
  exercise deliberately: a forced native crash (launcher recovery +
  `logcat.txt`/incomplete-session evidence) and repeated launches; and
  re-sharing diagnostics to confirm the restored native-log entries and
  the corrected preferences-file detection.

## Known remaining work

- Device follow-up: re-share diagnostics from the POCO X7 Pro and confirm
  `native-log.txt`, `logcat.txt`, the digest sections and
  "native preferences file: present"; force a native failure and confirm
  launcher recovery evidence.
- Performance: run the measurement plan above (menu, Canal Crossing,
  large battle; Full 3D vs Legacy 3D) and optimize only confirmed
  bottlenecks from the resulting `perf.log` windows.
- The in-engine Game files screen/importer (upstream shared code) still
  exists inside the game and is untouched; deciding how the launcher flow
  and the in-engine screen coexist on first run is a follow-up.
- `docs/android/PORT_STATUS.md` predates this work and overstates what was
  missing; refresh it after the first verified device run.


## Harness checkpoint (2026-12-10)

- CI-first harness architecture adopted: GitHub Actions runs every build,
  test and benchmark; the PC only orchestrates, retrieves artifacts and
  talks to the phone over ADB; the Poco X7 Pro remains the only mobile FPS
  authority. A parallel local MSVC build ran out of compiler heap on the
  16 GB machine, so local compilation is abandoned.
- `tools/harness/` added: `harness.py` (doctor, list-scenes, prepare,
  run, compare, report), `results.py` (schema `oa-harness.run/1`, bench
  line parser, exact-digest A/B comparison), `scenes.py` (bench views and
  suites), and stdlib unit tests (10 passing).
- Workflows: `harness-check.yml` (cheap per-commit unit tests),
  `harness-build.yml` (reusable ccache native build + artifact),
  `harness-perf.yml` (on-demand `perf-*` tag: CardFrame processor
  benchmark, doctor, help). `nightly` stays on TA26.
- Next: CardFrame capture/replay fixtures (H2), debug-only scripted
  device benchmark entry and ADB orchestrator (H4).


## Harness milestone (2026-12-11)

- **E1 retained:** the turned frame's RGBA->RGB copy (`rgb_copy`) is now four
  pixels a step through 32-bit words. Matched far-out run on the Poco X7 Pro:
  311 -> 16 ms in that stage, frame p50 602 -> 325 ms, 1.61 -> 2.90 FPS,
  `gpu_total` unchanged. Byte-exact unit test `app-rgba-copy`.
- **Readback is inherent on Android today:** the one-time diagnostic showed
  `presenting_on_card 0` because the window presents through SDL's GLES2
  renderer while the 3D view draws on Vulkan (`driver=opengles2
  turned_driver=vulkan`). `RendererHost::card_device()` refuses an OpenGL
  driver by design, so eliminating the readback means presenting the Android
  window through the GPU renderer first - the next architectural hypothesis.
- **CardFrame capture/replay** (`b00e33c8`): versioned, checksummed capture of
  a frame plus its resource manifest, with digests and full validation on load;
  `app-card-capture` test. No pointer, path or asset is serialized.
- **CI:** AccessKit is now bootstrapped in every configuring job, but the
  Portable build is still red (Configure, plus pre-existing SPDX failures);
  the log service is unreachable from the PC, so it is an open blocker. The
  Android ARM64 APK lane remains green and is the verified path.


## Optimization batch 2: terrain and validation (2026-12-11)

- **BandPlaces retained (feabffb5).** Matched turning runs on the Poco X7
  Pro with --gpu-presentation: baseline 792067cf 1.37 FPS / p50 724 ms /
  terrain 161.4 ms / validate 69.6 ms; feabffb5 1.40 / 708 ms / 153.1 / 67.1
  and a repeat 1.38 / 724 ms / 153.8 / 68.9. Frame metrics swing +-2-5%
  between identical runs, so no frame-level claim; the terrain stage is
  consistently ~5% lower and nothing regressed.
- **Validation on the drawing threads (16d48006).** vertices_valid is a
  pure AND of independent per-vertex predicates, so it now runs in
  32768-vertex bands on the job pool through Context::pool (the draw
  pool), with the exact same answer on any thread count and the old
  serial path for short spans. Expected to remove tens of ms from the
  serial validate stage.
- **Planar tiles at every distance (2b15525d, experimental).** The
  listing already merged a level tile into one quad far out; with
  --merge-planar-tiles it does so at close range too (off by default
  until a device run shows the picture identical). A unit test covers a
  level fixture (fewer vertices, same tiles) and a tile with relief.
- **Terrain stage timers (a4424925).** terrain_bands, terrain_pack,
  terrain_place and terrain_fills now split the 153 ms terrain stage so
  the next device run says where it goes; they only measure.
- One APK holds all three; matched device runs with the merge off and on
  compare the exact picture digest and the new sub-stages.
- Still next: the E5-B per-tile chunk cache for persistent world-space
  terrain geometry, and the same generation-cache treatment for models,
  foundations and sprites.

### Batch 2 device result (be109490, 2026-12-11)

Same APK, matched turning runs with --gpu-presentation on the Poco X7 Pro:

- **Validation on the drawing threads: confirmed.** validate 68.9 -> 20.7 ms,
  gpu_total 94.2 -> 47.2 ms, frame p50 723.7 -> 676.1 ms, 1.38 -> 1.47 FPS.
  It is exact-equivalent, so it is kept unconditionally.
- **Terrain stage split:** terrain 155.6 ms = terrain_bands 427.3 ms of
  thread time (~2.75x parallel), pack 6.1, place 11.3, fills 4.9. The bands'
  listing is the cost; packing and placing are small.
- **Planar tile merge at every distance: no win in this scene.** With the
  flag on, vertices fell 1049493 -> 988569 (-5.8%, so it does merge) but
  terrain_bands moved only -0.9% (noise) and p50 -1.9% (noise). The device
  manifests carry no image digest, so no digest verdict is claimed. It stays
  off by default and is not worth another build.

## Optimization batch 3: persistent ground cells (2026-12-11)

- **E5-B cell cache (`7e8a7cfc`, fixed in `98d8e432`).** At step 1 the cell grid
  is anchored on the map, so a cell's listed triangles depend only on heights,
  fog and tile coordinates. Each cell keeps what it listed, sharded by tile row
  (one band per row, so no locks), and a later frame replays it through the same
  picture cull with its tile's place looked up anew. Kept cells are emptied
  whenever note_ground_source reports a change (heights, fog, step, atlas size)
  or the palette changes; rows far from the picture release their room.
  `--cache-ground-cells`, now on by default.
- **Device result (98d8e432, turning, --gpu-presentation):** terrain
  153.0 -> 98.9 ms, terrain_bands 421.2 -> 172.5 ms of thread time, p50
  666.4 -> 607.1 ms, 1.49 -> 1.67 FPS. The listed vertices are byte-identical
  (unit test cached_cell_ground across ten moving pictures and an edit).
- **Parallel validation (16d48006):** validate 68.9 -> 20.7 ms earlier, kept.
- **--draw-threads=6 did not finish within 600 s** in two runs on the same
  APK; the engine's own thread choice stays and more threads are not pursued
  without a cause.

### Thread-count finding (2026-12-12)
--draw-threads is unmeasured: the first runs were invalid for two reasons.
(1) The harness sent --draw-threads=6 as one token; the engine reads the value
from the next argument, so the app exited at startup with no log (the "crash").
Fixed in 17ef7e41. (2) Later runs were frozen by the Android cached-app
freezer (every thread in do_freezer_trap) because the phone slept; the pool
code itself was read end to end and has no thread-count dependency or lost
wakeup. The engine's own choice (4 threads) is what the batch results use.

### Thread-count result (2026-12-12, short runs, cache on, phone awake)
Same APK, 60 s measured: --draw-threads 4 -> fps 1.50, p50 663.4, terrain
100.2, bands 193.1; --draw-threads 6 -> fps 1.59, p50 623.2, terrain 87.8,
bands 222.5. The bands' summed thread time rises with contention while the
terrain wall falls (~12%), and p50 gains ~6% - short runs, so treat the size
as indicative. The engine keeps its own default (4); 6 is available with
--draw-threads 6. No code change made.

## Optimization batch 4: persistent plot cuts (2026-12-12)

- **Foundations stage split (eee22ad1).** The bench's foundations stage now
  also reports foundations_cut (the ground bands cut at the plots),
  foundations_cards (the ground cards' and shadows' cuts) and
  foundations_rest (plot planning, the cut ground's taking and listing, the
  ground ahead's cut). foundations itself is unchanged.
- **Per-cell cut cache (1f757bfe, --cache-ground-cuts, off by default).**
  While listing at step 1, each cell's run in its band is noted. The plots'
  cut then cuts band by band, run by run, keeping each cell's cut in its
  tile row's shard under a generation of the plots. A run whose placed
  triangles are byte-identical and whose plots are unchanged is listed from
  its kept cut: cut_plots cuts each triangle alone and blends each output
  triangle alone, so a band cut run by run is the band cut whole. Kept cuts
  are emptied with the kept cells on a source or palette change, pruned
  with their rows past the picture, and bounded at 4096 per row. Unit test
  cached_cut_ground compares the full vertex buffers byte for byte across
  moving pictures, moving plots and an edit.
- **Device result (1f757bfe, turning, --gpu-presentation, 60 s runs):**
  foundations 375.2 -> 126.0 ms (cut 326.1 -> 82.3, cards 15.2 -> 14.6,
  rest 33.9 -> 29.0), p50 637.5 -> 598.2 ms, 1.57 -> 1.71 FPS. Enabling by
  default once the Portable scene test passes.
- **Sprite frame bounds (10010425).** surface_effect_lift rescanned every
  pixel of a frame for its covered bounds per surface-effect sprite; the
  bounds are now computed once per distinct frame in a sprites call. The
  bench also splits sprites into sprites_pack and sprites_cards.
- **Ground index on the pool (d2ff829a + adc96cb9).** The bench showed 30
  ground-index builds in 30 frames at 161 ms each, none cached: bounds were
  parallel but the bucket passes ran serially, and the parallel prepare
  path was gated on enhanced presentation (off in the bench), so the first
  standing-card band built it serially under the bands' lock while the
  others waited. GroundIndex's extremes, buckets, counts and fill now run
  in bands on the pool (same buckets, starts and order), and run_passes
  lists the index on the free pool before the passes whenever a standing
  surface effect is present. Device (449404b7, turning, cuts on):
  GROUND_INDEX wall 4834 -> 1270 ms over 30 builds, sprites_cards
  528 -> 6 ms of thread time (the build now charges to sprites_pack,
  7 -> 49 ms), sprites 536 -> 55 ms, foundations 148 -> 104 ms, p50
  608 -> 536 ms, 1.61 -> 2.05 FPS. The sprite frame-bounds cache
  (10010425) showed no measurable change on its own and is kept as exact.
- **Maven mirror (449404b7).** repo.maven.apache.org returned HTTP 429
  for three consecutive APK runs; Google's Maven Central mirror now
  resolves first in platforms/android/settings.gradle, with
  mavenCentral() as fallback.
- **Device after the index fixes (11e0b76b, turning, cuts on):** fps 2.15,
  p50 516.7, sprites 53.7 (pack 47.9, cards 5.8), foundations 95.1
  (cut 59.3), models 53.5; GROUND_INDEX wall 1233 ms over 30 builds
  (~41 ms a build, from 161). The frame has gone 1.37 fps / 724 ms p50 at
  the start of the batch to 2.15 / 517 ms.
- **The prepare scan was narrowed (11e0b76b):** it mirrors the lift's own
  conditions (standing, unsubmerged, unlit, mapped), so no frame the tests
  prove never queries the ground builds the index.
- **CI:** the scene test needs more than its 180 s Debug guard on the
  Windows runner (112-146 s for the suite alone); the guard is now 300 s
  for Debug (510afd9c). MSVC's C4267 on the index's starts totals was
  fixed (38bbc9df), and the Maven mirror fixed three APK runs lost to
  HTTP 429 (449404b7).
- **Defaults confirmed on the phone (3ce0e566, turning):** fps 2.12, p50
  519.5, terrain 102.4, foundations 102.7 (cut 65.2), sprites 50.2 - the
  cut cache and the index fixes hold as defaults. Batch start to end:
  1.37 -> 2.12 fps, p50 724 -> 520 ms, on the same scene and settings.
- **Batch of four (6fc3c586, 6fc3c586 device runs M/M2).** Kept: the fog
  split places each grid corner once; the standing axes are worked out once
  per sprites call and no map height is read for a sprite with a world
  place; the terrain demand survey runs its picture columns in bands
  (survey+plan 34.6 -> 19.2 ms). Dropped (8b543749): the ground index
  taking bounds from the kept cuts - foundations were 103 -> 241 ms with
  it (two runs) while GROUND_INDEX wall stayed ~39 ms a build, so its cost
  in the cut was paid and the index's was not saved.
- Device after it (6fc3c586 M2): fps 2.06, p50 516.2, sprites 52.1,
  terrain 103.7, foundations 240.8 (with the bounds reuse); the reverted
  build is next.
- **Device after the revert (3bf07d75, turning):** fps 2.27, p50 484.0,
  foundations 91.1 (cut 56.4), survey+plan 17.8, sprites 49.2, terrain
  104.4, models 58.8 - the batch's best, so the bounds reuse was the only
  regression and the survey fix holds. Whole batch: 1.37 fps / 724 ms p50
  -> 2.27 / 484 ms.
- **Batch 2 of caches (9b1fe145): unproven.** Step-only zoom keeps the
  ground cells, rows beyond the picture stay under a 65536-cell budget,
  kept cut entries are updated in place, and a fully cached cut keeps its
  revision. Device (turning): fps 2.13, p50 529.5, foundations 97.7
  (cut 59.6), survey 19.3, sprites 53.3 - no win beyond the +-9% run to
  run spread (best run so far is 2.27 / 484.0 at 3bf07d75), and the ground
  index still rebuilds each frame (30 builds, 0 hits) since a turning
  camera never leaves every cell unchanged. Kept as exact and bounded, not
  as measured wins.

## Research: what huge-battle RTS engines do (2026-12-13)

Compared with Beyond All Reason (on Recoil, a Spring-lineage engine) and
Supreme Commander: Forged Alliance (FAF is its Lua layer). The rendering
tricks of that family, and where this engine stands:

- Terrain drawn in cached chunks, batched: done here (ground cells, kept
  ground, plot cuts).
- Render lists built on several threads: done here (bands on the pool).
- Unit models drawn from per-type geometry, instanced on the card: done
  here (ModelCards, card types).
- Unit level of detail down to impostors: here body LOD, then owner
  coloured distance markers.
- Frustum culling, shadow handling: here culling, shadow pictures and rows.
- Posed-model transform reuse across identical draws: ModelTransformCache
  exists and is tested here, but no frame-time path uses it; wiring it needs
  the model runtime's rebuild site, not the scene renderer's.
- Simulation spread over threads: not done here, and outside the renderer.

Conclusion: the render-side techniques of those engines are already in
this engine's vocabulary; what remains is the per-frame cost of listing
models, the ground index rebuild, and the simulation itself.

### Model/index audit (2026-12-13)
- ModelTransformCache (tested, in the tree) has no frame-time call site: the
  live model transforms are rebuilt only when dirty (update_model_transforms
  in present/model), and the cache's intended site (a planning worker) does
  not exist in the live path. Wiring it would cross layers (present -> app)
  for a hit only when two units share an exact pose in one frame. Not done.
- The ground index's bucket layout is pinned exactly by the scene tests
  (check_indices compares buckets, starts and triangles against a serial
  reference), so it can only be memoized, never restructured. Its remaining
  cost is four passes over every triangle in a Debug APK; the bounds memo
  was measured before and did not move it.
- Shaders are compiled once at setup; SDL GPU and the driver cache the
  pipelines. Nothing per-frame to cache there.

### Alternating repeated A/B and device monitors (2026-12-13)
- The harness now samples the phone while a scene plays (temperature,
  thermal status, CPU busy and frequencies, free memory, any GPU frequency)
  into monitors.json, and `ab` plays two engine argument sets alternately
  (order reversed each repeat) and compares the sides' medians. `--engine-args`
  passes extra engine arguments; --no-cache-ground-cells / --no-cache-ground-cuts
  turn off what is on by default.
- First A/B (93eb7479, turning, 2 repeats a side, 60 s each), drawing threads
  4 vs 6: fps 2.07 -> 2.26, p50 506.3 -> 482.2, p95 603.4 -> 597.3,
  scene_build 266.9 -> 240.1, terrain 111.1 -> 101.7, sprites 59.8 -> 55.2,
  validate 15.3 -> 11.5, picking 18.5 -> 15.3. Temperature at most 38.4 C,
  thermal status 0, CPU busy 37-42%: no throttling, so the six-thread
  default is confirmed with repeats and thermal evidence.
- Four more turning scenes (view files only): turning-close, turning-high,
  turning-wide, turning-slow.
- **Scene baselines (93eb7479, 60 s each, --gpu-presentation, 6 threads):**
  turning-close 2.89 fps / p50 358.2 (terrain 62.6, foundations 56.2,
  sprites 34.5, models 41.3); turning-high 2.17 / 487.6 (101.9, 95.0, 56.0,
  58.4); turning-wide 2.12 / 520.0 (terrain 165.9, foundations 204.7 - the
  heaviest ground, the whole battlefield), sprites 60.7, models 57.2;
  turning-slow 2.75 / 334.4 (125.6, 54.2, 28.4, 55.9 - the cache-friendly
  case). Device 39-41 C, thermal status 0 throughout.
- **The optimized native build, measured (6f3ccafa, turning, 6 threads):**
  fps 16.45, p50 52.7 ms, p95 107.3; terrain 14.6, foundations 15.4,
  sprites 3.4, models 7.3; device 34.2 C, thermal status 0. -PoaNativeOptimized
  (the APK workflow's optimized_native input) builds the same debug variant at
  -O2 without NDEBUG. Every number before this was an unoptimised (-O0)
  build: ~7x slower than what players run. The remaining CPU stages are now
  small in absolute terms; the frame is 52.7 ms at the median.
- **Optimized build, wide scene (6f3ccafa):** turning-wide fps 17.32,
  p50 52.0, p95 105.6, p99 145.2, terrain 13.2, foundations 11.7; 35.2 C,
  thermal status 0. In the optimized build the far zoom is no worse than
  the close one - the CPU stages are no longer what bounds the frame.
- **The next bottleneck, from the optimized run's slow frame:** the p99
  spikes (223 ms once in 83 frames) are an atlas churn - 1731 terrain tiles
  packed in one frame against 36 on average - when a new ground revision
  needs many tiles at once. The ground-ahead pipeline exists to spread that
  packing; whether it engages in this scene is the next question.
- **The spike's root cause (frame log, 2b6308ff, optimized):** the worst
  frames are exactly the frames that redraw the ground (ground_revisions 1):
  the ahead pipeline packs at most 256 tiles a frame (ground_ahead_packs)
  while a big ground needs 1700+, so it overruns its fixed 13-frame budget
  and the frame that takes the ground packs every tile at once (worst
  logged frame 311.6 ms, 1731 tiles). Fix e88ab7ea: once
  kept_ground_runs_out, the packing and the cut take the rest in the frames
  left, as the card send already did - same ground, same picture, sooner.

## Checkpoint (2026-12-14)

State: branch android-development, head b4d39d84 (everything below pushed;
PROGRESS.md also on Drive, folder 1RbP8Om81toY4dLF16lfkXwPwXzarcp7-).

Releases: TA30 is the official release (optimized native APK,
TAAndroidOfficial.apk, SHA-256 4E0B4B9E...B67B, verified by read-back).
The tag list was cleaned: one rolling `nightly` release (TANightly.apk,
tag moved to the newest testing build) plus TA30 plus the v0.x history
tags. Going forward nightlies replace the `nightly` release in place.

Measured on the Poco X7 Pro (turning, 60 s, thermal status 0):
- Debug APK through the batch: 1.37 -> 2.27 FPS (p50 724 -> 484 ms).
- Optimized native APK (-O2, assertions kept): 16.45 FPS, p50 52.7;
  turning-wide 17.32, p50 52.0. This is the real speed.
- Six drawing threads vs four (alternating repeats): fps 2.07 -> 2.26.
- Spike fix (e88ab7ea): worst logged frame 311 -> 231 ms; the worst is
  now the first measured frame (the initial view's 1731 tile packs).

Done this session (each exact by construction, unit tested where it
caches, and measured where the phone could): ground cell cache, plot cut
cache (default on), parallel vertex validation, ground index on the pool
(bucket passes banded; prepared on the free pool when a surface effect is
present), terrain survey in bands, sprite fog-grid/axes/frame-bounds
reuse, more threads by default, ahead-pipeline finish acceleration, hole
fixes (stale revision reverted; cut memory bounded; cuts kept by picture
rows only), plus harness features: monitor.py (thermal/CPU/memory per
run), ab (alternating repeated A/B with medians), diagnose, --engine-args,
--preference on the device lane, and four new turning scenes.

Open next:
1. Release-mode APK (-O2 + NDEBUG + LTO, run 49091706768, staged at
   E:\Temp\ta-release-apk) not yet measured: the last device run of it had
   no manifest (the app had been reinstalled; the phone then went away).
2. AA on/off A/B (4x MSAA share of gpu_total ~10.8 ms) not yet run.
3. The p99 tail's remaining spike is the first-frame initial pack.
4. The cut cache's scene test still wants one green CI run
   (app-renderer-live-scene, 300 s Debug guard).
5. GPU report ranked: backpressure in submit+wait, MSAA work, the
   lights-surface second geometry pass, per-frame vertex/model uploads.

## Progress after the checkpoint (2026-12-14, head 370bc15e)

Release-mode APK: confirmed broken, not the reinstall. After the app
data was wiped, the spike build measured fine again (14.67 FPS), but the
release-mode APK (-O2 + NDEBUG + LTO) still starts, shows the game
surface and writes no engine log at all, then dies silently. Local
diagnosis is trying a Release+LTO host build to reproduce it with a
debuggable stack; the release switch stays opt-in and untested until
that is understood.

AA on/off A/B: AA on measured 15.30 FPS, p50 56.69 ms, gpu_total
10.48 ms; AA off 15.11 FPS, p50 57.38 ms, gpu 9.75 ms - 4x MSAA
costs about 0.7 ms, so it is not the GPU cost and stays on.
The AA-off runs did not run at first: the engine refused the
preferences file ("malformed" then "duplicate game preference entry" -
PowerShell stripped the quotes, then the override duplicated a bench
key). The harness now replaces a key the bench already sets instead of
appending it (370bc15e, unit tested), and the AA-off rerun is the first
clean A/B of MSAA's share.

CI: the Portable build lane has no green run in recent history; it is
red across platforms from many unrelated failures (licensing-check,
boneyards-font-atlas, engine-layout, app-card-capture, and on Linux a
sealed-key test link that does not resolve registry::valid_key_id from
the signing archive). The scene test's green run is blocked on that
lane; fixing it is a separate cleanup, not a performance blocker.

Harness: --preference now applies on the device lane and replaces the
bench's own key (both unit tested).

## Later on 2026-12-15 (head ae42fd62)

- Upstream checked (open-annihilation/open-annihilation): only three
  commits on renderer_live_scene.cpp since the fork point, none about
  performance; the signing link code is identical there. Nothing to
  borrow for our issues.
- The old release APK's "silent failure" was not a crash: the captured
  logcat shows MainActivity going to onPause and the app's LauncherActivity
  (first-run import screen) coming up, then our own force-stop killing the
  process. A fresh release-mode APK from HEAD is the real test.
- This PC cannot compile the engine: the MSVC install has no Windows SDK
  headers (stddef.h), so local builds fail; only CI builds. Release-mode
  diagnosis goes through CI APKs.
- Foundations split into sub-stages (foundations_plan/join/keep) and
  pushed. One -O0 run (the push lane's default unoptimised build, 1.32 FPS -
  not a regression) showed foundations 230.9 = cut 166.5 + cards 24.9 +
  rest 39.5, with plan 2.0, join 8.4, keep 12.4; terrain_bands 438.9
  dominates at -O0. An optimised instrumented APK was built
  (49485083600) for the real numbers.
- ccache lineages are now per native configuration (b303645c): the shared
  lineage had been evicting itself at 3G/3G against GitHub's 10G limit.
- Pending on the phone: release-head run and opt-instr run
  (20261215-release-head, 20261215-opt-instr).

## Both device runs in, 2026-12-15 (optimized instrumented + release from HEAD)

- release-head (NDEBUG+LTO, built from HEAD): measured 13.15 FPS, p50 62.5,
  p95 146.5, p99 275.8.
- opt-instr (-O2, assertions kept, foundations split): 13.45 FPS, p50 62.1,
  p95 129.7, p99 307.0.
- Release mode WORKS from HEAD (the old APK's failure was the launcher
  screen) but is not faster than the optimized build within noise. Keep
  the switch as an option; claim no win.
- Both runs read ~13.2-13.5 FPS where earlier identical scenes read
  15.3-16.5: a session/phone swing. Only alternating `ab` medians count
  for claims like this.
- Foundations at -O2: 18.81 = cut 8.95 + cards 1.78 + rest 8.08.
  Sub-stages: plan 0.18, join 1.25, keep 0.90; so the ground-ahead cut is
  about 5.7 ms of the rest. Next targets: the cut (per-cell source check
  plus copy) and the ahead cut's per-frame budget.

## Threads A/B, 2026-12-15 (alternating repeats, optimized instrumented APK)

- baseline (6 threads): 13.34, 13.03 FPS; p50 63.10, 64.85.
- candidate (8 threads): 11.80, 13.20 FPS; p50 62.15, 63.36.
- Inconclusive: p50 slightly better with 8, FPS median worse (one run
  with a 234 ms p95 outlier). The 6-thread default stays.
- Same scene read 15.3-16.5 FPS in earlier sessions and 13.0-13.5 today:
  a session swing of ~15%. Only differences inside one A/B count.

## Still vs turning camera, 2026-12-15 (same APK and scene, turn_rate 0 vs 6)

- still: 19.09 FPS, p50 52.1, p95 60.0, p99 65.5 (no spike tail).
- turning: 12.53 FPS, p50 66.8, p95 133.9, p99 291.4.
- When still every world cache hits: terrain_bands 0.00, foundations_cut
  0.00, picking 2.54 (the same projection), scene_build 20 vs 41.
- What remains in the still frame (41 ms): models 7.6, unit_shadows 5.6,
  ground_sprites 5.1, sprites 3.1, ds_plan 6.9, overlay_on_card 3.6,
  gpu_total 6.2. The next target is the per-unit render path, not the
  terrain.

## Touch panning fixed, 2026-12-15 (eef46707e)

- The phone was classified as a tablet: Android reports the window at the
  display's own pixel density (2712x1220), whose shorter side crosses the
  460-point line, so a one-finger drag took the tablet's selection box.
  touch_phone_class now converts the window to points with the display
  scale when the window size equals the pixel size. The owner confirmed on
  the phone: one-finger swipe pans, hold-then-drag boxes, pinch zooms.
- FPS: the cheap levers are measured out (threads saturated at 6, MSAA
  ~0.7 ms, release = optimized, plan/picking already parallel). The next
  real win is structural: draw the ground from the cached per-cell cuts
  with source spans for untouched regions instead of materialising the
  whole ~1M-vertex ground into band lists, joining it and re-remembering
  its points every frame (the cut/join/keep block). Later: overlay-on-card
  reuse and the serial part of scene_build (pool averages ~1.7 threads).

## Batch of 8 reuse fixes measured, 2026-12-18 (batch/reuse-8)

- Eight exact fixes from three agents (survey reuse across turns; per-unit
  bounds/shadow coverage/shape identity reuse; pick tail and kept-ground key
  split), built once in CI (50091113601) and measured on the phone.
- ABBA (batch, base, base, batch): batch FPS median 12.90, p50 65.2,
  p99 261.3; baseline 13.17, 63.8, 287.9. No median FPS win; the p99 tail
  is about 9% better and every batch p99 run was below every baseline run.
  Ground-change frames: median 129.5 ms against 135.8.
- Not merged on this evidence: it smooths the worst frames but does not
  raise the frame rate. The branch stays for a later decision.
- TA31 (d0dec7f9) is the released build; its still scene re-measured at
  20.65 FPS with every world cache hitting.

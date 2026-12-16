# omgchess

A minimal, DroidFish-inspired Android chess app built for **maximum-strength Engine vs. Human** matches.

## Priority Order: Strength First, Speed Second

Every default and architectural choice prioritizes playing strength first and execution speed second:

- **Latest Testing Stockfish (Dev)**: Downloads the newest `official-stockfish/Stockfish` prerelease (`stockfish-android-arm64-universal` / `armv7-neon`, with embedded NNUE networks) directly inside the app and verifies `uciok` + `readyok`.
- **Cerebellum Opening Book**: In-app download of `Cerebellum3Merge.bin` (Polyglot format) with spec-exact Zobrist hashing and **Best-Move-Only** selection by default (`0 ms` instant book replies) plus local `.bin` import support.
- **Syzygy 3-5 Piece Tablebases**: In-app 4x parallel, resumable, SHA-256-verified download of all 290 WDL/DTZ files (`~938 MB`) from `tablebase.lichess.ovh`, stored on internal app storage (`filesDir`) to avoid `/sdcard` FUSE overhead during probing (`SyzygyProbeDepth = 1`, `SyzygyProbeLimit = 5`).
- **Maximum-Strength UCI Tuning**:
  - `Skill Level = 20`, `UCI_LimitStrength = false`, `MultiPV = 1`
  - `Ponder = true` with live `go ponder` / `ponderhit` on your clock
  - Auto-profiled `Threads` (`CPU cores - 1`, adjustable up to all cores) and `Hash` (`128–1024 MB` auto-scaled to device RAM)
  - `Move Overhead = 15 ms` (configurable)
- **Fast Execution on Modern Android (Android 8–16)**:
  - `targetSdk = 28` so Android SELinux (`untrusted_app_27`) allows direct `execve()` on the downloaded Stockfish ELF inside internal `filesDir`, with automatic `/system/bin/linker64` fallback.
  - Persistent UCI process (reuses hash/NNUE across moves) + `EngineForegroundService` with a `PARTIAL_WAKE_LOCK` only while the engine is searching or pondering.

## UI Overview

- **Main Board**: Crisp Staunton `cburnett` vector pieces, tap-to-move and drag-to-move, promotion picker, live clocks (Fischer increments & fixed move-time presets), clickable move history strip, and DroidFish-style eval/depth/NPS/TB/PV info bar.
- **Assets Screen**: One-tap **Download All**, individual asset download/update/resume/cancel controls, and local `.bin` opening book picker.
- **Settings**: Threads, Hash MB, Ponder, Cerebellum book mode (`Best Move Only` vs `Weighted Top`), Syzygy enable & probe depth, Move Overhead, Eval/PV toggle, Keep Screen On, and Board Theme.

## Getting the APK

APKs are built on GitHub Actions (`.github/workflows/build.yml`) with `testDebugUnitTest`, `lintDebug`, `assembleDebug`, and `assembleRelease` (R8 minified):

1. Open the **Actions** tab in this repository and select the latest green **Build omgchess APK** workflow run to download `omgchess-release-apk` or `omgchess-debug-apk`.
2. Install the APK on your Android device (ARM64 / ARMv7, Android 8.0+).
3. Open **Assets** inside the app and tap **Download All** (or download Stockfish Dev, Cerebellum, and Syzygy 3-5 individually).

# Interrupted-write recovery for online lyric caches (2026-11-30)

## Confirmed source-level defect

`LrcCacheManager` and `LunaBeatTtmlRepository` committed caches with Android `AtomicFile`, but read only the base path through `File.inputStream()`. An older `AtomicFile` left recoverable files ending in `.bak`; the direct reader missed those when the base was absent and ignored the backup's priority when both were present. TTML invalidation deleted only the base file, leaving an invalid backup eligible for later recovery. The ordinary LRC path also lacked an in-process lock across simultaneous atomic read and write operations.

The Android framework implementation attempts to restore `.bak` to the base in `openRead()`, removes `.new` when appropriate, and removes all three paths in `delete()`. If a backup rename fails, Android logs it but may still open the stale base. The framework specifically documents that `AtomicFile` does **not** provide locking and callers must coordinate concurrent access.

Reference: https://android.googlesource.com/platform/frameworks/base/+/HEAD/core/java/android/util/AtomicFile.java

## Changes

1. `OnlineAtomicCacheFilePolicy.readableSource(base)` chooses `.bak` before the base, and ignores unfinished `.new`; LRC canonical cache lookup recognizes a backup-only entry but preserves collision-resistant filename selection.
2. LRC cache reads use an atomic stream; LRC read and save paths share one coroutine mutex so an overlapping read cannot discard a writer's `.new` while an old base exists.
3. LunaBeat catalog-index and TTML cache readers preflight the candidate and use `AtomicFile.openRead()`. An invalid cached TTML is removed via `AtomicFile.delete()` so its `.bak`/`.new` cannot resurrect invalid data.
4. The existing bounded stream reads and 4 MiB LRC / 8 MiB index / 256 KiB TTML preflight limits remain.
5. A read wrapper detects a backup that survived an attempted restore, closes the potentially stale base stream, and reads the backed-up file within the same existing byte limits; it also falls back to the backup when `AtomicFile.openRead()` throws an `IOException` after failed recovery.

## Verification

- Before implementation: 260 Python offline tests passed.
- New Python source-contract tests observed failing on the prior implementation, then passing after changes. Independent review found an additional failed-rename edge; its source-contract test observed RED then GREEN. Final suite: **267 Python tests passed**.
- `python3 -m compileall -q scripts` passed and `git diff --check` passed.
- Added JUnit behavior tests for backup-only, backup-priority, `.new`-only, canonical identity, and simulated failed-rename/stale-base streams. These JUnit tests were written but **not executed**: this environment has no installed Gradle distribution, Android SDK, Kotlin compiler, or ADB. `./gradlew --offline --version` failed while attempting to download Gradle 9.5.0 (`Network is unreachable`). Thus this is source-level repair, not proof of a compiled or device-validated APK.
- No Apple Music 6.5.3, rootless NPatch, Android 16, or visual A–K gate was run. APK/release/push not performed.

## Remaining risk

`AtomicFile` has no cross-process locking; the LRC mutex prevents only in-process conflicts, and LunaBeat's repository mutex guards its own in-process lookup. Cross-process access, filesystem crash windows, and real-device behavior require the toolchain/device gates. The source-contract Python tests check wiring, not executable Android semantics.

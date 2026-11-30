# Atomic online-cache recovery — design

## Intent and scope

Keep valid downloaded lyrics available after an interrupted/legacy atomic-file write. The existing `AtomicFile` writers for ordinary LRC and LunaBeat index/TTML have readers that open only the base path, silently missing a recoverable `.bak`. A stale or corrupt TTML backup also survives the current base-only delete.

No change to network selection, parser semantics, lyric identity, UI, file format, or cache size limits. No dependency additions. User-authored corrections already have their own recovery policy and are outside scope.

## Approaches

1. **Selected — respect the platform `AtomicFile` read/delete contract.** Preflight the base or legacy backup, use `AtomicFile.openRead()` to recover, keep bounded streaming reads and size limits, and delete invalid cache entries via `AtomicFile.delete()`. If restoring `.bak` fails but the backup remains readable, consume the backup stream directly rather than Android's potentially stale base stream. Serialize ordinary LRC read/writes with a coroutine mutex because an atomic read can discard an in-flight `.new` file. LunaBeat already holds a repository mutex for the lookup.
2. Directly read whichever of `.bak` or the base exists. This avoids `openRead()`'s concurrency behavior but leaves backups un-restored, duplicates atomic-file rules, and makes cleanup/error handling easier to get wrong.
3. Reject backups and re-fetch. Simpler but breaks offline cache availability and causes avoidable network requests.

## Verification and risk

- Pure file policy unit tests: backup-only, backup priority, `.new`-only miss, failed restore with stale base, backup-only atomic-open failure, unchanged canonical filename/ambiguity protections.
- Offline source wiring checks: the three readers use bounded atomic read paths; both ordinary LRC operations use the same mutex; invalid TTML calls atomic delete.
- Full offline regression suite and syntax checks. Android JUnit, device, and APK tests remain blocked without a Gradle distribution/SDK/ADB in the current environment. These checks cannot establish Android runtime correctness.
- Preserve raw private cache values and the current 4 MiB / 8 MiB / 256 KiB bounds. Do not remove unrelated files.

Source of framework behavior: Android Open Source Project `android.util.AtomicFile` (`openRead` restores `.bak`; `delete` removes base/`.new`/`.bak`): https://android.googlesource.com/platform/frameworks/base/+/HEAD/core/java/android/util/AtomicFile.java

# E-32: recovered source evidence; bounded root log subprocesses

**Scope:** A–K owner maintenance continuation, branch
`fix/e7-mask-cache-20261129`, starting from `097ec75c`. This is **not** a
post-fix Android UI acceptance or a device build.

## Previously uploaded evidence recovered, without modifying the source files

The owner's original source APK and three older screen recordings were found
again and inspected offline. They are kept outside the repository; do not
commit copyrighted APK/video bytes or private screen metadata.

| Owner file | SHA-256 | Offline finding |
| --- | --- | --- |
| `apple-music-6-5-3_6.5.3_APKPure.apk` | `398631dfc1536cd47d22df180e66eabd6b2d7f3f33617c7313ea8b301f8878` | Four DEX entries (`classes.dex` through `classes4.dex`) present; audited native mask paths |
| `1000034138.mp4` | `d69346df319fac7c80c57ab494e50e24abe762e1f83cce7da7906d2720fb21fc` | 92.81s, 720×1568; at ~60s Korean pronunciation boundaries differ from the nearby Japanese visual source wrap; this is a **pre-fix** visual symptom |
| `1000034151.mp4` | `64c3ef6c24b2be5679a8ee0d9061fab71f677969b36f07bfb1401f67ff4374e4` | 152.98s, 720×1568; source/reading/meaning mixed-height layout and active/idle drawing observable; this is a **pre-fix** visual symptom |
| `XRecorder_20261119_01.mp4` | `f3f2051096f5b0ac0f65efa34c64600ffbf3e796e3e9811e7ae97accf60e8b4c` | 37.92s, 720×1568; native Japanese rows and Hangul reading at ~20s; this is a **pre-fix** visual symptom |

The APK's original four-DEX `audit_apple_lyrics_mask_lifecycle.py` passes
with `bad_methods=0` for each of `--matrix`, `--shader`, `--layer`,
`--canvas`, and `--paint`. In `classes2.dex`, the host's
`FullWidthAlphaGradientFlexboxLayout.dispatchDraw` has one direct
`LinearGradient` constructor, one direct `Paint.setShader`, and the native
Canvas `saveLayer`, `drawRect`, `restoreToCount` calls. No direct local-matrix
operation was found in the selected host/mask caller set. **A DEX caller
inventory is not an alpha-pixel measurement.** The exported current Kotlin
hook profile and AAPT/SDK were not available to run a complete original-APK
target/profile check here. The supplied filename is not proof of package
version/signature without that check.

This evidence validates that the historic **C/D/E wrap and F/K paint issues
are real**, but **does not validate any fix committed after those videos**.
There is no recording of this branch's final APK on the requested Galaxy
Buddy3/Android 16/NPatch host, nor a same-frame native trace. Do not claim
A–K is fully fixed on the strength of these inputs.

## Source-confirmed separate I/O defect fixed in this continuation

Previously, `LogManager` and the export environment read a root or `getprop`
child's stdout **to EOF before** calling unbounded `waitFor()`. A stalled
root process or inherited stdout pipe could hang the diagnostics view or log
export indefinitely. Adding only `waitFor(timeout)` after `readLines()`
would not address that first blocking read.

New `BoundedProcessReader` starts a daemon reader, waits concurrently with a
monotonic **total** deadline, verifies successful child exit and completed
read, and destroys/reaps live processes on timeout or error. Its consumers:

- root log directory discovery: 5 seconds per bounded `su` operation; only
  the exact expected directory is allowed as a later root command input;
  at most 256 discovered log file paths (overflow is an explicit error).
  A separate `XposedLogPathPolicy` restricts the **file** results to that
  subtree and `modules*.log` basename, rejecting traversal, shell banners,
  unrelated files and control characters before a privileged `cat` call;
- LSPosed reading/export: 30-second process+pipe budget and existing
  16-MiB source tail cap; an unfinished worker uses its own private parsing
  buffer so the UI never enumerates a concurrently changing collection;
- LSPosed export: stage into a cache file first, then copy to the requested
  writer only after the process and parser **both** succeed; delete staging
  in `finally`, including permission/timeout failures. The file handle is
  opened **before** the worker can start, so a delayed timed-out worker
  cannot recreate deleted sensitive temporary files;
- Both Settings and Log Page SAF exports now separately stage the **entire**
  requested document before opening the destination URI; a failing root
  source no longer leaves a header/app-log fragment in the user document.
  The external SAF provider's final copy is still not transactional;
- export device metadata and About-page `getprop`: 2 seconds; About-page
  root commands: the caller's single explicit timeout, replacing a possible
  double `join(timeout)` plus `waitFor(timeout)` delay. The Main Page resolves
  model/name/OS properties on `Dispatchers.IO`, keeping this fallback off
  Compose's initial main-thread `remember` path.

Residual limit: a **grandchild** that inherits a pipe after its parent dies
can keep a daemon worker blocked beyond the caller's deadline; the caller
still returns boundedly and does not expose partial results. A **four-worker
fair semaphore** prevents such non-interruptible readers from accumulating
without bound; occupied permits fail future operations within their own
budget until workers truly exit. Forcing down arbitrary root grandchildren
is outside this patch's authority. Log-export writers and the SAF provider
itself may independently block during the final copy; this child-process
deadline does not claim to bound arbitrary storage provider I/O. Device
confirmation remains required for Android process and permission behavior.

## Verification boundary

- Python structural regression suite: **230/230 pass** after the change;
  the root-process source contract was observed failing before implementation
  and passing afterward.
- Added **five** actual JVM process-behavior tests (normal output, nonzero
  exit, hung child, invalid deadline, parent-exited/pipe-open timeout).
  **Not executed here** without the Gradle 9.5.0 distribution/toolchain.
- Added a further **three** JVM cases for accepted/rejected root log path
  evidence. They likewise require Android/JVM Gradle verification.
- Added a daemon-slot exhaustion/recovery JVM case and two whole-document
  staging behavior cases; these are **not yet executed** here.
- `git diff --check` passes. Source was inspected for root-process callers.
- `./gradlew --offline --version` fails attempting to download the Gradle
  distribution (network unreachable). No Android build, install, signing,
  lint, JUnit XML or post-fix device-frame evidence was produced.

## Still-open owner gates

1. Run current Kotlin/JVM tests and static lint in a provisioned Android
   SDK 37/Gradle environment; fix genuine failures before packaging.
2. Build one owner-chosen final APK from a frozen revision; verify ABI,
   signing identity, checksum and host/NPatch compatibility before install.
3. Re-record first attach and row rebind for F/K; compare exact prior/new
   first frames and the content-free `translation_painter_*` provenance.
4. Capture internal wrapped `TextView` + peer native row geometry for C/D/E;
   do not infer aligned Hangul boundaries from total character lengths.
5. Gate A/B/G/H/J with native focus/seek/scroll and timing comparisons on the
   actual device. See `2026-11-29-e30-final-ak-gate-runbook.md` for the full
   single-build A–K acceptance criteria.

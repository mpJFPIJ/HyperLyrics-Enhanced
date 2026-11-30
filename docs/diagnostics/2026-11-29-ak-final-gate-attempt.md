# A–K final gate — first executable attempt, 2026-11-29

**Verdict: BLOCKED, NOT COMPLETE.** This is the first actual execution
after the user's previously agreed single-gate deferral. Do not claim
the original Apple Music Japanese source/reading/meaning highlights,
clipping, seek, scrolling, sync, flicker or frame latency are fixed.

## Frozen source and corrections discovered at gate start

- Branch: `fix/e7-mask-cache-20261129`.
- Source baseline entering gate: `9be82bf7ef01799fc4768cf5ebe8603f220cc297`.
- Gate found **107 offline Python cases with 4 assertions failing and
  3 source-slice errors** on that baseline. The seven failures were
  stale source contract expectations after earlier source refactors:
  main Handler instead of View-post; generation-aware and independent
  cleanup helpers instead of old `runCatching`/bulk releases; follow
  diagnostic section delimiter drift; host-emitted `probeClass` suffix
  rather than a cache-metric data-class member.
- Corrected **six Python test sources**, keeping the real source wiring
  and contract assertions. No app implementation files were edited.
- Committed correction at `7b9896cf0a3c4cdcace38ee47a802ff56efb6a68`.
- `git status --short --branch` after this commit showed the named
  branch with a clean worktree. `git diff --check` exited zero.

## Gate outcome at pinned implementation revision

| Gate | Status | Observed result |
| --- | --- | --- |
| A. Source/toolchain | PARTIAL/BLOCKED | Full SHA above; JDK 21.0.13.1 present. Wrapper points at Gradle 9.5.0; AGP 9.2.1, Kotlin 2.3.21, compile/target SDK37 and min SDK33 are declared but Android SDK and Gradle distribution are not installed here |
| B. Original native caller/static evidence | HISTORICAL ONLY | E-series original four-DEX read-only audits remain recorded; original Apple APK/DEX not present for fresh checking in this container |
| C. Offline trace/schema/source contracts | **PASS** | `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q` exited **0**, `Ran 107 tests`, `OK` after test-contract fixes |
| D. Android JUnit | **BLOCKED** | `./gradlew --no-daemon --max-workers=2 :app:testDebugUnitTest` exited **1** before Gradle started: wrapper tried downloading `https://services.gradle.org/distributions/gradle-9.5.0-bin.zip`, then `java.net.SocketException: Network is unreachable` |
| E. Lint | NOT RUN / BLOCKED | Gradle distribution unavailable; no lint result exists |
| F. DEBUG and RELEASE APK builds | NOT RUN / BLOCKED | Gradle distribution/Android SDK37/pinned Sudachi download unavailable; no APK generated |
| G. Provider release ABI | NOT RUN / BLOCKED | No newly built release APK available |
| H. Signing and APK integrity | NOT RUN / BLOCKED | No newly built APK, apksigner or confirmed updatable signing identity here |
| I. Rootless device/host identity | NOT RUN / BLOCKED | No adb or connected Android 16/NPatch host in this environment |
| J. A–K before/after same-process screen frames | NOT RUN / BLOCKED | Requires patched Apple Music 6.5.3 and rootless trace/actual frames from the user's device |
| K. Release decision | **NOT APPROVED** | A single successful Python gate cannot establish Kotlin compilation, APK behavior or the user's original symptoms |

## Next authorized actions when prerequisites exist

1. Use a runner with JDK21, Gradle 9.5.0 distribution access, Android
   SDK37, Google Maven/Gradle dependencies and the project's pinned
   Sudachi core dictionary download. Do not swap an arbitrary dictionary
   or claim CI success when the branch's stable version gate skips work.
2. Run Android JUnit, DEBUG/RELEASE lint and APK builds from the **same
   pinned source revision**, then verify ABI/ZIP/SHA-256/apksigner and
   whether the signing identity can update the user's installed APK.
3. Perform real Galaxy Buddy3 Android16 / Apple Music 6.5.3 rootless
   NPatch DEBUG captures of ordinary + wrapped source/reading, rapid
   seek/pause/rebind, translation highlight, scroll and flicker. Pair
   privacy-safe five-stage E samples and frames within one process;
   do not change the native mask/shader without causal pixel evidence.
4. Reassess all A–K categories individually. Any Kotlin, packaging or
   device failure remains FAIL/BLOCKED, not a green final release.

No remote push, PR, merge or CI was invoked. This source state remains
on the local fix branch for the user-selected next build/device gate.

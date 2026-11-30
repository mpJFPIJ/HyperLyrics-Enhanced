# Owner final audit handoff — 2026-11-30 (KST)

**Verdict: offline/source audit complete for this revision; Android/device acceptance is BLOCKED, not passed.**
This is a compact terminal checkpoint for the owner's long-running A–K and
I-102 work. It does not overwrite the historical stage-by-stage evidence in
`2026-11-29-e35-maintainer-handoff.md`, nor authorize a release.

## Immutable scope and execution evidence

- Project: HyperLyrics Enhanced; branch `fix/e7-mask-cache-20261129`.
- Audited source HEAD: `4db628a38550b5801db542dfb67a76532eec2588`.
- Baseline: `982900f3f9f30528c41cd674743cd4e16cdc3d55`;
  **62** branch commits since baseline. The working tree was clean at audit
  start. No remote push, pull request, merge, tag or release was initiated.
- Host evidence: the user's earlier unmodified Apple Music APK and three
  pre-fix videos were recovered **outside Git**; their hashes and limits are
  recorded in `2026-11-30-e32-original-video-apk-and-process-deadlines.md`.
  Their pixels cannot validate this branch's fixes.

| Check performed on this source | Observed result | Interpretation |
| --- | --- | --- |
| `python3 -m unittest discover -s scripts/tests -p 'test_*.py' -q` | **230 tests, OK** | Offline Python/parser/privacy/wiring contracts passed; many are structural |
| `python3 -m compileall -q scripts` | Exit **0** | Python compilation only |
| `bash -n scripts/prepare_personal_ci_signing.sh` | Exit **0** | Shell syntax, not signing proof |
| YAML parse of `.github/workflows/android-release.yml` with PyYAML BaseLoader | `build`, `diagnostic` jobs present | Workflow structure parses; GitHub has not executed it |
| `bash -n` for every workflow `run` block | **25/25** valid | Shell syntax only |
| All `app/src/main/**/*.xml` parsed with ElementTree | **21** XML files parse | Not Android resource linking or manifest merge |
| `git diff --check 982900f3..HEAD` | Exit **0** | Patch whitespace check only |
| `git fsck --no-reflogs --no-progress` | Exit **0**, dangling unreachable objects listed | No repository-object corruption detected; no objects pruned |
| Original Apple APK ZIP integrity and four-DEX mask audit | ZIP readable; **0 bad methods** for matrix, shader, layer, canvas, paint | Native caller inventory only, not rendered alpha/pixel behavior |

The audit also inspected Android manifest exported components, UID/caller
checks, backup rules, root log/export process deadlines, payload-size caps,
cache atomicity, workflow release/diagnostic separation, and signing paths.
No new independently confirmed Critical/High source regression was established
in this pass. **This is not a claim that the unexecuted Kotlin tests pass.**

## Explicitly unexecuted gates and why

| Gate | State | Required next evidence |
| --- | --- | --- |
| Kotlin/JVM suite (539 test source files) | **BLOCKED** | Gradle 9.5.0 distribution, AGP 9.2.1/Kotlin 2.3.21 dependencies and SDK 37; actual JUnit XML |
| `lintDebug`, `lintRelease` | **BLOCKED** | Android/Gradle runner, both real lint reports |
| `assembleDebug`, `assembleRelease`, release provider ABI | **BLOCKED** | Same pinned-revision artifacts and ABI verifier exit code |
| APK certificate, installer compatibility | **BLOCKED** | APK ZIP, SHA-256, `apksigner` certificate and comparison to installed personal signing identity |
| Real Galaxy Buddy3 Android 16 + Apple Music 6.5.3 + rootless NPatch A–K | **BLOCKED** | Same-build native screenshots, ordinary/wrapped privacy-safe trace, seek/scroll/holder rebind and mask/meaning first-frame comparisons |
| Wave artwork I-102 and island/notification memory/GC | **BLOCKED** | Paired song/art transitions, first-frame/system UI animation/GC and loader lifecycle on device |

Local OpenJDK **21** is available. The Gradle wrapper distribution,
Android SDK/ADB/`apksigner`, real device and configured signing certificate
are **not** available in this execution environment. No APK was built,
installed, signed or presented as updatable. The unchanged original Apple
APK is evidence input, **not** a new HyperLyrics output.

## Remaining issues and hard design boundaries

1. **C/D/E native internal soft wrapping.** A source `TextView` may wrap
   inside a peer Flex row; a one-to-one Hangul inner-line coordinate and
   clipping model has not been demonstrated. Never invent per-cell timestamps
   or mutate native word/shader targets based only on character counts.
2. **F/K Korean meaning first frame.** The asynchronous `0 ms` holder
   reconciliation leaves a possible initial white/old-painter frame. An
   invasive pre-draw native mutation is deferred until the failure is
   reproduced on the selected current build. Mutable host `Spannable`
   color-span mutations are also conditional and unproven.
3. **Native E mask and gradient.** Original four-DEX inventory found direct
   `LinearGradient`, `Paint.setShader`, `Canvas.saveLayer/drawRect/restore`
   paths. It cannot establish actual GPU alpha, clipping, incoming Canvas
   transforms or the effect of a new hook; do not declare the seam fixed.
4. **G/H/J follow, pause, seek and reuse.** Source guards and recovery
   policies are present, but timing, Exo samples, scroll animations and
   pixel parity are not device-approved.
5. **I-102 album-art identity.** The source now rejects overbroad
   one-character substring equivalence and gates weak artwork callbacks by
   owner/song provenance. Native delayed MediaSession transitions, longer
   ambiguous shared substrings and live color/GC behavior remain unproven.
6. **Lifecycle and security tradeoffs.** A retired Doze host cache remains
   a runtime leak target; an inherited root grandchild pipe can occupy one
   of four bounded reader slots, though callers time out. The legacy
   `KEY_HOOK_AI_TRANS_API_KEY` preference was retained for Xposed
   compatibility; credential migration/backup policy needs an explicit
   compatibility decision before removing it.

These are **open verification or architecture decisions**, not evidence of
newly reproduced bugs. Further speculative paint, mask, timing or privacy
changes would be riskier than freezing this source for the next proof gate.

## One consolidated finish gate (when the environment exists)

1. Freeze the exact intended HEAD; rerun the Python contracts, JVM suite,
   both lint variants, both APK builds and release provider ABI together.
   The source-prepared `diagnostic` workflow is for manual non-main refs
   only. Confirm its job and test reports actually ran; green `skip=true`
   from the release version gate is not success.
2. Verify the **real** built APK, SHA-256 and certificate. The diagnostic
   runner's temporary debug key **cannot update** the existing personal-
   signed installation. Only distribute one selected final APK with the
   intended repeatable identity and explicit update compatibility evidence.
3. Record exact host/NPatch/build identities and one Apple-process-lifetime
   paired **ordinary + wrapped** trace with `--require-both`, then compare
   first-frame meaning, Hangul row boundaries, fade/clip, seek, follow,
   scroll/rebind, wave artwork and SystemUI resource lifecycle on the device.
4. If any gate fails, fix the demonstrated cause and restart the **whole**
   same-revision gate. See `2026-11-29-e30-final-ak-gate-runbook.md` for the
   full A–K criteria; do not stitch results from different revisions into a
   fictitious pass.

**Release status at this checkpoint: NOT APPROVED.** Owner handoff is complete;
remaining Android/device gates are blocked by access/tooling, not silently
waived. There is no newly generated final APK.

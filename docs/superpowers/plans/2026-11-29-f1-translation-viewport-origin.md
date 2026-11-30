# F-1 Translation Foreground Geometry Implementation Plan

**Goal:** Eliminate source-proven holder-scroll clipping and translation-only coordinate drift in the Korean meaning overlay without altering Apple's native text ownership or the shared refresh clock.

**Scope:** The translation foreground and its pulse integration. The other A–K categories and device evidence are separate. An observed static defect is not proof of the original user's on-device symptom.

**Global constraint:** By the owner's explicit instruction, do not run Gradle, JUnit, Python tests, lint, APK builds, device checks, or the consolidated A–K validation until the final gate after K. Author regression tests first and leave them **unexecuted**. Static source inspection and `git diff --check` are permitted. This overrides the executing-plans/test-driven-development run-now steps; record it as a ruling.

## Task 1 — Cover the translation-specific composite geometry

- Extend `AppleOverlayClipPolicyTest.kt` with a meaning-fragment fixture combining fractional additive child/ancestor translations, a holder scrolled in Y, padding, and the visible ink interval.
- Assert the corrected content-space bounds and actual painted origin. Demonstrate the old hard clip's added lost ink numerically.
- Do **not** execute the test until the A–K gate.

## Task 2 — Reuse existing overlay geometry primitives

- In `AppleKoreanTranslationForeground`, capture `AppleOverlayHolderViewport`, synchronize `Drawable` bounds and invalidate the new viewport when scroll changes, and clip in holder content coordinates.
- Capture `AppleOverlayTranslationOffset` for each translated fragment; translate the `Canvas` via `AppleOverlayMappedTextOrigin.paintedLeft/paintedTop`. Unsupported transforms retain prior untransformed fallback rather than fabricating a matrix.
- Calculate diagnostic ink bounds from the same fractional origin, rounding outward.
- In `AppleNativeTranslationHighlight.Pulse.attachForeground`, call `syncBounds` for new and reused drawable, removing fixed origin-zero bounds.
- Preserve original TextView alpha recovery, generation/adapter authorization, and the single shared update schedule.

## Task 3 — Review and handoff

- Verify the diff against the contract by source review and `git diff --check`, without invoking test/build execution.
- Record observed behavior, residual risks, and the unexecuted gate in the F diagnosis ledger.
- Commit the bounded F-1 change. Re-audit F for partial foreground ownership, stale movement and duplicate paint after that commit.

**Ruling:** The owner's final-only validation request supersedes the skill's per-task RED/GREEN requirement; tests can only provide *future coverage* until the gate.

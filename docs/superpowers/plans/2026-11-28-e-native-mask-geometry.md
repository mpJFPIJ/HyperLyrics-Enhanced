# E Native Mask Geometry Evidence Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans for native implementation. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Capture bounded, privacy-safe evidence of Apple Music 6.5.3's real masked rectangle edges crossing native Japanese glyph ink, without mutating the host mask.

**Architecture:** Continue the existing one-shot, owner-gated `linewide_host_gradient_mask` probe. Reflect only the known 6.5.3 mask object's `Rect e`, project bounded API 35+ shaped-ink boxes from **binding-verified, single-line Japanese source word views** into that same Flexbox content space, and report conservative intersection counts with an explicit completeness indicator. No traversal or reflection is added to the regular 16-ms karaoke paint loop beyond the existing probe gate.

**Tech Stack:** Kotlin, Android API 33+, Xposed/NPatch, Apple Music 6.5.3, JUnit 4 source regressions.

**Spec:** `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`, Finding E-2; `docs/diagnostics/2026-11-28-host-653-source-investigation.md`.

## Global Constraints

- E only; no A–D/F–K behavior changes or native mask mutation.
- Only source edits, read-only APK/video analysis, `git diff --check`, and WIP commits; **no Gradle, unit tests, lint, CI, APK/device run** before the single A–K final gate.
- Transport only bounded numeric fields; no lyrics, timestamps, song IDs, raw object identities or text.
- Fail closed if the verified 6.5.3 reflected mask shape differs.
- No unbounded per-frame allocations or polling.

## Review Focus

1. Mask edge strictly inside a single-line shaped-ink box: count a candidate, not a proven pixel loss.
2. Mask and glyph overlap vertically but not horizontally: count zero.
3. Invalid rectangles and edges exactly at ink extremes: count zero.
4. Unsupported ancestor scale/rotation, multiline, missing API 35 glyph box: skip and mark coverage incomplete.
5. More than 24 verified source words/masks: bound the expensive sample and mark coverage incomplete.

### Task 1: Geometry evidence and privacy boundary

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleUiProbeSamplingPolicy.kt`
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicy.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleUiProbeSamplingPolicyTest.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicyTest.kt`

**Interfaces:**
- Produce: `AppleNativeGradientRect(left, top, right, bottom)` and `AppleNativeGradientMaskEdgePolicy.crossingInkCells(ink, masks): Int`.
- Extend `AppleNativeGradientMaskMetrics` with `maskRectCount`, `maskEdgeInkCells`, `maskMeasuredCells` and `maskGeometryComplete`.
- Consume: existing `AppleOverlayTranslationOffset`, `AppleOverlayTextInkBounds`, `AppleReflection.field`, and `AppleUiTraceTransportPolicy`.

- [ ] **Step 1: Author source regression cases first.** Assert hand-derived counts for a mask edge across a glyph, full coverage, exact edge alignment, malformed bounds, horizontal disjointness, overlapping multiple masks and privacy allowlist sanitization.
- [ ] **Step 2: Defer RED execution.** User explicitly prohibits intermediate executable validation; record tests as unexecuted and leave red-green verification for the final A–K gate.
- [ ] **Step 3: Add pure geometry policy and four numeric report fields.** Prioritize twelve canonical safe IPC fields including build/sample; retain nonprioritized legacy details only in private process logs.
- [ ] **Step 4: Probe reflected mask rectangles and native ink only inside the existing posted, owner-current one-shot callback.** Validate the exact class and field type before using, bound at most 24 masks/children, skip unsupported transforms, never change host masks.
- [ ] **Step 5: Source-only review.** Check IPC filtering, pixel-space mapping, owner lifecycle, allocations and whether the masks were truly drawn on the frame observed. Run `git diff --check` only, not compilation/tests.
- [ ] **Step 6: Independent review, document evidence limits and WIP commit.** Record which claims are APK-proven and which are still device hypotheses.

**Expected final-gate checks:** execute JUnit cases; verify Android compile; install the same generated version on Apple Music 6.5.3/Android 16; correlate sampled mask-edge geometry with exact image frames. Do not claim E closed from numbers alone.

## Source-only execution ledger (2026-11-28)

- Authored, unexecuted regression sources in the two listed test files. The required RED/GREEN observation is explicitly **pending**, not waived or claimed to have passed.
- Read-only APK cross-check established that the host mask object's `e` field is a `Rect` and the `f` Paint uses `DST_IN`. Its horizontal `LinearGradient` has equal y endpoints.
- Ruling: use binding-verified native word references and API 35+ **single-line shaped ink** rather than full TextView rectangles or multiline font envelopes; the latter overcount blank gaps. Cost: incomplete coverage for multiline and Android API 33–34, which the metric explicitly exposes.
- Ruling: retain all old details in the local provider trace; prioritize 12 safe numeric IPC fields including coverage, omitting older `maxSourceLines`/`maskAvailable` only from this stage's IPC. Cost: those two older counts are not in the app-side transport snapshot, but remain locally logged.
- Independent source review found and the patch addressed false positives from envelope overreach, missing measurement coverage, fractional zero-area glyph boxes and an SDK-guard/lint risk. Reviewer subsequently reported no remaining Critical/Important source findings. No executable verification occurred.

# E Native Ink Clipping Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stop internally wrapped Hangul overlay ink from overlapping Japanese glyphs and reserve enough actual line ink space without changing Apple's native lyrics or timing.

**Architecture:** Use a pure numeric placement policy fed by the real `StaticLayout` line baselines and `TextPaint` metrics. The overlay's draw path and its once-per-install line-spacing reservation use the same measured geometry. Leave holder hard clipping and source-generation gates intact.

**Tech Stack:** Kotlin, Android `TextView`, `StaticLayout`, `Drawable`, JUnit4 (source-only until final gate).

**Spec:** `docs/superpowers/specs/2026-11-28-e-native-ink-clipping-design.md`

## Global Constraints

- Apple Music **6.5.3**, Galaxy Buddy3 Android 16, rootless NPatch compatibility.
- Preserve native original source TextViews and timestamps; no globally guessed syllable timing or margin.
- Source-derived regression tests are authored **before** production edits, but no Gradle/JVM/lint/APK/device execution before the user's final A–K acceptance gate.
- Do not claim passing tests or device-fixed glyphs. Maintain the existing bound, content-free diagnostic probes.

## Review Focus

1. Reading `fontMetrics.top` is negative, so an origin based only on native ink bottom could overlap the native glyph; regression must check exact separation.
2. `includePad(false)` can make `Layout.height` smaller than font ink span; regression must check reserve height from both.
3. Multi-line `StaticLayout` must reserve the complete first-to-last ink extent, not only its first line.
4. Ordinary font metrics must not receive a smaller reservation than before.
5. A measurement not yet ready must keep the old no-draw/rebind gate, not fabricate positive space.
6. The original Japanese **next-line baseline advance** can be smaller than
   its own full font envelope. Reading-only gap heights are insufficient in
   that case; pin negative original native-ink clearance before computing the
   maximum per-visual-line reservation.
7. Preserve the legacy `Float` multiplication in `ceil(size * 0.3f)`; a
   Double rewrite silently loses 1px at 50px text size.

---

### Task 1: Source-anchored ink geometry

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleNativeSoftWrapReadingOverlay.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleSoftWrapResumePolicyTest.kt`

**Interfaces:**
- Produces: `AppleSoftWrapInkPlacementPolicy.originY(sourceBaseline: Float, sourceFontBottom: Float, firstBaseline: Int, fontTop: Int, readingTextPx: Float): Float` and `reserveGapPx(layoutHeight: Int, firstBaseline: Int, lastBaseline: Int, fontTop: Int, fontBottom: Int, readingTextPx: Float): Int`.
- Consumes: existing `StaticLayout`, `TextPaint.fontMetricsInt`, source `Layout.getLineBaseline`, and the **full native `source.paint.fontMetrics.bottom` envelope** (not the previous `descent` shortcut).

- [x] Write regression cases proving old 20px-font ink overlap (source ink bottom 104, first baseline 16, font top -22), no overlap after correction, measured native ink clearance including compact line advance, multiline extent, exact Float guard, ordinary layout never losing old reserve, and invalid geometry failing closed.
- [x] RED execution: **deferred**, not run, by user's final A–K gate; mark unexecuted in ledger.
- [x] Implement pure policy with first-ink-top alignment and reservation based on max of measured Layout height/ink span **and** required extra space after the measured original native next-line ink clearance.
- [x] Wire policy in overlay constructor and draw path, caching immutable reading font metrics per painter rather than allocating per karaoke frame, without changing source measurement, restore, canvas clip or ownership.
- [x] GREEN / full-suite execution: **deferred**, not run, by user's final A–K gate. Perform source consistency and `git diff --check` only.
- [x] Create a clearly labeled unverified `wip(lyrics-e)` checkpoint (source-level only; no execution gate).

### Task 2: E painter boundary audit and evidence handoff

**Files:**
- Read: `AppleHangulReadingForeground.kt`, `AppleLineWidePronunciationRow.kt`, `AppleNativeSoftWrapReadingOverlay.kt`, host 6.5.3 investigation and existing clip regression sources.
- Create: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Consumes: Task 1 placement contract and existing `linewide_paint_clip`, `softwrap_paint_clip`, `linewide_source_ink_geometry`, `linewide_host_gradient_mask` probe stages.
- Produces: accurate distinction between source-proven correction and host-dependent unanswered E causes for the final A–K gate.

- [x] Trace draw ownership, root and inherited Canvas clipping, extra native line-spacing restoration, rebind and `includeFontPadding` branches.
- [x] Document deterministic overlap and unverified native gradient/clip path, with exact counterexamples and matching-build proof required.
- [x] Source-only `git diff --check`, branch/status and file/test inventory. No simulated Android success claim.
- [x] Independently review, repair discovered compact-native-line and Float-guard defects test-first, then record the remaining device limits and checkpoint.

### Task 3: Fallback-font envelope follow-up (source-only, 2026-11-28)

**Files:**
- Modify: `AppleNativeSoftWrapReadingOverlay.kt` (same full path as Task 1)
- Test: `AppleSoftWrapResumePolicyTest.kt` (same full path as Task 1)
- Update: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Produces: `AppleSoftWrapInkPlacementPolicy.measuredFontEnvelope(baseFontTop: Int, baseFontBottom: Int, lines: List<AppleSoftWrapMeasuredLine>): Pair<Int, Int>` and fallback-aware native source clearance.
- Consumes: Android `StaticLayout.Builder.setUseLineSpacingFromFallbacks`, `Layout.getLineAscent`, `Layout.getLineDescent`, and the existing ink placement/gap policy.

- [x] Author source-derived cases for Hangul fallback larger than base paint, middle-line extremes, and native source fallback geometry **before changing production code**.
- [x] RED execution: **deferred by user's no-intermediate-tests instruction**. This does not constitute a verified RED result.
- [x] Enable measured fallback line spacing and cache conservative across-all-lines font envelopes; preserve source original measured descent before modifying native line spacing.
- [ ] GREEN and full-suite execution: **deferred to final A–K gate**. Do not mark this complete from source inspection.
- [x] Independent source-only review, repair source-confirmed issues, and document limitations. WIP checkpoint follows Task 4.

### Task 4: Address independent E follow-up findings (source-only)

**Files:**
- Modify: `AppleNativeSoftWrapReadingOverlay.kt`, `AppleHangulReadingForeground.kt`, `AppleLineWidePronunciationRow.kt`
- Test: `AppleSoftWrapResumePolicyTest.kt`
- Update: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Produces: `AppleSoftWrapResumePolicy.sameSourceLineMetrics`,
  `AppleSoftWrapInkPlacementPolicy.spacingFreeSourceDescent`,
  `AppleSoftWrapInkPlacementPolicy.includeDrawingBounds` and
  `AppleOverlayTextInkBounds.diagnosticBounds`.
- Consumes: original native source Layout before painter installation;
  API 34 `getLineBottom(index, false)` and API 35
  `computeDrawingBoundingBox`, with compatible fallback behavior below each.

- [x] Author regression source for signed native leading and API-33 fail-closed fallback, unchanged UTF-16 source with reflowed line metrics, and outward-rounded actual glyph bounds.
- [x] RED / GREEN executions: **deferred to final A–K gate**, not observed.
- [x] Fix the three independently reviewed important risks while preserving native source text, original clocks, owner guards, root clipping and bounded diagnostics.
- [x] Final source-only diff and static audit (`git diff --check` only); create a clearly labeled unverified WIP checkpoint. No executable verification claim.

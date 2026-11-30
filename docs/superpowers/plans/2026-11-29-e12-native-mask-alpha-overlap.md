# E-12 Native Mask Alpha / Rect-Overlap Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Separate an opaque or dirty Apple Music 6.5.3 gradient mask from a clean transparent mask whose rectangle may overlap another active mask, without modifying native rendering or claiming sampled pixel color.

**Architecture:** Add a pure Kotlin comparison of bounded, in-memory cached mask snapshots (`Rect e`, colors `g`, stops `h`, dirty `j` and Paint shader presence). Compare only clean, positive-area rectangles; count geometric overlap pairs and pairs in which **both** masks have a non-opaque color stop. Sample the verified native mask class once, after an eligible wrapped lyric draw, using the existing owner gate. Export ten numeric-only, stage-specific fields; fail closed on absent data, invalid gradient shape, cap overflow or inactive layer.

**Tech Stack:** Kotlin/Android reflection; unexecuted JUnit test sources; content-free NPatch diagnostic IPC.

**Spec:** `docs/superpowers/specs/2026-11-28-e-native-ink-clipping-design.md`

## Global Constraints

- The original Apple Music 6.5.3 paint, cache, colors, stops, alpha scalar and shader must never be changed by this probe.
- Keep the single existing owner-gated, one-shot post-draw probe and `BuildConfig.DEBUG` restriction; no new hot-path scans.
- Max 24 top masks and 24 bottom masks; max 32 color/stop entries per mask; count every unordered mask pair at most once.
- No native keys, exact coordinates, color/stop arrays, lyric text or song identities may cross rootless IPC; the new stage gets exactly ten numeric aggregate fields plus build/sample.
- An array with one non-opaque color stop is only a **candidate** for pixel attenuation. A geometric overlap is not a glyph/pixel proof.
- No Gradle, JUnit, CI, lint, build or device execution until the user-authorized consolidated A–K gate; the unit and IPC tests remain authored, unexecuted.

## Approaches

1. **Selected:** one-shot projection of clean native Rect / shader color-stop states into a pure numeric overlap policy. This differentiates multiple candidates without altering native pixels.
2. Count only rectangle intersections: cheaper but cannot rule out opaque default `R` masks; the native shader is now proven dynamic.
3. Render/screenshot injected native shaders to sample alpha: rejected because it changes sensitive drawing semantics and violates the final-only device gate.

## Review Focus

1. Two positive-area rectangles must overlap in both X and Y; touching just one edge or zero-area Rect never counts.
2. Two overlapping masks with opaque-black default colors count as geometric overlap, **not** transparent overlap.
3. One transparent mask and one opaque mask count as one transparent candidate, zero potentially compounding pairs.
4. Dirty masks, missing Paint shaders, invalid stop order/length/NaN, unknown cache and >24 caps cannot produce a complete verdict.
5. A stage with exactly twelve IPC fields must reject globally permitted coordinates, keys, arbitrary colors and secret text even if supplied as extras.

---

### Task 1: Pure alpha / overlap discrimination

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleUiProbeSamplingPolicy.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleUiProbeSamplingPolicyTest.kt`

**Interfaces:**
- `AppleNativeMaskLayerSnapshot(rect, dirty, colors: List<Int>, stops: List<Float>?, shaderPresent)` contains only bounded local copies; the collection never leaves the process.
- `AppleNativeMaskLayerCompositionPolicy.compare(top,bottom,notGone,width,height)` returns ten integer/Boolean fields and `details()`.
- A complete snapshot requires an active host, both exact caches present/in cap, no dirty or missing shaders, and >=2 colors with valid monotonically nondecreasing 0..1 stop positions if present. Skipped zero-area Rects are understood, not an unknown state.

- [x] Author hand-computed synthetic overlap, edge-touch, opaque default, dirty/unknown/overflow, color-stop anomaly and no-top tests before implementation.
- [x] Implement the minimum pairwise comparison and explicit completeness conditions.
- [x] Leave RED/GREEN/full-suite execution deferred, with no pass claims.

### Task 2: Safe host-state projection and IPC

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicy.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicyTest.kt`
- Modify: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- `linewide_host_mask_composition` has `compTopEntries`, `compBottomEntries`, `compDrawableRects`, `compOverlapPairs`, `compTranslucentRects`, `compTranslucentPairs`, `compDirtyEntries`, `compMissingShaders`, `compStopAnomalies`, `compComplete`.

- [x] Author an IPC allowlist test that tries to smuggle globally safe geometry fields into this stage.
- [x] Reflect only the exact known native mask owner/paint/Rect/array fields, copy arrays under the 32-stop cap, and invoke the policy under the existing DEBUG post-draw gate.
- [x] Add stage-specific 12-field IPC priority, document how these measures differ from actual pixel alpha, and extend the final gate scenarios.
- [x] Statically inspect and commit unexecuted sources only.

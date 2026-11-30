# E-10 Native Gradient Draw-Rect Consistency Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Distinguish a cached native gradient mask's immutable constructor drift (E-8) from its mutable draw rectangle being stale or absent in Apple Music 6.5.3, with no native renderer changes.

**Architecture:** Reconstruct the exact `dispatchDraw()` `Rect.set` branch from the supplied 6.5.3 DEX and use a fail-closed, pure Kotlin policy to compare the current host size/padding and mask `a`/`b` with cached `Rect e`. Sample `j` dirty flags read-only under the existing owner-gated, one-shot problematic-wrap probe. Export only aggregate count fields through a stage-specific IPC allowlist.

**Tech Stack:** Android/Kotlin, pure JUnit regression source, reflection against pinned Apple Music 6.5.3 DEX, privacy-safe diagnostics.

**Spec:** `docs/superpowers/specs/2026-11-28-e-native-ink-clipping-design.md`

## Global Constraints

- No `v()`/`w()` calls, native shader/padding/Rect/cache mutation or new per-frame hook.
- No actual coordinates, native keys, song/lyric text or object identities in the diagnostic event.
- Only the exact 6.5.3 host and nested mask classes may be reflected, with at most 24 TOP/BOTTOM entries each; the nested mask's `k` owner must match the sampled host.
- Source evidence is not proof of the E white seam, stale shader or rendered alpha; `j=true` or missing/invalid data must not become a clean result.
- The user explicitly forbids intermediate Gradle/JUnit/CI/lint/APK/device verification until the consolidated A–K gate. Author tests, leave them unrun, and make only static review claims.

## Approaches

1. **Chosen:** compare stored `Rect e` to the current DEX-proven `Rect.set` formula when `j=false`, with separate counts for dirty/unresolved/no-mask-layer states. Low cost, discriminates stale shader from E-8 stale constructor.
2. Observe only the existing E-4 mask-edge count. No new risk, but it cannot distinguish stale mutable draw rectangles from valid constructor bounds.
3. Force native shader or cache refresh. Rejected: changes host rendering before the same-build evidence and risks creating new visual artifacts.

## Review Focus

1. `a<=0` clamps the top to zero instead of simply adding padding; regression must distinguish `a=0` and `a=1`.
2. `b+paddingTop == height-paddingBottom` expands the bottom to the full height, not to the content bottom.
3. Dirty `j=true`, empty Rect, missing TOP cache, unknown reflection and arithmetic overflow must not be conflated with a clean comparison.
4. Source `Rect.set(0,top,width,bottom)` feeds a horizontal `LinearGradient(0,top,width,top)`; no actual shader alpha or pixel clipping can be inferred from rectangle geometry alone.
5. The IPC must drop even globally permitted coordinates for the new stage, and field count must fit the 12-field snapshot cap.

---

### Task 1: Pure native Rect contract

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleUiProbeSamplingPolicy.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleUiProbeSamplingPolicyTest.kt`

**Interfaces:**
- `AppleNativeMaskDrawRectPolicy.expected(a,b,width,height,paddingTop,paddingBottom): AppleNativeGradientRect?` uses checked `Long` arithmetic.
- `compare(topMasks: List<AppleNativeDrawMask>?, bottomMasks: List<AppleNativeDrawMask>?, width,height,paddingTop,paddingBottom,visible): AppleNativeMaskDrawRectMetrics` compares clean masks only.
- `AppleNativeDrawMask(a:Int,b:Int,dirty:Boolean,rect:AppleNativeGradientRect)` is a content-free snapshot.

- [x] Author literal, hand-computed regressions for zero/positive/negative `a`, bottom padding seam, stale clean `Rect`, dirty skip, empty rectangles, unknown, overflow, >24, and no TOP gating.
- [x] Defer the RED/GREEN test execution under the explicit final-only gate; document unverified tests.
- [x] Implement the minimum pure policy and count metrics, rejecting unrepresentable or incomplete snapshots.
- [x] Manually compare every branch of `dispatchDraw()` against the DEX register-level `Rect.set` path.

### Task 2: Bounded native observation and IPC

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicy.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicyTest.kt`
- Modify: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Existing owner/post-draw gate calls a debug-only, exact-class snapshot and exports `linewide_host_mask_rect_state` with 9 content-free counts/flags.
- No calls into the native host except getters and read-only field access.

- [x] Author the exact stage-specific privacy regression before production IPC code.
- [x] Reflect only `O`, `P`, mask `a`, `b`, `e`, `j`, `k` (owner identity check only) and host dimensions/padding/visibility; copy the `Rect` into a pure snapshot.
- [x] Add the diagnostic stage inside the existing posted closure, guarded by `BuildConfig.DEBUG` to avoid additional release overhead.
- [x] Document the formula, TOP-cache rendering gate, horizontal shader, limitations and A–K acceptance cases.
- [x] Run `git diff --check` / cached check only, preserve as an explicitly unverified WIP commit.

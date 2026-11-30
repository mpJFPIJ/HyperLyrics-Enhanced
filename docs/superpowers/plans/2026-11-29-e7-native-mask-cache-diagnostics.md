# E-7 Native Mask Cache Diagnostic Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Observe whether Apple Music 6.5.3's native mask cache keys diverge from current Flex lines without modifying host caches or rendering behavior.

**Architecture:** Extend the existing one-shot, post-draw, owner-checked mask diagnostic with a second bounded, numeric-only cache-key snapshot. Read the verified 6.5.3 `Cc/c.o` Flex-line keys and the top/bottom `SparseArray` keys via guarded reflection, compare them in a pure policy, and export only aggregate counts through a separately allowlisted diagnostic stage.

**Tech Stack:** Kotlin, Android view hooks, pure JUnit policies, native Apple Music 6.5.3 DEX evidence.

**Spec:** `docs/superpowers/specs/2026-11-28-e-native-ink-clipping-design.md`

## Global Constraints

- Apple Music 6.5.3 + NPatch; do not change original words, timing, hit areas, gradients, mask objects, or private host caches.
- User-required final-only gate: do not run Gradle/JUnit/Lint/CI, build an APK, or claim Android-device resolution during this E substep.
- Never log raw lyric text, song identity, actual cache keys, object identities, credentials, or unbounded arrays.
- Missing/unknown host structure and truncated samples are **incomplete**, never interpreted as agreement.
- Existing `linewide_host_gradient_mask` diagnostic and its twelve-field transport are unchanged.

## Review Focus

1. A missing native field must produce `complete=0`, not a false clean comparison; covered by Task 1 unknown-input test.
2. An unmatched cached key is evidence of divergent cache populations, not proof of a visible seam; documented in Task 2.
3. Top and bottom caches can disagree; covered by Task 1 symmetric-difference test.
4. Duplicate Flex-line keys and more than 24 entries must not be judged complete; covered by Task 1 edge cases.
5. The rootless diagnostic must reject lyric text and expose only bounded counts; covered by Task 2 transport test.

---

### Task 1: Pure comparison of current Flex lines and cached masks

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleUiProbeSamplingPolicy.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleUiProbeSamplingPolicyTest.kt`

**Interfaces:**
- Produces: `AppleNativeMaskCacheKeyPolicy.compare(currentRows: List<Int>?, topKeys: List<Int>?, bottomKeys: List<Int>?): AppleNativeMaskCacheKeyMetrics`.
- Consumes: immutable key lists from the Android adapter, not Android classes.

- [ ] Write regression tests for normal matches, top/bottom divergence, cache orphans, missing source, repeated row keys, empty rows and cap exhaustion.
- [ ] Respect the final-only test-execution gate; RED/GREEN execution remains explicitly pending.
- [ ] Implement bounded comparison and content-free `.details()` output.
- [ ] Read implementation and tests as an independent static review.

### Task 2: One-shot 6.5.3 read-only host snapshot and privacy transport

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicy.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicyTest.kt`
- Document: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Consumes: Task 1 `compare()` and the existing `AppleLyricUiRuntimeProbe.recordLazy` bounded sampling gate.
- Produces: `linewide_host_mask_cache_keys` stage, with only numeric counts and a `cacheKeyComplete` flag.

- [ ] Write a transport regression that drops raw lyrics, actual keys, and unapproved fields.
- [ ] Respect final-only test-execution gate; RED/GREEN execution remains pending.
- [ ] Read `getFlexLines()` and exact native `O`/`P` SparseArrays only for the sampled 6.5.3 Flexbox; no mutation or per-frame reflection.
- [ ] Extend stage-specific twelve-field transport allowlist and document limitations.
- [ ] Inspect `git diff --check`, source/DEX consistency, and test coverage without claiming runtime verification.

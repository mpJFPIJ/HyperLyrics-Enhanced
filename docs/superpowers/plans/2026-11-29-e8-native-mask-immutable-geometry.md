# E-8 Native Mask Immutable Geometry Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Detect same-key cached native mask boundaries that contradict the current Apple Music 6.5.3 Flex lines, without changing host painting or timing.

**Architecture:** Derive *only* invariant constructor fields directly from the supplied 6.5.3 `FullWidthAlphaGradientFlexboxLayout.w()` DEX. Compare bounded read-only snapshots with a pure policy, then add a separate, privacy-filtered post-draw diagnostic to the existing one-shot owner gate. Correct the E-7 assumption about conditional bottom-mask creation.

**Tech Stack:** Kotlin, Android 6.5.3 Dex reflection, pure JUnit and diagnostic privacy policy.

**Spec:** `docs/superpowers/specs/2026-11-28-e-native-ink-clipping-design.md`

## Global Constraints

- Do not change native Apple Music view hierarchy, mask objects, cache contents, karaoke clocks or glyph drawing.
- No raw Flex keys, mask coordinates, native words, lyrics, user identifiers or object identities in IPC or normal logs; export only aggregate counts.
- Reject unknown classes, missing fields, duplicate keys, integer overflow and populations beyond 24 as incomplete.
- User-mandated final-only verification gate: author regression tests but do not run Gradle/JUnit/CI, create an APK, or claim device success now.
- E-7 remains intact. Top-only caches may be legitimate; a top/bottom key difference alone is not a bug verdict.

## Review Focus

1. Bottom mask may be intentionally absent: test a complete top-only snapshot.
2. A stale cache can reuse the same key: test one mismatched immutable edge with otherwise matching keys.
3. Native constructor override controls some horizontal boundaries: never compare unknown top `b` or bottom `a` to invented values.
4. Overflow, duplicate keys and unknown reflection must never report clean geometry: test fail-closed cases.
5. Rootless IPC must drop actual keys, lyric text and mask coordinates: test expected exact counts-only event.

---

### Task 1: Pure invariant comparison

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleUiProbeSamplingPolicy.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleUiProbeSamplingPolicyTest.kt`

**Interfaces:**
- Produces: `AppleNativeMaskImmutableGeometryPolicy.compare(lines: List<AppleNativeMaskFlexLine>?, topMasks: List<AppleNativeCachedMask>?, bottomMasks: List<AppleNativeCachedMask>?): AppleNativeMaskImmutableGeometryMetrics`.
- Consumes: host Flex `(o,g,h)` and cached immutable `(key,a,b,c,d)` snapshots, not Android View classes.

- [x] Write normal, same-key drift, top-only, unknown, duplicate, orphan, cap and overflow regression source.
- [x] Defer RED/GREEN execution to the final A–K gate, explicitly marking the tests unverified.
- [x] Implement the pure policy with `Long` checked arithmetic and the precise 6.5.3 DEX field invariants.
- [x] Static review against each DEX constructor register and expected test value.

### Task 2: Native snapshot and privacy transport

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleHangulReadingForeground.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicy.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/utils/diagnostics/DiagnosticPrivacyPolicyTest.kt`
- Document: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Consumes: Task 1 `compare()` and the existing one-shot post-draw native mask probe.
- Produces: numeric-only `linewide_host_mask_immutable` stage with field-specific coverage and mismatch counts.

- [x] Write exact privacy-contract regression source before the production change.
- [x] Guard reflection to verified native `Cc.c` and `FullWidthAlphaGradientFlexboxLayout$a`, read at most 24 cells from each collection.
- [x] Do not mutate `O`/`P` or call `v()`, `w()`, `invalidate()` or native drawing methods.
- [x] Correct E-7 cache-pair wording and document why snapshot mismatch is evidence, not a measured clipping cause.
- [x] Run `git diff --check` and a manual source/DEX review; do not claim test/build/device success.

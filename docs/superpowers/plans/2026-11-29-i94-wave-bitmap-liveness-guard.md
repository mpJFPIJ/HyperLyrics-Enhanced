# I-94 Wave Bitmap Liveness Guard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. RED/GREEN execution deferred by explicit user instruction.

**Goal:** Ensure native Bitmap `isRecycled` getter faults never escape the wave artwork ingress and defer/replay decision points.

**Architecture:** One pure predicate accepts a getter thunk; each of four native-artwork ingress/fallback sites calls it while preserving its existing failure branch.

**Tech Stack:** Kotlin, Android Bitmap, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-i94-wave-bitmap-liveness-guard-design.md`

## Global Constraints

- No Gradle/JUnit/Python/lint/CI/device execution before final A–K gate.
- Keep native Apple shader and mask untouched; no push, PR or merge.
- Do not recycle or mutate the caller-owned Bitmap.

## Review Focus

1. Non-recycled Bitmap remains available.
2. Recycled Bitmap is rejected.
3. Throwing liveness getter is rejected without propagating.
4. A later successful getter independently recovers.
5. Real ingress paths retain their native fallback/deferral behavior.

---

### Task 1: Guard each wave artwork ingress

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveBitmapLiveness.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveBitmapLivenessTest.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`

**Interfaces:**
- Consumes: `Bitmap.isRecycled` on existing artwork handles.
- Produces: `isWaveBitmapNotRecycled(isRecycled: () -> Boolean): Boolean`.

- [ ] Step 1: Author tests first for all five review conditions.
- [ ] Step 2: RED (`./gradlew :app:testDebugUnitTest --tests '*WaveBitmapLivenessTest'`) **NOT EXECUTED** until final A–K.
- [ ] Step 3: Implement helper; replace four unguarded ingress probes, keeping their existing branches.
- [ ] Step 4: GREEN/full tests **NOT EXECUTED** until final A–K.
- [ ] Step 5: `git diff --check`, inspect diff and commit as source-only change.

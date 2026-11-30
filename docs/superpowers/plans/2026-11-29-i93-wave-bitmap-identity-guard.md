# I-93 Wave Bitmap Identity Guard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement task by task. User has explicitly deferred executable checks to the single A–K gate; all RED/GREEN commands stay pending.

**Goal:** Contain native Bitmap metadata failures before wave-color scheduling commits new token state.

**Architecture:** Extract one pure metadata-to-key helper adjacent to the island wave code. The real scheduler passes lazily evaluated Bitmap getters; a null result returns before sampling and before updating desired/pending state.

**Tech Stack:** Kotlin, Android Bitmap, JUnit4 (authored only).

**Spec:** `docs/superpowers/specs/2026-11-29-i93-wave-bitmap-identity-guard-design.md`

## Global Constraints

- Do not run JVM/Gradle/Python/lint/device/CI checks before final A–K gate.
- Do not touch Apple Music 6.5.3 native mask/shader; do not push or merge.
- Preserve the existing key shape, same-input dedupe and caller Bitmap ownership.

## Review Focus

1. Native generation getter throws: no state change or propagation.
2. Native width or height getter throws: no allocation or token change.
3. Native size is zero/negative: no sampling begins.
4. Valid metadata: preserve key formatting and single getter reads.
5. Subsequent healthy callback after a failed getter can independently retry.

---

### Task 1: Pure wave identity key and scheduling integration

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveBitmapInputIdentity.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveBitmapInputIdentityTest.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`

**Interfaces:**
- Consumes: `Bitmap.generationId`, `width`, `height`, existing `useGradient`.
- Produces: `waveBitmapInputToken(identity: Int, generationId: () -> Int, width: () -> Int, height: () -> Int, gradient: Boolean): String?`.

- [ ] **Step 1:** Author JUnit tests first for all five review conditions, including the actual scheduling callsite shape.
- [ ] **Step 2:** RED: `./gradlew :app:testDebugUnitTest --tests '*WaveBitmapInputIdentityTest'` — **NOT EXECUTED** per user, defer to final A–K gate.
- [ ] **Step 3:** Implement helper; change scheduler to return early when helper returns null. No changes to native colors or sample ownership.
- [ ] **Step 4:** GREEN/full suite: **NOT EXECUTED** per user, defer to final A–K gate.
- [ ] **Step 5:** Inspect `git diff --check`, source and commit I-93 with explicit unexecuted-test note.

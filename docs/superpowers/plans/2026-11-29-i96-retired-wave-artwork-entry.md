# I-96 Retired Wave Artwork Entry Fencing Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Explicit user constraint defers runnable RED/GREEN validation to final A–K.

**Goal:** Prevent late cover callbacks from resurrecting a retired island wave-color worker.

**Architecture:** Three existing lifecycle checks: public ingress before metadata, ingress's posted main-thread closure, and common palette scheduler before any executor recreation.

**Tech Stack:** Kotlin, Android Handler/Bitmap, JUnit4 source-wiring tests.

**Spec:** `docs/superpowers/specs/2026-11-29-i96-retired-wave-artwork-entry-design.md`

## Global Constraints

- Tests, Gradle, lint, Python and device runs deferred to the one A–K final gate.
- Never change Apple native mask/shader, push or merge.
- No reset of `watchdogRetired` on the old module singleton.

## Review Focus

1. Retired callback before posting skips metadata and worker scheduling.
2. Callback posted pre-release but executing post-release is rejected.
3. Any direct route to common scheduler respects retirement before executor reuse.
4. Live callback still follows its original palette scheduling path.
5. Release's existing handler cancellation and palette rollback stay intact.

---

### Task 1: Fence retired wave cover callbacks

**Files:**
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandWaveColorReleaseTest.kt` (extend)
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`

**Interfaces:**
- Consumes: `isWaveRetired()` and existing release ordering.
- Produces: guarded `onMediaArtworkUpdated` and `scheduleOptimizedColors`.

- [ ] Step 1: Write source-lifecycle contract tests before modifying hook.
- [ ] Step 2: RED targeted `./gradlew :app:testDebugUnitTest --tests '*IslandWaveColorReleaseTest'` — **NOT EXECUTED** until A–K.
- [ ] Step 3: Add guards at public ingress, inner main callback, and common scheduler entry.
- [ ] Step 4: GREEN/full suite **NOT EXECUTED** until A–K.
- [ ] Step 5: Source review, `git diff --check`, commit source-only stage.

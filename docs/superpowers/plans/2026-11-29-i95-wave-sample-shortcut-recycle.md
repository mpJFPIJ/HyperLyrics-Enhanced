# I-95 Wave Sample Shortcut Disposal Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. All RED/GREEN checks deferred at user's direction.

**Goal:** Prevent disposal exceptions on three wave-token reuse shortcuts from aborting valid color replay.

**Architecture:** One pure discard helper catches native disposal exceptions, and existing scheduler shortcuts invoke it instead of directly recycling the owned sample.

**Tech Stack:** Kotlin, JUnit4, Android Bitmap.

**Spec:** `docs/superpowers/specs/2026-11-29-i95-wave-sample-shortcut-recycle-design.md`

## Global Constraints

- No executable checks until final A–K gate; preserve original native Apple mask/shader.
- No push, PR, merge; source-only commits permitted.
- Discard newly owned Bitmap, never caller's source Bitmap.

## Review Focus

1. Ordinary disposal still invoked once.
2. Throwing disposal never propagates to color replay.
3. Desired/current token shortcut retries same owned-sample disposal policy.
4. Pending-token shortcut retains its original early exit.
5. Cached-token shortcut remains able to apply cached colors after failure.

---

### Task 1: Exception-safe owned-sample shortcut release

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveSampleDiscard.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveSampleDiscardTest.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`

**Interfaces:**
- Consumes: newly owned `Bitmap` and its `recycle()` operation.
- Produces: `discardWaveSampleSafely(discard: () -> Unit): Unit`.

- [ ] Step 1: Author five focused JUnit checks first.
- [ ] Step 2: RED (`./gradlew :app:testDebugUnitTest --tests '*WaveSampleDiscardTest'`) **NOT EXECUTED** until A–K.
- [ ] Step 3: Implement helper and use at all three shortcut sites only.
- [ ] Step 4: GREEN/full suite **NOT EXECUTED** until A–K.
- [ ] Step 5: Source inspection, `git diff --check`, local commit.

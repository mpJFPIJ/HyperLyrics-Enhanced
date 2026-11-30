# I-97 Wave Scheduling Outcome Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Runnable validation explicitly deferred until final A–K.

**Goal:** Do not suppress song-change deferred cover checks when wave-color sampling or queue submission fails synchronously.

**Architecture:** The existing scheduler returns whether it reused or accepted work. The media-session refresh reuses its existing deferred retry on false without introducing new scheduling state.

**Tech Stack:** Kotlin Android SystemUI, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-i97-wave-scheduling-outcome-design.md`

## Global Constraints

- No Gradle/JUnit/Python/lint/device/CI runs until single final A–K gate.
- No Apple mask/shader mutation and no remote Git operations.
- Preserve callback ownership, native color rollback and existing retry limits.

## Review Focus

1. Metadata/sampler failures report false without claiming a pending input.
2. Pending/desired/cache reuse reports true and does not start duplicate worker.
3. Worker queue rejection resets matching pending/input and reports false.
4. Successful worker acceptance reports true, without claiming its later result was delivered.
5. Song-change media refresh can defer again after false, preference-only refresh does not add unrequested retry.

---

### Task 1: Return scheduling acceptance to media session

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveScheduleOutcomeTest.kt`

**Interfaces:**
- Consumes: existing `scheduleOptimizedColors(bitmap, sharedPrefs)` callsites and `allowDeferredRetry` policy.
- Produces: `scheduleOptimizedColors(bitmap: Bitmap, sharedPrefs: SharedPreferences): Boolean`.

- [ ] Step 1: Add JUnit source/callsite contracts first for all five outcome classes.
- [ ] Step 2: RED `./gradlew :app:testDebugUnitTest --tests '*WaveScheduleOutcomeTest'` — **NOT EXECUTED** per user.
- [ ] Step 3: Implement Boolean success/failure returns and media refresh's existing defer branch.
- [ ] Step 4: GREEN/full suite — **NOT EXECUTED** per user; final A–K only.
- [ ] Step 5: inspect and `git diff --check`; local commit.

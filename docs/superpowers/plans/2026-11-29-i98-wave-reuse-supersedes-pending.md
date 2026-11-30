# I-98 Wave Reuse Supersedes Pending Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Runnable tests deferred by explicit user instruction.

**Goal:** Prevent late A palette computation from replacing already reselected B colors.

**Architecture:** One pure mismatch policy plus one main-owned retirement helper; call it only on desired-token and cache-hit reuse before applying colors.

**Tech Stack:** Kotlin Android SystemUI, AtomicInteger, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-i98-wave-reuse-supersedes-pending-design.md`

## Global Constraints

- No Gradle/JUnit/lint/Python/CI/device tests until final A–K; source-review only.
- Preserve original native mask and existing Bitmap sample ownership.
- No remote push/PR/merge; strict main-thread mutation of pending colors.

## Review Focus

1. Pending A, reused B: old request generation invalidated and pending cleared.
2. Pending B, reused B: no invalidation of matching in-flight result.
3. No pending, reused B: no unnecessary new generation.
4. Desired-token branch retires A before applying B.
5. Cache-hit branch retires A before applying B; ordinary new-work branch unchanged.

---

### Task 1: Retire only conflicting pending wave work before reuse

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WavePendingReusePolicy.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WavePendingReusePolicyTest.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`

**Interfaces:**
- Consumes: pending token, reused desired/cache token and `colorRequest` generation.
- Produces: `shouldRetirePendingWaveOnReuse(pendingToken: String?, reusedToken: String): Boolean` and a private main-owned state retire helper.

- [ ] Step 1: Write JUnit tests for policy and both actual shortcut callsites before code.
- [ ] Step 2: RED `./gradlew :app:testDebugUnitTest --tests '*WavePendingReusePolicyTest'` **NOT EXECUTED** until A–K.
- [ ] Step 3: Implement policy and retire on the two reuse shortcuts.
- [ ] Step 4: GREEN/full suite **NOT EXECUTED** until A–K.
- [ ] Step 5: `git diff --check`, inspect generation ownership and commit.

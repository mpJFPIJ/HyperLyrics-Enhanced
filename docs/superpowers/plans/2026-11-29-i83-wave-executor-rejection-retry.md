# I-83 Wave Executor Rejection Retry Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove the handled-input marker after the current wave sample's task cannot be queued.

**Architecture:** A pure predicate identifies a rejection that still owns the active request, pending token and input token. The existing rejection callback uses it to clear `inputToken`, while retaining original pending-request cleanup when its request/token still match.

**Tech Stack:** Kotlin, Java Executor, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i83-wave-executor-rejection-retry-design.md`

## Global Constraints

- No executable tests/Gradle/lint/build/device operation before the single A–K gate.
- Keep Android native mask/shader behavior untouched.

## Review Focus

- Current request/token/input rejected: retry marker cleared.
- Older request rejected: do not clear current input.
- Old pending token rejected: do not clear new input.
- New input already recorded: do not clear it.
- Existing pending-token cleanup remains independent of input-key mismatch.

---

### Task 1: Pure rejection-current predicate

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveRejectedInputPolicy.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveRejectedInputPolicyTest.kt`

**Interfaces:**
- Produce: `internal fun shouldRetryRejectedWaveInput(currentRequest: Int, rejectedRequest: Int, pendingToken: String?, rejectedToken: String, inputToken: String?, rejectedInputToken: String): Boolean`.

- [ ] Author matching and three stale-identity tests.
- [ ] RED run deferred to A–K.
- [ ] Implement exact equality checks.
- [ ] GREEN run deferred to A–K.

### Task 2: Undo input marker on rejected queue

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveRejectedInputPolicyTest.kt`

**Interfaces:**
- Consumes: predicate from Task 1.

- [ ] Author integration source test requiring reset within executor `onFailure` and preserving pending cleanup.
- [ ] RED run deferred to A–K.
- [ ] On current rejected request clear pending; clear input only when still matching submitted input.
- [ ] GREEN run deferred to A–K.
- [ ] Source review and commit.

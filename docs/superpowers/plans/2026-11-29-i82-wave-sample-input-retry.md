# I-82 Wave Sample Input Retry Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep transient cover-sampling failures retryable for unchanged wave-artwork inputs.

**Architecture:** A generic pure helper captures sample+fingerprint or safely discards a failed sample. The wave hook records an input token only after the helper returns a valid owned sample and fingerprint, then retains its existing request/cache flow.

**Tech Stack:** Kotlin, Android Bitmap, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i82-wave-sample-input-retry-design.md`

## Global Constraints

- Defer JUnit/Gradle/lint/build/device execution to the one final A–K gate per user.
- Do not touch native Apple Music mask/shader behavior.

## Review Focus

- Null sample: no fingerprint, no token commit.
- Throwing sampler: no token commit.
- Throwing fingerprint: owned sample discarded exactly once.
- Throwing recycler after fingerprint error: contained.
- Valid sample and fingerprint: exact `fingerprint:gradient` token and transferred ownership.

---

### Task 1: Pure sample+fingerprint transaction

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveSampleCapture.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveSampleCaptureTest.kt`

**Interfaces:**
- Produce: `internal fun <T : Any> captureWaveSampleToken(sample: () -> T?, fingerprint: (T) -> Long, gradient: Boolean, discard: (T) -> Unit): Pair<T, String>?`.

- [ ] Write null/throwing sample, successful sample, throwing fingerprint and recycler tests first.
- [ ] RED JUnit run deferred to A–K.
- [ ] Implement transactional helper, discarding owned value only on failed fingerprint.
- [ ] GREEN JUnit run deferred to A–K.

### Task 2: Commit wave input only after successful sample

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveSampleCaptureTest.kt`

**Interfaces:**
- Consumes: `captureWaveSampleToken` from Task 1.

- [ ] Write source-contract test asserting sample acquisition precedes `inputToken = nextInputToken`.
- [ ] RED JUnit run deferred to A–K.
- [ ] Move token commit after successful helper result; maintain existing request branch.
- [ ] GREEN JUnit run deferred to A–K.
- [ ] Source-review, update A–K runbook, commit.

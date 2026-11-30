# I-87 Wave Worker Fault Cleanup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent wave palette extractor, error logger or recycler exceptions from trapping the pending input after successful worker acceptance.

**Architecture:** A pure helper owns one sampled bitmap across extraction, error reporting and disposal. Its nullable result still goes to the existing main-thread delivery callback, which already handles null as retryable.

**Tech Stack:** Kotlin, Android Bitmap, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i87-wave-worker-fault-cleanup-design.md`

## Global Constraints

- No JUnit/Gradle/Python/lint/build/device execution before final A–K gate.
- No Apple native shader/mask changes.

## Review Focus

- Successful extraction: exact output retained, sample disposed once.
- Extraction error: reporter sees original throwable, sample disposed.
- Reporter error: sample still disposed.
- Disposer error: no exception escapes, nullable palette result unchanged.
- Stale request: sample disposed without result posting.

---

### Task 1: Pure wave sample processing policy

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveOwnedSampleProcessing.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveOwnedSampleProcessingTest.kt`

**Interfaces:**
- Produce: `internal fun <T : Any, R : Any> processOwnedWaveSample(sample: T, extract: (T) -> R?, discard: (T) -> Unit, reportFailure: (Throwable) -> Unit = {}): R?`.

- [ ] Write success, extract failure, reporter failure and disposal failure tests first.
- [ ] RED run deferred to A–K.
- [ ] Implement guarded extraction/report and final disposal.
- [ ] GREEN run deferred to A–K.

### Task 2: Use safe cleanup before result posting

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveOwnedSampleProcessingTest.kt`

**Interfaces:**
- Consumes: `processOwnedWaveSample` from Task 1, then I-86 post-failure helper.

- [ ] Add actual source integration test for worker disposal and result posting ordering.
- [ ] RED run deferred to A–K.
- [ ] Replace direct logger/recycle in worker with helper and guarded stale cleanup.
- [ ] GREEN run deferred to A–K.
- [ ] Source-review, update future gate notes and commit.

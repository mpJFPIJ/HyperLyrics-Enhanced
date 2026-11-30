# I-80 Ambient Palette Sample Transfer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent owned palette Bitmap leaks during pre-executor diagnostics and worker extraction failures.

**Architecture:** One pure helper transfers a sample only after the complete submission block succeeds. On failure it discards the sample, then reports best-effort. Once accepted, the worker owns its Bitmap and recycles inside a finally block.

**Tech Stack:** Kotlin, Android Bitmap, Executor, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i80-ambient-palette-sample-transfer-design.md`

## Global Constraints

- User explicitly forbids test/build/lint/device execution until the single final A–K gate.
- Preserve independent native album style work and palette callback ordering.

## Review Focus

- Successful submit preserves sample ownership for executor.
- DEBUG/setup failure before submit disposes sample once.
- Executor rejection disposes sample once.
- Disposal failure cannot hide original submit failure or abort native hook.
- Worker extraction/diagnostic faults release the sample in a `finally` block.

---

### Task 1: Safe owned-sample submission policy

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/OwnedMediaSampleSubmission.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/OwnedMediaSampleSubmissionTest.kt`

**Interfaces:**
- Produce: `internal fun <T : Any> submitOwnedMediaSample(sample: T, submit: (T) -> Unit, discard: (T) -> Unit, reportFailure: (Throwable) -> Unit = {}): Boolean`.

- [ ] Write success, setup/rejection failure, disposing error and warning error tests.
- [ ] RED execution deferred to A–K.
- [ ] Implement submit ownership boundary.
- [ ] GREEN execution deferred to A–K.
- [ ] Source-review and commit with Task 2.

### Task 2: Apply policy to icon palette fast path

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/island/IslandExpandedAmbientFlowTheme.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/OwnedMediaSampleSubmissionTest.kt`

**Interfaces:**
- Consumes: `submitOwnedMediaSample` from Task 1.

- [ ] Write callsite test requiring transfer wrapper around DEBUG log and `colorExecutor.execute`, plus worker-side `finally` recycler.
- [ ] RED execution deferred to A–K.
- [ ] Wrap sample setup+submit while keeping worker ownership release unconditional.
- [ ] GREEN execution deferred to A–K.
- [ ] Review and update A–K gate notes, commit.

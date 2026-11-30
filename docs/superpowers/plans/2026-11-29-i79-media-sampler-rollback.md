# I-79 Media Artwork Sampler Rollback Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the shared media Drawable sampler release temporary bitmaps when capture or source-bounds restoration fails.

**Architecture:** A small generic sample transaction owns allocation, draw, restore, and release. `MediaArtworkSampler.sample(drawable)` first reads an immutable source-bounds copy, then invokes that transaction; only successful capture plus restoration transfer ownership.

**Tech Stack:** Kotlin, Android Drawable/Bitmap, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i79-media-sampler-rollback-design.md`

## Global Constraints

- User postponed ALL executable tests/build/lint/device verification to the one final A–K gate.
- Preserve successful render dimensions and bitmap ownership of callers.

## Review Focus

- Allocation throws: no draw or restore or release attempted.
- Draw throws: restore attempted and sample discarded.
- Restore throws: sample discarded even after successful draw.
- Discard throws: failure contained.
- Successful draw/restore returns exact allocated sample without early disposal.

---

### Task 1: Add generic sampling transaction

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampleTransaction.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampleTransactionTest.kt`

**Interfaces:**
- Produce: `internal fun <T : Any> captureOwnedMediaSample(allocate: () -> T, draw: (T) -> Unit, restore: () -> Unit, discard: (T) -> Unit): T?`.

- [ ] Write behavior tests for all five Review Focus branches.
- [ ] RED JUnit execution deferred to A–K.
- [ ] Implement ordered allocate/draw/restore/discard policy.
- [ ] GREEN JUnit execution deferred to A–K.
- [ ] Source review and commit with Task 2.

### Task 2: Make drawable capture use transaction

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampler.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampleTransactionTest.kt`

**Interfaces:**
- Consumes: `captureOwnedMediaSample` from Task 1.

- [ ] Add source integration test that initial bounds are captured before Bitmap allocation and capture has all rollback callbacks.
- [ ] RED JUnit execution deferred to A–K.
- [ ] Replace current post-allocation Rect snapshot / catch / finally with preallocation snapshot and owned sample transaction.
- [ ] GREEN JUnit execution deferred to A–K.
- [ ] Update future gate notes, source-review, commit.

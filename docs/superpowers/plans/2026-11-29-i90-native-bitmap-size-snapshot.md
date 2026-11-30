# I-90 Native Bitmap Size Snapshot Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fail closed on abnormal Bitmap validity/dimension getters and use one consistent size snapshot for bounded media samples.

**Architecture:** A pure guarded helper returns a width/height Pair only when the original bitmap is live and both dimensions are positive. `MediaArtworkSampler.sample(bitmap)` uses those values without changing the native copy/scale APIs.

**Tech Stack:** Kotlin, Android Bitmap, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i90-native-bitmap-size-snapshot-design.md`

## Global Constraints

- No tests/build/lint/device work before final A–K.
- Preserve native Apple 6.5.3 mask/shader and input bitmap ownership.

## Review Focus

- Valid size remains unchanged.
- Recycled input returns null without dimension reads.
- Zero/negative size fails closed.
- Recycled getter throws: no crash or sample.
- Width/height getter throws: no crash or sample.

---

### Task 1: Pure validity and size snapshot

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaBitmapSourceSize.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaBitmapSourceSizeTest.kt`

**Interfaces:**
- Produce: `internal fun validMediaBitmapSize(isRecycled: () -> Boolean, width: () -> Int, height: () -> Int): Pair<Int, Int>?`.

- [ ] Author valid, recycled, invalid and throwing getter tests.
- [ ] RED execution deferred to A–K.
- [ ] Implement one guarded read snapshot.
- [ ] GREEN execution deferred to A–K.

### Task 2: Consume dimensions in original bitmap sampler

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampler.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaBitmapSourceSizeTest.kt`

**Interfaces:**
- Consumes: `validMediaBitmapSize` from Task 1.

- [ ] Write source contract for one snapshot and preserved bounded scaling.
- [ ] RED execution deferred to A–K.
- [ ] Replace repeated source width/height reads with snapshotted pair.
- [ ] GREEN execution deferred to A–K.
- [ ] Source review, update runbook and commit.

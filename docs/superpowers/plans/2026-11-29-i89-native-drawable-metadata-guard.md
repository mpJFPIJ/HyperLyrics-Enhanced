# I-89 Native Drawable Metadata Guard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep OEM drawable metadata getter faults from aborting shared palette sampling.

**Architecture:** Tiny pure guarded getter helpers return null on exceptions; the existing media sampler uses them only for bitmap and positive intrinsic size before ownership/allocation.

**Tech Stack:** Kotlin, Android Drawable/Bitmap, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i89-native-drawable-metadata-guard-design.md`

## Global Constraints

- No JUnit/Gradle/Python/lint/build/device tests until final A–K.
- Preserve native mask/shader and rendering dimensions.

## Review Focus

- Valid BitmapDrawable bitmap getter still uses existing fast path.
- Throwing Bitmap getter allows drawable fallback.
- Positive width/height are accepted without modification.
- Null/zero/negative sizes reject capture before allocation.
- Throwing intrinsic getters reject capture before allocation.

---

### Task 1: Pure guarded metadata reads

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaDrawableMetadataProbe.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaDrawableMetadataProbeTest.kt`

**Interfaces:**
- Produce: `internal fun <T> safeMediaDrawableRead(read: () -> T): T?` and `internal fun positiveMediaDrawableDimension(read: () -> Int): Int?`.

- [ ] Author getter success/throw and dimension valid/invalid/fault tests.
- [ ] RED execution deferred to A–K.
- [ ] Implement exception-contained probes.
- [ ] GREEN execution deferred to A–K.

### Task 2: Integrate original Bitmap and Drawable branches

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampler.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaDrawableMetadataProbeTest.kt`

**Interfaces:**
- Consumes: two helpers from Task 1.

- [ ] Author source guard verifying BitmapDrawable and both intrinsic reads use helpers.
- [ ] RED execution deferred to A–K.
- [ ] Keep bitmap fast path, fail-closed intrinsic dimension paths before allocation.
- [ ] GREEN execution deferred to A–K.
- [ ] Source-review, document future host checks, commit.

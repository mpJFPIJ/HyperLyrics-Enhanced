# I-88 Scaled Media Sample Normalization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Retain or dispose scaled media Bitmaps correctly when native config inspection or ARGB conversion fails.

**Architecture:** A pure generic conversion helper makes the temporary-scaled ownership transfer explicit. The bitmap sampler supplies a config checker, an ARGB copy callback and a recycler; direct usable samples are not recycled.

**Tech Stack:** Kotlin, Android Bitmap, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i88-scaled-media-sample-normalization-design.md`

## Global Constraints

- Do not run JUnit/Gradle/Python/lint/build/device operations until user-authorized final A–K.
- Preserve original artwork dimensions, native 6.5.3 shader/mask behavior and ownership of input Bitmap.

## Review Focus

- Already-accepted config returns same sample without disposal.
- Unsupported config returns a different copy after disposing original.
- Config-getter fault still attempts conversion.
- Conversion fault disposes original and returns null.
- Recycler fault cannot override a valid independent copied output.

---

### Task 1: Pure owned-scaled-sample conversion

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/OwnedScaledArtworkNormalization.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/OwnedScaledArtworkNormalizationTest.kt`

**Interfaces:**
- Produce: `internal fun <T : Any> normalizeOwnedScaledArtwork(sample: T, isAccepted: (T) -> Boolean, convert: (T) -> T?, discard: (T) -> Unit): T?`.

- [ ] Author five value-level tests from Review Focus.
- [ ] RED execution deferred to A–K.
- [ ] Implement safe decision/copy/discard without returning recycled original.
- [ ] GREEN execution deferred to A–K.

### Task 2: Integrate MediaArtworkSampler scaled branch

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/MediaArtworkSampler.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/OwnedScaledArtworkNormalizationTest.kt`

**Interfaces:**
- Consumes: helper from Task 1.

- [ ] Author source test checking exact ARGB_8888 checker/converter and scaled-only discard.
- [ ] RED execution deferred to A–K.
- [ ] Route only scaled temporary through helper; leave input Bitmap and drawable path unchanged.
- [ ] GREEN execution deferred to A–K.
- [ ] Review diff, update future runbook and commit.

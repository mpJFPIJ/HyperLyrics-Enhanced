# I-70 Artwork Validity Fallback Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans; no executable checks until final A–K.

**Goal:** A throwing native artwork visibility getter cannot skip cached-artwork recovery.

**Architecture:** Exception-to-false boundary around image Drawable retrieval and reusable Drawable usability probe.

**Tech Stack:** Kotlin, Android `ImageView`/`BitmapDrawable`, JUnit4 structural tests.

**Spec:** `docs/superpowers/specs/2026-11-29-island-artwork-validity-fallback-design.md`

## Global Constraints

- No Gradle/JUnit/Python, lint, APK/build, CI or Android gate until final A–K.
- Preserve cached-artwork identity, source fidelity, Apple native mask, no push/PR/merge.

## Review Focus

- A valid native image is never replaced by a cached fallback.
- A throwing View drawable getter reaches the existing cache lookup.
- A throwing Drawable intrinsic size getter yields no usable native pixels.
- A bad Bitmap pixel/sample getter yields no usable native pixels.
- The current song title/artist cache identity gate remains unchanged.

### Task 1 — Author source contracts

**File:** `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandArtworkValidityFallbackTest.kt`

- [x] Initial View drawable lookup has exception-to-false guard before cache lookup (authored, unexecuted).
- [x] Shared nullable Drawable usability check guards custom/BitmapDrawable branches (authored, unexecuted).

### Task 2 — Implement bounded preliminary probe

**File:** `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt`

- [x] Change only preliminary native validity reads; leave cache lookup/title policy untouched.

### Task 3 — Source review and local checkpoint

- [x] Document A–K getter failures and cache recovery.
- [x] `git diff --check` and commit only; no runtime verification.

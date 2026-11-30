# I-71 Cached Island Artwork Installation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans with the user's one-shot A–K execution deferment.

**Goal:** Failed native cache lookup, setter or diagnostic cannot interrupt the rest of an island bind or recycle cache-owned art.

**Architecture:** Pure generic best-effort lookup/bind/diagnostic helper applied only to `ensureArtworkContinuity`.

**Tech Stack:** Kotlin, Android `ImageView`, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-island-cached-artwork-install-design.md`

## Global Constraints

- No executable tests/Gradle/Python/lint/APK/CI/device until the agreed single final A–K gate.
- Preserve Apple Music 6.5.3 native mask/shader and cache Bitmap ownership; no push/PR/merge.

## Review Focus

- Null or throwing cache read must not call the native setter.
- Native setter failure before assignment is a false, not a thrown callback.
- Native setter failure after assigning borrowed Bitmap must not recycle that Bitmap.
- DEBUG diagnostic failure after successful binding cannot undo it.
- Current-song cache-token/title checks remain in the exact existing call.

### Task 1 — Author JUnit ownership and failure cases

**File:** `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandCachedArtworkInstallTest.kt`

- [x] Null/throwing lookup, before/after-assign setter fault, and diagnostic fault (authored, unexecuted).
- [x] Source assertion for actual cache-title lookup and ImageView setter integration (authored, unexecuted).

### Task 2 — Implement narrow recovery transaction

**Files:** new `IslandCachedArtworkInstall.kt`, existing `IslandAlbumCoverArtwork.kt`.

- [x] Keep cache Bitmap borrowed and never dispose it on setter error.
- [x] Guard only recovery work, not unrelated island host handling.

### Task 3 — Document and commit source-only

- [x] Add unexecuted test and final device-gate notes.
- [x] Static diff check and local commit, no runtime verification.

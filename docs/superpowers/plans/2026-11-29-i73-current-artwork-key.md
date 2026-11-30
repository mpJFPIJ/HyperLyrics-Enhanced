# I-73 Current Artwork Key Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent a reused island view with a stale same-title identity from borrowing another track's cached artwork.

**Architecture:** Keep the view's MediaSession `cacheKey` with the existing title and package. Check both fields against a freshly resolved active token at the cache lookup boundary.

**Tech Stack:** Kotlin, Android MediaSession, existing local JUnit tests (authored only).

**Spec:** `docs/superpowers/specs/2026-11-29-i73-current-artwork-key-design.md`

## Global Constraints

- Author tests before production changes. Do not execute JUnit/Gradle/lint/build/device tests until the user's final consolidated A–K gate.
- Never recycle cached artwork borrowed from `MediaMetadataHelper`.
- Do not alter native Apple Music mask/shader hooks.

## Review Focus

- Same normalized title but changed media ID: reject.
- Equal key but changed title: reject.
- Equal title/key with harmless title whitespace/case: accept.
- Blank expected title or key: reject.
- Same title and different artist/album: reject when their media cache keys differ.

---

### Task 1: Full token-identity matching in cache lookup

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/common/media/MediaMetadataHelper.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/common/media/MediaArtworkIdentityTest.kt`

**Interfaces:**
- Produce: `internal fun artworkIdentityMatches(actualTitle: String, actualCacheKey: String, expectedTitle: String?, expectedCacheKey: String?): Boolean`.
- Modify: `currentCachedArtwork(context: Context, packageName: String, expectedTitle: String?, expectedCacheKey: String?): Bitmap?`.

- [ ] Write same-title/different-key, mismatched-title, normalized match and empty-identity tests.
- [ ] RED execution **deferred by user** to final A–K gate; mark unexecuted.
- [ ] Implement an exact nonblank key comparison and existing title-normalization check before cache read.
- [ ] GREEN/JVM suite execution **deferred by user** to final A–K gate.
- [ ] Source-review and commit.

### Task 2: Capture full identity at view binding

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverArtwork.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandCachedArtworkInstallTest.kt`

**Interfaces:**
- Consumes: `currentCachedArtwork(..., expectedCacheKey)` from Task 1.
- Modify: `ArtworkIdentity(packageName: String, title: String, cacheKey: String)`.

- [ ] Write source-contract regression verifying key travels from token to identity to cached lookup.
- [ ] RED execution **deferred by user** to final A–K gate.
- [ ] Pass the complete key on every artwork rebind; do not modify fallback setter/borrowed ownership.
- [ ] GREEN/JVM suite execution **deferred by user** to final A–K gate.
- [ ] Review source diff and commit.

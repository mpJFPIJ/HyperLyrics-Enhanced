# Metadata Artwork Retry Identity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Accept delayed album art only when it belongs to the still-tracked canonical song identity.

**Architecture:** Centralize the pre-existing title normalization in `MediaSongIdentity`, and use its full composite key for polling, synchronization and artwork retry. Pass an immutable expected key to the retry coroutine instead of retaining the most recent title.

**Tech Stack:** Android Kotlin, JUnit 4, Python unittest offline guardrails.

**Spec:** `docs/superpowers/specs/2026-11-30-metadata-artwork-retry-identity-design.md`

## Global Constraints

- Preserve `MediaSongIdentity.build`'s trim + U+001F composite key semantics.
- Preserve 5 retries spaced by 500 ms, artwork transformations, and song-refresh policy.
- Do not claim Android build or real-device verification without running it.

## Review Focus

- Titles with multiple lines: retry must accept the same canonical first nonblank line.
- Titles with blank first line: select first nonblank line.
- Different artists/albums/durations for the same title: retry must reject.
- Missing title: fallback to `Playing~` in sync and retry.
- Stale retries after new track: old expected identity must not match the new metadata.

---

### Task 1: Canonical artwork retry identity

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MetadataSource.kt`
- Modify: `app/src/test/java/com/juren233/hyperlyricsenhanced/service/source/MediaSongIdentityTest.kt`
- Create: `scripts/tests/test_metadata_album_retry_identity_contract.py`
- Create: `docs/diagnostics/2026-11-30-metadata-artwork-retry-identity.md`

**Interfaces:**
- Consumes: existing `MediaSongIdentity.build(packageName,title,artist,album,duration)`.
- Produces: `MediaSongIdentity.canonicalTitle(rawTitle: String?): String`,
  `MediaSongIdentity.buildFromRawMetadata(packageName: String, rawTitle: String?, artist: String?, album: String?, duration: Long): String`;
  `scheduleBitmapRetry(controller: MediaController, expectedIdentifier: String)`.

- [ ] **Step 1: Write failing tests.** Kotlin JUnit checks `canonicalTitle` null, blank-line and multiline behavior, and `buildFromRawMetadata` same-identity and changed-artist/album/duration/package cases with literal expectations. Python structural guard checks retry compares `buildFromRawMetadata(...)` against captured expected identity and not a mutable title.
- [ ] **Step 2: Verify RED.** `python3 -m unittest discover -s scripts/tests -p 'test_metadata_album_retry_identity_contract.py' -v` must fail on the current raw-title retry branch. JVM tests will be run when Gradle is available; if unavailable record that limitation.
- [ ] **Step 3: Implement minimal change.** Reuse `canonicalTitle` in both metadata paths, build retry identifier using all five raw metadata fields, compare against `expectedIdentifier`, remove redundant mutable title, and pass `newIdentifier` when scheduling.
- [ ] **Step 4: Verify GREEN.** Run focused Python guard, complete offline suite, compile Python scripts, `git diff --check`, and attempt the offline Kotlin test task.
- [ ] **Step 5: Document observed results.** Record source-level bug, corrected behavior, tests and device gate caveats in diagnostic report; commit only task files.

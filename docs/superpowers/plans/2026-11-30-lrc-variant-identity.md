# LRC Variant Identity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent identical-title/artist recordings from sharing cached LRC lyrics when album or duration disambiguation is available.

**Architecture:** Extend the pure `LrcCacheFilePolicy` with a scoped identity file key and candidate lookup, leaving the old functions as compatible legacy entrypoints. Pass album/duration from the provider into both cache operations; on a scoped miss, fetch actual lyrics before reusing only legacy annotations with an exact original text/time match. Key hashing preserves UTF-16 code units.

**Tech Stack:** Kotlin, JUnit 4, SHA-256, Android AtomicFile/coroutines, Python offline contracts.

**Spec:** `docs/superpowers/specs/2026-11-30-lrc-variant-identity-design.md`

## Global Constraints

- Preserve old files and exact legacy lookups for blank album and duration <= 0.
- Full known-variant lookups never trust ambiguous old cache entries.
- Keep 4 MiB bounded read/writes and backup recovery.
- No Android toolchain, SDK, ADB or signing identity locally; do not claim Android runtime validation.

## Review Focus

- Same title/artist, two albums: distinct, isolated files.
- Same title/artist, two durations: distinct, isolated files.
- No album and nonpositive duration: legacy file remains usable.
- Backup-only legacy vs scoped: never leak the legacy backup to a known variant.
- Unicode/path-separator titles and artists: scoped filenames stay safe, bounded, deterministic.
- Unpaired surrogate album/title versus literal `?`: scoped file keys remain distinct.
- Legacy translations and fresh original-only lyrics: exact match reuses missing annotations, mismatch/offline miss cannot invent a match.

---

### Task 1: Separate known-variant cache identities

**Files:** Modify `app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicy.kt`; add behavior tests in `app/src/test/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicyTest.kt`; create `scripts/tests/test_lrc_variant_identity_contract.py` for immediate source guard.

**Interfaces:** `fileName(title: String, artist: String, album: String, durationMs: Long): String`, `findExistingFile(dir: File, title: String, artist: String, album: String, durationMs: Long): File?`; both delegate to existing legacy paths only when album and duration are absent.

- [x] Write same-title/different-album, different-duration, blank metadata, Unicode, and no-legacy-fallback tests first.
- [x] Observe the offline source guard RED (Kotlin JUnit runner blocked).
- [x] Implement a versioned SHA-256 scoped key from length-prefixed identity fields.
- [x] Run focused guard and full offline suite GREEN; commit.

### Task 2: Carry provider identity end-to-end

**Files:** Modify `app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheManager.kt` and `app/src/main/java/com/juren233/hyperlyricsenhanced/lyric/LyricProviderImpl.kt`; update `scripts/tests/test_lrc_variant_identity_contract.py`; create `docs/diagnostics/2026-11-30-lrc-variant-cache-identity.md`.

**Interfaces:** `getLyricFromCache(context, title, artist, album, durationMs)` and `saveLyricToCache(context, title, artist, album, durationMs, lines)`. Only existing `LyricProviderImpl.fetchLyrics` invokes them, and must pass `params.album` / `params.duration` consistently.

- [x] Write structural wiring guards first, observe RED.
- [x] Update cache lookup and persistence signatures and both caller invocations.
- [x] Verify the whole offline suite, docs and diff; note unexecuted JVM gates and commit.

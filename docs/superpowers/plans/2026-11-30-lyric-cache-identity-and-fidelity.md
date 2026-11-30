# Lyric Cache Identity and Fidelity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans or superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent sanitized-name cache collisions and preserve online lyric translations, romanizations and exact timestamps across disk saves.

**Architecture:** Keep the present app-specific cache and `AtomicFile` path. Add an identity-safe filename policy and a versioned JSON codec, with a legacy LRC decoder, then connect the existing provider to the codec.

**Tech Stack:** Kotlin/JVM, Android `AtomicFile`, kotlinx.serialization, Python unittest for offline source contracts.

**Spec:** `docs/superpowers/specs/2026-11-30-lyric-cache-identity-and-fidelity-design.md`

## Global Constraints

- Preserve the Android 33+ app, JDK21/AGP9.2.1/Kotlin2.3.21 constraints.
- Keep 4-MiB streaming cache read/write caps, IO dispatcher, `AtomicFile` rollback.
- No DB migration, native Apple UI/NPatch changes, unsafe legacy alias lookup or remote mutation.
- Kotlin JUnit and Android gates are not executable without the SDK/Gradle here; mark them BLOCKED even when source contracts pass.

## Review Focus

- Cached original/meaning/romanization with newlines returns identical ordered lines: Task 2 test.
- Truncated/invalid versioned JSON triggers a refetch, not a fake cache hit: Task 2 test.
- Unicode filename boundaries do not split UTF-8 codepoints or overflow 255 bytes: Task 1 test.
- `A/B` and `A_B` cannot alias the same cache file: Task 1 test.
- Legacy unambiguous safe cache stays readable while underscore/delimiter
  and numbered historical aliases are rejected: Task 1/2 tests.

---

### Task 1: Collision-safe cache filenames

**Files:** Modify `app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicy.kt`; test `app/src/test/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicyTest.kt`; offline wiring `scripts/tests/test_lrc_cache_identity_contract.py`.

**Interfaces:** Consumes `title: String, artist: String`; produces `fileName(title, artist): String` and `findExistingFile(dir: File, title, artist): File?` for the cache manager.

- [ ] Write Kotlin RED cases: safe `Singer - Example.lrc` remains, `A/B` vs `A_B` differ, delimiter-component pairs differ, long Unicode name is at most 240 UTF-8 bytes with `.lrc`, and no traversal; real directory fixtures reject numbered/underscored aliases.
- [ ] Add and run offline RED source wiring test requiring digest-based fallback and canonical-only regular-file lookup. Confirm expected RED.
- [ ] Implement bounded hashed fallback and exact-file policy; never scan numbered legacy aliases.
- [ ] Run offline RED test and full Python discovery; mark Kotlin JUnit execution blocked, not passed.
- [ ] Commit the scoped change and its tests.

### Task 2: Lossless versioned lyric cache payload

**Files:** Create `app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheCodec.kt`; modify `LrcCacheManager.kt`, `app/src/main/java/com/juren233/hyperlyricsenhanced/lyric/LyricProviderImpl.kt`; add `app/src/test/java/com/juren233/hyperlyricsenhanced/online/LrcCacheCodecTest.kt`; offline contract `scripts/tests/test_lrc_cache_payload_contract.py`.

**Interfaces:** Produces `encode(List<LrcLine>): String` and `decode(String): List<LrcLine>?`; consumes Task 1's name/legacy policy. App provider retains `suspend fun fetchLyrics(params: LyricSearchParams): List<LrcLine>?`.

- [ ] Write Kotlin RED behavior cases: exact v2 round trip of text, translations, romanization, original order and milliseconds; legacy LRC round trip; invalid/truncated v2 returns null.
- [ ] Add offline RED wiring contract showing raw `buildLrcString()` still discards fields. Confirm expected RED.
- [ ] Implement v2 codec and wire cache read/write and provider to pass line objects, with old plain LRC decode and active byte caps unchanged.
- [ ] Run offline RED test and full Python discovery; `git diff --check`; mark Kotlin/Android gates blocked explicitly.
- [ ] Commit the scoped change and its tests. Record a separate same-revision Android/device verification gate for later.

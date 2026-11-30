# Bounded Pronunciation Language History Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stop indefinite retention of per-song pronunciation language metadata in the Apple Music process.

**Architecture:** Keep `ConcurrentHashMap` for lock-free reads. Under one writer monitor, maintain insertion recency and remove the oldest ID from map and ordering when more than 256 distinct songs are remembered.

**Tech Stack:** Kotlin/JVM, Android Xposed hooks, JUnit 4, Python `unittest`.

**Spec:** `docs/superpowers/specs/2026-11-30-bounded-pronunciation-language-history-design.md`

## Global Constraints

- Preserve the public-internal `rememberLanguages(String, List<String>)` and `languages(String): List<String>?` interfaces.
- Never invoke Apple callbacks while holding the writer monitor.
- Do not change A–K highlight, masking, timing, row binding or translation logic.
- Android Gradle/JVM verification must be done on a capable runner; offline source guards do not substitute for JVM tests.

## Review Focus

1. A 257th distinct song evicts only the oldest language record.
2. Repeated registration of one ID does not inflate the history or evict unrelated songs.
3. Re-registering the oldest song refreshes its recency and changes its languages.
4. A known current song is still readable after many unrelated song updates within the cap.
5. Concurrent writes cannot create duplicate order entries or exceed the map cap.

---

### Task 1: Bound the language history

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsSupplementStateOwners.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleLyricsSupplementStateOwnersTest.kt`
- Test: `scripts/tests/test_apple_pronunciation_language_cache_bounded.py`

**Interfaces:**
- Consumes: `rememberLanguages(songId: String, languages: List<String>)`.
- Produces: unchanged `languages(songId: String): List<String>?`, plus internal constant `MAX_LANGUAGE_SONGS = 256`.

- [x] **Step 1:** Add Kotlin tests for 257-song eviction, update recency, repeated same-ID writes and concurrent writer safety. Add a Python source guard for bounded eviction.
- [x] **Step 2:** Run the Python source guard and observe failure on the original unbounded cache. JVM tests stay pending until CI.
- [x] **Step 3:** Under one writer lock, update a 256-entry insertion-recency queue and the concurrent map atomically. Preserve lock-free reads and modify the owning state comment.
- [x] **Step 4:** Rerun the source guard, all Python tests and patch validation. Kotlin/JVM and full Android CI remain pending on an Android-capable runner.
- [x] **Step 5:** Commit the fix with the local-only verification status recorded. No diagnostic-signed APK was distributed as a personal-signing update.

**Verification boundary:** Python source/contract tests passed (306/306) and `git diff --check` passed locally. The additional Kotlin/JVM regression tests, Android lint/build, original-host binary profile and real-device A–K gates were **not** executed for these commits.

### Task 2: Repair Android 17 CI SDK package identity

**Files:**
- Modify: `.github/workflows/android-release.yml` (diagnostic and release jobs)
- Modify: `app/build.gradle.kts` (compile SDK minor version)
- Test: `scripts/tests/test_ci_android_gate_contract.py`
- Document: `docs/diagnostics/2026-11-30-api37-minor-ci-recovery.md`

**Interfaces:**
- Consumes: hosted `sdkmanager` catalog's `platforms;android-37.0` package.
- Produces: `compileSdk { version = release(37) { minorApiLevel = 0 } }` and matching SDK setup in both jobs.

- [x] **Step 1:** Tighten the Python SDK identity contract; observe both checks fail on `android-37`/`compileSdk = 37`.
- [x] **Step 2:** Declare API 37.0 explicitly in Gradle and both GitHub Actions jobs; do not lower the SDK or change `targetSdk`.
- [x] **Step 3:** Rerun the nine focused contracts, entire 306-test Python suite, and diff whitespace validation; all passed locally.
- [ ] **Step 4:** Dispatch the new remote commit's manual diagnostic job and verify Kotlin/JVM, lint, APKs, ABI, and download integrity. Only this step can clear the Android CI block.

# Legacy LRC Malformed UTF-16 Identity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent different malformed UTF-16 title/artist metadata from choosing the same title-only LRC cache file.

**Architecture:** Keep filenames of all valid Unicode inputs unchanged. Detect only unpaired surrogate code units and route them to a UTF-16 code-unit SHA-256 cache key with a distinct prefix; never read the collision-prone legacy path for such an identity.

**Tech Stack:** Kotlin/JUnit 4, Java `File`, Python unittest offline source guards.

**Spec:** `docs/superpowers/specs/2026-11-30-legacy-lrc-malformed-utf16-identity-design.md`

## Global Constraints

- Preserve existing filenames for valid Unicode inputs (including emoji and legacy `hle_` escaped titles).
- Do not change album/duration-scoped `hle_v3_` behavior.
- No migration from unsafe legacy malformed file path; avoid false cache attribution.
- No APK/device pass claims without toolchain and hardware.

## Review Focus

- Lone high surrogate in title: distinct from lone low surrogate in filesystem filename.
- Lone surrogate in artist: distinct from `?` and other malformed halves.
- Valid surrogate pair: remains historical human-readable file.
- Unsafe title with valid Unicode: retains exact historical `hle_` filename.
- Unpaired surrogate beside a valid pair: still receives a new safe filename.

---

### Task 1: Legacy malformed string cache key

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicy.kt`
- Modify: `app/src/test/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicyTest.kt`
- Create: `scripts/tests/test_lrc_legacy_utf16_guard.py`
- Create: `docs/diagnostics/2026-11-30-lrc-legacy-malformed-unicode.md`

**Interfaces:**
- Produces: `hasUnpairedSurrogate(value: String): Boolean` (private) and
  `sha256Utf16(identity: String): String` (private); public fileName signatures unchanged.

- [ ] **Step 1: Write failing Kotlin JUnit cases** for lone high/low title, lone high/low artist and literal `?`, valid supplementary emoji, unsafe valid Unicode, and unpaired following a valid pair. Write an offline Python source-contract regression guard for the new branch and safe code-unit hashing.
- [ ] **Step 2: Verify RED** via `python3 -m unittest discover -s scripts/tests -p 'test_lrc_legacy_utf16_guard.py' -v`; JVM tests are authored but unavailable if Gradle distribution remains absent.
- [ ] **Step 3: Implement** minimal malformed detector, route only its inputs to new `hle_u16_` UTF-16 hash, reuse same digest helper for v3 without changing output.
- [ ] **Step 4: Verify GREEN** focused Python, full `test_*.py` suite, Python compileall, git diff --check; attempt offline Gradle task and record any environment blocker.
- [ ] **Step 5: Document and commit** no new APK, legacy migration trade-off, and exact evidence.

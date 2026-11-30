# Strict Online Near-Miss Projection Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent provisional low-confidence online lyrics from being treated as verified lyrics by generic consumers and cached under another recording.

**Architecture:** Add a pure projection to `FetchOutcome` and call it from only `fetchBestLyric`. Preserve `fetchBestLyricWithNearMiss` and its explicit `nearMiss` payload.

**Tech Stack:** Kotlin/JUnit, Python unittest offline guard.

**Spec:** `docs/superpowers/specs/2026-11-30-online-near-miss-strict-projection-design.md`

## Global Constraints

- Do not perform a Gradle/APK build; no device claims.
- Do not change scoring, network providers or near-miss verification call sites.
- A verified hit retains its lines; a marked provisional candidate returns null via generic helper.

## Review Focus

- Provisional candidate has nonempty lines and nearMiss marker: strict projection drops lines.
- Regular result has nonempty lines and no marker: preserve lines.
- Null lines stays null regardless of marker.
- `fetchBestLyricWithNearMiss` still exposes candidate and metadata for verified use.
- Generic `LyricProviderImpl` and Salt fallback remain on strict projection path.

---

### Task 1: Strict projection

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/online/OnlineLyricTargeter.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/online/StrictOnlineLyricProjectionTest.kt`
- Create: `scripts/tests/test_online_near_miss_strict_projection.py`
- Create: `docs/diagnostics/2026-11-30-online-near-miss-strict-projection.md`

**Interfaces:** `OnlineLyricTargeter.FetchOutcome.verifiedLinesOrNull(): List<LrcLine>?` used by the unchanged `fetchBestLyric(...)` signature.

- [ ] **Step 1 RED:** Add Kotlin JUnit literal cases for verified/provisional/empty outcomes. Add offline source guard requiring generic projection.
- [ ] **Step 2 verify RED:** Run focused Python guard and observe old `.lines` direct projection fail.
- [ ] **Step 3 implement:** Add pure method to FetchOutcome and use from generic helper.
- [ ] **Step 4 verify GREEN:** Focused Python, full Python suite, compileall, diff check. Never build APK or Gradle.
- [ ] **Step 5:** Diagnostic note, commit scoped changes.

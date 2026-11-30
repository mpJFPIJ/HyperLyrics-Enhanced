# Isolated Native Inner-Wrap Rows Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this one-task plan under TDD.

**Goal:** Place complete verified Hangul immediately below each peer-free measured Japanese Flex source row even when a nonterminal source TextView internally wraps.

**Architecture:** Keep `AppleInterleavedReadingPolicy.plan()`'s actual measured Flex row layout and validated source↔reading mapping. Replace the terminal-only internal-wrap gate with a peer-aware gate applying to all internally wrapped source cells; don't split native TextView.Layout lines or change outer binder/overlay.

**Tech Stack:** Android Kotlin, JUnit, Python offline source-path guard.

**Spec:** `docs/superpowers/specs/2026-11-29-isolated-native-inner-wrap-rows-design.md`

## Global Constraints

- Apple Music 6.5.3 + NPatch; preserve original Japanese renderer and user seek interaction.
- No guessed phonetic splits/timestamps or artificial source words.
- Local `fix/e7-mask-cache-20261129` branch only; no push/merge.
- Kotlin and device checks require a working Gradle/Android environment; source-only tests are not release proof.

## Review Focus

- Early internally wrapped source child on its own native Flex row: one complete reading inserted after that cell.
- Two internally wrapped source children on different peer-free rows: both receive atomic readings.
- Internally wrapped source child with a same-row peer: reject row projection.
- Earlier wrapped source child with a trailing non-source native peer:
  reject the row projection even if the final source cell is unwrapped.
- Punctuation-only wrapped native cell: reject row projection.
- Sole spoken wrapped row with a Kana long-mark/silent row: reject even
  though the silent row contains a source letter offset.
- Internal `Layout` lines within one cell: no fabricated sub-line insertion or karaoke clocks.

---

### Task 1: Replace terminal-only gate with peer-aware wrapped-cell gate

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleInterleavedReadingPolicy.kt` (`plan`)
- Modify: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleInterleavedReadingPolicyTest.kt`
- Create: `scripts/tests/test_apple_isolated_wrapped_cell_contract.py`
- Create: `docs/diagnostics/2026-11-29-high2-isolated-inner-wrap-continuation.md`

**Interfaces:** Existing `AppleInterleavedReadingPolicy.plan(sourceText,pronunciation,cells,spans): List<AppleInterleavedReadingRow>?` unchanged.

- [x] **RED:** Update the early-isolated wrapped native-cell Kotlin regressions to demand atomic per-Flex-row readings; add two isolated wraps and keep the peer/punctuation negatives. Add focused offline source guard and run it to observe the old terminal-only gate fail.
- [x] **GREEN:** For each wrapped cell, require positive source content and a measured Flex-row ownership count of one. Keep existing source/reading proof and all other rejection gates.
- [x] **Verify:** Run focused/full Python regressions, `git diff --check`, and attempt Kotlin test runner; record Gradle distribution errors precisely.
- [x] **Document and commit:** Clearly state atomic source-cell improvement vs. still missing per-internal-Layout-line 1:1, and no Android/device approval.

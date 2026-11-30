# Peer-Shared Inner-Wrap Atomic Rows Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep verified Hangul under each whole measured Japanese Flex row even when one source child internally wraps and shares the row with another Japanese source cell.

**Architecture:** Preserve the existing `AppleInterleavedReadingPolicy.plan()` exact phonetic/row pipeline and `AppleLineWidePronunciationRow.bind()` full-width ReadingView insertion. Remove only the early rejection of a wrapped cell's same-Flex-row *source* peers; all returned reading boundaries remain after each entire Flex row. Never split or reposition a native TextView's internal `Layout` lines.

**Tech Stack:** Kotlin/Android, JUnit 4, Python unittest (offline source guard).

**Spec:** `docs/superpowers/specs/2026-11-29-peer-shared-inner-wrap-atomic-rows-design.md`

## Global Constraints

- Host Apple Music 6.5.3, Galaxy Buddy3 Android 16, rootless NPatch.
- Original Japanese renderer, word opacity, native clocks, and seek targets untouched.
- Source↔reading mapping exact and complete; never guess Hangul or timestamps.
- No inside-TextView line overlay or host line-spacing mutation this task.
- No APK/device verification claim while Gradle 9.5.0 distribution remains unavailable.
- Local `fix/e7-mask-cache-20261129` branch, no push or merge.

## Review Focus

- Wrapped source cell and peer in a terminal measured Flex row: one atomic Hangul reading after the last peer; previous measured row reading remains separate.
- Wrapped source cell and peer in an earlier measured Flex row: reading inserted after the peer, before the next source row.
- Two different Flex rows with wrapped source peers: every verified full row retains its own reading.
- Trailing non-source native child overlapping the *tallest source peer* on a wrapped cell's Flex row: binder must reject; touching the row bottom is allowed.
- Silent long-mark, standalone voicing-mark and mixed mark-only wrapped source peers, unverified mixed Kanji/cross-row Kana: no fabricated independent Hangul.

---

### Task 1: Whole-row projection for peer-shared internal wraps

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleInterleavedReadingPolicy.kt`
- Modify: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleInterleavedReadingPolicyTest.kt`
- Create: `scripts/tests/test_apple_peer_shared_inner_wrap_contract.py`
- Create: `docs/diagnostics/2026-11-29-high2-peer-shared-inner-wrap-continuation.md`

**Interfaces:** Existing `AppleInterleavedReadingPolicy.plan(sourceText: String, pronunciation: String, cells: List<AppleVisualSourceCell>, spans: List<ApplePronunciationSourceToken>): List<AppleInterleavedReadingRow>?` unchanged; existing `AppleLineWidePronunciationRowPolicy.wrappedSourceCellsHaveNoFollowingNativePeers` unchanged.

- [x] **RED:** Kotlin regressions require complete atomic row texts and `insertAfterSourceCell` for early, terminal and repeated peer-shared wrapped rows; preserve null for unsound phonetic/geometry conditions. Focused Python guard must fail on the old source-peer-only rejection.
- [x] **GREEN:** Retain wrapped-cell real-content guard, audible-row check, and all exact phonetic projection; allow a wrapped child with a same-Flex-row source peer to be one atomic row, inserted only after the last child of that row.
- [x] **REVIEW FIXES:** Block a silent wrapped source cell from borrowing an audible peer's pronunciation and compare trailing native peers with each wrapped Flex row's maximum source bottom (not only the wrapped word bottom).
- [x] **VERIFY:** Focused/full offline Python suite, `git diff --check`, Gradle JUnit attempt, independent code review. Record precisely what is unrun.
- [x] **DOC/COMMIT:** State clearly how this reduces pooling while per-internal-Layout-line 1:1 and device/render timing remain unsolved. Commit locally, no push/merge.

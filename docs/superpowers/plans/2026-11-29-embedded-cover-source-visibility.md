# I-54 Embedded Cover Source Visibility Reconciliation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A native source View abandoned by same-host small/big cover reuse does not stay incorrectly hidden; still-owned sources remain hidden.

**Architecture:** Post-apply weak visibility ledger snapshot, per-source existing ownership predicate, isolated native visibility attempts and retry-preserving records.

**Tech Stack:** Kotlin, Android `ImageView`, JUnit4 source/failure tests.

**Spec:** `docs/superpowers/specs/2026-11-29-embedded-cover-source-visibility-design.md`

## Constraints

- No executable tests/build/lint/Python/CI/APK/device until A–K final gate.
- Source review, static diff inspection and commit only; no push/PR/merge.

### Task 1: Write contracts

**Files:**
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedCoverSourceVisibilityTest.kt`

- [x] Model retained old-source visibility and continued reconciliation after a failing native setter.
- [x] Source-contract the post-apply sweep, owner guard and no eager ledger removal.

### Task 2: Reconcile after successful apply

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`

- [x] Reconcile former source Views only if no cover still owns them.
- [x] Preserve a failed restoration record and attempt later sources even if one native visibility setter throws.
- [x] Source review, `git diff --check`, document deferred gate, commit.

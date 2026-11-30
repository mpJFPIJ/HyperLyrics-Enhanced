# I-51 Island Invalidation Batch Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** All known island cover and progress glow Views receive refresh attempts even if one OEM `invalidate()` throws or reenters its owner registry.

**Architecture:** Short-lived owner snapshots, per-View `RuntimeResourceCleanup`, guarded warning logging only for playback callbacks and aggregate error propagation for hot-reload progress glow retirement.

**Tech Stack:** Kotlin, Android SystemUI, JUnit4 source contracts.

**Spec:** `docs/superpowers/specs/2026-11-29-island-invalidation-batch-design.md`

## Constraints

- No test/build/lint/CI/Python/APK/device executions until consolidated final A–K gate.
- No publication, push, PR, merge or native Apple Music shader changes.

### Task 1: Author source and failure-injection cases

**Files:**
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandViewInvalidationIsolationTest.kt`

- [x] Write a per-View failure continuation contract with `RuntimeResourceCleanup`.
- [x] Guard source structure: both owner snapshots precede callbacks, with no native invalidate under weak-registry locks; glow release reports aggregate failure.
- [ ] Defer executable testing to final gate.

### Task 2: Fix callback and terminal invalidation

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandProgressGlowHooker.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`

- [x] Capture short-lived cover snapshots and attempt every small/big invalidate with guarded error reporting.
- [x] Attempt every progress glow invalidate after clearing the cache and report aggregate errors.
- [x] Source review, `git diff --check`, document gate limitations, commit.

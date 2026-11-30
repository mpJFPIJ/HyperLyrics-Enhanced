# I-56 Island Wave Trigger/Watchdog Ownership Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent duplicate/ghost island-wave song listeners and recoverable watchdog posts getting stuck in a scheduled-but-not-queued state.

**Architecture:** Single listener ownership lock and one watchdog post reservation helper with rejection rollback; no timing-policy changes.

**Tech Stack:** Kotlin, Android Handler, `CopyOnWriteArrayList` bridge listener, JUnit4 source tests.

**Spec:** `docs/superpowers/specs/2026-11-29-island-wave-trigger-watchdog-design.md`

## Constraints

- Tests/build/lint/CI/Python/APK/device work remains deferred to the final A–K gate.
- Do not alter native Apple shader, mask or color sampling and playback smoothing.
- Source review plus `git diff --check`, commit only; no push/PR/merge.

### Task 1: Source-failure contracts

**Files:**
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandWaveTriggerWatchdogTest.kt`

- [x] Pure fault-injection for rejected/throwing watchdog posts and listener add failure.
- [x] Source-contract lock ownership, post rejection reset, logger containment and 1-second cadence.

### Task 2: Guard real registrations/posts

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`

- [x] Guard listener add/remove under the same lock with correct success-only flags.
- [x] Reserve/reset the watchdog scheduled flag consistently on rejected and throwing posts.
- [x] Source review, check diff, commit; retain device gate limitations.

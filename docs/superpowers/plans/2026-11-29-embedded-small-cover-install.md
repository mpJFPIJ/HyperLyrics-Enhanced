# I-53 Embedded Small Cover Install Ownership Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** No small-island child can become attached through a throwing native `addView()` without leaving a cleanup owner; reentrant detach cannot recycle an in-flight child.

**Architecture:** Register weak `SmallState` first, track installation and retirement handshake under `smallStates` monitor, run native attach outside the monitor, and check live owner before artwork transfer.

**Tech Stack:** Kotlin, `FrameLayout` / `View`, existing JUnit4 sources.

**Spec:** `docs/superpowers/specs/2026-11-29-embedded-small-cover-install-design.md`

## Constraints

- Author source/pure failure tests first, no execution until single A–K final gate.
- Never recycle bitmap after adopting it into a still-live cover; no Apple native mask/shader changes.
- Source review, `git diff --check`, commit only; no push/PR/merge.

### Task 1: Failure and source contracts

**Files:**
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedSmallCoverInstallOwnershipTest.kt`

- [x] Capture owner-before-attach and attach/retire lock handoff contracts.
- [x] Simulate attach-then-throw preserving a retry owner and incoming artwork disposal.

### Task 2: Implement owner reservation

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`

- [x] Reserve state before native View insertion and release monitor before native addView.
- [x] Guard against reentrant retirement, changed parent and stale reuse.
- [x] Request independent source review, inspect diff/whitespace only, document A–K gate.
- [x] Commit source-reviewed I-53 without executing tests/builds.

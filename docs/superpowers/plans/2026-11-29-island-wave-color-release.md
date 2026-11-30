# I-49 Island Music-Wave Color Release Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A native wave-color rollback error cannot prevent other release actions or lose the active override's restoration ownership.

**Architecture:** Keep the island-wave color hook and its existing main-thread helper. Reuse `RuntimeResourceCleanup` for per-phase and per-View actions, retaining weak owners and native color handles only when `overrideApplied` still indicates an unrolled-back override.

**Tech Stack:** Kotlin, SystemUI/Xposed, existing JUnit4 sources.

**Spec:** `docs/superpowers/specs/2026-11-29-island-wave-color-release-design.md`

## Global Constraints

- Preserve Apple Music 6.5.3 / rootless NPatch behavior and the user's A–K final-gate deferral.
- Do not run any executable test/build/lint/CI/device commands until the consolidated gate; use source contracts and static diff review only.
- No push, pull request or merge.

## Review Focus

- Native setter throws before writing vs. after applying a color field: retain restoration ownership until `overrideApplied` is cleared.
- Error logger throws: later Handler and worker cleanup still attempted.
- One Lottie View.invalidate throws: remaining Views still invalidated.
- A cleanup posted off-main: do not claim native UI recovery before it actually runs.
- New bind during terminal teardown: source checks cannot establish device scheduling correctness.

---

### Task 1: Source-authored failure contracts

**Files:**
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandWaveColorReleaseTest.kt`

**Interfaces:**
- Consumes: `RuntimeResourceCleanup.attempt(name, action)` and `failureOrNull()`.
- Produces: source-wiring contract for `IslandMusicWaveColorHooker` cleanup phases.

- [x] Write pure failure-injection assertions for listener/native failure and later worker/callback attempts.
- [x] Write a source test requiring native handle retention when `overrideApplied` remains true and per-View invalidation isolation.
- [ ] Deferred: run RED tests at final A–K gate; no pass/fail claim now.

### Task 2: Isolate release and preserve native owner

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`

**Interfaces:**
- Consumes: `RuntimeResourceCleanup` and the existing native color/write/weak owner fields.
- Produces: independent `releaseForReload`, `cleanup`, and Lottie invalidation cleanup attempts.

- [x] Implement independent cleanup phases and conditional restoration-handle retention.
- [x] Isolate per-View invalidation and logger failures without changing normal color-mode policy.
- [x] Source review against requirement/Review Focus and inspect `git diff --check`.
- [x] Commit I-49 source-reviewed work only; note tests unexecuted.

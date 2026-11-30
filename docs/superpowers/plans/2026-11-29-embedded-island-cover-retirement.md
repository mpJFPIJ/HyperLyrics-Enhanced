# I-50 Embedded Island Cover Retirement Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A failure retiring one embedded cover cannot skip unrelated covers or the grace timer, and a still-attached cover bitmap must never be recycled during rollback.

**Architecture:** Retire small and large owners with separate detach/background confirmation before bitmap release, using `RuntimeResourceCleanup` for owner and phase fault containment. Retain registry records on uncertain releases; remove them only after success.

**Tech Stack:** Kotlin, Android SystemUI/Xposed, existing JUnit4 test sources.

**Spec:** `docs/superpowers/specs/2026-11-29-embedded-island-cover-retirement-design.md`

## Constraints

- All JUnit, Gradle, Kotlin compilation, lint, Python scripts, CI, APK and device executions are explicitly deferred to the final A–K gate.
- No Apple Music native shader/mask changes; no push/PR/merge.
- Maintain `originalVisibility` ownership on failed visibility restoration.

### Task 1: Write failure contracts before implementation

**Files:**
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandCoverRetirementTest.kt`

- [x] Fault-inject independent small, big, source and timer failures with `RuntimeResourceCleanup`.
- [x] Source-contract the real detach-before-release and successful-removal-only policy.
- [ ] Defer running tests to the final A–K gate.

### Task 2: Guard real owner retirement

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md`

- [x] Safely retire a small child after confirmed detachment and a big background after confirmed replacement.
- [x] Use the helpers from source restore, source switch and full controller cleanup.
- [x] Isolate each selected owner, native original visibility and grace-timer reset; retain failed records for retry.
- [x] Inspect full diff, request source review, and use `git diff --check` only.
- [x] Commit source-reviewed I-50 stage with tests unexecuted.

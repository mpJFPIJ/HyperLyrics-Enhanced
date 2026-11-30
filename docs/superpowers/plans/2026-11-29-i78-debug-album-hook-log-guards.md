# I-78 DEBUG Album Hook Logging Guards Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent DEBUG-only entry/exit logging from affecting album-style work or falsely reporting it as failed.

**Architecture:** Reuse existing exception-contained diagnostic callback around the remaining two DEBUG observations; actual render callbacks remain outside it.

**Tech Stack:** Kotlin, Xposed, existing JUnit source tests.

**Spec:** `docs/superpowers/specs/2026-11-29-i78-debug-album-hook-log-guards-design.md`

## Global Constraints

- No JUnit/Gradle/lint/build/device execution before final A–K gate.
- Preserve native 6.5.3 shader/mask code and logging text.

## Review Focus

- Hook-entry DEBUG logging failure does not prevent calling `applyStyle`.
- Post-style DEBUG state lookup/log failure does not relabel successful style as failure.
- Release does not introduce extra diagnostic work.
- Reporter failure is contained by I-76 helper.
- Actual styling failures remain in caller's original catch.

---

### Task 1: Isolate two remaining DEBUG log callsites

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandArtworkDiagnosticIsolationTest.kt`

**Interfaces:**
- Consumes: `runIslandArtworkDiagnostic(action, reportFailure)` from I-76.

- [ ] Author source-contract tests for both DEBUG sites and their ordering relative to `applyStyle`.
- [ ] RED test run deferred to A–K.
- [ ] Wrap the existing DEBUG branches and use a best-effort warning for errors.
- [ ] GREEN test run deferred to A–K.
- [ ] Source-review, update gate notes, commit.

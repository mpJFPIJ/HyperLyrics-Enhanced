# I-77 Ambient Icon Handoff Isolation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep optional expanded ambient palette sampling faults from cancelling album style application.

**Architecture:** A pure wrapper executes both source icon lookup and optional publisher under one failure boundary, with a protected reporter. The native setter and actual island style code remain unchanged.

**Tech Stack:** Kotlin, MIUI SystemUI Xposed, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i77-ambient-icon-handoff-isolation-design.md`

## Global Constraints

- Author regression tests first; user defers JUnit, Gradle, builds, lint, and device execution to the final consolidated A–K gate.
- Preserve Apple Music shader/mask logic and existing native render callbacks.

## Review Focus

- Successful source lookup publishes exact identity once.
- Empty/null icon is handed to existing callback without inventing art.
- Source getter faults are contained.
- Publisher/sampling faults are contained.
- Warning reporter faults cannot suppress subsequent style callback.

---

### Task 1: Isolate the ambient fast path

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAmbientArtworkHandoff.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandAmbientArtworkHandoffTest.kt`

**Interfaces:**
- Produce: `internal fun <T> tryDispatchAmbientArtwork(read: () -> T, dispatch: (T) -> Unit, reportFailure: (Throwable) -> Unit = {})`.

- [ ] Write pure behavior tests for success, null, read failure, dispatch failure and reporter failure; add source integration check.
- [ ] RED JUnit execution deferred to A–K.
- [ ] Wrap only the ambient `targetField` read and palette callback; keep independent `applyStyle` following it.
- [ ] GREEN JUnit execution deferred to A–K.
- [ ] Source review, record unexecuted status, commit.

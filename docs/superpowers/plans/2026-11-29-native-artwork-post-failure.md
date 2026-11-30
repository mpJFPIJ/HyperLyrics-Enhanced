# I-69 Native Artwork Delayed Post Failure Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans with executable tests deferred to final A–K.

**Goal:** Native View post failures never abort the remaining delayed artwork capture schedule.

**Architecture:** A pure one-attempt Boolean post policy and best-effort diagnostics around each existing delay.

**Tech Stack:** Kotlin, Android `View.postDelayed`, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-native-artwork-post-failure-design.md`

## Global Constraints

- No executable JUnit/Gradle/Python/lint/build/APK/CI/device until one final A–K gate.
- No new timers, no push/PR/merge, no Apple native shader changes.

## Review Focus

- A `false` post must not count as success or stop later delays.
- A throwing post must not escape the native hook.
- A diagnostic callback that throws must not escape.
- A successful post needs no extra callbacks/log spam.
- A current request with previously accepted callbacks must not be cancelled by later failure.

### Task 1 — Author post policy contracts

**File:** `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/NativeArtworkPostFailureTest.kt`

- [x] Success/false/throwing post return correct Boolean and report once (authored, unexecuted).
- [x] A failed logger is contained; an independent subsequent delay still runs (authored, unexecuted).
- [x] Source integration wires each existing `postDelayed` through the policy (authored, unexecuted).

### Task 2 — Implement helper and native schedule callsite

**Files:** new `NativeArtworkPostFailure.kt`, existing `IslandAlbumCoverArtwork.kt`.

- [x] Never retry automatically or mark request complete on a rejected post.
- [x] Keep weak host callback and all original delay values unchanged.

### Task 3 — Review and checkpoint

- [x] Document A–K native Handler rejection/throw, weak owner and retry behavior.
- [x] Static `git diff --check`, local commit, no runtime validation.

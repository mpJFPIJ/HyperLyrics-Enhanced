# I-75 Island Extras Package Guard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fail closed on a malformed island media package field without abandoning the entire native hook.

**Architecture:** A small try/catch boundary around the one framework Bundle getter inside the already narrow island-media probe. Valid values and media PendingIntent checks remain unchanged.

**Tech Stack:** Kotlin, Android Bundle, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i75-island-extras-package-guard-design.md`

## Global Constraints

- User defers all executable tests, lint, Gradle builds and device work to a single final A–K gate.
- Do not touch shader/mask logic or leak extras details to logs.

## Review Focus

- Getter throws a runtime exception: result null.
- Getter returns null: result null.
- Getter returns empty/whitespace: result null.
- Getter returns valid package: original unchanged string.
- PendingIntent validation is still required after package extraction.

---

### Task 1: Guard the package getter

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandProbeUtils.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandProbePackageGuardTest.kt`

**Interfaces:**
- Produce: `internal fun safeMediaIslandPackageName(read: () -> String?): String?` in `IslandProbeUtils`.

- [ ] Author runtime-throwing, null, empty, whitespace, valid-package tests and a callsite source guard.
- [ ] RED JUnit invocation deferred to A–K.
- [ ] Implement `runCatching` around `extras.getString` and check blank input before the existing media PendingIntent requirement.
- [ ] GREEN JUnit invocation deferred to A–K.
- [ ] Source-review, record unexecuted status and commit.

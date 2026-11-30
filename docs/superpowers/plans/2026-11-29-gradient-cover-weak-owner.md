# Native Gradient Cover Weak-Owner Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Avoid strongly retaining retired native island covers from a singleton weak-key map while preserving live visual-state restoration.

**Architecture:** weak map values with native image attach-listener ownership and explicit cleanup of pre-draw observers.

**Tech Stack:** Kotlin Android Views, WeakReference/WeakHashMap, JUnit4 reflection tests.

**Spec:** `docs/superpowers/specs/2026-11-29-gradient-cover-weak-owner-design.md`

## Task 1: Cache and lifecycle

- [x] Author structural weak-value/owner listener regression source.
- [ ] **DEFERRED:** TDD RED execution; single A–K gate only.
- [x] Implement weak map storage and update all access paths.
- [x] Anchor live state to fixIcon; remove owner listener on restore and exact temporary pre-draw observer on detach, resuming deferred layout on reattach.
- [x] Independent read-only source review caught observer identity and reattach issues, now addressed with no further confirmed issue; diagnostic ledger recorded.
- [x] Prepare source checkpoint for commit.
- [ ] **DEFERRED:** execute JVM/Android/CI/device verification and GC/pixel checks.

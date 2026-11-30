# Expanded Background Target Weak-Owner Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Prevent retained expanded background binder targets from pinning obsolete View graphs.

**Architecture:** nested weak map stores weak TargetState values; live expanded View anchors state via listener; restore removes the anchor.

**Tech Stack:** Android View, Drawable, Kotlin WeakReference/WeakHashMap, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-expanded-background-target-weak-owner-design.md`

## Task 1

- [x] Author structural test for nested weak TargetState value and listener ownership.
- [ ] **DEFERRED:** run TDD RED tests and all other executable checks only at final A–K gate.
- [x] Implement weak nested state values and adapt every iteration/lookup.
- [x] Read back pending generation invalidation, native restoration and asynchronous bitmap ownership; no source behavior change identified.
- [x] Independent source review found no confirmed regression; diagnostics recorded.
- [x] Prepare source checkpoint for commit.
- [ ] **DEFERRED:** Android target replacement, GC and bitmap/frame gate.

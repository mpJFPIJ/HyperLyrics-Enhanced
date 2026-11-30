# Notification Reflection Weak-Loader Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Avoid reflective NativeApi descriptor retention of a weak-key SystemUI plugin ClassLoader.

**Architecture:** synchronized weak ClassLoader keys and weak resolved-value references; regenerate only on demand.

**Tech Stack:** Kotlin/JVM WeakHashMap, WeakReference, Android hook reflection, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-notification-reflection-weak-loader-design.md`

## Task 1: Test generic cache ownership

- [x] Author source tests for live reuse, weak-value storage, and explicit weak-value clearing/recomputation.
- [ ] **DEFERRED:** execute RED-phase tests and verify output during the final user-approved A–K gate.

## Task 2: Implement and integrate with notification cover hook

- [x] Implement synchronized weak-key/weak-value cache with no captured loader.
- [x] Replace cover NativeApi weak-key/strong-value map; retain failure behavior and release cleanup.
- [x] Inspect diff and request independent read-only source review; no confirmed issue.
- [x] Record final-gate risks; prepare source checkpoint.
- [ ] **DEFERRED:** compile, execute tests, measure GC and callback frame times on target.

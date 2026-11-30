# Notification Ambient Weak-Loader Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Prevent two ambient flow reflective caches from pinning retired notification plugin loaders.

**Architecture:** shared weak-key/weak-value reflection cache from I-6, preserve optional native failure memo and logs.

**Tech Stack:** Kotlin reflection, WeakClassLoaderValueCache, JUnit4 structural checks.

**Spec:** `docs/superpowers/specs/2026-11-29-notification-ambient-weak-loader-design.md`

## Task 1

- [x] Author structural integration regression test source.
- [ ] **DEFERRED:** RED/Gradle test execution for single A–K gate.
- [x] Replace both weak-key strong-value reflection maps; log only on actual native API creation.
- [x] Independent read-only source review found no confirmed regression; lifecycle readback and gate ledger recorded.
- [x] Prepare source checkpoint for commit.
- [ ] **DEFERRED:** tests/device/performance validation.

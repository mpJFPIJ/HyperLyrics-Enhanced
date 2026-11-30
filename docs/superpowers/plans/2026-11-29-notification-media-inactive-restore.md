# Inactive Notification Media Rebind Restoration Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Restore the native media background when a previously customized notification card rebinds while the feature is off.

**Architecture:** fail-closed inactive branch with generation cancellation, background/SeekBar restore and clean token reset.

**Tech Stack:** Kotlin Android media hooks, Python unittest source contract.

**Spec:** `docs/superpowers/specs/2026-11-29-notification-media-inactive-restore-design.md`

## Task 1

- [x] Author source-order restoration contract.
- [ ] **DEFERRED:** RED-phase execution and all executable tests until final A–K gate.
- [x] Implement inactive fail-closed restore path.
- [x] Independent review caught stale post-native restoration; moved restore before both native BIND proceed paths and guarded exception boundary, with source re-review requested.
- [x] Document final device-gate obligations and prepare checkpoint.
- [ ] **DEFERRED:** runtime appearance, build, CI and screenshot gate.

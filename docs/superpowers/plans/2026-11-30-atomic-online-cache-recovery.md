# Atomic Online-Cache Recovery Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make recoverable legacy atomic backups usable for all three online-cache readers without exposing partially written files.

**Architecture:** A small pure-file candidate policy chooses the backup before the base to match Android's atomic reader. The existing readers call `AtomicFile.openRead()`, but consume the backup directly if an attempted restore leaves it in place. This retains byte bounds and atomic cleanup. LRC operations share a coroutine mutex, while LunaBeat's existing mutex guards its read/write operations.

**Tech Stack:** Kotlin, Android `android.util.AtomicFile`, Kotlin coroutines, JUnit 4, Python unittest offline contracts.

**Spec:** `docs/superpowers/specs/2026-11-30-atomic-online-cache-recovery-design.md`

## Global Constraints

- Keep existing filename identity and 4 MiB / 8 MiB / 256 KiB payload limits.
- No UI, source-selection, parser, or network behavior changes.
- Do not claim Android runtime or APK verification without its toolchain.

## Review Focus

- Backup only: select canonical base path and recover the actual backup.
- Backup plus base: avoid stale/newer base overriding the recoverable backup.
- `.new` only: do not publish unfinished bytes as a valid cached lyric.
- Oversize backup: reject before unbounded allocation and on bounded stream reads.
- Concurrent LRC read/write: protect against `openRead` deleting another writer's `.new` file.
- Read-only recovery: when `.bak` cannot be renamed, never use an outdated base stream.

---

### Task 1: Backup-aware cache candidate policy

**Files:** Create `app/src/main/java/com/juren233/hyperlyricsenhanced/online/OnlineAtomicCacheFilePolicy.kt`; modify `LrcCacheFilePolicy.kt`; test `app/src/test/java/com/juren233/hyperlyricsenhanced/online/LrcCacheFilePolicyTest.kt` and `OnlineAtomicCacheFilePolicyTest.kt`.

**Interfaces:** `OnlineAtomicCacheFilePolicy.readableSource(base: File): File?` returns the `.bak` file first, or the base file, or null. `LrcCacheFilePolicy.findExistingFile` returns the canonical base path when either is available.

- [x] Write backup-only, backup-priority, no-partial-`.new`, and canonical-collision unit cases; add an offline wiring regression.
- [x] Run the offline regression and observe RED (Android JUnit runner unavailable here).
- [x] Implement the file candidate policy and canonical lookup change.
- [x] Run the offline regression and observe GREEN.

### Task 2: Atomic reads, cleanup, and serialization

**Files:** Modify `LrcCacheManager.kt` and `source/lunabeat/LunaBeatTtmlRepository.kt`; test `scripts/tests/test_online_cache_atomic_recovery_contract.py`.

**Interfaces:** The three cache readers preflight the recoverable candidate, then open with `AtomicFile(base).openRead()`; TTML invalidation uses `AtomicFile(base).delete()`; LRC lookup and save each acquire the same `Mutex`.

- [x] Add offline regression assertions for the three read paths, bounded reads, atomic invalidation, and shared LRC lock; run RED.
- [x] Implement changes without touching fetch, decode, checksum, or identity behavior.
- [x] Run focused offline tests and the full Python suite; review diff and compilation availability.
- [x] Document limitations and commit only the scoped work.

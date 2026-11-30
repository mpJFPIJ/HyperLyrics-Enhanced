# I-86 Wave Result Post Retry Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Keep wave-color result delivery failures retryable without cross-thread native state resets.

**Architecture:** An atomic mailbox stores only a failed request number and two String tokens. An explicit guarded Handler.post attempt reports rejected delivery, and the next main scheduling entry consumes and validates the marker before same-input shortcut.

**Tech Stack:** Kotlin, Android Handler, Java AtomicReference, JUnit.

**Spec:** `docs/superpowers/specs/2026-11-29-i86-wave-result-post-retry-design.md`

## Global Constraints

- User postpones all JUnit/Gradle/Python/lint/build/device tests to one final A–K gate.
- Preserve original native Apple 6.5.3 shader/mask hooks and native wave update ordering.

## Review Focus

- Successful posting: no failure recorded.
- False or throwing post: current request recorded, safe reporter.
- Old failed delivery: cannot rearm a newer song/request.
- Current failed delivery: markers rearmed at next main scheduling call.
- Cleanup clears mailbox and prevents stale recovery.

---

### Task 1: Pure failed-delivery mailbox and guarded posting

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveResultDeliveryFailures.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveResultDeliveryFailuresTest.kt`

**Interfaces:**
- Produce: `internal class WaveResultDeliveryFailures` with `record`, `consumeIfCurrent`, `clear`.
- Produce: `internal fun postWaveResultOrRecord(post: () -> Boolean, failed: () -> Unit): Boolean`.

- [ ] Author tests for accepted, rejected, throwing posts; current, replaced, and cleared mailbox.
- [ ] RED JUnit invocation deferred to A–K.
- [ ] Implement AtomicReference mailbox and nonthrowing post helper.
- [ ] GREEN JUnit invocation deferred to A–K.

### Task 2: Integrate worker result delivery and next-event recovery

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveResultDeliveryFailuresTest.kt`

**Interfaces:**
- Consumes: mailbox and post helper from Task 1, I-83's predicate reused by mailbox.

- [ ] Author source integration test for posting result + failure marker + pre-dedup consume + cleanup.
- [ ] RED JUnit invocation deferred to A–K.
- [ ] Guard the worker `mainHandler.post`, record rejected tuple, and consume at main scheduling entry.
- [ ] GREEN JUnit invocation deferred to A–K.
- [ ] Review source diff, document future gate scenario, commit.

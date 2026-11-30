# Weak Reflection Result API Cache Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent classloader retention by the three SystemUI island reflection result caches without changing native width calculations.

**Architecture:** A small synchronized class-keyed cache stores each descriptor bundle through a weak value. The callers keep their existing reflection resolution and handling of failed lookups; descriptors are re-resolved after reclamation.

**Tech Stack:** Kotlin, Java `WeakHashMap`/`WeakReference`/reflection, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-weak-reflection-cache-design.md`

## Global Constraints

- Android min SDK 33; no new dependencies or classloader-sticky `ClassValue` assumption.
- Keep identical width calculations and fail-closed host reflection behavior.
- No Gradle/JUnit/Python/lint/build execution until the user-authorized final A–K gate.
- No push, merge, PR, signing, or device validation in this source checkpoint.

## Review Focus

1. A descriptor value retains its declaring `Class`: stored weakly and does not keep the class alive by itself (Task 1 ownership test).
2. The same class is requested again before GC: returns the same live descriptor (Task 1 reuse test).
3. GC invalidates a descriptor without invalidating its Class: safely resolves again (Task 1 clear/recompute test).
4. Reflection fails for a newly loaded obfuscated class: existing caller fallback survives (Task 2 source review; device gate runtime test).
5. Concurrent width/diagnostic callers: no mutation race in the weak map (Task 1 synchronized accessor).

---

### Task 1: Weak class-keyed value cache

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WeakClassValueCache.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WeakClassValueCacheTest.kt`

**Interfaces:**
- Produces: `internal class WeakClassValueCache<V : Any>(factory: (Class<*>) -> V)` with `fun valueFor(type: Class<*>): V`.

- [x] Write JUnit tests for live reuse, weak storage of a value holding a declaring `Method`, and re-creation after `WeakReference.clear()`.
- [ ] **DEFERRED:** An actual RED test observation was prohibited by the user-deferred executable gate. Do not claim the strict TDD RED phase occurred; this is source-authored regression coverage only.
- [x] Implement `WeakClassValueCache.valueFor` using a synchronized weak-key/weak-value map and call the provided factory only for an absent/collected value.
- [ ] **DEFERRED:** Re-run the new tests and the entire JVM suite at the final A–K gate; record actual pass/fail.

### Task 2: Migrate the three reflective descriptor caches

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandDynamicWidthLimiter.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandFullIslandDynamicWidth.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandOverlapDiagnostics.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md` or successor source ledger.

**Interfaces:**
- Consumes: `WeakClassValueCache.valueFor(result.javaClass)` from Task 1.

- [x] Replace each `WeakHashMap<Class<*>, List<Method>/ResultApi>` with the shared weak cache; keep resolver and reflection fallback unchanged.
- [x] Inspect call sites for eager per-frame reflection, retained class references, and accidental host behavior changes.
- [ ] **DEFERRED:** Perform all consolidated CI/Gradle/APK/device checks from the one pinned A–K gate revision.
- [ ] Source-only `git diff --check`, independent review, and local checkpoint commit with the deferred-test caveat.

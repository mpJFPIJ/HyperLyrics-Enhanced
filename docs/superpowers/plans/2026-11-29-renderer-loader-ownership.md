# Background Renderer Loader Ownership Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let retired SystemUI media plugin classloaders leave a weak-key renderer pool without discarding live artwork caches at every GC.

**Architecture:** The pool retains the renderer strongly, but the renderer holds its loader and Monet reflection API through weak references. It lazily rebuilds the Monet API only while the loader still exists, under the existing renderer lock.

**Tech Stack:** Kotlin/Android, Java `WeakHashMap`/`WeakReference`, JUnit4 reflection check.

**Spec:** `docs/superpowers/specs/2026-11-29-renderer-loader-ownership-design.md`

## Global Constraints

- Retain profile cache 12, rendered background cache 8, initial Monet resolution errors and existing bitmap release.
- No dynamic host API mutation or new dependencies.
- User explicitly deferred all executable checks to one final A–K gate; do not claim RED/GREEN TDD execution or device GC proof.

## Review Focus

1. Two strong paths, direct `classLoader` and reflective `MonetApi`, must both be broken (Task 1 structural test).
2. Live loader with reclaimed API should rebuild metadata and serve a non-cached artwork (Task 1 source review; device gate).
3. Retired loader should not be resurrected by a lingering renderer (Task 1 weak-edge test; device GC check).
4. `releaseAll` and `close` should not return recycled cache bitmaps (Task 1 existing cleanup, final suite/device).
5. Concurrent renderer close and Monet cache miss must honor one lock (Task 1 source review, later device stress).

---

### Task 1: Break the renderer-to-loader ownership chain

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/background/NotificationMediaBackgroundRenderer.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/mediacard/notification/background/NotificationMediaRendererWeakOwnerTest.kt`
- Modify: `docs/diagnostics/2026-11-29-i-island-cover-weak-lifecycle.md` (I-4 addendum)

**Interfaces:**
- Preserve `NotificationMediaBackgroundRenderer(classLoader: ClassLoader)` constructor and `fun close()`, `fun render...`.
- Add a private nullable `monetApi(): MonetApi?` that returns existing/retired-safe reflection metadata.

- [x] Write the JVM structural test rejecting strong direct ClassLoader or nested Monet API members in the renderer.
- [ ] **DEFERRED:** Observe failing baseline test on a test-capable host if authorized; user forbids intermediate execution.
- [x] Change renderer ownership edges to weak references and lazy locked `MonetApi` recreation, without changing image math or pool behavior.
- [x] Compare cleanup and potential per-GC reflection cost; independent source review reported no confirmed important regression.
- [ ] **DEFERRED:** Run the pinned full A–K gate and device classloader/bitmap checks.
- [ ] Commit source checkpoint while labeling all executable evidence unverified.

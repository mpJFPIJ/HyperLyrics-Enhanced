# B Korean Meaning Focus Recovery — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Close the two source-demonstrated B recovery gaps and align unresolved-focus diagnostics with the real focus selection policy without weakening native source-clock ownership.

**Architecture:** A missing holder context registers a lightweight, weak-identity getter wake ticket, not a per-blank-row layout listener. The first scoped native getter additionally records exact native line-object provenance using only weak holder/root/adapter pointers. A later nonblank getter without `onBind` context can restore a holder only for the identical unambiguous native line object, song, revision, source and native clock. That verified event activates the existing bounded watcher. Separately, the layout gate counts only attempts that reach an attached, owned holder; the diagnostic classifier uses the same native-active corroboration as the focus selector.

**Tech Stack:** Kotlin, Android View callbacks, existing pure JUnit policy tests; Apple Music 6.5.3 NPatch rootless.

**Spec:** `docs/diagnostics/2026-11-28-host-653-source-investigation.md` (section B) and the user's immediately preceding final B audit.

## Global Constraints

- B only; preserve A and do not start C.
- Never guess clocks, text, or holder positions; keep current song/revision/source/paint-owner validation.
- Avoid global layout listeners for ordinary empty translation rows; bound any event-driven watch.
- Preserve weak holder/root ownership and rootless numeric-only diagnostics.
- Do not run Gradle, CI, APK builds, or device integration tests until the final integrated gate, per the user's instruction. Test source changes remain explicitly unexecuted in this pass.

## Review Focus

- Getter returns after all three timed retries; a same-holder, verified late result should wake once.
- Getter arrives outside native `onBind`: only the exact native line instance, unambiguous owner and current generation may restore its holder; recreated JavaCPP wrappers must fail closed.
- A native getter for a different song, revision, adapter owner, or position must not wake an old holder.
- A queued retry that reaches the callback while detached must not consume its four real-attempt budget.
- A recycled root's stale generation must neither rebind nor clear the new generation's listener.
- Overlapping timed rows where only the native-active painter lost ownership must report reason 7, not reason 8.

---

### Task 1: Getter-triggered recovery for initially blank native rows

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleNativeTranslationHighlight.kt`
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsSupplementPronunciationSupport.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleNativeTranslationHighlightPolicyTest.kt`

**Interfaces:**
- Produce: `AppleTranslationGetterWakePolicy.shouldWake(...)` for verified song/revision/occurrence matching.
- Produce: weak holder-scoped pending wake, consumed only by `remember()` on a valid meaning getter.
- Produce: `AppleTranslationNativeLineStamp` plus weak native-line-instance provenance, seeded even by a blank scoped getter and consulted by an unscoped nonblank getter.
- Consume: existing `LateTranslationWatch` and holder generation; make source-cell re-read take the current `View` rather than capture an old root.

- [ ] Write isolated regression cases for same-holder late getter, mismatch, missing adapter proof, blank initial meaning, exact native-line stamp and shared-object ambiguity.
- [ ] Record that Gradle execution is deliberately deferred, then implement the smallest guarded wake path.
- [ ] Verify the callback only uses weak references for holder, root, adapter and cancels on new native binds.

### Task 2: Charge late-rebind budget only when actually attempted

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleNativeTranslationHighlight.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleNativeTranslationHighlightPolicyTest.kt`

**Interfaces:**
- Produce: `AppleTranslationLateLayoutRetryGate.beginRebind(attached, owned)` to account for real tries.
- Consume: `LateTranslationWatch.request`'s posted callback and existing ownership check.

- [ ] Write regression for 4 detached/skipped callbacks followed by 4 real tries, success/stop and queued attach behavior.
- [ ] Move count increment into actual callback admission; keep layout observation cap and stale listener checks.

### Task 3: Match diagnostics to real focus candidate selection

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleNativeTranslationHighlight.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleNativeTranslationHighlightPolicyTest.kt`

**Interfaces:**
- Consume: `AppleTranslationFocusPolicy.select`'s native-active corroboration rule.
- Produce: `AppleTranslationFocusMissPolicy.classify` returning PAINT_OWNER_REVOKED(7) for the native-active revoked painter rather than OTHER(8).

- [ ] Write overlapping-row test with a later non-active owned painter.
- [ ] Align classifier candidate filtering without changing selection behavior.

### Task 4: Final non-build audit

- [ ] Run read-only/static checks: `git diff --check`, `git status --short`, selected source diff inspection, source/test contract comparisons.
- [ ] Review memory, callback ordering, lifecycle cleanup, strict getters and diagnostic privacy.
- [ ] Keep the final report explicit that tests/build/device verification were **not run** and B is **not device-proven complete**.

## Current execution status

The test cases and corresponding production changes were authored in the
intended order. Gradle execution was **explicitly withheld** under the user's
single final integrated build-gate restriction: no observed RED→GREEN cycle,
JUnit result, compilation result or device result may be claimed here.
Static source diff and an independent read-only review were performed after
the code edits. Whether the 6.5.3 host preserves native line-object identity
for the late getter remains a real-device acceptance question.

# D Visual-Row Interleaving Evidence Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Preserve source-proven Japanese/Hangul row ownership while capturing the real fallback geometry after both fresh insertion and late compatible holder reuse.

**Architecture:** Keep the renderer's source-indexed phonetic proof gates unchanged. Factor the existing bounded `linewide_fallback_geometry` observation into one post-commit function, with a small per-ReadingView source-only geometry signature that includes native TextView internal line counts. Reuse the current privacy allowlist and sample budget.

**Tech Stack:** Kotlin, Android native `TextView` / Apple Flexbox, existing JUnit 4 source policies.

**Spec:** `docs/superpowers/specs/2026-11-28-d-visual-row-interleaving-design.md`

## Global Constraints

- Do not invent sound boundaries, word clocks, row lengths or line positions.
- Preserve native Japanese source children, Apple word shaders, source paint, click actions, A/B/C bindings and event privacy.
- No Gradle, unit-test execution, CI, APK builds or NPatch device verification before final A–K integration. All RED/GREEN task claims remain deferred.
- Record only numeric allowlisted fields and finite sampling checkpoints.

## Review Focus

- Committed grouped fallback after an initial zero-width bind or a pending-layout request that later settles with identical dimensions.
- One source `TextView.Layout` gains an internal line with unchanged word width and Flex row count; a 4,000-line TextView cannot allocate 4,000 boxed offsets per rebind.
- Compatible rebind with identical source shape must not scan source geometry and emit repeatedly.
- A successful inline-wrap overlay must never be mislabeled as grouped fallback; failed inline installation must be diagnosed.
- No trace on failed/partial addView, stale/recycled holder, or uncommitted reading view.

---

### Task 1: Reject unsafe unanchored phonetic projection

**Files:**
- Examine/revert: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleInterleavedReadingPolicy.kt`
- Examine/revert: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleInterleavedReadingPolicyTest.kt`

**Interfaces:**
- Consumes: existing `hasPotentialRowProjection`, `plan` and `AppleNativeReadingProjection` proof contracts.
- Produces: previous source-indexed rendering behavior restored; new rejection tests protect against untrusted Kana substring inference.

- [x] **Step 1: Inspect initial proposed anchor derivation and independent reviewer counterexamples** `問/う/歌`, omitted `の`, halfwidth particle, `あ☆い` eligibility mismatch and repeated full-sound scan cost.
- [x] **Step 2: Remove new synthetic-anchor code and success tests** so the rendering implementation exactly matches baseline `7495884`; add fail-closed counterexample tests without loosening the policy.
- [x] **Step 3: Record the rejected hypothesis** as evidence, not a claimed source fix.
- [ ] **Step 4: Run existing JVM suites** at final gate only; NOT RUN per user.

### Task 2: Capture committed D fallback after compatible reuse

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLineWidePronunciationRow.kt`
- Test: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleLineWidePronunciationRowPolicyTest.kt`

**Interfaces:**
- Consumes: existing native source measure key, `AppleLineWideFallbackGatePolicy.classify` and `AppleLyricUiRuntimeProbe.recordLazy`.
- Produces: `AppleLineWideFallbackProbeSignature` and `AppleLineWideFallbackProbePolicy.shouldSampleCommittedFallback(lastReported, current, flexInterleaved, inlineSoftWrapVisible)`; the same post-commit fallback routine is invoked on both reuse and insertion.

- [x] **Step 1: Write the regression source** for provisional→settled Flex geometry (including only the request-pending flag changing), unchanged repeat bind, internal TextView line-count change, bounded line-end sampling, font identity change, successful inline path and failed-inline visible fallback.
- [ ] **Step 2: RED verification:** `./gradlew :app:testDebugUnitTest --tests '*AppleLineWidePronunciationRowPolicyTest'`; NOT RUN per user.
- [x] **Step 3: Implement shared post-commit recording** without touching projection or rendering ownership. Dedup with source-only/inner-Layout signature.
- [ ] **Step 4: GREEN verification:** focused and all JVM suites; NOT RUN per user.
- [x] **Step 5: Independent review and correction, static `git diff --check`, source-only WIP.** Review found an unrecorded `geometryPending`-only transition and unbounded per-line signature allocation; both were addressed in a post-review correction. No JVM/device result is asserted.

### Task 3: Preserve diagnostic evidence and unresolved device gate

**Files:**
- Create: `docs/diagnostics/2026-11-28-d-visual-row-source-audit.md`
- Examine: `AppleLyricsSupplementPronunciationSupport.kt`, `DiagnosticPrivacyPolicy.kt`, host 6.5.3 investigation.

**Interfaces:**
- Consumes: Task 2's post-commit event and numeric allowlist.
- Produces: precise verification boundary, privacy check and future NPatch same-build acceptance instructions.

- [x] **Step 1: Trace both path exits and document prior missing observation.**
- [x] **Step 2: Finish audit and independent review findings.**
- [x] **Step 3: Static checks and source-only WIP commit; do not claim D visual resolution.**

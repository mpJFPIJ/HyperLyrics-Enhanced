# Apple provider metadata log minimization implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stop Xposed metadata debug logs from persisting raw song, artist or album strings.

**Architecture:** Keep existing provider logger and event IDs; alter only message construction at metadata, catalog and UI diagnostic producers, preserving field-presence and success diagnostics.

**Tech Stack:** Kotlin, Python unittest source contract; Android/Gradle device proof deferred.

**Spec:** `docs/superpowers/specs/2026-11-30-apple-provider-metadata-log-minimization-design.md`

## Global Constraints

- Preserve Apple Music 6.5.3, rootless NPatch, Android 33+/SDK37 and existing event sequencing.
- Never log raw song title, artist, album, resolved-alias strings from the scoped paths.
- No push, release, unproven APK or speculative native renderer change.

## Review Focus

- Current and noncurrent queue metadata both omit title strings: Task 1.
- Original catalog retry omits both title and artist: Task 1.
- Alias hit, missing artist, missing album remain diagnosable by booleans: Task 1.
- Debug identity `details` does not reintroduce raw text: Task 1.
- Release behavior remains untouched, and no logging call becomes a functional gate: Task 1.

---

### Task 1: Minimize metadata producer diagnostics

**Files:** Modify `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/metadata/ApplePlaybackMetadataCoordinator.kt` and `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/AppleInternalCatalogResolve.kt`; test `scripts/tests/test_apple_provider_metadata_log_privacy.py`.

**Interfaces:** Consumes existing catalog and metadata DTO fields; produces unchanged `ProviderLogger` calls with presence/alias-hit status rather than raw text.

- [ ] Add source privacy regression tests covering the six exposed log categories; run to verify RED on existing code.
- [ ] Replace raw values with presence, alias-hit and state fields; keep IDs, source and reason.
- [ ] Run targeted test and full Python suite; confirm GREEN, verify `git diff --check`.
- [ ] Review diff to ensure only log message construction changed; record blocked Kotlin/Android gates.
- [ ] Commit the scoped fix without push/merge.

### Task 2: Minimize catalog, queue, Media3 and visible-view diagnostic payloads

**Files:** Modify `AppleInternalCatalogBatching.kt`, `AppleInternalCatalogQuery.kt`, `AppleInternalCatalogReflection.kt`, `metadata/AppleQueueMetadataHooks.kt`, `metadata/AppleMedia3MetadataCoordinator.kt`, `metadata/AppleInAppMetadataApplier.kt` and `diagnostics/AppleVisibleMetadataDiagnostics.kt` under `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/`; test `scripts/tests/test_apple_provider_metadata_log_privacy.py`.

**Interfaces:** Keep every diagnostic call, source/result event, ID/counter and internal catalog/queue/UI data path intact; only emit non-sensitive presence or match-count fields.

- [ ] Add targeted RED source tests for raw aliases, query responses, visible text and binding/queue snapshots.
- [ ] Remove raw song and visible-view text from the reported string fields, preserving diagnostic counters and success flags.
- [ ] Run targeted and full Python suite; confirm GREEN and inspect only log-related diff.
- [ ] Record limitations (non-logger error messages and IDs), Android gates blocked, and commit without push.

### Task 3: Minimize remaining surface and playback override diagnostic fields

**Files:** Modify `metadata/AppleActionSheetMetadataHooks.kt`, `metadata/AppleListenNowHooks.kt`, `metadata/AppleDataBindingMetadataHooks.kt`, `metadata/AppleCollectionSurfaceHooks.kt`, `metadata/AppleArtistSurfaceHooks.kt`, `metadata/AppleMediaApiMetadataCoordinator.kt`, `metadata/AppleInAppMetadataResolutionCoordinator.kt`, `metadata/AppleLibrarySurfaceCompose.kt`, `metadata/AppleMetadataOverrideApplicationCoordinator.kt`, `hooks/AppleFrameworkMetadataHooks.kt`; extend `scripts/tests/test_apple_provider_metadata_log_privacy.py`.

**Interfaces:** Do not mutate model identity or UI values. Convert the remaining discovered interpolations passed to `ProviderLogger` and `logMetadataIdentity` into presence fields without altering event IDs or diagnostic counters.

- [ ] Write and run RED guards for every additional discovered producer, including indirect `renderedTexts` and queue action sheet strings.
- [ ] Change only the emitted strings, keeping their model/host use and any in-memory deduplication intact.
- [ ] Run targeted and full offline suites; inspect changes, report Android gates blocked, commit without push.

### Task 4: Bound central metadata-flow and overlooked view-model snapshots

**Files:** Modify `app/src/main/java/com/juren233/hyperlyricsenhanced/root/utils/AppleMetadataFlowDiagnostics.kt`, `metadata/AppleDataBindingResolution.kt`, `metadata/AppleDataBindingMetadataHooks.kt`, `metadata/AppleArtistSurfaceHooks.kt`, `metadata/AppleActionSheetMetadataHooks.kt`, `metadata/AppleInAppMetadataResolutionCoordinator.kt`, `metadata/AppleMetadataOverrideApplicationCoordinator.kt`, `metadata/AppleAlbumComposeMetadataHooks.kt`, `metadata/AppleListenNowSupport.kt`; extend the offline source test and create `app/src/test/java/com/juren233/hyperlyricsenhanced/root/utils/AppleMetadataFlowPrivacyTest.kt`.

**Interfaces:** `AppleMetadataFlowDiagnostics.text(Any?)` remains String but returns only presence and character count. The shared DataBinding debug snapshot keeps its existing String interface but returns only text-node count; source rendering still uses the original full text in-memory.

- [ ] Write RED privacy guards for the central trace emitter and remaining known raw fields, plus Kotlin input/output tests.
- [ ] Restrict trace fields to presence and count, preserving event names, IDs and non-logging data paths.
- [ ] Run targeted and full Python suite, check diff/whitespace, explicitly leave unexecuted Gradle/APK/device gates blocked.
- [ ] Record scoped changes and residual uncertainty before committing.

### Task 5: Reviewer-confirmed residual native metadata log paths

**Files:** Modify `hooks/AppleFrameworkMetadataHooks.kt`, `metadata/AppleActionSheetMetadataHooks.kt`, `metadata/AppleCollectionSurfaceHooks.kt`, `metadata/AppleListenNowHooks.kt` and `metadata/AppleInAppMetadataResolutionCoordinator.kt`; extend `scripts/tests/test_apple_provider_metadata_log_privacy.py`.

**Interfaces:** Preserve notification rewrites, selected aliases, TextView writes and artist region keys in memory. Report only counts, presence and comparison outcomes to exported diagnostics.

- [ ] Add RED tests for MediaSession capture, notification rewrite, action-sheet TextViews, playlist models, stale Listen Now views and name-derived region key strings.
- [ ] Remove those interpolations from all diagnosed logging branches, maintaining event source and counts.
- [ ] Verify targeted and entire offline test suite, note Android/JVM and device block, and commit scoped changes.

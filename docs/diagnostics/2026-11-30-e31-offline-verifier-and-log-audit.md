# E31 continued source audit — 2026-11-30

**Scope:** local checkout only. No Android SDK, Kotlin compiler, original
Apple Music 6.5.3 device recording, GitHub Actions execution, APK artifact,
push, signing-key use, or merge in this pass.

## Verified failure paths and narrow changes

1. **Legacy original-APK verifier false success.**
   `scripts/verify_apple_music_profiles.py` printed `signature_mismatch`/
   `missing` targets but returned shell status zero. Its `--json` mode also
   printed human-readable DEX load chatter before the JSON, and `--version
   6.5.3` silently checked the only defined table, `KNOWN_TARGETS_6_5_2`.
   New mocked-APK CLI tests went red on each case. It now returns failure for
   any mismatched target, emits an unpolluted JSON document, and rejects
   unsupported versions with status two. A `--json` invocation without an
   APK is now an error rather than a fake green information-only command.
   **This is the legacy 6.5.2 tool;
   6.5.3 uses `verify_apple_music_profile_export.py`.**
2. **Mask trace metadata collision.** The E18 offline correlator rejected a
   complete five-stage capture when an exporter repeated an irrelevant
   unknown field, despite documenting unknown fields as ignored. It now
   rejects duplicates of `stage`, `build`, `sample` and the active stage's
   safe counters, while ignoring repeated unknown metadata. RED-first tests
   prove the normal capture survives and duplicate real identity or counter
   inputs still fail closed. This does not prove any native clipping frame.
3. **Personal text in diagnostic logs.** Source inspection found actual
   interpolations of lyric text, song/artist names, derived LRC filenames,
   search queries, result titles and network exception messages. Their
   logged form is now presence flags, row/byte counts, source/error classes,
   numeric states or stable event labels in these areas:

   - notification and classic AOD dispatch/retry;
   - AI translator, queue and RootLyricSink;
   - LRC cache and online lyric source scoring;
   - LyricInfoSource diagnostic preview;
   - LyriconDataBridge, selected LyriconSource Central callbacks, and
     MediaCardDiagnosticLogger's always-appended bridge snapshot.

   The original content still flows to its functional consumers (native
   lyrics, translation, caches, notifications). These are *log-message
   substitutions*, not runtime fixes for word timing or mask geometry.
   A Python structural regression checks the specific old leak sinks.

## Verification boundary

- New Python test cases are genuinely executed using `unittest`, with
  RED-before-fix and GREEN-after-fix evidence. They inspect real Python
  behavior and, where Kotlin cannot run, the presence or absence of known
  unsafe log-template strings.
- Android/JVM tests are **not executed**; a source-only contract cannot prove
  the Kotlin compiler, Android resources, native hook delivery or UI pixels.
- The legacy profile verifier is tested using mocked DEX/context results, not
  an original APK. Real APK validation still needs a legally obtained binary
  and matching SDK tools.
- Source auditing found further historical DEBUG identity traces (notably
  `AppleMetadataFlowDiagnostics` and several Apple source/timeline debug
  paths). These are **not** all sanitized. Removing their identity payloads
  wholesale could weaken the outstanding same-song/A–K correlation; use a
  consciously designed, privacy-safe correlation token and a real device
  trace before claiming an exhaustive log privacy audit.
- F/K first-frame meaning color, true native internal soft-wrap placement,
  and A–K same-frame clipping/seek verification still require the actual
  6.5.3 + NPatch Android 16 device gate. Do not infer their status from these
  source improvements or from mask candidates alone.

## Follow-on gate

Run the pinned Kotlin/JVM unit tests, both lint variants and DEBUG/RELEASE
assembly through the non-publishing diagnostic CI job. Correlate same-process
sanitized mask captures from ordinary and wrapped rows on the **same build**,
then compare recorded first-frame, rebind, resume, seek and row-clipping
behavior. Preserve all existing user changes and avoid a signing-key
replacement on the physical installation.

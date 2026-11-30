# A–D cross-boundary correction — evidence-gated design

## Intent and authority

The user delegated maintainer-level design authority and requested iterative
A–D root-cause fixes plus a final source review. The existing integration
spec (`2026-11-25-lyrics-rootcause-integration-design.md`) is authoritative:
Apple Music 6.5.3, Galaxy Buddy3, NPatch Local, original Japanese native
word clocks and source renderer unchanged. No Gradle, JVM test execution,
lint, CI, APK or device replay until the agreed final A–K consolidated gate.
Authored regressions cannot be called observed RED/GREEN.

## Source-proven defect and alternatives

Two pre-existing mixed-Han/Kana paths (`AppleNativeReadingProjection` and
`AppleTimedPronunciationHighlightPolicy`) derive a source sound anchor by
looking for a unique Hangul syllable substring in a complete translation.
Uniqueness proves *text occurrence*, not *which Japanese word spoke it*.
`愛/ﾊ/花` with `아이와하나` admits the wrong allocation
`아이와/하/나` because halfwidth `ﾊ` sounds `와` as a particle but isolated
Kana transcription returns `하`. An omitted Kana particle can likewise
steal the first syllable from the neighboring unknown Kanji word.

Considered:

1. Add only `ﾊ/ﾍ` to the particle deny-list. Minimal, but does not solve
   fullwidth Kana omissions or misattributed neighbor sounds. Rejected.
2. Trust unique Hangul substrings, with additional word-count/clock checks.
   Clock geometry contains no source-sound proof. Rejected.
3. **Selected:** retain source-authenticated complete/partial provider spans,
   source-complete independently transcribed all-Kana lines, and the existing
   single-cell residual inferred only between verified supplied anchors.
   Never promote a raw mixed-Han/Kana substring match to native cell or
   fallback Kana word timing. A supplemental Kana clock is recovered beside
   provider spans only when the joined source and Hangul intervals cover the
   complete source and sound without unproved spoken gaps.

This fail-closed change reduces native 1:1 coverage when AI supplies only a
complete Hangul line without trustworthy source-indexed pronunciation. That
is not considered a solved visual or timing bug: the line-wide route retains
the complete reading, and D diagnostics identify the missing provider proof.
Fixing D universally requires trustworthy source-indexed phonetics or
same-build geometry evidence; neither visual width nor syllable count can
manufacture that information.

## Invariants and acceptance

- Original native Japanese cell text, clocks, holders and active meaning are
  unchanged. No unproven sound is assigned to a neighboring word clock.
- In a mixed-Han/Kana source with no provided sound spans, a unique Kana
  substring cannot force ALIGNED_WORDS or a partial timed Kana unit.
- Entirely Kana source with independently matching whole-line sound retains
  native clocks, including halfwidth/dakuten/long-vowel safe cases.
- When the native cells and measured source rows *independently* concatenate
  to that exact all-Kana sound, those complete proofs outrank optional stale
  or incorrectly segmented provider phonetic spans. A mixed-Han source and a
  context-dependent Kana split do not gain that permission.
- A native cell containing only the silent long-vowel mark (or only source-
  empty punctuation) retains a deliberately invisible reading override, not
  a guessed syllable. If that mark occupies an independently measured visual
  row in an exact all-Kana line, omit only that silent reading row while
  preserving the neighboring source-verified Kana rows and real word clocks.
- Complete trustworthy spans, and safe partial single-cell inferred gaps,
  remain eligible; malformed/orphan Hangul stays hidden.
- B late getter/recycler source ownership and D source/geometry constraints
  are re-reviewed without speculative redesign. Unknown host-only behavior
  remains an explicit unsatisfied acceptance gate.
- Source tests and static checks are authored/performed now; runtime tests,
  build, device and pixel acceptance are intentionally deferred.

## Review focus

1. Omitted `の`, `に` and halfwidth `ﾊ` in mixed Kanji lyrics cannot steal
   another native clock, even with a globally unique Hangul match.
2. Provider spans covering *some* but not all Kanji must not turn a false
   Kana offset into a verified word clock; known provider spans survive.
3. Full-Kana native word vectors and source-verified complete spans keep
   their safe word ownership and punctuation/silent long mark behavior.
4. Repeated chorus and holder reuse cannot promote a prior source proof to
   a different song, revision, adapter position or native word vector.
5. D multirow fallback must preserve whole reading without fabricated splits
   while recording bounded, content-free settled geometry for device triage.

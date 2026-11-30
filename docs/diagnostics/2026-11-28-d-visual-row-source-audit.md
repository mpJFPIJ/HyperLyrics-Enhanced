# D — Visual-row interleaving: source investigation and review correction

Date: 2026-11-28. Apple Music target: 6.5.3, Galaxy Buddy3 Android 16,
NPatch rootless. Branch: `work/lyrics-rootcause-no-build-20261128`.

## Verified source route and unverified video attribution

`AppleLineWidePronunciationRow.bind()` inserts a per-native-visual-row Hangul
`ReadingView` only when `AppleInterleavedReadingPolicy.plan` can establish
complete source-to-sound ownership and measured Flexbox row geometry. If the
plan is `null`, it adds the **full selected Hangul line** after the final
Japanese source cell. That complete TextView can itself wrap: a sequence of
Japanese rows followed by Hangul rows is an executable source outcome.

The old #234 video shows this shape around 45–60 seconds, but contains no
matching compiled-source holder tree, Flex row metric, raw-source phonetic
span or `fallbackGate`. It is not evidence the current candidate ran that
exact fallback path. Native source Flex rows and internal native TextView
lines are different coordinate spaces; multiple internally wrapped children
remain unsupported without real Android measurement.

## Dangerous hypothesis rejected during independent D review

An initial D WIP `2ab4787` attempted to infer new Kana sound anchors from
globally unique substrings of the selected full Korean pronunciation. A
source exact Kana run such as `の` is easy to transcribe, but **a matching
Hangul substring does not prove which Japanese source run owns it**.

| Japanese source (separate Flex rows) | Selected Hangul | False assignment in rejected WIP |
|---|---|---|
| `問` / `う` / `歌` | `토 우타` | The unique `우` belongs to `歌`'s `우타`; WIP wrongly assigns it to `う`, yielding `토 / 우 / 타` |
| `愛` / `の` / `野原` | `아이 노하라` (provider omits the particle) | `の` can steal `노` from `野原`; even restricting to the stable-looking particle `の` is insufficient |
| `愛` / `ﾊ` / `花` | `아이와하나` | A halfwidth `ﾊ` bypasses a fullwidth-only particle guard and falsely receives `하` |
| `あ☆` / `い` | `아 이` | The WIP `plan()` accepted derived spans while `hasPotentialRowProjection()` still rejected the separator; existing source-only remeasure would be skipped |

The successful-derivation fixtures and all new auto-anchor production code
were **removed**. `AppleInterleavedReadingPolicy.kt` was restored exactly to
its `7495884` baseline. Its tests additionally pin the newly discovered
fail-closed examples so future D work cannot accidentally reintroduce the
false sound split. The rejected WIP is retained in git history as transparent
review evidence, not the final design. The review also flagged repeated
substring-search costs in long malformed lines. Neither phonetic substring
uniqueness nor native word timestamps can authenticate missing source-indexed
syllable ownership.

The renderer therefore retains strict trusted provider source token / exact
all-Kana / already-proven isolated Han gap gates; an unprovable multi-row
Kanji sound is **not** split. This preserves C's no-migrating-syllable rule.

## Deterministic D diagnostic gap repaired in source

The existing bounded `linewide_fallback_geometry` diagnosis ran only after
fresh `addView` succeeded at the bottom of `bind()`. But a grouped reading
inserted before native layout settled can later satisfy the `canReuse` path.
That branch returns **before the previous diagnostic statement**. Thus the
initial `geometryPending=1` / `fallbackGate=1` observation could remain the
only one, even once native Flexbox showed two or more final source rows.

The new source-only probe path:

1. Factors the unchanged `linewide_fallback_geometry` body into one
   `recordCommittedFallbackGeometry` routine, called after **successful
   compatible reuse** and after **successful fresh insertion**. Failed
   insertions/rollbacks do not report a committed reading.
2. Confirms the selected branch commits a single line-wide fallback:
   no verified Flex interleaving and no installed internal-soft-wrap overlay.
   A failed attempted inline-overlay installation is still classified as a
   line-wide fallback committed to the holder. Actual on-screen visibility
   is not established by the insertion event alone.
3. Stores a small source-only signature per weakly owned `ReadingView`:
   Flex width, content width, source cell widths, text sizes, measured row
   membership, typeface identities, **`geometryPending`, source cell heights,
   native word widths, inner `TextView.Layout.lineCount` and bounded sampled
   line-end offsets**. An unchanged holder rebind performs no repeated
   expensive observation; a `requestLayout` pending→settled transition is
   captured even if every measured rectangle remains identical. To avoid
   iterating all lines of a 4,000-line TextView at each holder bind, at most
   three first/middle/last line ends for each of the first 64 words are
   inspected. The signature records when that sample is truncated; it is
   a diagnostic trigger rather than proof that all omitted offsets are stable.
4. Reuses the existing bounded log events and numeric privacy allowlist.
   It does not record Japanese/Hangul text, song names/IDs, object identities,
   raw timings, credentials or URLs. Existing native Flex source geometry
   invalidation logic and host layout are untouched.

`AppleLineWidePronunciationRowPolicyTest.kt` adds a source-only regression
for the provisional→settled signature, unchanged rebind dedup, Flex row
regrouping, same-size typeface replacement, internal Layout line growth,
source height change and inline overlay ownership. It is **authored but
unexecuted** under the final-only build/test restriction. No same-build
probe has yet been captured.

## Remaining D acceptance and related risks

- Capture one matching-build long-row NPatch reproduction with
  `linewide_fallback_geometry` (`fallbackGate`, `sourcePhoneticSpans`,
  `verifiedProjection`, `flexRows`, native wrapping),
  `linewide_multiwrap_geometry`, `linewide_visual_rows_interleaved`, and
  `linewide_measured_geometry` (reading lines/ink and source vertical span).
  Correlate counts with actual same-build screenshots of source/reading rows.
- If `fallbackGate=7` is confirmed with missing source-exact phonetic spans,
  the correct next action is obtain authenticated source-indexed phonetic
  alignment from the selected provider—not distribute Korean syllables by
  equal width, length or globally matching Kana substrings.
- If `fallbackGate=3/4/8`, isolate real native Flex vs inner TextView line
  geometry, measured source spans and whether any row crossed a single
  unverified Kanji pronunciation; only then choose a safe layout change.
- Recheck fallback source font/width change and RecyclerView recycling under
  the exact Apple Music 6.5.3 APK before concluding reused overlays are
  correct. The added probe does not reflow, repaint or repair visual rows.
- E's gradient mask/clipping remains separate. A line can be correctly
  interleaved but still paint clipped Hangul/Japanese due to the host shader.
- Existing source-only Kana-word anchor inference in the separate native
  projector has a similarly delicate provenance assumption and merits a
  dedicated C/A re-audit before release; D did not silently change it.

**Status:** D's causal mechanism and a source-level diagnostic blind spot
have been reviewed; the diagnostic candidate is committed as unbuilt WIP.
**D visual correctness is NOT closed.** No tests/Gradle/CI/APK/device checks
were run in this turn, by instruction. Source-only reasoning must not be
reported as a confirmed fix of the user's recorded frames.

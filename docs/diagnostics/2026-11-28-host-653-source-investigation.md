# Apple Music 6.5.3 source-only host investigation (2026-11-28)

## Verification boundary

This note records **read-only APK/XML evidence, source-level findings, and
unexecuted regression source**. No new Gradle, CI, APK, app installation,
matching-build Android screenshot or runtime trace was produced here.
The user's November 24 video and November 25 logs predate the PR #22 source
`e7d9743226458f0368adbcf5ebeb00e67453ce76`; they cannot establish how
that candidate behaves on the Galaxy Buddy3.

Inputs:

- Library original `apple-music-6-5-3_6.5.3_APKPure.apk`, SHA-256
  `398631dfc1536cd47d22df180e66eabd6b2b4d7f3f33617c7313ea8b301f8878`.
- `npatch-diagnostics-com.apple.android.music-20261125-082446.zip`, SHA-256
  `5b71e6529316c925fd72982979215c0663cc73f0e2ebb2b1187a993ae51248e6`.
- User's `1000034205.mp4`, observed at ~33, 60, 82, 88 and 130 s.
- Existing PR #22 exact source commit `e7d9743226458f0368adbcf5ebeb00e67453ce76`.

## Verified host XML structure

Direct parsing of Android binary XML inside the **actual 6.5.3 APK**:

| Binary APK entry | Observed contract | Consequence |
|---|---|---|
| `res/layout/lyrics_line_karaoke.xml` | `ConstraintLayout` root, `clipChildren=false`, `clipToPadding=false` | Static XML does **not** establish the root as the source of glyph crop; animated/runtime clip and ancestor Canvas clip remain unknown. |
| Same | The Japanese and translation sections use **separate** `FullWidthAlphaGradientFlexboxLayout` nodes; both declare `flexWrap=1`, `clipChildren=false`, `clipToPadding=false` | Extra `ReadingView` children change the native source Flexbox child order, wrapping and potential alpha/gradient path. The translation container is a different coordinate space. |
| `res/layout/lyrics_word_karaoke.xml` | `CustomTextView`, `singleLine=true`, `layout_width=wrap_content`, `layout_height=wrap_content` | The **default** Japanese word is one native TextView line. Multi-line internal TextViews still need runtime measurement (runtime code may alter the XML defaults); do not infer every 4+4 screenshot was caused by internal wraps. |
| `res/layout/lyrics_word_pronunciation.xml` | `CustomTextView`, `singleLine=true` | The host normally treats native pronunciation as individual word cells, not one synthetic line-wide clock. |
| `res/layout/lyrics_pronunciation_vertical_group.xml` | Vertical `LinearLayout`, `clipChildren=false`, `clipToPadding=false` | The host can also group native pronunciation vertically; inspect actual holder type before assuming all word children occupy a single Flexbox row. |
| `res/layout/lyrics_translation_line_karaoke.xml` | `CustomTextView`, `layout_wrapBefore=true` | A new translation child can force its own Flex row; treat meaning geometry independently from source. |

**Important distinction:** XML describes inflation defaults, not every
`ViewGroup` during an active karaoke frame. Source clip/alpha shader and
interleaved overlay ownership require same-build Android measurements.

### Host renderer bytecode cross-check

The APK's `classes2.dex` contains
`com.apple.android.music.common.views.FullWidthAlphaGradientFlexboxLayout`
extending `com.google.android.flexbox.FlexboxLayout`. Its actual
`dispatchDraw(Canvas)` invokes `Canvas.saveLayer`, native child
`dispatchDraw`, builds a `LinearGradient` via `Paint.setShader`, paints a
`Rect` with `Canvas.drawRect`, and calls `Canvas.restoreToCount`.
Its adjacent `w` method inspects `FlexboxLayout.getFlexLines()` while building
the masking data stored in two `SparseArray` fields; `getAllMasks()` exposes
them. Thus **the host actively computes masks from Flex lines** — the
`clipChildren=false` XML setting is not sufficient to bypass its shader.

The module currently adds `ReadingView` as a real child of this same
Flexbox, changing the input to the host's mask/line calculation even if
the view later sets alpha to zero to let its holder-level overlay draw.
This is a code-confirmed *interference mechanism*, not yet proof that the
recorded half-white Japanese source glyph used a particular wrong mask.
Any change that moves reading measurement out of the native hierarchy must
still preserve the host's line spacing, scrolling and hit areas.

Subsequent read-only `classes2.dex` decoding confirmed the nested mask type
`FullWidthAlphaGradientFlexboxLayout$a`: it stores a mutable drawing `Rect`
in field `e`, a `Paint` using `PorterDuff.Mode.DST_IN` in field `f`, and
gradient color/position arrays in `g`/`h`. The parent `getAllMasks()` returns
`List` entries of that mask type; the parent `dispatchDraw` uses the `Rect`
in `Canvas.drawRect`. The `LinearGradient` coordinates share the same y value,
so the shader fades horizontally. This justifies a narrowly bounded,
read-only intersection probe against native glyph ink; it does **not** prove
an old screenshot's height-wise bright seam was produced by that mask.

## Visible old-build video facts (not current-build verification)

| Time | Observed | Causation still not established |
|---|---|---|
| ~33 s | Several Japanese/reading pairs, including a short pronunciation cell split into a distant same-row fragment | Whether native syllable selection or wrapping placed the extra fragment |
| ~45 s | During visible playback controls near the start of the same song, the long source displays several Japanese rows first and then grouped Hangul rows | This persists beyond one in-between animation frame, but no holder tree or source-to-sound spans were recorded |
| ~60 s | Four Japanese display rows followed by four separate Hangul rows, then Korean meaning | Exactly one logical host holder versus several holders; why `AppleInterleavedReadingPolicy.plan` rejected row proof on this build |
| ~82 s | Hangul `ㄴ` appears as an isolated trailing consonant following a reading, with another Hangul row below | Whether the selected old-build phonetic payload already contained `ㄴ` or a renderer boundary introduced it |
| ~88 s | Different Japanese lines and Hangul appear as pairs, with sizeable gaps between syllable groups | Actual word-level paint provenance; silent video cannot identify Exo timing |
| ~130 s | Japanese text has a partial bright edge while multiple original/reading groups are visible | Native shader mask versus font overhang versus intervening overlay |

## Source-level diagnosis, changes, and limits

### 1. Complete pronunciation data is not complete visual-row proof

`AppleLineWidePronunciationRow.bind()` calls
`AppleInterleavedReadingPolicy.plan()`. Without source-exact phonetic spans,
unambiguous kana conversion, or an isolated residual Kanji proof, that call
returns null. The fallback then inserts **one whole full-width Hangul row after
the last Japanese source child**; this is an executable route to the reported
four-original/four-reading grouping. It is independent of internal soft wraps.

The old video shows this same long-line grouping both with playback controls
visible (~45 s) and later in the lyrics view (~60 s), strengthening the
observation that it is a persistent fallback layout rather than a solitary
draw-frame glitch. The original includes repeated Kanji words and mixed
Kana/Kanji segments: independently verified source↔sound boundaries matter;
allocating its full Hangul reading to visual rows by character count would
recreate the previously reported syllable migration. Whether the particular
old-build holder actually took this fallback remains contingent on its
unavailable `fallbackGate`, `sourcePhoneticSpans`, `flexRows`, and native
`TextView.Layout` measurements. Do not manufacture a row split from screenshots.

The initial source policy recovered **only one** unknown Kanji sound gap, even
when two or more *different, exact, uniquely located kana anchors* isolated
separate unknown Kanji gaps, each on its own measured Flexbox row. This
needlessly rejected otherwise source-proven physical row placements.

Source-only continuation:

- Add a regression for `愛の恋に夢` with exact `の`/`に` anchors and five measured
  rows; each independently isolated residual should keep its own Hangul row.
- Permit multiple **individually anchored** Han gaps, preserving full-line
  Hangul reconstruction and per-gap one-physical-row proof. The gap is only a
  visual-row proof; it does **not** create native per-word clock intervals.
- Keep a repeated-anchor rejection (`愛の恋の夢`) and a Han gap crossing two
  measured Flex rows (`愛恋の夢`). An unknown multi-row sound is still unsplit.

Status: tests authored and source edited; **not run** under final-only build
restriction. No successful device placement is claimed.

### 2. Multi-child TextView internal lines remain unsupported

The only internal-soft-wrap overlay path requires exactly **one** native
source child and exactly **one** native `TextView`; `AppleInterleavedReadingPolicy`
refuses any earlier wrapped child. For multiple mixed native children, exact
`TextView.Layout` offsets, painted-baseline transforms and source row proof
must be obtained before adding gaps or painting between native lines. Do not
remove this safety gate based solely on the XML `singleLine=true` default.

### 2a. Row placement proof is distinct from word-clock proof

The timed painter has a **separate, source-confirmed 1:1 limitation**:
`AppleTimedPronunciationHighlightPolicy.units()` attempts to join exact
Japanese source spans, the chosen Hangul sound and Apple's native timed
words. It only emits `sourceWordIndex >= 0` for a reading unit when that
boundary is independently established. If no such unit survives, it may
return **one `isWholeLine=true` unit** spanning the real line window (or the
first-to-last fully covering native word windows). Its `sourceWordIndex=-1`
explicitly says it does not know the matching Japanese word. In
`ReadingView.syncTimedHighlight()`, that coarse unit uses the fraction of
the **whole line** to sweep Hangul; it does not sample each native word's
highlight. A well-positioned Hangul row can therefore still visibly lead
or lag native Japanese karaoke when their actual word timings are uneven.

The existing policy regressions already codify both sides:

- Exact source+sound tokens with individually valid native word clocks yield
  separate, real word intervals (`verified phonetic morphemes keep their
  exact original Apple word windows`).
- Without verified mapping, the fallback retains one original line window,
  **not** guessed syllable intervals (`noVerifiedSourcePhoneticsMeansOneHonestLineWindowNotGuessedSyllables`).
- With **partial** anchors, only the independently matched syllables receive
  native word clocks; the unknown middle reading stays untimed, even if the
  line bounds are known (`unknownReadingBetweenVerifiedAnchorsRemainsUnanimatedEvenWithLineWindow`).

This is not a regression introduced by the new multi-gap **visual-row**
recovery: the recovered gap never claims a word clock. Nor is the correct
fix to distribute an unknown Kanji sound across nearby word timestamps by
character count. Reaching the user's *every native word exactly matches its
Hangul reading* requirement needs source-exact phonetic segmentation from
the selected reading provider, an exact match to the actual native text,
and a verified join to each Apple timed word. Where a morpheme genuinely
crosses two native cells, its single combined sound/clock must be declared
as such; inventing a per-syllable split would silently mislead the display.
The same-build trace must classify separately **row projection**, **sound
coverage** and **timing coverage** before any all-fixed claim.

Source-only continuation adds an **independent, bounded timing-coverage
classification** after a line-wide reading has actually bound to a holder.
For each repeated karaoke occurrence, it inspects the selected Hangul
syllables' *existing* timing units without changing any paint/clock/row
decision. `linewide_timing_coverage` transports only:

| Numeric field | Meaning |
|---|---|
| `sourceCells`, `visualRows` | Measured Japanese source children and actually inserted Hangul reading views in this holder |
| `timingVariants`, `timingSyllables` | Number of retained repeated-chorus timing maps and total composed Hangul syllables |
| `timingWordMin` | Fewest syllables uniquely owned by a specific Apple native word across all occurrences |
| `timingGroupMax` | Largest count timed by a verified *shared* group clock; not falsely labeled 1:1 native-word coverage |
| `timingCoarseVariants` | Occurrences that still rely on a whole-line time sweep |
| `timingMissingMax` | Largest count of syllables with no valid clock or multiple competing clock owners |

The source regression cases cover exact, grouped, coarse, missing and
ambiguous clock ownership. The diagnostic privacy regression checks that
the original Japanese, Korean text, song ID and credentials are all
discarded. **These new tests and code have not been executed** because the
user's consolidated final-build restriction is still in force. The
metrics classify the model's *claims*, not native per-pixel alpha accuracy;
neither a positive word count nor a green unit test substitutes for one
matching-build device comparison against Apple's actual source words.
The new timing and scroll-owner events are debug-only and use bounded sampling;
the main playback and render decisions are unchanged in release builds.

### 3. Gradient/clip ownership is not yet proved

`ReadingView` remains a child of the host's native source gradient Flexbox,
while `AppleHangulReadingForeground` paints into the outer holder overlay.
The holder-level painter clips to the holder, which cannot expand an already
restricted inherited Canvas clip. XML-level `clipChildren=false` does not
settle Canvas/render-node/native-shader and typography interactions.

Required runtime evidence from a matching build: `fallbackGate`,
`linewide_timing_coverage`,
`linewide_multiwrap_geometry`, `linewide_alpha_path`, `linewide_paint_clip`,
`linewide_source_ink_geometry`, `meaning_paint_clip`, and matching song/revision
plus accepted Exo clock, without logging lyric text.

Source-only instrumentation now adds `linewide_host_gradient_mask`, considered
after a holder overlay draw and posted to the UI thread for **multi-row or
unproven multi-cell geometry only**. Ordinary initial single-row geometry does
not exhaust a foreground's one-shot budget: its cheap shape gate rechecks only
after the host width/height, child count, first/last child bounds or reading
line count changes. It then samples the native TextView line count live rather
than relying on an obsolete constructor-time measurement. This preserves the sparse
process-lifetime sample checkpoints for the long wrapped lyrics that prompted
this investigation instead of spending them on unrelated one-row songs. It
reads the **actual host** `getFlexLines()` and `getAllMasks()` where available,
and reports the host's Flex rows, native-only measured rows, inserted reading
children, the reading's internal Layout lines, the greatest source TextView's
internal Layout lines, and mask-entry count. Its privacy transport allowlists
only those numeric fields. Comparing
the host Flex-row and native-only-row counts can reveal a changed mask input,
but the returned mask-entry count is **not** a per-glyph clipping verdict.
No probe output has been observed yet and the new diagnostic tests are unrun.
The foreground also distinguishes a queued mask observation from an accepted
one: if a RecyclerView holder changes owner or detaches before the posted
sample executes, the abandoned queue is released and the same wrapped shape
can be retried. This prevents an invalidated holder from silently consuming
the only evidence attempt, while successful samples remain one-shot.

The meaning-focus playback-clock closure was also traced from the holder bind:
each pulse calls the same `appleLyricsCurrentPlaybackPositionMs()` provider.
Although `refreshVisibleGroups` obtains it through the first live pulse, there
is no source evidence of a per-holder clock split, so that path was left intact.

The meaning cell bind also has a bounded delayed-retry path: a missing source
context, mismatched native Japanese cells, absent native meaning cells, or an
incomplete meaning may retry at 24, 96 and 220 ms (three retries) while the
same holder generation remains current. That retry chain stops thereafter;
subsequent host binds/getters can still recover the painter, so its mere
presence does **not** prove the reported intermittent missing focus. In a
matching-build trace, distinguish `translation_context_missing`,
`translation_source_mismatch`, `translation_cell_missing` and
`translation_cells_incomplete` with `retry=3` from a complete painter whose
native active/timed row could not be uniquely verified. An unbounded retry
loop would worsen the reported UI jank and is not justified by the old video.

The scroll snapshot owner has another important **conditional** failure
path. `clearSnapshot()` advances an adapter visit. On a later presentation,
`bindPresentedViewport()` refuses an unknown new adapter if the RecyclerView
still has attached children; it also refuses an adapter belonging to the
previous visit. The subsequent `OnLayoutChangeListener` only calls
`captureAppleLyricsScrollSnapshot()`, which checks `ownsViewport()` and does
not itself claim a new adapter. Thus, **if** the native presentation does not
invoke another verified viewport bind after replacing its old children, this
snapshot-restore path remains unowned. The policy's refusal is intentional:
adopting outgoing rows would restore the wrong song. This is a source-traceable
recovery gap, **not proof of the separate native automatic-follow failure**.
Before relaxing it, capture the recycler/adapter generation and the host's
verified current-song row timing across presentation and first settled layout.

In particular, the current layout listener's comment that it will capture
the newly presented viewport is only valid **after** ownership was claimed:
it calls `captureAppleLyricsScrollSnapshot()` but never retries
`bindPresentedViewport()`. Adding an unconditional ownership retry on layout
would be unsafe because a nonempty RecyclerView may still hold outgoing
rows, and a zero-row intermediate adapter is not itself proof of the new
song. No scroll-reacquisition behavior was changed on this evidence alone.

The current listener is a **RecyclerView `OnLayoutChangeListener`**, not a
child-attachment observer: replacing visible children while the RecyclerView
retains the same bounds is not guaranteed to invoke this listener at all.
Even if it does run, it still cannot claim ownership. This distinguishes
"no later callback" from "later callback saw rows but capture refused".

Source-only continuation now preserves the existing conservative ownership
decisions while making them observable as numeric, privacy-filtered events:

| Stage | Fields | Interpretation |
|---|---|---|
| `scroll_viewport_owner_bind` | `ownerDecision=0`, `attachedRows=N` | Presentation's adapter was admitted for this visit |
| Same | `ownerDecision=1`, `attachedRows=N` | The adapter still belongs to a prior song/visit |
| Same | `ownerDecision=2`, `attachedRows=N` | An unknown adapter has attached rows, potentially outgoing; admission is deferred |
| `scroll_viewport_unowned_layout` | `attachedRows=N` | A later RecyclerView layout callback observed no established snapshot owner |

The state-policy test covers a previously seen adapter, a populated
unrecognized adapter, and a later empty accepted adapter without relaxing
any guard. A separate privacy test rejects the raw song/adapter/text
fields. These tests are written but **unrun**, and neither event proves
Apple's native *automatic-follow* failed; follow has its own
`native_follow_dispatch_unconfirmed` observation.

### 4. Official track still needs materialization proof

Source already requests and selects `ja-Hang`/`ja-Kore` under a shared policy,
but an advertised script tag does not prove that `nativeTextLines` or
`nativeWordLines` was actually populated. Observe the setter result and
subsequent native getters for the same song/model revision on-device.

### 5. Defense in depth for old or malformed Korean readings

`RomanizationPolicy.isHangulPronunciation()` correctly rejects standalone
Hangul jamo (including `ㄴ`). The **current** native selection pipeline also
calls `RomanizationPolicy.sanitizeSupplement()` before choosing an official,
online, or user reading. That sanitizer already composes certain Japanese
`ん` cases when the exact source warrants it, or rejects the bad value.
Therefore the old video's isolated `ㄴ` is **not evidence that the current
selection pipeline still accepts it**. The remaining exposed policy boundary
was that a direct or retained malformed pronunciation passed to
`ApplePronunciationPolicy.presentationMode()` would be classified as
`LEGACY_LATIN` when its official flag was false, and `OFFICIAL` when true.
Its legacy distributor could then assign syllables by word weights.

Source-only continuation:

- Treat standalone Hangul jamo as malformed, not as legacy Latin.
- Apply this rejection before the official-timed flag; a clock does not
  validate malformed glyphs.
- Disallow such text in `displaySegments()` even if called independently.
- Return an empty native pronunciation vector for a malformed selected line
  and retire an obsolete line-wide record; the line must receive a new valid
  reading from its normal provider/selection path, not an invented split.
- Refuse a retained malformed payload at `ReadingView` holder bind as well,
  even when its song, revision and source priority still match.
- Preserve ordinary Latin romanization unchanged.

Status: corresponding policy regression authored and implementation edited;
**not run**. The fail-closed fallback may temporarily show no reading until
a valid one becomes available, which is a remaining user-acceptance issue.

## Integration acceptance ledger (all items remain unverified on device)

| User-visible contract | Source status after this batch | Required final evidence |
|---|---|---|
| Japanese original remains complete, legible and native-timed | Original native word renderer retained; its active gradient mask reads the modified Flex hierarchy | Compare native source ink/alpha/clip metrics and pixel frames before/after injected rows |
| Hangul immediately below each Japanese **visual** row | Separately anchored Han gaps can now each own their measured single Flex row; multi-child internal TextView wraps remain unsupported | `fallbackGate` and flex/inner-Layout metrics for the four-plus-four frame |
| Correct, fully composed Korean phonetics | Source-aware sanitation already exists; added direct/old-holder jamo rejection; no guessed residual per-word timing | Match selected reading and source span to same song/revision; repeat `ㄴ` video segment |
| Original and reading karaoke highlights in sync | **Not yet guaranteed:** proven tokens share exact native word windows, but unproved readings use a coarse whole-line sweep or remain partially untimed | Source↔sound↔native-word coverage, Exo position, actual word windows and reading paint alpha across play/pause/seek |
| Meaning belongs below its source and only active meaning glows | Existing translation owner guards audited, no new source-proven defect discovered here | Same-frame native source focus versus translation ownership, including blank meaning |
| Seek, tap, automatic follow and manual scrolling | Existing clock, RecyclerView and restore guards reviewed; no evidence-backed code change | Forward/back seeks, identical repeated chorus, user drag and active-set overlap |
| Rotation, font/width changes, recycled holders and stale cache | Measured source rebind gates already present; malformed retained payload newly rejected | Holder generation and geometry trace across lifecycle and source revision changes |
| Smooth frame rate and NPatch Local compatibility | No codepath profiling or performance benchmark in this source-only batch | Frame timings, CPU, GC and rootless installation on the specified device |

### Reported A–K failures: evidence and next acceptance boundary

The severity below ranks **the user's impact if the symptom persists**, not
the certainty of its cause. No row here is a same-build confirmed fix.

| ID / impact | Symptom and current source evidence | Proof still missing / safe decision |
|---|---|---|
| **A / Critical** | Native and Hangul bright regions differ, or a nonplaying reading glows. A complete one-line pronunciation does not imply a verified timed-word map: `isWholeLine` may sweep independently. | Correlate `linewide_timing_coverage` with native source opacity/word windows and actual reading paint across play, pause and seek. Only exact source+sound+clock joins can justify 1:1. |
| **B / High** | Some active Korean meanings remain dim. The meaning painter requires verified holder generation, source-cell match, translation-cell completeness and current song/revision; a finite retry may end before host settle. | Classify `translation_context_missing`, `translation_source_mismatch`, `translation_cell_missing`, `translation_cells_incomplete`, plus focus choice and 24/96/220-ms retry outcomes on the problematic sections. No infinite retry. |
| **C / Critical** | A reading syllable migrates from `溺れ` to the following `死にそう` (e.g. `레시니소`). The earlier proportional splitter was rejected; the existing exact-spans projector deliberately refuses unproven cross-word sound. | Confirm native word boundaries, chosen provider Hangul and exact source span at that frame. Never allocate a Kanji sound by source character ratio. |
| **D / Critical** | Several Japanese visual rows are followed by one group of wrapped Hangul rather than each row's own reading. The source `rows == null` fallback creates exactly this layout; independently isolated Han gaps can now recover additional proved rows. | Capture `fallbackGate`, Flex rows versus internal TextView lines, source spans and actual committed reading rows on the same candidate. Multiple internally wrapped native children remain unsupported. |
| **E / Critical** | Original or Hangul glyphs are cropped, have a thin white separator or show a delayed lower half. Apple's real source Flexbox uses a layered gradient mask computed from live Flex lines, and injected reading children can alter its input. | Compare host mask, native ink overhang, Canvas clip and row bounds during the same animation. The mask entry count by itself does not prove cropping. |
| **F / High** | Translation is cropped or doubled. The host translation Flexbox is a distinct gradient area; the module's meaning foreground can replace its paint only for a verified live holder. | Capture `meaning_paint_clip`, foreground readiness, original TextView alpha and recycled-holder generation before changing layer ownership. |
| **G / High** | Seek/tap temporarily leaves original or reading highlight stale. The reading pulse has explicit seek/holder/variant guards; their existence does not establish that Apple's native clock and the overlay updated in the same frame. | Replay forward/back clicks, rapid repeated clicks and pause/resume with accepted Exo time, active variant and ownership. |
| **H / Critical** | Reading time drifts, or a previous line remains painted after the next line begins. Native word clocks and the reading pulse can represent different proof granularities; the translation pulse shares a current clock provider but has its own bind generation. | Determine whether the mismatch is coarse timing, stale song/row ownership or actual clock sampling from a same-build event sequence. No global time-offset fudge. |
| **I / High** | Lyrics view reportedly drops frames. Meaning refresh has one presentation-scoped runnable; native masks, text reflow, overlay drawing, and holder churn remain candidate costs. | Record real frame deadlines/GC and relevant call duration on device. Debug probes are bounded and cannot be treated as performance benchmarks. |
| **J / High** | Native lyrics sometimes do not automatically follow the active row. `native_follow_dispatch_unconfirmed` can distinguish invoked native scrolling from a visible target; snapshot ownership has a separate conditional dead end, now numerically traceable. | Test automatic follow **separately** from restoring a prior scroll snapshot; preserve user-drag suppression and check the real native focus row. |
| **K / Medium** | Meaning highlight flashes. A foreground may be retired on an invalid bind/revision, then rebound; incomplete meaning cells also defer installation, but neither path is proven causal from the old capture. | Compare foreground-ready, native TextView alpha, meaning focus and content revision over consecutive frames without adding per-row timers. |

**Cross-cutting rule:** for every A–K reproduction, the song/revision and
holder generation must agree, but those identities are checked locally and
must **not** be exported as plain lyric text, song IDs or credentials in the
rootless diagnostics. Existing pre-candidate video frames are baseline
symptoms only. A Gradle-green candidate alone cannot close any row.

### Final-only verification gate

1. Reconcile this ledger with the previous full integration test matrix and
   finish source review; do not convert an unknown host behavior into a
   fabricated implementation assumption.
2. One integrated Android unit/instrumentation/Gradle build, with the new
   regressions and existing suite; inspect the full output, not only exit code.
3. One NPatch Local install/test candidate for Apple Music **6.5.3** and a
   matching-build trace/capture at the exact problematic video moments.
4. If the device exposes a still-unknown host mask, inner-TextView wrap or
   clock-provenance defect, classify it from that evidence and correct it
   before claiming end-to-end resolution; a CI green alone is insufficient.

For the native follow failure, an existing bounded
`native_follow_dispatch_unconfirmed` event distinguishes a successfully
invoked reflected scroll method from a row that actually appeared onscreen.
The current policy intentionally does not keep chasing an unconfirmed target
within the same active-row ownership. A single event is a candidate failure
mechanism, **not proof** that this is what the older video exhibits; wait for
the same-build trace before relaxing the user-drag/seek safety gates.

## B: Intermittent Korean meaning focus — source-only follow-up

The existing pipeline checks a real holder's song/revision, adapter identity,
Japanese source cells, complete native translation fragments and painter
generation before illuminating any Korean text. Those checks are deliberate:
relaxing a missing check can brighten a repeated chorus or a recycled old row.
The older video establishes that B was visible on its **older artifact**, not
which present-day check failed on the current source candidate.

### Code-demonstrated no-recovery route

1. `AppleNativeTranslationHighlight.bind` previously retried a missing native
   context/text cell only at **24 ms, 96 ms, 220 ms** after the initial attempt.
   If the native translation Flexbox completed later without another adapter
   bind, no `Pulse` was installed and the existing 100-ms shared refresh only
   iterated already installed pulses. It could never create the missing one.
2. `AppleNativePronunciationLayoutRecheck` observes source layout changes but
   explicitly calls `bindLineWidePronunciation(..., retry = 3)`, which **skips**
   the translation binder. Thus its layout recovery did not close the gap.
3. The same bind code checks `root.isAttachedToWindow` before executing each
   delayed retry. A detached/re-attached holder could miss a scheduled chance
   during RecyclerView churn; native bind callbacks are not guaranteed to run
   again on an unchanged reattachment.
4. `AppleTranslationFocusPolicy` deliberately leaves ambiguous or unowned
   painters dim, but the old UI trace recorded only active/inactive painting,
   not a privacy-safe reason for *no selected painter*.

The B source candidate adds a **generation-scoped, event-triggered** watch only
for failed native meaning binds: when the holder first attaches, the native
translation layout/text changes, or its Japanese source-cell proof changes,
it can call the existing binder again.
The watch is armed **only** when the getter already provided a current meaning
context with a real adapter/position, or when a context is pending but a
nonempty, visible `lyrics_translation_line` host cell plus readable Japanese
source and exact adapter/position establish a real candidate. A normal blank
translation row does **not** register a global-layout observer. This gate was
added after independent source review found a possible UI-thread observer
accumulation on ordinary untranslated rows.
It has at most four extra bind attempts and 48 layout observations per holder
generation. Detached watches sleep, successful binds remove the listener, and
new native binds cancel it immediately. Repeated attachment while a rebind is
already posted does not spend another attempt. Cached unresolved-focus trace
states also reset when an owner loses all attached painters. The existing exact adapter/source/
song/revision/complete-translation checks remain authoritative. There is no
time guess, alternate clock or per-frame polling timer.

For missed focus despite an installed painter, `meaning_focus_unresolved`
emits a bounded transition-only, content-free event with `ownerDecision`:

| Code | Classification |
|---|---|
| 1 | Player clock missing |
| 2 | No source window contains the sampled clock |
| 3 | Timed row exists but lacks a known native adapter position |
| 4 | Independently verified native current row is not a meaning candidate |
| 5 | Native active set has an unverified sibling, so no guessed focus |
| 6 | Multiple candidates share an ambiguous time window |
| 7 | Candidate exists, but its painter lost verified ownership |
| 8 | Other unresolved selection case |

`meaning_late_rebind_pending` and `meaning_late_rebind_bound` distinguish the
late recovery outcome. All new rootless fields are allowlisted numeric counts
or codes, with no source/translation text, song IDs or raw view identities.
Regression **source** now covers a late layout transition, 4-attempt and
48-layout termination, a prefetched holder's attachment, queued-attachment
budget, no-context/no-meaning watch rejection, narrow contextless native-cell
evidence, stale ownership, different focus-failure reasons and rootless
privacy filtering. Android listener registration/removal still requires the
final integration gate.

**Verification state:** the tests were written before production changes but
**were not executed** because the user explicitly reserved Gradle/CI/APK for
the single final integrated gate. Static reasoning proves the old missing
rebind route exists; it does **not** prove this route caused the B frames in
the prior video, or that the new watcher is compatible with every real
Apple 6.5.3 holder. The final gate must log B around 32–37, 38–40, 44–47,
49–64 and 83–90 seconds, inspect listener lifetime/CPU cost, and visually
verify current-only Korean meaning with seek, scroll and holder recycling.

## Build gate

Continue evidence-led source-only work. No further Gradle/CI/APK build until
the root-cause ledger, implementation, regression sources, static review, and
the explicit remaining runtime-only proof checklist have been reconciled.
The already-green #310 CI does not satisfy the real-device acceptance gate.

### B follow-up after final source audit (same no-build phase)

The last independent audit found two more *source-reachable* recovery gaps and a
diagnostic discrepancy. The new candidate adds the following narrowly scoped
changes (none is a device verification):

1. A holder whose initial meaning context is absent registers one lightweight,
   weak-identity getter-wake ticket if its song/revision, adapter owner and
   native position are known. This ticket registers **no** global layout
   listener. Only a later nonblank, clock-verified getter for that same holder
   and occurrence can consume the ticket and wake the already bounded layout
   watcher. The rebound source cells are read from its current root, never a
   captured old View. A new holder binding cancels the ticket; a different
   adapter/position/presentation and a stale root generation cannot wake it.
   Because the getter's thread-local holder context is scoped to native
   `onBind`, the source candidate also weakly remembers an exact native
   line-object identity witnessed during the first scoped getter, including
   its song/revision/source text/native begin/end, adapter occurrence, root and
   generation. A later **unscoped** getter can restore that holder only while
   every witness remains identical and the native line object has never been
   observed for two competing holders/occurrences. Successful restoration
   emits numeric-only `meaning_unscoped_owner_restored`; no text, clock or
   native pointer is exported.
2. The late watch's maximum four retries now count only callbacks that reach
   an attached, still-owned native holder. A callback skipped while detached
   records numeric-only `meaning_late_rebind_skipped` without consuming the
   budget. Normal attach/layout attempts remain bounded to four real rebinds
   and 48 layout observations per watcher.
3. `AppleTranslationFocusMissPolicy` now ranks native-active corroborated
   candidates the same way as `AppleTranslationFocusPolicy`. When a native-
   active row lost paint ownership and a different overlapping meaning began
   later, the reason is 7, not the misleading generic reason 8.

**Remaining limitation:** Apple's translation getter outside the scoped native
`onBind` callback may lack a holder and adapter occurrence altogether. The
weak, exact-native-object provenance above recovers only the subset whose
JavaCPP wrapper identity survives across both getter calls; wrappers can be
recreated, in which case an unscoped getter remains unowned. It is never
assigned to a visible meaning merely because the text and clock match.
Likewise an entirely absent getter callback cannot trigger this event-based
wake. The same-build device gate must measure how often these conditions occur
before B is considered resolved.

Pure regression sources were extended for getter identity/revision mismatches,
exact native-line provenance, ambiguous duplicate line objects,
queued versus executed attempts, the four detached skips, overlapping native-
active focus misses, and numeric-only wake/skip telemetry. Gradle, CI, APK,
Android callback instrumentation and device playback remain **unexecuted**.

## A-only continuation — native word versus Hangul clock ownership (source candidate)

An additional read of `AppleTimedPronunciationHighlightPolicy.units` and
`AppleReadingKaraokeStyle.updateDrawState` exposed two concrete **source-level**
ownership failures. None has yet been reproduced on a matching APK:

1. When a selected Hangul line has no persisted phonetic spans, the old timing
   policy admits all-Kana source words **only if the entire original line** can
   be transcribed as Kana. In a mixed source such as
   `みそ | の | 中から` → `미소노 나카카라`, it instead falls back to a
   single coarse `500..2000`-ms line sweep, even though Apple independently
   provides the unambiguous `みそ` (`500..900`) and `の` (`1000..1150`)
   clocks. This loses valid word-level ownership and can brighten the whole
   Hangul reading at the wrong point in the Japanese word animation.
2. Before the measured Hangul word/glyph geometry is available (including a
   holder rebind), `AppleReadingKaraokeStyle` used the **same intermediate
   progress fraction** to brighten every glyph of a verified word. A shared
   word clock does not establish a pixel-level per-glyph sweep without actual
   Layout widths. A completed word, conversely, must remain bright through a
   real native inter-word rest.
3. When **any** provider phonetic span exists, `units()` exclusively uses the
   span path. It previously skipped independent Kana reconstruction entirely.
   Thus `愛 | の | 恋` → `아이노코이` with a verified `愛` → `아이`
   span can lose the otherwise knowable `の` (`노`) word clock. This is
   especially relevant to `PARTIAL_SOURCE_ANCHORED` provider responses.

The partial-span route is source-reachable: the native pronunciation hook
retrieves a complete sound-matched mapping or the separate
`soundMatchedPartialPronunciationSpans()` result, attempts the native
`projectForNativeKaraoke()`/word presentation, and passes those same spans to
`rememberLineWideApplePronunciation()` when native word rendering is not
provable. The line-wide bind then calls `AppleTimedPronunciationHighlightPolicy`
with those spans and the original Apple word timestamps. This is a verified
call-chain inspection, **not** proof that a particular user video entered it.

The A-only source candidate (see
`docs/superpowers/plans/2026-11-28-apple-native-reading-highlight-parity.md`)
implements two narrow corrections:

- The mixed Kanji/Kana fallback may keep only independently transcribed
  Kana native words with their original begin/end values, provided the **full
  native word vector reproduces the complete normalized source content**, each
  selected Hangul sound has an unambiguous ordered position, every unknown
  source gap has a corresponding nonempty Hangul gap and no native boundary
  splits a voicing mark, small Kana digraph, nasal, long vowel or contextual
  small-tsu coda. All-Kana lines retain their
  existing stronger full-transcription proof. The remaining Kanji syllables
  get **no fabricated** word clock; a genuine repeated Kana cell can still
  own its separate original interval.
- An unmeasured, otherwise word-timed Hangul glyph remains dim until it has
  a measured sweep width or the authentic native word window is complete.
  The explicit **coarse whole-line** policy remains distinct and unchanged,
  not silently relabeled as exact 1:1.
- Even when some verified source spans exist, safe Kana candidates are merged
  only if they do **not** overlap the verified source or reading intervals,
  and their combined order remains monotonic. Invalid/unlocatable supplied
  spans cannot authorize this recovery. The stronger whole-Kana transcription
  check also remains available when only partial provider spans were sent.
  Context-dependent `は`/`へ` cells
  are excluded from the new literal-only inference even when `하`/`헤`
  happens to appear uniquely in a selected pronunciation.

Focused JUnit sources were added for both positive mixed-source examples,
repeated Kana, duplicate sound ambiguity, omitted source sound, conflicting
particle, missing Apple cell or clock, and split voice/small-Kana boundaries;
a paint-policy test covers unmeasured, measured, completed, coarse and NaN
progress. **Tests have not been run**: no Gradle, CI, APK, or device session
was started under the user's final-only execution gate. `git diff --check`
checks formatting only. The new code's Kotlin compilation and end-to-end
behavior are **unverified**.

The additional partial-span regression sources cover the recovered Kana word
clock, duplicate-token prevention, a false `は` particle reading and ambiguous
repeated Korean sound, plus full-Kana source with incomplete provider spans.
They too are **unexecuted**.

**A remains open:** unverified Kanji readings still use coarse line timing
or stay unowned; grouped sound clocks are not individual native-word proof;
Apple's actual gradient/mask opacity can diverge from the overlay even for
words sharing begin/end timestamps. Playback pause, fast seek, repeated
choruses, native source pixel alpha and NPatch Local frame pacing require
a single matching-build Galaxy Buddy3 device replay. These cannot be
guaranteed from this source edit or the older pre-candidate recording.

## A final-review follow-up — residual sounds and original line lifetime

An independent read-only review of the preceding three source-only WIP
commits found two concrete holes and one overstated paint-hardening effect:

1. **Critical:** The merged verified/provider and literal-Kana anchors
   checked only source/reading interval overlap and order. With source
   `愛|恋|の|夢`, reading `아이노유메`, and only `愛→아이` verified,
   the source interval for `恋` was omitted entirely, yet `の→노`
   could still gain a native clock. The corrective candidate checks the
   presence of matching source and Hangul **gaps between every joined
   anchor and at both line boundaries**. It falls back to only the old
   verified spans when a new join is not provable.
2. **High:** A newly sparse set of native Kana word clocks made
   `activeVariant()` use the first and last **known word** times as the
   entire line lifetime. A `の` clock at 250–300 ms could retire at 300
   while the real Apple lyric continues to 550. The corrective candidate
   keeps an explicit line-occurrence window separate from syllable clock
   ownership. It prefers Apple line getters for the first occurrence,
   derives repeat windows only from a source-complete, ordered native word
   vector, and gives both reading painters the same window. Completed
   verified words can remain painted through later unknown Kanji without
   ever inventing those Kanji's word times. A bounded wake-up near the real
   line end prevents a stale completed glyph after the lyric finishes.
3. **Paint integration:** Both real reading painters used to send progress
   zero when the TextView glyph geometry was missing, so the earlier
   unmeasured-style helper could never see a completed native word. Both
   paths now pass completed-word progress through a shared helper, while
   unfinished unmeasured words remain dim.

The fresh independent review of this follow-up uncovered three more
cross-layer conditions, all now included in the **unexecuted** source
candidate and regression fixtures:

- A soft-wrap overlay paints earlier visual rows from full-line timing even
  when its terminal ReadingView has no timed glyphs. That final ReadingView
  must schedule its frame pulse from the **full line's native word units**,
  or an earlier 250–300 ms word can disappear between 400-ms polls.
- A 0.995 → 1.0 completion transition can be wrongly suppressed by the
  generic one-percent progress hysteresis. The real painter now preserves
  exact endpoints and stores fresh progress after a geometry change.
- A stale line getter at 100–550 ms must not create a coarse unit while
  complete native words belong to 1100–1550 ms. Both coarse clocks and
  occurrence activation now use the same validated Apple line/native-vector
  interval, or return no unprovable clock.

New authored regression sources cover missing intervening Kanji, orphan
Hangul between adjacent source anchors, sparse line lifetime, repeat clocks,
invalid/incomplete native vectors, final-line wake-up, paused/offscreen pulse
policy, soft-wrap cadence, exact completion thresholds, inconsistent coarse
line getters, and missing geometry. **These remain unexecuted** under the user's
explicit no-intermediate-Gradle/CI/APK gate. This follow-up is a source-only
candidate, not a proven Kotlin compilation or functional A resolution.

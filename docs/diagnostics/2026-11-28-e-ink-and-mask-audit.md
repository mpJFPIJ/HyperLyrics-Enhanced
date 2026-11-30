# E rendering and recycled-row audit — 2026-11-28

## Scope, host and execution boundary

- **Symptom E:** clipped original/reading glyphs, a thin white/bright seam,
  and a portion of the previous lyric's lower half persisting during row changes.
- **Target:** Apple Music 6.5.3, Galaxy Buddy3 Android 16, rootless NPatch.
- **Boundary:** source analysis and authored regressions only. By agreement,
  run **no intermediate Gradle/unit tests/lint/CI/APK build/device checks**;
  defer all executable checks to the single final A–K gate. Thus no new
  matching-build screenshot, runtime trace or passing-test result exists.
- The earlier `2026-11-28-host-653-source-investigation.md` identifies the
  inspected Apple 6.5.3 APK, its original SHA-256 and the provenance of older
  video/log observations. Older footage does not prove current-build outcomes.

## Finding E-1: incorrect internal-soft-wrap font envelopes — patched in source

`AppleNativeSoftWrapReadingOverlay` paints all but the final reading fragment
after visual lines of **one measured, internally wrapped native TextView**. It
uses a separate `StaticLayout` built with `includePad(false)` and reserves
native `TextView` line spacing to give each Hangul fragment a physical slot.

The old placement used `sourceBaseline + source.paint.fontMetrics.descent +
0.12 * readingSize` as the **Layout origin**. That origin is not the Hangul
font's upper bound: its first baseline plus `fontMetricsInt.top` may be
negative. It also used native `descent`, which can be smaller than the native
font's full `bottom` extent. The old reservation used only
`StaticLayout.height + ceil(0.3 * readingSize)` and therefore ignored font
ink protruding beyond the Layout height.

Numeric regression scenario (pixels, not a claim of observed device metrics):

| Quantity | Value |
|---|---:|
| Japanese baseline / descent / full bottom | 98 / 4 / 6 |
| Japanese font envelope bottom | 104 |
| Hangul size / first baseline / font top / font bottom | 20 / 16 / -22 / 6 |
| Old Layout origin | 104.4 |
| Old Hangul font top | **98.4**, overlaps Japanese bottom by 5.6 |
| New Layout origin | 113 |
| New Hangul font top | **107**, clears Japanese envelope by 3 |
| Sample Hangul `StaticLayout.height` / ink span | 20 / 28 |
| Old / new reserved native-line gaps | 26 / **34** |

The patch introduces pure `AppleSoftWrapInkPlacementPolicy`:

1. `originY` aligns the first reading **font-metric top** after the original
   font-metric bottom plus `ceil(12% * reading size)` clearance.
2. `reserveGapPx` computes the reading's first-to-last baseline font-metric
   envelope, starting with `max(Layout.height, full envelope) +
   ceil(30% * size)` (minimum 2 px guard). It then compares that with the
   *original* native-line clearance: next source baseline plus font top,
   minus previous source baseline plus font bottom. When source envelopes
   already overlap, it additionally reserves the entire Hangul envelope,
   12% separation, and one rounding pixel. The maximum among early fragments
   still reserves just **one** extra gap per native visual line; no fake words.
3. Invalid geometry (non-finite size, nonpositive layout height, reversed
   bounds, impossible integer reservation) fails closed. The caller already
   catches overlay-construction failure and falls back to an ordinary full
   reading row without installing partial native line spacing.
4. The screen-space source baseline, UTF-16 line offsets, native typeface,
   opacity calculation, native karaoke spans, install/clear owner guards and
   original line-spacing restoration are otherwise unchanged.

Additional native-font counterexample: two Japanese baselines 100px and 128px
with font top -25px and bottom +23px produce **-20px native clearance**.
With Hangul font envelope 28px and desired separation 3px, reserving a
34px reading-only gap still leaves just 14px between Japanese envelopes
after spacing; the Hangul would intrude into the next source glyph.
The stronger maximum requires **52px** here, including a spare pixel for
native line-spacing rounding. Another ordinary-font case at 50px Hangul size
pins the original **Float multiplication** for the 30% guard: rounding up
`50f * 0.3f` yields 16px, whereas a silent Double conversion yields 15px.
The original 16px behavior is preserved.

Regressions authored in `AppleSoftWrapResumePolicyTest` cover old overlap and
new clearance, ordinary/excessive font bounds, compact native baseline
advance, multiline Hangul, Float rounding, and invalid input.
**Tests have not been executed.**

This removes a provable *conditional* math error. `Paint.FontMetrics` describes
a font envelope, not a per-glyph raster bounding box; a substituted fallback
font, native shader or externally inherited clip may still produce a visual
problem. No current-device success is inferred from the arithmetic alone.

An independent, read-only source review discovered both the compact-native-
baseline counterexample and the Float-to-Double 1px regression during this
pass. Both were test-pinned and repaired before its final verdict, which found
no remaining deterministic source bug or apparent Kotlin syntax error in
this narrow patch **by inspection**. This is not compiled or tested evidence.

## Finding E-1b: mixed-language font fallback invalidates base-paint envelopes — source patch, unexecuted

A subsequent review of the same `StaticLayout` code exposed a separate
conditional gap: the Hangul overlay inherits the Japanese source's typeface.
`StaticLayout.Builder` **defaults to ignoring fallback-font line spacing**,
and the original painter read only `layout.paint.fontMetricsInt`. A Hangul
fallback may need more ascent/descent than the native Japanese face. For
multi-line Hangul, a taller middle-line fallback can even extend beyond the
first/last baseline envelopes. The original Japanese source can itself have
a fallback run whose actual Layout ascent/descent exceeds `source.paint`.

The candidate now explicitly enables
`StaticLayout.Builder.setUseLineSpacingFromFallbacks(true)` (available since
Android 9, before this project's `minSdk = 33`), combines the base paint
top/bottom with **every actual reading line's** `Layout.getLineAscent` and
`getLineDescent`, and caches the corresponding conservative first-to-last
envelope once per painter, not on each animation frame. Original source-line
ascent/descent also participates in the pre-install native-ink clearance.
The source's original Layout descent is captured **before** inserting our
reserved line spacing, so subsequent calls to `Drawable.draw` cannot mistake
our extra gap for a larger glyph descent and shift the reading repeatedly.

Authored regression data includes a Japanese paint with `top=-22,bottom=6`
and a Hangul fallback with `ascent=-35,descent=14`: the corrected one-line
reading envelope is `(-35,+14)`, and for 20px Hangul it reserves 55px when
the original native clearance is ample. A three-line stress case exercises
middle-line upper and lower extremes. A native Japanese source example with
baselines 100/135 reports +7px under base-only paint metrics but **-23px**
when the actual adjacent-line fallback bounds are included. These are
synthetic, source-derived cases, **not device measurements**.

API references: [Android StaticLayout.Builder](https://developer.android.com/reference/android/text/StaticLayout.Builder),
[Android Layout](https://developer.android.com/reference/android/text/Layout), and
[AOSP StaticLayout source](https://android.googlesource.com/platform/frameworks/base.git/+/master/core/java/android/text/StaticLayout.java).
The authored regressions are **not executed**, because the final A–K gate
remains the only authorized executable validation.

### Independent review follow-up: signed line spacing, reuse and measured glyph bounds

An additional independent code review found **three important source-level
risks** in the E-1b candidate, addressed in a subsequent source-only pass:

1. **Existing source line extra masquerading as descent.** AOSP
   `StaticLayout.getLineDescent` includes signed line spacing. A source with
   actual fallback descent +18px and an original -12px extra can report +6px;
   using it for reading placement could overlap the original by 9px after
   the nominal 3px separation. On Android 14+ the candidate now reads
   `Layout.getLineBottom(line, false) - Layout.getLineBaseline(line)` to
   exclude line spacing. For API 33, nonnegative native leading is a
   conservative upper bound and the overlay subtracts its own added integer
   gap when rechecking the non-final lines. Negative extra/multiplier below 1
   cannot be proven from the available public metrics on API 33 and makes the
   rare inline painter fail closed to the existing ordinary reading path.
2. **Same-text reflow with different font metrics.** Unchanged UTF-16 text,
   line boundaries and typeface identity are insufficient to prove that a
   native `MetricAffectingSpan`/fallback change retained the same per-line
   ascent/descent. The painter now caches each original source line's
   spacing-free metrics and compares them before installed draws and both
   settled resume paths. Its own reserved spacing is not treated as a source
   font change. An incompatible layout triggers a rebind rather than drawing
   with an outdated reserved gap.
3. **Fallback ink under-reported by E probes.** The ordinary Hangul clip
   probe, the measured Hangul geometry probe and native source ink probe
   previously used only base `Paint.FontMetricsInt`. On API 35+ they now
   prefer `Layout.computeDrawingBoundingBox()`—the actual shaped glyph box—
   with the layout's top/bottom projected into the holder. Older platforms
   use a conservative per-line font envelope. The source soft-wrap painter
   additionally **unions** its font envelope with any wider actual glyph box
   so a small bounding box cannot shrink the existing guard. This API is
   invoked only while constructing a rare soft-wrap overlay or taking bounded
   diagnostic samples, never during the 16-ms karaoke refresh loop. The
   returned RectF is not mutated.

Regression source now distinguishes synthetic compact/negative-leading stress
numbers from ordinary non-overlapping `StaticLayout` line arrangements. A
same-UTF-16-metrics-change test, signed line-spacing test and actual-glyph-box
union arithmetic test were added **without executing them**. The exact
runtime behavior of these code paths, and whether the prior video exhibits
any of these conditions, remains pending the final matching-build gate.

References: [AOSP Layout line-bottom semantics](https://android.googlesource.com/platform/frameworks/base/+/HEAD/core/java/android/text/Layout.java),
[AOSP StaticLayout line-spacing handling](https://android.googlesource.com/platform/frameworks/base.git/+/master/core/java/android/text/StaticLayout.java),
[Android drawing bounding-box API](https://developer.android.com/reference/android/text/Layout).

## Finding E-1c: ordinary ReadingView fallback metrics and temporary layout revocation — source patch, unexecuted

The ordinary Hangul `ReadingView` (the **common** path for independent
native Japanese word cells) also inherits its Japanese source `Typeface`.
Unlike the E-1b internal-soft-wrap `StaticLayout`, it previously relied on
Android's **host-application-dependent default** for fallback-font line
spacing. AOSP `TextView` chooses that strategy through compatibility-change
IDs: StaticLayout fallback line spacing is enabled by default beginning with
target SDK 28, while BoringLayout fallback spacing is enabled beginning
with target SDK 33; compatibility overrides and host runtime behavior can
still affect the default. A mere `includeFontPadding=true` cannot force an
unmeasured Hangul fallback font's complete per-line ascent and descent into
the Layout. This branch now explicitly calls `setFallbackLineSpacing(true)`
before setting its text. **Platform caveat:** AOSP can still limit this
request to `StaticLayout` on an older host's compatibility strategy, leaving
`BoringLayout` behavior dependent on the host target SDK. The actual
runtime Layout class/compatibility overrides remain unmeasured.

A separate lifecycle gap involved **real stale layout dimensions**. During
`ReadingView.onLayout`, a slightly overflowing multiline reading was
shrunk immediately by `setTextSize()`. AOSP `TextView.setRawTextSize()` responds by
`nullLayouts(); requestLayout(); invalidate()`, but the View's prior
`width`/`height` and the already-added holder foreground remain present.
The previous foreground ownership policy considered those old dimensions
and an attached drawable sufficient to leave the native view at `alpha=0`.
Until another measured Layout was available, the Drawable could have no
text to paint. This is a **source-confirmed conditional blank-frame route**,
not proof that it caused the older video's previous-row half or bright seam.

An independent read-only review found a second AOSP lifecycle issue with
the initial in-`onLayout` patch: `View.layout()` can clear its layout-request
flag at the end of the current traversal, and `ViewRootImpl` may discard a
request issued from that callback. Merely posting an overlay resync does
not request new text measurement. We therefore moved the **size mutation
itself** outside `onLayout` rather than adding an unconditional extra host
request.

The candidate now:

1. Makes overlay ownership require a nonpending Layout on both the injected
   `ReadingView` and its holder, in addition to measured dimensions.
2. Defers an optional small-overflow size change until after the current
   `onLayout` returns. Its coalesced callback rechecks live holder ownership,
   pending layout, multiline count, width, paint-measured text and font size
   before calling `setTextSize()`. This preserves Android's own, now valid,
   requestLayout; no unconditional extra parent reflow is introduced. The
   callback is canceled on detach and re-armed on attachment or root rebind
   even when the next layout retains identical bounds. If a holder-only
   relayout is still pending when the callback runs, a bounded pending-fit
   flag lets the **existing** 16/60/120/400-ms reading pulse retry after the
   holder settles, without spinning a separate post loop.
3. Restores native `ReadingView` visibility when a current reading's deferred
   size change revokes the Layout, then reattaches the foreground only after
   the next measured layout. An **outdated terminal soft-wrap fragment**
   is deliberately hidden in both painters instead. An unchanged-size layout
   also resyncs the foreground when its previous instance is absent.
4. Allows the foreground to use the **current live** `reading.layout` (when
   nonnull) if the host schedules relayout **after** owner synchronization;
   a separate draw-time pending-layout veto could otherwise leave both
   owners invisible. The Drawable never holds a cached old `Layout`, and
   it still returns without painting when the live one is null.
5. Applies the same live source-wrap identity gate to the native terminal
   `ReadingView.onDraw` as to its holder foreground. When a previously
   internally wrapped Japanese source changes, the terminal fragment stays
   hidden rather than reappearing as an outdated native fallback.
6. Adds unexecuted pure ownership regressions for `layoutReady=false`,
   `layoutReady=true` recovery, and stale-terminal-source suppression with
   `nativeFallbackAllowed=false`.

This change does **not** remove or reparent Apple's native source
`FullWidthAlphaGradientFlexboxLayout`, change the native karaoke timing,
replace or duplicate the Japanese word cells, or claim to fix the native
gradient mask. No final build or matching-device test has yet validated the
actual frame-to-frame transition. A holder relayout initiated elsewhere in
the host may still require an additional lifecycle observation; do not
equate this source-only guard with a blanket zero-flicker guarantee.

Source references: [Android TextView](https://developer.android.com/reference/android/widget/TextView),
[AOSP TextView `setRawTextSize`/compatibility paths](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/master/core/java/android/widget/TextView.java).

## Finding E-1d: transformed native descendants were mapped with untranslated coordinates — source patch, unexecuted

The holder `AppleHangulReadingForeground` and rare
`AppleNativeSoftWrapReadingOverlay` both remap a native descendant using
`ViewGroup.offsetDescendantRectToMyCoords()` before painting into the
holder's `ViewOverlay`. The actual **Android 16** AOSP implementation of
that method adds each descendant's integer `left/top` and subtracts its
`scrollX/Y`; it **does not apply** that descendant's
`translationX/Y`, `scale` or `rotation` matrix. `ViewGroup.drawChild`, in
contrast, can render its real native descendant after those transforms.
Thus, if Apple animates the inline source TextView or the injected ReadingView
(or an ancestor below the holder) using a nonzero `translationY`, the native
render path moves with its transformed view but the previous holder-level
Hangul foreground remains at its untransformed origin. This is a
**source-proven conditional coordinate mismatch**, not
matching-build evidence that a particular white seam or prior-half frame
was caused by an active native translation.

The ordinary final-fragment painter tracks its injected **ReadingView**
and that view's ancestors, while the inline soft-wrap painter tracks its
native source TextView and ancestors. Moving an unrelated native-word
**sibling** alone is not observable from the ordinary ReadingView chain;
that path still requires host evidence and is not claimed fixed here.

The change adds one reusable `AppleOverlayTranslationOffset` per painter:

1. Walk only the descendant-to-holder ancestor chain, **excluding the
   holder** (the holder's own transformation already moves its overlay).
2. When every member has unit scale and zero 2-D/3-D rotation, accumulate
   its finite `translationX/Y` in floats and add those offsets to the
   existing scroll-aware mapped text origin. Keep the existing Android
   rectangle mapping intact; its scroll subtraction must not be repeated.
3. Apply that adjustment to the main foreground `Canvas.translate`, the
   internally wrapped source baseline/reading-fragment placement and the
   main foreground's bounded ink-vs-holder clip diagnostic.
4. If any ancestor has scale, rotation, non-finite values or a broken
   descendant chain, **do not invent a translation-only correction**;
   use the previous measured origin and retain the existing transformed-
   ancestor diagnostic. Full affine/legacy View-animation behavior is
   still a device-evidence-dependent question.

Source regression cases model nested fractional translations (expected
`(+5.5, -3)` px), reset/reuse, negative subpixel movement, and strict
fail-closed behavior under scaled, rotated and non-finite inputs. No
per-frame list of ancestors is allocated by this accumulator. Tests
were authored **without execution** under the final A–K gate restriction.

Primary reference: [AOSP Android 16 ViewGroup offset mapping](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/core/java/android/view/ViewGroup.java).

## Finding E-1e: translated source can move without rerecording the holder overlay — source patch, unexecuted

Source review after E-1d found that correcting the *next* paint origin alone
is insufficient. Android's hardware view transforms can change the native
source's RenderNode while the holder's previously recorded `ViewOverlay`
drawable is reused. Without a redraw request, the now-correct translation
calculation would never run on some animation frames. This is a **conditional
redraw-liveness gap**, not proof that this path caused a captured old-half
artifact.

Both Hangul holder-overlay painters now install a lightweight
`ViewTreeObserver.OnPreDrawListener` only after their **first valid attached
paint**, with that frame's effective translation as the initial sample. At
each later UI-thread pre-draw, they recheck the same descendant-to-holder
translation-only chain; if the effective finite `dx/dy` changes, they call
`invalidateSelf()`. Stable frames do nothing, so this does not start a
continuous animation loop or a periodic poll. Unsupported affine states
have a normalized effective `(0,0)` and cannot propagate NaNs into the
motion comparison. The exact registered observer is removed before overlay
disposal or installation rollback; a later successful draw can register
against the replacement observer after detach/reattach.

A follow-up review identified a pre-draw ordering race: another listener
may move the native descendant **after** our motion sample but **before**
the actual paint. Each successful paint now refreshes the motion baseline
to the just-painted coordinates even when the same observer is registered.
The next frame compares against the displayed/recorded position rather
than an earlier pre-draw estimate.

The separate test source covers first-sample behavior, changed and unchanged
offsets, return-to-zero movement, resetting a reused watcher gate, fractional
motion and invalid values. This is designed for property changes visible
during the **UI-thread pre-draw traversal**. It does **not** establish
visibility of animations that run wholly on the RenderThread or fix rotated,
scaled or old View-animation transforms. This registration's hardware and
detachment behavior still needs the same-APK final device check.

## Finding E-1f: holder scroll shifts the overlay Canvas clip — source patch, unexecuted

AOSP's holder drawing translates its children and `ViewOverlay` by the
holder's own `(-scrollX,-scrollY)` before dispatch. The previous explicit
hard clip was `[0,width] × [0,height]` in **holder content coordinates**,
which is correct only if the holder's own scroll is zero. For example, a
100px holder with `scrollY=20` exposes content `y=20..120`, but a clip ending
at content `y=100` cuts the visible bottom 20px. Both painter clip calls now
use `[scrollX,scrollX+width] × [scrollY,scrollY+height]`, matching that
viewport while retaining the adjacent-row hard boundary. A source regression
models the extra 19px loss on `y=[100,119)` under the old policy and zero
additional loss under the corrected one. This is a conditional holder-scroll
case; **RecyclerView scrolling around a non-scrolling holder is not evidence
that the holder itself scrolls**.

The shared `AppleOverlayHolderViewport` also supplies each painter's actual
`Drawable.bounds`, refreshed during every valid draw (and on initial install
or terminal resync). Leaving those bounds anchored at `(0,0)` could miss the
newly visible scroll edge on invalidation even after correcting `clipRect`.
AOSP `OverlayViewGroup.invalidateDrawable()` invalidates the Drawable's
bounds, while `Drawable.setBounds()` initially damages only its previous
nonempty bounds; a true geometry change therefore also calls
`invalidateSelf()` for the new bounds. Stable scroll/size does not create an
extra invalidation loop. The regression source exercises viewport capture
and equality in addition to the visible ink-loss calculation.
The ordinary final-fragment painter also rejects a zero-sized holder at
draw time so that a collapsed holder cannot reuse the previous positive
viewport rectangle during a transitional frame.

Neither follow-up source patch nor its regression cases were executed under
the single final A–K validation gate restriction.

## Finding E-2: host's source gradient depends on injected Flex rows — observed mechanism, unresolved symptom

The actual Apple Music 6.5.3
`FullWidthAlphaGradientFlexboxLayout.dispatchDraw` uses `Canvas.saveLayer`
with a gradient mask built from current `getFlexLines()` and its mask cache.
Our `ReadingView` is inserted as a child of that same source Flexbox, affecting
its measured lines even if its own alpha is set to zero and an
`AppleHangulReadingForeground` redraws it outside the nested mask.

The host mechanism is directly evidenced by the inspected APK; whether it
caused the particular **thin bright seam/half-white source glyph** in old
footage is **not** established. Reparenting the reading or disabling the host
mask without a matching-build tree and pixel trace could shift legitimate
native rows, scrolling geometry and hit targets. Such speculative mutation
was explicitly not made.

### E-2a: host mask pixel-space evidence, additional read-only APK investigation

A second direct decoding of the supplied **6.5.3 `classes2.dex`** identified
the following concrete inner-mask shape, not inferred from class names alone:

- `FullWidthAlphaGradientFlexboxLayout.getAllMasks()` returns a `List` of
  `FullWidthAlphaGradientFlexboxLayout$a` objects. Their field `e` is the
  mutable `android.graphics.Rect` used in `Canvas.drawRect`; `g`/`h` hold
  gradient colors and stop positions.
- The mask constructor sets its Paint's Xfermode to
  `PorterDuff.Mode.DST_IN`. The host uses `Canvas.saveLayer`, draws the
  native Flexbox children, then overlays that masked rectangle before
  `Canvas.restoreToCount`.
- Its `LinearGradient` constructor uses identical vertical coordinates for
  both endpoints: its interpolation is **horizontal**. A horizontal line
  through the **height** of a glyph is therefore not directly explained by
  shader interpolation alone. A mask rectangle top/bottom boundary or an
  overlapping paint/clip layer is a more targeted thing to check.

The older `1000034205.mp4` around 130 seconds shows native Japanese glyphs
with a height-wise gray/bright split in successive frames; the split remains
associated with a moving lyric line. This is **old-build pixel evidence**,
not matching-current-build proof or a claim that the mask was responsible.

The `linewide_host_gradient_mask` diagnostic previously exported only mask
**counts**. Its new one-shot, owner-gated source candidate reads at most
24 verified mask `Rect` values and at most 24 **binding-verified Japanese
source word** views, maps both into the source Flexbox content coordinate
space, and reports four additional numeric fields:

| Field | What it means, and does not mean |
|---|---|
| `maskRectCount` | Number of bounded, positive-area, **clean** Rects that pass the native TOP-cache/visibility/size layer gate (E-13 amendment). Dirty cached masks and P-only masks whose layer is inactive are excluded. Zero is not a no-mask verdict. |
| `maskEdgeInkCells` | Number of distinct **single-line** native TextView shaped-ink bounding boxes with a mask rectangle's **horizontal top/bottom edge** strictly inside their height and with overlapping x ranges. A *candidate* for a height-wise cut, **not** a sampled alpha or actual clipped pixel count. |
| `maskMeasuredCells` | Number of verified source word views successfully mapped using API 35+ `Layout.computeDrawingBoundingBox()`. |
| `maskGeometryComplete` | 1 only if every verified native word and every reported mask had measurable, valid geometry inside the 24-item caps; otherwise 0. A zero intersection with completeness 0 cannot rule anything out. |

On rotated/scaled or otherwise unsupported source transform chains, the
measurement skips the affected word rather than interpreting its untranslated
coordinates. Multiline source TextViews, pending layouts and platforms before
API 35 are also excluded from this stronger shaped-ink metric. A single
shaped bounding rectangle still contains some blank pixels between glyphs:
even a positive intersection is a **geometric suspicion, never pixel proof**.
The emitted IPC diagnostics stay within twelve allowlisted numeric fields
including `build` and `sample`, with no song/lyric strings or view IDs.
To prioritize actual mask evidence, `maxSourceLines` and `maskAvailable`
remain in the local debug details but are not among the twelve transmitted
fields for this stage. Samples exceeding 24 masks/words are marked incomplete.

The geometry and privacy regression sources are authored but **not run**.
No native mask behavior or Apple View hierarchy is altered; the real verdict
requires a later same-build device mask/pixel correlation.

Device evidence needed: for the same song/revision and row frame, correlate
`linewide_host_gradient_mask` (actual Flex rows, native-only rows, mask
entries, bounded real mask Rects intersecting native ink),
`linewide_source_ink_geometry` (native source ink overflow), and
`linewide_paint_clip` / `softwrap_paint_clip` (inherited vs locally added
hard clip) with screenshot frames. The mask-entry count alone is **not** a
per-glyph clip verdict. All probes are bounded and exclude lyric text.

### E-4: wrapped-source line-envelope mask audit — source patch, unexecuted

The E-2a probe had a specific blind spot on the reported multirow case:
`Layout.computeDrawingBoundingBox()` is a **single union over every visual
line** in a TextView. It cannot isolate actual shaped glyphs inside each
separately wrapped source line, so E-2a deliberately discarded *all*
native TextViews whose `Layout.lineCount > 1`. A fully measured four-line
source could therefore report `maskMeasuredCells=0` and
`maskGeometryComplete=0` despite real host masks. This is a source-proven
**diagnostic coverage gap**, not a source-proven renderer defect.
The earlier trigger also checked `Layout.lineCount` only on **direct**
native Flex children, although verified `song_lyrics_word` TextViews can
be nested under native wrapper views. E-4 now checks the already
binding-verified word views, so a single wrapped nested word can reserve
a probe even when its wrapper occupies one Flex row and the Hangul
reading itself fits on one line. The sparse shape gate now includes a
cheap bound-source *has wrapped line* flag, so 1→2 visual lines inside an
otherwise unchanged fixed-height native wrapper can be retried. It does
not repeatedly calculate shaped bounds on every karaoke paint frame.

Re-reading Apple Music 6.5.3 `classes2.dex` established the host mask
lifecycle rather than extrapolating from method names:

- `w(Integer, LPg/l)` iterates `FlexboxLayout.getFlexLines()`, uses their
  vertical bounds to create top/bottom mask-cache entries, and invalidates
  the host. The caches consist of two `SparseArray`s.
- A mask's `b(colors, positions, float)` updates its gradient stops and
  marks its rectangle dirty; `onSizeChanged` and `setPadding` similarly
  mark cached rectangles dirty.
- During `dispatchDraw`, dirty entries derive their `Rect` from the host
  width, top/bottom padding, and cached vertical Flex bounds. A Rect may
  have a **horizontal** top/bottom edge within the host, although its
  shader interpolates **horizontally**. Rendering uses `Canvas.saveLayer`,
  source-child drawing, `DST_IN` `drawRect`s, and restore. Intersections
  are possible; their occurrence in the old recording is still unknown.

E-4 preserves the stronger *single-line shaped-ink* measurement and adds a
separate, weaker **per-visual-line nominal envelope** for wrapped Japanese
source words. It projects `Layout.getLineLeft/Right` and
`getLineTop/Bottom` into the actual native Flexbox coordinates under the
same source-owner and translation guards. On API 34+ it excludes optional
line spacing via `getLineBottom(line, false)`; API 33 has a more inclusive
fallback. It cannot precisely map shaped glyph overhang or alpha. At most
**24 source cells, 24 attempted visual lines and 24 masks** are sampled,
even when all line projections fail or describe empty lines;
no lyrics, song identifiers or native masks are mutated.

Two numeric fields extend the existing `linewide_host_gradient_mask` event:

| Field | Correct interpretation |
|---|---|
| `maskLineEdgeRows` | Distinct *nominal source visual-line rectangles* crossed by any host mask horizontal edge. It is a weaker candidate than `maskEdgeInkCells`; nominal rectangles can contain blank areas. |
| `maskLineGeometryComplete` | 1 only when every verified native word layout/visibility/size is known, every visual line is projected, and every reported mask is readable within the caps. **This is not a complete survey of actual shaped ink.** |

The rootless IPC still carries at most twelve allowlisted numeric fields:
`readingLines` is already available in the measured-geometry event, while
`maskMeasuredCells` remains in local debug details. Their two IPC slots
now carry the line-envelope crossing and coverage flags. The native cell,
injected row, actual/native-only Flex row, mask count, shaped-ink crossing,
and shaped-ink completeness values remain transmitted.

The authored, **unexecuted** regression cases cover two separately
projected visual lines, a gap between them, invalid/overflow rectangles,
the nested-word sampling trigger, same-rectangle rewrap admission, an
exhausted attempt budget, truncated
or missing lines/masks, and the exact twelve-field privacy
transport. Interpret eventual same-build evidence conditionally:

| Result | What it establishes |
|---|---|
| `maskLineEdgeRows > 0`, `maskLineGeometryComplete=1` | A host mask cuts a *nominal Japanese line box*. Compare actual screenshots/alpha at that coordinate; not proof of a white seam. |
| `maskLineEdgeRows=0`, `maskLineGeometryComplete=1` | No reported mask edge cuts a *nominal line box* at the sample. Out-of-box ink, another clip, or another render layer remains possible. |
| `maskLineGeometryComplete=0` | Missing/unready geometry, unsupported transform, invalid mask, or sample cap prevents any negative conclusion. |
| `maskEdgeInkCells > 0`, `maskGeometryComplete=1` | Stronger actual shaped-ink box intersection, but only for single-line source views and still not a pixel/alpha verdict. |

No host shader, alpha mask, child hierarchy or lyric paint is modified
by E-4. The historical horizontal seam and lower-half persistence remain
**unresolved on the device** until the consolidated A–K gate. Android's
[`computeDrawingBoundingBox`](https://developer.android.com/reference/android/text/Layout#computeDrawingBoundingBox())
aggregates glyph bounds across lines; the
[`getLineBottom(line, false)`](https://developer.android.com/reference/android/text/Layout#getLineBottom(int,%20boolean))
overload excludes optional line spacing on API 34+.

## Finding E-3: prior-row lower-half persistence — guarded pathways, no matched-frame verdict

| Rendering owner | Source-level guards and lifetime | Remaining evidence gap |
|---|---|---|
| Apple's original Japanese `TextView` | Source remains the native word/line renderer; our branch does not clone or recolor it. | Source `TextView` raster bounds and Apple's mask may crop native ink. |
| Regular Hangul `ReadingView` | The live measured `Layout` is repainted by a holder `ViewOverlay`; normal ownership makes the native view alpha-zero when the foreground is ready, and temporarily native-visible on an unmeasured current layout. An outdated terminal source is intentionally alpha-zero even when no foreground can paint it. Both `ReadingView.onDraw` and foreground reject stale holder/soft-wrap identity, E-3a changed word characters and E-3b replaced/reparented native source nodes. | Holder inherited clip, native row fade, unknown host transforms and same-frame timing are not verified. |
| Internal-soft-wrap early fragments | Painter checks installed status, attached/visible views, holder ownership, pending layout, source UTF-16 text and *every exact visual-line offset* on draw. Rebind revokes old painter, and `clear()` restores native spacing only while still owned. | Exact native baseline transition and sampled pixel paint on a device are still unmeasured. |
| Native per-word Hangul | Only host's own karaoke word views paint this path; module changes relative size and requests font padding without adding a second foreground. | Host itself may clip or mask a native word; one extra reflow was removed in earlier source edits but not device-confirmed now. |

### E-3a: a conditional same-holder native-text ownership gap — source patch, unexecuted

Tracing the adapter's before/after hook shows it increments
`lineWideBindingGeneration` *before* a native holder rebind and replaces a
reading's owner callback after the native bind. This protects normal adapter
recycling and posted callbacks. However, a separate case was not guarded:
if an existing native `song_lyrics_word` TextView changes characters *without*
a new adapter generation, its old terminal reading still had a current holder
callback. Unlike the internal-soft-wrap painter, `ReadingView.onDraw` and
`AppleHangulReadingForeground.draw` did **not** check live native word text.
That is a conditional source-level stale-paint possibility, **not** proof
Apple Music made such an update in the historical footage.

The E-3a candidate takes a snapshot of the existing verified native word
texts at successful row binding, updates that snapshot on both reuse paths,
and compares every live word's UTF-16 characters before allowing either
terminal paint owner. One directly tested `AppleReadingTerminalPaintGate`
supplies both `ReadingView.onDraw` and the outer foreground's ownership
callback; a bound-source change cannot be bypassed by a different native or
foreground policy. Word object identity, `Spannable` styling and TextView
bounds alone do not grant paint permission. The comparison fails closed for
missing/changed words and makes no new source text, layout, font or native
shader mutations. It does not force another layout pass. Synthetic
regression sources cover a same-length native change in an unchanged holder,
recovery of identical text, `CharSequence` implementations with different
`equals` semantics, unknown words, zero words, word-count mismatch and the
same gate's native/foreground decisions.

An independent source review exposed a redraw gap: rejecting the next
`Drawable.draw` was insufficient if Android reused an already recorded
holder overlay. The candidate now extends the existing attached pre-draw
motion watcher with a **one-shot owner-transition gate**. When the previous
successful foreground paint was current, a later pre-draw that observes
current→stale native text invalidates the Drawable/holder once; if the same
text returns, stale→current also invalidates once. Stable state does not
trigger a 16-ms redraw loop, detached watchers are reset, and the native
TextView does not receive a new listener or any changed layout. A separate
pure regression checks both transition edges, steady frames and detach reset.

Remaining limit: pre-draw needs a UI traversal to run, and device observation
is required to see whether re-recording happens on the same display frame.
The prior-row lower-half could also be Apple's original native renderer and
not this terminal reading. The AOSP
[ViewOverlay implementation](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/view/ViewOverlay.java)
documents invalidation on Drawable removal and forwarding to its host; it
does not prove what appeared in an actual NPatch frame. Same-build video and
capture evidence remain necessary before a visual-fix verdict.

### E-3b: same-text native source replacement/reparent — source patch, unexecuted

The E-3a owner gate proved live native **characters** still match the binding,
but until E-3b it accepted those characters from the *original* captured
TextView even if that view was no longer the holder's native source. A host
can rebuild/reparent a native cell or nested word TextView without necessarily
invoking the outer adapter's generation increment. In that conditional case,
equal text on the **detached old reference** is not permission to paint a
previously bound Hangul reading. This path was established by source logic,
not observed to occur in the older Apple Music recording.

The shared `AppleReadingTerminalPaintGate` now also consults one live
structural owner policy before comparing characters. Binding captures the
verified source Flexbox **instance**, its native cell identities and each
native word's owning source cell, refreshing them on both reuse paths. An
independent reviewer found that merely requiring *some* direct holder child
would let a different, equal-looking Flexbox adopt the old paint; the exact
Flexbox identity was pinned as a follow-up. At paint/pre-draw:

1. The reading still belongs to the **identical, originally bound source
   Flexbox instance**, which itself must remain a direct child of its bound
   holder root. An equal-looking replacement container is not sufficient.
2. Ignoring only module-injected `ReadingView` children, the observed native
   cells must begin with the exact original source cell references in the
   same order; a new equal-text View is not the same owner.
3. The injected reading must still sit immediately after its recorded
   Japanese source cell, including when earlier injected reading rows exist.
   Valid trailing translation/meaning cells remain permitted.
4. Every captured native word must remain a live descendant of its *own*
   captured source cell, even if the word is nested under host wrappers.
5. The actual nested native word enumeration, using the bound word resource
   IDs, must have **exactly the same View references in the same order**.
   Keeping an obsolete word hidden while inserting an equal-text replacement
   or reordering two retained words cannot pass on ancestry alone.

This is a read-only ownership gate. It allocates **no new hierarchy list on
each draw**: native cell ownership uses a single forward scan; native words
are verified with a bounded depth-first identity walk using word resource
IDs captured at bind time, without repeated resource-name lookups or
temporary flattened lists. It does not alter host source children, their
layout or the ordinary adapter bind. If structural identity is lost, both
the ordinary TextView and outer foreground fail closed. The rare internal
soft-wrap painter also binds to this shared **core** source owner check; it
does not recursively call the terminal gate's own soft-wrap geometry check.
A future valid bind restores the snapshots. Source-authored regressions use
distinct fake nodes with equal textual values and exercise replacement,
reparenting, prefix insertion, immediate source–reading adjacency, two
interleaved visual rows, nested words, retained-plus-inserted native words,
reordering, a trailing meaning cell, root or Flexbox replacement and owner
restoration.

An independent review also identified a narrower cached-frame case:
`ReadingView.onDraw` could reject stale ownership, but when the outer
foreground never installed, a previously recorded **native fallback**
RenderNode had no pre-draw watcher to request a new recording. E-3b now
arms the existing one-shot owner-transition watcher **when native fallback
becomes visible**, even before a new `onDraw` can re-record its content. It
seeds the current ownership state without pretending a paint happened, and
rebases the watcher after a real successful native draw. Alpha-zero to
native-visible takeover also explicitly invalidates that TextView's content
once, including when the prior foreground removal restored alpha directly.
It stops watching on foreground takeover, root change or detach. The native
fallback variant disables redundant translation tracking (Android already
transforms native View properties). The soft-wrap
foreground's existing watcher also observes its live geometry/ownership to
invalidate previously recorded fragments once on a source transition. The
paint modes share the same bounded, text-free ownership transition policy;
no new timer or per-word listener is added. These changes establish a
source-level invalidation path, not proof of its exact Android frame timing.

No actual `ViewGroup` or rootless NPatch runtime mutation has been executed;
the tests are authored **but unrun** under the agreed A–K final gate. The
stricter source identity guard can legitimately hide a reading during a
transient host rebuild until the next compatible binding. Whether such
rebuilds occur, and whether the reported lower-half artifact is instead
produced by Apple's own source layer, remains unverified.

## E-5: alpha/draw order and native relayout invalidation — source patch, unexecuted

### Two distinct paint/compositing branches, verified by source

Android's [ViewOverlay source](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/master/core/java/android/view/ViewOverlay.java)
states that the host draws its own children **before** its overlay, and
that overlay Drawables paint in insertion order. Its
`invalidateDrawable()` forwards invalidation to the host. Thus the
original Japanese word TextViews are drawn within the nested Apple
`FullWidthAlphaGradientFlexboxLayout` (including its `saveLayer`/`DST_IN`
gradient masks), while the ordinary Hangul reading foreground and the
early-soft-wrap reading foreground paint later from the outer holder's
`ViewOverlay`. The native terminal `ReadingView` is alpha-zero only while
its external foreground is ready; its *same measured Layout* supplies the
outer text. This separation remains intentional and is not altered here.

The same split also affects alpha: ordinary Hangul per-glyph opacity is
currently taken from the verified native word-to-Flex descendant path;
the outer foreground does not automatically inherit the Flex-to-holder
alpha or mask. In contrast, the internal-soft-wrap painter already
multiplies alpha from its native source to the holder. The existing
`linewide_alpha_path` diagnostic records the difference numerically,
but no matching-build trace has yet established whether the host
actually animates that missing shared alpha in the failing frames.
**Changing karaoke opacity or disabling Apple's native mask without that
evidence is deferred.** A mismatch conditional on a non-1 Flex alpha is
not evidence that the Japanese glyph's bright horizontal seam originates
in the reading overlay.

### E-5a: missed native *layout-position* invalidation

A concrete omission does exist in the read-only source trace. The
E-1e watcher established its paint baseline using only the **sum of
translationX/Y properties**. During a native Flexbox reflow, a child
`TextView` can move through ordinary `left/top` layout coordinates while
all translations stay exactly zero. The foreground itself already maps
the child with `holderRoot.offsetDescendantRectToMyCoords()` before each
draw, but the pre-draw watcher compared `(0,0)` against `(0,0)` and
could not explicitly invalidate a previously recorded foreground when
only those layout coordinates changed. `ReadingView.onLayout()` posts
`syncPaintLayer()`, but in the stable same-holder/same-size foreground
path, that method only synchronizes Drawable bounds and does not
unconditionally invalidate the existing overlay. A native soft-wrap
source can also be repositioned by its *own* host without a
`ReadingView.onLayout()` callback. This is a source-level missed
invalidation condition, **not proof** that a particular old video frame
retained those cached pixels.

The watcher now compares the **exact holder-content text origin used at
the last successful draw**:

`(mappedLeft + compoundPaddingLeft + additiveTranslationX,
  mappedTop + totalPaddingTop + additiveTranslationY)`.

The pre-draw callback uses the same mapped coordinate path and each
`TextView`'s current padding. Android 16's
[ViewGroup.offsetRectBetweenParentAndChild](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/core/java/android/view/ViewGroup.java)
adds descendant `left/top` and subtracts descendant scroll offsets;
the existing translation-only guard still handles transformations
separately and falls back to zero translation for unsupported
scale/rotation. Both actual holder foreground painters rebase the
watcher to their last **painted** origin after drawing. On a real position
transition it requests one Drawable/holder invalidation; steady
coordinates do not cause a perpetual repaint loop.

The native-only fallback watcher deliberately keeps `trackMotion=false`:
Android already moves that native TextView's own RenderNode, and only
its separate ownership-transition gate should trigger a repaint. No
new watcher, timer, native-layout listener, alpha mutation, shader
change, or text-bearing diagnostic is introduced. A single reusable
`Rect` per existing overlay watcher adds bounded coordinate mapping
work to pre-draw; its actual overhead still needs profiling at the
final gate.

Regression source cases were written **before** the production edit,
but neither red nor green could be executed under the user-imposed
final-only gate. They model a zero-translation native relayout (content
y=85→121), stable-frame suppression, rebasing after actual paint, and
the source-scroll/fractional-translation path. The original
translation-only and owner-transition cases remain in place. Android
RenderNode invalidation, final pixel placement, same-frame timing,
and effect on the historical lower-half artifact remain **unverified**.
Independent source review found no deterministic coordinate/API issue,
but noted a test-evidence boundary: these are **pure coordinate/gate
unit cases**, not Android runtime watcher tests. They would not catch a
future removal of the `offsetDescendantRectToMyCoords` call inside the
pre-draw listener, nor a dropped `onMoved` invalidation callback. The
final A–K gate must add/run a platform-backed watcher/overlay invalidation
case (instrumentation or a validated Android view harness) in addition
to these pure policy cases; this source patch cannot be marked verified
from the authored policy tests alone.

## E-6: original-height seam vs shared native alpha — source patch, unexecuted

### Separate old-video pixel observation from rendering ownership

Reinspection of the original `1000034205.mp4` at approximately 130s and
its nearby retained crops (`reference/frames/e130.xC6Io9/t02` through
`t05`) shows Japanese `触れるくらい` with **grey upper glyph portions and
bright lower portions** over successive frames. This is persistent
height-wise color separation in the **host-painted Japanese source**, not
proof of a one-frame stale Hangul overlay. The video predates these E
patches: it cannot identify the offending source renderer or validate the
candidate. Do not relabel the symptoms as fixed on the strength of a
different source build.

The actual Apple 6.5.3 `classes2.dex` provides a further cache-lifetime
detail beyond the earlier `saveLayer`/`DST_IN` trace:

1. `FullWidthAlphaGradientFlexboxLayout.w(Integer, LPg/l)` traverses
   `getFlexLines()`, checks its **top-mask SparseArray** for an existing
   key and, on a miss, creates/stores a top mask and **conditionally** a
   bottom mask (depending on the supplied Integer/predicate branch).
   It does not independently test both arrays. The stronger initial
   claim that both objects were always created was corrected in E-8.
2. Each `FullWidthAlphaGradientFlexboxLayout$a` constructor captures four
   immutable integer boundaries (`a`–`d`). Its drawn `Rect e` can be marked
   dirty and recreated from those cached values on a later
   `dispatchDraw`, even after a different Flex arrangement is measured.
3. `v()` explicitly clears both arrays. `onSizeChanged` and `setPadding`
   dirty cached drawing rectangles; they do not, by themselves, recapture
   a changed Flex line's four original constructor boundaries.
4. Our inserted full-width `ReadingView` is a **real Flexbox child**, so
   it can change current Flex lines after masks were computed. It does not
   call the host's private `v()` or `w()` directly. However, host
   controllers may clear/recreate masks during a normal lyric bind: there
   is **no measured evidence** yet that a reported frame used a stale key.

This identifies a plausible **mask-cache/row-layout divergence**, not a
proven seam mechanism. A horizontal shader alone cannot produce a stable
height-wise color split; a stale vertical mask rectangle/another native
clip is a better geometry-specific hypothesis. No private host caches,
mask shaders, colors, word order or hierarchy were modified by E-6.

### Source-proven conditional alpha divergence repaired

Android's outer holder `ViewOverlay` paints after its descendants, so it
does not inherit the nested Japanese Flexbox's `View.alpha`. The ordinary
`ReadingView.syncTimedHighlight()` previously multiplies the native
word-to-Flex alpha, **excluding the Flexbox and ancestors down to (but
not including) the holder**. Its untimed glyphs used alpha `1f` even if
the entire source Flexbox had a fractional fade. The earlier
`linewide_alpha_path` diagnostic and the rare soft-wrap painter already
tracked this second shared path, but regular foreground paint omitted it.

Example with two independently owned properties (conditional numbers,
not host-frame measurements): a timed Japanese word has alpha `0.25`,
the Flex-to-holder path has `0.5`, and the holder alpha is `1`. The
corresponding native word has effective alpha **`0.125`**, but the
ordinary Hangul overlay previously painted at **`0.25`**. An untimed
Hangul glyph was `1`, instead of inheriting the common `0.5` row fade.

An independent review rejected the first source candidate, which
multiplied the missing shared alpha into `AppleReadingKaraokeStyle`:

- `AppleReadingGlyphCoveragePolicy.offsets()` adds timing spans **only**
  where some native clock ownership exists. A completely untimed Hangul
  reading has **zero** such spans; punctuation is also unspanned. The
  first candidate therefore left those glyphs fully opaque.
- When the outer overlay is not ready, `ReadingView` becomes a **native
  Flexbox child painter** and already inherits the parent alpha. The
  first candidate additionally faded its timing spans, thereby
  double-multiplying source alpha during the fallback/reflow path.

Both faults are addressed by moving the **common** fade out of all text
spans and into the **outer foreground Drawable only**. Timed spans retain
their word-to-Flex alpha, while the foreground samples Flex-to-holder
`View.alpha` at paint time, excludes the holder (which already fades the
overlay), and wraps the **entire measured Layout** in a conditional
`Canvas.saveLayerAlpha` bounded by its existing holder hard clip. Untimed
syllables, punctuation and spaces now share the native row fade without
claiming their own karaoke clock. When `ReadingView` temporarily paints
natively, it does not enter this outer Drawable and receives no extra
fade. No layer is created for full alpha 255. An invalid/disconnected
hierarchy is neutral, not a forced blank.

The existing overlay pre-draw watcher also observes this shared path's
**quantized output alpha**. On a change, it invalidates the Drawable and
rebases the sample after the subsequent actual paint; unchanged/less
than one 8-bit channel changes cannot schedule an idle-frame repaint
loop. The path is sampled only for the ordinary outer foreground;
native fallback keeps its ownership-only watcher, and internal-soft-wrap
retains its existing complete-path span opacity (avoiding double fade).
The added layer exists only for *fractionally opaque* rows. Alpha zero
skips invisible glyph rendering and layer allocation but still registers
and rebases the existing watcher so a later alpha recovery can repaint.
Its GPU offscreen blending cost during fades remains unmeasured.

The source-authored tests now pin rendered full-layout layer alpha
`0→0`, `0.5→128`, `1→255`, invalid path→255, stable-frame suppression,
alpha-transition invalidation and sub-8-bit-change coalescing. They
exercise **pure policies only**, not actual Android layer pixels,
`ViewTreeObserver` dispatch or native-to-overlay fallback transitions.
**Red/green were not executed**, by the explicit final-only gate. The
actual host may fade with a paint layer, shader or RenderNode not
represented by `View.alpha`; the correction covers the **View.alpha
path**, not every host compositing mechanism. Pixel-level Japanese
clipping and real overlay-record timing require device verification.
`OnPreDraw` also requires a UI-thread traversal: a render-thread-only
alpha animation without one cannot be asserted to repaint this holder
every frame. This specifically needs the matching-device gate.

## E-7: 6.5.3 native mask-cache key divergence — source probe, unexecuted

The supplied Apple Music 6.5.3 `classes2.dex` gives a more specific,
read-only observation target than mask rectangles alone. In
`FullWidthAlphaGradientFlexboxLayout.w(Integer, LPg/l)`, the current
`FlexboxLayout.getFlexLines()` iterator obtains each `LCc/c;->o:I` key and
queries native `SparseArray O` before constructing a mask. A cache miss
creates a top entry in `O` and **may** also create a bottom entry in `P`
under that same key, depending on the native predicate branch.
The standalone nested mask stores immutable constructor geometry, while
subsequent marking of its mutable draw rectangle dirty does not recapture
those constructor boundaries. This is verified from the user-provided 6.5.3
DEX, **not** a claim that any old video frame actually drew a stale mask.

The new `linewide_host_mask_cache_keys` probe runs only inside the already
owner-checked, one-shot, posted `AppleHangulReadingForeground` wrapped-row
diagnostic. It reflects only `getFlexLines()`, `O` and `P` on the exact
6.5.3 class, and accepts `Cc.c.o` only on the expected native FlexLine type.
All lists are limited to 24 entries. A missing/unknown field, empty Flex
population, duplicate keys, or oversized collection makes `cacheKeyComplete=0`
and suppresses mismatch judgments. The probe reads but never mutates host
caches, forces a rebind, invalidates the native renderer, or triggers an
animation frame. The original gradient-mask diagnostic remains unchanged.

The new IPC event transports aggregate integers only:

| Field | Meaning |
|---|---|
| `flexLineKeys` | Number of currently observed Flex line keys (capped at 25) |
| `topCacheKeys`, `bottomCacheKeys` | Number of cached keys in native top/bottom arrays (each capped at 25) |
| `orphanTopKeys`, `orphanBottomKeys` | Cached keys missing from the *current* Flex population |
| `unpairedMaskKeys` | Size of the symmetric difference between top and bottom key populations; **informational only**, because bottom masks are conditional and a separate native callback can remove a top key alone (E-9) |
| `cacheKeyComplete` | 1 only when the entire key population was inspectable within the cap |

No individual key, lyric content, song ID, raw mask object, shader, or
unbounded row dump is transported. A missing cache mask for a current Flex
row is **not** reported as an orphan: Apple's `w()` can create gradients
only for selected rows. Conversely, an orphan key means a previously cached
entry is not in the observed current Flex rows; it does not establish
that this entry was painted during this frame. **Same-key stale constructor
geometry is not detectable by this key-only probe** and still needs a
same-build geometry/pixel correlation or a further independently justified
diagnostic. `cacheKeyComplete=1` means key data were readable, not that
Apple Music's glyphs are visually correct.

Pure regression source and rootless diagnostic privacy tests were authored
but deliberately **not run** under the user-specified final A–K test gate.
Android reflection, NPatch transport, runtime sampled keys, observed mask
reuse, the suspected horizontal seam, and any rendering improvement remain
unverified. Do not clear `O`/`P` or call private `v()` based on this source
probe alone. Its first actual same-build trace must be compared to native
line rectangles and old/new video frames before choosing a fix.

## E-8: 6.5.3 immutable same-key mask geometry — source probe, unexecuted

Independent register-level reinspection of the supplied 6.5.3
`FullWidthAlphaGradientFlexboxLayout.w(Integer, LPg/l)` corrected an
important E-6/E-7 interpretation: the bottom mask is **conditional**, not
guaranteed to accompany each top mask. In DEX branches where the optional
`Integer`/predicate is not taken, a top-only cache population can be
perfectly normal. E-7's `unpairedMaskKeys` is therefore not a defect count.

The exact constructor signature is
`FullWidthAlphaGradientFlexboxLayout$a(host, a, b, c, d)`, storing four
immutable integers. For each current native `Cc.c` Flex line in iteration
order, `w()` reads `o` (cache key), `g` (advance), and `h` (span). Let
`prefix` be the running sum of all preceding `g` values. The following
constructor invariants can be reconstructed **without knowing the caller's
optional Integer or predicate**:

| Mask | Immutable constructor field | Current-line expectation |
|---|---|---|
| Top | `a` | `prefix` |
| Top | `c` | `o` |
| Top | `d` | `o + h - 1` |
| Bottom (if present) | `b` | `prefix + g` |
| Bottom (if present) | `c` | `o` |
| Bottom (if present) | `d` | `o + h` |

Top `b` and bottom `a` depend on a selected extent that can change with
the native caller; they are **not** compared. A false equality claim here
would be worse than a deliberately incomplete diagnostic. The arithmetic
uses checked `Long` values and refuses to judge any unrepresentable,
duplicated, unknown, absent or over-24-element native population.

The additional one-shot `linewide_host_mask_immutable` event reflects only
the exact known 6.5.3 `Cc.c` rows and `FullWidthAlphaGradientFlexboxLayout$a`
cache objects. Its numeric-only transport fields are:

- `liveFlexLines`, `topStoredMasks`, `bottomStoredMasks`: bounded (up to 25)
  source and cache population counts
- `comparedTopMasks`, `comparedBottomMasks`: live-key entries with a complete
  immutable field snapshot
- `topEdgeMismatch`, `bottomEdgeMismatch`: distinct cached masks contradicting
  one or more DEX-proven expected fields, **not** observed clipped pixels
- `incomparableMasks`: valid cached entries without a current Flex-line key
- `immutableComplete`: 1 only if all native fields/keys/prefix arithmetic
  were readable and within the caps; not a frame-level success verdict

No raw key, saved coordinate, lyric, song metadata, mask object or view
identity leaves the Apple Music process. The E-8 IPC stage has an explicit
field-specific allowlist: even numeric coordinates allowed by unrelated
diagnostic stages are discarded here. A mismatch can establish a
**same-key constructor-vs-current-line inconsistency at the sample time**,
but still cannot tell which pixels Apple actually drew, whether a controller
was mid-rebind, or whether the old white seam came from this mechanism.
Conversely, zero mismatches cannot prove absence of clipping due to other
host effects. No `v()`, `w()`, native `invalidate()`, cache rewriting or
shader manipulation was added. Pure regression and rootless-privacy test
sources were authored, **not executed**, by the user's final-only gate.

The authoritative opcode-format cross-check is the Android Open Source
Project's [Dalvik instruction format](https://source.android.com/docs/core/runtime/dalvik-bytecode),
used together with the user's exact 6.5.3 DEX rather than generic decompiled
names. A matching-build Android trace/pixel correlation remains necessary.

## E-9: native mask lifecycle across full/partial bind — DEX audit, unexecuted on device

**New source-level finding:** Native mask invalidation has two different
mechanisms. In the user's exact Apple Music 6.5.3 `classes2.dex`, method
`FullWidthAlphaGradientFlexboxLayout.v()` clears both `SparseArray O` and
`SparseArray P`. In contrast, `onSizeChanged()` and `setPadding()` iterate
existing mask objects and set their mutable `j` dirty flag; neither
deletes/reconstructs the cache entries. `dispatchDraw()` recalculates
the cached `Rect e` and gradient shader for dirty entries, then clears
`j`. The immutable constructor fields `a`, `b`, `c`, `d` do **not** change
during that shader rebuild. Thus **dirty shader != fresh geometry**.

### Direct callsite evidence

The new read-only [DEX audit script](../../scripts/audit_apple_lyrics_mask_lifecycle.py)
reads method/field IDs and instruction widths (including payloads) without
unpacking or modifying the APK. Run it for **all four** original DEX entries:

```sh
python3 scripts/audit_apple_lyrics_mask_lifecycle.py ORIGINAL_6_5_3.apk classes.dex
python3 scripts/audit_apple_lyrics_mask_lifecycle.py ORIGINAL_6_5_3.apk classes2.dex
python3 scripts/audit_apple_lyrics_mask_lifecycle.py ORIGINAL_6_5_3.apk classes3.dex
python3 scripts/audit_apple_lyrics_mask_lifecycle.py ORIGINAL_6_5_3.apk classes4.dex
```

| Entry | Decoded methods | Unparsed methods |
|---|---:|---:|
| `classes.dex` | 48,974 | 0 |
| `classes2.dex` | 51,512 | 0 |
| `classes3.dex` | 50,349 | 0 |
| `classes4.dex` | 36,548 | 0 |

Direct invokes targeting native `v()` and `w()` in `classes2.dex`:

| Consumer | `v()` clear offset | `w()` populate offset | Source interpretation |
|---|---|---|---|
| `player.A.g0` | `+0027` | — | `removeAllViews()` immediately precedes the cache clear |
| `player.A.p` | `+1247` | `+1250` | Clear, then populate for one measured bind branch |
| `player.A.p` | `+1458` | — | Remove views and clear in another branch |
| `player.A.p` | `+1619` | `+1622` | Clear, then populate for another bind branch |
| `player.A.q` | **none** | `+0406`, `+0463` | Measures the existing layout and calls `w()` without a direct `v()` in this method |
| `PlayerLyricsViewFragment$b.invoke` | `+0012` | `+0016` | Explicit fragment callback clear, then populate |

The scanner finds **five direct `v()` callsites** and **five direct
`w()` callsites** in the four DEX files; it does not resolve reflection,
virtual runtime dispatch, app interaction order, or which branch a
particular device frame took. `A.q()` having no direct clear does **not**
prove there was no earlier clear by its caller. It does show that
`w()` is not universally guarded by `v()` in its immediate call path.

The cross-DEX field scan found another less obvious invalidation route:
`classes.dex` `LV2/m1.invoke` reads `O` at `+0052`, then conditionally
calls `SparseArray.remove` at `+0056` with the `c` field of the last TOP
mask, after a `removeView()` operation. That callback does **not**
directly remove the matching entry from `P`. Hence a BOTTOM-only
cached key can also result from an actual Apple-owned partial removal;
it is not, by itself, a signature of stale geometry or a rendering bug.
Both top-only and bottom-only key asymmetries must remain informational.

There is a second important constructor-only path: in `w()`, the
`SparseArray O.get(o)` hit at offset `+0038` follows a nonnull branch
to `+0045`, whose `goto` jumps to the next Flex line's size-advance
at `+0122`. This **skips the entire `P` creation branch**, even if a
later invocation supplies different optional caller arguments. On an
`O` miss, the TOP constructor is inserted at `+0095`; the BOTTOM
constructor is only inserted at `+0119` if the conditional branch at
`+0098` allows it. A TOP-only population is valid in its original
call context, but a later request for BOTTOM under the same key cannot
populate that missing entry via `w()` alone; a prior `v()` would be
needed. Whether Apple Music actually uses such a later request without
resetting is **not yet established**.

### What this does and does not change

- **No renderer change in E-9.** Rebuilding masks after injecting a
  ReadingView might be tempting, but the caller's optional Integer and
  predicate affect constructor fields: synthesizing them could itself
  introduce a clipping or fading regression.
- E-7 `unpairedMaskKeys` remains informational. E-8 immutable mismatch
  is stronger evidence than key-population counts, but neither alone
  proves which native clipping mask was drawn on an observed video frame.
- The new scanner is a developer investigation aid only; the original
  Apple Music APK remains outside git and no new app hook or per-frame
  observer was added.

At the final A–K gate, pair the existing E-7/E-8 privacy-safe samples
with **the same built APK's** controlled sequence: fresh lyric bind,
internal word wrap, short-to-long reflow, seek/scroll, recycled holder
and return to the earlier line. Compare whether top-only populations
and immutable edge mismatches track the actual white seam, lower-half
persistence or fade changes. If the one-shot samples cannot resolve the
exact `p`/`q` ordering or the intermediate `j` dirty state (**which
E-7/E-8 do not export**), first design a separately bounded, debug-only
lifecycle measurement for that final gate rather than guessing or
clearing caches in the production paint path.

## E-10: 6.5.3 actual draw-Rect projection and horizontal shader — unexecuted

Register-level review of the *original* 6.5.3 `FullWidthAlphaGradientFlexboxLayout.dispatchDraw(Canvas)`
resolved the mutable `Rect e` construction, rather than guessing from
`Rect` field names. Its entry gate requires a non-GONE view, positive
width/height and, critically, **a nonempty TOP SparseArray `O`**. If
`O` is empty, the method goes directly to `super.dispatchDraw`, even if
the BOTTOM cache `P` still contains masks. E-9 proved that Apple-owned
`LV2/m1` can remove an `O` key alone; this combined state is therefore
possible from host code, but its occurrence in the user's video is unknown.

For every cached TOP/BOTTOM object with dirty flag `j=true`, the host
recomputes `Rect e` from its existing immutable constructor `a`,`b`,
the current host size and padding. Let `W/H` be current host width/height,
`T/B` be current top/bottom padding. The exact register-backed branch is:

| Rect component | 6.5.3 `dispatchDraw()` value |
|---|---|
| left | `0` |
| top | `a > 0 ? a + T : 0` |
| right | `W` |
| bottom | `b + T == H - B ? H : b + T` |

`Rect.set(0,top,W,bottom)` is called at instruction offset `+0112`.
The host constructs `LinearGradient(0f,top.toFloat(),W.toFloat(),
top.toFloat(),colors,positions,CLAMP)` at `+0134`: **horizontal
interpolation**, despite the rectangle's vertical top/bottom edges.
After setting the shader, the host sets `j=false`; during the masked
layer pass, it draws only rectangles with `right>left && bottom>top`
using `DST_IN`, so a zero/negative-height rectangle is skipped.
The Android platform defines `DST_IN` output alpha as destination alpha
multiplied by source alpha, not a literal white stripe:
[PorterDuff.Mode](https://developer.android.com/reference/android/graphics/PorterDuff.Mode),
[LinearGradient](https://developer.android.com/reference/android/graphics/LinearGradient).

This identifies a previously unmeasured source-level distinction:
E-8 detects stale **immutable** mask constructor fields relative to
current Flex lines. E-10 can detect a stale **mutable draw rectangle**
relative to those same constructor fields and the host's *current*
padding/size. Neither proves actual shader alpha at a glyph pixel.

The debug-only, existing one-shot owner/post-draw path now includes a
third independent stage, `linewide_host_mask_rect_state`. Only the
verified 6.5.3 `FullWidthAlphaGradientFlexboxLayout$a` fields
`a`,`b`,`j`,`e` are copied after verifying that the immutable `k`
owner points to this exact host; no host method is called to rebuild masks.
Input populations are capped at 24 per cache. Its rootless IPC accepts
only the following aggregate fields (in addition to `build`/`sample`):

| Field | Interpretation |
|---|---|
| `maskRectTopEntries`, `maskRectBottomEntries` | Bounded native cache populations, including top-only or bottom-only states |
| `maskLayerActive` | Whether the *DEX entry conditions* for the mask layer are currently met, not proof the frame reached it |
| `maskRectCleanCompared` | Masks with `j=false` whose expected `Rect` can be computed with checked arithmetic |
| `maskRectDirty` | Masks waiting for shader/Rect rebuild (`j=true`); never judged as clean or stale |
| `maskRectMismatch` | Clean stored Rects contradicting the DEX formula at snapshot time; not a measured clipped-pixel count |
| `maskRectEmpty` | Compared clean Rects without positive area, which the host draw loop skips |
| `maskRectUnresolved` | Clean constructor arithmetic that overflows 32-bit range and cannot be compared safely |
| `maskRectComplete` | 1 only if the layer is eligible and every mask was readable, clean and arithmetically comparable; mismatches may still exist |

If any native field, cache class or collection is unavailable, or the
population exceeds the cap, the stage refuses a complete verdict.
Unknown original DEX semantics (including integer overflow) are **not**
approximated by wrapping values. No raw coordinates, cache keys, gradient
colors/stops, lyric text or object identities are carried over IPC;
globally allowed coordinate fields are specifically excluded from this
stage. There is no new work on a normal animation frame or in a
release build; the existing wrapped-row debug diagnostic gate invokes it.

The pure-policy and IPC regression sources cover top clamping, the exact
bottom-padding expansion, stale clean Rects, dirty Rects, no TOP mask,
empty Rects, arithmetic overflow, field filtering and population caps.
**They are authored but not executed** under the user's final A–K gate.
`maskRectMismatch > 0` can also reflect an intervening layout/size change
between draw and posted observation, so the actual frame, capture timing,
`j` state, E-7 keys and E-8 constructor results must be correlated before
diagnosing a rendered seam or choosing a renderer change.

## E-11: 6.5.3 gradient-array and animation state provenance — read-only DEX audit

The nested native mask has more state than E-8's immutable bounds and
E-10's mutable drawing rectangle. An exhaustive **direct DEX reference**
scan with `scripts/audit_apple_lyrics_mask_lifecycle.py ORIGINAL.apk
classesN.dex --shader` visited all four DEX entries without decoding
gaps (48,974 / 51,512 / 50,349 / 36,548 methods, respectively;
`bad_methods=0` in every entry). This deliberately reuses the E-9
opcode decoder and retains its no-argument lifecycle mode.

Register-level facts from the pinned `classes2.dex`:

| Method / offset | Observed effect |
|---|---|
| `mask.<init>` `+0038`–`+0042` | Default `g=R`; `R` is an **opaque-black two-color array** (`0xff000000`, twice), default stops `h=null`, dirty `j=true`; `f` uses `DST_IN` |
| `mask.a(Z)` `+0000`–`+0008` | Sets scalar `i` to `1f` or `0f`; does **not** directly set `j` or call invalidate |
| `mask.b([I,[F,Float)` `+0005`–`+0052` | Rejects fewer than two colors or mismatched non-null position count, stores color-array `g`, stop-array `h`, optional scalar `i`, sets `j=true`, and invalidates the owning host |
| `host.dispatchDraw` `+0067`–`+0140` | On `j=true`, reconstructs `Rect e` and the **horizontal** `LinearGradient(g,h)`, then clears `j`; neither the scalar `i` nor `mask.a(Z)` is consulted in this draw method |
| `host.dispatchDraw` `+0161`–`+0213` | Makes one native child layer, then draws each positive-area TOP/BOTTOM `Rect` with `DST_IN` and restores the layer |

`i` participates in **controller decisions**, not as an automatically
applied `Paint.alpha` in the native mask draw. In particular,
`player.A.i0` reads `i` at `+0225`/`+0232`, and `player.q.invoke`
reads it at `+0119`/`+0130`/`+0148`. Labelling `i=0` as “no
visible mask” without tracing that controller would be a category error.
An initially opaque `R` mask also must not be counted as a transparent
gradient merely because its drawing Rect crosses a Japanese ink box.

Cross-DEX scan found **16 direct `mask.b` callsites** and **6 direct
`mask.a` callsites**, all in `classes2.dex`; construction has 2 direct
sites, both in native `w()`. The `b` writers include
`player.A.b0`, `player.A.i0`, `player.A.p`,
`player.A$o.onAnimationUpdate`, `player.D.onAnimationUpdate`,
`player/fragment/j0.onAnimationUpdate`, and other controller closures.
The `A$o` and `D` callbacks explicitly use `ArgbEvaluator` and pass
the resulting color array into `mask.b`, preserving the mask's existing
stop array `h`; these color transitions are not merely scalar alpha
fades. The fragment's `j0` callback calls `A.q0` to generate a four-stop
array and passes it to `b`. The exact animated frame colors/stops and
their relation to the user's white seam have **not** been sampled.

For the audited nested type, the direct field references show `g`
assigned only in its constructor and `b`, `h` assigned in `b`, and `j`
written in its constructor, `b`, `dispatchDraw`, `onSizeChanged` and
`setPadding`. This is a direct field-reference inventory, **not**
whole-program proof against array aliasing, reflection, native callers,
indirect dispatch, callbacks racing a posted sample or dynamically
modified `Paint` state. The old frame captures predate these patches
and do not contain an actual native shader-alpha sample.

Thus E-11 deliberately made **no new Android runtime probe and no host
rendering change**. The next discriminating observation must distinguish
an opaque default gradient, an animated partly transparent gradient,
a dirty shader awaiting rebuild, and two such rectangles overlapping;
it must still not infer a bright horizontal glyph seam from a count.

## E-12: distinguish repeated native DST_IN candidates from opaque masks — source probe, unexecuted

E-11 established that **a mask rectangle is not necessarily a fade**:
newly constructed masks begin with two opaque `0xff000000` colors; the
controller can later replace `g`/`h` and invalidate the view via `b`.
On the other hand, the 6.5.3 `dispatchDraw()` makes **one** offscreen
layer, draws its source children, then paints each nonempty TOP/BOTTOM
mask with a distinct `DST_IN` `drawRect`. The same on-layer destination
region can therefore receive more than one such alpha operation if the
Rect geometries overlap. Android's documented
[`Canvas.saveLayer`](https://developer.android.com/reference/android/graphics/Canvas)
and [`PorterDuff.Mode.DST_IN`](https://developer.android.com/reference/android/graphics/PorterDuff.Mode)
give the underlying alpha-compositing model. This proves neither that
an overlap happened in the user's recording nor that a horizontal white
stripe was produced: a fully opaque mask leaves its destination alpha
unchanged, and a nonopaque stop could be at a completely different X.

The new `AppleNativeMaskLayerCompositionPolicy` describes *potential*
multi-mask attenuation using the smallest observable state without
calculating an arbitrary representative pixel. It ignores dirty masks
(their `Rect e`/shader may be rebuilt before the next actual draw),
clean masks lacking a `Paint.shader`, masks with malformed color/stop
arrays and zero-area rectangles skipped by Apple's `drawRect` branch.
It counts a pair only for a **strict positive-area X/Y overlap**, once
per unordered pair of clean, valid, shader-present rectangles. A pair
can be a translucent candidate only when **both** participants have
at least one color with ARGB alpha below 255. Default null stops are
allowed, as in Apple's original constructor. Non-null positions are
checked for equal length, finite, normalized [0,1] and nondecreasing
order; an anomaly prevents a complete state verdict. These checks
are diagnostic conservatism, not a claim that Apple's `b()` validates
anything beyond its actual color/position length checks.

The existing one-shot wrapped-host, post-draw callback gains a fourth,
`BuildConfig.DEBUG`-only stage `linewide_host_mask_composition`. It
reflects the same exact 6.5.3 TOP/BOTTOM SparseArrays and their verified
owner, copies at most 24 mask snapshots per cache and 32 color/stop
entries per mask, and reads only `e`, `f`, `g`, `h`, `j`, `k`. It neither
recomputes shaders nor invokes native lifecycle methods. The rootless
diagnostic emits just ten unsigned numeric fields alongside
`build`/`sample`:

| Aggregate field | Meaning and limitation |
|---|---|
| `compTopEntries`, `compBottomEntries` | Cache populations (saturated at 25); an empty TOP disables the native mask layer |
| `compDrawableRects` | Clean, shader-present masks with valid stops and positive area intersecting the host save-layer bounds (E-16) |
| `compOverlapPairs` | Number of unordered strict Rect intersections *inside* the host save-layer bounds (E-16) |
| `compTranslucentRects` | Such Rects whose stored color array has a nonopaque ARGB stop; **not** measured drawn alpha |
| `compTranslucentPairs` | Intersecting pairs where both stored arrays have some nonopaque stop, **not** known co-located X-space attenuation |
| `compDirtyEntries` | Masks whose `j=true` means pending draw-state refresh; omitted from the overlap comparison |
| `compMissingShaders` | Clean masks with no `Paint.shader`; omitted from the overlap comparison |
| `compStopAnomalies` | Clean, shader-present masks with malformed color or non-null stop arrays; omitted from the overlap comparison |
| `compComplete` | 1 only with active layer, both caches fully read within cap and no dirty/missing/malformed states; empty Rects are still understood |

No coordinate, cache key, raw color integer, stop float, image, lyric or
song identity is sent. Even previously globally allowed fields such as
`readingTop`, `inkBottom` or `nativeMaskEntries` are filtered out of
this stage; an exact 12-field IPC contract test was authored first.
Pure synthetic test sources cover opaque-vs-translucent overlaps,
strict edge touching, empty Rects, dirty entries, missing shader,
malformed stops, no top/unknown/excess masks and invisible hosts.
**No JVM test, Gradle build, APK or device measurement was run.**

An E-12 `compTranslucentPairs>0` at a matching-build problem frame
would narrow the experiment to overlapping active masks and their
actual shader X positions. `compTranslucentPairs=0` with
`compComplete=1` would rule out **two** simultaneous *stored-array*
transparent candidates in the sampled cached state, but not a single
gradient, stale shader due aliasing, background/compositor layers,
or a differing render-thread frame. E-7/E-8/E-10 samples must be
correlated before making a causal statement.

## E-13: exclude never-drawn cached masks from E-4 glyph-edge evidence — source diagnostic correction, unexecuted

Re-examining both original 6.5.3 methods exposed a **source-proven
diagnostic false-positive path** that was not fully corrected by
E-10/E-12's independent new stages:

1. `getAllMasks()` at `+0000`–`+0063` enumerates TOP `O` and BOTTOM
   `P` whenever either cache has entries. It can therefore return one
   or more **BOTTOM-only** masks when `O.size()==0`.
2. `dispatchDraw()` at `+0029`–`+0037` does not enter the masked
   `saveLayer` at all unless `O.size()>0`, regardless of `P.size()`.
   It also needs a non-GONE, positive-size host.
3. The earlier `linewide_host_gradient_mask` (E-2a/E-4) independently
   intersected *every* positive-area rectangle from `getAllMasks()`
   with source ink boxes. In the P-only state, this could produce
   `maskEdgeInkCells>0` or `maskLineEdgeRows>0` **when no native mask
   was drawn**. A pending `j=true` rectangle could similarly report
   a stale edge before its next shader/Rect rebuild.

This is a proven problem in the **diagnostic's evidence classification**,
not proof that the player's shader itself is wrong. E-13 introduces
`AppleNativeMaskLayerDrawGatePolicy.eligible()` as the shared precise
precondition used by E-10's Rect stage, E-12's alpha-overlap stage and
E-4's source-ink intersection. E-4 now retains the real
`nativeMaskEntries` total (including P-only and dirty entries) but
includes only same-owner, clean, positive-area, layer-eligible masks in
`maskRectCount`/edge comparisons. Therefore, any excluded cached entry
makes the old full-population `maskGeometryComplete` and/or
`maskLineGeometryComplete` false instead of giving a false all-clear.
If `SparseArray O` cannot be read, those completeness metrics are
always false even if `getAllMasks()` happens to return an empty list.

This change cannot tell whether a dirty cached mask will later become
visible: it correctly *defers* that inference. It does not change any
actual native draw, mask cache, shader, app text or IPC field names.
New unexecuted pure tests pin the P-only/TOP-only gate,
GONE/zero-size states, edge-touch, dirty/zero-area exclusion and the
resulting coverage-incomplete condition.

For the final A–K gate, correlate E-13's corrected E-4 edge evidence
with E-10's `maskLayerActive`, E-12's `compComplete`, and a live frame
containing the native Japanese half-white boundary. In particular,
reproduce the original `LV2/m1` TOP-only removal path if the device
trace reports P-only cached masks, without forcibly clearing them.

## E-14: separate `Canvas.saveLayer` Paint Q provenance — original DEX audit only

`FullWidthAlphaGradientFlexboxLayout.dispatchDraw()` sends its distinct
`Q:Landroid/graphics/Paint;` field to `Canvas.saveLayer` at DEX offset
`+0157`–`+0161`, **before** it draws the children and applies the O/P
`DST_IN` mask `Paint` instances. This is a different possible source of
layer-wide alpha/color filtering than the individual gradient `f`
instances. It warranted checking instead of treating E-12's candidate
overlaps as the only possible source of the reported vertical split.

A new optional `--layer` mode in the same read-only DEX instruction
walker searched **all four** pinned Apple Music 6.5.3 DEX entries for
direct calls to `getCanvasLayerPaint()` and `setCanvasLayerPaint(Paint)`
and direct accesses to `Q`. The complete source scan returned:

| Original DEX | Decoded methods | Bad methods | Direct Q refs / accessor calls |
|---|---:|---:|---|
| `classes.dex` | 48,974 | 0 | None |
| `classes2.dex` | 51,512 | 0 | Three Q field instructions; **zero** accessor calls |
| `classes3.dex` | 50,349 | 0 | None |
| `classes4.dex` | 36,548 | 0 | None |

All Q field instructions are in the host itself: the `dispatchDraw`
`iget-object` (`+0157`), the getter `iget-object` (`+0000`), and the
setter `iput-object` (`+0000`). There is **no direct field write in a
constructor** or any other method, and no direct `invoke-*` caller of
either accessor in the four dexes. Consequently an ordinary untouched
instance's Q is its default `null`, and no ordinary direct bytecode
in the original 6.5.3 APK sets a separate save-layer Paint. This
**weakens the Q-paint hypothesis** as a cause in the unmodified app; it
does not prove that a given live host has Q=null. Reflection, an
external hook, native code, mutable aliasing after an indirect setter,
or instrumentation may still change runtime state.

The `Q` scan is **read-only** and no new probe, native renderer
mutation, test execution or APK build was introduced. If an A–K device
frame later shows a mismatch between E-12 candidates and actual
transparency, inspect Q by a tightly scoped, privacy-safe read only
after verifying the exact host/runtime class; do not add unconditional
per-frame reflection now. Save-layer compositing cannot be assigned a
pixel-level cause from DEX callsites alone.

## E-15: animator writer families and horizontal-gradient stop provenance — source-only

Follow-up register-level inspection of the original 6.5.3
`classes2.dex` narrowed the **16 direct `mask.b([I,[F,Float)` callsites**
to several distinct state-update families. These are separate from
E-11's six `mask.a(Z)` calls, which only update the controller scalar
`i` and do not mark the mask dirty on their own.

| Writer family | Original callsite(s) | What the DEX actually shows |
|---|---|---|
| Color animators | `player.A$o.onAnimationUpdate +0096`, `player.D.onAnimationUpdate +0096` | Each reads a `ValueAnimator` Float, uses `ArgbEvaluator.evaluate` to update its private `int[]` in place, then calls `b(animatedColors, mask.h, null)`; both reuse the current position-array reference |
| Stop/position animators | `player.u +0077`, `v +0037`, `w +0037` | Each derives a new four-stop float array from `A.q0(F,F,Z)` and calls `b(storedColors, newStops, optionalFloat)`; `u` can pass a boxed Float, `v/w` pass null |
| Fragment top-mask animator | `player.fragment.j0 +0068` | Builds stops via `A.q0` and fetches the mask at `O.get(1)` from the TOP cache, then calls `b(fragmentColors, newStops, null)`; this one callback is specifically tied to TOP key 1, not every mask |
| Controller/bootstrap | `player.A.b0` ×3, `A.i0` ×1, `A.p` ×1 | Assigns color/stop arrays and sometimes boxed controller values during row state preparation and binding; some paths call `A.p0/r0/q0` |
| Lambda/other dispatch | `player.f`, `k`, `l`, `p`, `PlayerLyricsViewFragment.u2` | Calls `b` from state callbacks; several use resting colors/optional Float state rather than animated position interpolation |

`A.p0(Z)` and `A.r0(Z)` encode **four-element Float stop arrays**
using static DEX `fill-array-data` payloads. In the two boolean
branches they alternate the complementary nondecreasing patterns
`[0, 0, 0, 1]` and `[0, 1, 1, 1]` (reversed between `p0` and `r0`).
`A.q0(F,F,Z)` constructs four positions programmatically from two
floating-point inputs and a direction flag. The actual host
`dispatchDraw` still creates a **horizontal** shader from `(0, top)`
to `(width, top)`, so the stop arrays select an X-axis alpha transition;
they do not directly identify a horizontal Y-axis cutoff through a
glyph. A cached rectangle top/bottom crossing a glyph is a separate
geometry hypothesis.

The supplied pre-change video has a distinct visual case: in the
existing retained `e130.xC6Io9` frame sequence, the Japanese source
`触れるくらい` looks bright only across the **lower part of the glyphs**
while the Korean reading below stays at its own baseline. Frames
`t02`/`t03` visibly retain a horizontal bright/dim boundary. The
observation establishes a *visual symptom in the supplied recording*,
not whether any particular mask or animator was active. The recording
predates E-11–E-15 source edits and has no synchronized native mask
cache trace or known same-build diagnostic IPC event.

**Interpretation boundary:** A successfully decoded direct callsite
proves that the controller can supply these arrays; it does not prove
which callback ran on the reported frame, that `ArgbEvaluator` outputs
have a nonopaque alpha component, that `q0`'s live values met all
E-12 conservative validity checks, or that the stored arrays exactly
match the rasterized `Paint.shader` after aliasing or an in-flight
invalidate. `E-12` samples **candidate** alpha and overlap only;
`E-13` gates geometric intersections against what `dispatchDraw`
could have drawn. Neither is a pixel decoder.

For the final A–K device trace, capture one same-build problem frame
with the bound native source line, `maskLayerActive`, immutable/cache
coverage, draw-Rect dirty/mismatch totals, E-12 `comp*` aggregates,
and the relevant actual player/fragment animator phase. Compare the
native Japanese source edge separately from the Korean reading
baseline. A one-shot post-draw report is not frame-perfect: align the
reported generation and timestamps instead of calling a video frame
and a future diagnostic sample identical.

No application behavior was changed in E-15; this is an original-APK
read-only audit and a documentation checkpoint. No tests or builds ran.

## E-16: ignore wholly off-host mask overlaps — diagnostic correction, unexecuted

The original `dispatchDraw()` passes a rectangle from `(0,0)` to
`(width,height)` as the bounds to `Canvas.saveLayer()`. The Android
[Canvas reference](https://developer.android.com/reference/android/graphics/Canvas)
describes the bounds as the maximum size the offscreen render target
needs, not as a separately sampled pixel/clip guarantee. This is
sufficient to distinguish a **host-visible overlap candidate** from
two masks whose only intersection is wholly outside the host's
offscreen target region, but it does not let us reconstruct the
inherited GPU Canvas clip.

Before E-16, E-12's `compOverlapPairs` counted a pair such as two
Rects extending below the host that touched *only below its height*.
That pair could inflate suspected visible alpha stacking even though
the only common region lies outside the requested save-layer bounds.
E-16 implements a small pure
`AppleNativeMaskViewportPolicy.visibleArea(rect,width,height)`
intersection and changes E-12's composition comparisons to use
these host-bounded *candidate areas*. The public aggregate field
names and numeric-only IPC contract remain unchanged. This correction
does not infer pixel alpha: other Canvas clips and actual shader stop
positions can still shrink the visibly affected region.

E-4's stricter E-13 edge candidates now also exclude masks that have
no area in the host bounds. Crucially, a partly visible mask keeps its
**original cached Rect coordinates** for native glyph-edge checks;
E-16 does not invent an artificial top/bottom mask boundary by
clamping the original edge to 0 or host height. Filtered entries
still contribute to `nativeMaskEntries`, so full geometry coverage
remains false when a cached entry is not comparable.

New unexecuted tests distinguish: two translucent masks whose only
overlap is below the host, a pair still overlapping inside the host,
edge-touch at the host border, masks entirely outside on different
sides, and a partially visible Rect whose original negative edge
must survive the diagnostic's candidate selection. No native shader,
cache or geometry was changed, and no test/build/device gate ran.

## E-17: distinguish an unsampled host from an all-clear; video brightness baseline

The source's actual probe-lifetime controls matter for E-12/E-16
interpretation:

1. `AppleNativeGradientMaskProbeGate` is **one-shot per foreground
   owner**. It only queues when a wrapped/multirow native shape is
   detected and records it using `holderRoot.post`, then marks itself
   submitted on a live owner. It does **not** wait for a visual
   half-white glyph boundary and does not record every mask frame.
2. `AppleLyricUiRuntimeProbe.recordLazy()` applies a **separate
   process-lifetime, per-stage Fibonacci checkpoint**: event ordinals
   `1,2,3,5,8,13,21,34,55,89,144,233`, then multiples of 233.
   Thus the fourth successfully submitted eligible foreground can
   permanently expend its one-shot gate while its E stage itself
   emits **no event**. The gate's `isSubmitted` is not proof that IPC
   delivered anything. This is an intentional bounded sampling budget
   but a real coverage limitation for a rare defect.
3. E-10 `linewide_host_mask_rect_state` and E-12/E-16
   `linewide_host_mask_composition` are explicitly guarded by
   `BuildConfig.DEBUG`. All rootless diagnostic broadcasts are also
   guarded by DEBUG, even though the original log formatting exists
   in both build types. The final reproduction must use an
   appropriately signed/identified **diagnostic-enabled** build if
   these stages are needed. A release build lacking their IPC is
   not negative mask evidence.
4. Each stage may retain at most 12 allowlisted numeric IPC fields.
   The owner, source words, cache keys, exact mask rectangles/colors,
   song IDs and actual lyric strings are **not** transported. A
   `compComplete=0`, `maskRectComplete=0` or missing E stage is
   *inconclusive*, not an all-clear or a defect by itself.

### Quantified pre-change frame observation

The retained `e130.xC6Io9/t02.png` crop of the supplied original video
is 620×650. The native Japanese glyph row visually changes from dim
upper ink to bright lower ink with a nearly horizontal boundary near
the row's middle, while its Korean reading remains a distinct row.
For an inspection-only pixel-count cross-check, within x=12..379 and
the selected upper/lower intervals:

| Crop rows (inclusive) | Pixels with `min(R,G,B)>125` | Pixels with `min(R,G,B)>200` |
|---|---:|---:|
| Upper glyph interval y=488..518 | 936 | 0 |
| Lower glyph interval y=520..540 | 2,612 | 2,113 |

These simple 8-bit RGB threshold counts were computed from the
*existing pre-change PNG*, not from the native framebuffer, and use
neither a text recognizer nor a decoded player clock. Different row
heights mean the counts are **not** normalized per glyph; anti-aliasing,
animated highlight and background gradients all affect thresholds.
They nevertheless confirm the observation that white-level pixels in
this chosen ROI are concentrated below the horizontal band. Adjacent
`t03`/`t06` crops show the line at different scroll positions; their
fixed-Y pixel counts must not be compared as if the view were static.
No pixel threshold establishes a particular mask's causal role.

### Final A–K device capture interpretation protocol

- Preserve the **same** module build-run marker, 6.5.3 host APK
  identity, playback point, active row and holder generation locally.
  Distinguish the pre-change original video from new diagnostic APK
  frames. Do not emit song text/IDs or raw cache keys over rootless IPC.
- Start the controlled run in a fresh app process and reproduce both
  the multirow/wrapped row and the bright-lower/dim-upper Japanese
  frame. Log the *presence* of each E stage and, since E-28, the **shared
  posted-callback capture** in its `sample` field (the per-stage ordinal
  still controls sparse work, but is no longer the exported join key).
  If a checkpoint was skipped, capture a new eligible owner at the
  next approved checkpoint rather than treating missing data as zero.
- Pair E-4 source-edge (`maskEdgeInkCells`, `maskLineEdgeRows` and their
  completeness flags), E-7/E-8 key/immutable agreement, E-10 cached
  Rect/dirty state, and E-12/E-16 host-visible composition aggregates.
  Their single posted snapshot is **not** guaranteed to be the exact
  hardware-composited video frame; align the time/holder and note any
  slippage.
- If E-4 has a positive, complete edge intersection but E-12 has no
  translucent candidate, investigate an **opaque Rect boundary** and
  native karaoke layering before changing Apple's shader. If E-12
  reports translucent overlap, treat it as an *X-space hypothesis*,
  requiring an actual matching-frame alpha check. If E-7/E-8/E-10
  have incomplete/dirty state, first obtain a complete post-draw
  same-holder sample. No single metric alone proves the source of the
  half-white line.
- Run the user-visible A–K reproduction in the single permitted final
  gate, including release-equivalent rendering after the diagnostic
  capture. A debug-only probe or high-contrast crop cannot certify
  released performance or clipping behavior.

E-17 changes **documentation only**. The bounded sampler, native
renderer, original APK, tests and APK-build gate remain untouched.

## E-18: offline sanitized mask-stage correlation — helper authored, unexecuted

The final A–K gate needs to combine the **five independently
sampled/filtered** E-stage aggregates without silently replacing
missing values with zero. The new standard-library-only helper
`scripts/audit_apple_mask_trace.py` takes one **already sanitized,
single-process** diagnostic export and recognizes only:

| Stage | Source milestone | Qualified evidence |
|---|---|---|
| `linewide_host_gradient_mask` | E-4/E-13/E-16 | Shaped/native per-line source edge count, only if its corresponding completeness flag is 1 |
| `linewide_host_mask_cache_keys` | E-7 | Orphan TOP/BOTTOM mask keys when the cache-key population is complete |
| `linewide_host_mask_immutable` | E-8 | Same-key constructor geometry drift when the immutable comparison is complete |
| `linewide_host_mask_rect_state` | E-10 | Active mask layer, dirty cached Rects or a complete-but-mismatched draw Rect |
| `linewide_host_mask_composition` | E-12/E-16 | Stored nonopaque/overlap candidates only when composition is complete |

For the final-only offline audit, the intended command is:

```bash
python3 scripts/audit_apple_mask_trace.py ONE_PROCESS_SAFE_TRACE.txt
```

Its output comprises only a numeric `build`, numeric `sample`,
`comparable=0/1`, known stage names in `missing`/`duplicate`, and
fixed **non-causal** tokens such as `glyph_edge_candidate`,
`stored_alpha_overlap_candidate`, `cached_rect_mismatch_candidate`,
`unqualified_alpha_state` or `native_mask_layer_inactive`. Unknown
lines and fields are dropped; input paths, arbitrary source text,
lyrics, coordinates and raw mask arrays are never echoed. A group
with duplicated stage/sample fields is **not** comparable; neither
are separate sample ordinals combined. An input file spanning process
restarts is explicitly unsupported because per-process counters reset.

`comparable=1` requires a complete active mask layer observation for
all five stages with at least one complete shaped or nominal source
geometry path. It **does not** assert that a rasterized frame was
captured, prove source clipping, or make the older video contemporaneous
with the trace. A separate `no_stored_alpha_candidate` signal means
only the fully observed stored arrays have no nonopaque stop; it does
not rule out native spans, opaque boundary effects or compositor state.

Seven Python `unittest` source fixtures were written **before** this
helper for synthetic positive, missing, incomplete, missing-required-field,
duplicate, different-sample and untrusted-extra-field inputs. As required by the
user's final-only A–K gate, these tests and the CLI itself were
**not executed**. The helper is source-only, has no Android runtime
effect and requires no dependency outside Python's standard library.

## E-19: fail closed on duplicate fields in offline trace records — unexecuted

Static review of E-18 caught a malformed-input ambiguity: creating
a Python `dict` directly from parsed `name=value` pairs would silently
choose the **last** value when one sanitized export line contains the
same name twice. For example, a later `compComplete=1` could replace
an earlier `compComplete=0` and make an incomplete E-12 snapshot look
qualified. E-19 rejects the **entire line** when any field name is
duplicated, *before* selecting numeric metrics. The absent stage is
then reported as missing, not interpreted as a zero, valid complete
observation or a false positive.

An eighth unexecuted synthetic `unittest` source covers this exact
overwrite attack. The offline helper still accepts only known stage
names and allowlisted numbers, emits no unknown input, and never
alters a device or Apple rendering state. Its one-process-file
requirement remains operational: the sanitized payload contains no
process identity or hardware frame identifier by design, so the
helper cannot independently prove that all sample ordinals originated
in a single Android process or exact GPU frame.

## E-20: final A–K build/NPatch readiness — static configuration preflight

The user has expressly deferred **execution** of the single
consolidated A–K Gradle, JVM, lint, APK, CI and device gate. A
read-only preflight of its inputs exposed the following conditional
risks before that gate starts:

| Source of truth | Current declared state | Gate implication |
|---|---|---|
| `app/build.gradle.kts` | `compileSdk=37`, `targetSdk=37`, `minSdk=33`, arm64-v8a, JDK source/target 21 | Platform API 37 must be resolvable by the build worker; the Android 16 Buddy3 is still an eligible target by minSdk |
| `gradle/libs.versions.toml`, wrapper | AGP `9.2.1`, Kotlin `2.3.21`, Gradle `9.5.0` | Use the checked-in wrapper/JDK 21; do not infer ABI or API success without compilation |
| `.github/workflows/android-release.yml` | `setup-android` explicitly installs platform **34** and Build Tools **34.0.0**, while project compiles against **37** | **Provisioning mismatch.** Gradle can sometimes download missing SDK packages if licenses/network permit; its success is unverified. If the final gate reports unavailable platform 37, update provisioning to the supported exact 37 package and rerun that same gate—do not label such infrastructure failure a Kotlin rendering regression |
| `app/build.gradle.kts` `preBuild` | Downloads the pinned Sudachi core dictionary archive from CloudFront if its generated asset is missing | A clean local environment with restricted outbound access may fail asset preparation before any source test; CI network/cached asset must be checked at the final gate. No archive download was attempted now |
| App/CI build type | The E-10/E-12 probe and its rootless IPC require `BuildConfig.DEBUG`; CI assembles debug, and some channels also release | Capture E debug evidence using a **matching debug APK**; evaluate release-equivalent rendering separately. Do not compare one module APK's traces to a different module's video |
| CI repeatable personal signing | Same-repository PRs can use `HLE_SIGNING_BUNDLE`; absent secret yields a disposable debug signature with an explicit non-updatable artifact | Verify the new debug APK's actual signer against the installed app **before** trying an update. Never uninstall/delete the user's installed configuration to bypass a signature mismatch |

Android's [SDK Manager documentation](https://developer.android.com/tools/sdkmanager)
confirms platform packages are installed by API identifier; the
[Android 17 SDK setup page](https://developer.android.com/about/versions/17/setup-sdk)
describes the API 37 toolchain. The mismatch is **source-proven**;
whether AGP's automatic download already compensates on the actual CI
worker is not established. This preflight deliberately does not edit
the workflow, choose an unverified preview/stable package revision,
trigger CI or access signing secrets.

The A–K gate should therefore capture the resolved platform version,
Gradle/JVM test and lint results, bundled dictionary presence,
debug/release build provenance, APK SHA-256 and signature, then the
same exact APK's rootless 6.5.3 device trace. Treat network/SDK and
signature failures as **infrastructure blockers**, never as proof
that the visible E defect is fixed or not reproducible.

## E-21: actual stored mask edge must bisect the **visible** native ink envelope

E-16 excludes a cached rectangle with no area inside the host layer,
but found a narrower residual false-positive: a **partly visible**
mask can have its original `top` or `bottom` entirely outside the
host, yet the original E-4 geometry-only predicate could still count
that offscreen boundary against the offscreen half of a native glyph
envelope. Example: host height 100, mask `y=-10..50`, shaped source
envelope `y=-30..10`. The original `top=-10` lies inside the full
envelope, but outside the visible `y=0..10` segment: it cannot
explain a horizontal bright/dim split **inside the host's viewport**.

E-21 adds `AppleNativeGradientMaskEdgePolicy.crossingVisibleInkCells`.
It first intersects the shaped/nominal source envelope and candidate
mask with the host viewport to ensure positive visible overlap.
Then it tests the **unmodified original cached mask.top/bottom**
against the *visible source-envelope* vertical interior. It never
turns the screen's `y=0`/`y=height` border into a fake mask edge,
counts only one crossing per source word/visual line and retains the
previous strict X-overlap requirement. The E-4 event now uses this
policy for both `maskEdgeInkCells` and `maskLineEdgeRows`; the
separately available generic rectangle intersection remains unchanged.

Two unexecuted pure tests pin the all-offscreen edge, partially visible
ink, genuine within-host edge, host-border touch and horizontal
edge-touch cases. No new native APK hook or sampling event was added;
the existing one-shot diagnostic remains bounded. A shaped glyph
bounding box can contain blank pixels and a nominal Layout line is
weaker than shaped ink: E-21 therefore identifies a **visible
envelope intersection candidate**, not measured pixel alpha or proven
source clipping. Inherited hardware Canvas clips can still be
smaller than the host box.

## E-22: remove release-only diagnostic CPU work — source correction, unexecuted

This review found a **source-proven unnecessary hot-path cost**
unrelated to changing Apple's renderer:

- `AppleHangulReadingForeground.draw()` calls
  `sampleNativeGradientMaskAfterDraw()` during each foreground draw.
  Before E-22, an unsubmitted owner could walk the native mask host's
  class hierarchy, child geometry and bound source-word line counts
  **even in a release build**, waiting for a wrapped-row sample.
- At an eligible posted callback, the E-4/E-7/E-8 stages could still
  perform bounded native reflection and
  `AppleLyricUiRuntimeProbe.viewShapeSummary()` traversal of up to
  120 views. But `ProviderLogger.debug` was already guarded by
  `BuildConfig.DEBUG`, as was the entire rootless IPC broadcast. A
  non-DEBUG build therefore calculated diagnostics it could not emit.

E-22 adds a pure, testable `AppleUiProbeExecutionPolicy.enabled` gate
and checks it **before** the native-mask shape probe and the common
`recordLazy` counter/view-summary/details work. Both gates preserve
all existing debug-build behavior, including the deliberately sparse
Fibonacci sampling and one-shot owner lifecycle. In release builds,
these particular diagnostics return immediately; no native mask,
shader, drawing, overlay placement or song data is modified.

One unexecuted policy regression pins DEBUG versus release eligibility
and confirms the existing checkpoint semantics. This is a justified
source-level reduction in work that was observationally useless in
release; it is **not** a measured FPS improvement or a claim that
the user-reported frame drops (I) or half-white source glyphs (E)
are repaired. The full A–K performance/frame-time comparison remains
necessary, and eager diagnostic string work outside this narrow lazy
path was not globally rewritten.

## E-23: skip redundant DEBUG View-tree traversal for aggregate-only masks

E-22 short-circuited the release build, but DEBUG still runs up to
five mask diagnostic `recordLazy()` calls in one eligible foreground's
posted callback. By default, every sampled stage separately invoked
`viewShapeSummary()`, which can traverse **up to 120 descendant Views**
and inspect TextView span/shader state. For three stages E-8
`linewide_host_mask_immutable`, E-10 `linewide_host_mask_rect_state`,
and E-12/E-16 `linewide_host_mask_composition`, the rootless
`DiagnosticPrivacyPolicy` explicitly drops **all** such view-shape
fields and transports only the bounded numeric mask metrics.

E-23 adds `AppleUiProbeViewShapePolicy.needsSummary` and skips that
entire descendant traversal for just those three stage names. Their
expensive but necessary **mask comparison closure still runs** under
the existing DEBUG/Fibonacci gate; E-4 and E-7 retain their broader
view context, as do other non-mask diagnostic stages. The emitted
aggregate-only IPC key/value content is unchanged. Debug log lines
for those three stages no longer append redundant tree counts that
would never pass the rootless privacy filter.

A new unexecuted policy test pins all three excluded stage names and
the intentionally included E-4/E-7/general stages. This is a
source-level removal of duplicated diagnostic work, not a measured
frame-time/FPS improvement, nor evidence that production karaoke
scrolling is repaired. The final A–K gate must still compare real
frame times in a release-equivalent configuration.

## E-24: cross-stage O/P cache population consistency — offline diagnostic hardening

E-18 previously grouped all five mask stages under the same
`build`/`sample` and checked each stage's own completeness flags.
That alone cannot detect a group whose independently captured cache
populations disagree because of a dropped/replayed event, a host
change during asynchronous observation, or an input file containing
mixed process runs.

The offline correlator now reads the **already allowlisted aggregate
counts** and requires all of the following for `comparable=1`:

| Stage | TOP size | BOTTOM size / total |
|---|---|---|
| E-7 cache keys | `topCacheKeys` | `bottomCacheKeys` |
| E-8 immutable | `topStoredMasks` | `bottomStoredMasks` |
| E-10 draw Rect | `maskRectTopEntries` | `maskRectBottomEntries` |
| E-12/E-16 composition | `compTopEntries` | `compBottomEntries` |
| E-4 source edge | — | `nativeMaskEntries == TOP + BOTTOM` |

The four TOP/BOTTOM pairs must agree exactly, and E-4's original
`getAllMasks()` list count must equal their sum. A mismatch emits a
fixed `cross_stage_cache_disagreement` flag and disables full
comparability. Missing counts emit `unverified_cache_alignment`,
**not** a false zero or fabricated match. The tool still cannot
cryptographically establish process identity or synchronized GPU
frames, but it can now reject an important class of internally
contradictory aggregates before any root-cause interpretation.

Three new unexecuted synthetic Python regressions cover a divergent
O/P pair, incorrect `getAllMasks` total, and a missing count with
otherwise positive stage completeness. The earlier complete fixture
now supplies matching counts across all five stages. This is an
offline analysis-only change: no Android runtime sampling,
native graphics state, APK build or device test occurred.

## E-25: protect offline trace fields against Android IPC-schema drift

The E-18/E-24 offline tool intentionally accepts only a subset of the
phone's numeric stage payload. In a future refactor, a field could be
renamed or pushed past the maximum twelve rootless IPC priority slots,
while the offline classifier still expects it. That would silently
turn complete device evidence into missing data or tempt an unsafe
assumption about absent values.

E-25 adds a **source-only cross-language regression** to the offline
Python test module. It reads the actual Kotlin
`DiagnosticPrivacyPolicy.kt` from the repository and checks, for
each of the five E-stage names, that every offline `SAFE_METRICS`
key occurs in both the Android numeric allowlist and that stage's
corresponding priority list. It also checks that each priority
contains `build`/`sample` and fits the 12-field transport limit.
This guards against a silent future schema drift without adding a
new runtime JSON contract or another IPC stage.

The static source inventory in this turn found the expected priority
names present: `nativeMaskFieldPriority`,
`nativeMaskCacheKeyFieldPriority`, `nativeMaskImmutableFieldPriority`,
`nativeMaskDrawRectFieldPriority`, and
`nativeMaskCompositionFieldPriority`. The new test was authored but
**not run**. During the final A–K gate, run the Python regression
module (for example, `python3 -m unittest
scripts.tests.test_audit_apple_mask_trace`) alongside the Android
tests; a test-source commit alone is not evidence that parsing or
IPC compatibility is green.

## E-26: E-8 'population read' is not 'all immutable masks comparable'

The original E-8 `AppleNativeMaskImmutableGeometryPolicy.compare`
intentionally returns `immutableComplete=1` after a bounded valid
population read **even if** some cache mask keys are absent from the
currently measured Flex lines. It records these in the separate
`incomparableMasks` metric. That is appropriate in the Android
policy—it can still compare the masks with known keys—but E-18's
offline classifier initially interpreted `immutableComplete=1` as
part of a fully comparable five-stage sample regardless of the
remaining unmatched masks.

E-26 refines only the offline interpretation: `comparable=1` now
requires `incomparableMasks` to be present and **zero** in addition
to the previous E-8 completeness and field checks. A positive count
emits `unmatched_immutable_masks`; a missing count emits
`unqualified_immutable_coverage` rather than zero. Importantly, an
actual positive `topEdgeMismatch` or `bottomEdgeMismatch` still emits
`immutable_edge_drift_candidate` for its known compared subset, even
when other masks could not be compared. This preserves positive
partial evidence without pretending to have exhaustive coverage.

Two new unexecuted Python cases pin the unmatched-vs-missing
distinction, and the complete synthetic fixture now explicitly
supplies `incomparableMasks=0`. No native mask, runtime IPC schema,
controller, shader or Android rendering path changed. The final
A–K gate must run these tests before trusting CLI classifications.

## E-27: reject internally impossible mask-stage counters in offline traces

The E-18–E-26 correlator could classify a group as fully comparable even
when its individual aggregate fields were mutually impossible, for example
`compTranslucentPairs=2` with only two translucent Rects (at most one
distinct pair), or E-8's stored-vs-compared mask populations disagreeing
with `incomparableMasks=0`. This is trace corruption/incomplete-contract
evidence, **not** a native render diagnosis.

E-27 adds field-conditional consistency checks to the offline analyzer only:
E-7 orphan bounds; E-8 compared/mismatch and unmatched-mask accounting;
E-10 complete/dirty/clean Rect relationships; and E-12 drawable/overlap,
translucency, and shader-anomaly relationships. Contradictory stages now
appear under a bounded `inconsistent=` stage-name list, produce the
`inconsistent_stage_metrics` signal, and cannot contribute a positive native
candidate or `comparable=1`. An absent numeric counter remains **unknown**:
the analyzer never infers zero for a missing field. Five new synthetic
cases have been authored, not executed. Cross-language IPC priority/schema
coverage from E-25 also covers the newly consumed E-8/E-12 counters.

This does not imply a bad sender, bad IPC, on-device shader failure or a
corrected display. The unchanged final A–K gate must first execute these
source tests, then match them to a one-process, same-build/sample capture.

## E-28: prevent false same-sample joins across failed diagnostic callbacks

The five native-mask stages share one post-draw callback but previously
received `sample` from **five independent per-stage** process counters.
If a diagnostic unexpectedly exited partway through a callback, those
counters could diverge; a future callback might then produce an equal
number on different stages and the E-18 correlator could join unlike
observations. An equal stage ordinal was not a strong callback identity.

E-28 assigns one process-local monotonically increasing aggregate
`maskCapture` number after the posted owner check. It passes this one value
to all five E-4/E-7/E-8/E-10/E-12 stages. `recordLazy` still uses its
individual stage counters to decide **whether** to spend a sparse diagnostic
budget, but emits the callback capture as `sample` for these five stages.
The other UI probe stages retain existing numbering. This changes only
DEBUG diagnostics and adds **no** lyric, song, row, native cache key, View
instance or other runtime identity to the privacy-safe payload. No shader,
clip, mask cache or reading pixels were modified.

Two unexecuted Kotlin tests cover diverged stage ordinals, invalid inputs,
default unbatched sampling and source wiring of all five calls to one
owner-validated posted callback. Same process lifetime remains a required
manual capture condition: the monotonically incrementing counter resets on
process restart and cannot certify GPU frame timing. Match a capture to the
captured image at the final A–K gate before claiming anything about pixels.

## E-29: keep incomplete native mask explanations distinguishable

E-12's `compComplete=0` can mean several different things. Its source
producer already emits bounded `compDirtyEntries`, `compMissingShaders`,
and `compStopAnomalies` counts, but the offline CLI previously collapsed
them to `unqualified_alpha_state`. E-10 also emits a count of Rect states
whose expected geometry could not be derived.

E-29 preserves the following **positive stored-state evidence** as separate
fixed-string CLI signals: `stored_dirty_mask_candidate`,
`stored_missing_shader_candidate`, `stored_gradient_stop_anomaly`, and
`unresolved_rect_snapshot`. A contradictory E-27 stage is still excluded
before these signals are considered. Missing counters never mean zero;
positive counts do **not** prove those masks were drawn or attenuated any
pixel. Two new unexecuted Python regressions cover incomplete, positive
cause counters and unresolved Rects. Android code, IPC and shader state are
unchanged.

## E-30: pinned A–K gate runbook and CI skip-risk preflight

The executable commands and **required evidence** for A–K are now
recorded in
`docs/diagnostics/2026-11-29-e30-final-ak-gate-runbook.md`. This is a
read-only source-based protocol, not an executed test/build, CI workflow,
or Android install. It includes JDK/AGP/Gradle/SDK 37 prerequisites,
the pinned Sudachi dictionary network dependency, offline Python and Android
unit/lint gates, APK ABI/signature and actual NPatch device/pixel pairing.

Two specific false-green risks were identified in the source workflow:
`workflow_dispatch` on a non-main stable-version development branch can
return `skip=true` before test/build, and the current workflow does not
invoke the E-18–E-29 standalone Python unittest suite. The CI SDK step
installs platform 34 while the Gradle DSL asks for 37; auto-install of SDK
37 is possible but **not verified**. No CI config, signing credential or
build command was changed or run at E-30.

## E-31: accept the producer's full positive capture-number range

E-28's shared `sample` is a process-local Java `AtomicInteger` value, but
the offline trace parser inherited E-18's six-digit sample bound. That
would silently exclude valid captures numbered 1,000,000 or more while
the producer kept transmitting them. E-31 raises the offline input
width to **ten ASCII digits** and enforces the actual signed positive
`Int` range `1..2,147,483,647`; it continues to reject negative or
larger synthetic values. All other aggregate metric ranges and rootless
transport limits are unchanged. Two new source-only Python regression
cases are authored, **not executed**. The one-process assumption and
counter-wrap limitations remain explicit.

## E-32: verify three native Flex-line counts agree per capture

E-24 already requires matching native O/P cache **mask populations** across
the five E stages. E-32 adds the independent source-row check: E-4 reads
`hostFlexRows`, E-7 reads `flexLineKeys`, and E-8 reads `liveFlexLines`.
These are three separate `getFlexLines()` observations inside E-28's
shared posted callback. When E-7/E-8 report complete reads, their counts
must equal E-4's host row count for a full cross-stage interpretation.

The offline CLI now distinguishes `unverified_flex_row_alignment` (missing
or incomplete source row observations) from
`cross_stage_flex_row_disagreement` (three known, contradictory counts).
Neither permits `comparable=1`. The added counters were *already in*
the Kotlin bounded rootless transport priorities; only the offline
allowlist/interpretation changed. Two synthetic regressions were authored
without running them. This exposes a possible snapshot consistency issue,
not a verified Apple rendering bug.

## E-33: preserve privacy and process boundaries during rootless capture

The A–K runbook now documents the actual source-backed rootless path:
the injected hook's DEBUG-only canonical `UI_TRACE` broadcast, authenticated Android
14+ receiver, and `LogManager.i("AppleUiTrace", ...)` writes to logcat and
the bounded app log. It gives a future operator a **tag-filtered** `adb
logcat` capture recipe instead of relying on root-only LSPosed files or
exporting unfiltered system/application logs. Before and after `pidof`
observations and a controlled collection interval help reject mixed
process lifetimes, though neither proves sender identity in an exported
text file. The offline analyzer still accepts only fixed safe metrics.

The runbook explicitly notes that its CLI exit code 0 means a trace was
parsed, **not** that `comparable=1` or a pixel was repaired. No device or
ADB command was executed at E-33; the procedure is for final A–K only.

## E-34: pin rootless UID-authenticated receiver source contract

Because the NPatch trace receiver is exported, it must not inherit the
legacy unknown-identity compatibility route used by other direct bridge
paths. E-34 adds two **unexecuted Kotlin source-wiring tests** requiring
`BuildConfig.DEBUG`, Android API 34+, the exact action and a fully
`AUTHENTICATED` Apple UID **before** the canonical payload check and
`LogManager.i` call. A second check pins the manifest's Apple package
query/exported receiver/action and the sender's SDK34+ identity-sharing
opt-in. No production receiver/manifest/sender code changed.

These tests guard the intended source ordering. They cannot emulate
`BroadcastReceiver.sentFromUid`, multi-process NPatch behavior or actual
device permissions; those remain A–K runtime requirements.

## E-35: compact long-term maintainer checkpoint

The E chronology has grown long enough that a resumed session could miss
the distinction between source evidence, unexecuted regressions, the
pre-change visual reference and final-build requirements. The new
`docs/diagnostics/2026-11-29-e35-maintainer-handoff.md` records the target
host/device, original APK and user-video SHA-256, E-1–E-34 changes by
evidence level, remaining blockers, privacy boundaries and the E-30
A–K runbook link. The original SHA-256 values were rechecked read-only
against retained local inputs. This is documentation only, with no test,
build, CI, device action or native shader mutation.

## E-36: cover ordinary single-line source rows without exhausting wrapped samples

The retained pre-change `e130.xC6Io9/t02.png` presents a one-line native
Japanese glyph row with a bright-lower/dim-upper boundary and a separate
one-line Hangul reading. It does **not** prove native mask causality or the
underlying `TextView` count, but it exposes a real diagnostic blind spot:
E-17's `shouldSample()` only admitted wrapped/multirow shapes. A genuine
single-line native Flex host had no path into the five mask stages.

E-36 keeps that original high-priority predicate and adds a separate
`ORDINARY_SINGLE_LINE` target only for a measured nonempty native row with
one source/reading visual line and one native row. Its per-owner one-shot
gate and process-lifetime Fibonacci **counter** are independent from the
wrapped/multirow gate. Only one posted probe may be pending per owner;
non-target shapes are noted to avoid repeat geometry scans. Both categories
emit the exact same safe E-4/E-7/E-8/E-10/E-12 fields, correlated by E-28's
shared process-local capture ID; the ordinary/complex budget key never
leaves the process. Two Kotlin source tests cover classification and
independent gates, and the existing five-stage source wiring test was
updated. No tests or platform verification were run.

This is **DEBUG-only diagnostic coverage**, not a native shader fix or
assurance that the animated problematic phase was captured. A one-shot
ordinary snapshot may still precede the seam; if so, gate J must record
the missing phase coverage and use a purpose-specific same-build capture
before deciding any mask/alpha change. Release drawing is unaffected.

## E-37: avoid the new ordinary-probe object in RELEASE

Reviewing E-36 revealed that its second per-foreground one-shot gate was
eagerly allocated even in RELEASE, despite E-22's DEBUG-only method
short-circuit. E-37 makes that extra gate nullable and creates it only
after `AppleUiProbeExecutionPolicy.enabled(BuildConfig.DEBUG)` succeeds.
The wrapped gate and all native rendering remain unchanged. One Kotlin
source-contract test was authored, **not run**, to guard that allocation
order. This is a source-supported reduction in unnecessary release
allocation, **not** a measured FPS, heap or frame-timing improvement.

## E-38: native Layout readiness must retrigger a single-line sample

The E-36 ordinary-row target needs every bound Japanese word's
`TextView.layout` to report one visual line. If a word's Layout is null
on the initial draw, the `maxBoundSourceLines` source evidence is zero;
the host's outer dimensions and the old `wrappedBoundSource=false` shape
can remain unchanged when that word later becomes a normal one-line
TextView. The original shape gate would not retry even though the
ordinary diagnostic has become eligible.

E-38 adds a local, content-free `boundSourceLayoutsReady` flag to the
DEBUG-only shape. Its false→true transition reopens the one-shot check
without requiring a host-size change or inventing a second native row.
One unexecuted Kotlin gate regression pins this transition. No raw
text, object identity, mask coordinates, renderer, RELEASE hot path or
rootless IPC schema changed. Animated highlight timing still needs
a same-build, same-callback device observation.

## E-39: collapse repeated native Layout reads in DEBUG mask eligibility

E-36 and E-38 together made the cheap draw probe inspect the same bound
Japanese source TextViews up to three times: once for `>1` wrapped lines,
again for non-null Layout readiness and again for the maximum visual-line
count used by `targetClass`. This was only in DEBUG, but repeated getters
could add main-thread overhead and blur a single diagnostic generation.

The new `boundSourceShape()` returns the maximum observed line count and
all-Layouts-ready Boolean in **one pass** over bound source words, without
allocating a line-count list or copying text. Both the shape fingerprint
and ordinary/wrapped classification now use that same local snapshot.
One new unexecuted Kotlin pure test counts source getter calls and checks
ready/pending/empty summaries, and source-wiring assertions pin its use.
No Android runtime test, FPS measurement, original native mask mutation,
rootless schema or RELEASE rendering change occurred.

## E-40: distinguish ordinary and wrapped rootless mask captures

E-36's ordinary and wrapped mask probes have separate sparse counters,
but the transported stage names alone did not identify which cohort a
given E-28 callback represented. A TextView can wrap internally even when
the native Flex row count remains one, so inferring the cohort from E-4's
available row count is not reliable.

E-40 adds a single **unsigned `probeClass`** field to E-7's existing
cache-key diagnostic: 0 = ordinary single-line, 1 = wrapped/multirow.
It fits within the already bounded E-7 IPC priority list without dropping
any current metric. The value is computed from E-36's local class and
contains **no** song, lyric, runtime identity, mask key or position. The
offline correlator now prints `probe=ordinary|wrapped|unknown` and
requires a valid class for `comparable=1`; a missing class is unknown and
an out-of-range number invalidates the stage under E-27. Kotlin privacy
and Python synthetic cases were authored, **not executed**.

The final A–K run must obtain both a comparable ordinary and a comparable
wrapped/multirow capture if it wishes to claim both categories were
covered. Even then, per-callback source comparison is not a pixel-frame
causality proof. Original shader/Rect rendering is unchanged.

## E-41: revalidate the mask cohort at the posted capture point

E-40's `probeClass=0/1` came from classification during
`sampleNativeGradientMaskAfterDraw()` enqueue, but the actual read is
performed in `holderRoot.post`. A native source TextView can wrap or
relayout between those moments while ownership and parent remain valid;
without a second check, a newly wrapped row could be recorded as an
ordinary one or vice versa. This is a source-side false cohort label,
not an observed pixel fault.

E-41 re-reads bounded native source Layout counts and Flex child rows in
the posted DEBUG callback, compares the current target class with the
enqueue class, and aborts/retries that per-owner gate if they disagree.
It also requires **all** source Layouts ready for an ordinary class:
with multiple bound source words, one ready line and one null Layout must
not qualify only because the maximum line count happens to be 1.
Wrapped/multirow incomplete-geometry evidence remains eligible.

Pure/source-wiring regressions were authored but not run. The second
snapshot is bounded, DEBUG-only and reads no song text; native rendering,
rootless IPC, RELEASE cost and E-28 capture numbering are unchanged. This
establishes only correctly labeled source callbacks, never GPU timing.

## E-42: make already-declared E-10 and cross-stage count bounds effective

A static audit of E-27's counter-consistency implementation found that
its E-10 `maskRectMismatch`/`maskRectEmpty` comparisons depended on
`maskRectCleanCompared`, but the offline `SAFE_METRICS` subset omitted
the clean/empty inputs needed to exercise those bounds. Kotlin already
emitted them through its safe E-10 priority. Thus these particular
Python guards were **vacuous** even for a well-formed trace.

E-42 adds those numeric inputs to the offline subset and pins them in
synthetic tests. It also checks only independently source-proven count
bounds: E-4 drawable mask candidates cannot exceed `getAllMasks()`
inventory; E-7 symmetric unpaired cache keys cannot exceed both cache
populations combined; E-12 drawable/dirty/missing-shader/invalid-stop
categories are disjoint and their sum cannot exceed both stored cache
populations. Contradictory stages are still excluded before positive
candidate inference, and absent values remain **unknown**. Four tests
were authored but not run. No Android source code or rendering changed.

## E-43: original native gradient constructor and local-matrix callsites

The original host shader stops used in E-12/E-16 are **not** a guaranteed
screen-space opacity map: a `Shader` local matrix, parent Canvas transform or
later rendering step could move the apparent gradient. E-43 extends the
read-only original-APK DEX walker with `--matrix`, reporting **only direct
calls from** `FullWidthAlphaGradientFlexboxLayout` and its nested `a` mask
type to `Shader.setLocalMatrix`, `Paint.setShader`, or
`LinearGradient.<init>`.

Four original Apple Music 6.5.3 DEX entries had `bad_methods=0` (classes.dex
48,974 methods / 1,055,538 instructions; classes2.dex 51,512 / 1,102,024;
classes3.dex 50,349 / 612,244; classes4.dex 36,548 / 735,085).
Only classes2.dex exposed two matching direct calls, both in host
`dispatchDraw(Canvas)`: `LinearGradient.<init>(F,F,F,F,[I,[F,TileMode)`
at code-unit offset `+0134` (`opcode=76`) and
`Paint.setShader(Shader)` at `+0137` (`opcode=6e`). **No direct
`Shader.setLocalMatrix` invocation from these two classes was found**
in the four DEX entries. This does not exclude indirect/reflection-driven
matrix changes, Canvas matrices, child paint effects, or animated native
state, and proves no GPU-frame pixel result. No renderer changed. The
explicit matrix mode was source-audited, not independently test-executed.

## E-44: same-build cohort completeness as an opt-in offline gate

The E-36/E-40 split requires an ordinary one-line **and** a wrapped/multirow
capture, but merely reading one of each from different builds would not
validate the same APK. E-44 adds `comparable_cohorts_by_build()` to the
stdlib offline trace correlator. It counts only complete five-stage
observations and keeps `ordinary` and `wrapped` totals separate by
already sanitized build label. The optional `--require-both` CLI mode
emits numeric `cohort_build=... ordinary=... wrapped=... both=...` totals,
and exits nonzero without at least one same-build pair. Default CLI output
and success semantics are unchanged. Four synthetic Python regressions
were authored, **not run**. The original shader, Android client, and
rootless transport remain unchanged. A text file still cannot prove
process isolation or pixel-frame causality: A–K must inspect both.

## E-45: original native Canvas direct-call boundaries

E-43's absent direct `Shader.setLocalMatrix` call did not inspect the
host's use of the `Canvas`. A separate `--canvas` original-APK scanner
mode now selects **all direct `Canvas` invocations from the exact original
`FullWidthAlphaGradientFlexboxLayout` and nested `a` classes**. All four
DEX walks again returned `bad_methods=0` with the same method/instruction
totals as E-43. Only `classes2.dex` contained matching calls, all in
`dispatchDraw(Canvas)`:

| Code-unit offset | Opcode | Direct call |
| --- | --- | --- |
| `+0161` | `74` | `Canvas.saveLayer(F,F,F,F,Paint): Int` |
| `+0205` | `6e` | `Canvas.drawRect(Rect,Paint): void` |
| `+0213` | `6e` | `Canvas.restoreToCount(Int): void` |

There were **no direct Canvas `translate`, `scale`, `rotate`, `skew`,
`concat`, `setMatrix` or clip invocations from these two classes** in
the original four DEX entries. This is a precise direct-caller result,
not a claim that their incoming Canvas has an identity transform: ancestor
transforms, system clips, framework save-layer rules, reflection, and GPU
pixels remain unknown. E-43's constructed horizontal LinearGradient and
E-45's drawRect call are only callsite evidence. No native-mask fix or
rendering change was made; A–K must establish same-build causality.

## E-46: symmetric-difference parity in rootless cache-key traces

A source-to-offline consistency review identified an impossible positive
fixture from E-18: `topCacheKeys=1`, `bottomCacheKeys=2` and
`unpairedMaskKeys=0`. E-7's original producer computes the symmetric
difference of **distinct** top/bottom SparseArray key sets. If their
sizes are `a` and `b`, the unpaired count `u` must satisfy both
`abs(a-b) <= u <= a+b` and `(a+b-u) % 2 == 0`, because
`a+b-u` equals twice the shared-key count. E-42 only checked the upper
bound. E-46 makes the lower bound and parity explicit, corrects the
normal synthetic happy-path fixtures to `u=1`, and authors three
unexecuted contradictory/valid-count tests. An impossible E-7 stage is
excluded before positive orphan candidates are inferred.

The considered alternative check, `compTranslucentPairs <=
compOverlapPairs`, already existed in the E-27 source: it was inspected,
not redundantly reimplemented. This stage modifies only the offline
correlator and synthetic tests, not native-mask code or rootless IPC.

## E-47: full safe-field coverage before `comparable=1`

E-44's same-build two-cohort check depends on the offline trace's
`complete` bit. A source audit found that this bit previously accepted
**some missing expected fields**: E-8 could omit
`comparedTopMasks/comparedBottomMasks`, E-10 could omit
`maskRectUnresolved`/`maskRectEmpty`, or E-7 could omit its numeric
`unpairedMaskKeys`, while the subset of metrics needed for other gates
still looked complete. Such omissions make E-27/E-42/E-46 counter
invariants vacuous and could falsely count a comparable callback.

All `SAFE_METRICS` keys are already emitted by their respective Kotlin
producer and present in the stage-specific safe IPC priority list.
E-47 now requires **every** expected safe metric of all five stages,
*in addition* to the existing stage, geometry, cache alignment, count
and class conditions, before `complete=True`. Missing fields remain
unknown rather than zero and can still produce explicitly qualified
incomplete-state clues. The canonical synthetic samples now contain
the real full E-8/E-10 metric sets, and three missing-field tests were
authored, **not run**. The rootless wire format, Android rendering and
native shader remain untouched. The field-coverage rule is also a
cross-language contract whose source test belongs to A–K.

## E-48: complete edge samples require full native mask-Rect inventory

The original E-4 Kotlin policy reports `maskGeometryComplete=1` or
`maskLineGeometryComplete=1` **only if** the number of drawable inspected
Rect candidates equals the entire `getAllMasks()` inventory. E-42's
offline guard rejected excess rectangles but still allowed the impossible
combination of a true complete flag, `maskRectCount=2`, and
`nativeMaskEntries=3`. This could qualify an edge candidate derived from
only a partial mask inventory.

E-48 rejects unequal positive-completeness inventories for either the
shaped-ink or weaker nominal line-envelope probe, while retaining
incomplete captures as uncertain evidence. Three synthetic cases were
authored, **not executed**. This is an offline trace invariant, not a
native render change or proof of a GPU-frame clipping cause.

## E-49: continuity checkpoint for long-term maintenance

The historical E-35 handoff stopped at E-34 while the E ledger continued.
E-49 appends a second dated checkpoint to
`docs/diagnostics/2026-11-29-e35-maintainer-handoff.md` covering E-36–E-48,
including the original-APK callsites found at E-43/E-45, the distinct
ordinary/wrapped cohort evidence rule, the stronger offline consistency
guards, and the still-blocked A–K/device claim. At the start of this
documentation stage the E-48 HEAD was clean, with 38 commits since E-10
and 25 added Kotlin / 45 Python test methods **authored, not run**.
Neither renderer nor trace parser changed in E-49.

## E-50: original host/mask direct Paint mutator callsites

The read-only `--paint` scanner enumerates all direct
`Landroid/graphics/Paint;->` invocations from the exact original
6.5.3 `FullWidthAlphaGradientFlexboxLayout` and its nested `a` mask
class. Across `classes.dex` through `classes4.dex`, each full walk
returned `bad_methods=0`, with the same counts as E-43/E-45. Only
`classes2.dex` exposed three direct calls:

| Class / code-unit offset | Opcode | Paint method |
| --- | --- | --- |
| nested `a.<init>` `+0023` | `70` | `Paint.<init>(int)` |
| nested `a.<init>` `+0033` | `6e` | `Paint.setXfermode(Xfermode)` |
| host `dispatchDraw` `+0137` | `6e` | `Paint.setShader(Shader)` |

**No direct `Paint.setAlpha`, `setColor`, `setColorFilter` or
`setAntiAlias` call from those two classes was found.** This supports
the narrow observation that the mask Paint's xfer mode is initialized
in its constructor and a shader is installed by `dispatchDraw`.
It does **not** prove the specific receiver for every Paint invocation,
exclude indirect/reflective/framework Paint writers, determine the host
`Q` save-layer Paint's actual alpha, or establish rendered pixels.
Original Paint/Shader/cache behavior was left untouched; same-build
screen evidence still governs any proposed native-layer fix.

## E-51: incomplete native inventories are not known cache disagreements

E-24's cross-stage O/P comparison originally required four numeric pairs
and E-4's numeric total but did not require the stages to have **read
the underlying caches completely**. Several Kotlin metric producers
emit zero for an unavailable native reflective result while also setting
their complete flag to false. Treating those zeros as real populations
could produce a false `cross_stage_cache_disagreement` against another
stage's valid 1/2 cache count.

E-51 requires the corresponding source completeness flags for E-7,
E-8, E-10 and E-12, plus at least one E-4 complete geometry survey,
before cross-stage population equality can be called *known*.
An unreadable/dirty/incomplete participant now leads to
`unverified_cache_alignment`, not a fabricated contradiction. Actual
complete-stage disagreements still emit `cross_stage_cache_disagreement`,
and positive E-10/E-12 incomplete cause labels remain visible. This is
conservative: an E-10 dirty mask may still have correct numeric counts,
but those counts are not independently certified by this transport.
Full `comparable=1` already required complete source stages, so this
change affects candidate interpretation rather than expanding acceptance.
Three source-derived synthetic tests were authored, **not executed**.

## E-52: explicit incomplete-field reason in content-free trace output

E-47 now requires all safe diagnostic metrics, but its `comparable=0`
result could be difficult to interpret when all five stage names were
present and the user saw no `missing=` entry. E-52 adds a fixed
`missing_safe_stage_fields` signal if any unique stage lacks an expected
numeric `SAFE_METRICS` key. It never prints a missing metric's value,
untrusted field or lyric content. Three already-authored E-47 partial
regressions now assert this reason; they remain **unexecuted**. The
cross-stage and rootless wire semantics are unchanged, and no render
code was touched.

## E-53: subclass-typed `setLocalMatrix` and direct Matrix audit

E-43's first `--matrix` scanner matched the exact
`Landroid/graphics/Shader;->setLocalMatrix(...)` method owner. That
could miss a caller whose DEX method ID references an inherited method
through the concrete `LinearGradient` type. E-53 widens the **direct
host/mask callsite** match to any method named `setLocalMatrix` and
all direct `Landroid/graphics/Matrix;` calls, while retaining the
original `LinearGradient.<init>` and `Paint.setShader` entries.

The reread of all four supplied original Apple Music 6.5.3 DEX entries
again returned `bad_methods=0`. The only matches remained the two
`dispatchDraw` calls at code-unit `+0134` and `+0137` already recorded
in E-43. Thus even the broader scan found **no direct Matrix or
`setLocalMatrix` invocation** from either original host/mask class.
This eliminates one static-method-reference ambiguity, not indirect
matrix setup, inherited Canvas transforms or actual GPU pixel behavior.
No original Apple rendering code was modified.

## E-54: source contract binds offline metrics to actual Kotlin emitters

E-25's cross-language contract checked only that every `SAFE_METRICS`
key belonged to the rootless numeric allowlist and its stage's priority.
E-47 additionally assumes those keys appear in the corresponding
Kotlin `details()` message; a renamed or deleted producer field could
leave the priority intact but make every real trace forever partial.

E-54 authors a new Python source-contract case that reads the actual
`AppleUiProbeSamplingPolicy.kt` and checks the `details()` bodies of all
five `AppleNative*Metrics` producer classes against their matching
offline stage fields. It is **written, not executed** until final A–K.
No Kotlin renderer, native mask, rootless format or shipping behavior
was changed; this guards only future source/schema drift.

## E-55: Boolean diagnostic status fields must be 0 or 1

The original Kotlin E-4/E-7/E-8/E-10/E-12 numeric `details()` strings
serialize Boolean statuses as `0` or `1`. The offline parser accepts
general nonnegative numbers, and a corrupted `maskRectComplete=2` or
`compComplete=2` previously degraded to an unqualified/unknown state
without necessarily being marked *contradictory*. E-55 now explicitly
enforces the 0/1 domain for `maskGeometryComplete`,
`maskLineGeometryComplete`, `cacheKeyComplete`, `immutableComplete`,
`maskRectComplete`, `maskLayerActive`, and `compComplete`.

An out-of-domain value invalidates that stage before positive
inferences; an absent flag stays unknown under E-47. One parameterized
synthetic test covering seven flags was authored, **not executed**.
No new data is transported and no Android rendering was changed.

## E-56: literal-only producer contract for stage field labels

The E-54 source test initially looked for `field=` anywhere in each
Kotlin metric data class. E-56 tightens that test to the quoted string
fragments of the class's actual `fun details(): String =` expression.
A future comment or unrelated initializer mentioning a removed field
therefore cannot accidentally satisfy the E-47 producer-field contract.
The refinement is **an unexecuted regression-source change only**;
numeric field names, IPC payloads, Android drawing and original masks
were not altered.

## E-57: align final A–K runbook with added source and trace guards

The E-30 runbook's Gate B/C/J table predated E-43–E-56. E-57 updates
it to describe the original four-DEX shader/layer/matrix/Canvas/Paint
callsite audits, the expanded offline suite with the Kotlin producer
source contract, and the **same-build complete ordinary-and-wrapped**
capture requirement. It also explicitly warns that absence of direct
native matrix/alpha calls cannot rule out inherited or indirect drawing
state. This is a documentation-only synchronization, **not** execution
of any part of A–K or evidence that Android 16 pixels are fixed.

## E-58: same-build device evidence interpretation grid

The E-30 single-gate runbook now contains a source-bounded decision
table for common observations: an inactive mask saveLayer branch,
complete shaped-ink zero edge counts, nominal-only line geometry,
translucent stored gradient pair candidates, incomplete dirty/missing
snapshots, and both cohorts captured without a reproducible visible
defect. Each entry specifies what **can** be concluded, what remains
unproven, and which actual-frame check is next. It explicitly records
that E-28's posted callback is not a synchronized GPU readback.

E-58 contains **documentation only**. It does not run A–K, modify the
Apple shader or claim the user's Android 16 frame is repaired.

## E-59: source-proven active native mask gate and evidence-table correction

A static review caught an error in E-58's runbook wording: the Kotlin
E-10 producer cannot emit `maskRectComplete=1` when
`maskLayerActive=0`; it returns an incomplete snapshot before examining
mask Rects. The device decision table now describes an **inactive,
incomplete** E-10 callback, with an explicit warning that it is not
necessarily the same instant as the GPU frame.

E-59 also rejects impossible offline stage states: `maskRectComplete=1`
requires `maskLayerActive=1` and a nonempty TOP O cache, while
`compComplete=1` likewise requires a nonempty TOP cache because the
original saveLayer gate never enters without one. Three synthetic cases
were authored, **not executed**. This only strengthens source-consistent
trace interpretation; original Apple Paint, gradients and drawing remain
unchanged. A–K still controls any native shader fix.

## E-60: completed stages respect the Kotlin 24-entry mask sampling cap

The original E-4/E-7/E-8/E-10/E-12 Kotlin observers use
`AppleNativeMaskGeometryCoverage.MAX_SAMPLED = 24`. When a bounded
mask or native Flex-line read exceeds that value, they emit an
incomplete state (often with a saturated 25-entry sentinel), never a
valid complete stage. The Python analyzer previously accepted some
internally matching but impossible `complete=1` populations of 25
or more.

E-60 adds source-proven bounds for the inventories used by each
positive completeness flag and requires positive Flex-line counts
where the Kotlin producer does. Missing metrics remain unknown;
incomplete sentinel snapshots are not accidentally reclassified as
complete. A source-contract assertion ties Python's 24 to Kotlin's
constant, and two synthetic tests cover oversized stage populations
and zero native rows. All were **authored but not executed**. No
Android native masks, logs or APK behavior changed.

## E-61: current source-only maintainer handoff checkpoint

E-61 appends an E-50–E-60 source-status checkpoint to the E-35
maintainer handoff, with exact E-60 HEAD `ed350e48`, a then-clean
working tree, 50 E-11–E-60 commits since E-10, and 25 added Kotlin /
55 Python test methods **authored but unexecuted**. It preserves the
distinction between completed static DEX work, unrun offline trace
regressions, and missing rootless Android 16 frame verification.
This is a continuity document only. No implementation, test execution,
CI or native mask mutation occurred at E-61.

## Remaining targeted final A–K gate

Only when the user-authorized consolidated gate starts:

1. Execute the new E pure policy tests, including same-generation native-word
   mutation, source hierarchy/word-order/adjacency identity, terminal and
   native-fallback ownership,
   plus E-4 wrapped-line-envelope/mask-coverage and privacy-transport
   cases, and existing ownership, clip, gradient,
   mapped-scroll, holder-scroll, translated-motion, E-5 native-relayout
   origin-policy, source-layout and invalidation tests, together with E-7
   conditional bottom-mask cache-population and E-8 same-key immutable-edge,
   top-only, unknown/overflow and privacy-isolation tests and E-10
   draw-Rect top-clamping/bottom-padding, dirty/clean, inactive-mask-layer,
   stale-Rect and numeric-only IPC cases; retain the E-9
   same-host `v()`/`w()` ordering and cache-dirty vs constructor-state
   investigation and E-11's 16 native `b` caller/animation paths as
   targeted device evidence; include E-12's opaque default,
   partly-transparent overlaps, missing shader, dirty-state, malformed
   stop and privacy-contract tests, add E-13's P-only/dirty
   E-4 edge-candidate exclusion and shared layer-gate test, and record
   E-14's no-direct-caller Q-paint assumption against the same live
   host if its alpha differs from E-12's mask candidates, and E-15's
   source-proven color-vs-stop animation families against the captured
   player/fragment phase, and E-16's host-visible vs off-host overlap
   tests and original-edge preservation, plus E-17's debug-build
   capture-coverage and missing-stage interpretation checks, and
   E-18's offline one-process sanitized-trace grouping regressions,
   including E-19's duplicate-field overwrite rejection, and E-21's
   on-screen original-mask-edge vs offscreen-ink regression, and E-22's
   release-no-diagnostic-work/debug-sampling contract, and E-23's
   aggregate-only View-summary suppression, and E-24's cross-stage
   cached-mask population consistency checks, and E-25's Kotlin/trace
   priority-schema drift regression, E-26's unmatched immutable
   mask coverage qualifier, E-27's stage-internal count invariants, and
   E-28's one-callback native-mask capture label/wiring contract, and
   E-29's positive incomplete-mask cause labels, and E-31's full
   positive `AtomicInteger` sample boundary, and E-32's three-view
   Flex-line population join, and E-34's authenticated rootless trace
   receiver source-wiring guard, and E-36's independent ordinary-row
   sampling class and bounded DEBUG budget, and E-37's release lazy
   diagnostic-gate allocation guard, and E-38's native Layout-readiness
   retry fingerprint, E-39's one-pass DEBUG source Layout summary, and
   E-40's privacy-safe ordinary/wrapped probe-class provenance, and
   E-41's posted cohort revalidation / all-source-ready ordinary gate, and
   E-42's effective E-10/E-4/E-7/E-12 counter bounds, and E-44's
   same-build comparable ordinary/wrapped cohort requirement, plus
   E-46's cache-key symmetric-difference parity/bounds and corrected
   positive trace fixture, E-47's all-safe-fields completeness gate, and
   E-48's complete-ink/line mask-inventory equality and E-51's
   incomplete-cache-is-unknown distinction and E-52's explicit
   partial-stage safe-field reason and E-54's actual Kotlin producer
   `details()` field contract with E-56 literal-only matching and E-55's
   Boolean field domains, E-59's active TOP mask gate and E-60's
   complete-stage MAX_SAMPLED bounds,
   and add a platform-backed
   E-5 pre-draw watcher/overlay re-recording regression and run the agreed full
   Android compilation/lint/test suite, recording exact commands and results.
   Include E-6 shared-row alpha cases for timed/untimed glyphs and 0/0.5/1
   Flex alpha without double-applying the holder alpha, plus a platform-backed
   fallback-to-overlay transition and a changing idle-line parent alpha.
2. Install **that exact built APK** via rootless NPatch into Apple Music 6.5.3
   on Galaxy Buddy3 Android 16. Record patch/host version identifiers and a
   privacy-safe trace of actual native source cells/Flex rows/mask geometry.
3. Compare before/after pixel frames for short and long Hangul, unusual fonts,
   one internally wrapped source cell, multiple independent source cells,
   multi-line readings, active/inactive gradients, normal/seek/repeated lyric
   transitions, scroll detach/reattach, and rapid holder reuse.
4. Observe hard holder edges: prove complete reading/source glyph envelopes
   stay within their own row and that no previous row's lower half survives.
   If host mask interference is verified, design and regression-pin its
   specific fix in the then-current code before declaring E closed.

## Verdict

**Source-proven E-1 geometry bug, E-1b fallback-boundary gap, the three
reviewed E-1b follow-up risks, E-1c ordinary-reading reflow/owner gaps,
E-1d/e/f conditional translation, redraw and holder-scroll gaps, E-3a
same-holder native-word content ownership gap and E-3b native source-node
identity gap patched
in source; E-4's wrapped-source mask-observation gap, E-5's conditional
layout-position invalidation gap and E-6's conditional shared native
alpha-compositing divergence also patched in source;
tests authored, unexecuted.**
**Host seam/source clipping and prior-half persistence remain device-unverified.**
E cannot honestly be marked fully complete, nor can A–K be declared clean,
before the consolidated build and same-build device checks.

## E-62 — Foreign-owner immutable mask must invalidate source comparison

An independent read-only review of E-11–E-61 identified a consistency gap in
E-8: its `nativeMaskImmutableGeometryDetails` reader accepted a native mask
from a Flexbox O/P cache by class and constructor coordinates but, unlike
E-4/E-10/E-12, did not verify immutable owner `k === flex`. A reused or
foreign-owner mask would then be compared against this host's unrelated live
Flex lines. That can generate a false edge-drift candidate or an apparently
complete immutable geometry inventory.

The bounded reader now rejects any mask whose reflected owner is not the
exact inspected Flexbox. As with a failed reflection, the corresponding
snapshot is `null` and the policy reports `immutableComplete=0` rather than
emitting false-complete comparisons. A source-contract Kotlin regression
guards the host-identity check. This is a conditional evidence-integrity
fix, not proof Apple Music actually stores foreign masks, and no Gradle,
Python, lint, APK or device validation was run for it.

## E-63 — A scaled native ReadingView cannot be reconstructed at raw holder origin

`AppleHangulReadingForeground.draw` previously discarded failed
`AppleOverlayTranslationOffset.capture` (scale/rotation/non-finite values)
and drew at the untransformed location while the native ReadingView's alpha
had already been suppressed. This can make a copied phonetic line visible
when the native child is scaled down or rotated out of place. During its
already scheduled paint-owner update, ReadingView now tests the exact
descendant-to-holder additive transform before attaching the outer overlay.
An unsupported path detaches the copied painter and restores the native
fallback, provided that the existing source-structure gate still allows it.
The drawable itself skips a source copy when that transform becomes
unsupported between updates. Its existing pre-draw watcher requests the
already-owned paint-layer update immediately on a one-shot support loss;
meaning uses its one shared presentation refresh (F-5). No new periodic
timer, invented Canvas Matrix or native mask mutation is introduced.

Pure fallback/one-shot transition and source-wiring regressions are authored but not
run. Host scale/rotation incidence, same-frame fallback restoration and
actual Android 16 rendering remain acceptance-gate questions.

## E-64 — Prevent synthetic soft-wrap phonetics from floating beside transformed source

The third holder-overlay draw path, `AppleNativeSoftWrapReadingOverlay`,
previously ignored `AppleOverlayTranslationOffset.capture` failure and
painted extra Hangul rows at the raw Japanese source origin. A scaled or
rotated native source can therefore move while the copied synthetic rows
stay full-sized in unrelated holder coordinates. The soft-wrap painter has
no independent native Hangul fallback for these *additional* visual lines,
so it now **withholds** that copy on an unsupported transform rather than
misrepresenting its position.

It keeps the existing pre-draw watcher active even if the first draw
cannot paint, and the shared transform gate invalidates on an unsupported
to supported transition as well as on the initial loss. This lets the
synthetic rows resume when native geometry becomes additive again, without
a new timer or a speculative full Canvas Matrix. Original source-line gap
spacing remains governed by the existing lifecycle. Thus temporarily blank
reserved Hangul slots are a deliberate conditional fail-closed compromise,
not a claim of a same-frame seamless substitute.

One further Python source contract and the expanded pure transition case
were authored but not run; real Apple 6.5.3 scaling incidence and pixels
still require the final A–K device gate.

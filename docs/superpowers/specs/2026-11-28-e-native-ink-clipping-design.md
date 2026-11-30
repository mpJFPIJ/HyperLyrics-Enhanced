# E — native lyric / Hangul ink clipping design (2026-11-28)

## Intent

Preserve complete Japanese source and Hangul reading glyphs while preventing a
separate Korean reading from painting into the adjacent native text line. The
user reports cropped glyph tops/bottoms, a thin white horizontal edge, and an
old glyph's lower portion appearing when the next lyric arrives. E is a
rendering/ownership problem; do not solve it by changing phonetic timing or
lying about the layout's source-to-sound correspondence.

## Evidence and decision boundary

- Apple Music 6.5.3's `FullWidthAlphaGradientFlexboxLayout` computes its own
  `saveLayer`/`LinearGradient` mask from live Flex lines. The current module
  adds `ReadingView` inside the same Flexbox and draws its real Layout again in
  a holder overlay. The interaction is a confirmed structural mechanism, but
  its exact effect on an E frame is not proved without matching-build device
  data. Keep host masking unchanged until it is measured.
- `AppleNativeSoftWrapReadingOverlay` has a deterministic geometry defect:
  it translates `StaticLayout` to `nativeBaseline + nativeDescent +
  0.12 * textSize` as if the layout's top were its glyph ink top. A
  `StaticLayout` with first baseline 16px and font-top -22px has **ink at
  -6px relative to that origin**. For a native baseline of 98px, native
  descent 4px, full font bottom 6px, and 20px Hangul, its reading font top
  is 98.4px, overlapping the Japanese font envelope ending at 104px.
- The same overlay reserves `layout.height + 0.3 * textSize` and uses
  `includePad(false)`. Font ink can legitimately extend past the reported
  Layout height. Furthermore, the next native Japanese baseline can advance
  less than its font's own top-to-bottom envelope, so the reservation must
  consider both the full Hangul extent **and the measured original native
  adjacent-line ink clearance**. The holder itself remains a hard clip boundary.
- Other painter paths already have bounded clip, source-ink and gradient-mask
  diagnostics. Absence of same-APK trace must not be turned into a claimed
  on-device fix.

## Approach selected

1. Keep Apple's original word nodes and their native clocks untouched.
2. For internally wrapped source TextViews, anchor each early reading row's
   **first font-metric top** below the native font-metric **bottom**, using
   Android's actual `StaticLayout.getLineBaseline` and `TextPaint.fontMetrics`.
   Reserve enough extra source line spacing for the larger of Layout height
   and full glyph ink span, plus the existing nominal spacing budget; also
   cover the complete reading envelope when the two original source lines
   have negative font-envelope clearance. Preserve the original Float-based
   30% guard rounding exactly.
3. Preserve the original source font, native word line offsets, holder overlay
   bounds and `resumeIfCompatible` generation/geometry checks. No arbitrary
   global padding, font-size reduction, time offset or per-frame reflow.
4. Test source-derived numeric geometry, large top/bottom overhang, ordinary
   fonts, multi-line readings and invalid layout bounds as plain policy data.
   Keep the regressions unexecuted until the agreed A–K final gate.
5. Record which E paths are provably corrected and which are blocked on a
   same-build Apple Music 6.5.3 NPatch visual/mask trace.

### Subsequent E fallback-font amendment (2026-11-28)

The initial base-paint font envelope is insufficient if Android chooses a
taller fallback font for Hangul or for a native Japanese visual line. The
custom reading `StaticLayout` must explicitly respect fallback line spacing;
the overlay must include each measured line's effective ascent/descent in the
conservative ink envelope, including a possible middle-line extreme. Source
clearance and reading position must account for the native source Layout's
pre-install fallback descent/ascent. Never use *post-install* source descent
to position the readings: it can include the extra spacing this overlay just
injected. All metrics and line bounds must be cached on construction without
adding work to the 16-ms karaoke draw loop. This remains source-level only
until the final A–K verification gate.

The independent follow-up additionally requires separating an existing
TextView's signed line-spacing *extra* from true source glyph descent. Use
Android API 34's spacing-free line bottom where possible and fail closed on
API 33 when host leading could make a legacy estimate unsafe. A same-string,
same-wrap source reflow must recheck measured ascent/descent, not just the
character offsets, before an existing painter can resume. On API 35+, prefer
actual shaped glyph bounds for the rare painted overlay's outer ink guard and
for bounded diagnostic samples, but never replace a larger conservative font
envelope with smaller glyph bounds. The diagnostic may not change foreground
draw ownership or leak lyric text.

## Alternatives considered

- Enlarging every holder and turning off clipping globally risks drawing an
  old reading over the next RecyclerView row. Rejected without device proof.
- Removing `ReadingView` from the native Flexbox might avoid its mask input,
  but changes native source row geometry, scroll hit areas and bind lifecycle;
  this is an architectural option only after measurement, not this patch.
- Moving the overlaid glyph origin by a fixed number of pixels does not
  account for actual glyph top/bottom metrics. Rejected.

## Acceptance and exclusions

- A pure regression must show the old origin overlaps native ink and the
  corrected origin clears it, with a sufficient reserved gap for measured ink.
- Existing detached/rebound source snapshots, native line spacing restoration,
  holder generation and source glyphs must remain unmodified by the fix.
- No claim of an APK that compiles, green unit tests, absence of clipping on
  the device, or completed A–K acceptance until the final consolidated gate.

# I-60 — island background-color bitmap sampling rollback

## Source-confirmed failure

`IslandBackgroundColorSampler.sampleDrawableNow` creates its 32×32
bitmap *before* cloning the incoming `Rect` and restores native
`Drawable.bounds` then calls `bitmap.recycle()` in one `finally`.
If bounds restoration throws, the latter cleanup never runs, the
exception leaves the nullable color fallback, and the temporary sample
is abandoned. A failing recycle also leaks an exception into island
theme/background resolution and may hide the primary draw failure.

## Decision

This is a **scalar sample**, unlike I-58/59's owned-artwork transfer:
the bitmap must be recycled on successful sampling as well as failure.
Add a separate small pure helper `sampleRestoringSource`: independently
attempt sampling, original-bound restoration and temporary release;
report cleanup faults best effort and return the color only if all
operations succeeded. Capture `Rect(bounds)` before allocating the
Bitmap. Leave sample size, opaque-pixel filter, TTL, gradient/color
fallback, native shader and artwork ownership unchanged.

Do not use the I-58 transfer helper: it intentionally retains the
successful resource for the cover owner and would leak successful
scalar samples. Source/JUnit tests will be authored only; Android
execution remains deferred to the consolidated A–K gate.

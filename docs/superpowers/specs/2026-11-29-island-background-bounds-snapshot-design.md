# I-67 — native island background bounds snapshot before sampling

## Root-cause evidence

`IslandBackgroundColorSampler.sampledColor` reads `drawable.bounds`
outside an exception guard. If an OEM Drawable getter throws, the
nullable `drawableColor` path escapes before trying the existing native
background and solid-color fallback chain. The returned bounds `Rect`
is also mutable; the Drawable can change it during rasterization, so
the cached dimensions may no longer correspond to the sampled frame.

I-60 guarded post-allocation draw, bounds restoration and bitmap
release inside `sampleDrawableNow`, but not this caller-side initial
getter. This stage completes that specific boundary, not a new color
algorithm.

## Approaches

- **Selected:** snapshot `Rect(drawable.bounds)` under `runCatching`
  at the top of `sampledColor`, returning null on failure. The snapshot
  is then used consistently for eligibility, TTL cache lookup, the
  32×32 sampler and cached width/height.
- Catch only getter error while retaining a borrowed mutable `bounds`:
  avoids the crash but leaves cache dimensions exposed to mutation.
- Guard the whole `resolveIslandBackgroundColor` operation: hides other
  source bugs and would bypass its existing fallback order.

## Boundaries

The native snapshot must occur before Bitmap allocation. Keep the
current TTL, sample dimensions, color policy and fallback order.
Write regression source contracts without running them. The original
host getter failure and concurrent bounds mutation remain A–K device
fault injection scenarios, not source-proven runtime outcomes.

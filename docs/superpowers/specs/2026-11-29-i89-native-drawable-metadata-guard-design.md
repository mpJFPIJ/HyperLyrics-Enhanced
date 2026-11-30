# I-89: Fail closed on exceptional Drawable metadata getters before sampling

## Evidence

`MediaArtworkSampler.sample(drawable)` now snapshots/rolls back bounds correctly (I-79), but first reads `BitmapDrawable.bitmap`, `Drawable.intrinsicWidth`, and `Drawable.intrinsicHeight` directly. OEM Drawable implementations may throw during metadata access; `scheduleCoverColors` and `scheduleCustomFlowColors` invoke this sampler without a local catch, so those exceptions can interrupt expanded island palette/texture updates before owned sampling begins. This is a missing exception boundary confirmed by source, not an observed OEM stack trace.

## Options

1. **Chosen:** Guard the BitmapDrawable getter and both intrinsic dimensions before allocation. If bitmap getter fails, permit the existing drawable-render fallback; if dimensions are missing/throwing/nonpositive, return null without allocating.
2. Wrap the entire ambient binding callback, which would hide unrelated UI errors and not clarify sampling failure.
3. Skip all BitmapDrawable fast-path sampling, adding expensive raster work for healthy inputs.

## Boundaries

- Keep hardware/ARGB bitmap handling, the maximum-size scaling and drawing geometry unchanged.
- Do not change valid drawable results or Bitmap ownership.
- Tests are pure/source-authored and not executable until final A–K.

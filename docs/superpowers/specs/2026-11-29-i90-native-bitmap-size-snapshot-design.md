# I-90: Guard original Bitmap dimensions and validity before media sampling

## Source evidence

`MediaArtworkSampler.sample(bitmap)` tests `bitmap.isRecycled`, `width`, `height` and computes its pixel count from subsequent direct width/height getter reads. Any exceptional OEM/hardware Bitmap getter exits sampling before the existing guarded `Bitmap.copy`/`createScaledBitmap` calls. The BitmapDrawable fast path from I-89 delegates to this function, so a native Bitmap getter failure still escapes that pathway. Re-reading mutable native properties also risks inconsistent size decisions. These are source-confirmed unguarded accesses, not a measured device fault.

## Options

1. **Chosen:** A pure nullable size-snapshot helper queries recycled/width/height once in a single exception boundary, rejecting null/invalid values. Use the snapshotted sizes for pixel limit and scaling; actual Bitmap.copy/scale semantics remain unchanged.
2. Add a catch around every individual getter: duplicates policy and may read inconsistent dimensions.
3. Always copy first to avoid hardware getters: Bitmap.copy still needs a valid source and may be more expensive.

## Constraints

- Original caller-owned Bitmap must never be recycled.
- The 100×100 cap and scaled width/height rounding remain identical for stable inputs.
- On getter exception return null without allocating sample.
- Tests source-authored; final A–K gate is the only executable verification.

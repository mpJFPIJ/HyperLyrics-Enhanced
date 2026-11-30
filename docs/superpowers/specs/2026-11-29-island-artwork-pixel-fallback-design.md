# I-64 — bounded hardware artwork pixel visibility fallback

## Source-confirmed issue

`IslandAlbumCoverStyleHooker.hasVisibleArtworkPixels` samples up to 4×4
`Bitmap.getPixel` cells. If the first read throws (for example, a
hardware-only Bitmap), it creates a software ARGB_8888 copy and calls
**itself** on the copy. If `getPixel` also throws on that fallback copy,
the recursion creates a second copy, then a third, with no bounded stop
condition. A failed copy allocation or copied Bitmap recycle also
escapes the caller's expected Boolean artwork-usability gate.

## Design

Extract the unchanged 4×4 alpha sample grid into a pure Kotlin
`hasVisibleSampledPixels` helper. Perform the initial native sample
inside one `runCatching`; on failure, make **at most one** ARGB_8888
software copy and sample it with the same pure helper, not recursive
`hasVisibleArtworkPixels`. Regardless of copy-sample result or failure,
attempt to recycle the temporary copy independently. Any copy or pixel
failure should return false, allowing the caller's existing fallback
artwork route; cleanup faults are best effort and cannot crash the
native island callback.

Use a pure generic `primaryThenCopiedSample` helper for exception and
resource ordering tests without Android Bitmap runtime. Do not change
the visibility-alpha threshold, sample coordinates, zero-copy fast
path, cache identity, artwork pixel representation or native shader.

Only source-author tests during I-64. The final A–K gate must test
hardware Bitmap inputs and anomalous OEM software copy behavior, plus
visually compare gradient continuity and fallback FPS.

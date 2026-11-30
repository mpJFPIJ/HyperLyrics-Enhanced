# I-88: Own scaled media Bitmap through config inspection and conversion

## Source evidence

`MediaArtworkSampler.sample(bitmap)` produces an owned scaled Bitmap for sources over the 100×100 pixel cap. It then reads `scaled.config` without protection; if the native config getter throws, that already allocated sample is lost. If the source is not ARGB_8888, `scaled.copy` is guarded but the subsequent `.also { scaled.recycle() }` can throw and override a successfully copied output. The caller gets no Bitmap while the original resource may remain live. This is source-confirmed ownership/exception ordering, not a device-reproduced leak.

## Approaches

1. **Chosen:** A pure helper accepts an owned sample, checks format safely, converts when needed and always attempts to discard the original when it cannot be returned directly. A failed config getter still tries ARGB conversion; a failed conversion returns null and releases the sample. Never return the original after disposing it.
2. Catch only `scaled.config` and return null: still leaks the owned scaled Bitmap and loses possible software-copy recovery.
3. Directly force ARGB in the scaling API: `createScaledBitmap` does not expose output config as an argument.

## Constraints

- Preserve original 100×100 cap and success-path pixels.
- Preserve direct return of an already ARGB_8888 scaled Bitmap.
- Do not dispose the original *caller-owned* input Bitmap; only the scaled temporary.
- Test source first; execution deferred until the single final A–K gate.

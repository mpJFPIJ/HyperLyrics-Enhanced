# I-18 — renderer intermediate Bitmap and GPU ownership

I-17 ensures the source bitmap is recycled on all exits but individual
render helpers still allocate multiple intermediate Bitmaps and GPU
objects with cleanup only on normal completion:

- `renderCoverArt` owns scaled tiles, mosaics, transformed tiles,
  corrected mosaic and hardware blur output.
- `renderBlurredCover` owns a crop and blur output.
- `renderRadialGradient` and `renderLinearGradient` can throw after
  allocating their returned bitmap, leaving no caller to recycle it.
- `centerCrop` owns a scaled bitmap and potentially a separate crop
  window before returning a further mutable copy; `createBitmap` may
  alias its input when no actual crop is required.
- `hardwareBlur` allocates ImageReader, RenderNode, HardwareRenderer
  and a wrapped hardware Bitmap; allocation outside its `try` or not
  recycling the wrapper can leave native GPU allocations behind.

Use scoped `try/finally` to release intermediates on success and
failure. Never recycle input aliases (the transformed tile may alias
the tile; crop window may alias the scaled or original bitmap). Treat
all returned bitmaps as independent caller-owned copies, preserve
existing geometry/filter algorithms and final color output. Ensure
each GPU object is cleaned if a later construction step throws. After
copying a hardware Bitmap into an independent software Bitmap, recycle
the wrapper before closing its HardwareBuffer.

Author non-executed source contracts; compare screenshots, bitmap
recycle counts and GPU/native memory only in the final A–K gate.

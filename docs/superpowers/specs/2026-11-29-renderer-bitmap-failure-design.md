# I-17: Notification renderer bitmap ownership on failure

The renderer turns an Icon/Drawable into an owned temporary Bitmap and
recycles it manually on only a few normal return paths. If source
fingerprinting, palette extraction, GPU drawing or cache insertion
throws, that source may skip `recycle()`. A cache-only allocation
failure can also discard a successfully rendered result, because the
caller treats the cache as mandatory. `Drawable.toBitmapSafe` similarly
allocates a Bitmap but returns null on an exception without recycling
the already-created buffer.

Changes:

- Enclose the entire source-image render path in `try/finally` and
  recycle the source exactly once on every normal/exceptional exit.
- Treat insertion of an immutable bitmap cache **copy** as optional;
  cache allocation failure must not discard the caller-owned result.
- Treat a null bitmap cache copy as a miss/non-insert, never store null.
- If drawable painting or original-bounds restoration fails, recycle
  the temporary drawing buffer before returning null.
- Keep LruCache copies separate from the bitmap passed to callers, and
  preserve style/colors/fingerprint behavior on the successful path.

Author Python source-contract checks, unexecuted. Test real OOM/graphics
recovery, native memory and visual frame parity only in final A–K gate.

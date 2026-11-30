# I-79: Restore or discard owned bitmap in shared drawable media sampling

## Root-cause evidence

`MediaArtworkSampler.sample(drawable)` is used by expanded-island ambient palette and other cover-color consumers. It allocates an owned `Bitmap` before snapshotting `drawable.bounds`, so an OEM bounds-getter failure leaks the bitmap. It then returns a captured bitmap from a `try` even though `finally { drawable.bounds = originalBounds }` may throw: on that path the caller receives no result while the newly allocated Bitmap is never recycled. The existing draw-error catch recycles, but it cannot catch a later restoration failure. These are source-confirmed exception/ownership gaps, not measured native memory growth.

## Options

1. **Chosen:** Snapshot bounds before allocation; use a pure transactional helper that allocates, draws, restores and discards on either failed phase. Make discard failures best-effort. Keep the sample cap/draw size and successful return behavior unchanged.
2. Add another `finally` around the existing allocation but allow a failing restore to override return; cannot reliably transfer or release ownership after the exception.
3. Catch only the getter; still leaks after restore failure.

## Constraints

- No mutation of original Drawable bounds on allocation failure.
- Successful draw **and** restoration are both required to transfer owned Bitmap to caller.
- No new synchronous Bitmap copies, color changes, native mask/shader edits or expanded palette changes.
- Author pure tests first; user defers all execution to final A–K gate.

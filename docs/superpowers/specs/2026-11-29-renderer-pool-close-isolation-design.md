# I-45 — media background renderer pool close isolation

## Observed source path

`MediaBackgroundRendererPool.releaseAll()` clears its weak classloader
registry, then loops directly over every renderer's `close()`. A throw from
one renderer's bitmap cache eviction skips every later renderer. Inside a
renderer, `renderCache.evictAll()` can invoke a bitmap-recycle callback and
prevent `profileCache.evictAll()` if that callback throws.

## Decision

- Continue to remove renderer records before closing, so old loaders are no
  longer retrievable after terminal shutdown.
- Attempt `close()` independently for every renderer using the notification
  best-effort runner. Log failures without allowing a bad logger to stop
  later cache retirement.
- Within `close()`, mark renderer closed and clear reflective loader handles,
  then independently evict bitmap and profile caches.
- Catch failures in bitmap recycling callbacks so cache eviction can proceed
  across other entries while still reporting a sanitized failure.

## Verification boundary

Pure failure-injection and structural tests only; runnable tests/builds,
actual Bitmap recycling and live loader GC remain at final A–K gate.

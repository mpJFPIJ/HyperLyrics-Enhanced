# I-46 — island gradient cover release isolation

## Source evidence

`restoreAllGradientCovers()` restores weak gradient states with a direct
`forEach`, then clears the table. One native View setter failure skips the
rest of the gradient covers and prevents the clear. The caller,
`IslandAlbumCoverStyleHooker.releaseAll()`, in turn executes rotation,
gradient and native holder restoration sequentially; a gradient error skips
all holder restoration. The companion `cleanup()` also has a direct sequence
whose first error skips later cached/embedded resource retirement.

## Decision

- Reuse the existing `RuntimeResourceCleanup` aggregator so each resource
  gets an attempt and an aggregate error is passed to the hot-reload
  coordinator. Do not conceal uncertain native restoration as success.
- Attempt each gradient cover independently; remove successful/collected
  weak entries while retaining failed weak owners for the next cleanup
  attempt. Terminal `cleanup()` still retires its cache table after retry.
  Preserve the original main-thread-only hot-reload sequence.
- Stop pre-draw callbacks before native rollback but keep the icon's strong
  attach-listener anchor until all potentially throwing setters succeed.
  Also keep the targeted single-cover weak entry on a failed restoration.
- Independently attempt rotation, gradient restore and each native album
  holder; keep `restoringNative` reset in `finally`.
- Independently attempt each `cleanup()` phase (queued callbacks, rotations,
  gradient state, tracked holders and weak caches, embedded cover).
- Do not change native shader/lyric mask rendering or bitmap geometry.

## Verification

Pure failure-injection and source-contract tests are authored but not run;
the agreed one-shot A–K gate remains authoritative for Android behavior.

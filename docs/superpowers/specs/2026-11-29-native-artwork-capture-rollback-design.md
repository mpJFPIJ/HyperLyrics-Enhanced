# I-59 — native island artwork cache capture shares rollback contract

## Confirmed adjacent defect

`Drawable?.toCaptureBitmap(view)` in `IslandAlbumCoverArtwork.kt`
repeats the original I-58 failure pattern: it allocates a temporary
bitmap before reading `drawable.bounds`, and restores source bounds
in `.also` before conditionally recycling an unsuccessful draw. A
throwing native getter/setter can therefore abandon the sample; a
recycling error escapes the null fallback. Transparent/no-visible-ink
captures are a separate legitimate `null` result that must recycle.

## Design choice

Generalize I-58's `captureRestoringSource` to accept nullable results:
`capture: () -> T?`. A null result means **no transferable resource**,
so it triggers disposal even if drawing and bounds restoration
themselves succeeded. The shared transaction restores source bounds
after a capture attempt and returns the artwork only if capture is
non-null and restoration succeeded. Snapshot source bounds before
allocating; keep size, `hasVisibleArtworkPixels` sampling, ownership
flag, callback scheduling, cache policy and fingerprint untouched.

Use existing `HookLogger` for only unexpected restoration/disposal
failures. Neither normal blank artwork nor a drawable draw error should
create a new stream of warnings. The non-owned bitmap fast path remains
zero-copy and must never be disposed by this transaction.

## Alternatives and caveats

- Duplicating try/finally would repeat the same subtle owner contract.
- A synthetic exception for empty artwork would allocate an exception
  on a common legitimate blank/native image path.
- The separate cache-publication callback is a distinct ownership
  boundary to review in I-60; it is not changed in this stage.

Test code is authored but not executed until the single A–K gate.
Source-correctness is not proof of device draw, cache retention or FPS.

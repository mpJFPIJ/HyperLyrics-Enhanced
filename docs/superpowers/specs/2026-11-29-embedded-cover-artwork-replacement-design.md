# I-63 — incoming embedded cover bitmap ownership on failed replacement

## Confirmed transfer ambiguity

`EmbeddedIslandAlbumCoverView.updateArtwork` first releases the old
owned bitmap, then assigns the new bitmap and calls native `invalidate`.
`EmbeddedIslandAlbumCoverDrawable.updateArtwork` similarly recycles
its old bitmap, assigns the new bitmap, clears transition textures and
calls `invalidateSelf`. Their caller `applySmall` / `applyBig` previously
offered no exception cleanup for the incoming owned sample. If old
bitmap disposal throws *before* assignment, the incoming sample is
abandoned. Conversely a failure after assignment must not recycle it:
the live native cover has already adopted it.

## Choice

Add an explicit read-only `hasAdoptedArtwork(artwork)` query to both
cover objects. Guard only the `updateArtwork` call with a pure
`transferArtworkOrDiscardIfUnadopted` helper: on failure, check the
actual bitmap reference and owned flag; discard the incoming temporary
sample if and only if it is still unadopted. If the adoption check itself
throws, fail closed and **do not recycle** an ownership-uncertain sample.
If disposal also fails, retain the original update failure and attach
the later cleanup failure as suppressed diagnostic evidence. When the
update succeeds, no extra work or reflection is performed.

The controller's creation/binding owner reservation, native view
geometry, fingerprint comparison, post-handoff animation and Apple
mask/shader remain unchanged. Do not treat post-adoption failures as
reason to remove an installed native cover: retirement already owns
that lifecycle. Source-only tests cannot exercise OEM `invalidate`
side effects; defer them to final A–K gate.

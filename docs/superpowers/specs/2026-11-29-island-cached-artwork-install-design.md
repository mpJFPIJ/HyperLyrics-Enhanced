# I-71 — cached island artwork recovery is a best-effort native transaction

## Source-confirmed failure path

`ensureArtworkContinuity` now safely checks native artwork visibility
(I-70), then reads `MediaMetadataHelper.currentCachedArtwork`, calls
native `ImageView.setImageBitmap`, and optionally logs the bitmap's
size. All three steps still run directly inside real/fake and geometry
island bind hooks. MediaSession token resolution can throw during cache
lookup; an OEM ImageView setter can throw before or after the borrowed
cache Bitmap is assigned; even DEBUG bitmap dimensions/log formatting
can throw after successful installation. None of these errors should
block the remaining native island bind pipeline.

## Decision and alternatives

Add pure generic `tryRecoverCurrentArtwork` with an ordered, nullable
lookup→native bind→best-effort diagnostic contract. If lookup is null
or throws, return false without binding. If native bind throws, return
false but never recycle the borrowed cache bitmap (it may have been
assigned just before the exception). Once binding returns normally,
diagnostic failure must not turn it into a false failure. The existing
current-song identity check stays in `currentCachedArtwork`, and
neither request generation nor cached Bitmap ownership changes.

Alternatives: catching the whole island hook would also swallow failures
in unrelated width/gradient operations; eagerly recycling a bitmap on
setter failure could invalidate artwork already assigned to the native
ImageView. A local transaction boundary is narrower and preserves
the original true/false meaning.

Source-authored JUnit tests are not executed until the final A–K gate.
Device tests must distinguish setters throwing before and after native
assignment and check original/reading/translation visual continuity.

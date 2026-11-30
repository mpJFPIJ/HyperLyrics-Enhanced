# I-62 — native artwork cache publication ownership

## Confirmed failure and ownership ambiguity

`scheduleNativeArtworkCapture` first creates an optional owned Bitmap,
then calls `MediaMetadataHelper.cacheCapturedArtwork`, and recycles its
sample only after a *normal* false result. A cache/pixel/notification
exception escapes the Handler callback before the false-path recycle;
an allocated native bitmap can be lost.

The cache helper stores the Bitmap and **then** invokes DEBUG logging
and artwork-resolved notification. An exception in those post-commit
effects cannot safely be treated as publication failure: recycling the
sample would leave a recycled Bitmap inside the live media cache.
`cacheArtwork` can also throw during cache maintenance after insertion;
the caller cannot infer ownership from exception alone.

## Choice

1. Make `cacheCapturedArtwork` report only a Boolean publication
   outcome, including after exceptional cache maintenance: on an
   exception, re-check whether this exact Bitmap instance remains
   under the selected cache key while holding `artworkLock`.
   If it remains, ownership transferred and return true; otherwise
   report false for caller disposal. Report failures best effort.
2. Contain logging and observer-post errors **independently after
   ownership transfer** so a committed Bitmap is never recycled by
   the callback because a secondary observer threw. Still attempt
   notification if DEBUG logging fails.
3. Add a pure `publishOwnedCapture` helper to the delayed callback:
   invoke the publish function, mark success only from its returned
   Boolean, complete that request on success, and dispose an unaccepted
   *owned* temporary sample. A borrowed `BitmapDrawable` input is
   never recycled. A failing cleanup or diagnostic cannot escape the
   Handler Runnable or suppress the other steps.

Cache keys, priority/fingerprint deduplication, current-song token
validation, callback delay and actual published pixels remain
unchanged. Concurrent replacement after successful publication still
follows the cache's existing eviction/GC policy; returning true does
not promise permanent retention in the bounded cache.

Tests are authored without running them. A–K must test before-commit
native failures, after-commit callback failures, concurrent song
switch and bounded cache ownership on the real rootless host.

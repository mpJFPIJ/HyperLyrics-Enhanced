# I-65 — native artwork cache insertion evidence under concurrent replacement

## Independent-review finding validated against source

I-62 recovers from a throwing `cacheArtwork` by checking whether the
**current** `artworkCache[cacheKey]` still refers to the submitted
bitmap. But `cacheArtwork` holds `artworkLock` while writing, then
releases the monitor when an exception propagates. Another thread can
fetch that inserted Bitmap and replace/evict the map entry before the
I-62 exception handler reacquires the lock. A false identity probe
then tells the delayed native callback to recycle a Bitmap already
observed by another owner. A failing identity probe is likewise not
proof of safe disposal.

## Choice

Add a local insertion receipt to the native cache write: extend the
private `cacheArtwork` method with an optional `onInserted` callback,
invoked immediately after successful insertion **under the same cache
lock**. The native `cacheCapturedArtwork` call sets a local `inserted`
Boolean from that callback. On any write exception, accept/retain the
sample when insertion was witnessed regardless of later map contents.
Only when insertion was not witnessed, attempt the old exact-identity
probe; a **failed probe is ownership-uncertain and conservatively
retained**, while an unequivocal false can be disposed by the caller.

The receipt is a local Boolean setter only, not a user hook or callback
that can execute external code while the cache monitor is held. Other
`cacheArtwork` callers keep the default no-op argument. Keep cache
priority/fingerprint/eviction order, UI notifications and request
cadence unchanged. This favors retaining a potentially unowned Bitmap
over recycling a bitmap that may still be displayed by another party.

Source tests cover commit evidence and probe failure via a pure policy
helper; no executable tests or device work before final A–K gate.

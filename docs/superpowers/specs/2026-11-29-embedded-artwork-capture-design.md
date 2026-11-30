# I-58 — embedded drawable bitmap capture rollback

## Source-confirmed failure windows

`EmbeddedIslandAlbumCoverController.artworkFrom` allocates an owned
`Bitmap` before copying a non-bitmap `Drawable`'s source bounds. A native
`Drawable.getBounds()` failure therefore abandons an allocation. After a
draw/fingerprint attempt, the `also` restoration of original bounds runs
before bitmap disposal. A throwing OEM `setBounds` can abandon even a
successful capture, escape the former `null` fallback and strand the
source with modified bounds. A failing `Bitmap.recycle()` can also mask
the initial draw failure.

## Chosen design

Snapshot the original source bounds before allocating. Once allocated,
use a small pure Kotlin transaction helper that always attempts both
the capture and original-bounds restoration, regardless of capture
success. Return the captured artwork only if **both** steps succeed.
For any failure, attempt disposal of the temporary owned bitmap,
separately containing cleanup/reporting exceptions. Log exceptional
restoration/disposal best effort; keep ordinary draw failures as the
existing `null` fallback. Bitmap ownership transfers to the caller only
after successful restoration; the helper never disposes it on success.

The helper takes actions rather than Android bitmap/drawable types so
its real failure sequencing can be covered in local JVM source-authored
tests without depending on Android stubs.

## Alternatives and boundaries

- An inline `try/finally` is fewer files but leaves only source-string
  assertions for this platform-dependent failure order.
- Recycling every drawing result in `finally` would invalidate the
  successfully transferred artwork.
- Returning a capture when source restoration failed risks mutating
  the native drawable's visible state; discard that sample instead.

A host `Drawable` whose bounds setter always throws cannot be forcibly
restored by the module; this remains a recorded OEM integration risk.
No change to Apple Music 6.5.3 mask/shader geometry or animation policy.
No executable test, Gradle, Python, lint, APK, CI or device activity until
the agreed one-shot A–K final gate.

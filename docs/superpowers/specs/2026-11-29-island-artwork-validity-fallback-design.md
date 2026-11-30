# I-70 — native cover validity probe must not block cached-artwork recovery

## Source-confirmed boundary

`ensureArtworkContinuity` is called by real/fake island artwork and
native geometry bind paths. Its first expression directly reads
`imageView.drawable.hasUsableArtworkPixels()`. Both `ImageView.drawable`
and a custom Drawable's intrinsic dimensions can throw on an OEM
host; the nullable cached-artwork recovery does not run if that
preliminary visibility probe propagates an exception. A subclass of
`BitmapDrawable` or an anomalous Bitmap getter can also throw during
the shared extension's pixel visibility check.

## Choice

Fail open to the existing **cache fallback** when this preliminary
native visibility probe throws. Contain the full ImageView getter call
in `ensureArtworkContinuity`; also contain the direct extension
implementation so other future consumers cannot propagate an
untrusted Drawable/Bitmap getter failure. Preserve the positive case:
a visibly usable native image still returns false and is not
overwritten by the cache. This change does not make cache
`setImageBitmap` a no-throw operation or guarantee the cached artwork
matches the host; existing title/artist token identity checks remain.

Alternatives rejected: always overwrite native imagery from cache
(would disrupt valid source art), and catch the entire bind/gradient
pipeline (would obscure other independent host integration errors).

Source test contracts are authored but not executed until A–K. Device
gate must inject native getters and verify no frame crash or wrong
song artwork after a source switch.

# I-100 rejected wave artwork must not poison refresh fallback — design

## Root cause trace

`onMediaArtworkUpdated` previously stored incoming media art as
`lastArtworkRef` before validating that its track metadata matched the
current lyric song. If the MediaSession cover still represented old
song A during lyric switch to B, the mismatch path intentionally
rejected its palette and scheduled a deferred recheck — but left A as
the fallback for `refresh()`. A preference refresh while MediaSession
continued to disagree could then use the rejected A cover and apply
its palette over B, violating the original rejection intent.

`refreshColorsFromMediaSession` already stores `lastArtworkRef` only
**after** the same title-mismatch policy accepts the cover.

## Decision and alternatives

- **Selected:** defer `lastArtworkRef` assignment on the enabled
  renderer-ingress path until after title/artist/album validation.
  Keep feature-disabled artwork retention unchanged for future enable.
- Clear all cached covers on mismatch: removes a previously valid
  fallback without proving it is stale; can make colors disappear.
- Remove last-art fallback: breaks legitimate MediaSession unavailability.

## Contract and unresolved limits

- Rejected artwork cannot replace the enabled wave's last accepted
  fallback; no cover is recycled or copied.
- Matched cover and disabled-mode cache behavior remain as before.
- Existing bounded deferred retry stays intact; no new timing policy.
- Native SetLottieColorHook bitmap fallback has a separate provenance
  and is not redefined in this stage; device evidence is still needed.
- Regression JUnit methods authored first, unexecuted until final A–K.

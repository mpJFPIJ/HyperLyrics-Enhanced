# I-94 wave artwork liveness guard — design

## Evidence and intent

Wave artwork ingress still directly accesses the native Bitmap
`isRecycled` getter in `refresh`, `onMediaArtworkUpdated`, and
`refreshColorsFromMediaSession`. An exceptional getter can abort
preference refresh (even its desired-color replay) or the song-change
deferred retry decision before reaching the safe I-90 sample path.
Native callback fallback also reads liveness before attempting scheduling.

## Chosen approach and alternatives

- **Chosen:** a pure, exception-contained liveness predicate that returns
  false on getter faults, applied only to ingress and native fallback.
  A failed media-session check follows the existing deferred-retry policy.
- Broadly wrap all refresh functions: hides failures unrelated to Bitmap
  state and changes other control-flow guarantees.
- Introduce another Bitmap copy: unnecessary, and the caller owns its cover.

## Contract and limitations

- A healthy non-recycled Bitmap still enters the existing pipeline; recycled
  or exceptional metadata is treated as unavailable.
- No Bitmap recycling or ownership transfer at ingress; existing callbacks
  and two-attempt media recheck policy remain unchanged.
- Newly authored JUnit regression tests stay **unexecuted** until the user's
  single final A–K validation gate. No claim of device-fixed symptoms.

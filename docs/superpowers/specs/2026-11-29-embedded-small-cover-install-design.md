# I-53 — small embedded island cover child installation ownership

## Evidence

`EmbeddedIslandAlbumCoverController.applySmall()` currently constructs a
cover View and calls `frame.addView(cover, params)` before storing its
`SmallState`. If the native host attaches the child and then throws, the
caller has no owner record for the attached child. The incoming sampled
Bitmap has not yet been transferred and is correctly recycled on the
exception, but the blank embedded child may remain attached and invisible
to source restoration/terminal cleanup. Synchronous native addView
callbacks can also reenter source switching while a new child is being
installed.

## Selected design

- Reserve a `SmallState` with a weak cover View and source reference
  **before** invoking native `FrameLayout.addView`, with an explicit
  `installationInProgress` marker. Perform native `addView` outside the
  weak-map lock. Keep the state on exceptions; discard only the incoming
  artwork not yet adopted by `cover.updateArtwork`.
- `retireSmallState` atomically records a pending retirement and refuses
  to detach or release while installation is in progress. After native
  `addView` returns, recheck owner identity, pending retirement and parent
  before transferring artwork. If reentrant retirement occurred, fail
  closed with the state retained for a later release attempt.
- A pending small state is never reused as a normal installed cover; the
  next application retries its safe retirement first. Existing installed
  covers otherwise keep their normal update/fingerprint policy.

## Alternatives rejected

- Detach and recycle newly created View immediately on any native error:
  an OEM addView may still attach it after the callback, causing a
  recycled drawable/image to become visible.
- Hold the weak map lock across native addView: callbacks may synchronously
  reenter ownership operations, and long native UI work under the map lock
  widens deadlock and ownership uncertainty.

## Constraints

- No change to normal cover pixels, layout params, playback policy,
  native Apple Music shaders or existing bitmap transfer after update.
- No executable tests, Gradle, lint, build/APK, CI, Python or device
  actions until the consolidated A–K final gate.

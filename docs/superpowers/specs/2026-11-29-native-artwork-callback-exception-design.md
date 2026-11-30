# I-68 — delayed native artwork Handler callback failure isolation

## Confirmed source behavior

`scheduleNativeArtworkCapture` enqueues a weak-host callback through
`NativeArtworkCaptureRequests.callback`. The wrapper checks that a
request is current but directly invokes the action without a failure
boundary. Unlike I-62's guarded *post-capture publication*, the action
can still throw before obtaining a `CapturedBitmap`: token lookup,
native `ImageView.drawable` access, intrinsic geometry and host
metadata are all outside the publication helper. One native exception
could leave the module's `Runnable.run` throwing on SystemUI's main
Handler rather than gracefully retrying a later delayed attempt.

## Chosen approach and alternatives

Add an optional `onFailure` callback to the existing generic
`NativeArtworkCaptureRequests.callback`. Catch failures from both
the weak-host identity check and the actual capture action, invoke
diagnostics best-effort and leave that request's validity unchanged.
The actual delayed artwork callback supplies `HookLogger.w` with no
strong native View capture. The weak host reference and ABA-safe
request identity remain exactly as before. A later successfully
scheduled callback can still retry and complete the current request.

Alternatives considered:

- Catch only inside the site-specific delayed action: leaves the shared
  callback wrapper's weak-key registry check unguarded.
- Complete the request on failure: would suppress later scheduled
  retries for transient native failures.
- Retry synchronously inside the failing Handler callback: could loop
  on a consistently broken native getter and stall SystemUI's UI thread.

## Scope and verification boundary

Do not change request generation, animation, artwork pixels,
captured-bitmap ownership, post delay cadence or Apple native mask.
Write pure callback JUnit contracts first. They remain unexecuted until
the agreed single A–K gate, which must inject throwing native getters
and logger faults on the device.

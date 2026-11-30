# I-69 — delayed native artwork schedule rejection and exception isolation

## Confirmed gap

`scheduleNativeArtworkCapture` creates one request generation and posts
several timed callbacks using `fixIcon.postDelayed`. Its original
`forEach` ignored each Boolean result and allowed native `postDelayed`
exceptions to abort the entire scheduling loop. A detached or
misbehaving host could therefore reject a capture attempt with no
diagnostic; a throwing post prevents later delays from even being
attempted. I-68 protects *executing* callbacks, not this pre-execution
boundary.

## Choice

Create a pure `attemptNativeArtworkPost` helper which evaluates the
posting operation once and returns whether it was accepted. A false
return is reported best effort through an optional lightweight DEBUG
callback; a throwing native post is reported best effort through the
existing warning logger. Neither error may propagate or stop later
`CAPTURE_DELAYS_MS` iterations. Retain request generation and its weak
host reference even when no post succeeded: the next actual native
artwork-change event can start a fresh request, and no global strong
View or immediate rescheduling loop is introduced.

Alternatives rejected: mark the request completed on the first
rejection (would invalidate already-enqueued delayed callbacks), or
retry synchronously (could spin on an unattached OEM View and freeze
SystemUI). Do not change the delay list, pixel/caching logic or Apple
native mask.

Tests of the pure post helper are authored, not run; device/Handler
rejection policy and actual retry cadence remain the final A–K gate.

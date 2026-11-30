# E-34: source regression for authenticated rootless trace reception

## Source risk

The DEBUG-only Apple UI trace receiver is exported so a separately
installed NPatch host can deliver it. `AppleDirectIdentityPolicy` also
exposes `LEGACY_UNKNOWN_IDENTITY(true)` for unrelated compatibility flows.
A future simplification to `decision.accepted` would be unsafe here:
the UI trace explicitly requires a fully authenticated Apple UID.

## Work (source tests authored, never executed before A–K)

1. Add a Kotlin source-wiring test requiring the receiver's DEBUG, SDK34,
   exact action, authenticated UID and canonical-payload checks to precede
   logging, with no `.accepted` fallback in that path.
2. Check manifest's exact Apple package visibility and exported action, and
   the sender's Android-14+ identity-sharing opt-in.
3. Keep the runtime receiver, manifest and sender code unchanged. This
   protects source intent; only the A–K device can prove Android actually
   communicates the requested sender UID in the selected NPatch setup.

Run these JUnit tests at the same consolidated A–K gate as the other
E-stage source tests. Do not equate source string checks with runtime
platform behavior or security certification.

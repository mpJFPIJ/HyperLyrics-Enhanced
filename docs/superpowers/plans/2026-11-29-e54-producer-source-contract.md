# E-54 — Verify offline fields are emitted by each Kotlin source producer

E-25's Python cross-language test checks the rootless numeric allowlist
and field priorities, but E-47 now requires every offline safe field to
be present in each Kotlin `details()` payload. A field might remain
allowlisted and prioritized after its producer stops emitting it,
causing all real captures to be permanently incomplete.

Extend the *unexecuted* Python source-contract test to inspect the five
exact `AppleNative*Metrics` Kotlin data-class `details()` string bodies
in `AppleUiProbeSamplingPolicy.kt`. Assert every field listed by the
correlator occurs in its producing class. Keep the check scoped to
existing local source (no Gradle, Python test run, CI, network, APK,
device, or runtime protocol change). Document the assumption guarded.

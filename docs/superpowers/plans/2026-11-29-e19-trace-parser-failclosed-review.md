# E-19 Fail-Closed Trace-Parser Contract Review

**Goal:** Prevent a duplicated metric inside one otherwise sanitized trace line from silently overwriting a previous value and creating a false `comparable=1` or false positive/negative mask candidate.

**Approach:** Audit E-18's parser with the actual `DiagnosticPrivacyPolicy.safeEventBody` stage keys; author an unexecuted duplicate-field regression, then require unique field names per accepted trace line. Document that process identity and frame timing remain external constraints not cryptographically verified by the offline parser.

**Constraints:** Only script/test/doc source changes; do not run Python `unittest`, Gradle, lint, APK, or device tests before final A–K gate. Do not echo malformed input, song text, paths or raw diagnostic lines.

## Tasks

- [x] Add a synthetic duplicate-field overwrite regression source.
- [x] Reject duplicate field names before converting field-value pairs to a dict.
- [x] Reconcile documented semantic limits and perform static diff review.
- [x] Commit the unexecuted fail-closed improvement.

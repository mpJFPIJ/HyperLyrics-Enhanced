# E-47 — Complete means all expected safe fields are present

## Source discrepancy

The E-44 strict cohort gate relies on `TraceAssessment.complete`, but the
offline verifier originally required only a subset of each stage's safe
numeric fields. A sample could be declared comparable even when some
producer-emitted fields (e.g. E-8 `comparedTopMasks` or E-10
`maskRectUnresolved`) were omitted from the export. Those omissions skip
source-proven count checks in `_consistent` while masquerading as coverage.

Every `SAFE_METRICS` key is present in that stage's Kotlin diagnostic
details and rootless field priority. Thus require the complete expected
safe field set in all five stages, *in addition* to the existing
geometry/state/cross-stage qualifications, before setting `complete=True`.
Keep positive incomplete observations as candidates with explicit
uncertainty; do not reinterpret absent metrics as zero.

Correct the synthetic five-stage happy-path records to contain the full
safe field sets. Author regression cases where one otherwise-valid stage
silently loses a diagnostic field, and ensure `--require-both` cannot count
such a sample. Tests remain authored/unexecuted until A–K. No native
rendering, transport schema or signed APK change.

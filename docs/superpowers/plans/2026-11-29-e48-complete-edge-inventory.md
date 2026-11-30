# E-48 — Completed edge geometry must cover the full native mask inventory

The native E-4 producer sets `maskGeometryComplete` and
`maskLineGeometryComplete` through two independent policy functions.
Both functions require `maskRectCount == nativeMaskEntries` before
reporting true. The offline correlator currently enforces only
`maskRectCount <= nativeMaskEntries`; therefore an impossible positive
completeness flag can turn a partial mask probe into a qualified edge
candidate.

Add a source-proven count-equality guard when either completeness flag
equals 1, author shaped and line-envelope mismatch tests plus a genuine
full-coverage control, and record this in the deferred A–K gate.
Do not infer actual GPU pixels or change Android/Apple masks.

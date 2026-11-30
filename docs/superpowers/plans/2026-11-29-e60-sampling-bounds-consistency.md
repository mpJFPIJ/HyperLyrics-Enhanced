# E-60 — Keep complete mask stages inside the Kotlin sampling budget

`AppleNativeMaskGeometryCoverage.MAX_SAMPLED` is 24. The E-4, E-7,
E-8, E-10 and E-12 Kotlin producers refuse to report a complete
population whenever the relevant mask/row snapshot exceeds that
limit. An offline record with a completeness flag of 1 and 25 entries
would therefore be impossible even if generic counts are mutually
consistent.

Pin the source constant to a Python offline bound with an unexecuted
cross-source contract, and reject completed stages whose inventories
exceed it (or whose required native Flex line population is zero).
Keep absent values unknown; do not mistake an incomplete saturated
sentinel for true source data. Author synthetic regressions only.

No runtime, rootless schema, native rendering or final A–K execution.

# E-51 — Incomplete mask stages cannot prove cross-stage count disagreement

The E-24 offline join compares four TOP/BOTTOM cache population pairs.
Some Kotlin producers encode a missing/unreadable native mask cache as
numeric zero **while marking the stage incomplete**. As a result,
`cache_known` can be true and label `cross_stage_cache_disagreement`
for a real 1/2 native cache versus E-10's failed reflective 0/0 read,
even though the failure contains no actual population evidence.

Conservatively require the source stage's own completeness flag for
every population participant, and at least one complete E-4 geometry
survey, before declaring the cross-stage equality checked. Report
`unverified_cache_alignment` for incomplete participants regardless
of numeric placeholder values; leave the separate positive dirty/
missing-shader signals intact. This does not weaken `comparable=1`,
which already requires every stage to be complete.

Author synthetic incomplete-with-zero and known-disagreement controls
without running them. Do not infer the original native pixels or change
the Android mask, rootless fields, or final A–K gate.

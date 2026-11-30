# E-58 — Device evidence decision grid for native mask hypotheses

The native 6.5.3 shader has deliberately remained untouched. The
final A–K operator needs clear source-backed rules for interpreting
`comparable=1`, E-4 edge counters, E-10 draw-layer eligibility,
E-12 alpha candidates and incomplete states against same-build video.

Add a compact decision grid to the E-30 gate runbook separating:

- captured pixel defect versus merely possible cached gradients;
- a proven inactive mask layer versus an unqualified candidate;
- a source-consistent trace versus a GPU-frame cause;
- genuinely absent edge intersections with complete shaped coverage
  versus a zero count resulting from incomplete sampling.

Do not implement a native shader fix without A–K same-build evidence.
This is documentation-only and does not begin any tests/device work.

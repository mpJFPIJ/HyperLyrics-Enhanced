# E-40: include a privacy-safe ordinary/wrapped capture-class label

## Finding

E-36 added two independent DEBUG sample budgets, yet the five rootless
mask-stage records shared their original stage names. A complete offline
capture could not reliably tell whether it sampled a genuinely ordinary
single-line host or a TextView-wrapped host whose *Flex* row count was 1.
The E-4 stage already uses the full twelve safe fields, so adding its
class there would evict a diagnostic without need.

## Source-only TDD plan

1. Add a single unsigned `probeClass` field to E-7's numeric IPC priority
   (currently below twelve), 0 = ordinary one-line host and 1 = the
   original wrapped/multirow cohort. Do not transmit row IDs or text.
2. In E-7's existing posted callback, append only that integer, preserving
   all cached-key metrics and the same E-28 capture number.
3. Have the offline analyzer require a valid 0/1 class for full
   comparability and emit a fixed `probe=ordinary|wrapped|unknown` label.
   Missing class is unknown; any other numeric value is inconsistent,
   never silently treated as wrapped.
4. Author Kotlin transport/privacy and Python positive/missing/invalid
   regressions; include the actual Kotlin priority in E-25's existing
   cross-language allowlist test. **Do not execute before A–K.**

No renderer, Apple mask/shader, source text, debug stage frequency,
rootless action or RELEASE behavior is changed. This provides diagnostic
cohort provenance, not proof of a same-frame visual defect or its repair.

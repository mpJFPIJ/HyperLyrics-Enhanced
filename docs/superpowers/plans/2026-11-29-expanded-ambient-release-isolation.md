# I-41 implementation plan

1. Write pure failure-injection tests around release helper ordering
   and a source contract for per-binder/owner cleanup.
2. Introduce the minimal best-effort runner and wire it into the
   existing `releaseAmbientFlowResources` without changing good-path
   dispatch/invalidation semantics.
3. Guard sibling native background cleanup and independently execute
   binder, theme, fake view and cache cleanup actions.
4. Amend runbook/handoff, obtain source review, check diff, commit.
   Do not run any executable tests/builds before final A–K gate.

# E-26 Immutable Mask Coverage Qualification Plan

**Goal:** Prevent a false 'all masks comparable' offline trace verdict when E-8 reports `immutableComplete=1` but its same-key constructor audit could not compare orphaned cache masks (`incomparableMasks>0`).

**Architecture:** The offline E-18/E-24 classifier must distinguish *successfully read E-8 populations* from *all cached masks actually comparable to current Flex keys*. Retain E-8's native/runtime semantics; require `incomparableMasks` to be present and zero for overall `comparable=1`, while reporting a specific candidate when nonzero.

**Constraints:** No new Android mask reflection or mutation. Synthetic source tests only; defer execution to final A–K gate. Missing counts stay unknown, not zero.

## Tasks

- [x] Author missing/unmatched E-8 count tests and update the complete fixture.
- [x] Refine the offline qualifier and candidate signal.
- [x] Document the E-8 distinction and static-review the diff.
- [x] Commit without test execution.

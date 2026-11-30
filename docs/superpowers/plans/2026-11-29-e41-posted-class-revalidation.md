# E-41: do not mislabel a reflowed row between enqueue and DEBUG snapshot

## Race and readiness gap

E-40 assigns a numeric class to the five-mask-stage capture, but E-36
determined that class *before* `holderRoot.post`. A native TextView can
rewrap between enqueue and the actual callback while owner/parent checks
still pass, allowing a wrapped mask to be mislabeled as an ordinary row.

Separately, an E-36 ordinary candidate used the maximum source line count
but did not require **all** bound native source Layouts to be ready. With
two words (one line each) and one `null` Layout, the maximum may be 1,
prematurely consuming the ordinary one-shot before E-38's readiness retry.

## Source-only TDD correction

1. Author a source-wiring regression requiring the posted callback to
   recompute the target class and abort an inconsistent generation **before**
   marking its capture submitted.
2. Require explicit `allSourceLayoutsReady` for a genuine ordinary class;
   still allow the original incomplete-geometry **wrapped** diagnostic.
3. At the posted callback, re-read bounded source line readiness and native
   Flex child row count, recompute the class, and `markAborted()` when it
   differs from the enqueue class. A later draw can retry the one-shot.
4. Keep all native text/mask/shader rendering, privacy fields, RELEASE
   short-circuit, source callback capture and per-class budgets unchanged.

This does not make a callback equivalent to a GPU-composited frame; it only
protects the **source-side cohort label** against one known reflow window.
All authored tests remain unexecuted until the single A–K gate.

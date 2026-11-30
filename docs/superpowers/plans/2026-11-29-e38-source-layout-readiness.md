# E-38: retry a single-line mask snapshot after native Layout initialization

## Source-derived gap

E-36 requires `nativeSourceMaxLines==1` to qualify a measured ordinary
single-line Japanese row. `nativeSourceMaxLines` reads
`TextView.layout?.lineCount` and returns 0 before that Layout exists.
Previously the cheap owner shape fingerprint recorded only
`wrappedBoundSource`, not *readiness*. A native word's Layout can become
one line while host bounds, child count, reading lines and the wrapped
flag all stay identical. The shape gate then never revisits that owner,
even though the ordinary probe has become eligible.

## TDD / source-only work

1. Author a pure gate regression for `boundSourceLayoutsReady=false -> true`
   with every earlier shape field unchanged. Do not run until A–K.
2. Add that content-free readiness Boolean to the cheap DEBUG-only shape;
   it remains local and is never transmitted through rootless IPC.
3. Preserve one-shot/queued semantics, both E-36 sampling budgets, no
   native paint changes, and E-22's RELEASE short-circuit.

The captured sample may still precede a later animated mask transition.
This fixes only a known *eligibility retry* hole, not the visual clipping.

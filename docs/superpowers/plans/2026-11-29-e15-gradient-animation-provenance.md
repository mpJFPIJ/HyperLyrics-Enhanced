# E-15 Native Gradient Animation Writer Provenance Plan

**Goal:** Determine which Apple Music 6.5.3 animation families actually change native mask colors and which change the shader stop positions. Avoid attributing a video frame to an unobserved controller state.

**Approach:** Cross-check the complete E-11 sixteen-callsite ledger with register-level DEX for the six animator callback classes (`A$o`, `D`, `fragment/j0`, `u`, `v`, `w`) and the `A.p0/r0/q0` float-array helpers. Record the actual source structure and image evidence separately from runtime hypotheses. This stage changes only documentation.

**Guardrails:** No Apple painter/cache modification; never assume the recorded video was produced by our current branch. No lyric text, raw arrays or mask cache identities are transported. Keep Android build, tests and device capture deferred until the consolidated A–K gate.

## Work

- [x] Reconcile the sixteen original direct `mask.b` writers from a zero-error full-DEX scan.
- [x] Disassemble color interpolators `A$o`/`D` and position interpolators `j0`/`u`/`v`/`w`.
- [x] Inspect `A.p0`, `A.r0` constant-array payloads and `A.q0` four-stop construction.
- [x] Record a writer-family matrix, valid limits and the lack of direct same-build runtime measurements.
- [x] Add a focused final A–K trace-correlation checklist and static-review the document before committing.

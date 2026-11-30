# I-40 implementation plan

1. Author a source contract showing weak values, unwrap/recreate and
   synchronized access without changing native loader lookup.
2. Replace the weak-key/strong-value map with weak descriptors and
   preserve current create-on-miss semantics.
3. Document GC and reflection rebuild costs in A–K runbook/handoff.
4. Obtain independent read-only source review and commit; no runtime
   test, build, lint or device validation before final A–K.

# I-35 implementation plan

1. Add a pure weak-key/weak-value registry with guarded identity
   retirement and deterministic replacement tests.
2. Write source contracts proving both transition types use that
   registry and keep their View-owned active callbacks.
3. Replace map reads/writes/removals in both native island transition
   paths without changing their render state machines.
4. Document GC and runtime activation requirements, review the source,
   and commit with no executable A–K validation yet.

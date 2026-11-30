# I-33 implementation plan

1. Extend the existing AOD lifecycle source contracts to require
   overlay referential identity before state retirement for both paths.
2. Add the identity guards after independent best-effort cleanup,
   preserving conditional root-detach checks and all earlier cleanup.
3. Append reentrant host failure scenarios to diagnostics and A–K gate.
4. Read-only diff and independent source review, then commit I-33;
   leave all executable verification deferred.

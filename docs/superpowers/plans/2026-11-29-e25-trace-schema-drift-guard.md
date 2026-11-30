# E-25 Offline/Android Trace-Schema Drift Guard Plan

**Goal:** Prevent E-18/E-24's offline correlator from silently interpreting fields that Android's actual `DiagnosticPrivacyPolicy` no longer transports or prioritizes within its twelve-field limit.

**Approach:** Author an unexecuted Python `unittest` that statically inspects the real Kotlin `numericFields` and each of the five exact `nativeMask*FieldPriority` lists. Assert every offline `SAFE_METRICS` key is in the corresponding priority and numeric allowlist, and that each priority is at most twelve entries including build/sample. Keep runtime code unchanged; this is a future regression check at the final gate.

**Constraints:** No Python unittest execution, lint, Gradle/CI/APK or device validation now. No duplicate schema generated at runtime or raw trace fixture committed.

## Tasks

- [x] Author source-only contract regression and path-independent source discovery.
- [x] Cross-check the five real priority declarations manually against the offline parser inputs.
- [x] Document the cross-language maintenance invariant and final-gate command.
- [x] Static diff review, commit as unexecuted source test.

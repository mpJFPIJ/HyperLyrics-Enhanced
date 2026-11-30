# E-23 Aggregate-Only Probe View-Traversal Cost Plan

**Goal:** Avoid repeatedly traversing up to 120 View descendants and inspecting all text spans for mask stages whose IPC schema explicitly excludes those view-shape fields. Those scans can perturb debug frame timing precisely when investigating the user-reported lyric hitch.

**Architecture:** Keep the original bounded sampler and E-4/E-7 contextual tree summaries intact. Add a pure `AppleUiProbeViewShapePolicy` that suppresses only the three aggregate-only stages E-8, E-10 and E-12; the existing `DiagnosticPrivacyPolicy` already removes their viewSummary fields before transport. `recordLazy` skips the whole tree walk for those stages, but still calculates their detailed mask metrics when the DEBUG checkpoint is admitted.

**Constraints:** No native renderer mutation, no extra stages/events, no release behavior change beyond E-22, no test/Gradle/CI/device run until A–K.

## Tasks

- [x] Author unexecuted tests for the exact aggregate-only stage allow/deny list.
- [x] Wire stage-aware view summary gate within the existing common lazy recorder.
- [x] Document the source-proven work eliminated and that no frame-time benchmark ran.
- [x] Static review and commit.

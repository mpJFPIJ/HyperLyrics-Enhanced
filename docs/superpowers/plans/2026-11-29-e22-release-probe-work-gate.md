# E-22 Release Probe-Work Gate Plan

**Goal:** Eliminate a source-proven release-build diagnostic CPU path: the E native-mask probe can traverse shape data on every karaoke overlay draw and, at sampled one-shot callbacks, compute native reflection and a 120-view summary even though both its logger and rootless IPC already discard output in non-DEBUG builds.

**Architecture:** Introduce one pure debug-eligibility policy to gate `AppleLyricUiRuntimeProbe.recordLazy` before counters, view traversal and details closures, and `AppleHangulReadingForeground.sampleNativeGradientMaskAfterDraw` before any shape/class inspection. No native graphics state, mask, actual overlay drawing, or debug behavior changes.

**Risk boundary:** Confirm `ProviderLogger.debug` and IPC both already require DEBUG and that `recordLazy` callsites are diagnostics-only. Do not claim a measured FPS improvement or repaired white seam before the A–K device gate. Author synthetic tests, but do not run any tests/Gradle/CI/APK.

## Tasks

- [x] Author pure test-source checks that release eligibility is false and debug remains true.
- [x] Implement a shared mode gate and use it before heavy work at both diagnostic entry points.
- [x] Document the release CPU-path elimination and limits.
- [x] Static review/`git diff --check`, commit as unexecuted source fix.

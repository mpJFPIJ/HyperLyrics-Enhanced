# E-17 Probe Coverage and Video Baseline Plan

**Goal:** Prevent an absent one-shot privacy-safe diagnostic from being interpreted as evidence that no native mask/clip problem exists, and quantify the supplied pre-change source-video artifact without mistaking it for same-build proof.

**Method:** Static review of the foreground probe gate, per-stage Fibonacci sampler, DEBUG-only IPC path and exact 6.5.3 baseline video crops. Compute non-identifying per-ROI brightness counts on retained frames as descriptive observations only. No runtime or rendering change.

**Constraints:** A–K Gradle/JUnit/device validation remains deferred. No song/lyric text or screenshot is exported from the running app. Do not change the bounded per-process sampler, introduce per-frame reflection, or treat baseline frames as a current-branch result.

## Tasks

- [x] Verify the one-shot per-owner gate and global per-stage sample ordinal logic.
- [x] Identify which E stages are DEBUG-only and when IPC is suppressed.
- [x] Reinspect the original `e130.xC6Io9` native-source glyph boundary and compute descriptive upper/lower brightness evidence.
- [x] Document a final A–K capture protocol with positive/negative/missing-stage interpretations.
- [x] Static-check and commit the evidence note.

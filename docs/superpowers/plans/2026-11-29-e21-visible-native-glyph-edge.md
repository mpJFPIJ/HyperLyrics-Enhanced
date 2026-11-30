# E-21 Visible Native Glyph-Edge Classification Plan

**Goal:** Correct E-16's remaining false-positive path: a partly visible mask can have its *original* top/bottom edge wholly outside the host viewport, yet the old E-4 projector can report that edge crossing an offscreen shaped glyph.

**Architecture:** Add a pure `crossingVisibleInkCells` counterpart of the existing generic source-edge policy. Intersect each measured glyph envelope with the host viewport, then require a *real original* mask top/bottom to lie strictly inside the visible ink envelope with horizontal overlap inside the viewport. Do not create synthetic top/bottom boundaries by clipping the mask itself. Use this only for E-4's video-facing shaped/nominal host metrics; preserve generic intersection policy for existing geometry tests.

**Constraints:** Source diagnostic correction only. No renderer/size/scroll/alpha change; no new IPC field or per-frame cost; no Gradle/JUnit/device gate until final A–K. Test sources first, unexecuted.

## Tasks

- [x] Author synthetic tests covering offscreen mask edge, offscreen ink, interior visible edge and original viewport-border edge.
- [x] Implement pure viewport-aware crossing method and wire E-4 shaped/nominal diagnostics.
- [x] Document the corrected signal meaning and remaining pixel-alpha limitation.
- [x] Static diff review and commit without running tests.

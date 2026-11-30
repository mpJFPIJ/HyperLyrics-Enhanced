# E-16 Host-Visible Mask Diagnostic Plan

**Goal:** Do not treat two cached masks that overlap strictly outside the host's save-layer bounds as a visible source-glyph clipping candidate. Preserve their unmodified original Rect edges when evaluating glyph intersections.

**Evidence:** Original Apple Music 6.5.3 passes `(0,0,width,height,Q)` into `Canvas.saveLayer`. Android's public Canvas documentation describes this bounds argument as the maximum required offscreen target size. This makes host-bounds intersection a conservative *host-visible candidate* filter, not proof of actual pixel clipping on every GPU.

**Design:** Pure viewport intersection helper. E-12 composition compares viewport-intersecting areas, while E-4 uses its existing unmodified cached rectangles after filtering out wholly outside candidates, preventing synthetic clipping edges at 0/width/height. No native renderer writes, no extra IPC events or per-frame view traversals.

## Tasks

- [x] Author unexecuted tests for offscreen-only overlap, partial-on-screen overlap, edge touching and preservation of original mask-edge coordinates.
- [x] Implement viewport intersection helper and wire E-4 candidate selection and E-12 composition policy.
- [x] Update scoped E-4 diagnostic invocation, document the added conservatism and its distinction from guaranteed platform clipping.
- [x] Static diff/coverage review; commit without running Gradle/JUnit or device validation.

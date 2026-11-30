# E-14 Native Canvas Layer Paint Provenance Plan

**Goal:** Establish whether Apple's separate `FullWidthAlphaGradientFlexboxLayout.Q` `Paint` can alter the masked compositing layer, and distinguish a proven draw state from an inferred pixel-alpha effect.

**Architecture:** Extend the immutable DEX callsite walker with `--layer` mode for direct reads/writes of `Q` and calls to its getter/setter; cross-check register-level bytecode for all nontrivial callers. Record a source-proven alternative rendering cause without mutating Apple's renderer or creating a new runtime probe until the evidence requires one.

**Constraints:** Original 6.5.3 APK remains read-only. Full DEX coverage requires `bad_methods=0` in all four files. Indirect `Paint` mutation cannot be ruled out from setter calls alone. Preserve the deferred A–K Gradle/JUnit/device gate; only source audits and static diff review are allowed.

## Tasks

- [x] Inspect `dispatchDraw`, `getCanvasLayerPaint`, `setCanvasLayerPaint` and all direct callers.
- [x] Add a backward-compatible `--layer` analysis mode in the existing scanner, validating the mode argument before APK access.
- [x] Audit all four DEX instruction streams, record each callsite with its method offset, and inspect relevant register dataflow.
- [x] Document the Q-paint hypotheses and what cannot be inferred without a captured device state.
- [x] Review the diff, run `git diff --check` only and commit the source-only audit.

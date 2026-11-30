# E-45 — Direct native Canvas calls that bound shader interpretation

## Reason

E-43 did not find a direct `Shader.setLocalMatrix` call from the original
6.5.3 host/mask types, but it explicitly left Canvas transformations
uninspected. A local absence must not become a global assertion about
transformed native pixels.

## Read-only source audit

1. Extend the same original-APK DEX walker with a bounded `--canvas` mode,
   listing any direct `android.graphics.Canvas` call only from the exact
   host and nested mask class.
2. Read all four DEX entries, require `bad_methods=0`, and record signatures,
   offsets, opcode and any transform/clip/save-layer calls visible there.
3. Distinguish direct callsite evidence from inherited Canvas state,
   underlying framework paint and GPU-frame behavior.

No native rendering changes, build, unit test execution, CI, install, or
actual frame comparison. Preserve A–K as the single final validation gate.

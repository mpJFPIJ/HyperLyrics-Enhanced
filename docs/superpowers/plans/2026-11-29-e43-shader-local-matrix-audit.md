# E-43 — Original native shader local-matrix callsite audit

## Boundary

The E-12/E-16 candidate analysis treats the original immutable shader stops as
geometry clues, not observed pixels. A direct `Shader.setLocalMatrix` call
could invalidate a naive stop-to-screen-position assumption. This stage does
not change any renderer, overlay, mask cache, signing, or device install.

## Source-only work

1. Extend the existing stdlib DEX instruction walker with `--matrix`.
2. Limit reported direct `Shader.setLocalMatrix`, `Paint.setShader`, and
   `LinearGradient.<init>` invocations to the precise original host and its
   nested mask type, rather than mixing unrelated app shaders into evidence.
3. Read all four original APK DEX entries and require `bad_methods=0`.
4. Report exactly which direct callsites occur, along with limitations:
   indirect helpers, reflection, inherited behavior, Canvas transformations,
   animated geometry and actual GPU pixels remain unverified.

## Gate

Static APK read is allowed before the single final A–K build/device gate.
Do not run Gradle, JUnit, the Python test suite, CI, APK installation or
device comparison here. Keep future native-mask fixes dependent on same-build
device evidence.

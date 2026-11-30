# E-53 — Include inherited or subclass-typed local-matrix call references

E-43's `--matrix` search matched only the method ID with declaring type
`Landroid/graphics/Shader;`. A caller using a concrete `LinearGradient`
reference could encode its inherited `setLocalMatrix` invocation with a
different method-owner type, so the absence claim should not depend on
that single descriptor.

Widen direct-call matching *within the same exact host/mask classes* to
any `->setLocalMatrix(` method-name target, plus direct
`android.graphics.Matrix` method references. Preserve the existing
`LinearGradient.<init>` and `Paint.setShader` matches. Re-read all four
original DEX entries with `bad_methods=0`, document whether the stronger
scan changes E-43's conclusion and retain indirect/parent/GPU caveats.

No Android changes, test execution, CI or device claims.

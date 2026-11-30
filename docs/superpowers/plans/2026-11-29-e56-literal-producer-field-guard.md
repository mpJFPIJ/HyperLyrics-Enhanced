# E-56 — Check emitted Kotlin string literals, not incidental source text

E-54 added a Python source-level contract for the five Kotlin mask
metric producers. Its first implementation searches for `field=` inside
the full data-class block; a future comment or unrelated initializer
could coincidentally include that token even when the `details()`
payload stops emitting it.

Narrow the unexecuted source test to the `fun details(): String =`
expression and extract only double-quoted Kotlin string fragments.
Check each expected safe field label against those literals. Do not
invoke Kotlin or Python tests, change data schemas or render paths;
the A–K gate remains the only execution gate.

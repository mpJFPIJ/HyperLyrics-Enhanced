# E-31: align offline native-mask capture range with Kotlin

## Source mismatch

E-28 emits a positive `AtomicInteger` capture count from the posted
native-mask callback, but E-18's offline `_parse` accepted only six-digit
`sample` fields. Once a process reaches a million eligible callbacks,
even correctly emitted rootless mask traces would disappear from the
analyzer without an explanatory per-sample result.

## Change and constraints

Author (but do not execute before A–K) synthetic tests for a valid
`2_147_483_647` capture and for an invalid out-of-range/negative number.
Accept 1–10 ASCII decimal digits but enforce the positive signed Java/Kotlin
Int bound. Keep all existing metric count limits, output privacy rules,
stage completeness checks and process-lifetime capture constraints intact.
No Android runtime behavior changes.

The source `AtomicInteger` would wrap after Int.MAX_VALUE; this is an
extraordinary lifetime limitation and must **not** be treated as a proof of
unique process history at wrap. The offline analyzer refuses wrapped
negative values. The one-process input rule still applies.

# I-27 implementation plan

1. Trace Doze constructor interception, reflection tick factory,
   snapshot/restore and tick fallback; confirm the weak-loader-key
   cache cycle.
2. Author unexecuted source regression contracts.
3. Replace loader-key strong values with weak descriptor lookup plus
   weak native host keys and strong host-live bindings. Track known Doze
   loaders weakly and preserve fallback for plugin-only loaders via a
   pure JVM-tested selector; do not fall back for hostless Doze loaders.
4. Obtain independent source review, add GC/tick device matrix and
   commit; no executable checks before final A–K.

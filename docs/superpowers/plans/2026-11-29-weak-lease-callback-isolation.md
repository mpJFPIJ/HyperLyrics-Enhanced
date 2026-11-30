# I-47 implementation plan

1. Add pure failure-injection tests to `WeakLeaseLedgerTest` (callback
   throw during queued drain, global release, repeated explicit release).
2. Reuse `RuntimeResourceCleanup` for per-token attempts in both batch
   methods, preserving lock boundaries and idempotence.
3. Static diff/source review, record remaining limitations, commit I-47.
   Do not execute tests, Gradle or device flows until final A–K gate.

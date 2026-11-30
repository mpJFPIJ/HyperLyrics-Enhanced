# I-47 — weak lease ledger callback exception isolation

## Source-backed issue

`WeakLeaseLedger.drain()` stopped at the first `onRelease` failure, leaving
later queued weak owner tokens unprocessed. `releaseAll()` cleared its token
table before invoking callbacks but then aborted on the first failure,
silently skipping all remaining resources. The expanded-island fake image
ledger uses this mechanism to decrement retained bitmap presentation refs.

## Decision

- Preserve idempotent explicit token `release` semantics and weak ownership.
- During `drain` and `releaseAll`, attempt every token's callback, even if
  a native bitmap recycling callback throws. Record failures with the
  existing `RuntimeResourceCleanup` aggregator and throw an aggregate only
  after the entire snapshot/queue has been processed. Do not misreport
  this aggregate as successful bitmap release.
- Preserve thread-safe token-map removal and never retry a token after its
  first release callback (the callback may have partly decremented a ref).

## Verification

Add pure fault-injection tests for drained and bulk lease callbacks,
idempotence after failure, and exception propagation. Executable tests and
actual Bitmap ownership remain at the deferred A–K gate.

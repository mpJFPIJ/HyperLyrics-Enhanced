# I-31 implementation plan

1. Write source lifecycle tests demonstrating transfer of ownership
   to a pending fade lease, its per-View identity guard, and cleanup on
   controller detach, global release and new View bind.
2. Add a minimal `PendingFlowFade` state field; avoid introducing a
   global collection or longer-lived animation handle.
3. Make the graceful path store the lease before releasing the active
   View and make completion retire only its own lease.
4. Make forced removal drain pending first; make pause/remove/alpha
   teardown independently best effort.
5. Update diagnostics and final A–K failure-injection gate, perform
   read-only diff and code review, then commit without executing tests.

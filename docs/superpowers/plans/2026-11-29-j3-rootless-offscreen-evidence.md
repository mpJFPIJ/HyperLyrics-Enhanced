# J-3 — Make pre-dispatch native-follow stalls visible in rootless DEBUG diagnostics

Date: 2026-11-29. Source edit only, no executable gate yet.

1. Confirmed gap: `native_follow_offscreen_candidate` called the local logger without a `View` root. Unlike `native_follow_dispatch_unconfirmed`, the event never entered NPatch's authenticated IPC and could not diagnose a missing *pre-dispatch* scroll.
2. Preserve local diagnostic context while emitting only sanitized `activeCount`, `visibleCount`, `verifiedRowKnown`, and remaining `cooldown_ms` for the real RecyclerView. Do not export row sets, lyric content, song identity or Exo playback timestamp.
3. Convert the event to `recordLazy` so sorting adapter positions and sampling the playback getter occur only at sparse DEBUG checkpoints. Skip the redundant 120-view summary on aggregate-only J/K owner stages.
4. Author JVM privacy + view-shape tests and a Python call-site regression. Run all of them only in the single final A–K gate, followed by a real Apple 6.5.3 NPatch capture. No claim that the old no-follow incident is proven or fixed by this diagnostic.

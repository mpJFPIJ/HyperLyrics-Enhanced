# I-29 — independent AOD overlay subresource cleanup

The AOD module's `removeOverlay` and `removeAodPluginOverlay` functions
currently perform multiple native operations sequentially: lifetime
disposal/pre-draw listener removal, draw WakeLock release, native height
restoration and ViewGroup removal. Any throwing host operation skips all
later steps. Both `releaseAll` controller/plugin loops likewise stop
at the first exception before their cache and Doze refresh cleanup.

Use a tiny pure best-effort cleanup runner that invokes each step
independently, logs failures without allowing a failing logger to
abort later steps, and returns to the caller normally. Always attempt
WakeLock release and overlay View removal even if earlier work failed.
Only clear `state.overlay` once its root is actually detached; a View
that still has a parent remains a visible incomplete restoration.
For classic AOD, record the registered pre-draw observer, disable
updates before teardown, and ensure its listener captures only a weak
reference to the overlay. Thus even failed observer removal cannot
keep a detached tree reachable or update its coordinates.
Guard independent controller and plugin overlay cleanup in `releaseAll`
so failure cannot skip clearing AOD/Doze caches or poll callbacks.

Do not change overlay geometry, animation or normal removal ordering.
Keep host binder exceptions unsuppressed. Author a pure JVM regression
test before implementation, but defer its execution to the final A–K
gate by explicit user preference. Device gate must inject each setter,
WakeLock, and listener failure and inspect native overlay/lock lifetimes.

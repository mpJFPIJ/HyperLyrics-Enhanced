# I-27 — Doze refresh API lifetime follows the real native host

`NotificationMediaAodLyricHooker.dozeRefreshApis` uses a weak
ClassLoader key but strongly stores `DozeRefreshApi`. The API contains
host Constructors and a tick-Runnable reflection factory, both of
which strongly reference Classes from that exact loader. Therefore
the value keeps the supposedly weak key alive. A blind weak-value
conversion is unsafe: the API also holds a weak reference to the
captured live DozeServiceHost, and losing the API during GC would
disable AOD refresh ticks or lose reload snapshot state.

Separate two responsibilities:

1. Keep the *stateless reflective API lookup* in
   `WeakClassLoaderValueCache<DozeRefreshApi>` with weak values. Store
   an already resolved descriptor after hook installation.
2. Keep *live mutable refresh state* in a synchronized
   `WeakHashMap<DozeServiceHost, DozeHostBinding>` keyed by the **actual
   host instance**, with strong API and originating loader in the
   value. `DozeRefreshApi` only weakly references the Host; its
   reflected descriptors have no known direct Host instance field,
   removing the source-confirmed cycle. A transitive ClassLoader →
   class static → Host reference remains possible on an unknown host
   implementation and requires device GC validation. The constructor hook
   records live host ownership. A new host replaces the previous
   binding for that loader, preserving the existing latest-host tick
   semantics.

Resolve ticks through live-host bindings and remember the loaders for
which a Doze API was actually installed in a weak loader set. Require
an exact live host when a specified loader is **known to own a Doze
API**; if that installed loader A is hostless, do not tick loader B.
Preserve the legacy any-host fallback for an unspecified loader or a
loader with no Doze API, such as a distinct AOD plugin loader. This
distinction preserves plugin frame refresh across different loaders.
Implement the selection as a small pure policy with four JVM cases:
exact A, hostless installed A, unrelated plugin P, unspecified loader.
Include live host
and loader in reload snapshots; restore by resolving an API and
capturing that host. On release clear both caches. This design retains
an API while a host lives without pinning an unowned ClassLoader.

Author source and behavioral regression contracts unexecuted. The final A–K gate
must verify Doze host turnover, loader GC, reload snapshots and
real screen-off ticking under GC pressure.

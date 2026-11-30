# I-3: Weak reflection result API caches

## Intent

Stop retaining retired MIUI island result classes (and their class loaders)
through `WeakHashMap<Class<*>, ...>` values that contain `Method` and
`Constructor` descriptors declaring the same class. This is a distinct,
source-confirmed memory ownership issue discovered while auditing I-2.

The affected paths are `IslandDynamicWidthLimiter`,
`IslandFullIslandDynamicWidth`, and the DEBUG-only
`IslandOverlapDiagnostics` result-getter trace.

## Approaches

1. **Selected:** one tiny, synchronized `WeakClassValueCache<V>` whose
   `WeakHashMap<Class<*>, WeakReference<V>>` retains only weak values;
   each of the three callers supplies an existing reflection resolver.
   A still-referenced descriptor is reused; a reclaimed descriptor can
   be resolved again without leaking its declaring Class through the map.
2. Resolve every method on every calculation: leak-free but may add many
   reflective lookups on animation/frame-critical native width hooks.
3. Use strong bounded LRU entries: reduces lookups but permanently pins
   the last class loaders until eviction/explicit cleanup, defeating
   reliable retirement under low classloader churn.

## Constraints and testing

No signature, native width mathematics, logging content, or host hook
changes. Failed reflection keeps each caller's existing fallback.
Unconditional per-frame reflection is not introduced.

JVM tests must exercise actual cache reuse, weak-value storage even for
a `Method`-owning value, and deterministic recomputation when the weak
reference has been cleared. The tests are **authored but not run** until
the single user-deferred A–K executable gate. Classloader GC on MIUI
remains a device-level measurement, not a source-proven success.

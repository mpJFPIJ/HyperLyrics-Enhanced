# I-40 — expanded-island reflection cache cannot retain retired plugin loaders

## Evidence

`IslandExpandedAmbientFlowNativeApi.expandedBackgroundMethods` maps
`ClassLoader` weak keys to strong `ExpandedBackgroundMethods` values.
That value owns reflective `Method` descriptors obtained from the
loader's classes, which lead back to the same ClassLoader. This
value-to-key cycle defeats the weak-key map and may retain a retired
dynamic-island plugin loader for as long as its outer NativeApi lives.
The outer NativeApi can also serve host-side controllers and may
outlive a replaced plugin loader.

## Design

- Store `WeakReference<ExpandedBackgroundMethods>` under each weak
  ClassLoader key. On cache hit, unwrap the live descriptor; after
  collection, recreate from the current ownerClass and hostClassLoader.
- Preserve existing synchronization, reflection resolution behavior,
  native method signatures and the loader-based lookup key.
- No strong pinning from a permanent singleton. An in-flight call
  keeps its descriptor strongly through its ordinary local reference.
- Document after-GC reflection reconstruction cost as an expected
  tradeoff rather than assuming permanent cache hits.

## Gate

Add a structural JVM contract. Final A–K gate must force GC and
dynamic plugin-loader replacement while expanded-island background
refresh, native material fallback and binder lifecycle still work.
No executable checks until that consolidated gate.

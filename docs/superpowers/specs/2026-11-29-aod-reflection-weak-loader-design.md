# I-11: AOD lyric/plugin reflection cache lifecycle

## Root cause and scope

`NotificationMediaAodLyricHooker.nativeApis` and `aodPluginApis` store
strong `NativeApi`/`AodPluginApi` reflective descriptors inside weak
ClassLoader-key maps. Reflected Method/Field values point back to the
loader through their declaring Classes, defeating key collection.

Convert just these two stateless reflective bundles to the shared
weak-loader/weak-value cache. AOD plugin hook setup already creates its
descriptor from the resolved actual Class before installing six or more
hooks; its successful descriptor should be stored weakly with a new
`remember(loader, descriptor)` API to avoid resolving it a second time.
If GC clears the descriptor between hook callbacks, lazy resolution from
the same live loader is permitted. Preserve `ClassNotFoundException`
silence when the optional plugin is absent, and AOD unsupported-API
warnings on actual failure.

## Out of scope, important distinction

`dozeRefreshApis` contains `DozeRefreshApi` with a captured weak host
reference. That API is shared by its constructor hooker, reload snapshot
and tick request. Replacing its value with a weak descriptor could lose
the captured Doze host and cause AOD frame refresh to stop after GC.
Leave it unchanged for now; the separate strong-loader retention edge
requires a state-preserving hook ownership design and on-device proof.

Tests for the two stateless cache fields and explicit `remember` behavior
are authored but not executed until the user's final single A–K gate.

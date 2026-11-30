# I-7: Expanded island cover state weak-owner lifecycle

## Confirmed retention

`IslandExpandedMediaElementController.states` is a
`WeakHashMap<View, ElementState>` keyed by the expanded native album
container. `ElementState.elements` strongly holds that exact album View
and multiple Views in the same tree. The strong value pins its weak key
even after that native expanded island becomes retired. In addition,
the state can register a per-frame visibility guard on the host player,
so simply replacing the state with a weak value risks losing restoration
and the original View flags while the host is still using the island.

## Decision

The map will store `WeakReference<ElementState>` values. During the
state's active lifetime, the native album View itself owns the state as
an attach-state listener, which is removed when its original native
outline/visibility/gone margins are restored. This permits ordinary
host-lived state retention and a strongly connected local View↔State
cycle, but no longer makes the singleton map an external GC root for
retired expanded islands. The album-anchor listener is distinguished
from the separate optional player visibility guard, preserving pre-draw
registration only for the latter.

The visibility guard must also refuse to attach to a *live player* when
the album was already detached **before** the state was captured; such a
host would not generate a future album-detach callback to unregister it.
On a later album attach, the album owner listener can reinstate the
player guard if the hide preference remains active.

On `restore()` and `cleanup()`, resolve still-live weak values and
remove the album anchor after restoring. Test at source level that map
values are weak and that the state installs/removes its anchor listener.
Actual recycler lifetimes, album replacement, animated cover transitions,
visibility guard callbacks and GC remain deferred to A–K device gate.

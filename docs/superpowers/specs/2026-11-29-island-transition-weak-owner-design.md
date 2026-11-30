# I-35 — island glyph transitions must not pin their own weak View keys

## Evidence

`IslandShortLyricTransition.running` and
`IslandSeparatedLyricTransition.running` are singleton
`WeakHashMap<View, Transition>` registries. A `Transition` value owns
strong `left` and `right` View references, including its weak-map key.
The value therefore retains the weak key through the map itself and
can keep a retired native island View tree reachable indefinitely if
the animation's `finish()` path fails or is never dispatched.

Both transitions already publish strongly capturing lifecycle callbacks
to the owned slot Views: `cancelLayoutRoleTransition = transition::finish`
and `layoutRoleDrawing = { transition.draw(...) }`. A live View owns its
animation through those callbacks while its holder is active.

## Design

- Replace weak-key/strong-value singleton maps with a small pure
  `WeakTransitionRegistry<K,V>` holding weak keys **and weak values**.
- Keep the existing transition callbacks as active-owner anchors. A
  detached, otherwise unreachable View no longer remains alive solely
  because of a global transition map.
- Provide `removeIfSame` to prevent a stale completion from erasing a
  newly installed transition for a reused View key.
- Preserve active lookup, pause/animate policy, duration, layout,
  native draw and callable references unchanged. Finish-path exception
  isolation and detached-View watchdog behavior will receive a
  separately reviewed follow-up.

## Verification

Pure JVM tests check replacement identity, and structural tests verify
both island variants use weak-owner registries while each View retains
its active callback. All executable checks are deferred to A–K,
including forced GC and in-flight lyric transitions on device.

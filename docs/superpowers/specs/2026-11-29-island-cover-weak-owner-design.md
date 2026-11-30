# I-2: Island album-cover weak-owner lifecycle

## Intent and constraint

The injected SystemUI island artwork cache must not keep obsolete host
`View` trees and their large bitmaps alive after host retirement. This is
an additional source-confirmed memory issue found in the A–K maintenance
audit; it does **not** establish the Apple Music 6.5.3 lyric pixel fix.

`EmbeddedIslandAlbumCoverController` keys its small and large states by
`WeakHashMap<View, State>`, but `SmallState.host`, `SmallState.cover`
(a child View whose parent is the host), and `BigState.target` each
strongly retain the corresponding weak-map key. The DEBUG background
ownership listener also captures its target/host/source View directly
in the value stored under a weak target key.

## Considered approaches

1. **Weak View edges plus live map-entry owners (selected):** keep the
   current UI/data ownership, hold the small child View weakly, use the
   live entry key for one-off cleanup, and make the bounded DEBUG probe
   capture only weak View references. Recreate a missing/detached small
   child when an attached host is reused. Smallest behavioral change.
2. Strong maps plus unconditional detach callbacks: viable only if every
   MIUI/HyperOS host variant reliably emits a matched detach/cleanup,
   which is not established by the original host/source evidence.
3. Weak state values: can discard a still-installed cover's state while
   its parent remains live, preventing updates and risking duplicate
   overlays or bitmap cleanup loss.

## Non-goals and handoff

- Preserve the existing source-visibility restoration, drawable reuse,
  bitmap ownership, and at-most-240-frame DEBUG observation contract.
- Do not introduce a UI polling loop, native painter mutation, or an
  identity-keyed strong cache in place of a weak one.
- Add a JVM structural ownership regression against strong `View`
  fields in both cached state classes. The full Android/JVM/Python and
  real-device memory evidence remains at the user-deferred A–K gate;
  no intermediate test run is authorized.

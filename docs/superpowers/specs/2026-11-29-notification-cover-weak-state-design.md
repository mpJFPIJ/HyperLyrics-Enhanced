# I-5: Notification media-cover weak state ownership

## Root cause

`NotificationMediaCoverStyleHooker.viewStates` uses
`WeakHashMap<View, CoverViewState>` keyed by the native album container.
The value stores `albumView` (the same key) and `albumImage` (a child
View that may strongly reference the parent). Consequently it can keep
obsolete notification media trees and cover bitmaps alive until an
explicit restoration or entire hook reload, defeating its weak map.

## Choice and tradeoffs

- **Selected:** obtain `albumView` from the current hook input or live
  map entry; store the exact original `albumImage` weakly, and pass live
  views into state methods. When the host replaces the child image under
  the same parent, restore/stop the prior tracked child's outline/rotation
  before capturing the replacement. No native layout structural changes.
- Weak-reference the entire state value: risks forgetting restoration
  properties while the native host still uses the custom outline.
- Rely on `releaseAll` to clear a strong map: existing callbacks do not
  establish that every retired View reaches a release event.

The preserved outline-provider objects may themselves be opaque host
types; do not assume they have or lack transitive View references.
The narrow structural regression rejects direct strong `View` fields.
Actual GC, View lifetime and outline/rotation behavior must be checked
on the user's SystemUI at the deferred single A–K executable gate.

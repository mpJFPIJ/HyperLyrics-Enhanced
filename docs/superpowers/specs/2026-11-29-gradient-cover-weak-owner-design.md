# I-8: Native island gradient-cover state ownership

## Confirmed defect

`IslandAlbumCoverStyleHooker.gradientStates` stores
`WeakHashMap<ImageView, GradientCoverState>`, but each `GradientCoverState`
strongly holds that exact `fixIcon` image plus its container/module
Views, original drawables and text shadows. The weak key therefore
cannot disappear while the singleton map retains its state, and a
retired island artwork subtree remains rooted absent explicit cleanup.

## Selected design

Use a weak state value as well as the weak ImageView key. Keep a live
gradient state anchored to its own native image's attach listeners,
regardless of whether a temporary pre-draw geometry observer is active.
Release the owner anchor during `restoreGradientState` (single state,
style switch, and bulk cleanup); on owner detach remove the temporary
pre-draw observer so an unrelated live root cannot retain a retired
image through the observer. Do **not** change native icon geometry,
gradient snapshot, text shadow or embedded cover restoration behavior.

The pre-draw registration must remember the exact registered observer
(weakly) instead of asking the root for a possibly different observer
when a native icon detaches. A layout capture pending at detach should
resume only if the image later reattaches while gradient style is still
selected; a completed/cancelled capture does not retry.

The map's existing readers in geometry/capture/fake transition code
must dereference a potentially cleared weak value. A native image still
in use holds its state through the registered attach listener, avoiding
lost restore defaults after an ordinary GC. On image replacement, the
old state's key is no longer globally strongly referenced.

Test raw value generic storage and owner-listener API structurally.
Actual collector reachability, callback order, native icon reattach,
pre-draw frame cost and pixel appearance are deferred to the single
A–K executable/device gate.

# I-21 — notification media holder/ImageView rebind

`NotificationMediaBackgroundController` stores the media background
ImageView and its native restore snapshot but does not invalidate
committed artwork when `controller.holder` or `holder.mediaBg` changes.
If the same style/package/Icon is rebound into a new View, the cached
applied result can make the hook skip painting the new holder. A still-
pending callback can also paint an obsolete ImageView because request
generation was not invalidated on holder replacement.

The controller observes holder/ImageView identity during every active
`onBind`, **including null media data**. On replacement, increment
request generation, invalidate pending/applied deduplication and
capture the new native background. Restore the previous image only
when its current drawable is one of the exact module-installed
`BitmapDrawable`/`TransitionDrawable` identities; the hook runs after
the native binder, so the host may already have repainted it. Track
both transition and settled Drawable identities. Preserve an existing
native snapshot if a new holder still uses the *same* module-painted
ImageView, rather than accidentally snapshotting the custom image.
When native rebinding has already replaced the module drawable *on the
same ImageView*, invalidate the previous committed result and capture
the just-painted native Drawable as a fresh restoration snapshot.

Track the old SeekBar only through a weak reference. On replacement,
restore its original tint/filter even though `controller.holder` now
points to a different SeekBar; do not preserve previous holder Views
through a singleton weak-key cache value. Inactive/detach/release paths
must reset those metadata references. All old-host setters are best-
effort and must not prevent a new native bind from completing.

Author source contracts, unexecuted. Final A–K gate must cover same-
controller View/holder reuse, crossfade settlement, native repaint
before post-bind hook, null media data and pending stale callbacks.

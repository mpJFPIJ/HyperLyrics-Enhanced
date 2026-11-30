# I-22 — post render completion independently of View attachment

Notification and expanded-island background render jobs currently use
`mediaBg.post` or `expandedView.post` for worker completion. Android
queues `View.post` work on a detached View until its next attachment;
if that View is never reattached, the render result and optional fake
presentation Bitmap remain retained and the request's `renderPending`
state can remain true forever. A rebind using an identical artwork
token could then skip the only attempt that could recover.

Render-result delivery and renderer-failure pending reset must post
through the SystemUI main `Handler`, independently of View attachment.
The callback must keep existing state identity, request-generation,
active-style and ownership checks, and recycle stale output. If the
main handler refuses a post (e.g. process shutdown), the worker owns
and releases undelivered Bitmaps, clearing pending only if its request
is still current. Preserve `expandedView.post` for zero-size layout
retry, where attachment is actually needed and an immediate Handler
retry would be an unbounded zero-size loop.

Do not alter visual algorithms or native timing; add source contracts
but defer their execution to the final A–K gate. Device verification
must cover detaching a view during an in-flight render and reattaching
with the same artwork token.

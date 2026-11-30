# I-43 — notification media background release thread and ownership

## Source-backed issue

`NotificationMediaBackgroundController.releaseAll()` performs native
ImageView/SeekBar restoration directly on its calling thread. Ambient Flow
can invoke this release from a background hook; Android View setters belong
on the main thread. The worker shutdown and per-state error logger are
unguarded, and one failure can prevent later cards or SeekBars from being
restored. Clearing state only after restoration also leaves a window for
stale renderer results to post.

## Decision

- Stop the worker immediately and queue the **complete** native snapshot,
  state retirement and View restore as one main-thread action. New bindings
  drain pending release actions synchronously on the main thread before
  capturing original native colors and artwork. This prevents a rebind from
  adopting an earlier module tint as its original while teardown is queued.
- Independently attempt shutdown, main-thread native card restoration,
  SeekBar restoration and cache invalidation. Treat failing loggers as data,
  not fatal control flow.
- Record monotonically increasing generations against weak controller and
  SeekBar keys. These markers survive overlapping releases that both clear
  active maps, so an older queued cleanup cannot reset the newer owner.
- A native setter can synchronously reenter `onBind`. Hold a main-thread
  release-in-progress barrier across the entire cleanup pass; skip stale
  reentrant bind/refresh events instead of queuing stale mediaData or retired
  controllers. The next genuine native host bind can re-evaluate state. Omit
  transient SeekBar draw-time recoloring while cleanup is pending; do not
  synchronously drain teardown in the per-frame progress hook.
- Reuse the existing notification best-effort runner. Do not mutate actual
  Apple music native lyric/mask/shader code.
- Do not call View setters off-main if `Handler.post` is rejected; record the
  delivery limitation for the final A–K gate. Pending cleanup remains queued
  for a later main-thread entrypoint to drain if the looper resumes.

## Verification

Author pure generation policy and structural/ordering tests before changes.
Do not execute tests/builds until the agreed final A–K consolidated gate.

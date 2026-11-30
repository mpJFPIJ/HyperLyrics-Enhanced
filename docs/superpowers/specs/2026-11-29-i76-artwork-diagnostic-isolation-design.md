# I-76: Island artwork DEBUG diagnostics must not block native binding

## Root-cause trace

`applyStyle` calls `ensureArtworkContinuity` (I-70 guards its native drawable validity probe), then calls `logArtworkBindingState` before scheduling capture, detaching rotation and applying gradient/circle styles. That DEBUG-only diagnostic re-reads `imageView.drawable`, `BitmapDrawable.bitmap`, bitmap dimensions and view properties with no exception handling. A throwing OEM getter or DEBUG logger therefore exits the entire `applyStyle` under the outer hook's catch before later rendering work runs. This is a source-confirmed failure boundary, not a captured device stack trace.

## Approaches

1. **Chosen:** Enclose only this diagnostic in a best-effort callback isolation helper, with an independently guarded warning reporter. No rendering state change.
2. Remove the diagnostic: loses needed rootless triage visibility in the final A–K gate.
3. Guard only `ImageView.drawable`: misses Bitmap/View getters, logger and weak-map failures.

## Goals and exclusions

- A successful diagnostic keeps identical deduplication and log content.
- A failed getter/dedup/log is tolerated; a failing warning reporter cannot escape.
- Do not alter actual capture, styling order, native shader/masks or other instrumentation.
- Author tests before production change. All execution is deferred to the final consolidated A–K gate.

# I-81: Unify binder-level expanded ambient sample ownership

## Evidence

`scheduleCustomFlowColors` and `scheduleCoverColors` each acquire an owned Bitmap from `MediaArtworkSampler`, update a binder token, enqueue a worker and recycle samples at scattered success/rejection branches. Their worker's error diagnostics execute *before* the normal recycle call. If native binder-state access, artwork preparation/extraction or HookLogger throws, the worker may exit without releasing the sample. The submitter also has setup work outside its protected executor post. These are source-confirmed ownership gaps, not measured leaks.

## Options

1. **Chosen:** Reuse I-80's `submitOwnedMediaSample` in both binder-level pathways, with a single `finally` recycler inside each worker, preserving token checks and palette/texture outputs.
2. Wrap only the logger: leaves binder state getter, request and other worker exceptions.
3. Introduce a new thread/executor abstraction: unnecessary change to task ordering and migration risk.

## Constraints

- `MediaFlowArtwork.prepare` returns a copied pixel-array object, so releasing its input sample after preparation does not dispose the published result.
- Keep state/request generation ordering, early stale-request exits, DEBUG messages and original callbacks.
- Do not add new bitmap caching or modify native mask/shader code.
- Author integration regression tests; no executable verification until final A–K.

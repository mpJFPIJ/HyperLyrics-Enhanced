# I-80: Transfer owned ambient palette samples only after executor acceptance

## Evidence and intent

Independent read-only source review of I-76–I-78 identified a Bitmap leak in `IslandExpandedMediaAmbientFlowTheme.kt`: `onIslandAlbumIconUpdated` obtains an owned `MediaArtworkSampler.sample` Bitmap, then performs DEBUG logging *before* its guarded `colorExecutor.execute` block. If the debug log (or pre-submit setup) throws, I-77 safely protects island styling at the caller but the Bitmap never reaches executor or is recycled. The worker itself also calls error logging before recycling and can lose its sample if the logger throws. These are source-confirmed resource paths; device heap growth is not measured.

## Options

1. **Chosen:** A shared pure owned-sample transfer helper gates submission. Any setup/DEBUG/executor failure discards the sample; successful executor acceptance transfers ownership. The worker restores unconditional sample release after extraction, even if a diagnostic logger throws.
2. Move just the DEBUG log below the executor call: would log after possible asynchronous recycle and still leave other setup failures.
3. Let caller I-77 recycle on failure: caller has no ownership/reference to the sample and cannot safely know if executor accepted it.

## Boundaries

- Successful palette selection, request token, async ordering and native gradient calls remain unchanged.
- An executor-accepted bitmap must **not** be recycled by the submitting thread.
- A failure reporter/recycler cannot crash the native hook.
- No Apple Music mask/shader changes; all tests deferred to the final A–K gate.

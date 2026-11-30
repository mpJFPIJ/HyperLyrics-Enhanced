# E-59 — A complete native mask observation requires an active TOP layer

Static review of the E-58 device decision table exposed an impossible
combination: `AppleNativeMaskDrawRectPolicy.compare` returns an incomplete
snapshot whenever `maskLayerActive` is false. The table mistakenly
described a *complete E-10 snapshot* with an inactive native layer.

Correct the device table to treat `maskLayerActive=0` as a legitimate
**incomplete** native mask state and only a callback-time branch clue.
Add source-proven offline contradictions:

- `maskRectComplete=1` requires `maskLayerActive=1` and at least one TOP
  mask entry, because the producer's active saveLayer gate requires TOP O;
- `compComplete=1` also requires at least one TOP mask entry.

Author synthetic tests for the invalid claims. Do not run tests or
change native rendering. Maintain the A–K frame-level evidence boundary.

# I-77: Decouple optional expanded-island palette handoff from album styling

## Root cause

The `SetIconHook` post-native handler invokes `IslandExpandedMediaAmbientFlowHooker.onIslandAlbumIconUpdated` **before** `applyStyle`, in the same outer `runCatching` body. The expanded-island palette fast path reads arbitrary OEM Drawable `constantState`, samples pixels and logs before its internal executor-error catch. Any of those reads can throw, making the outer handler skip `applyStyle` entirely. The optional expanded ambient color feature must not be an error dependency of native album-cover geometry/capture.

## Approaches

1. **Chosen:** Put a narrow best-effort boundary around the icon getter and optional palette callback at their shared caller. Catch the warning reporter too. The actual album style call remains separate and outside this boundary.
2. Guard only the ambient executor scheduling: leaves its earlier Drawable reads and sampling able to throw.
3. Remove the palette fast path: would regress synchronized expanded-island coloring.

## Constraints

- Preserve the native Drawable passed to the palette path and its ordering before album style.
- Preserve rendering outcome if the ambient callback succeeds.
- Never catch failure of `applyStyle` as part of this optional handoff.
- Tests source-authored only, executable gate deferred to A–K by explicit user instruction.

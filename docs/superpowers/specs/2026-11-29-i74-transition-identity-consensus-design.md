# I-74: Only share consistent artwork identities across island variants

## Intent and evidence

Real and fake island cover handoffs select a target View and copy the first available `ArtworkIdentity` from any sibling icon if the selected one has none. Source inspection shows `applyStyle` refreshes identities individually, so two sibling views can temporarily retain different track identities. Choosing the first sibling in such a state is nondeterministic and can tag the selected View with a stale identity, potentially preventing later correct fallback. This is a source-level ambiguity, not a proven MIUI reproduction.

## Approaches

1. **Chosen:** Transfer a sibling identity only if all existing sibling identities agree, including their I-73 full cache keys. If they conflict, leave the selected View's existing binding intact and do not invent a winner. This is fail-closed and preserves single-source handoffs.
2. Pick the most recently enumerated sibling; traversal order is unrelated to song recency.
3. Re-query MediaSession and overwrite every sibling during each fake/real animation; introduces repeated native queries and potentially overwrites an already correct `applyStyle` binding.

## Constraints

- Keep `artworkIdentityByView` weak keys and one synchronized critical section per handoff.
- No change to Bitmap lifecycle, gradient outline/mask/native drawing or callback schedules.
- Test consistent, contradictory and empty sets with pure value-level JUnit tests, plus source callsite checks.
- All executable verification remains deferred to the one final user-authorized A–K gate.

# I-78: Guard remaining DEBUG album-style log boundaries

## Source evidence

I-76 isolated `logArtworkBindingState` and I-77 isolated the optional ambient callback. The same `SetIconHook` still emits a DEBUG entry message *before* both the ambient handoff and `applyStyle` without isolation, so a logging failure skips the work. `applyStyle` also emits a DEBUG summary after styling, inside its caller's single catch, so a logger/state-probe failure can be misreported as an album style failure. Both are observation-only operations.

## Alternatives

1. **Chosen:** Reuse I-76's best-effort `runIslandArtworkDiagnostic` helper around these two DEBUG-only regions. No new generic wrapper or native call order change.
2. Remove DEBUG messages, which removes useful A–K trace context.
3. Wrap whole rendering code in one silent guard, which would conceal actual runtime bugs.

## Constraints

- Keep existing DEBUG condition and messages; do not change release behavior.
- Scope isolation to diagnostics, not `applyStyle` or native progress.
- Author source integration tests before change; existing I-76 pure tests cover wrapper behavior.
- Defer executable verification to the user's final A–K gate.

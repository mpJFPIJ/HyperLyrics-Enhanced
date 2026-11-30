# K-1 Meaning Flash / Double-Paint Attribution

**Goal:** Distinguish native↔overlay paint-owner transitions from native-host alpha interference in the final rootless Apple Music 6.5.3 capture, without inventing a flicker fix or injecting frame-synchronous callbacks.

**Evidence:** A pulse normally owns exactly one layer (`paintOwners`), but a native host may set `TextView.alpha` while the pulse keeps an unchanged outer Drawable. The existing pulse corrects alpha on the next 100-ms shared refresh. `translation_painter_active/inactive` events already record numeric readiness/owner fields locally, but those keys were not on the rootless transport's numeric allowlist, so the most important K attribution data was lost. On text rebind, fail-closed generation revocation can also create a gap that should not be hidden by fabricated paint ownership.

**Plan:**

1. Author a privacy regression requiring transport of only three owner booleans and a reclaimed-cell count while discarding raw lyrics, song, text, runtime identity and tokens. Leave tests unexecuted.
2. Extend the numeric-only allowlist and priority for meaning owner stages. In `Pulse.render`, count only **subsequent** host native-alpha reappearances while overlay was already established; emit a bounded diagnostic sample when restoring exclusive ownership. Initial native→overlay handoff should not be counted as interference.
3. Keep the same one presentation-wide refresh, same fallback and identical overlay lifetime; no new alpha forcing, timers, source/reading clock modifications or unverified flicker fixes.
4. Add a K-specific evidence ledger, static inspect, `git diff --check` and commit. Defer all test/build/runtime execution to the sole A–K gate.

**Ruling:** Source-only observation can prove risk, not which actual video frame flickered; do not replace a safe native fallback with a guessed always-visible foreground.

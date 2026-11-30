# I-15: Expanded light theme when a native owner replaces its child

## Problem

`themeStates` is keyed by the native content owner View. A live owner can
rebind an expanded child and/or mini bar without becoming a new owner.
`applyLightExpandedBackground` currently reuses the first `ViewThemeState`
for that owner, even though `target.expandedView` and `api.getMiniBar(target)`
are different objects. That paints the newly resolved background but applies
the tint to the **old** mini bar. Later restore may ask the native API to
rebuild the **old** expanded child.

## Design

- Resolve the current mini bar on every light-theme application.
- Reuse an owner-anchored state only if both expanded child identity and
  mini-bar identity still match.
- If they differ, detach the old owner listener, return the old mini-bar
  tint to its saved value, clear its diagnostic mode entry, and create and
  attach a new state with a fresh native tint baseline.
- When restoring, prefer the current native child discoverable from the
  owner, not a previously saved child; if discovery fails, restore a saved
  child only when it remains attached.
- The native `updateBackgroundBg` hook may be the first re-entry after the
  child changes. Its light-theme replay must match a live ancestor owner,
  resolve that owner's current child, and feed the newly resolved target
  into the same state-replacement path without waiting for another bind.
- Preserve weak-value cache and View-listener ownership from I-12.

## Verification

Author source contracts for target/mini-bar identity, listener replacement,
and live-target native restoration. **Do not execute them yet.** Add device
scenarios for same-owner native child replacement, light/dark toggle, and
fresh mini-bar tint to the single final A–K gate.

## Boundaries

Native host behavior and callback ordering cannot be proven without the
final device gate. Do not infer successful screenshot restoration.

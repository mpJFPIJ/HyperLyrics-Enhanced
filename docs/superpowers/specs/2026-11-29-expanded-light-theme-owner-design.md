# I-12: Expanded island light-theme state View ownership

## Confirmed retention

`IslandExpandedMediaAmbientFlowHooker.themeStates` stores
`WeakHashMap<View, ViewThemeState>` keyed by `IslandExpandedBackgroundTarget.owner`.
`ViewThemeState.target` directly holds that exact owner and expanded
View, so the strong value roots an obsolete expanded SystemUI view tree
until explicit restore/reload, defeating the weak key.

## Decision

Store weak state values in the singleton table. Anchor a still-live
state through an attach-state listener on its native owner View (the
same weak key), with no separate singleton strong reference. Restore
removes that owner listener before reinstating the native mini bar tint
and expanded background. A live owner's listener keeps the original
theme snapshot through GC even when no callback is in progress.

All lookups/iteration must dereference the weak state. The listener is
a lifetime anchor only: no new layout or theme events are scheduled.
Do not change light-mode policy, foreground theme, native background
application, or screenshot appearance. A structural test rejects strong
state values and documents the listener ownership; collector and native
screen behavior require the deferred single A–K gate.

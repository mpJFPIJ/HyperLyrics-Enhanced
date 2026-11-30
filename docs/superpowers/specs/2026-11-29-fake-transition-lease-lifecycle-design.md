# I-16 — fake transition background ownership and presentation leases

## Existing failure

`fakeStates` uses a weak native fake expanded View key but a strong
`FakeState` value. Its `target.customBackgroundView` directly holds the
weak key, and `target`/`originalOccludingBackgrounds` retain the fake
hierarchy. A removed fake transition may therefore stay alive forever.
Unlike an ordinary weak state, `FakeState` also owns one increment of
`LatestPresentation.referenceCount`. Blindly weakening its map value
without balancing the lease can recycle a still-displayed bitmap or
defer a retired bitmap's reclamation indefinitely.

## Required ownership

- Use `target.extensionBackgroundView` (the transition root whose
  `background` displays `FakeTransitionBackgroundDrawable`) as the
  weak map key, **not** its replaceable child.
- Store weak `FakeState` values. The live transition root View owns the
  state through an attach listener. The state may strongly hold its
  owner only via the View-listener lifetime, never from the singleton.
- A generic ReferenceQueue lease ledger holds only weak FakeState
  tokens plus the `LatestPresentation` resource. Explicit release and
  collection draining must decrement each lease **exactly once**.
- Restore or replace the root's drawable and occluding backgrounds
  **before** releasing its old presentation lease. During same-root
  replacement, preserve the first native transition background snapshot.
- Detect expanded child/occluding View identity changes under one
  transition root. Rebind fresh state and restore removed occluders;
  preserve original snapshots even when they were legitimately null.
- Register the replacement state and its ledger token **before** assigning
  a new drawable to the root. If a host setter throws, retain the new
  lease whenever the root actually draws it; otherwise revert the weak
  map and release the unpublished replacement.
- Drain collected leases at relevant presentation events. On full
  release, restore live fake native backgrounds first, then release
  remaining orphan leases only if all roots stopped drawing module
  bitmaps. Never recycle an in-use fake bitmap.

## Test policy

Author a small JVM lease test for explicit release/queued collection,
idempotence, and full release, and Python source contracts for root
ownership, state unwrap, replacement order, and shutdown order. The
user's single final A–K gate will execute them together with visual
native transitions, multi-song bitmap churn and GC/heap observations.

No present claim about actual Android View detachment, GPU resources,
or bitmap peak memory is possible without that gate. Queue draining
without a timer may defer GC-only lease release until the next event;
that is a documented idle-cleanup limitation.

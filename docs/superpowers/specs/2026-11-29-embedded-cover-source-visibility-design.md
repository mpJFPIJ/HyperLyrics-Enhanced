# I-54 — embedded cover source-switch visibility ledger reconciliation

## Source-confirmed risk

`EmbeddedIslandAlbumCoverController.applySmall` and `applyBig` reuse a live
cover owner for the same native host when an `ImageView` source changes. They
overwrite `SmallState.source` / `BigState.source` with the new source. The
prior source's native visibility snapshot remains in `originalVisibility`
and its View remains `INVISIBLE`, but no current cover state refers to it.
`restoreForSource(oldView)` can restore it if the caller happens to invoke
that method; ordinary same-host source replacement does not reconcile it.

## Choice

After successful new-source application, reconcile the weak
`originalVisibility` ledger: take a short-lived snapshot of other source
Views and call the existing `restoreSourceVisibilityIfUnowned` for each.
Its owner predicate prevents unhiding any source currently used by another
small or big embedded cover. Isolate one native visibility setter error
from later sources, keep the original snapshot for retry, and ensure even
an exception hiding the new source cannot permanently skip old-source
reconciliation. Avoid strong global source collections or changing the
current embedding/fingerprint policy.

The visual owner predicate must check actual small-child parent / big-host
background identity, or installation still in progress. A state retained
only because post-detach bitmap recycling failed remains a retry owner but
is **not** a visible cover and must not keep the native source hidden.
On a throwing native parent/background getter, conservatively treat the
source as still covered and retain the visibility rollback record.
Recheck the current source after its hide setter as well: the setter can
synchronously reenter cover retirement, and an already detached source
must not remain invisible solely because it was the active apply argument.

## Other approaches

- Carry `previousSource` through both renderer return types: more invasive,
  and misses stale visibility left by earlier failed same-host transitions.
- Restore all prior sources without checking live cover ownership: unsafe
  for two active hosts sharing a source View.
- Clear `originalVisibility` eagerly: permanently loses rollback handles
  if an OEM native visibility setter throws.

## Constraints and deferred validation

No native Apple Music shader/mask, image pixels, timing, artwork sampling or
current source hiding semantics change. Source and pure JUnit contracts may
be written, but executing tests, Gradle/lint/build/APK, Python, CI or
device operations remains forbidden until the consolidated A–K final gate.

# I-20 — requested versus committed media background

Both notification and expanded background controllers store a
`token` when a render is merely **requested**, but fast paths treat
that token plus `customApplied` as if the new result were already
**committed**. If custom artwork A is still visible when a request for
B fails, later binds for B can indefinitely skip retries because A
set `customApplied=true` and the requested token matches B.

Separate two forms of deduplication:

1. **Pending**: do not submit duplicate work when the same requested
   token/artwork is still in flight.
2. **Applied**: skip a new render only when `appliedToken` and
   `appliedArtwork` match the current native artwork **and no different
   request remains pending**. If A is applied, B is pending and native
   rebinds A, invalidate the B request generation by scheduling A
   again. Keep distinct
   requested and committed identity fields, and commit identities only
   after a successful render or confirmed same-fingerprint reuse.
3. When the notification host explicitly reports `isArtWorkUpdate`,
   invalidate a separate committed-artwork validity flag before
   deciding to skip; an Icon object may be mutated/reused in place and
   even legitimately null artwork must not appear valid by null equality.
4. If renderer/classloader resolution or executor submission fails
   before work starts, reset `renderPending` so the next native bind can
   retry. Delayed failure callbacks must still check the request
   generation before changing pending state.
5. Honor `refresh()`'s explicit requested-token invalidation: an active
   refresh must force repaint even when `appliedToken` and artwork match.

Do not introduce timers or change the successful bitmap render path.
Expanded native Drawable identity is necessarily a best-effort signal
because no equivalent host artwork-updated flag exists. Device gate
must verify A→B render failure/rebind/retry, native Icon reuse, pending
deduplication and disabled feature restoration. Tests are authored
without execution until the single final A–K gate.

# I-98 reused wave palette must supersede unrelated pending request — design

## Root cause identified in independent I-97 review

After sampling a new cover B, the scheduler may reuse a previously
desired token B or cached palette B. Those shortcuts apply B but leave
`pendingToken=A` and the `colorRequest` generation of an unrelated,
still-running A task unchanged. A's posted UI callback checks only its
generation and pending token, so it can later accept and overwrite B
with stale A colors. Simply reusing an already-computed palette does not
invalidate outstanding conflicting work. This is a source-confirmed
interleaving, not a proved on-device flicker capture.

## Options and decision

- **Selected:** in just the desired-token and cache-hit reuse paths,
  before applying B, retire an unrelated pending token A by advancing
  `colorRequest` and clearing `pendingToken`. Keep the new `inputToken=B`.
- Retire every pending request whenever input changes: redundant with
  the new-worker path and may prematurely cancel same-token work.
- Remove caching/reuse: increases sampling cost and still leaves other
  ordering issues.

## Contract

- `pendingToken == null` or `pendingToken == reusedToken`: do not retire.
- Non-null different pending token: retire exactly once, then apply B;
  stale A can populate cache but must not apply native colors.
- The ordinary new-work path already increments request and changes
  pending token; keep it untouched.
- Use existing main-thread ownership and no new timers or native mask edits.
- Tests authored first; RED/GREEN and Android frame proof remain A–K-only.

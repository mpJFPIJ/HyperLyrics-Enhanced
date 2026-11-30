# Pre-build correctness pass plan

1. Add failing no-clock multi-active translation-focus test and structural offline guard; reject ambiguous native active sets. Run Python regression suite.
2. Add failing LRC exact-reservation and nearby-drift tests; implement exact reservation followed by bounded nearest unused matches. Run Python regression suite.
3. Add failing ticker replacement/null regression guards; switch ticker to live list, retire stale job on no lyrics, preserve progress behavior.
4. Add tests and guards for main-serialized AppLyricSink publication, fresh playback state on fetch completion, and retained first media snapshot. Offload blocking source lookup explicitly to IO.
5. Review diffs, run full Python suite and syntax/whitespace checks. Independent code review on substantive edits; fix confirmed issues. Record Kotlin/Android/device verification as pending until the next build.

## Expanded audited findings addressed

- Structural cache input key for both AUTO lyric metadata fields and collision-free LRC; reject superseded A→B→A in-flight fetch.
- Online null result: two bounded, cancelable, in-song retries. No-match and network failure still share provider status and must not be claimed conclusively distinguishable.
- Native Japanese punctuation opacity slot ownership, soft-wrap overlap isolation, late-binding alpha eligibility.
- Same-track source clock preservation, missing-controller retirement, paused-state session polling, full artwork-variant reset.
- Deferred SystemUI marquee callbacks: generation/model ownership and pending-only pause revocation.
- Kuwo plain translation/romanization, header/indent detection; bounded-memory global LRC timestamp matching.
- AI cache safe identities for delimiter injection / unmatched UTF-16; LunaBeat durable-index ETag; NetEase streaming body and persisted-session rejection; privacy-safe fallback diagnostics.

Keep unimplemented device-only hypotheses and blocking provider transport cancellation in the final audit ledger. Do not run Gradle in this phase.

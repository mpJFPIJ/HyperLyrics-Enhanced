# K — Korean meaning highlight flash / competing paint owners

Date: 2026-11-29. No build, test suite or device replay has run for this source candidate.

## Existing exclusive-ownership design

- One native TextView group and one holder-overlay Drawable are mutually exclusive by `AppleNativeTranslationHighlightPolicy.paintOwners`. While foreground-ready, the pulse sets each controlled native text alpha to zero; otherwise it detaches the foreground and restores native alpha.
- An exact same-row/revision/reusable TextView bind keeps the existing `Pulse` and drawable. A native recycled-holder bind increments generation and revokes the prior overlay before another row can borrow it. That fail-closed transition can temporarily reveal native fallback while a new translation is still resolving; making stale overlays always visible to hide a flash would compromise correctness.
- The host can still change TextView alpha, Flex ancestor alpha, layout or RecyclerView membership between the shared 100-ms pulse and the next render. F-2 matches readiness to actual fragment paintability, and F-3 observes movement/ancestor fade. Neither is proof that Apple 6.5.3 does or does not overwrite native alpha during the user's reported flash.

## K-1 — Diagnose native-alpha takeovers without inventing an animation fix

**Source evidence:** The pulse corrects a changed native `TextView.alpha` each refresh, but its prior diagnostic only emitted on active/inactive or foreground-ready changes. More importantly, the `foregroundReady`, `nativeVisible` and `foregroundVisible` keys were discarded by the rootless diagnostic allowlist. Thus the existing capture could not discriminate an intentional native→overlay handoff, a native fallback, or a host alpha reappearance after the overlay was already stable.

**Change:** Preserve those three numeric owner flags and `meaningCells` in existing `translation_painter_active/inactive` rootless traces. Add a bounded `meaning_native_alpha_takeover` event only if a controlled cell was **already** hidden by the current overlay but the next refresh observes its native alpha above 0.01 before reclaiming the exclusive paint owner. The event records only `nativeAlphaReclaims`, `meaningCells` and `foregroundReady`; no lyric text, song/user identity, per-view pointer, clock value or color. A transport sanitization test proves numeric fields survive and private fields are removed.

**Interpretation:** A nonzero takeover count means a caller modified native alpha during a foreground lifetime. It is *not* same-frame evidence that two layers reached the GPU: the next 100-ms repaint already restores alpha. A zero count cannot rule out transitions shorter than the sampling interval. Only matching-build frame captures can settle the claimed flicker and whether its cause is native-layer competition, incomplete translation fragments or deliberate generation revocation.

**Decision:** Keep existing fail-closed native fallback and generation-scoped ownership. No new timer, direct host-alpha hook, forced active-color interpolation or speculative animation masking until the final device gate identifies the exact interleaving.

## K-2 — Mutable native CharSequence can retain identity across content changes

**Conditional source defect:** `AppleNativeTranslationHighlightPolicy.isStillBound()` previously tested only `controlledText === view.text`. Android native translation can expose a mutable `SpannableStringBuilder`/`CharSequence`. Mutating the characters of that same instance does not change object identity. A pulse could then consider a different meaning row to be its old verified text, continue highlighting it with stale timing, and restore the old saved styles on stop. This can contribute apparent double/stale content without any new holder-bind event. The supplied video does not show a Java object mutation, so it is a **source-conditional** issue, not a proven incident.

**Change:** Snapshot the immutable controlled characters once after color-span stripping. All pulse reuse, liveness, per-draw owner and restoration paths now require both the exact original CharSequence object and unchanged character content. The policy's third snapshot argument is **mandatory**, so a future ownership caller cannot accidentally revert to identity-only checks. Normal host in-place *span style* animations remain eligible because they do not change characters; character changes fail closed and the next shared refresh retires the old pulse. A new regression mutates a `StringBuilder` in place to prove that identity alone is insufficient.

**Cost/limit:** Per-holder ownership checks now compare the stored text characters on each shared pulse and overlay ownership query. Korean meanings are short, but the extra work and the exact host's mutable-text practices must be measured at the final I/K device gate. Never claim this directly corrected the old visible double-paint without an observed same-build mutation.

## K-3 — Independent review found a missing rootless owner-transition route

**Confirmed call-site omission:** The new K-1 privacy field allowlist was correct, but `translation_painter_active/inactive` still used `AppleLyricUiRuntimeProbe.record(stage, details)` with its optional `root` omitted. That call can reach the injected process's local DEBUG log but **cannot** send the authenticated, sanitized broadcast to the separate Enhanced app; transport explicitly requires `root != null`.

**Correction:** Pass the exact live meaning holder `root = root` for both transition variants. The existing `meaning_native_alpha_takeover` path already supplied it. Author a static Python source-contract regression ensuring both transition emissions and the takeover event retain their root argument. The A–K final gate now discovers every `scripts/tests/test_*.py`, including this contract. These checks are authored but remain unexecuted. The device gate must still verify that Android 16/NPatch actually delivers all three event classes from the intended Apple UID.

# E-11 Native Gradient State Provenance Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reconstruct which Apple Music 6.5.3 paths change native mask colors, stops, dirty state and animation scalar, without asserting a sampled pixel alpha.

**Architecture:** Extend the existing read-only, whole-DEX callsite scanner with an explicit `--shader` mode for the verified nested mask class. Cross-reference its results with register-level methods `a(Z)`, `b([I,[F,Float)`, constructor and `dispatchDraw`, then write the observed state-machine and its limits into the E ledger. Keep Apple renderer and device-side probing unchanged in E-11.

**Tech Stack:** Python 3 standard library; original pinned APK DEX; git-tracked evidence ledger.

**Spec:** `docs/superpowers/specs/2026-11-28-e-native-ink-clipping-design.md`

## Global Constraints

- Keep Apple Music 6.5.3 DEX/APK strictly read-only and out of git.
- No native mask/shader mutation, reflection hooks or speculative visual fixes.
- Run static DEX source audits only. Defer Gradle, JUnit, lint, CI, APK build and device tests to A–K.
- Preserve default mode and output of `audit_apple_lyrics_mask_lifecycle.py` for E-9 reproducibility.
- Avoid disclosing native arrays, row text or raw geometry to rootless diagnostics.

## Approaches

1. **Selected:** a scoped mode on the existing complete DEX scanner, avoiding duplicate instruction decoders and reusing the four-DEX coverage check.
2. New separate full scanner: more isolation, but duplicated opcode-width logic risks different coverage verdicts.
3. Assume every visible gradient is alpha-only: rejected because the host's real colors, stops and callbacks must first be traced.

## Review Focus

1. A caller from a different DEX entry must remain visible, not just classes2.dex.
2. `a(Z)` may write `i` without touching `j`; `b(...)` writes `g/h/i/j` and invalidates owner; distinguish them.
3. The constructor supplies default colors and `j=true`; default `h` can remain null.
4. `dispatchDraw` uses `g/h` to rebuild a horizontal shader only while `j=true`, independent of `i` unless proved otherwise.
5. Payload opcodes must not be misread as arbitrary method refs. `bad_methods=0` for all four entries is required before source-level coverage claims.

---

### Task 1: Scoped cross-DEX provenance

**Files:**
- Modify: `scripts/audit_apple_lyrics_mask_lifecycle.py`
- Modify: `docs/diagnostics/2026-11-28-e-ink-and-mask-audit.md`

**Interfaces:**
- Preserve `python3 scripts/audit_apple_lyrics_mask_lifecycle.py APK classesN.dex`.
- Add `python3 scripts/audit_apple_lyrics_mask_lifecycle.py APK classesN.dex --shader`; output direct calls to nested-mask `a/b/<init>` and field references to `g/h/i/j/e/f/k`, with total decoded method count and unparsed count.

- [x] Extend the static scanner's target selector without changing the default E-9 mode.
- [x] Run **read-only source** audit on the four original DEX entries and compare any callsites to per-method register disassembly.
- [x] Record positive and negative provenance, the two separate mask update mechanisms and sample-vs-draw uncertainty in the E ledger.
- [x] Verify patch whitespace and commit a clearly unexecuted-on-device source-audit checkpoint.

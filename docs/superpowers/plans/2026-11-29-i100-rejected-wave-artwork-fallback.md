# I-100 Rejected Wave Artwork Fallback Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Runnable tests deferred per user instruction.

**Goal:** Prevent rejected old MediaSession artwork from being resurrected via `refresh()`'s weak fallback.

**Architecture:** Move the weak-reference assignment after mismatch validation for enabled renderer callbacks; keep disabled ingress retention and existing bounded recheck path.

**Tech Stack:** Kotlin, Android Bitmap, JUnit4.

**Spec:** `docs/superpowers/specs/2026-11-29-i100-rejected-wave-artwork-fallback-design.md`

## Global Constraints

- No executable tests/Gradle/Python/lint/CI/device until final A–K.
- Do not change Apple-native shader/mask or push/merge.
- Caller owns Bitmap; do not dispose or copy source artwork.

## Review Focus

1. Old A title while lyrics identify B: mismatch still returns before storing new weak artwork.
2. Matching artwork B: stored exactly before scheduling B palette.
3. Disabled feature: retain previous weak artwork behavior, no palette job.
4. Deferred mismatch recheck remains event-scoped and bounded.
5. MediaSession direct refresh has the same acceptance-before-cache ordering.

---

### Task 1: Move enabled artwork cache update after match check

**Files:**
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveArtworkFallbackAdmissionTest.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`

**Interfaces:**
- Consumes: existing `shouldRejectArtworkForTitleMismatch` and `lastArtworkRef` field.
- Produces: accepted weak artwork snapshot only after track-match admission.

- [ ] Step 1: Write JUnit behavior/source integration checks first.
- [ ] Step 2: RED `./gradlew :app:testDebugUnitTest --tests '*WaveArtworkFallbackAdmissionTest'` — **NOT EXECUTED** until A–K.
- [ ] Step 3: Reorder weak-reference update within renderer ingress only.
- [ ] Step 4: GREEN/full tests **NOT EXECUTED** until A–K.
- [ ] Step 5: Source review, `git diff --check`, local commit.

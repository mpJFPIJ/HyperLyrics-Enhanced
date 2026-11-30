# I-102 Artwork Provenance Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Perform RED/GREEN checks where a runner is available; report Android-runner absence explicitly.

**Goal:** Do not reuse unverified or previous-song artwork for SystemUI wave colors.

**Architecture:** Keep a weak bitmap plus immutable lyric generation/identity stamp. Only MediaSession/renderer metadata paths can establish an accepted fallback; native bitmap callbacks cannot overwrite the accepted provenance. Guard pending UI/worker color results against a song-generation change.

**Tech Stack:** Kotlin, Android Bitmap, JUnit4, Python unittest source contracts.

**Spec:** `docs/superpowers/specs/2026-11-29-i102-wave-artwork-provenance-design.md`

## Global Constraints

- Preserve Apple Music native lyric timing, masks, UI, and user preferences.
- Do not recycle a host-owned bitmap, change Gradle dependencies, push, or merge.
- Android SDK/Gradle availability must be rechecked, not assumed.

## Review Focus

1. A rejected native callback must not poison an accepted fallback.
2. Changing songs, even with matching titles, must reject old fallback by generation.
3. Delayed worker and renderer callbacks from an old generation cannot publish colors.
4. A same-song preference refresh must continue to use its accepted weak artwork if live.
5. GC/recycled art and missing track identity must leave native colors uncorrupted.
6. Renderer B can arrive before song listener B; B artwork does not validate an A palette.
7. Bridge clear with no next-song update retires the old native color override.
8. Failed rollback never suppresses the next song's metadata lookup.

---

### Task 1: Define current-song fallback eligibility

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveArtworkProvenancePolicy.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveArtworkProvenancePolicyTest.kt`

**Interfaces:** Produces `WaveArtworkSongStamp(generation: Int, songId: String?, title: String)` and `WaveArtworkProvenancePolicy.canReuse(captured, current)`.

- [ ] Write JUnit tests for equal, changed-generation, title, and id cases.
- [ ] Run JUnit RED if a Gradle runner is available; otherwise use a RED Python source contract.
- [ ] Implement policy with fail-closed identity and generation comparison.
- [ ] Run GREEN checks; record Android runner blocker if present.

### Task 2: Carry provenance across weak fallback and asynchronous callbacks

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt`
- Modify: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/WaveArtworkFallbackAdmissionTest.kt`
- Create: `scripts/tests/test_wave_artwork_provenance.py`

**Interfaces:** Consumes Task 1 policy; stores weak artwork with `WaveArtworkSongStamp`, checks the live stamp before reuse and publication.

- [ ] Write RED tests requiring scoped fallback, stamp checks and no native unverified cache write/sampling.
- [ ] Run tests and confirm failure against baseline.
- [ ] Wire verified ingestion, refresh, native callbacks and asynchronous publication checks.
- [ ] Run focused GREEN, Python full suite, and Android suite when available.
- [ ] Commit this independently reviewable fix.

### Task 3: Isolate pronunciation exceptions from translation binding

**Files:**
- Modify: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsSupplementPronunciationSupport.kt`
- Create: `app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleRowBindFailureIsolation.kt`
- Create: `app/src/test/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleRowBindFailureIsolationTest.kt`
- Create: `scripts/tests/test_apple_row_bind_failure_isolation.py`

**Interfaces:** `AppleRowBindFailureIsolation.bindPronunciation(bind, recover)` returns false when the optional reading view throws, with recovery that cannot throw through the meaning bind.

- [ ] RED regression test: failed pronunciation bind does not suppress meaning bind.
- [ ] Isolate pronunciation retrieval, insertion, sizing and rollback; leave meaning bind independent.
- [ ] GREEN offline wiring, full Python suite; Android JUnit and screen behavior stay blocked if Gradle remains unavailable.

# I-74 Transition Identity Consensus Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent unordered sibling identities from contaminating real/fake island artwork handoffs.

**Architecture:** A pure identity selection helper accepts a snapshot of view-associated identities, returning the one value only when every non-null candidate agrees. Both existing handoff sites invoke it under their existing weak-map monitor and conditionally copy the agreed value.

**Tech Stack:** Kotlin, Android View, JUnit (source-authored only).

**Spec:** `docs/superpowers/specs/2026-11-29-i74-transition-identity-consensus-design.md`

## Global Constraints

- Source-only verification; user postpones every JUnit/Gradle/lint/build/device invocation to final A–K.
- Preserve I-73 cache-key checks, borrowed bitmap ownership and existing native geometry.

## Review Focus

- All sibling identities null: no transfer.
- One available sibling identity: transfer.
- Multiple equal full keys: transfer.
- Same song title but different full keys: refuse transfer.
- Existing selected View already has an identity: do not overwrite it through handoff.

---

### Task 1: Pure identity-consensus policy

**Files:**
- Create: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandArtworkIdentitySelection.kt`
- Create: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandArtworkIdentitySelectionTest.kt`

**Interfaces:**
- Produce: `internal fun selectSharedArtworkIdentity(identities: Iterable<ArtworkIdentity?>): ArtworkIdentity?`.

- [ ] Author null, one, duplicate, contradictory-title and contradictory-key behavior tests first.
- [ ] RED execution deferred to A–K.
- [ ] Implement a single-pass nullable accumulator, rejecting distinct non-null values.
- [ ] GREEN execution deferred to A–K.
- [ ] Source-review and commit with Task 2.

### Task 2: Use consensus at fake and real handoffs

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverStyleHooker.kt`
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandAlbumCoverGeometry.kt`
- Test: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/island/IslandArtworkIdentitySelectionTest.kt`

**Interfaces:**
- Consumes: `selectSharedArtworkIdentity` from Task 1.

- [ ] Author integration-source checks for both callsites before production changes.
- [ ] RED execution deferred to A–K.
- [ ] Replace first-non-null lookup with consensus under map synchronization; retain `putIfAbsent` to avoid overwriting a current binding.
- [ ] GREEN execution deferred to A–K.
- [ ] Review `git diff --check`, update gate notes and commit.

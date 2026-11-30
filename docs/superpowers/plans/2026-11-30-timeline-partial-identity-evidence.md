# Timeline Partial Identity Evidence Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Refuse stale in-process timeline content unless source and MediaSession share a provable song identity.

**Architecture:** Fix the pure fallback in `TrackIdentity.matchesAvailableFields`, and regress both its return value and consumer `TimelineContentPolicy.decide`. Keep field matching and source precedence intact.

**Tech Stack:** Kotlin, JUnit 4, Python offline source guard.

**Spec:** `docs/superpowers/specs/2026-11-30-timeline-partial-identity-evidence-design.md`

## Global Constraints

- No APK, Gradle, or Android release operations in this phase.
- Both-present mediaId matches and QQ HD cases unchanged.
- Content with one-sided mediaId must have both nonblank, exactly matching titles after trim.
- Shared nonblank artist/album mismatches still reject.

## Review Focus

- Source missing title with only anchor ID: reject even if artist matches.
- Anchor missing title with only source ID: reject.
- Both ID present and equal but titles differ: existing ID rule still wins.
- One ID missing but both exact titles present: accept if no shared-field conflicts.
- Same package with blank content identity cannot attach to an arbitrary active track.

---

### Task 1: Partial track acceptance evidence

**Files:**
- Modify: `app/src/main/java/com/juren233/hyperlyricsenhanced/timeline/model/TrackIdentity.kt`
- Modify: `app/src/test/java/com/juren233/hyperlyricsenhanced/root/timeline/TimelineContentPolicyTest.kt`
- Create: `scripts/tests/test_timeline_partial_identity_guard.py`
- Create: `docs/diagnostics/2026-11-30-timeline-partial-identity-evidence.md`

**Interfaces:** Existing `TrackIdentity.matchesAvailableFields(other: TrackIdentity): Boolean` and `TimelineContentPolicy.decide(...)` remain source compatible.

- [ ] **Step 1 RED:** Add Kotlin JUnit cases for each Review Focus input with literal expected boolean/decision. Add offline source guard that rejects one-sided ID as sufficient fallback.
- [ ] **Step 2 check RED:** Run `python3 -m unittest discover -s scripts/tests -p 'test_timeline_partial_identity_guard.py' -v`; expect mismatch on old expression.
- [ ] **Step 3 implementation:** Replace one-sided-ID fallback with nonblank titles on both sides; retain earlier exact checks.
- [ ] **Step 4 GREEN:** Run focused and all offline Python tests, compileall scripts, git diff --check. Do not try Gradle per user request.
- [ ] **Step 5:** Document verified and unverified gates, commit source/tests/report.

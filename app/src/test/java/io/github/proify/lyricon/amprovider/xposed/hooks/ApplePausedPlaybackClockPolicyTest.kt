package io.github.proify.lyricon.amprovider.xposed.hooks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApplePausedPlaybackClockPolicyTest {
    @Test fun advancingLyricClockDoesNotFreezeOnAnOldPlayerSample() {
        assertEquals(21_620L, ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = 21_370L,
            timelineAdvancing = true, explicitSeekToZero = false,
            lastValidAgeMs = 250L,
        ))
        assertNull(ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = 21_370L,
            timelineAdvancing = true, explicitSeekToZero = false,
            lastValidAgeMs = 2_000L,
        ))
        assertEquals(21_370L, ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = 21_370L,
            timelineAdvancing = false, explicitSeekToZero = false,
            lastValidAgeMs = 2_000L,
        ))
        assertNull(ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = 21_370L,
            timelineAdvancing = true, explicitSeekToZero = false,
            lastValidAgeMs = null,
        ))
    }

    @Test fun `unmeasured accepted seek target can never become an advancing lyric clock`() {
        for (seekTarget in listOf(0L, 77_000L)) {
            val fallback = ApplePausedPlaybackClockPolicy.newestFallback(
                measuredMs = 21_370L, measuredSequence = 1L,
                acceptedSeekMs = seekTarget, acceptedSeekSequence = 2L,
            )
            assertEquals(seekTarget, fallback.positionMs)
            assertEquals(true, fallback.fromSeek)
            assertNull(ApplePausedPlaybackClockPolicy.select(
                currentMs = null, lastValidMs = fallback.positionMs,
                timelineAdvancing = true,
                explicitSeekToZero = seekTarget == 0L,
                lastValidAgeMs = 100L,
                fallbackFromAcceptedSeek = fallback.fromSeek,
            ))
            // Paused playback still pins a requested seek target until Exo
            // reports its measured/clamped position; no moving sweep occurs.
            assertEquals(seekTarget, ApplePausedPlaybackClockPolicy.select(
                currentMs = null, lastValidMs = fallback.positionMs,
                timelineAdvancing = false,
                explicitSeekToZero = seekTarget == 0L,
                lastValidAgeMs = 10_000L,
                fallbackFromAcceptedSeek = fallback.fromSeek,
            ))
        }
        // A real sampled Exo position is authoritative even after a seek.
        assertEquals(75_500L, ApplePausedPlaybackClockPolicy.select(
            currentMs = 75_500L, lastValidMs = 77_000L,
            timelineAdvancing = true, explicitSeekToZero = false,
            lastValidAgeMs = 100L, fallbackFromAcceptedSeek = true,
        ))
    }
    @Test fun releaseBuildPreservesLastPositionAfterPlayerTemporarilyStopsReporting() {
        assertEquals(21_370L, ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = 21_370L,
            timelineAdvancing = false, explicitSeekToZero = false))
        assertEquals(21_370L, ApplePausedPlaybackClockPolicy.select(
            currentMs = 0L, lastValidMs = 21_370L,
            timelineAdvancing = false, explicitSeekToZero = false))
    }
    @Test fun seeksAndNewSongsNeverInheritOldKaraokePosition() {
        assertEquals(0L, ApplePausedPlaybackClockPolicy.select(
            currentMs = 0L, lastValidMs = 21_370L,
            timelineAdvancing = false, explicitSeekToZero = true))
        assertEquals(0L, ApplePausedPlaybackClockPolicy.select(
            currentMs = 0L, lastValidMs = 21_370L,
            timelineAdvancing = true, explicitSeekToZero = false))
        assertEquals(1_000L, ApplePausedPlaybackClockPolicy.select(
            currentMs = 1_000L, lastValidMs = 21_370L,
            timelineAdvancing = false, explicitSeekToZero = false))
        assertNull(ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = null,
            timelineAdvancing = false, explicitSeekToZero = false))
    }

    @Test fun explicitZeroSeekWithUnreadableClockMustNotReviveThePreviousLyric() {
        assertEquals(0L, ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = 21_370L,
            timelineAdvancing = false, explicitSeekToZero = true,
            lastValidAgeMs = 500L,
        ))
        assertEquals(0L, ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = null,
            timelineAdvancing = false, explicitSeekToZero = true,
        ))
        // When playback resumes, a permanently unreadable player clock must
        // not paint the very first lyric as active indefinitely.
        assertNull(ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = 0L,
            timelineAdvancing = true, explicitSeekToZero = true,
            lastValidAgeMs = 2_000L,
        ))
    }

    @Test fun acceptedSeekSampleRemainsValidAfterTheDiagnosticSeekWindowExpires() {
        // The Exo seek callback must replace the fallback sample, not rely on
        // the 2.5 s diagnostic marker that expires while playback is paused.
        assertEquals(0L, ApplePausedPlaybackClockPolicy.select(
            currentMs = 0L, lastValidMs = 0L,
            timelineAdvancing = false, explicitSeekToZero = false,
            lastValidAgeMs = 9_000L,
        ))
        assertEquals(77_000L, ApplePausedPlaybackClockPolicy.select(
            currentMs = null, lastValidMs = 77_000L,
            timelineAdvancing = false, explicitSeekToZero = false,
            lastValidAgeMs = 9_000L,
        ))
    }

    @Test fun acceptedSeekClockSampleBelongsOnlyToTheCurrentPlayerAndSong() {
        val player = Any()
        val oldPlayer = Any()
        assertEquals(AppleAcceptedSeekClockSample(0L, "song-A"),
            ApplePausedPlaybackClockPolicy.acceptedSeekClockSample(
                callbackPlayer = player,
                positionSourcePlayer = player,
                positionMs = 0L,
                songId = "song-A",
            ))
        assertEquals(AppleAcceptedSeekClockSample(77_000L, "song-A"),
            ApplePausedPlaybackClockPolicy.acceptedSeekClockSample(
                callbackPlayer = player,
                positionSourcePlayer = player,
                positionMs = 77_000L,
                songId = "song-A",
            ))
        assertNull(ApplePausedPlaybackClockPolicy.acceptedSeekClockSample(
            callbackPlayer = oldPlayer,
            positionSourcePlayer = player,
            positionMs = 0L,
            songId = "song-A",
        ))
        assertNull(ApplePausedPlaybackClockPolicy.acceptedSeekClockSample(
            callbackPlayer = player,
            positionSourcePlayer = player,
            positionMs = 0L,
            songId = null,
        ))
        assertNull(ApplePausedPlaybackClockPolicy.acceptedSeekClockSample(
            callbackPlayer = player,
            positionSourcePlayer = null,
            positionMs = 0L,
            songId = "song-A",
        ))
        assertNull(ApplePausedPlaybackClockPolicy.acceptedSeekClockSample(
            callbackPlayer = player,
            positionSourcePlayer = player,
            positionMs = -1L,
            songId = "song-A",
        ))
        assertNull(ApplePausedPlaybackClockPolicy.acceptedSeekClockSample(
            callbackPlayer = player,
            positionSourcePlayer = player,
            positionMs = null,
            songId = "song-A",
        ))
    }

    @Test fun pausedSeekFallbackUsesNewestScopedEventNotAnExpiringMagicWindow() {
        assertEquals(ApplePausedClockFallback(0L, true),
            ApplePausedPlaybackClockPolicy.newestFallback(
                measuredMs = 21_370L, measuredSequence = 1L,
                acceptedSeekMs = 0L, acceptedSeekSequence = 2L,
            ))
        assertEquals(ApplePausedClockFallback(77_000L, true),
            ApplePausedPlaybackClockPolicy.newestFallback(
                measuredMs = 21_370L, measuredSequence = 1L,
                acceptedSeekMs = 77_000L, acceptedSeekSequence = 2L,
            ))
        // A real player sample after the seek supersedes the requested target.
        assertEquals(ApplePausedClockFallback(22_000L, false),
            ApplePausedPlaybackClockPolicy.newestFallback(
                measuredMs = 22_000L, measuredSequence = 3L,
                acceptedSeekMs = 0L, acceptedSeekSequence = 2L,
            ))
        // If the song/player identity does not match, the hook passes no seek.
        assertEquals(ApplePausedClockFallback(21_370L, false),
            ApplePausedPlaybackClockPolicy.newestFallback(
                measuredMs = 21_370L, measuredSequence = 1L,
                acceptedSeekMs = null, acceptedSeekSequence = null,
            ))
        assertEquals(ApplePausedClockFallback(null, false),
            ApplePausedPlaybackClockPolicy.newestFallback(
                measuredMs = null, measuredSequence = null,
                acceptedSeekMs = null, acceptedSeekSequence = null,
            ))
    }


    @Test fun pausedNonzeroSeekSurvivesTransientZeroFromThePlayerGetter() {
        val selected = ApplePausedPlaybackClockPolicy.newestFallback(
            measuredMs = 40_000L, measuredSequence = 1L,
            acceptedSeekMs = 77_000L, acceptedSeekSequence = 2L,
        )
        assertEquals(77_000L, ApplePausedPlaybackClockPolicy.select(
            currentMs = 0L, lastValidMs = selected.positionMs,
            timelineAdvancing = false,
            explicitSeekToZero = selected.fromSeek && selected.positionMs == 0L,
            lastValidAgeMs = 9_000L,
        ))
    }

    @Test fun `nonzero native getter remains authoritative even if accepted seek target differs`() {
        // Apple's seek target can be clamped; a different nonzero getter is
        // not proof of a stale value. The fallback reading polls briefly
        // after seek, but the policy must never fabricate the target clock.
        assertEquals(21_370L, ApplePausedPlaybackClockPolicy.select(
            currentMs = 21_370L, lastValidMs = 77_000L,
            timelineAdvancing = false, explicitSeekToZero = false,
            lastValidAgeMs = 100L,
        ))
    }

    @Test fun pausedClampedMeasurementSurvivesLaterMissingAndZeroGetterSamples() {
        // A host accepted 77s but Exo actually clamped playback to 75.5s.
        // A later null/zero is not evidence that playback jumped to 77s.
        var measuredMs: Long? = 40_000L
        var measuredSequence: Long? = 1L
        val seekSequence = 2L
        val gate = ApplePlaybackClockEventGate()
        gate.acceptSeek { }
        gate.acceptSeek { }

        fun sample(raw: Long?): Long? {
            val fallback = ApplePausedPlaybackClockPolicy.newestFallback(
                measuredMs, measuredSequence, 77_000L, seekSequence,
            )
            val selected = ApplePausedPlaybackClockPolicy.select(
                currentMs = raw, lastValidMs = fallback.positionMs,
                timelineAdvancing = false,
                explicitSeekToZero = fallback.fromSeek && fallback.positionMs == 0L,
            )
            if (ApplePausedPlaybackClockPolicy.shouldRememberPausedMeasurement(
                    raw, selected,
                    newestFallbackIsZeroSeek = fallback.fromSeek && fallback.positionMs == 0L,
                )
            ) gate.publishIfCurrent(gate.readTicket(), stillCurrent = { true }) { sequence ->
                measuredMs = selected
                measuredSequence = sequence
            }
            return selected
        }

        assertEquals(75_500L, sample(75_500L))
        assertEquals(75_500L, sample(null))
        assertEquals(75_500L, sample(0L))
    }

    @Test fun unresolvedZeroSeekIsNotOverwrittenByLaggingPositiveGetter() {
        val pendingSeekZero = ApplePausedPlaybackClockPolicy.newestFallback(
            measuredMs = 40_000L, measuredSequence = 1L,
            acceptedSeekMs = 0L, acceptedSeekSequence = 2L,
        )
        val stalePositive = ApplePausedPlaybackClockPolicy.select(
            currentMs = 40_000L, lastValidMs = pendingSeekZero.positionMs,
            timelineAdvancing = false, explicitSeekToZero = true,
        )
        assertEquals(40_000L, stalePositive)
        assertEquals(false, ApplePausedPlaybackClockPolicy.shouldRememberPausedMeasurement(
            40_000L, stalePositive, newestFallbackIsZeroSeek = true,
        ))
        val measuredZero = ApplePausedPlaybackClockPolicy.select(
            currentMs = 0L, lastValidMs = pendingSeekZero.positionMs,
            timelineAdvancing = false, explicitSeekToZero = true,
        )
        assertEquals(0L, measuredZero)
        assertEquals(true, ApplePausedPlaybackClockPolicy.shouldRememberPausedMeasurement(
            0L, measuredZero, newestFallbackIsZeroSeek = true,
        ))
        assertEquals(false, ApplePausedPlaybackClockPolicy.shouldRememberPausedMeasurement(
            null, 0L, newestFallbackIsZeroSeek = false,
        ))
        assertEquals(false, ApplePausedPlaybackClockPolicy.shouldRememberPausedMeasurement(
            0L, 40_000L, newestFallbackIsZeroSeek = false,
        ))
    }

    @Test fun pausedObservedSampleNeverCountsTimeSpentPausedAsAdvancingInterpolation() {
        assertNull(ApplePausedPlaybackClockPolicy.interpolationAgeMs(
            ageMs = 300L, sampleWasPaused = true, timelineAdvancing = true,
        ))
        assertEquals(300L, ApplePausedPlaybackClockPolicy.interpolationAgeMs(
            ageMs = 300L, sampleWasPaused = false, timelineAdvancing = true,
        ))
        assertEquals(300L, ApplePausedPlaybackClockPolicy.interpolationAgeMs(
            ageMs = 300L, sampleWasPaused = true, timelineAdvancing = false,
        ))
    }
}

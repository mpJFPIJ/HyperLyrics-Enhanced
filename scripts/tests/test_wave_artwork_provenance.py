"""Offline integration guard until the Android/Gradle unit runner is available.

The Kotlin behavior tests are authoritative; this test only ensures they are
actually connected to all dangerous hooker paths in the production source.
"""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
HOOKER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandMusicWaveColorHooker.kt"
PROOF = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/WaveArtworkProvenancePolicy.kt"


class WaveArtworkProvenanceIntegrationTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.source = HOOKER.read_text()

    def test_refresh_refuses_old_generation_before_sampling(self):
        section = self.source.split("fun refresh() {", 1)[1].split(
            "fun onMediaArtworkUpdated(", 1
        )[0]
        self.assertIn("WaveArtworkProvenancePolicy.canReuse(", section)
        self.assertIn("scheduleOptimizedColors(", section)
        self.assertLess(section.index("WaveArtworkProvenancePolicy.canReuse("), section.index("scheduleOptimizedColors("))

    def test_native_callback_never_stores_unverified_artwork(self):
        section = self.source.split("private class SetLottieColorHook(", 1)[1].split(
            "private fun readNativeColors(", 1
        )[0]
        self.assertNotIn("lastArtworkRef =", section)
        self.assertNotIn("scheduleOptimizedColors(bitmap, sharedPrefs)", section)

    def test_delayed_and_worker_palette_checks_generation(self):
        renderer = self.source.split("fun onMediaArtworkUpdated(", 1)[1].split(
            "private fun ensureMediaTriggers(", 1
        )[0]
        worker = self.source.split("private fun scheduleOptimizedColors(", 1)[1].split(
            "private fun retireSupersededPendingOnReuse(", 1
        )[0]
        self.assertIn("WaveArtworkProvenancePolicy.canReuse(", renderer)
        self.assertGreaterEqual(worker.count("WaveArtworkProvenancePolicy.canReuse("), 2)

    def test_media_track_proof_is_not_only_same_artist(self):
        renderer = self.source.split("fun onMediaArtworkUpdated(", 1)[1].split(
            "private fun ensureMediaTriggers(", 1
        )[0]
        direct = self.source.split("private fun refreshColorsFromMediaSession(", 1)[1].split(
            "private fun deferredRetryFailure(", 1
        )[0]
        self.assertIn("WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(", renderer)
        self.assertIn("WaveArtworkProvenancePolicy.hasPositiveTrackEvidence(", direct)

    def test_short_titles_need_exact_match_before_substring_admission(self):
        proof = PROOF.read_text().split("fun hasPositiveTrackEvidence(", 1)[1].split(
            "fun snapshot(", 1
        )[0]
        self.assertIn("actual == expected", proof)
        self.assertIn("minOf(expected.length, actual.length) >= MIN_FUZZY_MATCH_CHARS", proof)

    def test_obsolete_worker_clears_pending_request_on_main_thread(self):
        scheduling = self.source.split("private fun scheduleOptimizedColors(", 1)[1].split(
            "private fun retireSupersededPendingOnReuse(", 1
        )[0]
        obsolete_worker = scheduling.split("colorExecutor.execute {", 1)[1].split(
            "if (colorRequest.get() != request || pendingToken != token)", 1
        )[0]
        self.assertIn("mainHandler.post", obsolete_worker)
        self.assertIn("pendingToken = null", obsolete_worker)
        self.assertIn("inputToken = null", obsolete_worker)
        self.assertIn("colorRequest.get() == request", obsolete_worker)

    def test_cached_palette_and_native_replay_are_scoped_to_current_song(self):
        applied = self.source.split("private fun applyOptimizedColors(", 1)[1].split(
            "private fun reapplyLottieValueCallbacks(", 1
        )[0]
        clamp = self.source.split("private class NativeColorWriteClampHook(", 1)[1].split(
            "private fun recordNativeColor(", 1
        )[0]
        lottie = self.source.split("private class RegisterLottieCallbackHook(", 1)[1].split(
            "private data class WaveColors(", 1
        )[0]
        self.assertIn("desiredSongStamp = song", applied)
        self.assertIn("liveDesiredColors()", clamp)
        self.assertIn("liveDesiredColors()", lottie)

    def test_song_clear_notifies_wave_even_without_update_song(self):
        sink = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/source/RootLyricSink.kt").read_text()
        self.assertGreaterEqual(sink.count("IslandMusicWaveColorHooker.onLyricTrackCleared()"), 2)
        self.assertIn("fun onLyricTrackCleared()", self.source)

    def test_song_listener_retires_old_applied_palette_independently_of_new_artwork(self):
        song_change = self.source.split("private fun scheduleColorsFromMediaChange()", 1)[1].split(
            "private fun refreshColorsFromMediaSession(", 1
        )[0]
        self.assertIn("desiredSongStamp", song_change)
        self.assertIn("WaveArtworkProvenancePolicy.canReuse(", song_change)

    def test_same_bitmap_new_generation_has_a_different_scheduler_input(self):
        scheduler = self.source.split("private fun scheduleOptimizedColors(", 1)[1].split(
            "private fun applyOptimizedColors(", 1
        )[0]
        self.assertIn("song.generation", scheduler)
        self.assertIn("song.songId", scheduler)

    def test_internal_lottie_rebind_does_not_recapture_native_snapshot(self):
        native = self.source.split("private class SetLottieColorHook(", 1)[1].split(
            "private fun readNativeColors(", 1
        )[0]
        self.assertIn("if (reapplyingLottieCallbacks) return result", native)
        self.assertLess(native.index("if (reapplyingLottieCallbacks) return result"),
                        native.index("nativeColors = readNativeColors("))

    def test_stale_palette_clamp_still_records_new_host_native_colors(self):
        clamp = self.source.split("private class NativeColorWriteClampHook(", 1)[1].split(
            "private fun recordNativeColor(", 1
        )[0]
        self.assertIn("recordNativeColor(methodName, value)", clamp)
        self.assertLess(clamp.index("recordNativeColor(methodName, value)"),
                        clamp.index("liveDesiredColors()"))


if __name__ == "__main__":
    unittest.main()

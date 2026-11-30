"""App lyrics must distinguish a pending request from a failed, completed one."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
SINK = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricSink.kt"
POLICY = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricFetchPolicy.kt"
ONLINE = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/OnlineLyricSource.kt"
METADATA = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MetadataSource.kt"
SYNC = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/SyncData.kt"


class AppLyricFetchRetryContractTest(unittest.TestCase):
    def test_pending_structural_input_deduplicates_active_fetch_but_completed_job_can_retry(self):
        code = SINK.read_text(encoding="utf-8")
        self.assertIn("AppLyricFetchPolicy.shouldFetch(", code)
        self.assertIn("fetchJob?.isActive == true", code)
        self.assertIn("activeFetchRawInput =", code)
        self.assertIn("fetchGeneration.get() == generation", code)
        policy = POLICY.read_text(encoding="utf-8") if POLICY.exists() else ""
        self.assertIn("activeFetch && activeFetchRawInput == currentRawInput", policy)

    def test_source_switch_revokes_old_cache_and_pending_fetch(self):
        code = SINK.read_text(encoding="utf-8")
        self.assertIn("AppLyricFetchPolicy.sourceChanged(", code)
        self.assertIn("previousLyricSource", code)
        self.assertIn("fetchGeneration.incrementAndGet()", code)
        self.assertIn("cachedLyricLines = null", code)

    def test_online_failures_and_cancellation_are_not_converted_into_missing_lyrics(self):
        code = ONLINE.read_text(encoding="utf-8")
        self.assertIn("return lyricProvider.fetchLyrics(", code)
        self.assertNotIn("catch (_: Exception)", code)

    def test_early_new_song_signal_is_correlated_with_processed_song_epoch(self):
        code = SINK.read_text(encoding="utf-8")
        self.assertIn("newSongFlow: Flow<Long>", code)
        self.assertIn("latestProcessedSongEpoch", code)
        self.assertIn("shouldRetireForEarlySongNotice(", code)
        self.assertIn("data.songEpoch", code)
        self.assertIn("songEpoch: Long", SYNC.read_text(encoding="utf-8"))
        metadata = METADATA.read_text(encoding="utf-8")
        self.assertIn("MutableSharedFlow<Long>", metadata)
        self.assertIn("newSongFlow.tryEmit(songEpoch)", metadata)


if __name__ == "__main__":
    unittest.main()

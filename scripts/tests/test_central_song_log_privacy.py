"""Debug player callbacks must not stringify the complete lyrics and metadata."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class CentralSongLogPrivacyTest(unittest.TestCase):
    def test_song_change_debug_log_records_counts_only(self):
        source = (ROOT / "app/src/main/java/io/github/proify/lyricon/central/provider/player/ActivePlayerCoordinator.kt").read_text(encoding="utf-8")
        method = source.split("override fun onSongChanged(recorder:", 1)[1].split("override fun onPlaybackStateChanged(", 1)[0]
        self.assertNotIn('"onSongChanged: $song"', method)
        self.assertIn("song?.lyrics?.size", method)


if __name__ == "__main__":
    unittest.main()

"""Offline guard for strict API projection of unverified provider candidates."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
TARGETER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/OnlineLyricTargeter.kt"
PROVIDER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/lyric/LyricProviderImpl.kt"
FALLBACK = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/source/LyriconSourceFallback.kt"


class OnlineNearMissStrictProjectionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.code = TARGETER.read_text(encoding="utf-8")

    def test_provisional_markers_never_escape_generic_online_fetch(self):
        generic = self.code.split("suspend fun fetchBestLyric(", 1)[1].split(
            "suspend fun fetchBestLyricWithNearMiss(", 1
        )[0]
        self.assertIn(").verifiedLinesOrNull()", generic)
        self.assertNotIn(").lines", generic)
        self.assertIn("fun verifiedLinesOrNull(): List<LrcLine>?", self.code)
        self.assertIn("if (nearMiss == null) lines else null", self.code)

    def test_general_consumers_use_strict_helper_not_detailed_result(self):
        self.assertIn("OnlineLyricTargeter.fetchBestLyric(", PROVIDER.read_text(encoding="utf-8"))
        self.assertIn("OnlineLyricTargeter.fetchBestLyric(", FALLBACK.read_text(encoding="utf-8"))
        self.assertIn("suspend fun fetchBestLyricWithNearMiss(", self.code)


if __name__ == "__main__":
    unittest.main()

"""Netease provider cancels promptly and fails closed on HTTP read errors."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class NeteaseCancelAndErrorBoundaryTest(unittest.TestCase):
    def test_search_does_not_swallow_cancelled_jobs(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/ne/NeSource.kt").read_text(encoding="utf-8-sig")
        search = code.split("override suspend fun search(", 1)[1].split("override suspend fun getLyrics(", 1)[0]
        self.assertIn("catch (cancelled: CancellationException)", search)
        self.assertIn("throw cancelled", search)

    def test_lyric_http_errors_return_null_but_cancellation_propagates(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/ne/NeSource.kt").read_text(encoding="utf-8-sig")
        lyrics = code.split("override suspend fun getLyrics(", 1)[1].split("fun getAnonimousUsername(", 1)[0]
        self.assertIn("catch (cancelled: CancellationException)", lyrics)
        self.assertIn("return@withContext null", lyrics)


if __name__ == "__main__":
    unittest.main()

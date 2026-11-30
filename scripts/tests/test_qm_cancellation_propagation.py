"""QQ Music source failures may fall back, but canceled requests must stay canceled."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class QmCancellationPropagationTest(unittest.TestCase):
    def test_search_and_lyrics_both_rethrow_cancellation(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/qm/QmSource.kt").read_text(encoding="utf-8")
        self.assertEqual(2, code.count("catch (cancelled: CancellationException)"))
        self.assertEqual(2, code.count("throw cancelled"))


if __name__ == "__main__":
    unittest.main()

"""Kugou JSON and compressed KRC cannot allocate arbitrary response bodies."""

from pathlib import Path
import unittest


DIR = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/kugou"
)


class KugouBoundedPayloadsTest(unittest.TestCase):
    def test_api_and_inflated_lyrics_share_bounded_character_reader(self):
        code = (DIR / "KugouSource.kt").read_text(encoding="utf-8")
        self.assertGreaterEqual(code.count("KugouPayloadTextReader.readBounded("), 2)
        self.assertNotIn("it.readText()", code)
        helper = DIR / "KugouPayloadTextReader.kt"
        text = helper.read_text(encoding="utf-8") if helper.exists() else ""
        self.assertIn("maxChars - output.length + 1", text)
        self.assertIn("throw IOException(", text)


if __name__ == "__main__":
    unittest.main()

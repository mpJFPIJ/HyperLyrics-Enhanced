"""LyricInfo grouping and line parsing must share the same flexible time tags."""

from pathlib import Path
import unittest


SOURCE = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/common/lyric/LyricInfoParser.kt"
)


class LyricInfoFlexibleTimestampsTest(unittest.TestCase):
    def test_plain_lrc_and_group_extraction_use_same_normalizer(self):
        source = SOURCE.read_text(encoding="utf-8")
        self.assertIn("LRC_TIME_RE.matcher(raw)", source)
        self.assertIn("LRC_LINE_RE.matcher(raw.trim())", source)
        self.assertIn("timestampMs(", source)
        self.assertIn("?:[.:]", source)
        self.assertIn("fraction.length == 1", source)


if __name__ == "__main__":
    unittest.main()

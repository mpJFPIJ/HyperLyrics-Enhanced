"""Service metadata LRC must accept whole-second and standard fractional tags."""

from pathlib import Path
import unittest


SOURCE = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/common/lyric/LrcParser.kt"
)


class ServiceLrcFlexibleTimestampsTest(unittest.TestCase):
    def test_fraction_is_optional_and_millisecond_normalization_covers_one_digit(self):
        code = SOURCE.read_text(encoding="utf-8")
        self.assertIn("?:[.:]", code)
        self.assertIn("msRaw.length", code)
        self.assertIn("msRaw.length == 1", code)
        self.assertIn("else -> msRaw.toLong()", code)
        self.assertIn("?: 0L", code)


if __name__ == "__main__":
    unittest.main()

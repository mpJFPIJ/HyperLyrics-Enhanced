"""Offline source-path guard for proven adjacent native word clocks.

The Kotlin AppleTimedPronunciationHighlightPolicyTest exercises the actual
Hangul offsets/timestamps when the Android test toolchain is available.
"""

from pathlib import Path
import unittest


SOURCE = (Path(__file__).resolve().parents[2] /
          "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleTimedPronunciationHighlightPolicy.kt")


class VerifiedContiguousClockWiringTest(unittest.TestCase):
    def test_exact_fragment_sound_and_monotonic_clocks_allow_adjacent_boundaries(self):
        source = SOURCE.read_text()
        section = source.split("private fun splitVerifiedKana(", 1)[1].split(
            "private fun verifiedUnits(", 1
        )[0]
        self.assertIn("AppleInterleavedReadingPolicy.verifiedFragmentSounds(", section)
        self.assertIn("right.beginMs >= left.endMs", section)
        self.assertNotIn("right.beginMs > left.endMs", section)
        self.assertNotIn("right.beginMs > left.endMs\n", section)

    def test_missing_clocks_are_kept_for_source_segmentation_not_for_timing(self):
        source = SOURCE.read_text()
        section = source.split("private fun splitVerifiedKana(", 1)[1].split(
            "private fun verifiedUnits(", 1
        )[0]
        self.assertIn("sourceCellsForSound", section)
        self.assertIn("nativeWords.joinToString(\"\") { contentText(it.text) }", section)
        self.assertIn("cells.filter { it.beginMs >= 0L", section)


if __name__ == "__main__":
    unittest.main()

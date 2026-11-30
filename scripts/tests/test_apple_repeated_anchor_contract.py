"""Offline gate for ordered proof before repeated Hangul anchor recovery.

Only the Kotlin JUnit tests assert the actual measured row outputs. This
source-path gate checks the previously unconditional duplicate veto was
replaced by a bounded ordered-alignment proof.
"""

from pathlib import Path
import unittest


POLICY = (Path(__file__).resolve().parents[2] /
          "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleInterleavedReadingPolicy.kt")


class RepeatedAnchorContractTest(unittest.TestCase):
    def test_repeated_hangul_anchor_uses_unique_forward_backward_alignment(self):
        code = POLICY.read_text()
        section = code.split("private fun recoverIsolatedHanGaps(", 1)[1].split(
            "fun plan(", 1
        )[0]
        self.assertIn("uniqueOrderedAnchorOffsets(fullSound, spans, anchorSounds)", section)
        self.assertNotIn("fullSound.indexOf(anchorSound, anchorStart + 1)", section)

    def test_leading_and_contiguous_source_tokens_constrain_sound_candidates(self):
        code = POLICY.read_text()
        helper = code.split("private fun uniqueOrderedAnchorOffsets(", 1)[1].split(
            "private fun recoverIsolatedHanGaps(", 1
        )[0]
        self.assertIn("sourceAnchors.first().sourceStart == 0", helper)
        self.assertIn("sourceAnchors[index].sourceStart == sourceAnchors[index - 1].sourceEnd", helper)


if __name__ == "__main__":
    unittest.main()

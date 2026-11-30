"""Offline source-path RED/GREEN gate for atomic peer-shared Flex rows.

The corresponding Kotlin JUnit tests exercise plan() output; this test
merely confirms the outdated early peer-veto is absent until Gradle runs.
It cannot prove runtime Android geometry or Kotlin behavior by itself.
"""

from pathlib import Path
import unittest


SOURCE = (Path(__file__).resolve().parents[2] /
          "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleInterleavedReadingPolicy.kt")
BINDER = (Path(__file__).resolve().parents[2] /
          "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLineWidePronunciationRow.kt")


class PeerSharedAtomicRowContractTest(unittest.TestCase):
    def test_peer_shared_wrap_is_not_globally_vetoed_before_verified_row_placement(self):
        source = SOURCE.read_text()
        plan = source.split("internal object AppleInterleavedReadingPolicy {", 1)[1]
        plan = plan.split("internal object AppleNativeSoftWrapReadingPolicy {", 1)[0]
        plan = plan.split("fun plan(", 1)[1]
        self.assertNotIn("visualRows.count { it == visualRows[index] } != 1", plan)
        self.assertIn("val lastSourceCell = visualRows.indexOfLast { it == row }", plan)
        self.assertIn("JapaneseToHangul.isSpokenSourceBase(codePoint)", plan)
        self.assertIn("codePoint != 'ー'.code", plan)
        self.assertIn("codePoint != 'ｰ'.code", plan)
        self.assertIn("spokenRows.size == 1", plan)

    def test_trailing_non_source_peers_use_entire_wrapped_flex_row_bottom(self):
        binder = BINDER.read_text()
        helper = binder.split("fun wrappedSourceCellsHaveNoFollowingNativePeers(", 1)[1]
        helper = helper.split("fun deferUntilMeasured(", 1)[0]
        self.assertIn("AppleMeasuredFlexRowPolicy.rows(sourceBounds)", helper)
        self.assertIn("rowBottoms[visualRows[index]]", helper)


if __name__ == "__main__":
    unittest.main()

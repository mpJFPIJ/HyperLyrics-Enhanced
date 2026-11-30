"""Offline integration guard for peer-free native TextView inner wraps.

Kotlin JUnit exercises actual source/reading row outputs when Gradle runs.
This check only prevents the old terminal-only source-cell rejection from
silently returning before those Kotlin behavioral checks can run.
"""

from pathlib import Path
import unittest


SOURCE = (Path(__file__).resolve().parents[2] /
          "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleInterleavedReadingPolicy.kt")
BINDER = (Path(__file__).resolve().parents[2] /
          "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLineWidePronunciationRow.kt")


class AtomicWrappedCellContractTest(unittest.TestCase):
    def test_wrapped_row_gate_keeps_spoken_content_without_terminal_only_veto(self):
        source = SOURCE.read_text()
        policy = source.split("internal object AppleInterleavedReadingPolicy {", 1)[1].split(
            "internal object AppleNativeSoftWrapReadingPolicy {", 1
        )[0]
        plan = policy.split("fun plan(", 1)[1]
        self.assertNotIn("firstWrapped != cells.lastIndex", plan)
        self.assertIn("val wrappedCells = cells.indices.filter {", plan)
        self.assertIn(".nativeLineCount > 1", plan)
        self.assertIn("assigned[visualRows[index]].isEmpty()", plan)
        self.assertIn("spokenRows.size == 1", plan)

    def test_binder_checks_trailing_peers_for_every_wrapped_source_cell(self):
        binder = BINDER.read_text()
        self.assertIn("fun wrappedSourceCellsHaveNoFollowingNativePeers(", binder)
        self.assertIn("wrappedSourceCellsHaveNoFollowingNativePeers(",
                      binder.split("fun bind(", 1)[1])
        self.assertIn("nativeChildren.drop(insertionIndex)", binder)


if __name__ == "__main__":
    unittest.main()

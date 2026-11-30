"""A suppressed native scroll-restore request needs rootless evidence.

Authored only; defer execution until the consolidated A–K validation gate.
"""

import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


class ScrollRestoreIpcContractTest(unittest.TestCase):
    def test_duplicate_suppression_sends_only_numeric_recycler_evidence(self):
        source = (
            ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/"
                   "xposed/lyrics/AppleSupplementScrollRestore.kt"
        ).read_text(encoding="utf-8")
        section = source.split('"scroll_restore_duplicate_suppressed"', 1)[1]
        section = section.split("if (attempts >= 8)", 1)[0]
        self.assertIn(", recycler,", section)
        self.assertIn("attempt=$attempts", section)
        self.assertIn("position=$targetPosition", section)
        self.assertIn("visibleCount=${recycler.childCount}", section)
        self.assertNotIn("observed=", section)
        self.assertNotIn("itemCount=", section)
        policy = (
            ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/"
                   "xposed/lyrics/AppleUiProbeSamplingPolicy.kt"
        ).read_text(encoding="utf-8")
        self.assertIn('"scroll_restore_duplicate_suppressed",', policy)


if __name__ == "__main__":
    unittest.main()

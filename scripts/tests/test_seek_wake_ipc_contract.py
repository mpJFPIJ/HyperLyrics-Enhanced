"""Source capture contract for accepted seek wake diagnostics on rootless NPatch.

The real attached View lifecycle remains an A–K device gate.
"""

import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


class SeekWakeIpcContractTest(unittest.TestCase):
    def test_attached_weak_reading_supplies_rootless_trace_without_retention(self):
        source = (
            ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/"
                   "xposed/lyrics/AppleLineWidePronunciationRow.kt"
        ).read_text(encoding="utf-8")
        section = source.split('"linewide_seek_wake"', 1)[0]
        section = section.split("fun refreshVisibleForAcceptedSeek", 1)[1]
        self.assertIn("if (BuildConfig.DEBUG)", section)
        self.assertIn("readingViews.firstOrNull { it.isAttachedToWindow }", section)
        self.assertIn("AppleLyricUiRuntimeProbe.recordLazy(", section)
        self.assertIn('"tracked=$count woken=$woken"', source)
        privacy = (
            ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/"
                   "utils/diagnostics/DiagnosticPrivacyPolicy.kt"
        ).read_text(encoding="utf-8")
        self.assertIn('"tracked", "woken",', privacy)


if __name__ == "__main__":
    unittest.main()

"""Offline wiring guard for an independent pronunciation/meaning bind.

Real exception semantics are exercised by AppleRowBindFailureIsolationTest
when the Android JUnit runner is available.
"""

from pathlib import Path
import unittest


SOURCE = (Path(__file__).resolve().parents[2] /
          "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsSupplementPronunciationSupport.kt")


class AppleRowBindFailureIsolationWiringTest(unittest.TestCase):
    def test_pronunciation_exception_does_not_prevent_meaning_bind(self):
        text = SOURCE.read_text()
        binder = text.split("internal fun AppleLyricsSupplementHooks.bindLineWidePronunciation(", 1)[1]
        binder = binder.split("/**\n * Hook Apple", 1)[0]
        self.assertIn("AppleRowBindFailureIsolation.bindPronunciation(", binder)
        self.assertIn("lineWidePronunciationRow.bind(", binder)
        self.assertIn("lineWidePronunciationRow.fitNativeHangulSize(root)", binder)
        self.assertIn("translationLineHighlight.bind(", binder)
        self.assertLess(binder.index("AppleRowBindFailureIsolation.bindPronunciation("),
                        binder.index("translationLineHighlight.bind("))


if __name__ == "__main__":
    unittest.main()

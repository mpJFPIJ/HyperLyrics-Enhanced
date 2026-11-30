"""Source wiring for safe native fallback on unsupported transforms.

Author-only until the one approved A–K validation run. Real animation and
Canvas behavior still require Apple Music 6.5.3 on the target device.
"""

import unittest
from pathlib import Path


LYRICS_DIR = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics"
)


class ForegroundTransformFallbackContractTest(unittest.TestCase):
    def test_korean_meaning_owner_and_draw_both_reject_nonadditive_path(self):
        owner = (LYRICS_DIR / "AppleNativeTranslationHighlight.kt").read_text(
            encoding="utf-8",
        )
        attach = owner.split("private fun attachForeground(color: Int): Boolean {", 1)[1]
        attach = attach.split("private fun detachForeground()", 1)[0]
        self.assertIn("transformSupported = foregroundTransform.capture(saved.view, root)", attach)
        self.assertIn("onTransformUnsupported = {", attach)
        self.assertIn("if (ownsCurrentPaint() && textsIntact()) onScheduleRefresh()", attach)

        drawer = (LYRICS_DIR / "AppleKoreanTranslationForeground.kt").read_text(
            encoding="utf-8",
        )
        self.assertIn("if (!additiveTranslation) continue", drawer)

    def test_reading_owner_and_draw_both_reject_nonadditive_path(self):
        owner = (LYRICS_DIR / "AppleLineWidePronunciationRow.kt").read_text(
            encoding="utf-8",
        )
        self.assertIn("foregroundTransform.capture(this, root)", owner)
        self.assertIn("transformSupported = transformSupported", owner)
        self.assertIn("onTransformUnsupported = {", owner)
        self.assertIn("post(updatePaintLayer)", owner)

        drawer = (LYRICS_DIR / "AppleHangulReadingForeground.kt").read_text(
            encoding="utf-8",
        )
        self.assertIn("if (!additiveTranslation) return", drawer)

    def test_predraw_watcher_coalesces_unsupported_transition(self):
        watcher = (LYRICS_DIR / "AppleHangulReadingForeground.kt").read_text(
            encoding="utf-8",
        )
        self.assertIn("transformSupportGate.observe(supported)", watcher)
        self.assertIn("if (unsupportedTransform && ownerCurrent == true)", watcher)
        self.assertIn("transformSupportGate.paintedSupported()", watcher)
        self.assertIn("transformSupportGate.changed", watcher)

    def test_softwrap_copy_does_not_survive_source_rotation_or_scale(self):
        source = (LYRICS_DIR / "AppleNativeSoftWrapReadingOverlay.kt").read_text(
            encoding="utf-8",
        )
        self.assertIn("if (!additiveTranslation) {", source)
        self.assertIn("motionWatcher.watchOwnerWithoutPaint()", source)
        self.assertIn("return", source.split("if (!additiveTranslation) {", 1)[1].split("}", 1)[0])

"""Earlier synthetic soft-wrap rows must inherit native group fades once.

The source TextView's word-local alpha belongs to each timed glyph span;
Flex/ancestor alpha belongs to a single layer around *all* synthetic ink,
including untimed syllables and punctuation. The latter must be observed
on pre-draw even if its current value is fully transparent.
"""

import unittest
from pathlib import Path


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleNativeSoftWrapReadingOverlay.kt"
)


class SoftWrapFadeOwnershipContractTest(unittest.TestCase):
    def test_native_word_alpha_does_not_double_multiply_flex_alpha_in_styles(self):
        code = SOURCE.read_text(encoding="utf-8")
        refresh = code.split("fun refresh(positionMs: Long?) {", 1)[1]
        refresh = refresh.split("override fun draw(canvas: Canvas)", 1)[0]
        self.assertIn("val nativeWordOpacity = source.alpha.coerceIn(0f, 1f)", refresh)
        self.assertIn("style.opacity = nativeWordOpacity", refresh)
        self.assertNotIn("nativeOpacity *= view.alpha", refresh)

    def test_all_inline_ink_is_clipped_and_group_faded_together(self):
        code = SOURCE.read_text(encoding="utf-8")
        draw = code.split("override fun draw(canvas: Canvas) {", 1)[1]
        self.assertIn("AppleReadingSharedFadePath.sample(source.parent as? View, holderRoot)", draw)
        self.assertIn("AppleReadingOpacityPathPolicy.overlayLayerAlpha(sharedOpacity)", draw)
        self.assertIn("if (sharedAlpha != 0) for (row in paintedRows)", draw)
        self.assertIn("canvas.saveLayerAlpha(", draw)
        self.assertLess(draw.index("canvas.saveLayerAlpha("), draw.index("for (row in paintedRows)"))
        self.assertIn("motionWatcher.afterPaint(", draw)
        self.assertIn("sharedOpacity,", draw)
        self.assertIn("finally {", draw)
        self.assertIn("canvas.restoreToCount(clipped)", draw)

    def test_fade_back_in_is_observed_without_playback_clock_motion(self):
        code = SOURCE.read_text(encoding="utf-8")
        watcher = code.split("private val motionWatcher =", 1)[1].split("private var sampledClip", 1)[0]
        self.assertIn("trackSharedOpacity = true", watcher)


if __name__ == "__main__":
    unittest.main()

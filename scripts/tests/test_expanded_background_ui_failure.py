"""Source contract: expanded live/fake UI failures leave no pending deadlock."""

from pathlib import Path
import unittest


SOURCE = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "island/background/IslandExpandedMediaBackgroundController.kt"
)


class ExpandedBackgroundUiFailureTest(unittest.TestCase):
    def test_main_callback_always_completes_its_own_generation(self):
        source = SOURCE.read_text(encoding="utf-8")
        callback = source.split("// A detached View queues View.post callbacks", 1)[1].split(
            "if (!posted)", 1
        )[0]
        self.assertIn("try {", callback)
        self.assertIn("catch (error: Throwable)", callback)
        self.assertIn("finally {", callback)
        self.assertIn("targetState.renderPending = false", callback)
        self.assertIn("targetState.appliedToken = null", callback)
        self.assertIn("findDisplayedLiveBackground(", callback)
        self.assertIn("presentationBitmap?.recycle()", callback)

    def test_view_drawable_ownership_is_checked_not_assumed(self):
        source = SOURCE.read_text(encoding="utf-8")
        self.assertIn("private fun findDisplayedLiveBackground(", source)
        self.assertIn("is FixedViewportBitmapDrawable", source)
        self.assertIn("is TransitionDrawable", source)
        self.assertIn("current.numberOfLayers", source)
        self.assertIn("fun owns(bitmap: Bitmap): Boolean", source)
        self.assertIn("private fun isLatestPresentationBitmap(", source)


if __name__ == "__main__":
    unittest.main()

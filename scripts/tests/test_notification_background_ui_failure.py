"""Source contract: failed UI painting retries without recycling live art."""

from pathlib import Path
import unittest


SOURCE_PATH = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/background/NotificationMediaBackgroundController.kt"
)


class NotificationBackgroundUiFailureTest(unittest.TestCase):
    def test_main_thread_render_always_exits_pending_on_exception(self):
        source = SOURCE_PATH.read_text(encoding="utf-8")
        callback = source.split("// View.post can hold this bitmap closure forever", 1)[1].split(
            "if (!posted)", 1
        )[0]
        self.assertIn("try {", callback)
        self.assertIn("catch (error: Throwable)", callback)
        self.assertIn("finally {", callback)
        self.assertIn("state.renderPending = false", callback)
        self.assertIn("state.appliedToken = null", callback)
        self.assertIn("state.appliedArtworkValid = false", callback)
        self.assertIn("findDisplayedRenderedBackground(mediaBg, rendered.bitmap)", callback)
        self.assertIn("state.request.get() == request", callback)
        self.assertIn("state.mediaBg !== mediaBg", callback)

    def test_partial_paint_detects_bitmap_and_transition_ownership(self):
        source = SOURCE_PATH.read_text(encoding="utf-8")
        method = source.split("private fun findDisplayedRenderedBackground(", 1)[1].split(
            "private fun restoreMediaBackground(", 1
        )[0]
        self.assertIn("is BitmapDrawable", method)
        self.assertIn("is TransitionDrawable", method)
        self.assertIn("current.numberOfLayers", method)
        self.assertIn("drawable.bitmap === bitmap", method)
        self.assertIn("AppliedBackground(", method)


if __name__ == "__main__":
    unittest.main()

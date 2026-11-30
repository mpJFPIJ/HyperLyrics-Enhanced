"""Source contract: expanded rendering survives optional fake-presentation copy failure."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
CONTROLLER = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "island/background/IslandExpandedMediaBackgroundController.kt"
)


class ExpandedPresentationCopyFailureTest(unittest.TestCase):
    def test_optional_copy_does_not_abort_live_render(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        worker = source.split("private fun applyTarget(", 1)[1].split("private fun restoreTarget(", 1)[0]
        self.assertIn("val presentationBitmap = runCatching {", worker)
        self.assertIn("rendered.bitmap.copy(Bitmap.Config.ARGB_8888, false)", worker)
        self.assertIn(".getOrNull()", worker)
        self.assertLess(worker.index("val presentationBitmap = runCatching {"),
                        worker.index("val posted = mainHandler.post {",
                                     worker.index("val presentationBitmap = runCatching {")))
        self.assertIn("presentationBitmap?.recycle()", worker)
        self.assertIn("if (presentationBitmap != null)", worker)
        self.assertIn("retireLatestPresentation()", worker)
        self.assertIn("targetState.renderPending = false", worker)
        self.assertIn("if (!posted)", worker)
        self.assertLess(worker.index("if (!posted)"),
                        worker.index("targetState.renderPending = false", worker.index("if (!posted)")))

    def test_latest_retirement_respects_fake_leases(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        retire = source.split("private fun retireLatestPresentation()", 1)[1].split(
            "private fun releaseFakeState(", 1
        )[0]
        self.assertIn("latest.retired = true", retire)
        self.assertIn("latest.referenceCount == 0", retire)
        self.assertIn("fakeLeases.drain()", retire)


if __name__ == "__main__":
    unittest.main()

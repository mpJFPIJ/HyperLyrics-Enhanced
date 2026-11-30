"""Source contract: render completion must not depend on a View reattach."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
CONTROLLERS = {
    "notification": ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/"
    "root/mediacard/notification/background/NotificationMediaBackgroundController.kt",
    "expanded": ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/"
    "root/mediacard/island/background/IslandExpandedMediaBackgroundController.kt",
}


class RenderCallbackDetachTest(unittest.TestCase):
    def test_notification_result_and_failure_use_main_handler(self):
        source = CONTROLLERS["notification"].read_text(encoding="utf-8")
        worker = source.split("runCatching { executor.execute {", 1)[1].split(
            "} }.onFailure", 1
        )[0]
        self.assertIn("private val mainHandler = Handler(Looper.getMainLooper())", source)
        self.assertNotIn("mediaBg.post {", worker)
        self.assertIn("mainHandler.post {", worker)
        self.assertIn("if (!posted)", worker)
        self.assertIn("rendered.bitmap.recycle()", worker)
        self.assertIn("state.request.get() == request", worker)

    def test_expanded_result_and_failure_use_main_handler(self):
        source = CONTROLLERS["expanded"].read_text(encoding="utf-8")
        worker = source.split("runCatching { executor.execute {", 1)[1].split(
            "} }.onFailure", 1
        )[0]
        self.assertIn("private val mainHandler = Handler(Looper.getMainLooper())", source)
        self.assertNotIn("view.post {", worker)
        self.assertIn("mainHandler.post {", worker)
        self.assertIn("if (!posted)", worker)
        self.assertIn("rendered.bitmap.recycle()", worker)
        self.assertIn("presentationBitmap?.recycle()", worker)
        self.assertIn("targetState.request.get() == request", worker)
        # Zero-size layout depends on attachment and must not busy-loop.
        self.assertIn("view.post {\n                    targetState.layoutPending", source)


if __name__ == "__main__":
    unittest.main()

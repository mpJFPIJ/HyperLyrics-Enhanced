"""Source contract: native image setter failure cannot skip geometry peers."""

from pathlib import Path
import unittest


SOURCE = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/background/NotificationMediaBackgroundController.kt"
)


class NotificationGeometryRestoreTest(unittest.TestCase):
    def test_each_owned_property_is_attempted_even_if_another_restore_fails(self):
        source = SOURCE.read_text(encoding="utf-8")
        method = source.split("private fun restoreMediaBackground(", 1)[1].split(
            "private fun isModuleBackgroundDisplayed(", 1
        )[0]
        self.assertIn("val moduleDrawableShown = isModuleBackgroundDisplayed(state)", method)
        self.assertIn("val moduleTouchedGeometry =", method)
        self.assertIn("if (!moduleDrawableShown && !moduleTouchedGeometry) return", method)
        self.assertIn("fun attemptRestore(action: () -> Unit)", method)
        self.assertIn("if (moduleDrawableShown) attemptRestore {", method)
        self.assertIn("mediaBg.setImageDrawable(state.originalDrawable)", method)
        self.assertNotIn("originalScaleType?.let", method)
        self.assertIn("attemptRestore { mediaBg.setPadding(", method)
        self.assertIn("attemptRestore { mediaBg.clipToOutline = state.originalClipToOutline }", method)
        self.assertIn("attemptRestore { mediaBg.invalidate() }", method)
        self.assertIn("firstFailure?.let { throw it }", method)


if __name__ == "__main__":
    unittest.main()

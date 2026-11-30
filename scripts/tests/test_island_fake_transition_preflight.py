"""Source-only guard for a fake-background failure that cannot be unit-rendered."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
CONTROLLER = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "island/background/IslandExpandedMediaBackgroundController.kt"
)


class FakeBackgroundPreflightSourceTest(unittest.TestCase):
    def test_native_background_not_cleared_before_fake_prerequisites(self):
        source = CONTROLLER.read_text(encoding="utf-8")
        method = source.split("fun applyFakeTransition(", 1)[1].split(
            "fun applyForeground(", 1
        )[0]
        extension = method.index("target.extensionBackgroundView ?: return false")
        acquire = method.index("acquireLatestPresentation() ?: return false")
        prepare = method.index("api.prepareCustomBackground(target)")
        release = method.index("releasePresentation(presentation)")

        self.assertLess(extension, acquire)
        self.assertLess(acquire, prepare)
        self.assertLess(prepare, release)
        self.assertIn("finally", method[prepare:release])
        self.assertIn("val originalTransitionBackground = if (state != null)", method)


if __name__ == "__main__":
    unittest.main()

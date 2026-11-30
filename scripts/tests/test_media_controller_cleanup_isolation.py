"""Source contract: one native View restore failure cannot skip teardown peers."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
NOTIFICATION = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/" \
    "root/mediacard/notification/background/NotificationMediaBackgroundController.kt"
EXPANDED = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/" \
    "root/mediacard/island/background/IslandExpandedMediaBackgroundController.kt"


class CleanupIsolationTest(unittest.TestCase):
    def test_notification_release_restores_each_view_independently(self):
        source = NOTIFICATION.read_text(encoding="utf-8")
        release = source.split("fun releaseAll()", 1)[1].split(
            "private data class AppliedBackground", 1
        )[0]
        self.assertIn("restoreMediaBackground(state)", release)
        self.assertIn("restoreSeekBarState(seekBar, state)", release)
        self.assertIn("BestEffortCleanup.run(actions)", release)
        self.assertIn("NotificationMediaReleaseOwnership.isCurrent(", release)
        self.assertIn("states.clear()", release)
        self.assertIn("seekBarStates.clear()", release)

    def test_notification_native_refresh_is_not_skipped(self):
        source = NOTIFICATION.read_text(encoding="utf-8")
        refresh = source.split("fun refresh(controllers:", 1)[1].split(
            "fun applySeekBarColor(", 1
        )[0]
        self.assertIn("runCatching { restoreMediaBackground(state) }", refresh)
        self.assertIn("runCatching { clearSeekBarColor(controller) }", refresh)
        self.assertIn("refreshNative(controller)", refresh)

    def test_expanded_fake_lease_cleanup_is_conservative(self):
        source = EXPANDED.read_text(encoding="utf-8")
        release = source.split("fun releaseAll()", 1)[1].split(
            "private fun applyTarget(", 1
        )[0]
        self.assertIn("ExpandedBackgroundReleaseCleanup.restore(", release)
        self.assertIn("restoreTarget(target, api)", release)
        self.assertIn("restoreFakeState(state, state.target, state.api)", release)
        self.assertIn("retainFailedFake = { state ->", release)
        self.assertIn("drainCollectedLeases = { fakeLeases.drain() }", release)
        self.assertNotIn("fakeLeases.releaseAll()", release)


if __name__ == "__main__":
    unittest.main()

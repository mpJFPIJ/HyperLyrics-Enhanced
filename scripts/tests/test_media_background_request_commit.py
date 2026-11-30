"""Source contracts: render requests never masquerade as committed artwork."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
NOTIFICATION = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "notification/background/NotificationMediaBackgroundController.kt"
)
EXPANDED = (
    ROOT
    / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/"
    "island/background/IslandExpandedMediaBackgroundController.kt"
)


class MediaBackgroundRequestCommitTest(unittest.TestCase):
    def test_notification_pending_and_applied_state_use_distinct_artwork(self):
        source = NOTIFICATION.read_text(encoding="utf-8")
        bind = source.split("fun onBind(controller: Any, mediaData: Any?)", 1)[1].split(
            "fun onDetach(controller: Any)", 1
        )[0]
        self.assertIn("state.renderPending && state.token == token", bind)
        self.assertIn("state.requestedArtwork === artwork", bind)
        self.assertIn("!state.renderPending && state.customApplied", bind)
        self.assertIn("state.appliedArtworkValid", bind)
        self.assertIn("state.token == token", bind)
        self.assertIn("state.appliedToken == token", bind)
        self.assertIn("state.appliedArtwork === artwork", bind)
        self.assertIn("if (artworkUpdated) {", bind)
        self.assertIn("state.appliedArtworkValid = false", bind)
        self.assertIn("state.requestedArtwork = artwork", bind)
        self.assertIn("state.appliedArtwork = artwork", bind)
        self.assertIn("state.appliedArtworkValid = true", bind)
        self.assertIn("state.renderPending = false", bind)
        self.assertIn("var appliedArtwork: Icon?", source)

    def test_expanded_pending_dedupes_but_failed_request_can_retry(self):
        source = EXPANDED.read_text(encoding="utf-8")
        worker = source.split("private fun applyTarget(", 1)[1].split("private fun restoreTarget(", 1)[0]
        self.assertIn("targetState.renderPending && targetState.token == token", worker)
        self.assertIn("!targetState.renderPending && targetState.customApplied", worker)
        self.assertIn("targetState.appliedToken == token", worker)
        self.assertIn("targetState.appliedArtwork === artwork", worker)
        self.assertIn("targetState.appliedArtwork = artwork", worker)
        self.assertIn("targetState.renderPending = false", worker)
        self.assertIn("var appliedArtwork: Drawable?", source)

    def test_preworker_returns_do_not_leave_pending_forever(self):
        notification = NOTIFICATION.read_text(encoding="utf-8")
        expanded = EXPANDED.read_text(encoding="utf-8")
        self.assertIn("val renderer = resolveRenderer(controller.javaClass.classLoader) ?: run {", notification)
        self.assertIn("val classLoader = binder.javaClass.classLoader ?: run {", expanded)
        self.assertIn("runCatching { executor.execute", notification)
        self.assertIn("runCatching { executor.execute", expanded)


if __name__ == "__main__":
    unittest.main()

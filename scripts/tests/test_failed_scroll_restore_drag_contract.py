"""User DRAGGING revokes a prior failed anchor even after its listener ends."""

import unittest
from pathlib import Path


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsScrollPresentationState.kt"
)


class FailedScrollRestoreDragContractTest(unittest.TestCase):
    def test_cancel_is_scoped_to_viewport_host_even_without_pending_listener(self):
        code = SOURCE.read_text(encoding="utf-8")
        method = code.split("fun cancelRestoreForUserDrag(host: Any): PendingRestore? {", 1)[1]
        method = method.split("fun clearPendingRestoreIf(", 1)[0]
        self.assertIn("viewportHost.get() !== host", method)
        self.assertIn("pendingRestore = null", method)
        self.assertIn("preservedTopSnapshotSongId = null", method)
        self.assertIn("snapshot = null", method)
        self.assertIn("snapshotSongId = null", method)
        self.assertNotIn("pendingRestore ?: return null", method)


if __name__ == "__main__":
    unittest.main()

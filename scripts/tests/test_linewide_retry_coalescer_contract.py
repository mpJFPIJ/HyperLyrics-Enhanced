"""A retry from native layout observation must share its holder's retry slot."""

import unittest
from pathlib import Path


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsSupplementPronunciationSupport.kt"
)


class LineWideRetryCoalescerContractTest(unittest.TestCase):
    def test_holder_binder_uses_exact_one_slot_scheduler(self):
        code = SOURCE.read_text(encoding="utf-8")
        bind = code.split("internal fun AppleLyricsSupplementHooks.bindLineWidePronunciation(", 1)[1]
        self.assertIn("lineWideLayoutRecheck.scheduleRetry(", bind)
        self.assertNotIn("root.postDelayed({", bind)

    def test_ticket_retired_on_new_native_binding_and_weakly_owns_view(self):
        code = SOURCE.read_text(encoding="utf-8")
        recheck = code.split("internal class AppleNativePronunciationLayoutRecheck(", 1)[1]
        recheck = recheck.split("internal fun AppleLyricsSupplementHooks.bindLineWidePronunciation(", 1)[0]
        self.assertIn("private val pendingRetries = java.util.WeakHashMap<View, RetryTicket>()", recheck)
        self.assertIn("pendingRetries.remove(root)", recheck)
        self.assertIn("root.removeCallbacks(", recheck)
        self.assertIn("WeakReference(root)", recheck)
        self.assertIn("AppleLineWideRetryCoalescingPolicy.ownsSlot(", recheck)
        self.assertIn("AppleLineWideRetryCoalescingPolicy.mergedAttempt(", recheck)
        self.assertIn("AppleLineWideRetryCoalescingPolicy.shouldPullDeadlineEarlier(", recheck)
        self.assertIn("SystemClock.uptimeMillis()", recheck)


if __name__ == "__main__":
    unittest.main()

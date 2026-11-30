"""Offline structural guard for J's cooldown-to-transient follow recovery path.

The Android policy's behavioral scenarios live in
AppleLyricsFollowRecoveryPolicyTest.kt; this guard also catches disconnected
production callback wiring when Android/Gradle cannot run locally.
"""

import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
MODELS = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/model/AppleLyricsBlurModels.kt"
HOOKS = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLyricsBlurHooks.kt"
ANDROID_TEST = ROOT / "app/src/test/java/io/github/proify/lyricon/amprovider/xposed/AppleLyricsFollowRecoveryPolicyTest.kt"


class NativeFollowCooldownTransientContractTest(unittest.TestCase):
    def test_expired_cooldown_renews_one_bounded_transient_window(self):
        source = MODELS.read_text(encoding="utf-8")
        self.assertIn("transientWindowStartMs: Long = notBeforeMs", source)
        self.assertIn("nowMs - pending.transientWindowStartMs > MAX_TRANSIENT_RECHECK_WINDOW_MS", source)
        self.assertIn("pending.transientWindowStartMs = maxOf(nowMs, pending.notBeforeMs)", source)
        self.assertIn("pending.transientRecheckCount = 0", source)
        self.assertRegex(source, r"if \(pending\.cooldownRecheckDelivered\) return")

    def test_cooldown_delivery_passes_real_elapsed_time_not_stale_scheduled_time(self):
        source = HOOKS.read_text(encoding="utf-8")
        callback = source.split("onCooldownRecheckDelivered(", 1)[1][:140]
        self.assertIn("pending, SystemClock.elapsedRealtime(),", callback)

    def test_android_test_composes_the_two_lifecycles(self):
        source = ANDROID_TEST.read_text(encoding="utf-8")
        self.assertIn("cooldownDeliveryRenewsTransientBudgetForOneOffscreenRow", source)
        self.assertIn("cooldownRenewalDoesNotCreateSecondDispatchOrResurrectRetiredOwner", source)


if __name__ == "__main__":
    unittest.main()

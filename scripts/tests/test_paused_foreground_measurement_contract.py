"""Foreground Exo measurements must outrank paused seek targets once sampled.

Android unit tests cover the actual seek/measurement transition table; these
guards ensure the callback uses the serialized clock gate and stores only a
selected real paused position, without extrapolating frozen elapsed time.
"""

import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
HOOKS = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/hooks/ApplePlaybackHooks.kt"
POLICY = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/hooks/ApplePausedPlaybackClockPolicy.kt"
TESTS = ROOT / "app/src/test/java/io/github/proify/lyricon/amprovider/xposed/hooks/ApplePausedPlaybackClockPolicyTest.kt"


class PausedForegroundMeasurementContractTest(unittest.TestCase):
    def test_foreground_paused_measurement_is_committed_under_generation_gate(self):
        code = HOOKS.read_text(encoding="utf-8")
        read = code.split("private fun readCurrentPositionMs(", 1)[1]
        read = read.split("private fun startSyncAction()", 1)[0]
        self.assertIn("clockEventGate.publishIfCurrent(", read)
        self.assertIn("ApplePausedPlaybackClockPolicy.shouldRememberPausedMeasurement(", read)
        self.assertIn("sampledWhilePaused = true", read)
        self.assertIn("source.player", read)
        self.assertIn("songAtReadStart", read)

    def test_unresolved_zero_seek_and_frozen_interpolation_have_policy_gates(self):
        source = POLICY.read_text(encoding="utf-8")
        self.assertIn("fun shouldRememberPausedMeasurement(", source)
        self.assertIn("newestFallbackIsZeroSeek", source)
        self.assertIn("fun interpolationAgeMs(", source)

    def test_android_regression_covers_clamped_and_zero_seek_sequences(self):
        tests = TESTS.read_text(encoding="utf-8")
        self.assertIn("pausedClampedMeasurementSurvivesLaterMissingAndZeroGetterSamples", tests)
        self.assertIn("unresolvedZeroSeekIsNotOverwrittenByLaggingPositiveGetter", tests)
        self.assertIn("pausedObservedSampleNeverCountsTimeSpentPausedAsAdvancingInterpolation", tests)


if __name__ == "__main__":
    unittest.main()

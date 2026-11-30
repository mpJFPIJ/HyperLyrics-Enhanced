"""Slow Exo reads must watch both playback metadata and visible lyrics IDs."""

import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
HOOKS = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/hooks/ApplePlaybackHooks.kt"
POLICY = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/hooks/ApplePlaybackSongIdentityPolicy.kt"
METADATA = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/metadata/ApplePlaybackMetadataCoordinator.kt"
ORCHESTRATOR = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/AppleOrchestratorLyricsPlaybackAssembly.kt"


class PlaybackDualIdentityContractTest(unittest.TestCase):
    def test_foreground_read_refuses_stale_dual_snapshot_without_permanent_alias_gate(self):
        source = HOOKS.read_text(encoding="utf-8")
        self.assertIn("fun currentLyricsPositionMs(): Long? =", source)
        read = source.split("private fun readCurrentPositionMs(", 1)[1]
        read = read.split("private fun startSyncAction()", 1)[0]
        self.assertIn("ApplePlaybackSongIdentityPolicy.sameObservedIdentity(", read)
        self.assertIn("ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(", read)
        self.assertNotIn("ApplePlaybackSongIdentityPolicy.mayPaintForeground(", read)

    def test_lyric_surfaces_use_foreground_getter_while_lifecycle_uses_physical_getter(self):
        source = HOOKS.read_text(encoding="utf-8")
        self.assertIn("fun currentPositionMs(): Long? = readCurrentPositionMs(", source)
        self.assertIn("fun currentLyricsPositionMs(): Long? = readCurrentPositionMs(", source)
        for relative in (
            "lyrics/AppleLyricsRecyclerUtils.kt",
            "lyrics/AppleLyricsSupplementNativeModelReflection.kt",
        ):
            target = ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed" / relative
            self.assertIn("playbackHooks().currentLyricsPositionMs()", target.read_text(encoding="utf-8"))
        self.assertIn("val position = currentPositionMs()?.coerceAtLeast(0L) ?: 0L", source)

    def test_seek_and_advancing_samples_use_playback_identity_and_dual_snapshot_guard(self):
        source = HOOKS.read_text(encoding="utf-8")
        self.assertGreaterEqual(source.count("ApplePlaybackSongIdentityPolicy.playbackSongId("), 3)
        self.assertGreaterEqual(source.count("ApplePlaybackSongIdentityPolicy.sameObservedIdentity("), 1)
        self.assertGreaterEqual(source.count("ApplePlaybackSongIdentityPolicy.samePhysicalIdentity("), 3)
        seek = source.split("installHook(seekMethod, after =", 1)[1].split("fun isPlaying()", 1)[0]
        self.assertIn("ApplePlaybackSongIdentityPolicy.samePhysicalIdentity(", seek)
        self.assertIn("ApplePlaybackSongIdentityPolicy.trustedPresentationWakeSongId(", seek)
        self.assertIn("remotePlayer?.seekTo(position)", seek)

    def test_metadata_and_identity_helpers_are_available_cross_thread(self):
        source = POLICY.read_text(encoding="utf-8")
        self.assertIn("fun samePhysicalIdentity(", source)
        self.assertIn("fun trustedPresentationWakeSongId(", source)
        self.assertIn("fun sameObservedIdentity(", source)
        metadata = METADATA.read_text(encoding="utf-8")
        self.assertIn("@Volatile private var currentMediaId", metadata)

    def test_posted_ui_wake_validates_current_queue_again(self):
        source = ORCHESTRATOR.read_text(encoding="utf-8")
        wake = source.split("onAcceptedSeek = { songId ->", 1)[1]
        wake = wake.split("queueItemMediaId =", 1)[0]
        self.assertIn("ApplePlaybackSongIdentityPolicy.mayDeliverPostedPresentationWake(", wake)


if __name__ == "__main__":
    unittest.main()

"""Offline guard for backup-aware online cache paths; Android behavior is checked by JVM tests."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2] / "app/src/main/java/com/juren233/hyperlyricsenhanced/online"


class OnlineCacheAtomicRecoveryWiringTest(unittest.TestCase):
    def test_canonical_lrc_lookup_accepts_legacy_atomic_backup(self):
        policy = (ROOT / "LrcCacheFilePolicy.kt").read_text(encoding="utf-8")
        self.assertIn("OnlineAtomicCacheFilePolicy.readableSource", policy)

    def test_recovery_uses_backup_as_readable_candidate_before_base(self):
        policy = (ROOT / "OnlineAtomicCacheFilePolicy.kt")
        self.assertTrue(policy.exists(), "online atomic cache candidate policy is missing")

    def test_failed_atomic_restore_uses_verified_backup_not_stale_base_stream(self):
        code = (ROOT / "OnlineAtomicCacheFilePolicy.kt").read_text(encoding="utf-8")
        self.assertIn("fun openRead(", code)
        self.assertIn("backup.isFile", code)
        self.assertIn("opened.close()", code)

        lrc = (ROOT / "LrcCacheManager.kt").read_text(encoding="utf-8")
        lunabeat = (ROOT / "source/lunabeat/LunaBeatTtmlRepository.kt").read_text(encoding="utf-8")
        self.assertIn("OnlineAtomicCacheFilePolicy.openRead(file)", lrc)
        self.assertIn("OnlineAtomicCacheFilePolicy.openRead(file)", lunabeat)
        self.assertIn("OnlineAtomicCacheFilePolicy.openRead(cacheFile)", lunabeat)

    def test_lrc_reader_recovers_backup_with_bounded_atomic_stream(self):
        code = (ROOT / "LrcCacheManager.kt").read_text(encoding="utf-8")
        self.assertIn("OnlineAtomicCacheFilePolicy::readableSource", code)
        self.assertIn("AtomicFile(file).openRead()", code)
        self.assertIn("OnlineBytePayloadLimit.read(", code)
        self.assertNotIn("file.inputStream()", code)

    def test_lrc_read_and_write_hold_the_same_lock(self):
        code = (ROOT / "LrcCacheManager.kt").read_text(encoding="utf-8")
        self.assertIn("private val cacheMutex = Mutex()", code)
        self.assertEqual(2, code.count("cacheMutex.withLock {"))

    def test_lunabeat_index_and_ttml_reads_recover_backup_and_reject_large_bytes(self):
        code = (ROOT / "source/lunabeat/LunaBeatTtmlRepository.kt").read_text(encoding="utf-8")
        self.assertIn("OnlineAtomicCacheFilePolicy.readableSource(file)", code)
        self.assertIn("OnlineAtomicCacheFilePolicy.readableSource(cacheFile)", code)
        self.assertIn("AtomicFile(file).openRead()", code)
        self.assertIn("AtomicFile(cacheFile).openRead()", code)
        self.assertGreaterEqual(code.count("OnlineBytePayloadLimit.read("), 2)
        self.assertNotIn("cacheFile.inputStream()", code)
        self.assertNotIn("file.inputStream()", code)

    def test_invalid_lunabeat_ttml_deletes_backup_and_partial_new_too(self):
        code = (ROOT / "source/lunabeat/LunaBeatTtmlRepository.kt").read_text(encoding="utf-8")
        self.assertIn("AtomicFile(cacheFile).delete()", code)
        self.assertNotIn("cacheFile.delete()", code)


if __name__ == "__main__":
    unittest.main()

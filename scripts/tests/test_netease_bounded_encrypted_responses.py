"""Netease encrypted API responses must be capped before AES decryption."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class NeteaseBoundedEncryptedResponsesTest(unittest.TestCase):
    def test_both_network_paths_use_bounded_stream_reads(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/ne/NeSource.kt").read_text(encoding="utf-8-sig")
        self.assertGreaterEqual(code.count("OnlineBytePayloadLimit.read("), 2)
        self.assertNotIn(".body()?.bytes()", code)

    def test_limit_reader_rejects_oversize_stream_before_full_allocation(self):
        helper = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/OnlineBytePayloadLimit.kt"
        source = helper.read_text(encoding="utf-8") if helper.exists() else ""
        self.assertIn("maxBytes - total + 1", source)
        self.assertIn("throw IOException(", source)


if __name__ == "__main__":
    unittest.main()

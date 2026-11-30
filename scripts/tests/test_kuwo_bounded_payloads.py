"""Kuwo LRCX raw download and zlib expansion must be bounded."""

from pathlib import Path
import unittest


DIR = Path(__file__).resolve().parents[2] / (
    "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/kuwo"
)


class KuwoBoundedPayloadsTest(unittest.TestCase):
    def test_network_and_inflated_payloads_use_limits_before_readbytes(self):
        code = (DIR / "KuwoSource.kt").read_text(encoding="utf-8")
        self.assertGreaterEqual(code.count("KuwoPayloadReadLimit.read("), 2)
        self.assertNotIn("it.readBytes()", code)
        helper = DIR / "KuwoPayloadReadLimit.kt"
        source = helper.read_text(encoding="utf-8") if helper.exists() else ""
        self.assertIn("maxBytes - total + 1", source)
        self.assertIn("throw IOException(", source)


if __name__ == "__main__":
    unittest.main()

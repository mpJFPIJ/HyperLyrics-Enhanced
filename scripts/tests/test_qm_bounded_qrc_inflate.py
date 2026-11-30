"""QQ Music QRC input and decompression must be bounded and make progress."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2] / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/utils"


class QmBoundedQrcInflateTest(unittest.TestCase):
    def test_decryption_caps_hex_before_allocating(self):
        source = (ROOT / "CryptoUtils.kt").read_text(encoding="utf-8-sig")
        self.assertIn("rawHexString.length > MAX_QRC_HEX_CHARS", source)
        self.assertIn("QmInflateLimit.decode(", source)

    def test_inflate_rejects_unfinished_or_oversized_output(self):
        helper = ROOT / "QmInflateLimit.kt"
        code = helper.read_text(encoding="utf-8") if helper.exists() else ""
        self.assertIn("maxBytes - count", code)
        self.assertIn("inflater.needsInput()", code)
        self.assertIn("throw DataFormatException(", code)


if __name__ == "__main__":
    unittest.main()

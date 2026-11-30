"""QQ Music typed Retrofit responses must be bounded before converter parsing."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2] / "app/src/main/java/com/juren233/hyperlyricsenhanced/online"


class QmBoundedRetrofitResponseTest(unittest.TestCase):
    def test_qm_interceptor_replaces_unbounded_body_with_limited_one(self):
        source = (ROOT / "LyricApiProvider.kt").read_text(encoding="utf-8-sig")
        self.assertIn("QmResponseLimit.limit(", source)

    def test_limit_reads_stream_before_replacing_body(self):
        source = ROOT / "source/qm/QmResponseLimit.kt"
        code = source.read_text(encoding="utf-8") if source.exists() else ""
        self.assertIn("OnlineBytePayloadLimit.read(", code)
        self.assertIn(".toResponseBody(", code)


if __name__ == "__main__":
    unittest.main()

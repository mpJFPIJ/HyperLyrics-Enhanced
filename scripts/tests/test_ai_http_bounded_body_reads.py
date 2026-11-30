"""Provider-controlled HTTP response bodies are never fully read before capping."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
DIR = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/aitrans"


class AiHttpBoundedBodyReadsTest(unittest.TestCase):
    def test_primary_nonstreaming_response_is_strictly_bounded(self):
        code = (DIR / "OpenAiTranslationClient.kt").read_text(encoding="utf-8")
        self.assertIn("BoundedHttpBodyReader.readBounded(", code)
        self.assertIn("MAX_NONSTREAM_HTTP_BODY_CHARS", code)
        self.assertIn("BoundedHttpBodyReader.readPrefix(", code)
        self.assertNotIn("it.readText().take(8_192)", code)

    def test_other_provider_body_limits_apply_during_streaming_not_after_readtext(self):
        for filename in (
            "GroqMultiModelClient.kt", "GeminiWebReferenceClient.kt",
            "PrimaryPronunciationClient.kt",
        ):
            with self.subTest(filename=filename):
                code = (DIR / filename).read_text(encoding="utf-8")
                self.assertIn("BoundedHttpBodyReader.readPrefix(", code)
                self.assertNotIn("readText().take(", code)

    def test_sse_lines_and_aggregate_event_have_preparse_limits(self):
        code = (DIR / "OpenAiStreamResponseParser.kt").read_text(encoding="utf-8")
        self.assertIn("BoundedHttpBodyReader.readLineBounded(", code)
        self.assertIn("MAX_EVENT_CHARS", code)
        self.assertIn("sse_event_too_large", code)
        self.assertNotIn("val line = reader.readLine()", code)


if __name__ == "__main__":
    unittest.main()

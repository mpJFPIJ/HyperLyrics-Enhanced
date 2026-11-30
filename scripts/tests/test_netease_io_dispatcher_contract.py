"""Blocking Retrofit execute must not occupy the coroutine CPU dispatcher."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class NeteaseIoDispatcherContractTest(unittest.TestCase):
    def test_blocking_request_uses_io_dispatcher(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/ne/NeSource.kt").read_text(encoding="utf-8-sig")
        request = code.split("private suspend fun doRequest(", 1)[1].split("override suspend fun search(", 1)[0]
        self.assertIn("withContext(Dispatchers.IO)", request)
        self.assertNotIn("withContext(Dispatchers.Default)", request)


if __name__ == "__main__":
    unittest.main()

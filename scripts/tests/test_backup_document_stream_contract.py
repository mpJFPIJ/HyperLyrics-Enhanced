"""SAF backup UI must not accept null writes or unbounded imported documents."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
MANAGER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/utils/BackupRestoreManager.kt"
IO = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/utils/BackupPayloadIo.kt"


class BackupDocumentStreamContractTest(unittest.TestCase):
    def test_null_output_stream_is_reported_as_failure(self):
        code = MANAGER.read_text(encoding="utf-8")
        self.assertIn('openOutputStream(uri) ?: throw IOException(', code)

    def test_imported_backup_document_is_bounded_before_json_parse(self):
        code = MANAGER.read_text(encoding="utf-8")
        self.assertIn("BackupPayloadIo.readUtf8(it)", code)
        self.assertNotIn("it.bufferedReader(Charsets.UTF_8).readText()", code)
        helper = IO.read_text(encoding="utf-8") if IO.exists() else ""
        self.assertIn("MAX_BACKUP_BYTES", helper)
        self.assertIn("throw IOException(", helper)


if __name__ == "__main__":
    unittest.main()

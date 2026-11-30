"""Root helper should never use an untrusted package substring as a shell kill pattern."""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class RootProcessTargetingAndTimeoutTest(unittest.TestCase):
    def test_legacy_kill_wrapper_uses_validated_package_force_stop(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/utils/ShellUtils.kt").read_text(encoding="utf-8")
        method = code.split("suspend fun killAppProcess(", 1)[1].split("suspend fun execRootScriptSilent(", 1)[0]
        self.assertIn("PACKAGE_NAME_PATTERN.matches(packageName)", method)
        self.assertIn("killAppProcesses(listOf(packageName))", method)
        self.assertNotIn("pgrep -f", method)

    def test_root_shell_wait_is_bounded(self):
        code = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/utils/ShellUtils.kt").read_text(encoding="utf-8")
        method = code.split("suspend fun execRootScriptSilent(", 1)[1]
        self.assertIn("waitFor(ROOT_SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)", method)
        self.assertIn("process.destroyForcibly()", method)
        self.assertNotIn("process.waitFor()", method)


if __name__ == "__main__":
    unittest.main()

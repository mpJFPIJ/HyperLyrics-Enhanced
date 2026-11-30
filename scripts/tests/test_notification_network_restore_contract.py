"""A canceled focus-notification task must still restore networking safely."""

import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
PRESENTER = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/NotificationPresenter.kt"
TRANSACTION = ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/service/NotificationFocusNetworkingTransaction.kt"


class NotificationNetworkRestoreContractTest(unittest.TestCase):
    def test_transaction_restores_under_non_cancellable_finally_while_holding_global_mutex(self):
        source = TRANSACTION.read_text(encoding="utf-8")
        self.assertIn("private val mutex = Mutex()", source)
        self.assertIn("mutex.lock()", source)
        self.assertIn("currentCoroutineContext().ensureActive()", source)
        self.assertIn("withContext(NonCancellable)", source)
        self.assertIn("setNetworkingEnabled(true)", source)
        self.assertIn("mutex.unlock()", source)
        self.assertLess(source.index("setNetworkingEnabled(true)"), source.index("mutex.unlock()"))

    def test_presenter_uses_transaction_and_cancels_without_unowned_restoration_job(self):
        source = PRESENTER.read_text(encoding="utf-8")
        self.assertIn("NotificationFocusNetworkingTransaction.run(", source)
        self.assertNotIn("networkCutSeq", source)
        clear = source.split("fun clearNotifications() {", 1)[1]
        clear = clear.split("fun refreshClassicAodSongInfo()", 1)[0]
        self.assertIn("networkCutJob?.cancel()", clear)
        self.assertNotIn("scope.launch(", clear)
        unregister = source.split("fun unregister() {", 1)[1]
        unregister = unregister.split("fun updateState(", 1)[0]
        self.assertIn("networkCutJob?.cancel()", unregister)


if __name__ == "__main__":
    unittest.main()

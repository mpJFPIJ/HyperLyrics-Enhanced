"""Guard A–D layout-recheck listeners against weak-map key retention.

Authored for the deferred final A–K gate. A runtime weak-reference/GC
regression would additionally require a real Android View lifecycle.
"""

import unittest
from pathlib import Path


SOURCE = (
    Path(__file__).resolve().parents[2]
    / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/"
    "AppleLyricsSupplementPronunciationSupport.kt"
)


class NativeLayoutListenerWeakOwnerContractTest(unittest.TestCase):
    def test_subscribed_listener_cannot_capture_binding_context_or_holder(self):
        source = SOURCE.read_text(encoding="utf-8")
        section = source.split("internal class AppleNativePronunciationLayoutRecheck(", 1)[1]
        section = section.split("/** Bind only after Apple finished", 1)[0]
        self.assertIn("java.util.WeakHashMap<View, Subscription>()", section)
        self.assertIn("val holderRef = context.holder?.let { WeakReference(it) }", section)
        before, listener = section.split("val listener = View.OnLayoutChangeListener", 1)
        self.assertIn("val presentationRevision = context.presentationRevision", before)
        self.assertIn("presentationRevision = presentationRevision", listener)
        self.assertNotIn("context.", listener)
        self.assertNotIn("root.", listener)


if __name__ == "__main__":
    unittest.main()

package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleNativeWordOpacityBufferTest {
    @Test fun perWordNativeAlphaRequiresExactVisibleWordCorrespondence() {
        val raw = listOf("愛", "の", "花", "見")
            .map { AppleTimedSourceWord(it, 100L, 200L) }
        assertTrue(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            raw, listOf("愛", "の", "花", "見"), displayTransformed = false,
        ))
        // The source text as a whole is still identical, but flattened host
        // views do not correspond to the original native timing vector.
        assertFalse(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            raw, listOf("愛の", "花見"), displayTransformed = false,
        ))
        assertFalse(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            raw, listOf("愛の", "", "花", "見"), displayTransformed = false,
        ))
        assertFalse(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            raw, listOf("愛", "花", "の", "見"), displayTransformed = false,
        ))
        assertFalse(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            raw, listOf("愛", "の", "花", "見"), displayTransformed = true,
        ))
        assertFalse(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            emptyList(), emptyList(), displayTransformed = false,
        ))
    }

    @Test fun matchedPunctuationSlotsPreserveOpacityIndexOfRealJapaneseWords() {
        val native = listOf("かな", "!", "かな").map { AppleTimedSourceWord(it, 100L, 200L) }
        assertTrue(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            native, listOf("かな", "!", "かな"), false,
        ))
        assertFalse(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            native, listOf("かな", "?", "かな"), false,
        ))
        assertFalse(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            native, listOf("かな", "", "かな"), false,
        ))
        assertFalse(AppleNativeWordOpacityOwnershipPolicy.hasExactWordOrder(
            listOf(AppleTimedSourceWord("!", 0L, 100L)), listOf("!"), false,
        ))
    }

    @Test fun `one detached Japanese word keeps its index and uses the observed fallback`() {
        val opacity = AppleNativeWordOpacityBuffer()
        opacity.reset(3)
        opacity.setKnown(0, 0.4f)
        opacity.markUnknown(1) // The host removed only the middle native word.
        opacity.setKnown(2, 0.75f)

        assertEquals(0.75f, opacity.maxOrDefault(), 0f)
        assertEquals(0.4f, opacity.atOrDefault(0), 0f)
        assertEquals(0.75f, opacity.atOrDefault(1), 0f)
        assertEquals(0.75f, opacity.atOrDefault(2), 0f)
        assertEquals(0.75f, opacity.atOrDefault(50), 0f)
    }

    @Test fun `reused holder clears stale alpha and observed maximum between frames`() {
        val opacity = AppleNativeWordOpacityBuffer()
        opacity.reset(3)
        opacity.setKnown(0, 0.9f)
        opacity.setKnown(1, 0.7f)
        opacity.setKnown(2, 0.4f)
        assertEquals(0.9f, opacity.maxOrDefault(), 0f)

        // The next binding has fewer words and a different per-word fade.
        opacity.reset(2)
        opacity.markUnknown(0)
        opacity.setKnown(1, 0.3f)
        assertEquals(0.3f, opacity.maxOrDefault(), 0f)
        assertEquals(0.3f, opacity.atOrDefault(0), 0f)
        assertEquals(0.3f, opacity.atOrDefault(1), 0f)
        assertEquals(0.3f, opacity.atOrDefault(2), 0f)

        opacity.reset(0)
        assertEquals(1f, opacity.maxOrDefault(), 0f)
        assertEquals(1f, opacity.atOrDefault(0), 0f)
    }

    @Test fun `all unmeasured words retain original neutral fallback`() {
        val opacity = AppleNativeWordOpacityBuffer()
        opacity.reset(2)
        opacity.markUnknown(0)
        opacity.markUnknown(1)
        assertEquals(1f, opacity.maxOrDefault(), 0f)
        assertEquals(1f, opacity.atOrDefault(-1), 0f)
    }
}

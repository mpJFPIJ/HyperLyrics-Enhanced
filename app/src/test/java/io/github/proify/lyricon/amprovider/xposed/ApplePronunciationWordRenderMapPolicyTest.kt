package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplePronunciationWordRenderMapPolicyTest {
    private val obore = ApplePronunciationWordKey(41, 60_000, 60_400)
    private val shinisou = ApplePronunciationWordKey(42, 60_400, 61_100)

    @Test fun `IRIS OUT native word keys retain distinct phonetic owners`() {
        val mapped = ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, shinisou),
            contentWords = listOf(obore, shinisou),
            segments = listOf("오보레", "시니소"),
        )
        assertEquals("오보레", mapped?.get(obore))
        assertEquals("시니소", mapped?.get(shinisou))
        assertEquals(2, mapped?.size)
    }

    @Test fun `two different native cells with same identity must not overwrite the first sound`() {
        // The old LinkedHashMap keyed by (id, begin, end) overwrote the
        // earlier cell with the later one's reading without reporting it.
        assertFalse(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, obore),
        ))
        assertNull(ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, obore),
            contentWords = listOf(obore, obore),
            segments = listOf("오보레", "시니소"),
        ))
    }

    @Test fun `partial native vector snapshots never prove complete word ownership`() {
        // nativeVectorItems() may skip a failed JavaCPP index read; even a
        // unique returned subset cannot certify every original source cell.
        assertFalse(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, shinisou), expectedWordCount = 3,
        ))
        assertNull(ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, shinisou),
            contentWords = listOf(obore, shinisou),
            segments = listOf("오보레", "시니소"),
            expectedWordCount = 3,
        ))
        assertFalse(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, shinisou), expectedWordCount = 257,
        ))
    }

    @Test fun `a missing source word key cannot silently expose Japanese in a reading cell`() {
        assertFalse(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, null),
        ))
        assertNull(ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, null),
            contentWords = listOf(obore, null),
            segments = listOf("오보레", "시니소"),
        ))
    }

    @Test fun `late collision may show a full line only if every native pronunciation cell can be hidden`() {
        // Even though two cells share a key, one zero-width override can
        // silence BOTH during the original word-render call.
        assertEquals(
            mapOf(obore to "\u200B"),
            ApplePronunciationWordRenderMapPolicy.silentFallback(
                allWords = listOf(obore, obore), expectedWordCount = 2,
            ),
        )
        assertNull(ApplePronunciationWordRenderMapPolicy.silentFallback(
            allWords = listOf(obore, null), expectedWordCount = 2,
        ))
        assertNull(ApplePronunciationWordRenderMapPolicy.silentFallback(
            allWords = listOf(obore), expectedWordCount = 2,
        ))
        assertNull(ApplePronunciationWordRenderMapPolicy.silentFallback(
            allWords = listOf(obore), expectedWordCount = 257,
        ))
    }

    @Test fun `whitespace and punctuation keys must also be unique across the native vector`() {
        val whitespace = ApplePronunciationWordKey(43, 60_390, 60_400)
        val mapped = ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, whitespace, shinisou),
            contentWords = listOf(obore, shinisou),
            segments = listOf("오보레", "시니소"),
        )
        assertEquals("", mapped?.get(whitespace))
        assertEquals("오보레", mapped?.get(obore))
        assertEquals("시니소", mapped?.get(shinisou))
        assertNull(ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, obore, shinisou),
            contentWords = listOf(obore, shinisou),
            segments = listOf("오보레", "시니소"),
        ))
    }

    @Test fun `proven blank separators may share keys without losing a real word clock`() {
        val whitespace = ApplePronunciationWordKey(0, 0, 0)
        assertTrue(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, whitespace, whitespace, shinisou),
            blankWhitespaceIndices = setOf(1, 2),
        ))
        assertEquals(
            listOf("오보레", "", "시니소"),
            ApplePronunciationWordRenderMapPolicy.build(
                allWords = listOf(obore, whitespace, whitespace, shinisou),
                contentWords = listOf(obore, shinisou),
                segments = listOf("오보레", "시니소"),
                blankWhitespaceIndices = setOf(1, 2),
            )?.values?.toList(),
        )
        // A misplaced 'whitespace' flag is not permission to suppress a real
        // Japanese source word. Only a verified blank can be exempted.
        assertFalse(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, whitespace, whitespace, shinisou),
            blankWhitespaceIndices = setOf(1),
        ))
        assertFalse(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, obore, shinisou), blankWhitespaceIndices = setOf(1),
        ))
        assertFalse(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, whitespace, null, shinisou),
            blankWhitespaceIndices = setOf(1, 2),
        ))
    }

    @Test fun `render plan cannot assign sounds to missing or repeated content cells`() {
        assertNull(ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, shinisou),
            contentWords = listOf(obore, obore),
            segments = listOf("오보레", "시니소"),
        ))
        assertNull(ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, shinisou),
            contentWords = listOf(obore),
            segments = listOf("오보레", "시니소"),
        ))
        assertNull(ApplePronunciationWordRenderMapPolicy.build(
            allWords = listOf(obore, shinisou),
            contentWords = listOf(obore, ApplePronunciationWordKey(55, 61_100, 61_500)),
            segments = listOf("오보레", "시니소"),
        ))
    }

    @Test fun `same playback times with different real word ids remain independent`() {
        val sameClockDifferentCell = obore.copy(wordId = 44)
        assertTrue(ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
            listOf(obore, sameClockDifferentCell),
        ))
        assertEquals(listOf("오보레", "시니소"),
            ApplePronunciationWordRenderMapPolicy.build(
                allWords = listOf(obore, sameClockDifferentCell),
                contentWords = listOf(obore, sameClockDifferentCell),
                segments = listOf("오보레", "시니소"),
            )?.values?.toList())
    }

    @Test fun `late render failure cannot revive reading from a stale song or revision`() {
        val payload = AppleLineWidePronunciationPayload(
            songId = "song-a", lineKey = "60:61", sourceText = "溺れ死にそう",
            pronunciation = "오보레 시니소", revision = 71L,
        )
        val holder = Any()
        val adapter = Any()
        val binding = AppleLyricsBindingDiagnosticContext(
            songId = "song-a", adapterClass = "AppleAdapter", adapterIdentity = 1,
            methodName = "onBind/2", holder = holder, position = 12,
            translationEnabled = null, pronunciationEnabled = true,
            adapterInstance = adapter, presentationRevision = 71L,
        )
        val plan = ApplePronunciationRenderPlan(
            pronunciation = "오보레 시니소", lateLineWideFallback = payload,
            lateFallbackOwner = ApplePronunciationRenderOwner.fromBinding(binding),
        )
        assertEquals(payload, ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-a", revision = 71L, binding = binding,
            sourcePriority = 0, hangulVisible = true,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-b", revision = 71L, binding = binding,
            sourcePriority = 0, hangulVisible = true,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-a", revision = 72L, binding = binding,
            sourcePriority = 0, hangulVisible = true,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-a", revision = 71L,
            binding = binding.copy(holder = Any()), sourcePriority = 0, hangulVisible = true,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-a", revision = 71L,
            binding = binding.copy(adapterInstance = Any()),
            sourcePriority = 0, hangulVisible = true,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-a", revision = 71L,
            binding = binding.copy(position = 13), sourcePriority = 0, hangulVisible = true,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-a", revision = 71L,
            binding = binding.copy(), sourcePriority = 0, hangulVisible = true,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-a", revision = 71L,
            binding = binding, sourcePriority = 1, hangulVisible = true,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            plan, songId = "song-a", revision = 71L,
            binding = binding, sourcePriority = 0, hangulVisible = false,
        ))
        assertNull(ApplePronunciationRenderFailurePolicy.currentFallback(
            ApplePronunciationRenderPlan("legacy romaji"), songId = "song-a", revision = 71L,
            binding = binding, sourcePriority = 0, hangulVisible = true,
        ))
    }

    @Test fun `populated but unmappable Hangul vector needs fallback while early probes may retry`() {
        assertTrue(ApplePronunciationRenderFailurePolicy.hasUnmappablePopulatedVector(
            pronunciation = "오보레시니소", reportedWords = 2, enumeratedWords = 2,
            nativeTexts = listOf("溺れ", "死にそう"),
        ))
        assertFalse(ApplePronunciationRenderFailurePolicy.hasUnmappablePopulatedVector(
            pronunciation = "오보레시니소", reportedWords = 2, enumeratedWords = 0,
            nativeTexts = emptyList(),
        ))
        assertFalse(ApplePronunciationRenderFailurePolicy.hasUnmappablePopulatedVector(
            pronunciation = "오보레시니소", reportedWords = 2, enumeratedWords = 2,
            nativeTexts = listOf("溺れ", ""),
        ))
        assertFalse(ApplePronunciationRenderFailurePolicy.hasUnmappablePopulatedVector(
            pronunciation = "오보레시니소", reportedWords = 3, enumeratedWords = 2,
            nativeTexts = listOf("溺れ", "死にそう"),
        ))
        assertFalse(ApplePronunciationRenderFailurePolicy.hasUnmappablePopulatedVector(
            pronunciation = "obore shinisou", reportedWords = 2, enumeratedWords = 2,
            nativeTexts = listOf("溺れ", "死にそう"),
        ))
    }
}

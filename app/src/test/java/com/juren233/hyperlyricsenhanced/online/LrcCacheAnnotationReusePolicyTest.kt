package com.juren233.hyperlyricsenhanced.online

import com.juren233.hyperlyricsenhanced.lyric.LrcLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LrcCacheAnnotationReusePolicyTest {
    @Test fun `identical original text and timestamp can safely reuse old translation and pronunciation`() {
        val fetched = listOf(LrcLine(1_234L, "春の風"), LrcLine(2_234L, "君の声"))
        val legacy = listOf(
            LrcLine(1_234L, "春の風", "봄바람", "하루노 카제"),
            LrcLine(2_234L, "君の声", "너의 목소리", "키미노 코에"),
        )
        val result = LrcCacheAnnotationReusePolicy.enrich(fetched, legacy)
        assertEquals(legacy, result)
    }

    @Test fun `fresh translation and pronunciation win over legacy values`() {
        val fetched = listOf(LrcLine(10L, "原文", "새 번역", ""))
        val legacy = listOf(LrcLine(10L, "原文", "옛 번역", "발음"))
        assertEquals(
            listOf(LrcLine(10L, "原文", "새 번역", "발음")),
            LrcCacheAnnotationReusePolicy.enrich(fetched, legacy),
        )
    }

    @Test fun `even one lyric text or millisecond mismatch prevents any cross-variant reuse`() {
        val fresh = listOf(LrcLine(10L, "first"), LrcLine(20L, "second"))
        val mismatchedText = listOf(LrcLine(10L, "first", "first meaning"), LrcLine(20L, "different", "wrong"))
        val mismatchedTime = listOf(LrcLine(10L, "first", "first meaning"), LrcLine(21L, "second", "wrong"))
        val reordered = mismatchedText.reversed()
        assertSame(fresh, LrcCacheAnnotationReusePolicy.enrich(fresh, mismatchedText))
        assertSame(fresh, LrcCacheAnnotationReusePolicy.enrich(fresh, mismatchedTime))
        assertSame(fresh, LrcCacheAnnotationReusePolicy.enrich(fresh, reordered))
        assertSame(fresh, LrcCacheAnnotationReusePolicy.enrich(fresh, mismatchedText.take(1)))
        assertSame(fresh, LrcCacheAnnotationReusePolicy.enrich(fresh, null))
    }

    @Test fun `empty annotation is not invented and no entries means no reuse`() {
        val fetched = listOf(LrcLine(3L, "test"))
        val legacy = listOf(LrcLine(3L, "test", " ", null))
        assertEquals(fetched, LrcCacheAnnotationReusePolicy.enrich(fetched, legacy))
        assertSame(emptyList<LrcLine>(), LrcCacheAnnotationReusePolicy.enrich(emptyList(), legacy))
    }
}

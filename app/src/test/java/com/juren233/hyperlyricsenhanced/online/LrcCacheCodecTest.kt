package com.juren233.hyperlyricsenhanced.online

import com.juren233.hyperlyricsenhanced.lyric.LrcLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcCacheCodecTest {
    @Test fun `round trip keeps original meaning reading milliseconds and input order`() {
        val original = listOf(
            LrcLine(
                startTimeMs = 1_234L,
                content = "[verse]\nJapanese 日本語",
                translation = "한국어 번역\n두 번째 줄",
                romanization = "발음 예시",
            ),
            LrcLine(1_234L, "동일 시각의 다른 행", null, null),
            LrcLine(2_567L, "마지막 행", "번역", "읽기"),
        )
        val encoded = LrcCacheCodec.encode(original)

        assertTrue(encoded.startsWith("HLE_LRC_CACHE_V2\n"))
        assertEquals(original, LrcCacheCodec.decode(encoded))
    }

    @Test fun `legacy plain lrc remains readable with its original timestamps`() {
        val legacy = "[00:01.23]첫 줄\n[00:02]둘째 줄\n"
        assertEquals(
            listOf(LrcLine(1_230L, "첫 줄"), LrcLine(2_000L, "둘째 줄")),
            LrcCacheCodec.decode(legacy),
        )
    }

    @Test fun `truncated versioned payload is rejected rather than read as empty lyrics`() {
        val encoded = LrcCacheCodec.encode(listOf(LrcLine(7L, "제목", "뜻", "발음")))
        assertNull(LrcCacheCodec.decode(encoded.dropLast(5)))
    }

    @Test fun `unknown versioned fields are ignored while song fields are preserved`() {
        val encoded = """HLE_LRC_CACHE_V2
            |[{"startTimeMs":800,"content":"원문","translation":"번역","romanization":"발음","extra":1}]
        """.trimMargin()
        assertEquals(
            listOf(LrcLine(800L, "원문", "번역", "발음")),
            LrcCacheCodec.decode(encoded.trim()),
        )
    }

    @Test fun `unknown and line ending damaged cache versions cannot masquerade as plain lrc`() {
        assertNull(LrcCacheCodec.decode("HLE_LRC_CACHE_V3\n[00:03.00]wrong song"))
        assertNull(LrcCacheCodec.decode("HLE_LRC_CACHE_V2\r\n[00:03.00]wrong song"))
    }
}

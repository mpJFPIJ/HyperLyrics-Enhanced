package com.juren233.hyperlyricsenhanced.online.utils

import com.juren233.hyperlyricsenhanced.online.model.LyricsLine
import com.juren233.hyperlyricsenhanced.online.model.LyricsWord
import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserUtilsTest {
    @Test
    fun `parses netease colon centisecond timestamps`() {
        val parsed = LrcParserUtils.parseLrc(
            "[00:27:76]瞳映る　静かな世界　なにを見てたんだろう\n" +
                "[00:39:15]優しい思い出　ふさいだ鍵穴"
        )

        assertEquals(2, parsed.size)
        assertEquals(27_760L, parsed[0].start)
        assertEquals("瞳映る　静かな世界　なにを見てたんだろう", parsed[0].words.single().text)
        assertEquals(39_150L, parsed[1].start)
    }

    @Test
    fun `keeps parsing dot millisecond timestamps`() {
        val parsed = LrcParserUtils.parseLrc(
            "[00:27.760]瞳映る\n" +
                "[00:39.15]優しい"
        )

        assertEquals(2, parsed.size)
        assertEquals(27_760L, parsed[0].start)
        assertEquals(39_150L, parsed[1].start)
    }

    @Test
    fun `matches translation to the nearest original timestamp instead of the next window entry`() {
        val original = listOf(
            line(47_780L, "Eating halal"),
            line(49_490L, "Told that I am sorry"),
            line(51_250L, "Bout my coins like Mario")
        )
        val translations = listOf(
            line(47_380L, "开着兰博基尼"),
            line(49_260L, "告诉那个人我很抱歉"),
            line(50_930L, "我的硬币像 Mario 一样")
        )

        val merged = LrcParserUtils.lyricsMerge(original, translations)

        assertEquals(
            listOf("开着兰博基尼", "告诉那个人我很抱歉", "我的硬币像 Mario 一样"),
            merged?.map { lyricLine -> lyricLine.words.joinToString("") { it.text } }
        )
    }

    @Test
    fun `exact translation is reserved for later source before approximate first match`() {
        val original = listOf(line(1_000L, "First"), line(1_800L, "Second"))
        val translations = listOf(line(1_800L, "Exact second"))

        assertEquals(
            listOf("", "Exact second"),
            LrcParserUtils.lyricsMerge(original, translations)
                ?.map { row -> row.words.single().text },
        )
        // An exact romanization-like candidate at the earlier row still wins
        // while the later row may consume the remaining nearby candidate.
        assertEquals(
            listOf("First", "Second"),
            LrcParserUtils.lyricsMerge(
                original,
                listOf(line(1_000L, "First"), line(1_780L, "Second")),
            )?.map { row -> row.words.single().text },
        )
    }

    @Test
    fun `globally closest approximate source wins even when listed later`() {
        val originals = listOf(line(1_000L, "First"), line(1_800L, "Second"))
        assertEquals(
            listOf("", "Near second"),
            LrcParserUtils.lyricsMerge(originals, listOf(line(1_790L, "Near second")))
                ?.map { it.words.single().text },
        )
    }

    @Test
    fun `dense same time annotations are matched without quadratic candidate storage`() {
        val original = (0 until 3_000).map { index -> line(1_000L, "source $index") }
        val trans = (0 until 3_000).map { index -> line(1_010L, "translation $index") }
        val merged = requireNotNull(LrcParserUtils.lyricsMerge(original, trans))
        assertEquals(3_000, merged.size)
        assertEquals(3_000, merged.count { it.words.single().text.isNotEmpty() })
    }

    private fun line(start: Long, text: String) = LyricsLine(
        start = start,
        end = start + 1_000L,
        words = listOf(LyricsWord(start, start + 1_000L, text))
    )
}

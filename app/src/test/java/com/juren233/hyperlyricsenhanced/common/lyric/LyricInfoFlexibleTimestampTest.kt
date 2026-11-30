package com.juren233.hyperlyricsenhanced.common.lyric

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LyricInfoFlexibleTimestampTest {
    @Test fun `lyricInfo plain LRC accepts whole seconds and short fraction`() {
        val payload = JSONObject().put("format", "lrc")
            .put("lyric", "[00:01]hello\n[00:02.1]world\n[00:03:12]next")
            .toString()
        val song = LyricInfoParser.parse(payload, "Title", "Artist")
        assertNotNull(song)
        assertEquals(listOf(1_000L, 2_100L, 3_120L), song!!.lyrics!!.map { it.begin })
    }

    @Test fun `translation grouping uses the same optional fraction semantics`() {
        val payload = JSONObject().put("format", "lrc")
            .put("translation", "lrc")
            .put("lyric", "[00:01]Hello\n[00:01]안녕\n[00:02.1]World\n[00:02.1]세계")
            .toString()
        val song = LyricInfoParser.parse(payload, "Title", "Artist")
        assertNotNull(song)
        assertEquals(listOf("안녕", "세계"), song!!.lyrics!!.map { it.translation })
    }
}

package com.juren233.hyperlyricsenhanced.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LrcCacheFilePolicyTest {
    @Test fun `same title and artist always select same replaceable cache file`() {
        val first = LrcCacheFilePolicy.fileName("Example", "Singer")
        val second = LrcCacheFilePolicy.fileName("Example", "Singer")
        assertEquals("Singer - Example.lrc", first)
        assertEquals(first, second)
        assertFalse(second.contains("(2)"))
    }

    @Test fun `untrusted metadata cannot turn lyric cache name into a path`() {
        val name = LrcCacheFilePolicy.fileName("../../track:one", "a\\b")
        assertFalse(name.contains('/'))
        assertFalse(name.contains('\\'))
        assertFalse(name.contains(':'))
    }

    @Test fun `distinct song titles cannot collide after forbidden path characters are replaced`() {
        val withSlash = LrcCacheFilePolicy.fileName("A/B", "Singer")
        val withUnderscore = LrcCacheFilePolicy.fileName("A_B", "Singer")
        assertNotEquals(withSlash, withUnderscore)
        assertTrue(withSlash.endsWith(".lrc"))
        assertTrue(withUnderscore.startsWith("hle_"))
    }

    @Test fun `delimiter inside either song identity component cannot alias`() {
        assertNotEquals(
            LrcCacheFilePolicy.fileName("C", "A - B"),
            LrcCacheFilePolicy.fileName("B - C", "A"),
        )
    }

    @Test fun `different sanitized artists do not overwrite each other`() {
        assertNotEquals(
            LrcCacheFilePolicy.fileName("Song", "One:Two"),
            LrcCacheFilePolicy.fileName("Song", "One_Two"),
        )
    }

    @Test fun `long unicode titles stay below filesystem byte limit and remain distinct`() {
        val first = LrcCacheFilePolicy.fileName("歌".repeat(120) + "一", "Singer")
        val second = LrcCacheFilePolicy.fileName("歌".repeat(120) + "二", "Singer")
        assertNotEquals(first, second)
        assertTrue(first.toByteArray(Charsets.UTF_8).size <= 240)
        assertFalse(first.contains('/'))
        assertTrue(first.endsWith(".lrc"))
    }

    @Test fun `numbered title is never mistaken for old numbered duplicate cache`() {
        val dir = Files.createTempDirectory("lyrics-numbered-test").toFile()
        try {
            val otherSong = File(dir, "Singer - Song (2).lrc")
            otherSong.writeText("another song")
            assertNull(LrcCacheFilePolicy.findExistingFile(dir, "Song", "Singer"))
            assertEquals(otherSong, LrcCacheFilePolicy.findExistingFile(dir, "Song (2)", "Singer"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `old sanitized path cannot impersonate literal underscore song`() {
        val dir = Files.createTempDirectory("lyrics-alias-test").toFile()
        try {
            File(dir, "Singer - A_B.lrc").writeText("lyrics from A/B")
            assertNull(LrcCacheFilePolicy.findExistingFile(dir, "A_B", "Singer"))
            assertNull(LrcCacheFilePolicy.findExistingFile(dir, "A/B", "Singer"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `unambiguous old plain lrc remains readable and directories are not files`() {
        val dir = Files.createTempDirectory("lyrics-safe-cache-test").toFile()
        try {
            val safe = File(dir, "Singer - Example.lrc")
            safe.writeText("[00:01]hello")
            assertEquals(safe, LrcCacheFilePolicy.findExistingFile(dir, "Example", "Singer"))
            val directory = File(dir, "Singer - Folder.lrc")
            assertTrue(directory.mkdir())
            assertNull(LrcCacheFilePolicy.findExistingFile(dir, "Folder", "Singer"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `backup only lookup preserves canonical identity and rejects unfinished new files`() {
        val dir = Files.createTempDirectory("lyrics-atomic-backup-test").toFile()
        try {
            val canonical = File(dir, LrcCacheFilePolicy.fileName("Song", "Singer"))
            val backup = File(canonical.path + ".bak")
            backup.writeText("[00:01]saved")
            assertEquals(canonical, LrcCacheFilePolicy.findExistingFile(dir, "Song", "Singer"))
            assertNull(LrcCacheFilePolicy.findExistingFile(dir, "Song (2)", "Singer"))

            backup.delete()
            File(canonical.path + ".new").writeText("not committed")
            assertNull(LrcCacheFilePolicy.findExistingFile(dir, "Song", "Singer"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `same song title and artist cannot alias a different album`() {
        val original = LrcCacheFilePolicy.fileName("Night", "Singer", "Studio", 213_500L)
        val live = LrcCacheFilePolicy.fileName("Night", "Singer", "Live", 213_500L)
        assertNotEquals(original, live)
        assertTrue(original.startsWith("hle_v3_"))
        assertEquals(original, LrcCacheFilePolicy.fileName("Night", "Singer", " Studio ", 213_500L))
    }

    @Test fun `same title artist and album cannot alias a different recording duration`() {
        val short = LrcCacheFilePolicy.fileName("Night", "Singer", "Album", 213_500L)
        val long = LrcCacheFilePolicy.fileName("Night", "Singer", "Album", 255_500L)
        assertNotEquals(short, long)
        assertEquals(short, LrcCacheFilePolicy.fileName("Night", "Singer", "Album", 213_500L))
    }

    @Test fun `absent album and invalid duration keep the old cache filename`() {
        val legacy = LrcCacheFilePolicy.fileName("Night", "Singer")
        assertEquals("Singer - Night.lrc", legacy)
        assertEquals(legacy, LrcCacheFilePolicy.fileName("Night", "Singer", " ", 0L))
        assertEquals(legacy, LrcCacheFilePolicy.fileName("Night", "Singer", "", -1L))
        assertNotEquals(legacy, LrcCacheFilePolicy.fileName("Night", "Singer", "", 1L))
        assertNotEquals(legacy, LrcCacheFilePolicy.fileName("Night", "Singer", "Album", 0L))
    }

    @Test fun `scoped cache names are safe fixed-length files even for unsafe unicode metadata`() {
        val name = LrcCacheFilePolicy.fileName("../日本語:🌙".repeat(80), "山田/甲", "曲集\\乙", 210_003L)
        assertTrue(name.startsWith("hle_v3_"))
        assertTrue(name.endsWith(".lrc"))
        assertTrue(name.toByteArray(Charsets.UTF_8).size <= 240)
        assertFalse(name.contains('/'))
        assertFalse(name.contains('\\'))
        assertFalse(name.contains(':'))
    }

    @Test fun `known recording cannot load legacy cached lyric or its backup`() {
        val dir = Files.createTempDirectory("lyrics-variant-cache-test").toFile()
        try {
            val legacy = File(dir, LrcCacheFilePolicy.fileName("Night", "Singer"))
            File(legacy.path + ".bak").writeText("[00:01]different version")
            assertNull(LrcCacheFilePolicy.findExistingFile(dir, "Night", "Singer", "Live", 240_000L))

            val scoped = File(dir, LrcCacheFilePolicy.fileName("Night", "Singer", "Live", 240_000L))
            File(scoped.path + ".bak").writeText("[00:01]correct version")
            assertEquals(scoped, LrcCacheFilePolicy.findExistingFile(dir, "Night", "Singer", "Live", 240_000L))
            assertNull(LrcCacheFilePolicy.findExistingFile(dir, "Night", "Singer", "Studio", 240_000L))
            assertEquals(legacy, LrcCacheFilePolicy.findExistingFile(dir, "Night", "Singer"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `scoped cache hashes distinct malformed utf16 strings without replacement aliasing`() {
        val albums = listOf("?", "\uD800", "\uDC00", "\uD83D\uDE00")
        val names = albums.map { album ->
            LrcCacheFilePolicy.fileName("Title", "Singer", album, 200_000L)
        }
        assertEquals(4, names.toSet().size)
        assertTrue(names.all { it.startsWith("hle_v3_") })

        assertNotEquals(
            LrcCacheFilePolicy.fileName("\uD800", "Singer", "Album", 200_000L),
            LrcCacheFilePolicy.fileName("?", "Singer", "Album", 200_000L),
        )
    }

    @Test fun `legacy cache never aliases unpaired surrogate titles on the filesystem`() {
        val high = LrcCacheFilePolicy.fileName("\uD800", "Singer")
        val low = LrcCacheFilePolicy.fileName("\uDC00", "Singer")
        val literalQuestionMark = LrcCacheFilePolicy.fileName("?", "Singer")

        assertTrue(high.startsWith("hle_u16_"))
        assertTrue(low.startsWith("hle_u16_"))
        assertNotEquals(high, low)
        assertNotEquals(high, literalQuestionMark)
        assertNotEquals(low, literalQuestionMark)

        val dir = Files.createTempDirectory("lyrics-legacy-malformed-").toFile()
        try {
            File(dir, high).writeText("high")
            assertFalse(File(dir, low).exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun `legacy cache isolates malformed artist and paired plus unpaired characters`() {
        val highArtist = LrcCacheFilePolicy.fileName("Title", "\uD800")
        val lowArtist = LrcCacheFilePolicy.fileName("Title", "\uDC00")
        val mixed = LrcCacheFilePolicy.fileName("\uD83D\uDE00\uD800", "Singer")

        assertTrue(highArtist.startsWith("hle_u16_"))
        assertNotEquals(highArtist, lowArtist)
        assertTrue(mixed.startsWith("hle_u16_"))
        assertNotEquals(mixed, LrcCacheFilePolicy.fileName("\uD83D\uDE00\uDC00", "Singer"))
    }

    @Test fun `valid unicode and escaped legacy cache names remain byte for byte unchanged`() {
        assertEquals("Singer - \uD83D\uDE00.lrc", LrcCacheFilePolicy.fileName("\uD83D\uDE00", "Singer"))
        assertEquals(
            "hle_87d9fde144ce22c024b3b5c9877dc0b8932d4c37bc7693ad77df5728aab24380.lrc",
            LrcCacheFilePolicy.fileName("A/B", "Singer"),
        )
    }
}

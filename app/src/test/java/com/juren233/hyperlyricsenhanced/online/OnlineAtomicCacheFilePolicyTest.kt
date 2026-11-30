package com.juren233.hyperlyricsenhanced.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files

class OnlineAtomicCacheFilePolicyTest {
    @Test fun `recoverable legacy backup is preferred over possibly stale base`() {
        val directory = Files.createTempDirectory("hle-online-atomic-backup").toFile()
        try {
            val base = File(directory, "lyrics.lrc")
            val backup = File(directory, "lyrics.lrc.bak")
            assertNull(OnlineAtomicCacheFilePolicy.readableSource(base))

            backup.writeText("old complete lyrics")
            assertEquals(backup, OnlineAtomicCacheFilePolicy.readableSource(base))

            base.writeText("new unverified bytes")
            assertEquals(backup, OnlineAtomicCacheFilePolicy.readableSource(base))

            backup.delete()
            assertEquals(base, OnlineAtomicCacheFilePolicy.readableSource(base))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun `unfinished new file cannot appear as a completed cache entry`() {
        val directory = Files.createTempDirectory("hle-online-atomic-incomplete").toFile()
        try {
            val base = File(directory, "songs-v2.json")
            File(directory, "songs-v2.json.new").writeText("unfinished")
            assertNull(OnlineAtomicCacheFilePolicy.readableSource(base))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun `failed atomic rename cannot make stale base override readable backup`() {
        val directory = Files.createTempDirectory("hle-online-atomic-stale").toFile()
        try {
            val base = File(directory, "index.json")
            val backup = File(base.path + ".bak")
            base.writeText("stale base")
            backup.writeText("verified backup")
            val openedBase = base.inputStream()

            val actual = OnlineAtomicCacheFilePolicy.openRead(base) { openedBase }
                .bufferedReader().use { it.readText() }

            assertEquals("verified backup", actual)
            assertTrue(runCatching { openedBase.read() }.isFailure)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun `backup only survives an atomic open failure and no backup propagates error`() {
        val directory = Files.createTempDirectory("hle-online-atomic-open-failure").toFile()
        try {
            val base = File(directory, "lyrics.lrc")
            val backup = File(base.path + ".bak")
            backup.writeText("recoverable")

            assertEquals(
                "recoverable",
                OnlineAtomicCacheFilePolicy.openRead(base) {
                    throw FileNotFoundException("simulated failed rename")
                }.bufferedReader().use { it.readText() },
            )

            backup.delete()
            val failure = runCatching {
                OnlineAtomicCacheFilePolicy.openRead(base) {
                    throw FileNotFoundException("truly missing")
                }
            }.exceptionOrNull()
            assertTrue(failure is FileNotFoundException)
        } finally {
            directory.deleteRecursively()
        }
    }
}

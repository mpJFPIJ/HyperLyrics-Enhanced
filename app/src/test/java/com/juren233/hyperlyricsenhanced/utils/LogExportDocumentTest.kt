package com.juren233.hyperlyricsenhanced.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.io.StringWriter
import java.nio.file.Files

class LogExportDocumentTest {
    @Test
    fun `failed log production never opens the destination document`() {
        val cache = Files.createTempDirectory("log-document-test").toFile()
        var opened = false
        try {
            try {
                LogExportDocument.write(cache, openDestination = {
                    opened = true
                    StringWriter()
                }) { writer ->
                    writer.appendLine("header")
                    throw IOException("root source unavailable")
                }
                fail("producer failure must propagate")
            } catch (error: IOException) {
                assertEquals("root source unavailable", error.message)
            }
            assertFalse(opened)
            assertTrue(cache.listFiles().orEmpty().isEmpty())
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun `successful log production writes complete content once then removes staging`() {
        val cache = Files.createTempDirectory("log-document-test").toFile()
        val target = StringWriter()
        var opened = 0
        try {
            LogExportDocument.write(cache, openDestination = {
                opened++
                target
            }) { writer ->
                writer.appendLine("header")
                writer.appendLine("module entry")
            }
            assertEquals(1, opened)
            assertEquals("header\nmodule entry\n", target.toString())
            assertTrue(cache.listFiles().orEmpty().isEmpty())
        } finally {
            cache.deleteRecursively()
        }
    }
}

package com.juren233.hyperlyricsenhanced.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch

class BoundedProcessReaderTest {
    @Test
    fun `reads all output before accepting successful exit`() {
        val process = ProcessBuilder("sh", "-c", "printf 'first\\nsecond\\n'").start()
        val lines = BoundedProcessReader.read(process, timeoutMs = 3_000) { reader ->
            reader.readLines()
        }
        assertEquals(listOf("first", "second"), lines)
    }

    @Test
    fun `nonzero exit is never treated as a valid log source`() {
        val process = ProcessBuilder("sh", "-c", "printf 'partial\\n'; exit 7").start()
        try {
            BoundedProcessReader.read(process, timeoutMs = 3_000) { it.readText() }
            fail("nonzero process exit must fail")
        } catch (error: IOException) {
            assertTrue(error.message.orEmpty().contains("7"))
        }
    }

    @Test
    fun `silent never exiting process has a deadline and is destroyed`() {
        val process = ProcessBuilder("sh", "-c", "exec sleep 30").start()
        val began = System.nanoTime()
        try {
            BoundedProcessReader.read(process, timeoutMs = 200) { it.readLine() }
            fail("a silent reader must time out")
        } catch (error: IOException) {
            assertTrue(error.message.orEmpty().contains("timed out"))
        }
        val elapsedMs = (System.nanoTime() - began) / 1_000_000
        assertTrue("reader exceeded bounded budget: $elapsedMs ms", elapsedMs < 3_000)
        assertFalse("timed-out child process survived", process.isAlive)
    }

    @Test
    fun `invalid deadline is rejected before consuming process output`() {
        val process = ProcessBuilder("sh", "-c", "printf ok").start()
        try {
            BoundedProcessReader.read(process, timeoutMs = 0) { it.readText() }
            fail("deadline must be positive")
        } catch (_: IllegalArgumentException) {
            // The helper also owns destruction on invalid input.
        }
        assertFalse(process.isAlive)
    }

    @Test
    fun `an exited process with an inherited open stdout pipe also times out`() {
        val pipe = PipedInputStream()
        val heldWriter = PipedOutputStream(pipe)
        val exitedProcess = object : Process() {
            override fun getInputStream(): InputStream = pipe
            override fun getErrorStream(): InputStream = ByteArrayInputStream(byteArrayOf())
            override fun getOutputStream(): OutputStream = ByteArrayOutputStream()
            override fun waitFor(): Int = 0
            override fun waitFor(timeout: Long, unit: TimeUnit): Boolean = true
            override fun exitValue(): Int = 0
            override fun destroy() = Unit
            override fun isAlive(): Boolean = false
        }
        try {
            val began = System.nanoTime()
            try {
                BoundedProcessReader.read(exitedProcess, timeoutMs = 200) { it.readLine() }
                fail("a descendant holding stdout open must not hang the caller")
            } catch (error: IOException) {
                assertTrue(error.message.orEmpty().contains("output timed out"))
            }
            assertTrue((System.nanoTime() - began) / 1_000_000 < 3_000)
        } finally {
            heldWriter.close()
            pipe.close()
        }
    }

    @Test
    fun `stuck uninterruptible inherited pipes cannot grow reader threads without limit`() {
        val releasePipes = CountDownLatch(1)
        fun hungPipe(): InputStream = object : InputStream() {
            override fun read(): Int {
                while (true) {
                    try {
                        releasePipes.await()
                        return -1
                    } catch (_: InterruptedException) {
                        // A native pipe read may ignore Java interrupt.
                    }
                }
            }
        }
        fun exitedWithPipe(input: InputStream): Process = object : Process() {
            override fun getInputStream(): InputStream = input
            override fun getErrorStream(): InputStream = ByteArrayInputStream(byteArrayOf())
            override fun getOutputStream(): OutputStream = ByteArrayOutputStream()
            override fun waitFor(): Int = 0
            override fun waitFor(timeout: Long, unit: TimeUnit): Boolean = true
            override fun exitValue(): Int = 0
            override fun destroy() = Unit
            override fun isAlive(): Boolean = false
        }

        try {
            repeat(4) {
                try {
                    BoundedProcessReader.read(exitedWithPipe(hungPipe()), timeoutMs = 200) {
                        it.readLine()
                    }
                    fail("unclosed inherited pipe must time out")
                } catch (error: IOException) {
                    assertTrue(error.message.orEmpty().contains("output timed out"))
                }
            }
            val fifth = ProcessBuilder("sh", "-c", "printf 'ready\\n'").start()
            try {
                BoundedProcessReader.read(fifth, timeoutMs = 200) { it.readLine() }
                fail("capacity must fail before spawning a fifth stuck worker")
            } catch (error: IOException) {
                assertTrue(error.message.orEmpty().contains("capacity timed out"))
            }
        } finally {
            releasePipes.countDown()
        }
        assertEquals(
            "recovered",
            BoundedProcessReader.read(
                ProcessBuilder("sh", "-c", "printf 'recovered\\n'").start(),
                timeoutMs = 3_000,
            ) { it.readLine() },
        )
    }
}

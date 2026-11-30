package com.juren233.hyperlyricsenhanced.utils

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Drain a child process concurrently with waiting for its exit. Waiting for
 * the child *after* a blocking readLine()/readLines() cannot enforce a timeout:
 * a hung `su`, root logger or inherited pipe can keep that read open forever.
 *
 * Callers must not share mutable state with [readOutput] until this method
 * returns successfully. On a timeout the daemon reader may finish slightly
 * later as the process pipe closes; its partial result is discarded.
 */
internal object BoundedProcessReader {
    /** Android/JVM interrupt cannot always unblock an inherited native pipe.
     * Keep such orphaned readers from growing without bound under repeated
     * diagnostics attempts. Only a fully exited worker releases its slot. */
    private val readerSlots = Semaphore(4, true)

    fun <T> read(
        process: Process,
        timeoutMs: Long,
        readOutput: (BufferedReader) -> T,
    ): T {
        var readerThread: Thread? = null
        try {
            require(timeoutMs > 0L) { "Process deadline must be positive" }
            val startedAt = System.nanoTime()
            val budgetNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            fun remainingNanos(): Long =
                (budgetNanos - (System.nanoTime() - startedAt)).coerceAtLeast(0L)

            if (!readerSlots.tryAcquire(remainingNanos(), TimeUnit.NANOSECONDS)) {
                throw IOException("Process reader capacity timed out after $timeoutMs ms")
            }
            val output = try {
                CompletableFuture<T>()
            } catch (failure: Throwable) {
                readerSlots.release()
                throw failure
            }
            val worker = try {
                Thread({
                    try {
                        val value = BufferedReader(InputStreamReader(process.inputStream))
                            .use(readOutput)
                        output.complete(value)
                    } catch (failure: Throwable) {
                        output.completeExceptionally(failure)
                    } finally {
                        readerSlots.release()
                    }
                }, "hle-bounded-process-pipe").apply { isDaemon = true }
            } catch (failure: Throwable) {
                readerSlots.release()
                throw failure
            }
            readerThread = worker
            try {
                worker.start()
            } catch (failedToStart: Throwable) {
                readerSlots.release()
                throw failedToStart
            }

            if (!process.waitFor(remainingNanos(), TimeUnit.NANOSECONDS)) {
                throw IOException("Process timed out after $timeoutMs ms")
            }
            val value = try {
                output.get(remainingNanos(), TimeUnit.NANOSECONDS)
            } catch (timeout: TimeoutException) {
                throw IOException("Process output timed out after $timeoutMs ms", timeout)
            } catch (failed: ExecutionException) {
                val cause = failed.cause ?: failed
                when (cause) {
                    is IOException -> throw cause
                    is RuntimeException -> throw cause
                    is Error -> throw cause
                    else -> throw IOException("Process output read failed", cause)
                }
            }
            val code = process.exitValue()
            if (code != 0) throw IOException("Process exited with code $code")
            return value
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            throw interrupted
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
                // An uncooperative child must not turn cleanup into a second
                // unbounded wait. This also reaps the usual `su` shell quickly.
                runCatching { process.waitFor(200L, TimeUnit.MILLISECONDS) }
            }
            readerThread?.interrupt()
            // The worker owns and closes stdout. Closing its stream here can
            // itself block behind the reader's monitor on some pipe streams.
            runCatching { process.outputStream.close() }
            runCatching { process.errorStream.close() }
        }
    }
}

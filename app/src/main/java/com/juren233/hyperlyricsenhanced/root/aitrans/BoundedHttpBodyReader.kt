package com.juren233.hyperlyricsenhanced.root.aitrans

import java.io.IOException
import java.io.BufferedReader
import java.io.Reader

/** HTTP body limits must apply while reading, not after readText() has
 * already allocated an arbitrarily large provider response in memory. */
internal object BoundedHttpBodyReader {
    class LimitExceeded : IOException("HTTP body exceeded configured limit")

    fun readPrefix(reader: Reader, maxChars: Int): String {
        require(maxChars >= 0)
        val output = StringBuilder(minOf(maxChars, 8192))
        val buffer = CharArray(4096)
        while (output.length < maxChars) {
            val read = reader.read(buffer, 0, minOf(buffer.size, maxChars - output.length))
            if (read < 0) break
            if (read == 0) throw IOException("HTTP body reader made no progress")
            output.append(buffer, 0, read)
        }
        return output.toString()
    }

    /** Reject rather than silently parse truncated JSON as a complete result. */
    fun readBounded(reader: Reader, maxChars: Int): String {
        require(maxChars >= 0 && maxChars < Int.MAX_VALUE)
        val content = readPrefix(reader, maxChars + 1)
        if (content.length > maxChars) throw LimitExceeded()
        return content
    }

    /** BufferedReader.readLine() itself has no line limit; a single hostile
     * SSE event could allocate far more than the final content cap. */
    fun readLineBounded(reader: BufferedReader, maxChars: Int): String? {
        require(maxChars >= 0)
        val output = StringBuilder(minOf(maxChars, 2048))
        var sawInput = false
        while (true) {
            val current = reader.read()
            if (current < 0) return if (sawInput) output.toString() else null
            sawInput = true
            when (current) {
                '\n'.code -> return output.toString()
                '\r'.code -> {
                    reader.mark(1)
                    val next = reader.read()
                    if (next >= 0 && next != '\n'.code) reader.reset()
                    return output.toString()
                }
                else -> {
                    if (output.length >= maxChars) throw LimitExceeded()
                    output.append(current.toChar())
                }
            }
        }
    }
}

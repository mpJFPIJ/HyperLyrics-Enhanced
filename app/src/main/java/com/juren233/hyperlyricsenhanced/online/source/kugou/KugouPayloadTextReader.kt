package com.juren233.hyperlyricsenhanced.online.source.kugou

import java.io.IOException
import java.io.Reader

/** Enforce response limits while reading. KRC is compressed and its inflated
 * size cannot be inferred from the encrypted Base64 payload length. */
internal object KugouPayloadTextReader {
    fun readBounded(reader: Reader, maxChars: Int): String {
        require(maxChars > 0 && maxChars < Int.MAX_VALUE)
        val output = StringBuilder(minOf(maxChars, 8192))
        val buffer = CharArray(8192)
        while (true) {
            val count = reader.read(buffer, 0, minOf(buffer.size, maxChars - output.length + 1))
            if (count < 0) return output.toString()
            if (count == 0) throw IOException("Kugou payload reader made no progress")
            if (output.length > maxChars - count) throw IOException("Kugou payload is too large")
            output.append(buffer, 0, count)
        }
    }
}

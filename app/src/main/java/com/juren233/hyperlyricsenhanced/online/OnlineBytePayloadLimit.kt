package com.juren233.hyperlyricsenhanced.online

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Restricts untrusted provider responses before encrypted bytes are buffered or decoded. */
internal object OnlineBytePayloadLimit {
    fun read(input: InputStream, maxBytes: Int): ByteArray {
        require(maxBytes > 0 && maxBytes < Int.MAX_VALUE)
        val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer, 0, minOf(buffer.size, maxBytes - total + 1))
            if (count < 0) return output.toByteArray()
            if (count == 0) throw IOException("Provider response reader made no progress")
            if (total > maxBytes - count) throw IOException("Provider response is too large")
            output.write(buffer, 0, count)
            total += count
        }
    }
}

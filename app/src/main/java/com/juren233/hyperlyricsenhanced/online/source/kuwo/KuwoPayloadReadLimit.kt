package com.juren233.hyperlyricsenhanced.online.source.kuwo

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Both the remote LRCX body and its zlib expansion are untrusted bytes. */
internal object KuwoPayloadReadLimit {
    fun read(input: InputStream, maxBytes: Int): ByteArray {
        require(maxBytes > 0 && maxBytes < Int.MAX_VALUE)
        val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer, 0, minOf(buffer.size, maxBytes - total + 1))
            if (count < 0) return output.toByteArray()
            if (count == 0) throw IOException("Kuwo payload reader made no progress")
            if (total > maxBytes - count) throw IOException("Kuwo payload is too large")
            output.write(buffer, 0, count)
            total += count
        }
    }
}

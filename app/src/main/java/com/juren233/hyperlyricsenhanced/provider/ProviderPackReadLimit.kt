package com.juren233.hyperlyricsenhanced.provider

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Verify size while reading an installed pack or provider download. Checking
 * ByteArray.size after readBytes() cannot protect either process from a
 * damaged remote file or an oversized HTTP response. */
internal object ProviderPackReadLimit {
    fun read(
        input: InputStream,
        maxBytes: Int = ProviderPackVerifier.MAX_PACK_BYTES,
    ): ByteArray {
        require(maxBytes > 0 && maxBytes < Int.MAX_VALUE)
        val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer, 0, minOf(buffer.size, maxBytes - total + 1))
            if (count < 0) return output.toByteArray()
            if (count == 0) throw IOException("Provider pack stream made no progress")
            if (total > maxBytes - count) throw IOException("Provider pack exceeds size limit")
            output.write(buffer, 0, count)
            total += count
        }
    }
}

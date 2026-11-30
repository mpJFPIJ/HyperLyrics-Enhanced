package com.juren233.hyperlyricsenhanced.online.utils

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** Decode the untrusted zlib stream inside QQ Music's encrypted QRC payload. */
internal object QmInflateLimit {
    fun decode(compressed: ByteArray, maxBytes: Int): String {
        require(maxBytes > 0)
        val inflater = Inflater(false)
        return try {
            inflater.setInput(compressed)
            val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
            val buffer = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        throw DataFormatException("QRC zlib data is incomplete")
                    }
                    throw DataFormatException("QRC decompressor made no progress")
                }
                if (output.size() > maxBytes - count) {
                    throw IllegalArgumentException("QRC inflated lyrics are too large")
                }
                output.write(buffer, 0, count)
            }
            output.toString("UTF-8")
        } finally {
            inflater.end()
        }
    }
}

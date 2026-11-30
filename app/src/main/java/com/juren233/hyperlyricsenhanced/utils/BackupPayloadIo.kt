package com.juren233.hyperlyricsenhanced.utils

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** A user-selected document is not necessarily small or a valid config file. */
internal object BackupPayloadIo {
    const val MAX_BACKUP_BYTES = 4 * 1024 * 1024

    fun readUtf8(input: InputStream): String {
        val buffer = ByteArray(8192)
        val output = ByteArrayOutputStream(buffer.size)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) {
                // Some document providers may return a zero-length chunk.
                // Read one byte to guarantee progress without a hot loop.
                val byte = input.read()
                if (byte < 0) break
                if (total >= MAX_BACKUP_BYTES) throw IOException("Backup document is too large")
                output.write(byte)
                total++
                continue
            }
            if (total > MAX_BACKUP_BYTES - read) {
                throw IOException("Backup document is too large")
            }
            output.write(buffer, 0, read)
            total += read
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }
}

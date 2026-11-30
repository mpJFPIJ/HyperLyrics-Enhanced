package com.juren233.hyperlyricsenhanced.online

import java.io.File
import java.io.IOException
import java.io.InputStream

/** Match android.util.AtomicFile's legacy .bak precedence for bounded cache preflight. */
internal object OnlineAtomicCacheFilePolicy {
    fun readableSource(base: File): File? {
        val backup = File(base.path + ".bak")
        return backup.takeIf(File::isFile) ?: base.takeIf(File::isFile)
    }

    /** AtomicFile may silently open a stale base if restoring .bak fails (e.g. read-only storage). */
    fun openRead(base: File, atomicOpenRead: () -> InputStream): InputStream {
        val backup = File(base.path + ".bak")
        val opened = try {
            atomicOpenRead()
        } catch (error: IOException) {
            if (backup.isFile) return backup.inputStream()
            throw error
        }
        if (backup.isFile) {
            opened.close()
            return backup.inputStream()
        }
        return opened
    }
}

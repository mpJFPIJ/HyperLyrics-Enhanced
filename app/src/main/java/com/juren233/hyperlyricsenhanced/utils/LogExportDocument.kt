package com.juren233.hyperlyricsenhanced.utils

import java.io.File
import java.io.Writer

/**
 * Compose an entire diagnostic log document before opening the user's SAF
 * destination. If the root logger times out halfway through production, no
 * preceding header or app-log section is published to the chosen document.
 * The SAF provider's own final write is not transactional.
 */
internal object LogExportDocument {
    suspend fun write(
        cacheDir: File,
        openDestination: () -> Writer,
        compose: suspend (Writer) -> Unit,
    ) {
        val staged = File.createTempFile("hle-log-document-", ".tmp", cacheDir)
        try {
            staged.bufferedWriter(Charsets.UTF_8).use { writer ->
                compose(writer)
            }
            openDestination().use { destination ->
                staged.bufferedReader(Charsets.UTF_8).use { source ->
                    source.copyTo(destination)
                }
            }
        } finally {
            staged.delete()
        }
    }
}

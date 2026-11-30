package com.juren233.hyperlyricsenhanced.online

import java.io.File
import java.security.MessageDigest

/** A song has one canonical LRC cache file. Refetches must replace it rather
 * than create (2), (3), ... files behind an unreadable stale first entry. */
internal object LrcCacheFilePolicy {
    private const val MAX_FILENAME_BYTES = 240
    private val invalidNameChars = Regex("[\\\\/:*?\"<>|]")
    private val controlChars = Regex("[\\p{Cntrl}]")

    private fun sanitized(value: String): String = value.replace(invalidNameChars, "_")
        .replace(controlChars, "_").trim()

    /** java.io.File may encode *different* malformed UTF-16 paths using the
     * same replacement byte. A valid surrogate pair is not malformed. */
    private fun hasUnpairedSurrogate(value: String): Boolean {
        var index = 0
        while (index < value.length) {
            val unit = value[index]
            if (Character.isHighSurrogate(unit)) {
                if (index + 1 >= value.length || !Character.isLowSurrogate(value[index + 1])) {
                    return true
                }
                index += 2
            } else {
                if (Character.isLowSurrogate(unit)) return true
                index++
            }
        }
        return false
    }

    private fun sha256Utf16(identity: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        identity.forEach { unit ->
            digest.update((unit.code ushr 8).toByte())
            digest.update(unit.code.toByte())
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /** An underscore might be the old sanitized form of '/' or ':'. The
     * separator itself is ambiguous across title/artist components. These
     * names must get new identity-bound files rather than trust legacy LRC. */
    private fun readableName(title: String, artist: String): String? {
        val safeTitle = sanitized(title)
        val safeArtist = sanitized(artist)
        if (title != safeTitle || artist != safeArtist) return null
        if (title.contains('_') || artist.contains('_') ||
            title.contains(" - ") || artist.contains(" - ")
        ) return null
        return "$safeArtist - $safeTitle.lrc".takeIf {
            it.toByteArray(Charsets.UTF_8).size <= MAX_FILENAME_BYTES
        }
    }

    fun fileName(title: String, artist: String): String {
        val malformed = hasUnpairedSurrogate(title) || hasUnpairedSurrogate(artist)
        if (!malformed) readableName(title, artist)?.let { return it }
        // Length prefixes keep even delimiter-containing inputs distinct.
        val identity = "${artist.length}:$artist|${title.length}:$title"
        // Never trust an old plain/UTF-8 filename for malformed surrogate
        // metadata: both paths can alias another song on a real filesystem.
        if (malformed) return "hle_u16_${sha256Utf16(identity)}.lrc"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return "hle_$digest.lrc"
    }

    /** Album and duration distinguish recordings whose title/artist are identical.
     * A known recording must never inherit an unverifiable title-only legacy file. */
    fun fileName(title: String, artist: String, album: String, durationMs: Long): String {
        val canonicalAlbum = album.trim()
        val canonicalDuration = durationMs.takeIf { it > 0L } ?: 0L
        if (canonicalAlbum.isEmpty() && canonicalDuration == 0L) return fileName(title, artist)
        val identity = "v3|${artist.length}:$artist|${title.length}:$title|" +
            "${canonicalAlbum.length}:$canonicalAlbum|$canonicalDuration"
        // UTF-8 replaces malformed surrogate halves with '?', which would
        // make distinct MediaMetadata strings share a recording cache key.
        val hash = sha256Utf16(identity)
        return "hle_v3_$hash.lrc"
    }

    /** Historical "(2)" suffixes cannot be distinguished from a different
     * song whose literal title ends in "(2)". Serve only the exact canonical
     * file and leave unverifiable old duplicates on disk for manual recovery. */
    fun findExistingFile(dir: File, title: String, artist: String): File? =
        existingFile(dir, fileName(title, artist))

    fun findExistingFile(
        dir: File,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
    ): File? = existingFile(dir, fileName(title, artist, album, durationMs))

    private fun existingFile(dir: File, name: String): File? =
        File(dir, name).takeIf { OnlineAtomicCacheFilePolicy.readableSource(it) != null }
}

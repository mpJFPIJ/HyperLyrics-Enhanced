package com.juren233.hyperlyricsenhanced.online

import com.juren233.hyperlyricsenhanced.common.lyric.LrcParser
import com.juren233.hyperlyricsenhanced.lyric.LrcLine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/** The legacy plain-LRC writer discarded translation, romanization and
 * sub-centisecond positions. Version the cache payload to round-trip all
 * line fields, while continuing to read existing plain .lrc files. */
internal object LrcCacheCodec {
    private const val HEADER = "HLE_LRC_CACHE_V2\n"
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class CachedLine(
        val startTimeMs: Long,
        val content: String,
        val translation: String? = null,
        val romanization: String? = null,
    )

    fun encode(lines: List<LrcLine>): String = HEADER + json.encodeToString(lines.map { line ->
        CachedLine(line.startTimeMs, line.content, line.translation, line.romanization)
    })

    /** Malformed v2 is an explicit miss, never a seemingly valid empty LRC. */
    fun decode(payload: String): List<LrcLine>? {
        if (!payload.startsWith(HEADER)) {
            // A future, truncated or CRLF-damaged version header must never
            // fall through to LRC timestamp matching inside JSON text.
            if (payload.startsWith("HLE_LRC_CACHE_")) return null
            return LrcParser.parse(payload)
        }
        return runCatching {
            json.decodeFromString<List<CachedLine>>(payload.removePrefix(HEADER)).map { line ->
                LrcLine(line.startTimeMs, line.content, line.translation, line.romanization)
            }
        }.getOrNull()
    }
}

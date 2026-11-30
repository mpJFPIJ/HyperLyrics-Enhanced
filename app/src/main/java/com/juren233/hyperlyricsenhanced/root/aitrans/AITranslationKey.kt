package com.juren233.hyperlyricsenhanced.root.aitrans

import com.juren233.hyperlyricsenhanced.common.extensions.md5
import com.juren233.hyperlyricsenhanced.lyric.model.Song
import com.juren233.hyperlyricsenhanced.lyric.style.AiTranslationConfigs

/** UTF-8 silently replaces an unmatched surrogate with '?', which can make
 * two different source strings hash to the same cache identity. */
internal fun String.containsUnpairedSurrogate(): Boolean {
    var index = 0
    while (index < length) {
        val char = this[index]
        when {
            char.isHighSurrogate() -> {
                if (index + 1 >= length || !this[index + 1].isLowSurrogate()) return true
                index += 2
            }
            char.isLowSurrogate() -> return true
            else -> index++
        }
    }
    return false
}

/** ASCII-only lossless UTF-16 serialization, used only for unusual inputs so
 * ordinary song metadata keeps its existing downloaded cache identity. */
internal fun StringBuilder.appendUtf16Units(value: String) {
    append(value.length).append(':')
    value.forEach { char -> append(char.code.toString(16).padStart(4, '0')) }
    append('\n')
}

internal fun StringBuilder.appendSongIdentity(title: String?, artist: String?) {
    val safeTitle = title.orEmpty()
    val safeArtist = artist.orEmpty()
    if (listOf(safeTitle, safeArtist).any {
            '\n' in it || '\r' in it || it.containsUnpairedSurrogate()
        }
    ) {
        appendLine("song-metadata=utf16-codeunits-v2")
        append("title=")
        appendUtf16Units(safeTitle)
        append("artist=")
        appendUtf16Units(safeArtist)
    } else {
        append("title=").appendLine(safeTitle)
        append("artist=").appendLine(safeArtist)
    }
}

/** One shared encoding for cache keys AND group identities. Ordinary rows keep
 * their original identity; embedded breaks and malformed UTF-16 use safe encodings. */
internal fun StringBuilder.appendLyricRows(lines: List<String>) {
    if (lines.any { it.containsUnpairedSurrogate() }) {
        appendLine("lyric-rows=utf16-codeunits-v3")
        lines.forEachIndexed { index, line ->
            append(index).append(':')
            appendUtf16Units(line)
        }
        return
    }
    val hasEmbeddedLineBreaks = lines.any { '\n' in it || '\r' in it }
    if (hasEmbeddedLineBreaks) appendLine("lyric-rows=length-prefixed-v2")
    lines.forEachIndexed { index, line ->
        append(index).append(':')
        if (hasEmbeddedLineBreaks) append(line.length).append(':')
        appendLine(line)
    }
}

internal object AITranslationKey {
    private const val LEGACY_OFFLINE_READING_REVISION = "sudachi-v1-20260723-korean-phonetics-v1"
    private const val PREVIOUS_SOURCE_OFFSET_REVISION = "sudachi-v1-20260723-full-line-offsets-v2"

    /** A current-song delete must not leave a previous offline reading in the DB. */
    fun deletionKeys(configs: AiTranslationConfigs, song: Song, lines: List<String>): Set<String> = setOf(
        calculate(configs, song, lines, includePronunciation = false),
        calculate(configs, song, lines, includePronunciation = true),
        // Delete caches created before sampling parameters became part of
        // the key. Changing those settings must not silently reuse old text.
        calculateInternal(configs, song, lines, false, includeSampling = false),
        calculateInternal(configs, song, lines, true, includeSampling = false),
        pronunciation(song, lines),
        pronunciation(song, lines, policyRevision = PREVIOUS_SOURCE_OFFSET_REVISION),
        pronunciation(song, lines, policyRevision = "sudachi-v1-20260723-full-line-offsets-v3-native-anchors-retry"),
        pronunciation(song, lines, policyRevision = LEGACY_OFFLINE_READING_REVISION),
    )

    fun calculate(configs: AiTranslationConfigs, song: Song, lines: List<String>, includePronunciation: Boolean = false): String =
        calculateInternal(configs, song, lines, includePronunciation, includeSampling = true)

    private fun calculateInternal(
        configs: AiTranslationConfigs,
        song: Song,
        lines: List<String>,
        includePronunciation: Boolean,
        includeSampling: Boolean,
    ): String {
        return buildString {
            append("target=").appendLine(configs.targetLanguage.orEmpty())
            append("provider=").appendLine(configs.baseUrl.orEmpty().trim().trimEnd('/').lowercase())
            append("model=").appendLine(configs.model.orEmpty().trim().lowercase())
            append("prompt=").appendLine(configs.prompt)
            // The default recipe keeps its existing cache identity: one
            // translation per song. Only a changed sampling recipe needs a
            // distinct key, so existing good translations are not re-billed.
            if (includeSampling && (
                    configs.temperature != AiTranslationConfigs.DEFAULT_TEMPERATURE ||
                    configs.topP != AiTranslationConfigs.DEFAULT_TOP_P ||
                    configs.maxTokens != AiTranslationConfigs.DEFAULT_MAX_TOKENS ||
                    configs.presencePenalty != AiTranslationConfigs.DEFAULT_PRESENCE_PENALTY ||
                    configs.frequencyPenalty != AiTranslationConfigs.DEFAULT_FREQUENCY_PENALTY
                )
            ) {
                append("temperature=").appendLine(configs.temperature)
                append("topP=").appendLine(configs.topP)
                append("maxTokens=").appendLine(configs.maxTokens)
                append("presencePenalty=").appendLine(configs.presencePenalty)
                append("frequencyPenalty=").appendLine(configs.frequencyPenalty)
            }
            // Prevent old low-quality Chinese-biased prompts from poisoning the new translation.
            appendLine("translation=ko-native-editor-v4-original-language-guard")
            // Invalidate older unreviewed phonetic results without deleting user data.
            if (includePronunciation) appendLine("pronunciation=ja-hangul-en-hangul-v5-kanji-review")
            if (configs.webSearchEnabled) appendLine(
                if (GroqApiKeyPool.configured(configs).isEmpty()) "web-reference=free-2.5flash-v2"
                else "web-reference=groq-gpt-oss-120b-v3"
            )
            if (GroqApiKeyPool.configured(configs).isNotEmpty()) appendLine("fallback=gpt-oss-120b-then-qwen-v2")
            appendSongIdentity(song.name, song.artist)
            appendLyricRows(lines)
        }.md5()
    }

    /** Independent of remote model/keys: offline readings only depend on source lyrics. */
    fun pronunciation(
        song: Song,
        lines: List<String>,
        policyRevision: String = "sudachi-v2-kana-fallback-kanji-language-v4",
    ): String = buildString {
        appendLine(policyRevision)
        appendSongIdentity(song.name, song.artist)
        appendLyricRows(lines)
    }.md5()
}




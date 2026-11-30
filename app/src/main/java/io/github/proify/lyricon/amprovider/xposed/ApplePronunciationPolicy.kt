package io.github.proify.lyricon.amprovider.xposed

import com.juren233.hyperlyricsenhanced.common.lyric.RomanizationPolicy
import com.juren233.hyperlyricsenhanced.lyric.model.LyricWordPronunciation

internal object ApplePronunciationPolicy {
    fun nonNullDisplayText(text: String?): String = text.orEmpty()

    /** Exact whole-source Kana transcription is stronger evidence than
     * optional provider cell spans, which can retain a stale word split.
     * If independent native-cell transcription is non-additive, keep the
     * caller's source-authenticated projection for subsequent validation. */
    fun preferExactWholeKanaWords(
        original: String,
        nativeWords: List<String>,
        pronunciation: String,
        projected: List<LyricWordPronunciation>?,
    ): List<LyricWordPronunciation>? =
        AppleInterleavedReadingPolicy.verifiedKanaWords(
            original, nativeWords, pronunciation,
        ) ?: projected

    /** A guessed Hangul-to-karaoke-cell split is never a valid timed reading. */
    fun verifiedNativeSegments(
        pronunciation: String,
        mainWordTexts: List<String>,
        alignedWords: List<LyricWordPronunciation>?,
    ): List<String>? {
        if (alignedWords == null || mainWordTexts.isEmpty() ||
            alignedWords.size != mainWordTexts.size ||
            !RomanizationPolicy.isHangulPronunciation(pronunciation)
        ) return null
        if (!alignedWords.zip(mainWordTexts).all { (reading, source) ->
                reading.source.trim() == source.trim() &&
                    // Apple's native reading cells can expose their original
                    // Japanese glyph when the override is empty. Never use a
                    // grouped morpheme or punctuation gap as a timed word.
                    reading.hangul.isNotBlank() &&
                    (RomanizationPolicy.isHangulPronunciation(reading.hangul) ||
                        // An explicitly invisible cell produced by the
                        // position-preserving projection is different from an
                        // accidentally empty grouped morpheme. Apple must not
                        // reveal its original Japanese glyph in a silent
                        // pronunciation cell, including a long-vowel mark.
                        reading.hangul ==
                            com.juren233.hyperlyricsenhanced.root.aitrans
                                .AppleNativeReadingProjection.EMPTY_PRONUNCIATION_CELL)
            }
        ) return null
        return alignedWords.map { it.hangul }.takeIf {
            val rendered = it.joinToString("").replace(
                com.juren233.hyperlyricsenhanced.root.aitrans
                    .AppleNativeReadingProjection.EMPTY_PRONUNCIATION_CELL, "",
            )
            (RomanizationPolicy.sameHangulSounds(rendered, pronunciation) ||
                // A provider comma or exclamation is not a spoken syllable.
                // With a separately VERIFIED source-to-cell map, punctuation
                // must not make us lose Apple's real original-word clock.
                // Digits/Jamo could change the spoken text: never ignore those.
                (rendered.all { char -> !char.isLetterOrDigit() || char in '가'..'힣' } &&
                    pronunciation.all { char -> !char.isLetterOrDigit() || char in '가'..'힣' } &&
                    rendered.filter { char -> char in '가'..'힣' } ==
                        pronunciation.filter { char -> char in '가'..'힣' })) &&
                it.any(String::isNotBlank)
        }
    }

    fun presentationMode(
        pronunciation: String?,
        hasOfficialTimedWords: Boolean,
        nativeWords: List<String>,
        alignedWords: List<LyricWordPronunciation>?,
    ): ApplePronunciationPresentationMode = when {
        pronunciation.isNullOrBlank() -> ApplePronunciationPresentationMode.HIDDEN
        // Even an advertised official clock cannot validate malformed text.
        // A cached line containing standalone ㄴ for ん is not Latin: never
        // distribute it across unrelated Apple native word clocks.
        hasOrphanHangulJamo(pronunciation) -> ApplePronunciationPresentationMode.HIDDEN
        hasOfficialTimedWords -> ApplePronunciationPresentationMode.OFFICIAL
        !RomanizationPolicy.isHangulPronunciation(pronunciation) ->
            ApplePronunciationPresentationMode.LEGACY_LATIN
        verifiedNativeSegments(pronunciation, nativeWords, alignedWords) != null ->
            ApplePronunciationPresentationMode.ALIGNED_WORDS
        else -> ApplePronunciationPresentationMode.LINE_WIDE
    }

    /**
     * Whether a completed Apple lyric model must trigger a presentation refresh.
     *
     * Official Apple data is the primary source, but it can become available after the
     * first lyrics-page presentation. The refresh decision therefore cannot depend only
     * on the third-party fallback store.
     */
    fun shouldRefreshPresentationAfterBuild(
        sourceIsApple: Boolean,
        hasValidOfficialPronunciation: Boolean,
        hasOnlineTranslation: Boolean,
        hasOnlinePronunciation: Boolean,
        pronunciationSelected: Boolean,
    ): Boolean {
        if (!sourceIsApple) return false
        if (hasOnlineTranslation || hasOnlinePronunciation) return true
        return pronunciationSelected && hasValidOfficialPronunciation
    }

    fun wordTrack(
        hasValidOfficialPronunciation: Boolean,
        hasOnlinePronunciation: Boolean,
    ): ApplePronunciationWordTrack = when {
        hasValidOfficialPronunciation -> ApplePronunciationWordTrack.OFFICIAL
        hasOnlinePronunciation -> ApplePronunciationWordTrack.MAIN_LINE_TIMING
        else -> ApplePronunciationWordTrack.HIDDEN
    }

    /**
     * Apple Music 6.5.0 uses the pronunciation word begin as an exact lookup key while
     * composing the two-line karaoke layout. A valid official text/vector is therefore
     * not enough: every visible main-line word must have a matching pronunciation key.
     *
     * When this is false, callers keep the official text but render it on the native main
     * word/time vector. This preserves Apple-source precedence without creating synthetic
     * native words or inheriting an incompatible pronunciation timeline.
     */
    fun hasCompatibleOfficialWordTiming(
        mainWordBegins: List<Int>,
        pronunciationWordBegins: List<Int>,
    ): Boolean {
        val main = mainWordBegins.filter { it >= 0 }.distinct()
        val pronunciation = pronunciationWordBegins.filter { it >= 0 }.toHashSet()
        return main.isNotEmpty() && pronunciation.isNotEmpty() &&
            main.all(pronunciation::contains)
    }

    /** Never fabricate Hangul timing from token counts or word widths. */
    fun displaySegments(
        pronunciation: String,
        mainWordTexts: List<String>,
        alignedWords: List<LyricWordPronunciation>? = null,
    ): List<String> {
        if (mainWordTexts.isEmpty() || hasOrphanHangulJamo(pronunciation))
            return emptyList()
        val groupedTokens = pronunciation.trim().split(Regex("\\s+"))
            .filter(String::isNotEmpty)
        val tokens = groupedTokens
        if (tokens.isEmpty()) return emptyList()

        if (RomanizationPolicy.isHangulPronunciation(pronunciation)) {
            return verifiedNativeSegments(pronunciation, mainWordTexts, alignedWords)
                ?: emptyList()
        }

        return distributeByNativeWordWeight(tokens, mainWordTexts)
    }

    private fun distributeByNativeWordWeight(
        tokens: List<String>,
        mainWordTexts: List<String>,
        separator: String = " ",
    ): List<String> {
        val measuredWeights = mainWordTexts.map(::pronunciationUnitCount)
        val weights = if (measuredWeights.any { it > 0 }) {
            measuredWeights
        } else {
            List(mainWordTexts.size) { 1 }
        }
        val totalWeight = weights.sum()
        var consumedWeight = 0
        return weights.map { weight ->
            val tokenStart = consumedWeight * tokens.size / totalWeight
            consumedWeight += weight
            val tokenEnd = consumedWeight * tokens.size / totalWeight
            tokens.subList(tokenStart, tokenEnd).joinToString(separator)
        }
    }

    private fun String.hangulOnly(): String = filter { it in '가'..'힣' }

    /** A partially composed Korean reading is neither valid Hangul phonetics
     * nor Latin romanization. Keep old/corrupt cache entries from acquiring
     * fabricated per-word placement or timing in the legacy path. */
    fun hasOrphanHangulJamo(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            val point = Character.codePointAt(text, index)
            if (Character.UnicodeScript.of(point) == Character.UnicodeScript.HANGUL &&
                point !in 0xAC00..0xD7A3
            ) return true
            index += Character.charCount(point)
        }
        return false
    }

    fun shouldUseLineTextOnly(pronunciation: String, mainWordCount: Int): Boolean =
        mainWordCount > 0 && RomanizationPolicy.isHangulPronunciation(pronunciation) &&
            pronunciation.trim().split(Regex("\\s+")).count(String::isNotBlank) != mainWordCount

    private fun pronunciationUnitCount(text: String): Int {
        val visibleText = text.replace(HTML_TAG, " ").trim()
        if (visibleText.isEmpty()) return 0

        var eastAsianCharacters = 0
        var hasLetterOrDigit = false
        var index = 0
        while (index < visibleText.length) {
            val codePoint = visibleText.codePointAt(index)
            if (Character.isLetterOrDigit(codePoint)) {
                hasLetterOrDigit = true
                when (Character.UnicodeScript.of(codePoint)) {
                    Character.UnicodeScript.HAN,
                    Character.UnicodeScript.HIRAGANA,
                    Character.UnicodeScript.KATAKANA,
                    Character.UnicodeScript.HANGUL -> eastAsianCharacters++
                    else -> Unit
                }
            }
            index += Character.charCount(codePoint)
        }
        return eastAsianCharacters.takeIf { it > 0 } ?: if (hasLetterOrDigit) 1 else 0
    }

    fun selectLanguage(
        systemMatch: String?,
        appleLanguages: List<String>,
        onlineFallbackLanguage: String?,
        hangulFirst: Boolean = false,
    ): String? {
        val official = AppleNativePronunciationLanguagePolicy.preferredOfficial(
            listOfNotNull(systemMatch) + appleLanguages, hangulFirst,
        )
        val fallback = onlineFallbackLanguage.normalizedLatinLanguage()
        return official ?: fallback
    }

    private fun String?.normalizedLatinLanguage(): String? =
        this?.trim()?.takeIf {
            it.isNotEmpty() && RomanizationPolicy.isLatinLanguageTag(it)
        }

    private val HTML_TAG = Regex("<[^>]*>")
}

internal enum class ApplePronunciationWordTrack {
    OFFICIAL,
    MAIN_LINE_TIMING,
    HIDDEN,
}

internal enum class ApplePronunciationPresentationMode {
    OFFICIAL,
    ALIGNED_WORDS,
    LINE_WIDE,
    LEGACY_LATIN,
    HIDDEN,
}

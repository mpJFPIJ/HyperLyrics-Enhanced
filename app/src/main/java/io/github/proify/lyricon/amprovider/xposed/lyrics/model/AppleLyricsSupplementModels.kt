/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.amprovider.xposed

import com.juren233.hyperlyricsenhanced.lyric.model.LyricWordPronunciation
import com.juren233.hyperlyricsenhanced.root.aitrans.AppleNativeReadingProjection
import com.juren233.hyperlyricsenhanced.common.lyric.RomanizationPolicy
import java.lang.ref.WeakReference

internal data class ApplePronunciationContext(
    val songId: String?,
    val pronunciationLanguages: List<String>,
)

internal enum class AppleNativeSupplementTrack {
    PRONUNCIATION,
    TRANSLATION,
}

internal data class ApplePronunciationRenderPlan(
    val pronunciation: String,
    val alignedWords: List<LyricWordPronunciation>? = null,
    /** Dormant, exact source/song/revision fallback. Only used if the actual
     * native render vector becomes ambiguous AFTER getter-side validation. */
    val lateLineWideFallback: AppleLineWidePronunciationPayload? = null,
    val lateFallbackOwner: ApplePronunciationRenderOwner? = null,
)

/** The native adapter position is meaningful only within its real adapter.
 * Weak references prevent a pending vector plan from retaining old holders. */
internal class ApplePronunciationRenderOwner private constructor(
    private val binding: WeakReference<AppleLyricsBindingDiagnosticContext>,
    private val holder: WeakReference<Any>,
    private val adapter: WeakReference<Any>,
    private val position: Int,
) {
    fun matches(context: AppleLyricsBindingDiagnosticContext?): Boolean =
        context != null && binding.get() === context && context.position == position &&
            holder.get() != null && holder.get() === context.holder &&
            adapter.get() != null && adapter.get() === context.adapterInstance

    companion object {
        fun fromBinding(context: AppleLyricsBindingDiagnosticContext?): ApplePronunciationRenderOwner? {
            val owner = context?.holder ?: return null
            val adapter = context.adapterInstance ?: return null
            val position = context.position?.takeIf { it >= 0 } ?: return null
            return ApplePronunciationRenderOwner(
                WeakReference(context), WeakReference(owner), WeakReference(adapter), position,
            )
        }
    }
}

internal object ApplePronunciationRenderFailurePolicy {
    fun currentFallback(
        plan: ApplePronunciationRenderPlan,
        songId: String?,
        revision: Long,
        binding: AppleLyricsBindingDiagnosticContext?,
        sourcePriority: Int,
        hangulVisible: Boolean,
    ): AppleLineWidePronunciationPayload? = plan.lateLineWideFallback?.takeIf { payload ->
        hangulVisible && !songId.isNullOrBlank() && payload.songId == songId &&
            payload.sourcePriority == sourcePriority &&
            payload.revision == revision && binding?.songId == songId &&
            binding?.presentationRevision == revision &&
            plan.lateFallbackOwner?.matches(binding) == true
    }

    /** A genuine early probe has no complete readable source vector yet.
     * A fully populated Hangul vector with no mapped segments cannot later
     * borrow guessed sounds from a different word clock. */
    fun hasUnmappablePopulatedVector(
        pronunciation: String,
        reportedWords: Int,
        enumeratedWords: Int,
        nativeTexts: List<String>,
    ): Boolean = RomanizationPolicy.isHangulPronunciation(pronunciation) &&
        reportedWords in 1..ApplePronunciationWordRenderMapPolicy.MAX_NATIVE_WORDS &&
        enumeratedWords == reportedWords && nativeTexts.isNotEmpty() &&
        nativeTexts.all(String::isNotBlank)
}

internal data class ApplePronunciationWordRenderContext(
    val displayTextByWord: Map<ApplePronunciationWordKey, String>,
    val wordIdMethod: String,
    val beginMethod: String,
    val endMethod: String,
) {
    /** 仅当当前对象属于本次发音渲染计划时返回覆盖文本。 */
    fun displayText(word: Any?): String? {
        val key = applePronunciationWordKey(
            word = word,
            wordIdMethod = wordIdMethod,
            beginMethod = beginMethod,
            endMethod = endMethod,
        ) ?: return null
        return displayTextByWord[key]
    }
}

internal data class ApplePronunciationWordKey(
    val wordId: Int,
    val begin: Int,
    val end: Int,
)

/** A reading cell must have one unambiguous native object owner. JavaCPP can
 * recreate wrappers for the SAME word; it cannot distinguish two DIFFERENT
 * cells that expose an identical (wordId, begin, end) triple. A plain Map
 * assignment would silently replace the earlier cell's Korean phonetics. */
internal object ApplePronunciationWordRenderMapPolicy {
    const val MAX_NATIVE_WORDS = 256

    fun hasUnambiguousOwnership(
        wordKeys: List<ApplePronunciationWordKey?>,
        expectedWordCount: Int = wordKeys.size,
        /** Caller verified BOTH Apple's whitespace flag and blank raw text. */
        blankWhitespaceIndices: Set<Int> = emptySet(),
    ): Boolean {
        if (expectedWordCount !in 1..MAX_NATIVE_WORDS ||
            wordKeys.size != expectedWordCount || wordKeys.any { it == null }
        ) return false
        val firstOwners = HashMap<ApplePronunciationWordKey, Int>(wordKeys.size)
        wordKeys.forEachIndexed { index, nullableKey ->
            val key = requireNotNull(nullableKey)
            val previous = firstOwners.putIfAbsent(key, index)
            if (previous != null &&
                (previous !in blankWhitespaceIndices || index !in blankWhitespaceIndices)
            ) return false
        }
        return true
    }

    fun build(
        allWords: List<ApplePronunciationWordKey?>,
        contentWords: List<ApplePronunciationWordKey?>,
        segments: List<String>,
        expectedWordCount: Int = allWords.size,
        blankWhitespaceIndices: Set<Int> = emptySet(),
    ): Map<ApplePronunciationWordKey, String>? {
        if (!hasUnambiguousOwnership(allWords, expectedWordCount, blankWhitespaceIndices) ||
            contentWords.size != segments.size
        ) return null
        val allKeys = allWords.toHashSet()
        if (contentWords.any { it == null || it !in allKeys } ||
            contentWords.toSet().size != contentWords.size
        ) return null
        val display = LinkedHashMap<ApplePronunciationWordKey, String>(allWords.size)
        allWords.forEach { key -> display[requireNotNull(key)] = "" }
        contentWords.forEachIndexed { index, key ->
            display[requireNotNull(key)] = segments[index]
        }
        return display
    }

    /** Once the getter has already returned its native vector, the fallback
     * may only be inserted if EVERY pronunciation cell can be suppressed in
     * that SAME render stack. Distinct cells sharing a key are all silenced;
     * unknown keys or incomplete snapshots cannot guarantee this. */
    fun silentFallback(
        allWords: List<ApplePronunciationWordKey?>,
        expectedWordCount: Int,
    ): Map<ApplePronunciationWordKey, String>? {
        if (expectedWordCount !in 1..MAX_NATIVE_WORDS ||
            allWords.size != expectedWordCount || allWords.any { it == null }
        ) return null
        return allWords.filterNotNull().associateWith {
            AppleNativeReadingProjection.EMPTY_PRONUNCIATION_CELL
        }
    }
}

/** JavaCPP 可能重复创建 wrapper，因此使用 native word 的稳定字段匹配渲染文本。 */
internal fun applePronunciationWordKey(
    word: Any?,
    wordIdMethod: String,
    beginMethod: String,
    endMethod: String,
): ApplePronunciationWordKey? {
    word ?: return null
    return runCatching {
        ApplePronunciationWordKey(
            wordId = (AppleReflection.call(word, wordIdMethod) as Number).toInt(),
            begin = (AppleReflection.call(word, beginMethod) as Number).toInt(),
            end = (AppleReflection.call(word, endMethod) as Number).toInt(),
        )
    }.getOrNull()
}

internal data class AppleLyricsLanguageParts(
    val normalized: String,
    val language: String,
    val script: String?,
    val region: String?,
)

package io.github.proify.lyricon.amprovider.xposed

import com.juren233.hyperlyricsenhanced.root.aitrans.JapaneseToHangul

/** Read-only copies of Apple Music's actual main-word timing values, in milliseconds. */
internal data class AppleTimedSourceWord(
    val text: String,
    val beginMs: Long,
    val endMs: Long,
)

/** Original UTF-16 offsets are inherited from the locally validated Japanese tokenizer. */
internal data class ApplePronunciationSourceToken(
    val sourceStart: Int,
    val sourceEnd: Int,
    val hangul: String,
    val sourceText: String? = null,
)

/** An entire verified phonetic token, or a coarse native line interval. */
internal data class AppleTimedReadingUnit(
    val start: Int,
    val end: Int,
    val beginMs: Long,
    val endMs: Long,
    // Original visible native word index; -1 if several words or a line share this window.
    val sourceWordIndex: Int = -1,
    val isWholeLine: Boolean = false,
    // A word with one native clock may occupy two *verified* visual rows.
    // Retain its entire Hangul reading for a continuous pixel-width sweep;
    // sweepStartOffset locates this row's first character within that word.
    val sweepFullReading: String? = null,
    val sweepStartOffset: Int = 0,
)

/** Content-free proof categories for one actual karaoke timing occurrence.
 * A word-owned clock is stronger than a verified sound group whose window
 * spans native cells; neither may be inferred from a coarse whole-line sweep. */
internal data class AppleTimedReadingCoverage(
    val syllables: Int,
    val nativeWordSyllables: Int,
    val groupedClockSyllables: Int,
    val coarseClockSyllables: Int,
    val unownedSyllables: Int,
)

/** The native lyric occurrence's lifetime, separate from its proven word
 * clocks. It never assigns a timestamp to an unverified Hangul syllable. */
internal data class AppleTimedReadingOccurrenceWindow(
    val beginMs: Long,
    val endMs: Long,
)

/** Diagnostic-only classification. It never changes the selected words,
 * paints, native timestamps or fallback layout. Multiple owners are UNKNOWN,
 * not evidence that either one is the correct original word. */
internal object AppleTimedReadingCoveragePolicy {
    fun summarize(
        pronunciation: String,
        units: List<AppleTimedReadingUnit>,
    ): AppleTimedReadingCoverage {
        var total = 0
        var nativeWord = 0
        var grouped = 0
        var coarse = 0
        var unowned = 0
        for (index in pronunciation.indices) {
            if (pronunciation[index] !in '가'..'힣') continue
            total++
            var owner: AppleTimedReadingUnit? = null
            var ambiguous = false
            for (unit in units) {
                if (unit.start < 0 || unit.end > pronunciation.length ||
                    unit.end <= unit.start || unit.beginMs < 0L ||
                    unit.endMs <= unit.beginMs ||
                    index < unit.start || index >= unit.end
                ) continue
                if (owner != null) {
                    ambiguous = true
                    break
                }
                owner = unit
            }
            when {
                ambiguous -> unowned++
                owner == null -> unowned++
                owner.isWholeLine -> coarse++
                owner.sourceWordIndex >= 0 -> nativeWord++
                else -> grouped++
            }
        }
        return AppleTimedReadingCoverage(total, nativeWord, grouped, coarse, unowned)
    }
}

/** Never fabricate Korean syllable boundaries from Japanese character lengths. */
internal object AppleTimedPronunciationHighlightPolicy {
    private data class LocatedWord(
        val sourceStart: Int,
        val sourceEnd: Int,
        val beginMs: Long,
        val endMs: Long,
        val nativeIndex: Int,
    )

    private data class LocatedSound(
        val sourceStart: Int,
        val sourceEnd: Int,
        val readingStart: Int,
        val readingEnd: Int,
    )

    private data class LiteralKanaAnchor(
        val sourceStart: Int,
        val sourceEnd: Int,
        val sound: String,
    )

    /** Keep complete Unicode code points while retaining UTF-16 source offsets.
     * Char.isLetterOrDigit() silently drops supplementary Japanese Han glyphs. */
    private fun contentOffsets(text: String): List<Int> = buildList {
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val width = Character.charCount(codePoint)
            if (appleIsLyricSourceCodePoint(codePoint)) {
                for (part in 0 until width) add(index + part)
            }
            index += width
        }
    }

    private fun contentText(text: String): String = appleLyricSourceKey(text)

    // Both passes respect order. If the earliest and latest legal placements
    // disagree, a repeated word cannot be attributed to one occurrence.
    private fun uniqueOffsets(text: String, parts: List<String>): List<Int?> {
        var cursor = 0
        val first = IntArray(parts.size)
        for ((index, part) in parts.withIndex()) {
            val start = text.indexOf(part, cursor)
            if (start < 0) return List(parts.size) { null }
            first[index] = start
            cursor = start + part.length
        }
        val offsets = MutableList<Int?>(parts.size) { null }
        cursor = text.length
        for (index in parts.indices.reversed()) {
            val part = parts[index]
            val start = text.lastIndexOf(part, cursor - part.length)
            if (start == first[index]) offsets[index] = start
            cursor = start
        }
        return offsets
    }

    private fun locateWords(source: String, words: List<AppleTimedSourceWord>): List<LocatedWord> {
        val content = words.mapIndexedNotNull { index, word ->
            val letters = contentText(word.text)
            if (letters.isEmpty()) null else index to letters
        }
        // Untimed cells still occupy source text and native view indices.
        val offsets = uniqueOffsets(source, content.map { it.second })
        return content.mapIndexedNotNull { index, (nativeIndex, letters) ->
            val start = offsets[index] ?: return@mapIndexedNotNull null
            val word = words[nativeIndex]
            if (word.beginMs < 0 || word.endMs <= word.beginMs) return@mapIndexedNotNull null
            LocatedWord(start, start + letters.length, word.beginMs, word.endMs, nativeIndex)
        }
    }

    private fun locateSounds(
        source: String, readingLetters: String, spans: List<ApplePronunciationSourceToken>,
    ): List<LocatedSound> {
        if (!appleOnlyHangulSoundLetters(readingLetters) ||
            spans.any { !appleOnlyHangulSoundLetters(it.hangul) }
        ) return emptyList()
        val sourceOffsets = IntArray(source.length + 1)
        val validBoundary = BooleanArray(source.length + 1) { true }
        var sourceIndex = 0
        while (sourceIndex < source.length) {
            val codePoint = source.codePointAt(sourceIndex)
            val width = Character.charCount(codePoint)
            val accepted = appleIsLyricSourceCodePoint(codePoint)
            if (width == 2) validBoundary[sourceIndex + 1] = false
            if (appleIsJapaneseVoicingMark(codePoint)) validBoundary[sourceIndex] = false
            for (part in 1..width) {
                sourceOffsets[sourceIndex + part] = sourceOffsets[sourceIndex] +
                    (if (accepted) part else 0)
            }
            sourceIndex += width
        }
        var previousEnd = 0
        val parts = spans.map { span ->
            if (span.sourceStart < previousEnd || span.sourceEnd <= span.sourceStart ||
                span.sourceEnd > source.length ||
                !validBoundary[span.sourceStart] || !validBoundary[span.sourceEnd] ||
                // A source-less token carries no proof that its word clock
                // belongs to this lyric, even when its sound happens to fit.
                span.sourceText == null ||
                source.substring(span.sourceStart, span.sourceEnd) != span.sourceText ||
                !appleHasSpokenSourceBase(span.sourceText) ||
                sourceOffsets[span.sourceStart] == sourceOffsets[span.sourceEnd]
            ) return emptyList()
            previousEnd = span.sourceEnd
            contentText(span.hangul).ifEmpty { return emptyList() }
        }
        val offsets = uniqueOffsets(readingLetters, parts)
        return spans.mapIndexedNotNull { i, span ->
            val start = offsets[i] ?: return@mapIndexedNotNull null
            LocatedSound(sourceOffsets[span.sourceStart], sourceOffsets[span.sourceEnd],
                start, start + parts[i].length)
        }
    }

    private fun literalKanaSounds(
        source: String, reading: String, words: List<AppleTimedSourceWord>,
    ): List<LocatedSound> {
        if (!AppleInterleavedReadingPolicy.canDeriveKanaRows(source, reading)) return emptyList()
        val sourceLetters = contentText(source)
        val readingLetters = contentText(reading)
        var sourceCursor = 0
        var readingCursor = 0
        val sounds = mutableListOf<LocatedSound>()
        for (word in words) {
            val letters = contentText(word.text)
            if (letters.isEmpty()) continue
            if (!sourceLetters.startsWith(letters, sourceCursor)) return emptyList()
            val sound = JapaneseToHangul.fromKana(word.text)?.filter(Char::isLetterOrDigit)
            // The prolonged vowel mark can be a source-bearing native cell
            // with NO phonetic syllable of its own. The whole-source Kana
            // check above independently proves that it is silent; never
            // discard its neighboring real word clocks on that account.
            if (sound.isNullOrEmpty() && letters.isNotEmpty() &&
                letters.all { it == 'ー' || it == 'ｰ' }
            ) {
                sourceCursor += letters.length
                continue
            }
            if (sound.isNullOrEmpty() || !readingLetters.startsWith(sound, readingCursor)) {
                return emptyList()
            }
            sounds += LocatedSound(sourceCursor, sourceCursor + letters.length,
                readingCursor, readingCursor + sound.length)
            sourceCursor += letters.length
            readingCursor += sound.length
        }
        // Requiring complete coverage also disambiguates repeated native words.
        return if (sourceCursor == sourceLetters.length && readingCursor == readingLetters.length)
            sounds else emptyList()
    }

    /** Candidate Kana words for merging with source-authenticated spans ONLY.
     * A unique Hangul substring by itself is not word ownership in a mixed
     * Kanji line: 愛/ﾊ/花 with 아이와하나 otherwise attributes 花's 하 to ﾊ.
     * mergeVerifiedAndLiteralKana accepts these candidates only when their
     * union with verified spans completely covers BOTH source and sound. */
    private fun partialLiteralKanaSounds(
        source: String,
        reading: String,
        nativeWords: List<AppleTimedSourceWord>,
    ): List<LocatedSound> {
        val sourceLetters = contentText(source)
        val readingLetters = contentText(reading)
        // Pure-Kana transcription already has a stronger all-or-nothing
        // proof. Never recover a partial subword after that proof failed.
        if (JapaneseToHangul.fromKana(source) != null) return emptyList()
        if (nativeWords.isEmpty() || sourceLetters.isEmpty() || readingLetters.isEmpty() ||
            !appleOnlyHangulSoundLetters(readingLetters) ||
            nativeWords.joinToString("") { contentText(it.text) } != sourceLetters
        ) return emptyList()
        // The host may put a voicing mark, the second half of a Kana digraph,
        // a nasal final, or a long-vowel continuation in the NEXT native
        // word. Then the previous Kana cell's standalone sound is not a
        // real source/phonetic word boundary.
        // Reject this partial proof for the complete line, including mixed
        // Kanji lyrics where the all-Kana whole-line guard cannot help.
        for (index in 1 until nativeWords.size) {
            val first = nativeWords[index].text.firstOrNull()
            if (first != null && (appleIsJapaneseVoicingMark(first.code) ||
                    first in "ゃゅょぁぃぅぇぉっャュョァィゥェォッｧｨｩｪｫｬｭｮｯんンうウーｰ"
                )
            ) return emptyList()
            // A trailing small tsu chooses its coda from the NEXT consonant.
            // Transcribing the preceding word alone guesses that consonant.
            val last = nativeWords[index - 1].text.lastOrNull()
            if (last != null && last in "っッｯ") return emptyList()
        }

        val anchors = mutableListOf<LiteralKanaAnchor>()
        var sourceCursor = 0
        for (word in nativeWords) {
            val letters = contentText(word.text)
            val end = sourceCursor + letters.length
            // は and へ are context-dependent Japanese particles. Even when
            // the Hangul line contains a uniquely placed 하/헤, that spelling
            // does not independently prove the native cell's spoken sound.
            if (letters.isNotEmpty() && word.beginMs >= 0L && word.endMs > word.beginMs &&
                word.text.none { it == 'は' || it == 'へ' }
            ) {
                val sound = JapaneseToHangul.fromKana(word.text)
                    ?.filter { it in '가'..'힣' }
                if (!sound.isNullOrEmpty()) {
                    anchors += LiteralKanaAnchor(sourceCursor, end, sound)
                }
            }
            sourceCursor = end
        }
        if (anchors.isEmpty()) return emptyList()

        val positions = uniqueOffsets(readingLetters, anchors.map { it.sound })
        if (positions.any { it == null }) return emptyList()
        val proof = ArrayList<LocatedSound>(anchors.size)
        var previousSourceEnd = 0
        var previousReadingEnd = 0
        anchors.forEachIndexed { index, anchor ->
            val readingStart = positions[index] ?: return emptyList()
            // A content-bearing Japanese gap cannot be silently skipped by
            // the selected reading, nor may it borrow another Kana sound.
            if ((anchor.sourceStart > previousSourceEnd) !=
                (readingStart > previousReadingEnd)
            ) return emptyList()
            proof += LocatedSound(
                anchor.sourceStart, anchor.sourceEnd,
                readingStart, readingStart + anchor.sound.length,
            )
            previousSourceEnd = anchor.sourceEnd
            previousReadingEnd = readingStart + anchor.sound.length
        }
        if ((previousSourceEnd < sourceLetters.length) !=
            (previousReadingEnd < readingLetters.length)
        ) return emptyList()
        return proof
    }

    /** A literal Kana match can supplement verified provider spans only when
     * their union proves EVERY source/sound interval. A leftover Kanji sound
     * gap can contain the same syllables as a candidate Kana word; merely
     * checking that both gaps are nonempty was insufficient provenance. */
    private fun mergeVerifiedAndLiteralKana(
        verified: List<LocatedSound>, literal: List<LocatedSound>,
        sourceLength: Int, readingLength: Int,
    ): List<LocatedSound> {
        if (verified.isEmpty() || literal.isEmpty()) return verified
        val additions = literal.filter { kana ->
            verified.none { span ->
                (kana.sourceStart < span.sourceEnd && span.sourceStart < kana.sourceEnd) ||
                    (kana.readingStart < span.readingEnd &&
                        span.readingStart < kana.readingEnd)
            }
        }
        if (additions.isEmpty()) return verified
        val combined = (verified + additions).sortedBy { it.sourceStart }
        if (combined.zipWithNext().any { (left, right) ->
                left.sourceEnd > right.sourceStart || left.readingEnd > right.readingStart
            }
        ) return verified
        // With any unproved source/sound content remaining, a unique Kana
        // substring could have been taken from the neighboring unknown Kanji.
        // Existing verified spans stay usable even when additions are denied.
        var sourceCursor = 0
        var readingCursor = 0
        for (sound in combined) {
            if (sound.sourceStart != sourceCursor ||
                sound.readingStart != readingCursor
            ) return verified
            sourceCursor = sound.sourceEnd
            readingCursor = sound.readingEnd
        }
        if (sourceCursor != sourceLength || readingCursor != readingLength) return verified
        return combined
    }

    // A dictionary token can contain more than one native word. Its original
    // sound anchors both ends of any finer mapping. A mixed Kanji+kana token
    // can split only if independently readable fragments prove *every*
    // syllable and Apple's individual clocks are ordered and nonoverlapping.
    // Adjacent clocks (end == next begin) are still TWO real word clocks;
    // requiring an audible rest here unnecessarily collapsed exact ownership.
    private fun splitVerifiedKana(
        source: String,
        readingLetters: String,
        sounds: List<LocatedSound>,
        words: List<LocatedWord>,
        nativeWords: List<AppleTimedSourceWord>,
    ): List<LocatedSound> {
        // Exact full-source native order proves SOURCE boundaries even when a
        // particular native word has no clock. Keep that untimed cell only
        // for phonetic segmentation; verifiedUnits() below can still assign
        // a timestamp exclusively to the OTHER, genuinely timed word.
        // If native source order is incomplete, retain the older, stricter
        // path limited to independently located timed words.
        val sourceCellsForSound = if (
            nativeWords.joinToString("") { contentText(it.text) } == contentText(source)
        ) buildList {
            var cursor = 0
            nativeWords.forEachIndexed { index, native ->
                val length = contentText(native.text).length
                if (length == 0) return@forEachIndexed
                add(LocatedWord(
                    cursor, cursor + length, native.beginMs, native.endMs, index,
                ))
                cursor += length
            }
        } else words
        val wordsByStart = sourceCellsForSound.associateBy { it.sourceStart }
        val sourceOffsets = contentOffsets(source)
        return sounds.flatMap { sound ->
            val first = wordsByStart[sound.sourceStart]
            if (first == null || first.sourceEnd >= sound.sourceEnd) return@flatMap listOf(sound)
            val cells = mutableListOf<LocatedWord>()
            var cursor = sound.sourceStart
            while (cursor < sound.sourceEnd) {
                val word = wordsByStart[cursor] ?: return@flatMap listOf(sound)
                if (word.sourceEnd > sound.sourceEnd) return@flatMap listOf(sound)
                cells += word
                cursor = word.sourceEnd
            }
            val nativeCells = cells.map { nativeWords[it.nativeIndex] }
            val fragment = source.substring(sourceOffsets[sound.sourceStart],
                sourceOffsets[sound.sourceEnd - 1] + 1)
            val expected = readingLetters.substring(sound.readingStart, sound.readingEnd)
            val finer = literalKanaSounds(fragment, expected, nativeCells)
            if (finer.isNotEmpty()) finer.map { local ->
                LocatedSound(sound.sourceStart + local.sourceStart, sound.sourceStart + local.sourceEnd,
                    sound.readingStart + local.readingStart, sound.readingStart + local.readingEnd)
            } else if (cells.filter { it.beginMs >= 0L && it.endMs > it.beginMs }
                    .zipWithNext().all { (left, right) ->
                    right.beginMs >= left.endMs && right.endMs >= left.endMs
                }
            ) {
                // Word matching uses compact source letters, but phonetic
                // proof must retain the actual source separators. Removing
                // the space in こ う turns it into こう and incorrectly lends
                // the missing 우 to an adjacent Han character's clock. Also
                // works when Apple omits that separator in its word getter.
                val sourceFragments = cells.map { cell ->
                    source.substring(
                        sourceOffsets[cell.sourceStart],
                        sourceOffsets[cell.sourceEnd - 1] + 1,
                    )
                }
                val verified = AppleInterleavedReadingPolicy.verifiedFragmentSounds(
                    sourceFragments, expected,
                ) ?: return@flatMap listOf(sound)
                var readingCursor = sound.readingStart
                cells.zip(verified).map { (word, token) ->
                    val start = readingCursor
                    readingCursor += token.length
                    LocatedSound(word.sourceStart, word.sourceEnd, start, readingCursor)
                }.takeIf { readingCursor == sound.readingEnd } ?: listOf(sound)
            } else {
                listOf(sound)
            }
        }
    }

    // Advance the shorter source interval until BOTH representations end at
    // the same boundary. This also covers several dictionary tokens in one
    // native cell. Missing source letters, reading letters or clocks break a group.
    private fun verifiedUnits(
        words: List<LocatedWord>, sounds: List<LocatedSound>, readingOffsets: List<Int>,
    ): List<AppleTimedReadingUnit> {
        val wordsByStart = words.associateBy { it.sourceStart }
        val soundsByStart = sounds.associateBy { it.sourceStart }
        val units = mutableListOf<AppleTimedReadingUnit>()
        for (firstSound in sounds) {
            val firstWord = wordsByStart[firstSound.sourceStart] ?: continue
            var word = firstWord
            var sound = firstSound
            while (sound.sourceEnd != word.sourceEnd) {
                if (sound.sourceEnd < word.sourceEnd) {
                    val next = soundsByStart[sound.sourceEnd] ?: break
                    if (next.readingStart != sound.readingEnd) break
                    sound = next
                } else {
                    val next = wordsByStart[word.sourceEnd] ?: break
                    // Never infer a continuous token clock across a native rest
                    // or a reversed timestamp.
                    if (next.beginMs < word.beginMs || next.beginMs > word.endMs ||
                        next.endMs < word.endMs
                    ) break
                    word = next
                }
            }
            if (word.sourceEnd == sound.sourceEnd) {
                units += AppleTimedReadingUnit(
                    start = readingOffsets[firstSound.readingStart],
                    end = readingOffsets[sound.readingEnd - 1] + 1,
                    beginMs = firstWord.beginMs,
                    endMs = word.endMs,
                    sourceWordIndex = if (firstWord === word) word.nativeIndex else -1,
                )
            }
        }
        return units
    }

    fun units(
        sourceText: String,
        pronunciation: String,
        timedWords: List<AppleTimedSourceWord>,
        phoneticSpans: List<ApplePronunciationSourceToken> = emptyList(),
        lineBeginMs: Long? = null,
        lineEndMs: Long? = null,
    ): List<AppleTimedReadingUnit> {
        val source = contentText(sourceText)
        val readingOffsets = contentOffsets(pronunciation)
        if (source.isEmpty() || readingOffsets.isEmpty()) return emptyList()
        val words = locateWords(source, timedWords)
        if (words.isNotEmpty()) {
            // A whole-source Kana transcription independently proves every
            // native cell's sound. A stale or partial optional provider token
            // must not hide that stronger proof or replace its complete
            // reading with a misleading substring of the same Hangul line.
            val wholeKana = literalKanaSounds(sourceText, pronunciation, timedWords)
            val sounds = if (wholeKana.isNotEmpty()) wholeKana
            else if (phoneticSpans.isEmpty()) {
                // Mixed-Han substring uniqueness cannot authenticate clocks.
                emptyList()
            } else {
                val letters = contentText(pronunciation)
                val anchored = locateSounds(sourceText, letters, phoneticSpans)
                val verified = splitVerifiedKana(
                    sourceText, letters, anchored, words, timedWords,
                )
                mergeVerifiedAndLiteralKana(
                    verified, partialLiteralKanaSounds(sourceText, pronunciation, timedWords),
                    source.length, letters.length,
                )
            }
            val verified = verifiedUnits(words, sounds, readingOffsets)
            if (verified.isNotEmpty()) return verified
        }

        // A stale/inconsistent line getter cannot create a coarse clock in a
        // different playback occurrence from the native words. Use the same
        // validated lifetime as activeVariant's owner instead.
        val window = occurrenceWindow(
            sourceText, timedWords, lineBeginMs, lineEndMs,
        ) ?: return emptyList()
        return listOf(AppleTimedReadingUnit(
            start = readingOffsets.first(),
            end = readingOffsets.last() + 1,
            beginMs = window.beginMs,
            endMs = window.endMs,
            isWholeLine = true,
        ))
    }

    fun progress(positionMs: Long, unit: AppleTimedReadingUnit): Float = when {
        positionMs <= unit.beginMs -> 0f
        positionMs >= unit.endMs -> 1f
        else -> (positionMs - unit.beginMs).toFloat() /
            (unit.endMs - unit.beginMs).toFloat()
    }

    /** The actual speaking intervals are intentionally sparse. The scheduler
     * may slow down between native words, but the already sung reading glyphs
     * must remain painted during that rest. */
    private inline fun uniqueVariant(
        variants: List<List<AppleTimedReadingUnit>>,
        matches: (Int, List<AppleTimedReadingUnit>) -> Boolean,
    ): Int? {
        var found = -1
        for (index in variants.indices) {
            if (!matches(index, variants[index])) continue
            // Repeated choruses are separate native occurrences. When both
            // claim this playback position, their ordering in a cached list
            // is not source-clock evidence of which one owns the glyphs.
            if (found != -1) return null
            found = index
        }
        return found.takeIf { it >= 0 }
    }

    fun speakingVariant(
        positionMs: Long,
        variants: List<List<AppleTimedReadingUnit>>,
    ): Int? = uniqueVariant(variants) { _, timed ->
        // A partial verified map can contain an unknown interval between two
        // real source words. It is not evidence of continuous singing.
        hasSpeakingUnit(positionMs, timed)
    }

    /** Sampling cadence only needs evidence that *some* native word speaks.
     * Unlike foreground ownership it must remain true for overlapping
     * ambiguous chorus clocks, so paint can recover promptly when they part. */
    fun hasSpeakingUnit(positionMs: Long, units: List<AppleTimedReadingUnit>): Boolean =
        units.any { positionMs >= it.beginMs && positionMs < it.endMs }

    /** This also runs in the visible 16-ms paint pulse. `zipWithNext()`
     * constructed a new List<Pair> for every repeated chorus on every
     * sample, although validating successive native clocks needs no list. */
    private fun orderedNativeClocks(timed: List<AppleTimedReadingUnit>): Boolean {
        if (timed.isEmpty()) return false
        var previousBegin = Long.MIN_VALUE
        var previousEnd = Long.MIN_VALUE
        for (unit in timed) {
            if (unit.beginMs < 0L || unit.endMs <= unit.beginMs ||
                unit.beginMs < previousBegin || unit.endMs < previousEnd
            ) return false
            previousBegin = unit.beginMs
            previousEnd = unit.endMs
        }
        return true
    }

    /** Real native line windows may outlast the few independently provable
     * Kana words on a mixed Kanji line. Prefer the native line getter for
     * the first occurrence; otherwise derive a lifetime only from a fully
     * reproduced, consistently timed native source-word vector. */
    fun occurrenceWindow(
        sourceText: String,
        timedWords: List<AppleTimedSourceWord>,
        lineBeginMs: Long? = null,
        lineEndMs: Long? = null,
    ): AppleTimedReadingOccurrenceWindow? {
        val source = contentText(sourceText)
        val sourceWords = timedWords.filter { contentText(it.text).isNotEmpty() }
        val complete = source.isNotEmpty() &&
            timedWords.joinToString("") { contentText(it.text) } == source
        var validNative = complete && sourceWords.isNotEmpty()
        var previousBegin = Long.MIN_VALUE
        var previousEnd = Long.MIN_VALUE
        for (word in sourceWords) {
            if (word.beginMs < 0L || word.endMs <= word.beginMs ||
                word.beginMs < previousBegin || word.endMs < previousEnd
            ) validNative = false
            previousBegin = word.beginMs
            previousEnd = word.endMs
        }
        val nativeWindow = if (validNative) AppleTimedReadingOccurrenceWindow(
            sourceWords.first().beginMs, sourceWords.last().endMs,
        ) else null
        val hostWindow = if (lineBeginMs != null && lineEndMs != null &&
            lineBeginMs >= 0L && lineEndMs > lineBeginMs
        ) AppleTimedReadingOccurrenceWindow(lineBeginMs, lineEndMs) else null
        val hostContainsKnownWords = hostWindow?.let { window ->
            sourceWords.all { word ->
                word.beginMs < 0L || word.endMs <= word.beginMs ||
                    (window.beginMs <= word.beginMs && window.endMs >= word.endMs)
            }
        } == true
        return if (hostWindow != null && hostContainsKnownWords && (nativeWindow == null ||
                    (hostWindow.beginMs <= nativeWindow.beginMs &&
                        hostWindow.endMs >= nativeWindow.endMs)
                )
        ) hostWindow else nativeWindow
    }

    /**
     * Keep completed words white until the last trusted native word of this
     * lyric occurrence. Otherwise every short rest resets the entire Hangul
     * row to grey, even while Apple keeps the completed Japanese words lit.
     * Unlike closestVariant(), this never selects an unrelated past/future
     * chorus: only the measured first-to-last word window can own the paint.
     */
    fun activeVariant(
        positionMs: Long,
        variants: List<List<AppleTimedReadingUnit>>,
        occurrenceWindows: List<AppleTimedReadingOccurrenceWindow?> = emptyList(),
    ): Int? = uniqueVariant(variants) { index, timed ->
        if (!orderedNativeClocks(timed)) return@uniqueVariant false
        val window = occurrenceWindows.getOrNull(index)?.takeIf {
            it.beginMs >= 0L && it.beginMs <= timed.first().beginMs &&
                it.endMs >= timed.last().endMs && it.endMs > it.beginMs
        }
        positionMs >= (window?.beginMs ?: timed.first().beginMs) &&
            positionMs < (window?.endMs ?: timed.last().endMs)
    }

    /** Paint ownership belongs to the complete source occurrence, not to
     * the subset of its glyphs on one visual row. An occurrence with no
     * proven syllables may still compete for ownership via its verified
     * native lifetime. It never gains a new glyph timing from that window.
     * Return no paint owner if two such occurrences overlap. */
    fun activePaintVariant(
        positionMs: Long,
        fullVariants: List<List<AppleTimedReadingUnit>>,
        occurrenceWindows: List<AppleTimedReadingOccurrenceWindow?> = emptyList(),
    ): Int? = uniqueVariant(fullVariants) { index, timed ->
        val window = validatedPaintWindow(timed, occurrenceWindows.getOrNull(index))
        if (window != null) positionMs >= window.beginMs && positionMs < window.endMs
        else orderedNativeClocks(timed) &&
            positionMs >= timed.first().beginMs && positionMs < timed.last().endMs
    }

    private fun validatedPaintWindow(
        timed: List<AppleTimedReadingUnit>,
        window: AppleTimedReadingOccurrenceWindow?,
    ): AppleTimedReadingOccurrenceWindow? = window?.takeIf {
        it.beginMs >= 0L && it.endMs > it.beginMs &&
            (timed.isEmpty() || orderedNativeClocks(timed) &&
                it.beginMs <= timed.first().beginMs && it.endMs >= timed.last().endMs)
    }

    /** A visual fragment can stop moving while full-occurrence ownership
     * changes. Wake on that boundary without animating all other fragments
     * at 16 ms; include empty-but-verified competing occurrences. */
    fun nextPaintOwnershipBoundaryMs(
        positionMs: Long,
        fullVariants: List<List<AppleTimedReadingUnit>>,
        occurrenceWindows: List<AppleTimedReadingOccurrenceWindow?>,
    ): Long? {
        var nearest: Long? = null
        fun observe(boundary: Long) {
            if (boundary > positionMs && (nearest == null || boundary < nearest!!))
                nearest = boundary
        }
        for (index in fullVariants.indices) {
            val timed = fullVariants[index]
            val window = validatedPaintWindow(timed, occurrenceWindows.getOrNull(index))
            if (window != null) {
                observe(window.beginMs)
                observe(window.endMs)
            } else if (orderedNativeClocks(timed)) {
                observe(timed.first().beginMs)
                observe(timed.last().endMs)
            }
        }
        return nearest
    }

    /** Two identical choruses have the same text but different native timecodes. */
    fun closestVariant(
        positionMs: Long,
        variants: List<List<AppleTimedReadingUnit>>,
    ): Int? = variants.indices.filter { variants[it].isNotEmpty() }.minByOrNull { index ->
        val units = variants[index]
        val first = units.minOf { it.beginMs }
        val last = units.maxOf { it.endMs }
        when {
            positionMs < first -> first - positionMs
            positionMs > last -> positionMs - last
            else -> 0L
        }
    }
}

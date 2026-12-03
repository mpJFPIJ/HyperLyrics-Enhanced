package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class AppleTimedPronunciationHighlightPolicyTest {
    @Test fun visualFragmentsCannotIndependentlyChooseDifferentChorusOwners() {
        val first = listOf(
            AppleTimedReadingUnit(0, 1, 1_000L, 1_300L),
            AppleTimedReadingUnit(1, 2, 1_700L, 2_000L),
        )
        val second = listOf(
            AppleTimedReadingUnit(0, 1, 1_800L, 2_100L),
            AppleTimedReadingUnit(1, 2, 2_400L, 2_700L),
        )
        val full = listOf(first, second)
        val policy = AppleTimedPronunciationHighlightPolicy
        assertEquals(0, policy.activePaintVariant(1_500L, full))
        assertEquals(null, policy.activePaintVariant(1_850L, full))
        assertEquals(1, policy.activePaintVariant(2_200L, full))
        assertEquals(null, policy.activePaintVariant(2_700L, full))
        // First fragment only sees the first word, but ownership remains
        // with the complete occurrence throughout the intervening rest.
        val fragment = listOf(listOf(first.first()), listOf(second.first()))
        assertEquals(null, policy.activeVariant(1_500L, fragment))
        assertEquals(1f, policy.progress(1_500L, first.first()))
        // Unknown phonetic coverage must not erase an overlapping native
        // occurrence from the focus decision.
        val sparse = listOf(first, emptyList())
        val windows = listOf(
            AppleTimedReadingOccurrenceWindow(1_000L, 2_000L),
            AppleTimedReadingOccurrenceWindow(1_800L, 2_700L),
        )
        assertEquals(null, policy.activePaintVariant(1_850L, sparse, windows))
        assertEquals(1, policy.activePaintVariant(2_200L, sparse, windows))
        assertEquals(0, policy.activePaintVariant(1_000L, sparse, windows))
        assertEquals(null, policy.activePaintVariant(2_700L, sparse, windows))
    }

    @Test fun missingRawSourceIdentityNeverBorrowsANativeKanjiWordClock() {
        val source = "世あ"
        val nativeWords = listOf(
            AppleTimedSourceWord("世", 1_000L, 1_200L),
            AppleTimedSourceWord("あ", 1_400L, 1_600L),
        )
        val unknown = AppleTimedPronunciationHighlightPolicy.units(
            source, "세아", nativeWords, phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "세"),
                ApplePronunciationSourceToken(1, 2, "아", "あ"),
            ),
        )
        assertEquals(1, unknown.size)
        assertTrue(unknown.single().isWholeLine)
        assertEquals(-1, unknown.single().sourceWordIndex)

        val proven = AppleTimedPronunciationHighlightPolicy.units(
            source, "세아", nativeWords, phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "세", "世"),
                ApplePronunciationSourceToken(1, 2, "아", "あ"),
            ),
        )
        assertEquals(listOf(0, 1), proven.map { it.sourceWordIndex })
        assertTrue(proven.none { it.isWholeLine })
    }

    @Test fun supplementaryHanMustNotDisappearWhenCheckingNativeWordCoverage() {
        // 𠮟 is one Han character but occupies two UTF-16 code units.
        // Only "る" has a native word clock: it cannot time the whole line.
        val result = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "𠮟る",
            pronunciation = "시카루",
            timedWords = listOf(AppleTimedSourceWord("る", 200L, 450L)),
        )
        assertTrue(result.isEmpty())
    }

    @Test fun supplementaryHanNativeWordCanRetainItsVerifiedSoundWindow() {
        val result = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "𠮟る", pronunciation = "시카루",
            timedWords = listOf(AppleTimedSourceWord("𠮟る", 200L, 600L)),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 3, "시카루", "𠮟る"),
            ),
        )
        assertEquals(listOf(AppleTimedReadingUnit(0, 3, 200L, 600L, 0)), result)
    }

    @Test fun supplementaryHanAndFollowingKanaKeepSeparateOriginalWordClocks() {
        val result = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "𠮟る", pronunciation = "시카루",
            timedWords = listOf(
                AppleTimedSourceWord("𠮟", 100L, 200L),
                AppleTimedSourceWord("る", 300L, 450L),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 2, "시카", "𠮟"),
                ApplePronunciationSourceToken(2, 3, "루", "る"),
            ),
        )
        assertEquals(listOf(
            AppleTimedReadingUnit(0, 2, 100L, 200L, 0),
            AppleTimedReadingUnit(2, 3, 300L, 450L, 1),
        ), result)
    }

    @Test fun voicedKanaAndFollowingWordRetainTheirUnmodifiedNativeClocks() {
        val source = "か\u3099て"
        val phonetics = listOf(
            ApplePronunciationSourceToken(0, 2, "가", "か\u3099"),
            ApplePronunciationSourceToken(2, 3, "테", "て"),
        )
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = source, pronunciation = "가테",
            timedWords = listOf(
                AppleTimedSourceWord("か\u3099", 1_000L, 1_300L),
                AppleTimedSourceWord("て", 1_500L, 1_900L),
            ), phoneticSpans = phonetics,
        )
        assertEquals(listOf(
            AppleTimedReadingUnit(0, 1, 1_000L, 1_300L, 0),
            AppleTimedReadingUnit(1, 2, 1_500L, 1_900L, 1),
        ), units)
    }

    @Test fun intactDecomposedKanaNativeWordsCanUseLiteralProofWithoutArtificialOffsets() {
        val source = "か\u3099て"
        val timed = listOf(
            AppleTimedSourceWord("か\u3099", 1_000L, 1_300L),
            AppleTimedSourceWord("て", 1_500L, 1_900L),
        )
        assertEquals(listOf(
            AppleTimedReadingUnit(0, 1, 1_000L, 1_300L, 0),
            AppleTimedReadingUnit(1, 2, 1_500L, 1_900L, 1),
        ), AppleTimedPronunciationHighlightPolicy.units(
            sourceText = source, pronunciation = "가테", timedWords = timed,
        ))
        // A native boundary through the base+mark must not gain either
        // independent voiced-kana word window.
        val split = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = source, pronunciation = "가테", timedWords = listOf(
                AppleTimedSourceWord("か", 1_000L, 1_300L),
                AppleTimedSourceWord("\u3099て", 1_500L, 1_900L),
            ),
        )
        assertEquals(1, split.size)
        assertTrue(split.single().isWholeLine)
    }

    @Test fun voicedKanaCannotBorrowClockFromNativeWordMissingItsVoicingMark() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "か\u3099て", pronunciation = "가테",
            timedWords = listOf(
                AppleTimedSourceWord("か", 1_000L, 1_200L),
                AppleTimedSourceWord("\u3099て", 1_500L, 1_900L),
            ), phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 2, "가", "か\u3099"),
                ApplePronunciationSourceToken(2, 3, "테", "て"),
            ),
        )
        assertEquals(1, units.size)
        assertTrue(units.single().isWholeLine)
        assertEquals(-1, units.single().sourceWordIndex)
        assertEquals(1_000L, units.single().beginMs)
        assertEquals(1_900L, units.single().endMs)
    }

    @Test fun fullMixedTokenCannotSplitNativeWordImmediatelyBeforeVoicingMark() {
        // A mixed Han suffix is not an independently transcribed source for
        // the mark: the original full token must not be re-cut at か|゙愛.
        for (mark in listOf("\u3099", "\u309A", "\uFF9E", "\uFF9F")) {
            val source = "か${mark}愛"
            val units = AppleTimedPronunciationHighlightPolicy.units(
                sourceText = source, pronunciation = "카아이",
                timedWords = listOf(
                    AppleTimedSourceWord("か", 1_000L, 1_300L),
                    AppleTimedSourceWord("${mark}愛", 1_500L, 1_900L),
                ), phoneticSpans = listOf(
                    ApplePronunciationSourceToken(0, source.length, "카아이", source),
                ),
            )
            assertEquals(1, units.size)
            assertTrue(units.single().isWholeLine)
            assertEquals(-1, units.single().sourceWordIndex)
            assertEquals(1_000L, units.single().beginMs)
            assertEquals(1_900L, units.single().endMs)
        }
    }

    @Test fun orphanVoicingMarkInsidePunctuationCellCannotGetItsOwnWordClock() {
        for (mark in listOf("\u3099", "\u309B", "\uFF9E", "\uFF9F")) {
            val source = "愛!${mark}て"
            val units = AppleTimedPronunciationHighlightPolicy.units(
                sourceText = source, pronunciation = "아이바테",
                timedWords = listOf(
                    AppleTimedSourceWord("愛", 1_000L, 1_200L),
                    AppleTimedSourceWord("!${mark}", 1_300L, 1_450L),
                    AppleTimedSourceWord("て", 1_600L, 1_900L),
                ), phoneticSpans = listOf(
                    ApplePronunciationSourceToken(0, 1, "아이", "愛"),
                    ApplePronunciationSourceToken(1, 2 + mark.length, "바", "!${mark}"),
                    ApplePronunciationSourceToken(2 + mark.length, source.length, "테", "て"),
                ),
            )
            assertTrue(units.none { !it.isWholeLine && it.sourceWordIndex == 1 })
        }
    }

    @Test fun anAnchorEndingBeforeItsVoicingMarkCannotClaimThePlainKanaClock() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "か\u3099て", pronunciation = "카테",
            timedWords = listOf(
                AppleTimedSourceWord("か", 1_000L, 1_200L),
                AppleTimedSourceWord("\u3099て", 1_500L, 1_900L),
            ), phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "카", "か"),
                ApplePronunciationSourceToken(2, 3, "테", "て"),
            ),
        )
        assertTrue(units.none { !it.isWholeLine && it.sourceWordIndex == 0 })
    }

    @Test fun invalidJapaneseMarksOrSupplementaryHanInKoreanSoundNeverGainWordClocks() {
        for (reading in listOf("카\u3099", "카𠮟")) {
            val units = AppleTimedPronunciationHighlightPolicy.units(
                sourceText = "か", pronunciation = reading,
                timedWords = listOf(AppleTimedSourceWord("か", 1_000L, 1_700L)),
                phoneticSpans = listOf(ApplePronunciationSourceToken(0, 1, reading, "か")),
            )
            assertEquals(1, units.size)
            assertTrue(units.single().isWholeLine)
            assertEquals(-1, units.single().sourceWordIndex)
        }
    }

    @Test fun noVerifiedSourcePhoneticsMeansOneHonestLineWindowNotGuessedSyllables() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "溺れ",
            pronunciation = "오보레",
            timedWords = listOf(AppleTimedSourceWord("溺れ", 1_000L, 1_800L)),
        )
        assertEquals(1, units.size)
        assertEquals(0, units.single().start)
        assertEquals("오보레".length, units.single().end)
        assertEquals(-1, units.single().sourceWordIndex)
        assertEquals(1_000L, units.single().beginMs)
        assertEquals(1_800L, units.single().endMs)
    }

    @Test fun verifiedWholeMorphemeCrossingNativeCellsUsesIndependentlyAnchoredClocks() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "溺れ",
            pronunciation = "오보레",
            timedWords = listOf(
                AppleTimedSourceWord("溺", 1_000L, 1_400L),
                AppleTimedSourceWord("れ", 1_400L, 1_800L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 2, "오보레", "溺れ")),
        )
        // Source-authenticated 溺れ and literal れ independently anchor the
        // residual 오보 to 溺; sharing a dictionary token does not erase
        // Apple's two distinct native word clocks.
        assertEquals(listOf("오보", "레"), units.map {
            "오보레".substring(it.start, it.end)
        })
        assertEquals(listOf(1_000L, 1_400L), units.map { it.beginMs })
        assertEquals(listOf(1_400L, 1_800L), units.map { it.endMs })
        assertEquals(listOf(0, 1), units.map { it.sourceWordIndex })
    }

    @Test fun `verified kanji kana native words keep their individual clocks through a real rest`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "脳みそ", pronunciation = "노미소",
            timedWords = listOf(
                AppleTimedSourceWord("脳", 1000L, 1300L),
                AppleTimedSourceWord("みそ", 1500L, 1900L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 3, "노미소", "脳みそ")),
        )
        assertEquals(listOf("노", "미소"), units.map { "노미소".substring(it.start, it.end) })
        assertEquals(listOf(1000L, 1500L), units.map { it.beginMs })
        assertEquals(listOf(1300L, 1900L), units.map { it.endMs })
        assertEquals(listOf(0, 1), units.map { it.sourceWordIndex })
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.speakingVariant(
            1400L, listOf(units),
        ))
    }

    @Test fun `verified kanji kana adjacent word clocks retain independent native ownership`() {
        // A rest is not phonetic evidence: source-authenticated 脳みそ and
        // independently readable みそ already prove the exact sound boundary.
        // Apple may end one real word clock at precisely the next one's start.
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "脳みそ", pronunciation = "노미소",
            timedWords = listOf(
                AppleTimedSourceWord("脳", 1000L, 1300L),
                AppleTimedSourceWord("みそ", 1300L, 1900L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 3, "노미소", "脳みそ")),
        )
        assertEquals(listOf("노", "미소"), units.map { "노미소".substring(it.start, it.end) })
        assertEquals(listOf(1000L, 1300L), units.map { it.beginMs })
        assertEquals(listOf(1300L, 1900L), units.map { it.endMs })
        assertEquals(listOf(0, 1), units.map { it.sourceWordIndex })
    }

    @Test fun `adjacent clocks never invent readings for two unknown kanji fragments`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "世界", pronunciation = "세카이",
            timedWords = listOf(
                AppleTimedSourceWord("世", 1000L, 1300L),
                AppleTimedSourceWord("界", 1300L, 1900L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 2, "세카이", "世界")),
        )
        assertEquals(1, units.size)
        assertEquals(-1, units.single().sourceWordIndex)
        assertEquals(false, units.single().isWholeLine)
        assertEquals(1000L, units.single().beginMs)
        assertEquals(1900L, units.single().endMs)
    }

    @Test fun `overlapping native clocks cannot claim separate verified kanji kana words`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "脳みそ", pronunciation = "노미소",
            timedWords = listOf(
                AppleTimedSourceWord("脳", 1000L, 1400L),
                AppleTimedSourceWord("みそ", 1300L, 1900L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 3, "노미소", "脳みそ")),
        )
        assertEquals(1, units.size)
        assertEquals(-1, units.single().sourceWordIndex)
        assertEquals(1000L, units.single().beginMs)
        assertEquals(1900L, units.single().endMs)
    }

    @Test fun `contiguous kana digraph cannot acquire invented word sound boundaries`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "きゃ", pronunciation = "캬",
            timedWords = listOf(
                AppleTimedSourceWord("き", 1000L, 1300L),
                AppleTimedSourceWord("ゃ", 1300L, 1900L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 2, "캬", "きゃ")),
        )
        assertEquals(1, units.size)
        assertEquals(-1, units.single().sourceWordIndex)
    }

    @Test fun `missing kanji clock must not erase a separately proven kana word clock`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "脳みそ", pronunciation = "노미소",
            timedWords = listOf(
                AppleTimedSourceWord("脳", -1L, -1L),
                AppleTimedSourceWord("みそ", 1300L, 1900L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 3, "노미소", "脳みそ")),
        )
        assertEquals(listOf("미소"), units.map { "노미소".substring(it.start, it.end) })
        assertEquals(listOf(1), units.map { it.sourceWordIndex })
        assertEquals(listOf(1300L), units.map { it.beginMs })
    }

    @Test fun `missing kana clock preserves the proven kanji sound without inventing the tail`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "脳みそ", pronunciation = "노미소",
            timedWords = listOf(
                AppleTimedSourceWord("脳", 1000L, 1300L),
                AppleTimedSourceWord("みそ", -1L, -1L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 3, "노미소", "脳みそ")),
        )
        assertEquals(listOf("노"), units.map { "노미소".substring(it.start, it.end) })
        assertEquals(listOf(0), units.map { it.sourceWordIndex })
        assertEquals(listOf(1300L), units.map { it.endMs })
    }

    @Test fun `two unknown kanji native fragments never inherit invented split clocks`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "世界", pronunciation = "세카이",
            timedWords = listOf(
                AppleTimedSourceWord("世", 1000L, 1300L),
                AppleTimedSourceWord("界", 1500L, 1900L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 2, "세카이", "世界")),
        )
        assertEquals(1, units.size)
        assertTrue(units.single().isWholeLine)
    }

    @Test fun `nonmonotonic native word clocks cannot be split at a single apparent rest`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "脳みそよ", pronunciation = "노미소요",
            timedWords = listOf(
                AppleTimedSourceWord("脳", 1000L, 1300L),
                AppleTimedSourceWord("みそ", 1500L, 1900L),
                AppleTimedSourceWord("よ", 1600L, 2000L),
            ),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 4, "노미소요", "脳みそよ")),
        )
        assertEquals(1, units.size)
        assertTrue(units.single().isWholeLine)
    }

    @Test fun `no phonetic map only reveals full line at real line bounds`() {
        val timed = listOf(
            // Neither native word has an independently transcribed Kana sound.
            AppleTimedSourceWord("明日", 1_000L, 2_000L),
            AppleTimedSourceWord("世界", 2_000L, 2_400L),
        )
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "明日世界",
            pronunciation = "아시타세카이",
            timedWords = timed,
        )
        assertEquals(1, units.size)
        assertEquals("아시타세카이".length, units.single().end)
        assertEquals(-1, units.single().sourceWordIndex)
        assertEquals(1_000L, units.single().beginMs)
        assertEquals(2_400L, units.single().endMs)
        assertEquals(1f, AppleTimedPronunciationHighlightPolicy.progress(
            2_400L, units.single()), 0.001f)
    }

    @Test
    fun `non-playing previous and future karaoke rows never remain highlighted`() {
        val a = listOf(AppleTimedReadingUnit(0, 1, 1_000L, 1_500L))
        val b = listOf(AppleTimedReadingUnit(0, 1, 7_000L, 7_500L))
        val variants = listOf(a, b)
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(999L, variants))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(1_100L, variants))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(1_500L, variants))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(5_000L, variants))
        assertEquals(1, AppleTimedPronunciationHighlightPolicy.activeVariant(7_100L, variants))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(10_000L, variants))
    }

    @Test
    fun `overlapping chorus clocks cannot arbitrarily brighten the first repeat`() {
        val first = listOf(
            AppleTimedReadingUnit(0, 2, 1_000L, 1_400L),
            AppleTimedReadingUnit(3, 5, 1_500L, 1_900L),
        )
        val repeated = listOf(
            AppleTimedReadingUnit(0, 2, 1_300L, 1_700L),
            AppleTimedReadingUnit(3, 5, 1_800L, 2_100L),
        )
        val variants = listOf(first, repeated)

        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(1_200L, variants))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.speakingVariant(1_200L, variants))
        // The native clock overlaps both verified occurrences. List order
        // cannot establish which one owns the current painted syllables.
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(1_350L, variants))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.speakingVariant(1_350L, variants))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(1_750L, variants))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.speakingVariant(1_750L, variants))
        assertEquals(1, AppleTimedPronunciationHighlightPolicy.activeVariant(1_950L, variants))
    }

    @Test
    fun `identically timed chorus variants remain ambiguous even if their syllables agree`() {
        val word = listOf(AppleTimedReadingUnit(0, 2, 3_000L, 3_600L))
        val duplicate = listOf(word, word.toList())
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(3_250L, duplicate))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.speakingVariant(3_250L, duplicate))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(3_250L, listOf(word)))
    }

    @Test
    fun `active word windows require ordered positive native clocks`() {
        val monotone = listOf(
            AppleTimedReadingUnit(0, 1, 1_000L, 1_500L),
            AppleTimedReadingUnit(2, 3, 1_000L, 1_500L),
            AppleTimedReadingUnit(4, 5, 1_400L, 1_800L),
        )
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(
            1_600L, listOf(monotone),
        ))
        val reversedBegin = monotone.toMutableList().apply {
            this[2] = AppleTimedReadingUnit(4, 5, 900L, 1_800L)
        }
        val reversedEnd = monotone.toMutableList().apply {
            this[2] = AppleTimedReadingUnit(4, 5, 1_400L, 1_450L)
        }
        val invalidDuration = monotone.toMutableList().apply {
            this[1] = AppleTimedReadingUnit(2, 3, 1_100L, 1_100L)
        }
        for (invalid in listOf(reversedBegin, reversedEnd, invalidDuration)) {
            assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(
                1_350L, listOf(invalid),
            ))
        }
    }

    @Test
    fun `gap between trusted native word clocks is not itself a playing interval`() {
        val units = listOf(
            AppleTimedReadingUnit(0, 1, 1_000L, 1_200L),
            AppleTimedReadingUnit(2, 3, 1_600L, 1_800L),
        )
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.speakingVariant(
            1_100L, listOf(units),
        ))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.speakingVariant(
            1_400L, listOf(units),
        ))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.speakingVariant(
            1_700L, listOf(units),
        ))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(
            1_400L, listOf(units),
        ))
    }

    @Test
    fun `current lyric keeps completed Hangul word bright through a native inter-word rest`() {
        val chorus = listOf(
            AppleTimedReadingUnit(0, 2, 1_000L, 1_200L),
            AppleTimedReadingUnit(3, 5, 1_600L, 1_800L),
        )
        val nextChorus = listOf(
            AppleTimedReadingUnit(0, 2, 9_000L, 9_200L),
            AppleTimedReadingUnit(3, 5, 9_600L, 9_800L),
        )
        val variants = listOf(chorus, nextChorus)
        // Apple keeps already sung words bright while waiting for the next
        // word in the same lyric. The old implementation reset everything
        // to grey as soon as no word was *currently* being sung.
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(
            1_400L, variants,
        ))
        assertEquals(1f, AppleTimedPronunciationHighlightPolicy.progress(
            1_400L, chorus[0],
        ), 0f)
        assertEquals(0f, AppleTimedPronunciationHighlightPolicy.progress(
            1_400L, chorus[1],
        ), 0f)
        // This must not activate a prior chorus during the next verse.
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(
            5_000L, variants,
        ))
        assertEquals(1, AppleTimedPronunciationHighlightPolicy.activeVariant(
            9_400L, variants,
        ))
    }

    @Test
    fun `verified phonetic morphemes keep their exact original Apple word windows`() {
        val segments = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "駄目脳",
            pronunciation = "다메 노",
            timedWords = listOf(
                AppleTimedSourceWord("駄目", 1000, 1800),
                AppleTimedSourceWord("脳", 2000, 2400),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 2, "다메", "駄目"),
                ApplePronunciationSourceToken(2, 3, "노", "脳"),
            ),
        )
        assertEquals(listOf("다메", "노"), segments.map { "다메 노".substring(it.start, it.end) })
        assertEquals(listOf(1000L, 2000L), segments.map { it.beginMs })
        assertEquals(listOf(1800L, 2400L), segments.map { it.endMs })
        assertEquals(0.75f, AppleTimedPronunciationHighlightPolicy.progress(1600L, segments[0]), 0.001f)
        assertEquals(0f, AppleTimedPronunciationHighlightPolicy.progress(1600L, segments[1]), 0.001f)
        // Seeking backward must rewind the *whole corresponding sound group*.
        assertEquals(0.125f, AppleTimedPronunciationHighlightPolicy.progress(1100L, segments[0]), 0.001f)
    }

    @Test
    fun `spans crossing multiple Apple karaoke cells keep each sound group intact`() {
        val segments = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "ダーリンベイビー",
            pronunciation = "다아린 베이비",
            timedWords = listOf(
                AppleTimedSourceWord("ダー", 1000, 1300),
                AppleTimedSourceWord("リン", 1300, 1600),
                AppleTimedSourceWord("ベイビー", 1900, 2500),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 4, "다아린", "ダーリン"),
                ApplePronunciationSourceToken(4, 8, "베이비", "ベイビー"),
            ),
        )
        assertEquals(2, segments.size)
        assertEquals(listOf("다아린", "베이비"),
            segments.map { "다아린 베이비".substring(it.start, it.end) })
        assertTrue(segments.zipWithNext().all { (a, b) -> a.beginMs <= b.beginMs })
        assertEquals(listOf(1000L, 1900L), segments.map { it.beginMs })
        assertEquals(listOf(1600L, 2500L), segments.map { it.endMs })
    }

    @Test
    fun `missing token spans use one documented native whole line window`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            // There is no independently readable Kana word to anchor here.
            sourceText = "駄目脳", pronunciation = "다메 노",
            timedWords = listOf(
                AppleTimedSourceWord("駄目", 500, 900),
                AppleTimedSourceWord("脳", 1200, 2000),
            ),
        )
        assertEquals(1, units.size)
        assertEquals(500L, units.single().beginMs)
        assertEquals(2000L, units.single().endMs)
        assertEquals(-1, units.single().sourceWordIndex)
    }

    @Test
    fun `mixed kanji without phonetic spans cannot promote unique kana substrings`() {
        val reading = "미소노 나카카라"
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "みその中から",
            pronunciation = reading,
            timedWords = listOf(
                AppleTimedSourceWord("みそ", 500, 900),
                AppleTimedSourceWord("の", 1000, 1150),
                AppleTimedSourceWord("中から", 1200, 2000),
            ),
        )
        assertEquals(1, units.size)
        assertTrue(units.single().isWholeLine)
        assertEquals(500L, units.single().beginMs)
        assertEquals(2000L, units.single().endMs)
        val coverage = AppleTimedReadingCoveragePolicy.summarize(reading, units)
        assertEquals(0, coverage.nativeWordSyllables)
        assertEquals(7, coverage.coarseClockSyllables)
    }

    @Test
    fun `unspanned kana sounds among unknown kanji do not claim word clocks`() {
        val reading = "아이노코이니유메"
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛の恋に夢",
            pronunciation = reading,
            timedWords = listOf(
                AppleTimedSourceWord("愛", 100, 180),
                AppleTimedSourceWord("の", 200, 260),
                AppleTimedSourceWord("恋", 300, 550),
                AppleTimedSourceWord("に", 600, 650),
                AppleTimedSourceWord("夢", 700, 900),
            ),
        )
        assertEquals(1, units.size)
        assertTrue(units.single().isWholeLine)
        assertEquals(100L, units.single().beginMs)
        assertEquals(900L, units.single().endMs)
        val coverage = AppleTimedReadingCoveragePolicy.summarize(reading, units)
        assertEquals(0, coverage.nativeWordSyllables)
        assertEquals(8, coverage.coarseClockSyllables)
    }

    @Test
    fun `a partial kanji span cannot prove adjacent kana when later kanji is unknown`() {
        val reading = "아이노코이"
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛の恋", pronunciation = reading,
            timedWords = listOf(
                AppleTimedSourceWord("愛", 100, 200),
                AppleTimedSourceWord("の", 250, 300),
                AppleTimedSourceWord("恋", 350, 550),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "아이", "愛"),
            ),
        )
        assertEquals(listOf("아이"), units.map {
            reading.substring(it.start, it.end)
        })
        assertEquals(listOf(0), units.map { it.sourceWordIndex })
        assertEquals(listOf(100L), units.map { it.beginMs })
        val coverage = AppleTimedReadingCoveragePolicy.summarize(reading, units)
        assertEquals(2, coverage.nativeWordSyllables)
        assertEquals(3, coverage.unownedSyllables)
    }

    @Test
    fun `halfwidth topic particle cannot steal neighboring kanji native clock`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛ﾊ花", pronunciation = "아이와하나",
            timedWords = listOf(
                AppleTimedSourceWord("愛", 100, 200),
                AppleTimedSourceWord("ﾊ", 250, 300),
                AppleTimedSourceWord("花", 350, 550),
            ),
        )
        assertEquals(listOf(AppleTimedReadingUnit(
            start = 0, end = 5, beginMs = 100, endMs = 550,
            isWholeLine = true,
        )), units)
    }

    @Test
    fun `a verified prefix cannot make an omitted kana particle sound authentic`() {
        val sound = "아이노하라"
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛の野原", pronunciation = sound,
            timedWords = listOf(
                AppleTimedSourceWord("愛", 100, 200),
                AppleTimedSourceWord("の", 250, 300),
                AppleTimedSourceWord("野原", 350, 600),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "아이", "愛"),
            ),
        )
        // The source tail 野原 and the Hangul tail 하라 are both nonempty,
        // but 野原's real sound 노하라 was already claimed by the false の.
        assertEquals(listOf(0), units.map { it.sourceWordIndex })
        assertEquals(listOf("아이"), units.map { sound.substring(it.start, it.end) })
    }

    @Test
    fun `verified kanji neighbors independently delimit a literal kana gap`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛の恋", pronunciation = "아이노코이",
            timedWords = listOf(
                AppleTimedSourceWord("愛", 100, 200),
                AppleTimedSourceWord("の", 250, 300),
                AppleTimedSourceWord("恋", 350, 550),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "아이", "愛"),
                ApplePronunciationSourceToken(2, 3, "코이", "恋"),
            ),
        )
        assertEquals(listOf(0, 1, 2), units.map { it.sourceWordIndex })
        assertEquals(listOf("아이", "노", "코이"), units.map {
            "아이노코이".substring(it.start, it.end)
        })
    }

    @Test
    fun `a partial provider span cannot conceal an omitted kanji before a kana anchor`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛恋の夢", pronunciation = "아이노유메",
            timedWords = listOf(
                AppleTimedSourceWord("愛", 100, 200),
                AppleTimedSourceWord("恋", 250, 350),
                AppleTimedSourceWord("の", 400, 500),
                AppleTimedSourceWord("夢", 550, 700),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "아이", "愛"),
            ),
        )
        // 恋 contributes a source interval but no remaining Hangul sound.
        // A unique later 노 is not permission to bridge that missing word.
        assertEquals(listOf(0), units.map { it.sourceWordIndex })
        assertEquals(listOf("아이"), units.map { "아이노유메".substring(it.start, it.end) })
    }

    @Test
    fun `a partial provider span cannot conceal extra sound between adjacent source cells`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛の恋", pronunciation = "아이바노코이",
            timedWords = listOf(
                AppleTimedSourceWord("愛", 100, 200),
                AppleTimedSourceWord("の", 250, 300),
                AppleTimedSourceWord("恋", 350, 550),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "아이", "愛"),
            ),
        )
        // There is no source content between 愛 and の for the orphan 바.
        assertEquals(listOf(0), units.map { it.sourceWordIndex })
    }

    @Test
    fun `native line lifetime can outlast its only verified kana word clock`() {
        val nativeWords = listOf(
            AppleTimedSourceWord("愛", 100, 200),
            AppleTimedSourceWord("の", 250, 300),
            AppleTimedSourceWord("恋", 350, 550),
        )
        val units = AppleTimedPronunciationHighlightPolicy.units(
            "愛の恋", "아이노코이", nativeWords,
            phoneticSpans = listOf(ApplePronunciationSourceToken(1, 2, "노", "の")),
        )
        assertEquals(listOf(1), units.map { it.sourceWordIndex })
        val lifetime = AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
            "愛の恋", nativeWords, lineBeginMs = 100, lineEndMs = 550,
        )
        assertEquals(AppleTimedReadingOccurrenceWindow(100, 550), lifetime)
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(
            350, listOf(units),
        ))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(
            350, listOf(units), listOf(lifetime),
        ))
        assertEquals(1f, AppleTimedPronunciationHighlightPolicy.progress(350, units.single()), 0f)
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(
            549, listOf(units), listOf(lifetime),
        ))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(
            550, listOf(units), listOf(lifetime),
        ))
    }

    @Test
    fun `different repeated chorus occurrences retain separate complete line lifetimes`() {
        val first = listOf(AppleTimedReadingUnit(2, 3, 250, 300, sourceWordIndex = 1))
        val later = listOf(AppleTimedReadingUnit(2, 3, 1250, 1300, sourceWordIndex = 1))
        val windows = listOf(
            AppleTimedReadingOccurrenceWindow(100, 550),
            AppleTimedReadingOccurrenceWindow(1100, 1550),
        )
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(
            350, listOf(first, later), windows,
        ))
        assertEquals(1, AppleTimedPronunciationHighlightPolicy.activeVariant(
            1350, listOf(first, later), windows,
        ))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(
            850, listOf(first, later), windows,
        ))
    }

    @Test
    fun `source complete native clocks can supply a repeat lifetime without line getters`() {
        val valid = listOf(
            AppleTimedSourceWord("愛", 1100, 1200),
            AppleTimedSourceWord("の", 1250, 1300),
            AppleTimedSourceWord("恋", 1350, 1550),
        )
        assertEquals(AppleTimedReadingOccurrenceWindow(1100, 1550),
            AppleTimedPronunciationHighlightPolicy.occurrenceWindow("愛の恋", valid))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
            "愛の夢", valid,
        ))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
            "愛の恋", valid.mapIndexed { index, word ->
                if (index == 2) word.copy(beginMs = 900) else word
            },
        ))
        // An Apple line getter is stronger than an incomplete native-word
        // vector, but an inconsistent getter must not truncate real clocks.
        assertEquals(AppleTimedReadingOccurrenceWindow(1100, 1550),
            AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
                "愛の恋", listOf(valid[1]), lineBeginMs = 1100, lineEndMs = 1550,
            ))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
            "愛の恋", listOf(valid[1]), lineBeginMs = 100, lineEndMs = 550,
        ))
        assertEquals(AppleTimedReadingOccurrenceWindow(1100, 1550),
            AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
                "愛の恋", valid, lineBeginMs = 1200, lineEndMs = 1450,
            ))
    }

    @Test
    fun `coarse fallback and occurrence lifetime must reject the same stale line getter`() {
        val nativeWords = listOf(
            AppleTimedSourceWord("愛", 1100, 1200),
            AppleTimedSourceWord("恋", 1350, 1550),
        )
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛恋", pronunciation = "아이코이", timedWords = nativeWords,
            lineBeginMs = 100, lineEndMs = 550,
        )
        val window = AppleTimedPronunciationHighlightPolicy.occurrenceWindow(
            "愛恋", nativeWords, lineBeginMs = 100, lineEndMs = 550,
        )
        assertEquals(AppleTimedReadingOccurrenceWindow(1100, 1550), window)
        assertEquals(1, units.size)
        assertTrue(units.single().isWholeLine)
        assertEquals(1100L, units.single().beginMs)
        assertEquals(1550L, units.single().endMs)
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(
            1400, listOf(units), listOf(window),
        ))
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.activeVariant(
            300, listOf(units), listOf(window),
        ))

        // If neither the reported vector nor line getter can be trusted,
        // leave this coarse line untimed instead of brightening elsewhere.
        assertTrue(AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛恋", pronunciation = "아이코이",
            timedWords = listOf(nativeWords.first()),
            lineBeginMs = 100, lineEndMs = 550,
        ).isEmpty())
    }

    @Test
    fun `kana already covered by a source span is not timed twice`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "愛の恋", pronunciation = "아이노코이",
            timedWords = listOf(
                AppleTimedSourceWord("愛", 100, 200),
                AppleTimedSourceWord("の", 250, 300),
                AppleTimedSourceWord("恋", 350, 550),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "아이", "愛"),
                ApplePronunciationSourceToken(1, 2, "노", "の"),
            ),
        )
        assertEquals(2, units.size)
        assertEquals(listOf(0, 1), units.map { it.sourceWordIndex })
        assertEquals(3, AppleTimedReadingCoveragePolicy.summarize(
            "아이노코이", units,
        ).nativeWordSyllables)
    }

    @Test
    fun `verified spans do not disable stronger whole kana transcription proof`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "みその", pronunciation = "미소노",
            timedWords = listOf(
                AppleTimedSourceWord("みそ", 100, 250),
                AppleTimedSourceWord("の", 300, 450),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 2, "미소", "みそ"),
            ),
        )
        assertEquals(listOf(0, 1), units.map { it.sourceWordIndex })
        assertEquals(listOf(100L, 300L), units.map { it.beginMs })
        assertEquals(3, AppleTimedReadingCoveragePolicy.summarize(
            "미소노", units,
        ).nativeWordSyllables)
    }

    @Test
    fun `stale or conflicting provider spans cannot suppress exact whole kana clocks`() {
        val words = listOf(
            AppleTimedSourceWord("みそ", 100, 250),
            AppleTimedSourceWord("の", 300, 450),
        )
        val exact = listOf(
            AppleTimedReadingUnit(0, 2, 100, 250, 0),
            AppleTimedReadingUnit(2, 3, 300, 450, 1),
        )
        for (spans in listOf(
            listOf(ApplePronunciationSourceToken(0, 2, "미소", "まそ")),
            listOf(ApplePronunciationSourceToken(0, 2, "소", "みそ")),
        )) {
            assertEquals(exact, AppleTimedPronunciationHighlightPolicy.units(
                sourceText = "みその", pronunciation = "미소노",
                timedWords = words, phoneticSpans = spans,
            ))
        }
    }

    @Test
    fun `context dependent particle and repeated Hangul cannot inherit kana clocks`() {
        for ((original, reading) in listOf(
            "愛は恋" to "아이하코이",
            "愛の恋" to "아이노노",
        )) {
            val units = AppleTimedPronunciationHighlightPolicy.units(
                sourceText = original, pronunciation = reading,
                timedWords = listOf(
                    AppleTimedSourceWord("愛", 100, 200),
                    AppleTimedSourceWord(original.substring(1, 2), 250, 300),
                    AppleTimedSourceWord("恋", 350, 550),
                ),
                phoneticSpans = listOf(
                    ApplePronunciationSourceToken(0, 1, "아이", "愛"),
                ),
            )
            assertEquals(listOf(0), units.map { it.sourceWordIndex })
        }
    }

    @Test
    fun `literal kana clock proof rejects duplicate sound and omitted kanji`() {
        val ambiguous = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "か中", pronunciation = "카카나",
            timedWords = listOf(
                AppleTimedSourceWord("か", 100, 250),
                AppleTimedSourceWord("中", 300, 650),
            ),
        )
        assertTrue(ambiguous.none { it.sourceWordIndex >= 0 })
        val omitted = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "の愛", pronunciation = "노",
            timedWords = listOf(
                AppleTimedSourceWord("の", 100, 250),
                AppleTimedSourceWord("愛", 300, 650),
            ),
        )
        assertTrue(omitted.none { it.sourceWordIndex >= 0 })
    }

    @Test
    fun `literal kana clock proof rejects contextual mismatch and absent source cells`() {
        val particle = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "は恋", pronunciation = "와코이",
            timedWords = listOf(
                AppleTimedSourceWord("は", 100, 250),
                AppleTimedSourceWord("恋", 300, 650),
            ),
        )
        assertTrue(particle.none { it.sourceWordIndex >= 0 })
        val missingCell = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "世の", pronunciation = "세노",
            timedWords = listOf(AppleTimedSourceWord("の", 300, 650)),
        )
        assertTrue(missingCell.none { it.sourceWordIndex >= 0 })
    }

    @Test fun nativeKanaSplitMustUseOriginalSeparatorsBeforeAssigningKanjiResidualClock() {
        val source = "こ う愛"
        val verifiedToken = listOf(ApplePronunciationSourceToken(
            0, source.length, "코우아이", source,
        ))
        val correct = listOf(
            AppleTimedReadingUnit(0, 2, 100, 200, 0),
            AppleTimedReadingUnit(2, 4, 300, 400, 1),
        )
        // Both Apple word variants must be evaluated against the untouched
        // source. "こう" alone transcribes to 코; "こ う" is 코 우.
        for (firstWord in listOf("こ う", "こう")) {
            val words = listOf(
                AppleTimedSourceWord(firstWord, 100, 200),
                AppleTimedSourceWord("愛", 300, 400),
            )
            assertEquals("$firstWord must not lend 우 to 愛", correct,
                AppleTimedPronunciationHighlightPolicy.units(
                    source, "코우아이", words, verifiedToken,
                ))
            val invalid = AppleTimedPronunciationHighlightPolicy.units(
                source, "코아이", words,
                listOf(ApplePronunciationSourceToken(0, source.length, "코아이", source)),
            )
            assertTrue("$firstWord cannot silently erase the separated 우", invalid.none {
                it.sourceWordIndex >= 0
            })
        }
        // Without the separator the original こう really is only 코.
        assertEquals(listOf(
            AppleTimedReadingUnit(0, 1, 100, 200, 0),
            AppleTimedReadingUnit(1, 3, 300, 400, 1),
        ), AppleTimedPronunciationHighlightPolicy.units(
            "こう愛", "코아이", listOf(
                AppleTimedSourceWord("こう", 100, 200),
                AppleTimedSourceWord("愛", 300, 400),
            ), listOf(ApplePronunciationSourceToken(0, 3, "코아이", "こう愛")),
        ))
    }

    @Test
    fun `mixed kanji partial anchors cannot split a voiced or small kana across Apple cells`() {
        for ((source, reading, cells) in listOf(
            Triple("か\u3099愛", "카아이", listOf("か", "\u3099愛")),
            Triple("か\uFF9E愛", "카아이", listOf("か", "\uFF9E愛")),
            Triple("きゃ愛", "키야아이", listOf("き", "ゃ愛")),
            Triple("そう愛", "소아이", listOf("そ", "う愛")),
            Triple("かん愛", "카나아이", listOf("か", "ん愛")),
            Triple("カー愛", "카아이", listOf("カ", "ー愛")),
            Triple("あっか愛", "앗카아이", listOf("あっ", "か愛")),
        )) {
            val units = AppleTimedPronunciationHighlightPolicy.units(
                sourceText = source, pronunciation = reading,
                timedWords = listOf(
                    AppleTimedSourceWord(cells[0], 100, 250),
                    AppleTimedSourceWord(cells[1], 300, 700),
                ),
            )
            assertTrue("$source must not time a split Kana base", units.none {
                !it.isWholeLine && it.sourceWordIndex == 0
            })
        }
    }

    @Test
    fun `two genuinely repeated literal kana cells retain separate original clocks`() {
        val reading = "노아이노"
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "の愛の", pronunciation = reading,
            timedWords = listOf(
                AppleTimedSourceWord("の", 100, 250),
                AppleTimedSourceWord("愛", 350, 550),
                AppleTimedSourceWord("の", 700, 900),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "노", "の"),
                ApplePronunciationSourceToken(2, 3, "노", "の"),
            ),
        )
        assertEquals(listOf("노", "노"), units.map { reading.substring(it.start, it.end) })
        assertEquals(listOf(0, 2), units.map { it.sourceWordIndex })
        assertEquals(listOf(100L, 700L), units.map { it.beginMs })
        assertTrue(units.none { it.isWholeLine })
    }

    @Test
    fun `independently silent long mark cannot erase neighboring kana word clocks`() {
        for ((source, cells) in listOf(
            "ダーリン" to listOf("ダ", "ー", "リン"),
            "ﾀﾞｰﾘﾝ" to listOf("ﾀﾞ", "ｰ", "ﾘﾝ"),
        )) {
            val units = AppleTimedPronunciationHighlightPolicy.units(
                sourceText = source, pronunciation = "다린",
                timedWords = listOf(
                    AppleTimedSourceWord(cells[0], 100, 200),
                    AppleTimedSourceWord(cells[1], 250, 300),
                    AppleTimedSourceWord(cells[2], 350, 550),
                ),
            )
            assertEquals(listOf(
                AppleTimedReadingUnit(0, 1, 100, 200, 0),
                AppleTimedReadingUnit(1, 2, 350, 550, 2),
            ), units)
        }
    }

    @Test
    fun `missing Apple clock cannot be promoted by a literal kana anchor`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "みそ中", pronunciation = "미소나카",
            timedWords = listOf(
                AppleTimedSourceWord("みそ", 100, 100),
                AppleTimedSourceWord("中", 250, 700),
            ),
        )
        assertTrue(units.none { !it.isWholeLine && it.sourceWordIndex == 0 })
    }

    @Test
    fun `invalid native timings must not invent one giant all bright unit`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "駄目", pronunciation = "다메",
            timedWords = listOf(AppleTimedSourceWord("駄目", 800, 800)),
        )
        assertTrue(units.isEmpty())
    }

    @Test
    fun `repeated chorus selects timing for the occurrence actually playing`() {
        val earlier = listOf(AppleTimedReadingUnit(0, 1, 1000, 1500))
        val later = listOf(AppleTimedReadingUnit(0, 1, 8000, 8500))
        val variants = listOf(later, earlier)
        assertEquals(1, AppleTimedPronunciationHighlightPolicy.closestVariant(1300, variants))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.closestVariant(8200, variants))
    }

    @Test
    fun `a genuine line begin and end never invent per syllable boundaries`() {
        val derivedLineWindow = AppleTimedSourceWord("だめ", 1000, 1800)
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "だめ", pronunciation = "다메", timedWords = listOf(derivedLineWindow),
        )
        assertEquals(1, units.size)
        assertEquals(1000L, units.single().beginMs)
        assertEquals(1800L, units.single().endMs)
    }

    @Test
    fun `unverified source token text does not impersonate an authoritative alignment`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "みその中から", pronunciation = "미소노 나카카라",
            timedWords = listOf(AppleTimedSourceWord("みその中から", 1000, 2000)),
            phoneticSpans = listOf(ApplePronunciationSourceToken(0, 2, "바보")),
        )
        assertEquals(1, units.size)
        assertFalse(units.any { it.start >= it.end })
    }

    @Test
    fun `missing timing for one word never gives its syllable another words timestamps`() {
        for (untimedIndex in 0..2) {
            val source = "ABC"
            val original = listOf(
                AppleTimedSourceWord("A", 100, 200),
                AppleTimedSourceWord("B", 300, 400),
                AppleTimedSourceWord("C", 500, 600),
            )
            val words = original.mapIndexed { index, word ->
                if (index == untimedIndex) word.copy(endMs = word.beginMs) else word
            }
            assertTrue(AppleTimedPronunciationHighlightPolicy.units(
                source, "가나다", words,
            ).isEmpty())
            val verified = AppleTimedPronunciationHighlightPolicy.units(
                source, "가나다", words,
                phoneticSpans = listOf(
                    ApplePronunciationSourceToken(0, 1, "가", "A"),
                    ApplePronunciationSourceToken(1, 2, "나", "B"),
                    ApplePronunciationSourceToken(2, 3, "다", "C"),
                ),
            )
            assertEquals(2, verified.size)
            assertFalse(verified.any { it.start == untimedIndex })
        }
    }
    @Test
    fun `partial native word time plus real line bounds cannot invent missing syllable clocks`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "ABC", pronunciation = "가나다",
            timedWords = listOf(
                AppleTimedSourceWord("A", 100, 200),
                AppleTimedSourceWord("C", 700, 800),
            ),
            lineBeginMs = 50, lineEndMs = 850,
        )
        assertEquals(1, units.size)
        assertEquals(50L, units.single().beginMs)
        assertEquals(850L, units.single().endMs)
        assertEquals(-1, units.single().sourceWordIndex)
        assertEquals(0.5f, AppleTimedPronunciationHighlightPolicy.progress(450, units.single()), 0.001f)
    }

    @Test
    fun `real native line window animates when word objects have no timestamps`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "ありがとう", pronunciation = "아리가토",
            timedWords = emptyList(), lineBeginMs = 1000, lineEndMs = 1800,
        )
        assertEquals(1, units.size)
        assertTrue(units.all { it.endMs > it.beginMs })
        assertEquals(1000L, units.first().beginMs)
        assertEquals(1800L, units.last().endMs)
    }

    @Test
    fun `invalid line bounds cannot be mistaken for verified karaoke timing`() {
        assertTrue(AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "だめ", pronunciation = "다메",
            timedWords = emptyList(), lineBeginMs = 900, lineEndMs = 800,
        ).isEmpty())
    }


    @Test
    fun `partialVerifiedReadingSpansKeepTheirOwnNativeWordClocks`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "A中CDE",
            pronunciation = "가나다",
            timedWords = listOf(
                AppleTimedSourceWord("A", 100, 200),
                AppleTimedSourceWord("中", 300, 400),
                AppleTimedSourceWord("CDE", 700, 1000),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "가", "A"),
                ApplePronunciationSourceToken(2, 5, "다", "CDE"),
            ),
        )
        assertEquals(listOf("가", "다"), units.map { "가나다".substring(it.start, it.end) })
        assertEquals(listOf(100L, 700L), units.map { it.beginMs })
        assertEquals(listOf(200L, 1000L), units.map { it.endMs })
        assertEquals(listOf(0, 2), units.map { it.sourceWordIndex })
    }

    @Test
    fun `unknownReadingBetweenVerifiedAnchorsRemainsUnanimatedEvenWithLineWindow`() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "A中CDE",
            pronunciation = "가나다",
            timedWords = listOf(
                AppleTimedSourceWord("A", 100, 200),
                AppleTimedSourceWord("中", 300, 400),
                AppleTimedSourceWord("CDE", 700, 1000),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "가", "A"),
                ApplePronunciationSourceToken(2, 5, "다", "CDE"),
            ),
            lineBeginMs = 50,
            lineEndMs = 1100,
        )
        assertEquals(2, units.size)
        assertEquals(listOf("가", "다"), units.map { "가나다".substring(it.start, it.end) })
        assertEquals(listOf(100L, 700L), units.map { it.beginMs })
        assertEquals(listOf(200L, 1000L), units.map { it.endMs })
        assertEquals(listOf(0, 2), units.map { it.sourceWordIndex })
    }

    @Test fun invalidClockStillConsumesItsRepeatedNativeWord() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "かなかな", pronunciation = "카나카나",
            timedWords = listOf(
                AppleTimedSourceWord("かな", -1, -1),
                AppleTimedSourceWord("かな", 700, 900),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 2, "카나", "かな"),
                ApplePronunciationSourceToken(2, 4, "카나", "かな"),
            ),
        )
        assertEquals(listOf(AppleTimedReadingUnit(2, 4, 700, 900, 1)), units)
    }

    @Test fun missingRepeatedCellWithoutAnOffsetCannotTimeEitherOccurrence() {
        assertTrue(AppleTimedPronunciationHighlightPolicy.units(
            "かなかな", "카나카나", listOf(AppleTimedSourceWord("かな", 700, 900)),
            listOf(
                ApplePronunciationSourceToken(0, 2, "카나", "かな"),
                ApplePronunciationSourceToken(2, 4, "카나", "かな"),
            ),
        ).isEmpty())
    }

    @Test fun sharedBoundariesPreserveManyToOneAndOneToManyClocksTogether() {
        val units = AppleTimedPronunciationHighlightPolicy.units(
            sourceText = "あい今日", pronunciation = "아 이 쿄",
            timedWords = listOf(
                AppleTimedSourceWord("あい", 100, 300),
                AppleTimedSourceWord("今", 400, 500),
                AppleTimedSourceWord("日", 500, 800),
            ),
            phoneticSpans = listOf(
                ApplePronunciationSourceToken(0, 1, "아", "あ"),
                ApplePronunciationSourceToken(1, 2, "이", "い"),
                ApplePronunciationSourceToken(2, 4, "쿄", "今日"),
            ),
        )
        assertEquals(listOf(
            AppleTimedReadingUnit(0, 3, 100, 300, 0),
            AppleTimedReadingUnit(4, 5, 400, 800),
        ), units)
    }

    @Test fun sharedClockNeverBridgesAnUntimedCellOrARealPause() {
        val sounds = listOf(
            ApplePronunciationSourceToken(0, 2, "아시타", "明日"),
            ApplePronunciationSourceToken(2, 3, "우", "う"),
        )
        for (middle in listOf(
            AppleTimedSourceWord("日", -1, -1),
            AppleTimedSourceWord("日", 500, 600),
        )) {
            val units = AppleTimedPronunciationHighlightPolicy.units(
                "明日う", "아시타 우", listOf(
                    AppleTimedSourceWord("明", 100, 200),
                    middle,
                    AppleTimedSourceWord("う", 700, 900),
                ), sounds,
            )
            assertEquals(listOf(AppleTimedReadingUnit(4, 5, 700, 900, 2)), units)
        }
    }

    @Test fun literalKanaKeepsVerifiedNativeClocksAcrossVisualRowsWithoutStoredSpans() {
        val source = "かなかな"
        val reading = "카나 카나"
        val words = listOf(AppleTimedSourceWord("かな", 100, 250),
            AppleTimedSourceWord("かな", 400, 550))
        val rows = requireNotNull(AppleInterleavedReadingPolicy.plan(source, reading, listOf(
            AppleVisualSourceCell("かな", 0, 20), AppleVisualSourceCell("かな", 25, 45),
        ), emptyList()))
        val units = AppleTimedPronunciationHighlightPolicy.units(source, reading, words)
        assertEquals(listOf(
            AppleTimedReadingUnit(0, 2, 100, 250, 0),
            AppleTimedReadingUnit(3, 5, 400, 550, 1),
        ), units)
        assertEquals(listOf(AppleTimedReadingUnit(0, 2, 400, 550, 1)),
            AppleInterleavedReadingTimingPolicy.project(listOf(units), reading, rows, rows[1]).single())
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.speakingVariant(300, listOf(units)))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(300, listOf(units)))
    }

    @Test fun literalKanaNeverInventsClocksAcrossNonAdditiveSourceBoundaries() {
        for ((parts, reading) in listOf(
            listOf("き", "ゃ") to "캬",
            listOf("か", "ん") to "칸",
            listOf("そ", "う") to "소",
            listOf("か", "な") to "카너",
        )) {
            val words = parts.mapIndexed { index, part ->
                AppleTimedSourceWord(part, 100L * index, 100L * index + 100)
            }
            val units = AppleTimedPronunciationHighlightPolicy.units(
                parts.joinToString(""), reading, words,
            )
            assertTrue(units.single().isWholeLine)
        }
    }

    @Test fun storedLiteralKanaSpanCanKeepTwoSeparateNativeWordClocks() {
        val words = listOf(AppleTimedSourceWord("かな", 100, 200),
            AppleTimedSourceWord("かな", 300, 400))
        val spans = listOf(ApplePronunciationSourceToken(0, 4, "카나카나", "かなかな"))
        val source = "かなかな"
        val reading = "카나카나"
        val units = AppleTimedPronunciationHighlightPolicy.units(source, reading, words, spans)
        val rows = requireNotNull(AppleInterleavedReadingPolicy.plan(source, reading, listOf(
            AppleVisualSourceCell("かな", 0, 20), AppleVisualSourceCell("かな", 25, 45),
        ), spans))
        assertEquals(listOf(AppleTimedReadingUnit(0, 2, 100, 200, 0)),
            AppleInterleavedReadingTimingPolicy.project(listOf(units), reading, rows, rows[0]).single())
        assertEquals(listOf(AppleTimedReadingUnit(0, 2, 300, 400, 1)),
            AppleInterleavedReadingTimingPolicy.project(listOf(units), reading, rows, rows[1]).single())
        assertEquals(null, AppleTimedPronunciationHighlightPolicy.speakingVariant(250, listOf(units)))
        assertEquals(0, AppleTimedPronunciationHighlightPolicy.activeVariant(250, listOf(units)))
    }

    @Test fun storedDigraphStillUsesOnlyItsIntactWindow() {
        val units = AppleTimedPronunciationHighlightPolicy.units("きゃ", "캬", listOf(
            AppleTimedSourceWord("き", 100, 200), AppleTimedSourceWord("ゃ", 200, 350),
        ), listOf(ApplePronunciationSourceToken(0, 2, "캬", "きゃ")))
        assertEquals(listOf(AppleTimedReadingUnit(0, 1, 100, 350)), units)
    }

    @Test fun timedCoverageDistinguishesExactNativeWordsFromGroupedSourceClocks() {
        val coverage = AppleTimedReadingCoveragePolicy.summarize(
            "가 나다", listOf(
                AppleTimedReadingUnit(0, 1, 100, 200, sourceWordIndex = 0),
                AppleTimedReadingUnit(2, 4, 250, 600, sourceWordIndex = -1),
            ),
        )
        assertEquals(3, coverage.syllables)
        assertEquals(1, coverage.nativeWordSyllables)
        assertEquals(2, coverage.groupedClockSyllables)
        assertEquals(0, coverage.coarseClockSyllables)
        assertEquals(0, coverage.unownedSyllables)
    }

    @Test fun timedCoverageDoesNotDescribeOneLineSweepAsNativeWordSync() {
        val coverage = AppleTimedReadingCoveragePolicy.summarize(
            "가나다", listOf(
                AppleTimedReadingUnit(0, 3, 100, 1000, isWholeLine = true),
            ),
        )
        assertEquals(3, coverage.syllables)
        assertEquals(0, coverage.nativeWordSyllables)
        assertEquals(0, coverage.groupedClockSyllables)
        assertEquals(3, coverage.coarseClockSyllables)
        assertEquals(0, coverage.unownedSyllables)
    }

    @Test fun timedCoverageLeavesUnverifiedAndMultiplyOwnedSyllablesUnclaimed() {
        val coverage = AppleTimedReadingCoveragePolicy.summarize(
            "가나다라", listOf(
                AppleTimedReadingUnit(0, 1, 100, 200, sourceWordIndex = 0),
                AppleTimedReadingUnit(1, 3, 200, 400, sourceWordIndex = 1),
                AppleTimedReadingUnit(2, 3, 250, 400, sourceWordIndex = 2),
                AppleTimedReadingUnit(6, 7, 400, 500, sourceWordIndex = 3),
            ),
        )
        assertEquals(4, coverage.syllables)
        assertEquals(2, coverage.nativeWordSyllables)
        assertEquals(0, coverage.groupedClockSyllables)
        assertEquals(0, coverage.coarseClockSyllables)
        // '다' has two competing owners; '라' has none.
        assertEquals(2, coverage.unownedSyllables)
    }
}

/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.amprovider.xposed

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.View
import com.juren233.hyperlyricsenhanced.BuildConfig
import com.juren233.hyperlyricsenhanced.common.RootConstants
import com.juren233.hyperlyricsenhanced.common.lyric.RomanizationPolicy
import com.juren233.hyperlyricsenhanced.root.aitrans.JapaneseRomajiToHangul
import com.juren233.hyperlyricsenhanced.root.aitrans.AppleNativeReadingProjection
import com.juren233.hyperlyricsenhanced.root.aitrans.SourceReadingSpan
import java.lang.ref.WeakReference
import kotlin.math.abs


/** Respect Apple's own Japanese romanization when it has not yet shipped a
 * Hangul version. Conversion changes text only; all karaoke clocks remain
 * on Apple's original word objects. */
private fun AppleLyricsSupplementHooks.chosenAppleJapaneseReading(
    original: String?,
    official: String?,
): String? {
    official ?: return null
    if (RomanizationPolicy.isHangulPronunciation(official) ||
        pronunciationSourcePriority() !=
            RootConstants.APPLE_MUSIC_PRONUNCIATION_HANGUL_FIRST
    ) return official
    val isJapanese = original.orEmpty().any {
        it in '\u3040'..'\u30FF' || it in '\uFF66'..'\uFF9F'
    } || currentAppleLyricsSongId?.let { pronunciationState.languages(it) }.orEmpty()
        .any { it.startsWith("ja", ignoreCase = true) }
    if (!isJapanese) return official
    return JapaneseRomajiToHangul.convert(official) ?: official
}

internal fun AppleLyricsSupplementHooks.hookAppleLyricTextGetter(clazz: Class<*>, name: String) {
    val method = runCatching {
        AppleReflection.findMethod(clazz, name, parameterCount = 0)
    }.getOrNull() ?: return
    if (method.returnType != String::class.java || !lyricTextInstallDedup.markInstalled(method)) {
        return
    }
    hookRegistrar.installResultOverrideHook(method) { chain, original ->
        val originalText = original as? String
        if (AppleLyricTextTransform.isRawReadActive()) {
            return@installResultOverrideHook AppleLyricTextTransform.transform(originalText)
                ?: original
        }
        // 补全发音复用 Apple 主句原生 word；只在发音渲染调用栈内替换其显示文本。
        // 这样 word 仍保留原生父 LyricsLine、lineId、wordId 与主句时间轴。
        val scopedPronunciationText = pronunciationState.currentWordRenderContext()
            ?.displayText(chain.thisObject)
        if (scopedPronunciationText != null) {
            return@installResultOverrideHook AppleLyricTextTransform.transform(
                scopedPronunciationText
            ) ?: scopedPronunciationText
        }
        when (name) {
            lyricsRuntimeMember(
                AppleMusicRuntimeMember.LYRICS_NATIVE_TRANSLATION_TEXT_METHOD
            ) -> {
                val translationVisible = requestedAppleLyricsRowVisibility().translation
                val timedContext = diagnostics.currentBindingContext()
                // Reflection into Apple's begin/end methods may reenter a
                // metadata publication. Record only the *same* presentation
                // snapshot that passed the original holder ownership gate.
                val observedSongId = currentAppleLyricsSongId
                val observedRevision = nativeOnlineTranslationStore.revision()
                val canObserveClock = AppleLyricsNativeWindowBindingPolicy.canObserveClock(
                    timedContext, observedSongId, observedRevision,
                )
                if (!translationVisible && !canObserveClock) {
                    return@installResultOverrideHook ""
                }
                // The native line's time exists even when the translated
                // text is blank or its row is hidden. Preserve Apple's own
                // adapter-bound clock for native follow and scroll restore.
                val lineBegin = runCatching {
                    (lyricsNativeCall(chain.thisObject,
                        AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD) as? Number)?.toLong()
                }.getOrNull()
                val lineEnd = runCatching {
                    (lyricsNativeCall(chain.thisObject,
                        AppleMusicRuntimeMember.LYRICS_NATIVE_END_METHOD) as? Number)?.toLong()
                }.getOrNull()
                if (canObserveClock && lineBegin != null && lineEnd != null &&
                    lineEnd > lineBegin &&
                    AppleLyricsNativeWindowBindingPolicy.presentationUnchanged(
                        observedSongId, observedRevision,
                        currentAppleLyricsSongId, nativeOnlineTranslationStore.revision(),
                    )
                ) {
                    blurHooks.rememberVerifiedNativeWindow(
                        observedSongId, observedRevision, timedContext?.adapterInstance,
                        timedContext?.position, lineBegin, lineEnd,
                    )
                }
                if (!translationVisible) return@installResultOverrideHook ""
                // For Korean-target songs, existing official/third-party Chinese
                // content must not win over a later AI Hangul translation.
                val userTranslation = userCorrectionForNativeLine(chain.thisObject)?.translation
                val official = AppleNativeOnlineTranslationStore.sanitizeContent(originalText)
                val text = if (koreanTranslationTargetSelected()) {
                    KoreanLyricsDisplayPolicy.select(
                        userCorrection = userTranslation,
                        supplement = onlineTranslationForNativeLine(chain.thisObject),
                        official = official,
                    )
                } else {
                    userTranslation ?: selectAppleLyricsText(
                        official = official,
                        fallback = { onlineTranslationForNativeLine(chain.thisObject) },
                    ).text
                }
                val result = AppleLyricTextTransform.transform(text.orEmpty()) ?: text.orEmpty()
                // A native line may first return a blank meaning during
                // adapter onBind and return its translation later, after the
                // holder context has unwound. Record its exact native object
                // only while scoped, never by matching a chorus text/time.
                // Avoid extra raw-line reads for unscoped blank getters.
                val rawNativeSource = if ((canObserveClock || result.isNotBlank()) &&
                    lineBegin != null && lineEnd != null && lineEnd > lineBegin
                ) nativeOriginalLineText(chain.thisObject) else null
                val nativeLineStamp = if (!observedSongId.isNullOrBlank() &&
                    !rawNativeSource.isNullOrBlank() && lineBegin != null &&
                    lineEnd != null && lineEnd > lineBegin
                ) AppleTranslationNativeLineStamp(
                    observedSongId, observedRevision, rawNativeSource,
                    lineBegin, lineEnd,
                ) else null
                if (canObserveClock && nativeLineStamp != null &&
                    AppleLyricsNativeWindowBindingPolicy.presentationUnchanged(
                        observedSongId, observedRevision,
                        currentAppleLyricsSongId, nativeOnlineTranslationStore.revision(),
                    )
                ) {
                    translationLineHighlight.noteScopedNativeLine(
                        nativeLine = chain.thisObject,
                        holder = timedContext?.holder,
                        adapterOwner = timedContext?.adapterInstance,
                        adapterPosition = timedContext?.position,
                        stamp = nativeLineStamp,
                    )
                }
                // Capture the native line clock in the same holder's render
                // stack. The translation may wrap into multiple TextViews:
                // all its fragments must share ONE active-line highlight.
                if (lineBegin != null &&
                    lineEnd != null && lineEnd > lineBegin && result.isNotBlank()
                ) {
                    val restoredOwner = if (timedContext == null && nativeLineStamp != null)
                        translationLineHighlight.resolveUnscopedNativeLine(
                            chain.thisObject, nativeLineStamp,
                        ) else null
                    val meaningHolder = timedContext?.holder ?: restoredOwner?.holder
                    val meaningAdapter = timedContext?.adapterInstance ?: restoredOwner?.adapter
                    val meaningPosition = timedContext?.position ?: restoredOwner?.position
                    val hasNativeContextConsumer = meaningHolder != null ||
                        (meaningAdapter != null && meaningPosition?.let { it >= 0 } == true)
                    val displayedNativeSource = if (
                        rawNativeSource != null && hasNativeContextConsumer &&
                        AppleLyricTextTransform.isTransformEnabled()
                    ) {
                        // The host transforms each real native word getter,
                        // not the whole line. A dictionary phrase may cross
                        // word boundaries (反 + 覆 must remain 反覆).
                        val rawNativeWords = AppleLyricTextTransform.withRawReads {
                            runCatching {
                                nativeVectorItems(
                                    lyricsNativeCall(
                                        chain.thisObject,
                                        AppleMusicRuntimeMember.LYRICS_NATIVE_WORDS_METHOD,
                                    ),
                                    limit = 256,
                                ).mapNotNull { word ->
                                    lyricsNativeCall(
                                        word, AppleMusicRuntimeMember.LYRICS_NATIVE_LINE_TEXT_METHOD,
                                    ) as? String
                                }
                            }.getOrNull().orEmpty()
                        }
                        AppleNativeTranslationHighlightPolicy.displayedNativeWordSource(
                            originalLine = rawNativeSource,
                            rawWords = rawNativeWords,
                            displayWord = { AppleLyricTextTransform.transform(it) ?: it },
                        )
                    } else null
                    // Read a complete native word vector only for a real
                    // Korean meaning consumer. Retain raw line identity even
                    // when its displayed focus window needs correction.
                    val nativeFocusWindow = if (rawNativeSource != null &&
                        hasNativeContextConsumer && koreanTranslationTargetSelected()
                    ) runCatching {
                        val nativeWords = AppleLyricTextTransform.withRawReads {
                            lyricsNativeCall(chain.thisObject,
                                AppleMusicRuntimeMember.LYRICS_NATIVE_WORDS_METHOD)
                        }
                        AppleNativeTranslationHighlightPolicy.correctedFocusWindow(
                            rawNativeSource, lineBegin, lineEnd, nativeMainWordTimings(nativeWords),
                        )
                    }.getOrNull() else null
                    // The native getter may have reentered a different song
                    // while resolving text or a transformed source word. A
                    // holder-only scoped call is valid, but a stale scoped
                    // holder is NEVER replaceable with a same-text match.
                    if (AppleTranslationGetterProvenancePolicy.canRemember(
                            timedContext, observedSongId, observedRevision,
                            currentAppleLyricsSongId, nativeOnlineTranslationStore.revision(),
                            restoredOwner = restoredOwner != null,
                        )
                    ) {
                        translationLineHighlight.remember(
                            holder = meaningHolder,
                            songId = observedSongId,
                            sourceText = rawNativeSource,
                            beginMs = lineBegin,
                            endMs = lineEnd,
                            translation = result,
                            revision = observedRevision,
                            adapterPosition = meaningPosition,
                            adapterOwner = meaningAdapter,
                            displayedSourceText = displayedNativeSource,
                            nativeFocusWindow = nativeFocusWindow,
                        )
                        if (nativeFocusWindow != null) AppleLyricUiRuntimeProbe.record(
                            "meaning_verified_word_window",
                            "rawDurationMs=${lineEnd - lineBegin} " +
                                "wordDurationMs=${nativeFocusWindow.endMs - nativeFocusWindow.beginMs}",
                            null,
                        )
                    }
                }
                if (BuildConfig.DEBUG) {
                    ProviderLogger.debug(
                        "[LyricsScrollDiag] getTranslationText: line=${System.identityHashCode(chain.thisObject)}, " +
                            appleLyricTextLengthSummary(originalText, text, result)
                    )
                }
                result
            }
            lyricsRuntimeMember(
                AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_TEXT_METHOD
            ) -> {
                if (!requestedAppleLyricsRowVisibility().pronunciation ||
                    shouldHideMandarinPronunciation(lyricObject = chain.thisObject)
                ) {
                    return@installResultOverrideHook ""
                }
                // The independent full-width Hangul row owns this source line.
                // Do not also expose raw native pronunciation text when Apple
                // fails to allocate an empty native pronunciation vector.
                val originalSource = nativeOriginalLineText(chain.thisObject)
                val readingBinding = diagnostics.currentBindingContext()
                if (showHangulSupplementPronunciation() && pronunciationState.hasLineWide(
                        currentAppleLyricsSongId,
                        originalSource,
                        nativeOnlineTranslationStore.revision(),
                        pronunciationSourcePriority(),
                        holder = readingBinding?.holder,
                        adapterOwner = readingBinding?.adapterInstance,
                        adapterPosition = readingBinding?.position,
                    )
                ) return@installResultOverrideHook ""
                val originalSourceText = nativeOriginalLineText(chain.thisObject)
                val officialText = chosenAppleJapaneseReading(
                    originalSourceText,
                    RomanizationPolicy.sanitizeSupplement(originalSourceText, originalText),
                )
                val userReading = RomanizationPolicy.sanitizeSupplement(
                    originalText = nativeOriginalLineText(chain.thisObject),
                    pronunciation = userCorrectionForNativeLine(chain.thisObject)?.pronunciation,
                )?.takeIf {
                    if (RomanizationPolicy.isHangulPronunciation(it))
                        showHangulSupplementPronunciation()
                    else showNativeApplePronunciation()
                }
                val onlineReading = onlinePronunciationForNativeLine(chain.thisObject)
                // Keep Apple-native timing intact while allowing a user-selected
                // overlay preference. Hangul-first retains the previous behavior.
                val selection = ApplePronunciationSourcePolicy.select(
                    official = officialText,
                    supplement = onlineReading,
                    priority = pronunciationSourcePriority(),
                    hangulOnly = nativeOnlineTranslationStore.hasHangulPronunciation(
                        currentAppleLyricsSongId
                    ),
                    allowAppleNative = showNativeApplePronunciation(),
                    allowHangulSupplement = showHangulSupplementPronunciation(),
                )
                val onlineText = selection.text.takeIf { selection.fromSupplement && userReading == null }
                if (onlineText != null) {
                    reportApplePronunciationRuntimeDiagnostic(
                        stage = "line_text_overlay",
                        details = nativeLineDiagnosticDetails(
                            line = chain.thisObject,
                            pronunciation = onlineText,
                        ),
                    )
                }
                val text = userReading ?: selection.text
                val displayText = ApplePronunciationPolicy.nonNullDisplayText(
                    AppleLyricTextTransform.transform(text)
                )
                logApplePronunciationLineBinding(
                    line = chain.thisObject,
                    originalPronunciation = originalText,
                    officialPronunciation = officialText,
                    onlinePronunciation = onlineText,
                    displayText = displayText,
                )
                displayText
            }
            lyricsRuntimeMember(
                AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_BACKGROUND_TEXT_METHOD
            ) -> {
                if (!requestedAppleLyricsRowVisibility().pronunciation ||
                    shouldHideMandarinPronunciation(lyricObject = chain.thisObject) ||
                    !showNativeApplePronunciation()
                ) {
                    return@installResultOverrideHook ""
                }
                val text = RomanizationPolicy.sanitizeSupplement(
                    originalText = nativeOriginalBackgroundLineText(chain.thisObject),
                    pronunciation = originalText,
                )
                ApplePronunciationPolicy.nonNullDisplayText(
                    AppleLyricTextTransform.transform(text)
                )
            }
            else -> AppleLyricTextTransform.transform(originalText) ?: original
        }
    }
    ProviderLogger.debug("Apple Music 歌词文本转换 Hook 已安装: ${clazz.name}#$name")
}

internal fun AppleLyricsSupplementHooks.hookApplePronunciationWordsGetters(clazz: Class<*>) {
    hookApplePronunciationWordsGetter(
        clazz = clazz,
        methodName = lyricsRuntimeMember(
            AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_WORDS_METHOD
        ),
        parameterCount = 0,
        originalTextGetter = lyricsRuntimeMember(
            AppleMusicRuntimeMember.LYRICS_NATIVE_LINE_TEXT_METHOD
        ),
        pronunciationTextGetter = lyricsRuntimeMember(
            AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_TEXT_METHOD
        ),
        mainWordsGetter = lyricsRuntimeMember(
            AppleMusicRuntimeMember.LYRICS_NATIVE_WORDS_METHOD
        ),
        onlineFallback = true,
    )
    hookApplePronunciationWordsGetter(
        clazz = clazz,
        methodName = lyricsRuntimeMember(
            AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_BACKGROUND_WORDS_METHOD
        ),
        parameterCount = 1,
        originalTextGetter = lyricsRuntimeMember(
            AppleMusicRuntimeMember.LYRICS_NATIVE_BACKGROUND_TEXT_METHOD
        ),
        pronunciationTextGetter = lyricsRuntimeMember(
            AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_BACKGROUND_TEXT_METHOD
        ),
        mainWordsGetter = lyricsRuntimeMember(
            AppleMusicRuntimeMember.LYRICS_NATIVE_BACKGROUND_WORDS_METHOD
        ),
        onlineFallback = false,
    )
}

/** Construct an exact-owner fallback without publishing it to a holder yet. */
private fun AppleLyricsSupplementHooks.lineWideApplePronunciationPayload(
    originalText: String?,
    pronunciation: String,
    begin: Long?,
    end: Long?,
    timedWords: List<AppleTimedSourceWord>,
    phoneticSpans: List<ApplePronunciationSourceToken>,
    rawWords: List<String>,
): AppleLineWidePronunciationPayload? {
    val songId = currentAppleLyricsSongId?.takeIf(String::isNotBlank) ?: return null
    val source = originalText?.takeIf(String::isNotBlank) ?: return null
    return AppleLineWidePronunciationPayload(
        songId = songId,
        lineKey = "${begin ?: -1L}:${end ?: -1L}:${source.hashCode()}",
        sourceText = source,
        pronunciation = pronunciation,
        revision = nativeOnlineTranslationStore.revision(),
        sourcePriority = pronunciationSourcePriority(),
        lineBeginMs = begin,
        lineEndMs = end,
        timedWords = timedWords,
        phoneticSpans = phoneticSpans,
        nativeDisplay = if (AppleLyricTextTransform.isTransformEnabled()) {
            AppleNativeReadingSourceDisplay.fromWords(source, rawWords) { word ->
                AppleLyricTextTransform.transform(word) ?: word
            }
        } else null,
    )
}

/** Revoke only a reading belonging to the current native presentation. */
private fun AppleLyricsSupplementHooks.forgetLineWideApplePronunciation(originalText: String?) {
    val binding = diagnostics.currentBindingContext()
    val songId = currentAppleLyricsSongId
    val revision = nativeOnlineTranslationStore.revision()
    if (binding?.contradictsPresentation(songId, revision) == true) return
    pronunciationState.forgetLineWide(
        songId, originalText, binding?.holder,
        revision = revision,
        adapterOwner = binding?.adapterInstance,
        adapterPosition = binding?.position,
    )
}

private fun AppleLyricsSupplementHooks.rememberLineWideApplePronunciation(
    originalText: String?,
    pronunciation: String,
    begin: Long?,
    end: Long?,
    timedWords: List<AppleTimedSourceWord>,
    phoneticSpans: List<ApplePronunciationSourceToken>,
    rawWords: List<String>,
) {
    val payload = lineWideApplePronunciationPayload(
        originalText, pronunciation, begin, end, timedWords, phoneticSpans, rawWords,
    ) ?: return
    val binding = diagnostics.currentBindingContext()
    if (currentAppleLyricsSongId != payload.songId ||
        nativeOnlineTranslationStore.revision() != payload.revision ||
        binding?.contradictsPresentation(payload.songId, payload.revision) == true
    ) return
    pronunciationState.rememberLineWide(
        payload, binding?.holder, binding?.adapterInstance, binding?.position,
    )
    if (lineWideRegisteredDiagnosticCount.incrementAndGet() <= 24) {
        ApplePronunciationAnchorReporter.record(
            "stage=linewide_registered sourceChars=${payload.sourceText.length} " +
                "readingChars=${pronunciation.length} " +
                "timedWords=${timedWords.size} sourceSpans=${phoneticSpans.size} " +
                "holderKnown=${if (diagnostics.currentBindingContext()?.holder != null) 1 else 0}",
        )
    }
}

/**
 * Native layout can settle arbitrarily later than the first two delayed binds,
 * and a split-screen resize can change Japanese row boundaries without a new
 * adapter bind. Observe real source-cell layout instead of treating 156ms as a
 * measurement deadline. Every pending callback is scoped to the exact holder
 * binding generation and song/revision; weak references avoid retaining rows.
 */
internal data class AppleLineWideRetryOwner(
    val generation: Long?, val songId: String?, val revision: Long,
)

internal object AppleLineWideRetryCoalescingPolicy {
    fun sameOwner(existing: AppleLineWideRetryOwner, requested: AppleLineWideRetryOwner): Boolean =
        existing == requested

    /** Preserve the longer retry budget of the earlier bind. Advancing to
     * retry=4 at a retry=1 deadline could exhaust the chain before a native
     * source-only relayout settles, with no later holder callback to recover. */
    fun mergedAttempt(existing: Int, incoming: Int): Int = minOf(existing, incoming)

    /** A later native layout callback can need a 40ms recheck while the
     * holder's prior 120ms backoff is still queued. Keep one ticket but let
     * the earliest deadline win, including the reverse arrival order. */
    fun shouldPullDeadlineEarlier(
        existingDueAtMs: Long, nowMs: Long, newDelayMs: Long,
    ): Boolean = nowMs + newDelayMs < existingDueAtMs

    /** Do not let a late callback from a previous bind consume the next
     * holder generation's slot even when their lyric text is identical. */
    fun ownsSlot(currentTicket: Any?, callbackTicket: Any): Boolean =
        currentTicket === callbackTicket
}

internal class AppleNativePronunciationLayoutRecheck(
    private val hooks: AppleLyricsSupplementHooks,
) {
    private data class Subscription(
        val generation: Long,
        val sourceViews: List<WeakReference<View>>,
        val listener: View.OnLayoutChangeListener,
    )

    private class WeakRetryBindingContext(context: AppleLyricsBindingDiagnosticContext) {
        private val holderRef = context.holder?.let { WeakReference(it) }
        private val hadHolder = context.holder != null
        private val adapterRef = context.adapterInstance?.let { WeakReference(it) }
        private val songId = context.songId
        private val adapterClass = context.adapterClass
        private val adapterIdentity = context.adapterIdentity
        private val methodName = context.methodName
        private val position = context.position
        private val translationEnabled = context.translationEnabled
        private val pronunciationEnabled = context.pronunciationEnabled
        private val presentationRevision = context.presentationRevision

        fun restore(): AppleLyricsBindingDiagnosticContext? {
            val holder = holderRef?.get()
            if (hadHolder && holder == null) return null
            return AppleLyricsBindingDiagnosticContext(
                songId = songId, adapterClass = adapterClass,
                adapterIdentity = adapterIdentity, methodName = methodName,
                holder = holder, position = position,
                translationEnabled = translationEnabled,
                pronunciationEnabled = pronunciationEnabled,
                adapterInstance = adapterRef?.get(),
                presentationRevision = presentationRevision,
            )
        }
    }

    private class RetryTicket(
        val owner: AppleLineWideRetryOwner,
        var attempt: Int,
        var dueAtUptimeMs: Long,
        val callback: Runnable,
    )

    private val subscriptions = java.util.WeakHashMap<View, Subscription>()
    private val pendingRetries = java.util.WeakHashMap<View, RetryTicket>()

    fun forget(root: View) {
        pendingRetries.remove(root)?.let { root.removeCallbacks(it.callback) }
        val subscription = subscriptions.remove(root) ?: return
        subscription.sourceViews.forEach { reference ->
            reference.get()?.removeOnLayoutChangeListener(subscription.listener)
        }
    }

    /** Coalesce all retry sources for the exact live native holder binding.
     * Every stored callback carries only a weak root and weak holder/adapter
     * context; a WeakHashMap VALUE must never retain its View KEY. */
    fun scheduleRetry(
        root: View,
        context: AppleLyricsBindingDiagnosticContext,
        generation: Long?,
        songId: String?,
        revision: Long,
        retry: Int,
        delayMs: Long,
    ) {
        val owner = AppleLineWideRetryOwner(generation, songId, revision)
        val nowMs = SystemClock.uptimeMillis()
        val existing = pendingRetries[root]
        if (existing != null && AppleLineWideRetryCoalescingPolicy.sameOwner(
                existing.owner, owner,
            )
        ) {
            existing.attempt = AppleLineWideRetryCoalescingPolicy.mergedAttempt(
                existing.attempt, retry,
            )
            if (AppleLineWideRetryCoalescingPolicy.shouldPullDeadlineEarlier(
                    existing.dueAtUptimeMs, nowMs, delayMs,
                )
            ) {
                root.removeCallbacks(existing.callback)
                if (root.postDelayed(existing.callback, delayMs)) {
                    existing.dueAtUptimeMs = nowMs + delayMs
                } else {
                    // A failed re-post must not leave a false live ticket.
                    pendingRetries.remove(root)
                }
            }
            return
        }
        if (existing != null) {
            pendingRetries.remove(root)
            root.removeCallbacks(existing.callback)
        }
        val rootRef = WeakReference(root)
        val contextSnapshot = WeakRetryBindingContext(context)
        lateinit var ticket: RetryTicket
        val callback = Runnable {
            val currentRoot = rootRef.get() ?: return@Runnable
            if (!AppleLineWideRetryCoalescingPolicy.ownsSlot(
                    pendingRetries[currentRoot], ticket,
                )
            ) return@Runnable
            pendingRetries.remove(currentRoot)
            if (!currentRoot.isAttachedToWindow ||
                hooks.lineWideBindingGeneration[currentRoot] != owner.generation ||
                hooks.currentAppleLyricsSongId != owner.songId ||
                hooks.nativeOnlineTranslationStore.revision() != owner.revision
            ) return@Runnable
            val currentContext = contextSnapshot.restore() ?: return@Runnable
            hooks.bindLineWidePronunciation(currentContext, currentRoot, retry = ticket.attempt)
        }
        ticket = RetryTicket(owner, retry, nowMs + delayMs, callback)
        pendingRetries[root] = ticket
        if (!root.postDelayed(callback, delayMs)) pendingRetries.remove(root)
    }

    fun observe(
        root: View,
        context: AppleLyricsBindingDiagnosticContext,
        songId: String?,
        revision: Long,
    ) {
        val generation = hooks.lineWideBindingGeneration[root] ?: return
        if (subscriptions[root]?.generation == generation) return
        forget(root)
        val sourceViews = hooks.lineWidePronunciationRow.nativeSourceLayoutViews(root)
        if (sourceViews.isEmpty()) return
        val rootRef = WeakReference(root)
        val holderRef = context.holder?.let { WeakReference(it) }
        val hadHolder = context.holder != null
        val adapterRef = context.adapterInstance?.let { WeakReference(it) }
        val contextSongId = context.songId
        val adapterClass = context.adapterClass
        val adapterIdentity = context.adapterIdentity
        val methodName = context.methodName
        val position = context.position
        val translationEnabled = context.translationEnabled
        val pronunciationEnabled = context.pronunciationEnabled
        // The listener lives in a WeakHashMap whose VALUE must not strongly
        // capture its View KEY through BindingDiagnosticContext.holder.
        // All other context fields above are already detached snapshots.
        val presentationRevision = context.presentationRevision
        var previousGeometry = hooks.lineWidePronunciationRow.nativeSourceGeometry(root)
        var scheduled = false
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (scheduled) return@OnLayoutChangeListener
            val currentRoot = rootRef.get() ?: return@OnLayoutChangeListener
            if (hooks.lineWideBindingGeneration[currentRoot] != generation ||
                hooks.currentAppleLyricsSongId != songId ||
                hooks.nativeOnlineTranslationStore.revision() != revision
            ) return@OnLayoutChangeListener
            scheduled = true
            currentRoot.post {
                scheduled = false
                val stillCurrent = rootRef.get() ?: return@post
                if (!stillCurrent.isAttachedToWindow ||
                    hooks.lineWideBindingGeneration[stillCurrent] != generation ||
                    hooks.currentAppleLyricsSongId != songId ||
                    hooks.nativeOnlineTranslationStore.revision() != revision
                ) return@post
                // All native layout callbacks for this frame share one
                // settled measurement. Do not rescan the whole flexbox once
                // for every individual word child (quadratic UI-thread work).
                val nextGeometry = hooks.lineWidePronunciationRow.nativeSourceGeometry(stillCurrent)
                if (nextGeometry == previousGeometry) return@post
                previousGeometry = nextGeometry
                if (hadHolder && holderRef?.get() == null) return@post
                val freshContext = AppleLyricsBindingDiagnosticContext(
                    songId = contextSongId,
                    adapterClass = adapterClass,
                    adapterIdentity = adapterIdentity,
                    methodName = methodName,
                    holder = holderRef?.get(),
                    position = position,
                    translationEnabled = translationEnabled,
                    pronunciationEnabled = pronunciationEnabled,
                    adapterInstance = adapterRef?.get(),
                    presentationRevision = presentationRevision,
                )
                // A layout recheck must not bind a second translation highlighter.
                hooks.bindLineWidePronunciation(freshContext, stillCurrent, retry = 3)
            }
        }
        sourceViews.forEach { it.addOnLayoutChangeListener(listener) }
        subscriptions[root] = Subscription(
            generation = generation,
            sourceViews = sourceViews.map { WeakReference(it) },
            listener = listener,
        )
    }
}

/** Bind only after Apple finished creating/reusing the source lyric's real ViewHolder. */
internal fun AppleLyricsSupplementHooks.bindLineWidePronunciation(
    context: AppleLyricsBindingDiagnosticContext,
    root: android.view.View?,
    retry: Int = 0,
) {
    val songId = currentAppleLyricsSongId
    val revision = nativeOnlineTranslationStore.revision()
    if (context.contradictsPresentation(songId, revision)) return
    val bindingGeneration = root?.let { lineWideBindingGeneration[it] }
    val observedCells = runCatching {
        lineWidePronunciationRow.visibleNativeCellTexts(root).orEmpty()
    }.getOrDefault(emptyList())
    if (currentAppleLyricsSongId != songId ||
        nativeOnlineTranslationStore.revision() != revision ||
        (root != null && lineWideBindingGeneration[root] != bindingGeneration)
    ) return
    val bindingOwnerIsCurrent = {
        currentAppleLyricsSongId == songId &&
            nativeOnlineTranslationStore.revision() == revision &&
            (root == null || lineWideBindingGeneration[root] == bindingGeneration)
    }
    val bindingIsCurrent = {
        bindingOwnerIsCurrent() &&
            requestedAppleLyricsRowVisibility().pronunciation &&
            showHangulSupplementPronunciation() && !shouldHideMandarinPronunciation()
    }
    val payload = runCatching {
        pronunciationState.lineWideForHolder(
            holder = context.holder,
            songId = songId,
            observedSourceText = null,
            revision = revision,
            observedSourceCells = observedCells,
            adapterOwner = context.adapterInstance,
            adapterPosition = context.position,
        )
    }.getOrNull()
    // Verify the actual Japanese source cells, independent of whether the
    // following translation is Korean, English, Chinese or something else.
    // This also prevents recycled holders from displaying the wrong line.
    // A ViewHolder-specific payload came from the same native lyric instance;
    // it may safely precede a Japanese-language translation. Source-only cached
    // lookups still require a strict no-Japanese-continuation guard.
    val holderPayload = runCatching {
        pronunciationState.lineWideForHolder(
            holder = context.holder,
            songId = songId,
            observedSourceText = null,
            revision = revision,
            adapterOwner = context.adapterInstance,
            adapterPosition = context.position,
        )
    }.getOrNull()
    val trustedHolder = payload != null && payload === holderPayload
    val sourceMatches = runCatching {
        payload == null || (if (trustedHolder) {
            AppleLineWidePronunciationRowPolicy.insertionIndex(
                payload.displayedSourceText, observedCells,
            )
        } else {
            AppleLineWidePronunciationRowPolicy.verifiedInsertionIndex(
                payload.displayedSourceText, observedCells,
            )
        }) != null
    }.getOrDefault(false)
    if (!bindingOwnerIsCurrent()) return
    val shown = AppleRowBindFailureIsolation.bindPronunciation(bind = {
        val result = lineWidePronunciationRow.bind(
            root = root,
            payload = payload.takeIf { sourceMatches },
            currentSongId = songId,
            currentRevision = revision,
            visible = requestedAppleLyricsRowVisibility().pronunciation &&
                showHangulSupplementPronunciation() && !shouldHideMandarinPronunciation(),
            currentSourcePriority = pronunciationSourcePriority(),
            trustedHolder = trustedHolder,
            playbackPositionMs = { appleLyricsCurrentPlaybackPositionMs() },
            timelineAdvancing = { playbackHooks().isTimelineAdvancing() },
            isCurrentBinding = bindingIsCurrent,
            isBindingOwnerCurrent = bindingOwnerIsCurrent,
            onNeedsRebind = {
                if (root != null && root.isAttachedToWindow && bindingIsCurrent()) {
                    // ReadingView already posts this outside layout; binding at
                    // retry=1 avoids duplicating the translation highlight while
                    // preserving delayed native-measurement retry windows.
                    bindLineWidePronunciation(context, root, retry = 1)
                }
            },
        )
        // Preserve Apple's native position and timing while scaling text.
        if (bindingOwnerIsCurrent()) lineWidePronunciationRow.fitNativeHangulSize(root)
        result
    }, recover = { failure ->
        if (bindingOwnerIsCurrent()) runCatching { lineWidePronunciationRow.clear(root) }
        runCatching { Log.w("AppleLyricsSupplement", "Pronunciation bind failed", failure) }
    })
    if (!bindingOwnerIsCurrent()) return
    if (retry == 0) {
        val meaningEnabled = AppleNativeTranslationHighlightPolicy.eligibleKoreanMeaning(
            translationVisible = requestedAppleLyricsRowVisibility().translation,
            koreanTargetSelected = koreanTranslationTargetSelected(),
        )
        translationLineHighlight.bind(
            holder = context.holder,
            root = root,
            currentSongId = songId,
            revision = revision,
            enabled = meaningEnabled,
            playbackPositionMs = { appleLyricsCurrentPlaybackPositionMs() },
            observedSourceCells = observedCells,
            observeSourceCells = { currentRoot ->
                runCatching {
                    lineWidePronunciationRow.visibleNativeCellTexts(currentRoot).orEmpty()
                }.getOrDefault(emptyList())
            },
            holderAdapterPosition = context.position,
            adapterOwner = context.adapterInstance,
            isCurrent = bindingOwnerIsCurrent,
            liveMeaningEligible = {
                AppleNativeTranslationHighlightPolicy.mayRunQueuedMeaningBind(
                    originallyEnabled = meaningEnabled,
                    translationVisibleNow = requestedAppleLyricsRowVisibility().translation,
                    koreanTargetSelectedNow = koreanTranslationTargetSelected(),
                )
            },
        )
    }
    if (!bindingOwnerIsCurrent()) return
    // The holder may bind before the flexbox has its measured line breaks.
    // Even when the first single-block reading was shown, re-check native
    // geometry after layout so wrapped Japanese receives per-row Hangul.
    val canInterleave = payload?.let { candidate ->
        AppleInterleavedReadingPolicy.hasPotentialRowProjection(
            candidate.sourceText, candidate.pronunciation, candidate.phoneticSpans,
        )
    } == true
    val needsLayoutRecheck = shown && canInterleave && retry < 2
    // A non-projectable full-block ReadingView also copies the native source
    // Typeface. Watch its actual source layout so a same-size font switch can
    // trigger the binding's new source-font ownership check even without an
    // adapter rebind. The generation-scoped observer deduplicates callbacks.
    if (root != null && AppleLineWidePronunciationRowPolicy.shouldObserveSourceLayout(
            readingShown = shown, canInterleave = canInterleave,
    )) {
        lineWideLayoutRecheck.observe(root, context, songId, revision)
    }
    // A width change first removes our old full-width children so the native
    // flexbox can measure source-only rows. That is a deliberate two-phase
    // reflow and needs one more frame even if the observer was the caller.
    val maxLayoutRetries = if (canInterleave) 5 else 2
    if (retry < maxLayoutRetries && root != null &&
        (needsLayoutRecheck || (!shown &&
            (canInterleave || nativeOnlineTranslationStore.hasHangulPronunciation(songId) ||
                nativeOnlineTranslationStore.hasAiHangulPronunciation(songId))))
    ) {
        lineWideLayoutRecheck.scheduleRetry(
            root = root,
            context = context,
            generation = lineWideBindingGeneration[root],
            songId = songId,
            revision = revision,
            retry = retry + 1,
            delayMs = if (retry == 0) 36L else if (retry == 1) 120L else 40L,
        )
    }
    AppleLyricUiRuntimeProbe.record(
        "native_lyric_holder",
        "lineWide=${if (shown) 1 else 0} " +
            "candidate=${if (payload != null) 1 else 0} " +
            "sourceCells=${observedCells.size} " +
            "translationEnabled=${if (requestedAppleLyricsRowVisibility().translation) 1 else 0}",
        root,
    )
    val count = if (shown) lineWideShownDiagnosticCount.incrementAndGet()
        else lineWideMissingDiagnosticCount.incrementAndGet()
    if (count <= 24) {
        ApplePronunciationAnchorReporter.record(
            "stage=linewide_holder_bound shown=${if (shown) 1 else 0} " +
                "candidate=${if (payload != null) 1 else 0} " +
                "sourceMatch=${if (sourceMatches) 1 else 0} " +
                "sourceCells=${observedCells.size} " +
                "readingChars=${payload?.pronunciation?.length ?: 0} " +
                "nativeTimedWords=${payload?.timedWords?.size ?: 0} " +
                "sourcePhoneticSpans=${payload?.phoneticSpans?.size ?: 0} " +
                "position=${context.position ?: -1}",
        )
    }
}

/**
 * Hook Apple 的两个逐词布局构建方法。补全发音传入的是主句原生 word vector，
 * 此处只在该 vector 被消费的调用栈内替换显示文本，退出后立即恢复主句原文。
 */
internal fun AppleLyricsSupplementHooks.hookApplePronunciationWordRendering() {
    val wordVectorClassName = hookResolver.resolveClass(
        AppleMusicHookPoint.LYRICS_WORD_VECTOR_CLASS
    ).target.className
    hookResolver.resolveClasses(AppleMusicHookPoint.LYRICS_WORD_RENDER_ADAPTER)
        .forEach { resolvedClass ->
            val adapterClass = resolvedClass.clazz
            val renderMethods = generateSequence(adapterClass) { it.superclass }
                .flatMap { it.declaredMethods.asSequence() }
                .filter { method ->
                    method.parameterTypes.firstOrNull()?.name == wordVectorClassName &&
                        method.returnType.name == "android.util.ArrayMap"
                }
                .distinctBy { method ->
                    method.name to method.parameterTypes.joinToString { it.name }
                }
                .toList()
            renderMethods.forEach { method ->
                if (!pronunciationRenderInstallDedup.markInstalled(method)) return@forEach
                method.isAccessible = true
                hookRegistrar.installScopedHook(
                    executable = method,
                    enter = enter@{ chain ->
                        val vector = chain.args.firstOrNull() ?: return@enter false
                        // Do not discard a one-shot plan until we have a
                        // usable native mapping. An early measurement pass may
                        // probe the same vector before its words are ready.
                        val plan = pronunciationState.peekRenderPlan(vector)
                        if (plan == null) {
                            if (
                                nativeOnlineTranslationStore.hasPronunciation(
                                    currentAppleLyricsSongId
                                ) && nativeVectorSize(vector) > 0
                            ) {
                                reportApplePronunciationRuntimeDiagnostic(
                                    stage = "render_plan_miss",
                                    details = "method=${method.declaringClass.name}#" +
                                        "${method.name}/${method.parameterCount}, " +
                                        "vector=${System.identityHashCode(vector)}, " +
                                        "words=${nativeVectorSize(vector)}, " +
                                        "args=${applePronunciationRenderArgumentSummary(chain.args)}",
                                    dedupeKey = "render_plan_miss:${method.name}:" +
                                        method.parameterCount,
                                )
                            }
                            return@enter false
                        }
                        val attempt = buildApplePronunciationWordRenderContext(vector, plan)
                        if (attempt.context == null) {
                            // An early native render probe can see zero cells
                            // before the vector settles. Only a proved
                            // unrenderable native map triggers fallback; the old
                            // retry semantics remain for incomplete probes.
                            if (!attempt.unrenderableNativeWords) return@enter false
                            // The vector may differ from the getter snapshot.
                            // Do not let a second render attempt reuse the
                            // stale native word plan. The outer holder bind
                            // can still install the intact line-wide Hangul
                            // reading only if all native pronunciation cells
                            // can be hidden in THIS same render scope.
                            val owner = diagnostics.currentBindingContext()
                            val fallback = ApplePronunciationRenderFailurePolicy.currentFallback(
                                plan, currentAppleLyricsSongId,
                                nativeOnlineTranslationStore.revision(),
                                binding = owner,
                                sourcePriority = pronunciationSourcePriority(),
                                hangulVisible = requestedAppleLyricsRowVisibility().pronunciation &&
                                    showHangulSupplementPronunciation() &&
                                    !shouldHideMandarinPronunciation(),
                            )
                            val silentWords = ApplePronunciationWordRenderMapPolicy.silentFallback(
                                attempt.observedWordKeys, attempt.nativeWordCount,
                            )
                            if (fallback != null && owner?.holder != null && silentWords != null) {
                                val nativeTimings = nativeMainWordTimings(vector)
                                if (diagnostics.currentBindingContext() !== owner ||
                                    currentAppleLyricsSongId != fallback.songId ||
                                    nativeOnlineTranslationStore.revision() != fallback.revision ||
                                    pronunciationSourcePriority() != fallback.sourcePriority
                                ) return@enter false
                                pronunciationState.rememberLateLineWideForHolder(
                                    fallback.copy(timedWords = nativeTimings),
                                    owner.holder,
                                    owner.adapterInstance,
                                    owner.position,
                                )
                                // U+200B, not the empty string: Apple's
                                // renderer may reveal the original Japanese
                                // source when a pronunciation override is "".
                                val silentContext = ApplePronunciationWordRenderContext(
                                    displayTextByWord = silentWords,
                                    wordIdMethod = lyricsRuntimeMember(
                                        AppleMusicRuntimeMember.LYRICS_NATIVE_WORD_ID_METHOD,
                                    ),
                                    beginMethod = lyricsRuntimeMember(
                                        AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD,
                                    ),
                                    endMethod = lyricsRuntimeMember(
                                        AppleMusicRuntimeMember.LYRICS_NATIVE_END_METHOD,
                                    ),
                                )
                                if (wordKeyAmbiguityDiagnosticCount.incrementAndGet() <= 24) {
                                    ApplePronunciationAnchorReporter.record(
                                        "stage=render_word_fallback_registered " +
                                            "nativeCells=${nativeVectorSize(vector)}",
                                    )
                                }
                                consumeApplePronunciationRenderPlan(vector)
                                // The scoped hook pops only when enter=true.
                                // Make this the FINAL action: if earlier
                                // diagnostics fail, no ThreadLocal context
                                // must leak into the Japanese source getter.
                                pronunciationState.pushWordRenderContext(silentContext)
                                return@enter true
                            }
                            // With a missing key or truncated vector we
                            // cannot suppress every native pronunciation
                            // cell. Never add a second Hangul row beside
                            // unsuppressible Japanese; retain the pending
                            // plan if a later native probe becomes readable.
                            return@enter false
                        }
                        val context = requireNotNull(attempt.context)
                        consumeApplePronunciationRenderPlan(vector)
                        reportApplePronunciationRuntimeDiagnostic(
                            stage = "render_plan_consumed",
                            details = "method=${method.declaringClass.name}#" +
                                "${method.name}/${method.parameterCount}, " +
                                "vector=${System.identityHashCode(vector)}, " +
                                "words=${nativeVectorSize(vector)}, " +
                                "pronunciationChars=${plan.pronunciation.length}, " +
                                "args=${applePronunciationRenderArgumentSummary(chain.args)}",
                            dedupeKey = "render_plan_consumed:${method.name}:" +
                                method.parameterCount,
                        )
                        pronunciationState.pushWordRenderContext(context)
                        true
                    },
                    after = { _, _ -> Unit },
                    exit = { pronunciationState.popWordRenderContext() },
                )
                ProviderLogger.debug(
                    "Apple Music 发音主句时间轴渲染 Hook 已安装: " +
                        "${method.declaringClass.name}#${method.name}/${method.parameterCount}"
                )
            }
        }
}

private fun AppleLyricsSupplementHooks.hookApplePronunciationWordsGetter(
    clazz: Class<*>,
    methodName: String,
    parameterCount: Int,
    originalTextGetter: String,
    pronunciationTextGetter: String,
    mainWordsGetter: String,
    onlineFallback: Boolean,
) {
    val method = runCatching {
        AppleReflection.findMethod(clazz, methodName, parameterCount = parameterCount)
    }.getOrNull() ?: return
    if (!nativeTextInstallDedup.markInstalled(method)) return

    hookRegistrar.installResultOverrideHook(method) { chain, original ->
        if (AppleLyricTextTransform.isRawReadActive()) {
            return@installResultOverrideHook original
        }
        val line = chain.thisObject ?: return@installResultOverrideHook original
        val observedSongId = currentAppleLyricsSongId
        val observedRevision = nativeOnlineTranslationStore.revision()
        val observedBinding = diagnostics.currentBindingContext()
        fun getterIsCurrent(): Boolean =
            currentAppleLyricsSongId == observedSongId &&
                nativeOnlineTranslationStore.revision() == observedRevision &&
                diagnostics.currentBindingContext() === observedBinding &&
                observedBinding?.contradictsPresentation(observedSongId, observedRevision) != true
        if (!getterIsCurrent()) return@installResultOverrideHook original
        if (!requestedAppleLyricsRowVisibility().pronunciation ||
            shouldHideMandarinPronunciation(lyricObject = line) ||
            (!onlineFallback && !showNativeApplePronunciation())
        ) {
            return@installResultOverrideHook emptyApplePronunciationWords(
                originalVector = original,
                mainWords = null,
            ) ?: original
        }
        val originalText = nativeRawLineText(line, originalTextGetter)
        val officialPronunciation = chosenAppleJapaneseReading(
            originalText,
            RomanizationPolicy.sanitizeSupplement(
                originalText = originalText,
                pronunciation = nativeRawLineText(line, pronunciationTextGetter),
            ),
        )
        val onlinePronunciation = if (onlineFallback) {
            onlinePronunciationForNativeLine(line)
        } else {
            null
        }
        val userPronunciation = if (onlineFallback) {
            RomanizationPolicy.sanitizeSupplement(
                originalText = originalText,
                pronunciation = userCorrectionForNativeLine(line)?.pronunciation,
            )?.takeIf {
                if (RomanizationPolicy.isHangulPronunciation(it))
                    showHangulSupplementPronunciation()
                else showNativeApplePronunciation()
            }
        } else {
            null
        }
        val selectedPronunciation = userPronunciation?.let {
            ApplePronunciationSourcePolicy.Selection(it, fromSupplement = true)
        } ?: ApplePronunciationSourcePolicy.select(
            official = officialPronunciation,
            supplement = onlinePronunciation,
            priority = pronunciationSourcePriority(),
            hangulOnly = nativeOnlineTranslationStore.hasHangulPronunciation(
                currentAppleLyricsSongId
            ),
            allowAppleNative = showNativeApplePronunciation(),
            allowHangulSupplement = showHangulSupplementPronunciation(),
        )
        val rawOfficialVector = RomanizationPolicy.sanitizeSupplement(
            originalText = originalText,
            pronunciation = nativeRawWordVectorText(original),
        )
        val hasValidOfficialWords = selectedPronunciation.text != null &&
            !selectedPronunciation.fromSupplement &&
            officialPronunciation != null &&
            rawOfficialVector != null &&
            // Conversion of native ja-Latn to Hangul changes the displayed
            // characters: don't accidentally render Apple's original Latin
            // phonetic vector as though it already contained Hangul.
            (!RomanizationPolicy.isHangulPronunciation(officialPronunciation) ||
                (RomanizationPolicy.isHangulPronunciation(rawOfficialVector) &&
                    RomanizationPolicy.sameHangulSounds(
                        rawOfficialVector, officialPronunciation,
                    )))
        val mainWords = runCatching {
            AppleReflection.call(
                line,
                mainWordsGetter,
                *chain.args.toTypedArray(),
            )
        }.getOrNull()
        val hasCompatibleOfficialWords = hasValidOfficialWords &&
            ApplePronunciationPolicy.hasCompatibleOfficialWordTiming(
                mainWordBegins = nativeRenderableWordBegins(mainWords),
                pronunciationWordBegins = nativeRenderableWordBegins(original),
            )
        val mainTimingPronunciation = when {
            selectedPronunciation.fromSupplement -> selectedPronunciation.text
            selectedPronunciation.text != null &&
                officialPronunciation != null && !hasCompatibleOfficialWords -> {
                reportApplePronunciationRuntimeDiagnostic(
                    stage = "official_word_timing_fallback",
                    details = nativeLineDiagnosticDetails(
                        line = line,
                        pronunciation = officialPronunciation,
                    ) + ", method=$methodName/$parameterCount, " +
                        "mainBegins=${nativeRenderableWordBegins(mainWords)}, " +
                        "officialBegins=${nativeRenderableWordBegins(original)}",
                    dedupeKey = "official_word_timing_fallback:$methodName:" +
                        runCatching {
                            lyricsNativeCall(
                                line,
                                AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD,
                            )
                        }
                            .getOrNull(),
                )
                officialPronunciation
            }
            else -> null
        }
        val wordTrack = ApplePronunciationPolicy.wordTrack(
            hasValidOfficialPronunciation = hasCompatibleOfficialWords,
            hasOnlinePronunciation = mainTimingPronunciation != null,
        )
        // Reflected host getters can reenter a new presentation. Never
        // publish or revoke the previous presentation's computed reading.
        if (!getterIsCurrent()) return@installResultOverrideHook original
        // A background-vocal getter may run during the foreground holder bind.
        // Only the foreground track registers or promotes a line-wide reading.
        if (onlineFallback && wordTrack != ApplePronunciationWordTrack.MAIN_LINE_TIMING) {
            forgetLineWideApplePronunciation(originalText)
        }
        val resolvedWords = when (wordTrack) {
            ApplePronunciationWordTrack.OFFICIAL -> {
                original
            }
            ApplePronunciationWordTrack.MAIN_LINE_TIMING -> {
                val pronunciation = requireNotNull(mainTimingPronunciation)
                val begin = runCatching {
                    (lyricsNativeCall(line, AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD)
                        as Number).toLong()
                }.getOrNull()
                val end = runCatching {
                    (lyricsNativeCall(line, AppleMusicRuntimeMember.LYRICS_NATIVE_END_METHOD)
                        as Number).toLong()
                }.getOrNull()
                val nativeWordCount = nativeVectorSize(mainWords)
                val nativeVectorWords = nativeVectorItems(
                    mainWords, limit = ApplePronunciationWordRenderMapPolicy.MAX_NATIVE_WORDS,
                )
                val nativeReadouts = AppleLyricTextTransform.withRawReads {
                    nativeVectorWords.map { word ->
                        val whitespace = runCatching {
                            lyricsNativeCall(
                                word, AppleMusicRuntimeMember.LYRICS_NATIVE_WHITESPACE_METHOD,
                            ) as? Boolean
                        }.getOrNull() == true
                        val text = runCatching {
                            lyricsNativeCall(
                                word, AppleMusicRuntimeMember.LYRICS_NATIVE_LINE_TEXT_METHOD,
                            ) as? String
                        }.getOrNull()
                        text to whitespace
                    }
                }
                val nativeTexts = nativeReadouts.filterNot { it.second }
                    .map { it.first.orEmpty() }
                val blankWhitespaceIndices = nativeReadouts.indices.filter { index ->
                    val (text, whitespace) = nativeReadouts[index]
                    whitespace && text?.isBlank() == true
                }.toSet()
                // Raw AI anchors are not render evidence. Both full and
                // partial spans must pass the same raw-source and sound checks
                // regardless of which provider supplied the selected reading.
                val sourceSpans = if (begin != null && end != null) {
                    nativeOnlineTranslationStore.soundMatchedPronunciationSpans(
                        currentAppleLyricsSongId, begin, end, originalText, pronunciation,
                    ) ?: nativeOnlineTranslationStore.soundMatchedPartialPronunciationSpans(
                        currentAppleLyricsSongId, begin, end, originalText, pronunciation,
                    )
                } else null
                val nativeProjection = AppleNativeReadingProjection.projectForNativeKaraoke(
                    original = originalText.orEmpty(),
                    appleWords = nativeTexts,
                    spans = sourceSpans.orEmpty().map { span ->
                        SourceReadingSpan(span.start, span.end, span.source, "", span.hangul)
                    },
                    pronunciation = pronunciation,
                )
                // Independently exact all-Kana native words outrank stale
                // optional provider spans even when those spans are present.
                // Mixed Kanji and non-additive Kana keep the source-verified
                // projector and its original fail-closed line-wide fallback.
                val candidateWords = ApplePronunciationPolicy.preferExactWholeKanaWords(
                    originalText.orEmpty(), nativeTexts, pronunciation,
                    nativeProjection?.words,
                )
                val verifiedWordReadings = candidateWords?.takeIf { words ->
                    ApplePronunciationPolicy.verifiedNativeSegments(
                        pronunciation, nativeTexts, words,
                    ) != null
                }
                // Avoid reflected word-id/clock reads for lines that already
                // need the fallback. Only a complete source-to-sound map can
                // request ownership of Apple's individually keyed word cells.
                val nativeKeys = if (verifiedWordReadings != null)
                    nativeVectorWords.map { word -> lyricsWordKey(word) } else emptyList()
                val nativeKeysUnique = verifiedWordReadings == null ||
                    ApplePronunciationWordRenderMapPolicy.hasUnambiguousOwnership(
                        nativeKeys,
                        expectedWordCount = nativeWordCount,
                        blankWhitespaceIndices = blankWhitespaceIndices,
                    )
                val safeWordReadings = verifiedWordReadings?.takeIf { nativeKeysUnique }
                if (!nativeKeysUnique) {
                    // Duplicate source-cell identities overwrite sound;
                    // missing identities leave source glyphs in the reading.
                    // Keep the full sound in the line-wide path instead.
                    if (wordKeyAmbiguityDiagnosticCount.incrementAndGet() <= 24) {
                        val presentKeys = nativeKeys.filterNotNull()
                        val duplicateKeys = presentKeys.size - presentKeys.toSet().size
                        ApplePronunciationAnchorReporter.record(
                            "stage=native_word_key_ambiguous_fallback " +
                                "nativeCells=$nativeWordCount " +
                                "enumeratedCells=${nativeVectorWords.size} " +
                                "missingNativeKeys=${nativeKeys.count { it == null }} " +
                                "duplicateNativeKeys=$duplicateKeys " +
                                "alignedWordRows=${verifiedWordReadings?.size ?: 0}",
                        )
                    }
                }
                if (nativeProjection?.approximate == true && safeWordReadings != null &&
                    safeWordReadings === nativeProjection?.words
                ) {
                    reportApplePronunciationRuntimeDiagnostic(
                        stage = "native_reading_approximate_fallback",
                        details = "words=${nativeTexts.size},sourceSpans=${sourceSpans?.size ?: 0}," +
                            "readingChars=${pronunciation.length}",
                        dedupeKey = "native_reading_approximate_fallback:$methodName",
                    )
                }
                // Reuse Apple's own native pronunciation-cell renderer whenever
                // every original word has a verified Hangul counterpart. This
                // inherits Apple's real word clock, font layout and highlight.
                // A partial/grouped map must not leak Japanese glyphs in empty
                // pronunciation cells; only those rows take the safe fallback.
                val presentation = ApplePronunciationPolicy.presentationMode(
                    pronunciation = pronunciation,
                    hasOfficialTimedWords = false,
                    nativeWords = nativeTexts,
                    alignedWords = safeWordReadings,
                )
                if (!getterIsCurrent()) return@installResultOverrideHook original
                if (presentation == ApplePronunciationPresentationMode.HIDDEN) {
                    // The old-cache pronunciation can contain an unattached
                    // Hangul jamo. Do not route it to the Latin word splitter
                    // or silently display its Japanese main-word vector as
                    // another phonetic line. Wait for a valid refreshed track.
                    if (onlineFallback) forgetLineWideApplePronunciation(originalText)
                    emptyApplePronunciationWords(original, mainWords) ?: original
                } else if (presentation == ApplePronunciationPresentationMode.LINE_WIDE) {
                    if (onlineFallback) {
                        val nativeTimings = nativeMainWordTimings(mainWords)
                        if (!getterIsCurrent()) return@installResultOverrideHook original
                        rememberLineWideApplePronunciation(
                            originalText = originalText,
                            pronunciation = pronunciation,
                            rawWords = nativeTexts,
                            begin = begin,
                            end = end,
                            // Missing native word clocks remain explicit gaps.
                            // A separately supplied line clock must not become
                            // a fake word covering the entire source string.
                            timedWords = nativeTimings,
                            phoneticSpans = sourceSpans.orEmpty().map { span ->
                                ApplePronunciationSourceToken(
                                    sourceStart = span.start,
                                    sourceEnd = span.end,
                                    hangul = span.hangul,
                                    sourceText = span.source,
                                )
                            },
                        )
                    }
                    if (!getterIsCurrent()) return@installResultOverrideHook original
                    reportApplePronunciationRuntimeDiagnostic(
                        stage = "safe_line_reading_registered",
                        details = "words=${nativeTexts.size},readingChars=${pronunciation.length}," +
                            "status=${if (begin != null && end != null) "ai_or_provider" else "unknown"}",
                        dedupeKey = "safe_line_reading:$methodName",
                    )
                    val empty = emptyApplePronunciationWords(original, mainWords)
                    if (empty == null) {
                        reportApplePronunciationRuntimeDiagnostic(
                            stage = "linewide_native_vector_unavailable",
                            details = nativeLineDiagnosticDetails(line, pronunciation),
                            dedupeKey = "linewide_native_vector_unavailable:$methodName",
                        )
                    }
                    empty ?: original
                } else {
                    if (onlineFallback) forgetLineWideApplePronunciation(originalText)
                    mainWords?.takeIf { nativeVectorSize(it) > 0 }?.also { vector ->
                        val lateFallback = if (onlineFallback &&
                            RomanizationPolicy.isHangulPronunciation(pronunciation)
                        ) lineWideApplePronunciationPayload(
                            originalText, pronunciation, begin, end,
                            timedWords = emptyList(),
                            phoneticSpans = sourceSpans.orEmpty().map { span ->
                                ApplePronunciationSourceToken(
                                    sourceStart = span.start,
                                    sourceEnd = span.end,
                                    hangul = span.hangul,
                                    sourceText = span.source,
                                )
                            },
                            rawWords = nativeTexts,
                        ) else null
                        // Source display conversion above can invoke native
                        // getters. Check again at the actual publication edge.
                        if (!getterIsCurrent()) return@installResultOverrideHook original
                        registerApplePronunciationRenderPlan(
                            vector = vector,
                            pronunciation = pronunciation,
                            alignedWords = safeWordReadings,
                            lateLineWideFallback = lateFallback,
                        )
                        reportApplePronunciationRuntimeDiagnostic(
                            stage = "word_track_registered",
                            details = "words=${nativeVectorSize(vector)},mode=$presentation," +
                                "aligned=${if (safeWordReadings != null) 1 else 0}",
                            dedupeKey = "word_track_registered:$methodName",
                        )
                    } ?: emptyApplePronunciationWords(original, mainWords) ?: original
                }
            }
            ApplePronunciationWordTrack.HIDDEN -> {
                emptyApplePronunciationWords(
                    originalVector = original,
                    mainWords = null,
                ) ?: original
            }
        }
        AppleLyricUiRuntimeProbe.record(
            "pronunciation_word_track",
            "track=$wordTrack officialWords=${if (hasCompatibleOfficialWords) 1 else 0} " +
                "mainWords=${nativeVectorSize(mainWords)} " +
                "readingChars=${selectedPronunciation.text?.length ?: 0} " +
                "online=${if (selectedPronunciation.fromSupplement) 1 else 0}",
        )
        logApplePronunciationWordBinding(
            line = line,
            methodName = methodName,
            wordTrack = wordTrack,
            originalWords = original,
            resolvedWords = resolvedWords,
            officialPronunciation = officialPronunciation,
            onlinePronunciation = onlinePronunciation,
        )
        resolvedWords
    }
    ProviderLogger.debug(
        "Apple Music 发音逐词轨道 Hook 已安装: ${clazz.name}#$methodName/$parameterCount"
    )
}

internal fun AppleLyricsSupplementHooks.logApplePronunciationDiagnostics(songNative: Any, lines: List<Any>) {
    if (!BuildConfig.DEBUG) return
    val songId = nativeSongId(songNative) ?: return
    val ownerRevision = nativeOnlineTranslationStore.revision()

    val languages = runCatching {
        nativeVectorItems(
            lyricsNativeCall(
                songNative,
                AppleMusicRuntimeMember.LYRICS_NATIVE_SONG_PRONUNCIATION_LANGUAGES_METHOD,
            ),
            limit = 16,
        ).map(Any::toString).filter(String::isNotBlank)
    }.getOrDefault(emptyList())
    val nativeTextLines = AppleLyricTextTransform.withRawReads {
        lines.count { line ->
            runCatching {
                AppleNativeOnlineTranslationStore.sanitizeContent(
                    lyricsNativeCall(
                        line,
                        AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_TEXT_METHOD,
                    ) as? String
                ) != null
            }.getOrDefault(false)
        }
    }
    val nativeWordLines = AppleLyricTextTransform.withRawReads {
        lines.count { line ->
            runCatching {
                nativeVectorSize(
                    lyricsNativeCall(
                        line,
                        AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_WORDS_METHOD,
                    )
                ) > 0
            }.getOrDefault(false)
        }
    }
    val mainWordLines = lines.count { line ->
        runCatching {
            nativeVectorSize(
                lyricsNativeCall(line, AppleMusicRuntimeMember.LYRICS_NATIVE_WORDS_METHOD)
            ) > 0
        }
            .getOrDefault(false)
    }
    val onlineTextLines = lines.count { onlinePronunciationForNativeLine(it) != null }
    val stateSignature = listOf(
        songId,
        ownerRevision,
        languages.joinToString(","),
        nativeTextLines,
        nativeWordLines,
        onlineTextLines,
        mainWordLines,
    ).joinToString("|")
    if (!pronunciationDiagnostics.markSongSnapshotLogged(stateSignature)) return
    ProviderLogger.diagnostic(
        "Apple pronunciation: id=$songId, revision=$ownerRevision, languages=$languages, " +
            "nativeTextLines=$nativeTextLines, nativeWordLines=$nativeWordLines, " +
            "onlineTextLines=$onlineTextLines, mainWordLines=$mainWordLines"
    )
    reportApplePronunciationRuntimeDiagnostic(
        stage = "song_snapshot",
        songId = songId,
        details = "revision=$ownerRevision, languages=$languages, nativeTextLines=$nativeTextLines, " +
            "nativeWordLines=$nativeWordLines, onlineTextLines=$onlineTextLines, " +
            "mainWordLines=$mainWordLines, " +
            "pronunciationSelected=${PreferencesMonitor.isPronunciationSelected()}, " +
            "hidden=${shouldHideMandarinPronunciation(songId = songId)}",
        dedupeKey = "song_snapshot:$stateSignature",
    )
}

internal fun AppleLyricsSupplementHooks.reportApplePronunciationRuntimeDiagnostic(
    stage: String,
    songId: String? = currentAppleLyricsSongId,
    details: String,
    dedupeKey: String = stage,
) {
    if (!BuildConfig.DEBUG || !runtime.isAttached) return
    val normalizedSongId = songId?.takeIf(String::isNotBlank) ?: "unknown"
    if (!pronunciationDiagnostics.markRuntimeReported(normalizedSongId, dedupeKey)) {
        return
    }
    val message = "stage=$stage, id=$normalizedSongId, $details"
    Log.i("ApplePronunciationDiag", message)
    runCatching {
        application.contentResolver.call(
            Uri.parse("content://${RootConstants.CLASSIC_AOD_FOCUS_REFRESH_AUTHORITY}"),
            RootConstants.DEBUG_APPLE_PRONUNCIATION_DIAGNOSTIC_METHOD,
            message,
            null,
        )
    }.onFailure {
        ProviderLogger.debug(
            "Apple 发音诊断回传失败: stage=$stage, reason=${it.message}"
        )
    }
}

private fun AppleLyricsSupplementHooks.logApplePronunciationLineBinding(
    line: Any?,
    originalPronunciation: String?,
    officialPronunciation: String?,
    onlinePronunciation: String?,
    displayText: String,
) {
    val context = diagnostics.currentBindingContext() ?: return
    val begin = line?.let {
        runCatching {
            lyricsNativeCall(it, AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD) as? Number
        }
            .getOrNull()
            ?.toLong()
    }
    val source = when {
        officialPronunciation != null -> "official"
        onlinePronunciation != null -> "online"
        else -> "none"
    }
    logApplePronunciationBindingDiagnostic(
        stage = "line_getter",
        context = context,
        details = "begin=$begin, source=$source, " +
            "originalChars=${originalPronunciation.orEmpty().length}, " +
            "officialChars=${officialPronunciation.orEmpty().length}, " +
            "onlineChars=${onlinePronunciation.orEmpty().length}, " +
            "displayChars=${displayText.length}",
        dedupeKey = "line:${context.methodName}:${context.position}:$begin:" +
            "$source:${displayText.length}",
    )
}

private fun AppleLyricsSupplementHooks.logApplePronunciationWordBinding(
    line: Any?,
    methodName: String,
    wordTrack: ApplePronunciationWordTrack,
    originalWords: Any?,
    resolvedWords: Any?,
    officialPronunciation: String?,
    onlinePronunciation: String?,
) {
    val context = diagnostics.currentBindingContext() ?: return
    val begin = line?.let {
        runCatching {
            lyricsNativeCall(it, AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD) as? Number
        }
            .getOrNull()
            ?.toLong()
    }
    val alignment = if (wordTrack == ApplePronunciationWordTrack.OFFICIAL) {
        debugAppleOfficialPronunciationAlignment(
            line = line,
            pronunciationWords = resolvedWords,
        )
    } else {
        "not_official"
    }
    logApplePronunciationBindingDiagnostic(
        stage = "word_getter",
        context = context,
        details = "getter=$methodName, begin=$begin, track=$wordTrack, " +
            "originalWords=${nativeVectorSize(originalWords)}, " +
            "resolvedWords=${nativeVectorSize(resolvedWords)}, " +
            "officialChars=${officialPronunciation.orEmpty().length}, " +
            "onlineChars=${onlinePronunciation.orEmpty().length}, " +
            "alignment=$alignment",
        dedupeKey = "words:${context.methodName}:${context.position}:$begin:" +
            "$methodName:$wordTrack:${nativeVectorSize(resolvedWords)}",
    )
}

private fun AppleLyricsSupplementHooks.debugAppleOfficialPronunciationAlignment(
    line: Any?,
    pronunciationWords: Any?,
): String {
    if (!BuildConfig.DEBUG || line == null) return "unavailable"
    val mainWords = AppleLyricTextTransform.withRawReads {
        runCatching {
            lyricsNativeCall(line, AppleMusicRuntimeMember.LYRICS_NATIVE_WORDS_METHOD)
        }.getOrNull()
    }
    val main = debugAppleWordTimings(mainWords)
    val pronunciation = debugAppleWordTimings(pronunciationWords)
    val pronunciationBegins = pronunciation.mapTo(hashSetOf()) { it.begin }
    val exactMatches = main.count { it.begin in pronunciationBegins }
    val nearestDeltas = main.map { mainWord ->
        pronunciation.minOfOrNull { pronunciationWord ->
            abs(mainWord.begin - pronunciationWord.begin)
        }
    }
    return "exactBegin=$exactMatches/${main.size}, " +
        "nearestDelta=$nearestDeltas, main=${debugAppleWordTimings(main)}, " +
        "pronunciation=${debugAppleWordTimings(pronunciation)}"
}

/** Read-only native timing snapshot for Hangul rendering; no JNI object escapes the hook. */
private fun AppleLyricsSupplementHooks.nativeMainWordTimings(vector: Any?): List<AppleTimedSourceWord> =
    AppleLyricTextTransform.withRawReads {
        nativeVectorItems(vector, limit = 256).mapNotNull { word ->
            runCatching {
                if (runCatching { lyricsNativeCall(
                        word, AppleMusicRuntimeMember.LYRICS_NATIVE_WHITESPACE_METHOD,
                    ) as? Boolean }.getOrNull() == true
                ) return@mapNotNull null
                val text = lyricsNativeCall(
                    word, AppleMusicRuntimeMember.LYRICS_NATIVE_LINE_TEXT_METHOD,
                ) as? String ?: return@mapNotNull null
                if (text.isBlank()) return@mapNotNull null
                // Keep the source cursor anchored even when this particular
                // Apple word has no usable clock. Dropping the word shifts
                // later identical/repeated words onto the wrong source span.
                val begin = runCatching { (
                    lyricsNativeCall(word, AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD)
                        as? Number
                    )?.toLong() }.getOrNull() ?: -1L
                val duration = runCatching { (
                    lyricsNativeCall(word, AppleMusicRuntimeMember.LYRICS_NATIVE_DURATION_METHOD)
                        as? Number
                    )?.toLong() }.getOrNull() ?: -1L
                val validClock = begin >= 0L && duration > 0L &&
                    begin <= Long.MAX_VALUE - duration
                AppleTimedSourceWord(text, if (validClock) begin else -1L,
                    if (validClock) begin + duration else -1L)
            }.getOrNull()
        }
    }

private fun AppleLyricsSupplementHooks.debugAppleWordTimings(vector: Any?): List<AppleDebugWordTiming> =
    AppleLyricTextTransform.withRawReads {
        nativeVectorItems(vector, limit = 32).mapNotNull { word ->
            runCatching {
                val begin = (
                    lyricsNativeCall(word, AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD)
                        as Number
                    ).toInt()
                val duration = (
                    lyricsNativeCall(word, AppleMusicRuntimeMember.LYRICS_NATIVE_DURATION_METHOD)
                        as Number
                    ).toInt()
                AppleDebugWordTiming(
                    wordId = (
                        lyricsNativeCall(
                            word,
                            AppleMusicRuntimeMember.LYRICS_NATIVE_WORD_ID_METHOD,
                        ) as Number
                        ).toInt(),
                    begin = begin,
                    end = begin + duration,
                    text = (
                        lyricsNativeCall(
                            word,
                            AppleMusicRuntimeMember.LYRICS_NATIVE_LINE_TEXT_METHOD,
                        ) as? String
                        )
                        .orEmpty()
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(24),
                )
            }.getOrNull()
        }
    }

private fun AppleLyricsSupplementHooks.debugAppleWordTimings(words: List<AppleDebugWordTiming>): String =
    words.joinToString(prefix = "[", postfix = "]") { word ->
        appleWordTimingDiagnosticSummary(word.wordId, word.begin, word.end, word.text)
    }

internal fun AppleLyricsSupplementHooks.logApplePronunciationBindingDiagnostic(
    stage: String,
    context: AppleLyricsBindingDiagnosticContext,
    details: String,
    dedupeKey: String,
) {
    if (!BuildConfig.DEBUG) return
    val songId = context.songId?.takeIf(String::isNotBlank) ?: "unknown"
    if (!pronunciationDiagnostics.markBindingReported(songId, dedupeKey)) return
    Log.i(
        "ApplePronunciationBindDiag",
        "stage=$stage, id=$songId, adapter=${context.adapterClass}@" +
            "${context.adapterIdentity}, method=${context.methodName}, " +
            "position=${context.position}, translation=${context.translationEnabled}, " +
            "pronunciation=${context.pronunciationEnabled}, $details",
    )
}

private fun AppleLyricsSupplementHooks.nativeLineDiagnosticDetails(
    line: Any?,
    pronunciation: String?,
): String {
    val begin = line?.let {
        runCatching {
            lyricsNativeCall(it, AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD) as? Number
        }
            .getOrNull()
            ?.toLong()
    }
    val end = line?.let {
        runCatching {
            lyricsNativeCall(it, AppleMusicRuntimeMember.LYRICS_NATIVE_END_METHOD) as? Number
        }
            .getOrNull()
            ?.toLong()
    }
    return "begin=$begin, end=$end, pronunciationChars=${pronunciation.orEmpty().length}"
}

private fun AppleLyricsSupplementHooks.applePronunciationRenderArgumentSummary(args: List<Any?>): String =
    args.mapIndexedNotNull { index, value ->
        val resourceId = (value as? Number)?.toInt() ?: return@mapIndexedNotNull null
        val resourceName = runCatching {
            application.resources.getResourceEntryName(resourceId)
        }.getOrNull()
        "$index=$resourceId${resourceName?.let { ":$it" }.orEmpty()}"
    }.joinToString(prefix = "[", postfix = "]")

/**
 * 创建空发音向量，用于彻底隐藏发音或在主句没有原生 word 时安全降级。
 * 该路径只创建容器，绝不创建缺少父 LyricsLine 的 LyricsWord。
 */
private fun AppleLyricsSupplementHooks.emptyApplePronunciationWords(
    originalVector: Any?,
    mainWords: Any?,
): Any? {
    val vectorClass = originalVector?.javaClass ?: mainWords?.javaClass ?: return null
    return runCatching {
        AppleReflection.newInstance(vectorClass)
    }.onFailure {
        ProviderLogger.error("Apple Music 空发音向量构建失败", it)
    }.getOrNull()
}

/** 登记一次性的发音渲染计划；对应 vector 被 Apple 消费后立即移除。 */
private fun AppleLyricsSupplementHooks.registerApplePronunciationRenderPlan(
    vector: Any,
    pronunciation: String,
    alignedWords: List<com.juren233.hyperlyricsenhanced.lyric.model.LyricWordPronunciation>? = null,
    lateLineWideFallback: AppleLineWidePronunciationPayload? = null,
) {
    val owner = if (lateLineWideFallback != null)
        ApplePronunciationRenderOwner.fromBinding(diagnostics.currentBindingContext()) else null
    pronunciationState.registerRenderPlan(vector, ApplePronunciationRenderPlan(
        pronunciation = pronunciation,
        alignedWords = alignedWords,
        lateLineWideFallback = lateLineWideFallback.takeIf { owner != null },
        lateFallbackOwner = owner,
    ))
}

private fun AppleLyricsSupplementHooks.consumeApplePronunciationRenderPlan(vector: Any): ApplePronunciationRenderPlan? =
    pronunciationState.consumeRenderPlan(vector)

internal fun AppleLyricsSupplementHooks.clearPendingApplePronunciationRenderPlans() {
    pronunciationState.clearRenderPlans()
}

/**
 * 为 Apple 主句原生 word 生成仅在当前渲染栈生效的发音文本映射。
 * 发音片段沿用每个主句 word 的原生时间，不创建额外 native 对象。
 */
private data class ApplePronunciationWordRenderAttempt(
    val context: ApplePronunciationWordRenderContext? = null,
    val unrenderableNativeWords: Boolean = false,
    val observedWordKeys: List<ApplePronunciationWordKey?> = emptyList(),
    val nativeWordCount: Int = 0,
)

private fun AppleLyricsSupplementHooks.buildApplePronunciationWordRenderContext(
    vector: Any,
    plan: ApplePronunciationRenderPlan,
): ApplePronunciationWordRenderAttempt {
    val nativeCount = nativeVectorSize(vector)
    val words = nativeVectorItems(
        vector, limit = ApplePronunciationWordRenderMapPolicy.MAX_NATIVE_WORDS,
    )
    val contentIndices = words.indices.filter { index ->
        runCatching {
            lyricsNativeCall(
                words[index],
                AppleMusicRuntimeMember.LYRICS_NATIVE_WHITESPACE_METHOD,
            ) as? Boolean
        }.getOrNull() != true
    }
    val rawWordTexts = AppleLyricTextTransform.withRawReads {
        words.map { word ->
            runCatching {
                lyricsNativeCall(word, AppleMusicRuntimeMember.LYRICS_NATIVE_LINE_TEXT_METHOD)
                    as? String
            }.getOrNull()
        }
    }
    val mainWordTexts = contentIndices.map { index -> rawWordTexts[index].orEmpty() }
    val contentIndexSet = contentIndices.toHashSet()
    val blankWhitespaceIndices = words.indices.filter { index ->
        index !in contentIndexSet && rawWordTexts[index]?.isBlank() == true
    }.toSet()
    val segments = ApplePronunciationPolicy.displaySegments(
        pronunciation = plan.pronunciation,
        mainWordTexts = mainWordTexts,
        alignedWords = plan.alignedWords,
    )
    if (segments.isEmpty()) {
        if (!ApplePronunciationRenderFailurePolicy.hasUnmappablePopulatedVector(
                plan.pronunciation, nativeCount, words.size, mainWordTexts,
        )) return ApplePronunciationWordRenderAttempt()
        return ApplePronunciationWordRenderAttempt(
            unrenderableNativeWords = true,
            observedWordKeys = words.map { word -> lyricsWordKey(word) },
            nativeWordCount = nativeCount,
        )
    }
    reportApplePronunciationRuntimeDiagnostic(
        stage = "word_segments_mapped",
        details = "mainWordCount=${mainWordTexts.size}, " +
            "segmentCount=${segments.size}, visibleSegments=${segments.count(String::isNotEmpty)}",
        dedupeKey = "word_segments_mapped:${mainWordTexts.size}:${segments.size}",
    )

    // A stable native key can be shared by multiple JavaCPP wrappers of ONE
    // word, but duplicate keys inside this single vector are not a unique
    // source-cell mapping. Never silently assign the second cell's Hangul to
    // the first or expose an unkeyed Japanese source glyph as a reading.
    val keys = words.map { word -> lyricsWordKey(word) }
    val displayTextByWord = if (RomanizationPolicy.isHangulPronunciation(plan.pronunciation)) {
        ApplePronunciationWordRenderMapPolicy.build(
            allWords = keys,
            contentWords = contentIndices.map(keys::get),
            segments = segments,
            expectedWordCount = nativeCount,
            blankWhitespaceIndices = blankWhitespaceIndices,
        ) ?: run {
            if (wordKeyAmbiguityDiagnosticCount.incrementAndGet() <= 24) {
                val presentKeys = keys.filterNotNull()
                val duplicateKeys = presentKeys.size - presentKeys.toSet().size
                ApplePronunciationAnchorReporter.record(
                    "stage=render_word_key_ambiguous " +
                        "nativeCells=$nativeCount enumeratedCells=${words.size} " +
                        "missingNativeKeys=${keys.count { it == null }} " +
                        "duplicateNativeKeys=$duplicateKeys " +
                        "alignedWordRows=${contentIndices.size}",
                )
            }
            return ApplePronunciationWordRenderAttempt(
                unrenderableNativeWords = true,
                observedWordKeys = keys,
                nativeWordCount = nativeCount,
            )
        }
    } else {
        // Preserve the pre-C legacy Latin behavior; C's strict source-to-sound
        // ownership proof applies only to independently aligned Hangul cells.
        LinkedHashMap<ApplePronunciationWordKey, String>(keys.size).apply {
            keys.forEach { key -> key?.let { put(it, "") } }
            contentIndices.forEachIndexed { index, wordIndex ->
                keys[wordIndex]?.let { put(it, segments[index]) }
            }
        }
    }
    // Apple already lays out native cells; do not inject text separators or
    // guessed clock boundaries into the position-preserving word renderer.
    return ApplePronunciationWordRenderAttempt(
        context = ApplePronunciationWordRenderContext(
            displayTextByWord = displayTextByWord,
            wordIdMethod = lyricsRuntimeMember(AppleMusicRuntimeMember.LYRICS_NATIVE_WORD_ID_METHOD),
            beginMethod = lyricsRuntimeMember(AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD),
            endMethod = lyricsRuntimeMember(AppleMusicRuntimeMember.LYRICS_NATIVE_END_METHOD),
        ),
    )
}

private fun AppleLyricsSupplementHooks.lyricsWordKey(word: Any?): ApplePronunciationWordKey? = applePronunciationWordKey(
    word = word,
    wordIdMethod = lyricsRuntimeMember(AppleMusicRuntimeMember.LYRICS_NATIVE_WORD_ID_METHOD),
    beginMethod = lyricsRuntimeMember(AppleMusicRuntimeMember.LYRICS_NATIVE_BEGIN_METHOD),
    endMethod = lyricsRuntimeMember(AppleMusicRuntimeMember.LYRICS_NATIVE_END_METHOD),
)

internal fun AppleLyricsSupplementHooks.hasValidOfficialRomanization(songNative: Any?): Boolean {
    if (songNative == null) return false
    val pronunciationLanguages = nativePronunciationLanguages(songNative)
    rememberApplePronunciationLanguages(songNative, pronunciationLanguages)
    if (
        shouldHideMandarinPronunciation(
            songId = nativeSongId(songNative),
            pronunciationLanguages = pronunciationLanguages,
        )
    ) return false
    val sections = runCatching {
        lyricsNativeCall(songNative, AppleMusicRuntimeMember.LYRICS_NATIVE_SONG_SECTIONS_METHOD)
    }
        .getOrNull() ?: return false
    return nativeVectorItems(sections, limit = 8).any { section ->
        val lines = runCatching {
            lyricsNativeCall(section, AppleMusicRuntimeMember.LYRICS_NATIVE_SECTION_LINES_METHOD)
        }
            .getOrNull()
        nativeVectorItems(lines, limit = 64).any { line ->
            val pronunciation = AppleLyricTextTransform.withRawReads {
                runCatching {
                    lyricsNativeCall(
                        line,
                        AppleMusicRuntimeMember.LYRICS_NATIVE_PRONUNCIATION_TEXT_METHOD,
                    ) as? String
                }.getOrNull()
            }
            RomanizationPolicy.sanitizeSupplement(
                originalText = nativeOriginalLineText(line),
                pronunciation = pronunciation,
            ) != null
        }
    }
}

internal fun AppleLyricsSupplementHooks.rememberApplePronunciationLanguages(
    songNative: Any?,
    pronunciationLanguages: Collection<String> = nativePronunciationLanguages(songNative),
) {
    val songId = nativeSongId(songNative) ?: return
    val normalized = pronunciationLanguages
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
    if (normalized.isNotEmpty()) {
        pronunciationState.rememberLanguages(songId, normalized)
    }
}

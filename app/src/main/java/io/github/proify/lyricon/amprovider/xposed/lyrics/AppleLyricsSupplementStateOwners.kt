/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */
package io.github.proify.lyricon.amprovider.xposed

import io.github.proify.lyricon.amprovider.xposed.internal.ThreadLocalStack
import io.github.proify.lyricon.amprovider.xposed.internal.WeakIdentityMap
import java.lang.reflect.Executable
import java.lang.ref.WeakReference
import java.util.ArrayDeque
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * De-duplicates one hook-install family by method identity.
 *
 * The backing set stays a [ConcurrentHashMap.newKeySet]; callers receive only the
 * first-install decision and can no longer reach or clear the collection.
 */
internal class AppleLyricsMethodInstallDedup {
    private val methods = ConcurrentHashMap.newKeySet<Executable>()

    /** Returns true the first time [method] is registered. */
    fun markInstalled(method: Executable): Boolean = methods.add(method)
}

/**
 * Owns the pronunciation language, per-lyric-object context, one-shot render plan and
 * render-scope state.
 *
 * Container kinds are preserved: bounded concurrent song map, weak identity map,
 * identity-keyed synchronized map (with its 256-entry eviction) and a nested
 * thread-local stack. No operation waits for asynchronous work or joins; every
 * callback stays outside the monitors.
 */
internal class AppleLyricsPronunciationState {
    private val languagesBySongId = ConcurrentHashMap<String, List<String>>()
    private val languageWriteLock = Any()
    private val recentLanguageSongIds = ArrayDeque<String>()
    private val contextByLyricObject = WeakIdentityMap<Any, ApplePronunciationContext>()
    private val pendingRenderPlans = Collections.synchronizedMap(
        IdentityHashMap<Any, ApplePronunciationRenderPlan>()
    )
    private val wordRenderContexts = ThreadLocalStack<ApplePronunciationWordRenderContext>()
    /** A known native adapter/row is not interchangeable with another
     * occurrence of the same source text. Keep adapter identity weak. */
    private class LineWideScope(adapterOwner: Any?, adapterPosition: Int?) {
        private val adapter = adapterOwner?.let { WeakReference(it) }
        private val position = adapterPosition?.takeIf { it >= 0 }

        val isUnscoped: Boolean get() = adapter == null && position == null

        fun matches(adapterOwner: Any?, adapterPosition: Int?): Boolean =
            (adapter == null || adapter.get()?.let { it === adapterOwner } == true) &&
                (position == null || position == adapterPosition)
    }

    private data class LineWideEntry(
        val payload: AppleLineWidePronunciationPayload,
        val scope: LineWideScope,
    )

    private val lineWideByHolder = WeakIdentityMap<Any, LineWideEntry>()
    private val lineWideBySource = LinkedHashMap<String, LineWideEntry>()
    private val displayKeyByRawSource = HashMap<String, String>()
    private val ambiguousLineWideSources = HashSet<String>()
    private var lineWideSongId: String? = null
    private var lineWideRevision: Long = -1L

    fun rememberLanguages(songId: String, languages: List<String>) {
        synchronized(languageWriteLock) {
            // A prior song may still be referenced by a late native row bind.
            // Keep recent songs without retaining every ID for the host process lifetime.
            recentLanguageSongIds.remove(songId)
            // Evict before publishing a new ID so lock-free readers never
            // observe more than MAX_LANGUAGE_SONGS stored mappings.
            while (recentLanguageSongIds.size >= MAX_LANGUAGE_SONGS) {
                languagesBySongId.remove(recentLanguageSongIds.removeFirst())
            }
            recentLanguageSongIds.addLast(songId)
            languagesBySongId[songId] = languages
        }
    }

    fun languages(songId: String): List<String>? = languagesBySongId[songId]

    fun putContext(lyricObject: Any, context: ApplePronunciationContext) {
        contextByLyricObject[lyricObject] = context
    }

    fun contextFor(lyricObject: Any): ApplePronunciationContext? =
        contextByLyricObject[lyricObject]

    /** Registers a one-shot plan for [vector]; the caps and reset threshold are unchanged. */
    fun registerRenderPlan(vector: Any, plan: ApplePronunciationRenderPlan) {
        synchronized(pendingRenderPlans) {
            if (pendingRenderPlans.size >= MAX_RENDER_PLANS) {
                // Evict just one stale plan; clearing everything here causes
                // unrelated visible rows to lose the native word mapping.
                val pending = pendingRenderPlans.keys.iterator()
                if (pending.hasNext()) {
                    pending.next()
                    pending.remove()
                }
            }
            pendingRenderPlans[vector] = plan
        }
    }

    /** Inspect without deleting: an adapter may probe before it can map words. */
    fun peekRenderPlan(vector: Any): ApplePronunciationRenderPlan? =
        synchronized(pendingRenderPlans) { pendingRenderPlans[vector] }

    /** Consumes the plan registered for [vector], if any. */
    fun consumeRenderPlan(vector: Any): ApplePronunciationRenderPlan? =
        synchronized(pendingRenderPlans) {
            pendingRenderPlans.remove(vector)
        }

    fun clearRenderPlans() {
        synchronized(pendingRenderPlans) {
            pendingRenderPlans.clear()
        }
    }

    fun currentWordRenderContext(): ApplePronunciationWordRenderContext? =
        wordRenderContexts.current

    fun pushWordRenderContext(context: ApplePronunciationWordRenderContext) {
        wordRenderContexts.push(context)
    }

    fun popWordRenderContext() {
        wordRenderContexts.pop()
    }

    fun beginHolderBinding(holder: Any?) {
        holder?.let(lineWideByHolder::remove)
    }

    /** No strong references to Apple ViewHolders escape this method. */
    fun rememberLineWide(
        payload: AppleLineWidePronunciationPayload,
        holder: Any?,
        adapterOwner: Any? = null,
        adapterPosition: Int? = null,
    ) {
        val scope = LineWideScope(adapterOwner, adapterPosition)
        synchronized(lineWideBySource) {
            holder?.let {
                val previous = lineWideByHolder[it]
                // An observation without row proof cannot replace a
                // proven holder's payload and inherit its row identity.
                if (scope.isUnscoped && previous != null && !previous.scope.isUnscoped) {
                    if (previous.payload != payload) lineWideByHolder.remove(it)
                } else {
                    lineWideByHolder[it] = LineWideEntry(payload, scope)
                }
            }
            if (lineWideSongId != payload.songId || lineWideRevision != payload.revision) {
                lineWideBySource.clear()
                displayKeyByRawSource.clear()
                ambiguousLineWideSources.clear()
                lineWideSongId = payload.songId
                lineWideRevision = payload.revision
            }
            val source = AppleLineWidePronunciationRowPolicy.sourceKey(payload.displayedSourceText)
            val raw = payload.rawSourceKey
            val oldDisplay = displayKeyByRawSource[raw]
            if (oldDisplay != null && oldDisplay != source) {
                lineWideBySource.remove(oldDisplay)
                displayKeyByRawSource.remove(raw)
            }
            if (source.isBlank() || source in ambiguousLineWideSources) return@synchronized
            val previousEntry = lineWideBySource[source]
            val previous = previousEntry?.payload
            if (previous != null &&
                (previous.pronunciation != payload.pronunciation ||
                    previous.rawSourceKey != raw ||
                    previous.lineKey != payload.lineKey ||
                    previous.lineBeginMs != payload.lineBeginMs ||
                    previous.lineEndMs != payload.lineEndMs ||
                    // An unscoped refresh may not lend a changed word map or
                    // reading plan to the previous adapter row.
                    (previousEntry?.scope?.isUnscoped == false && scope.isUnscoped &&
                        previous.copy(repeatTimings = emptyList()) !=
                            payload.copy(repeatTimings = emptyList())))
            ) {
                lineWideBySource.remove(source)
                displayKeyByRawSource.remove(previous.rawSourceKey)
                // Even identical/empty word vectors do not identify two
                // appearances of a chorus. A different native line window
                // revokes SOURCE-only lookup; each observed holder retains
                // its own exact payload and timing occurrence.
                ambiguousLineWideSources.add(source)
            } else {
                displayKeyByRawSource[raw] = source
                // Repeated chorus text is not a unique lyric event. Keep
                // *all* native timing windows rather than letting the final
                // occurrence overwrite the first and desynchronize karaoke.
                val earlierTimings = previous?.let {
                    listOf(it.timedWords) + it.repeatTimings
                }.orEmpty().filter { it.isNotEmpty() }
                val otherTimings = earlierTimings.filter { it != payload.timedWords }.distinct()
                // Refresh this exact source's recency when it is reobserved.
                lineWideBySource.remove(source)
                val retainedScope = previousEntry?.scope?.takeIf { scope.isUnscoped } ?: scope
                lineWideBySource[source] = LineWideEntry(
                    payload.copy(repeatTimings = otherTimings), retainedScope,
                )
                // Unlike a whole-map reset, one stale fallback eviction does
                // not erase all other valid measured-line pronunciation plans.
                while (lineWideBySource.size > MAX_RENDER_PLANS) {
                    val oldest = lineWideBySource.entries.iterator()
                    val expired = oldest.next()
                    oldest.remove()
                    if (displayKeyByRawSource[expired.value.payload.rawSourceKey] == expired.key) {
                        displayKeyByRawSource.remove(expired.value.payload.rawSourceKey)
                    }
                }
            }
        }
    }

    /** A late render failure is proven only for the current adapter holder.
     * Never publish its reading to the global source cache: repeated chorus
     * text in another holder has its own clock and presentation generation. */
    fun rememberLateLineWideForHolder(
        payload: AppleLineWidePronunciationPayload,
        holder: Any,
        adapterOwner: Any? = null,
        adapterPosition: Int? = null,
    ) {
        lineWideByHolder[holder] = LineWideEntry(
            payload, LineWideScope(adapterOwner, adapterPosition),
        )
    }

    fun lineWideForHolder(
        holder: Any?,
        songId: String?,
        observedSourceText: String?,
        revision: Long,
        observedSourceCells: List<String> = emptyList(),
        adapterOwner: Any? = null,
        adapterPosition: Int? = null,
    ): AppleLineWidePronunciationPayload? {
        val pending = holder?.let { lineWideByHolder[it] }
        if (pending != null && pending.payload.songId == songId &&
            pending.payload.revision == revision
        ) {
            // Never recover a contradictory holder's clock from its own
            // source cache. Wait for the current holder's genuine getter.
            if (!pending.scope.matches(adapterOwner, adapterPosition)) return null
            val observed = observedSourceText?.let(AppleLineWidePronunciationRowPolicy::sourceKey)
            if (!observed.isNullOrBlank() && observed != pending.payload.rawSourceKey &&
                observed != AppleLineWidePronunciationRowPolicy.sourceKey(pending.payload.displayedSourceText)
            ) return null
            return pending.payload
        }
        if (songId == null ||
            (observedSourceText.isNullOrBlank() && observedSourceCells.isEmpty())
        ) return null
        synchronized(lineWideBySource) {
            if (lineWideSongId != songId || lineWideRevision != revision) return null
            if (!observedSourceText.isNullOrBlank()) {
                val exact = lineWideBySource[
                    AppleLineWidePronunciationRowPolicy.sourceKey(observedSourceText)
                ]
                if (exact != null && exact.scope.matches(adapterOwner, adapterPosition) &&
                    AppleLineWidePronunciationRowPolicy.safeSourceFallback(exact.payload)
                ) return exact.payload
            }
            // An English/Chinese translation can follow Japanese cells, so the
            // rendered text as a whole is not the original lyric's identity.
            // Prefer a single verified Japanese source prefix and fail closed
            // when two registered lines could both match the same holder.
            if (observedSourceCells.isEmpty()) return null
            return lineWideBySource.values.singleOrNull { candidate ->
                candidate.scope.matches(adapterOwner, adapterPosition) &&
                    AppleLineWidePronunciationRowPolicy.safeSourceFallback(candidate.payload) &&
                    AppleLineWidePronunciationRowPolicy.verifiedInsertionIndex(
                        candidate.payload.displayedSourceText, observedSourceCells,
                    ) != null
            }?.payload
        }
    }

    /** Used only to suppress Apple-native duplicate reading cells during line-wide presentation. */
    fun hasLineWide(
        songId: String?, sourceText: String?, revision: Long, sourcePriority: Int = 0,
        holder: Any? = null,
        adapterOwner: Any? = null,
        adapterPosition: Int? = null,
    ): Boolean {
        if (songId.isNullOrBlank() || sourceText.isNullOrBlank()) return false
        val sourceKey = AppleLineWidePronunciationRowPolicy.sourceKey(sourceText)
        val exactHolder = holder?.let { lineWideByHolder[it] }
        if (exactHolder != null && exactHolder.payload.songId == songId &&
            exactHolder.payload.revision == revision && exactHolder.payload.rawSourceKey == sourceKey
        ) {
            if (!exactHolder.scope.matches(adapterOwner, adapterPosition)) return false
            if (exactHolder.payload.sourcePriority == sourcePriority) return true
        }
        synchronized(lineWideBySource) {
            if (lineWideSongId != songId || lineWideRevision != revision) return false
            val display = displayKeyByRawSource[sourceKey] ?: return false
            val candidate = lineWideBySource[display] ?: return false
            return candidate.scope.matches(adapterOwner, adapterPosition) &&
                candidate.payload.sourcePriority == sourcePriority &&
                AppleLineWidePronunciationRowPolicy.safeSourceFallback(candidate.payload)
        }
    }

    /** Official/verified native words must never inherit an older line-wide fallback. */
    fun forgetLineWide(
        songId: String?, sourceText: String?, holder: Any? = null,
        revision: Long? = null, adapterOwner: Any? = null, adapterPosition: Int? = null,
    ) {
        if (songId.isNullOrBlank() || sourceText.isNullOrBlank()) return
        val source = AppleLineWidePronunciationRowPolicy.sourceKey(sourceText)
        synchronized(lineWideBySource) {
            if (holder != null) {
                val entry = lineWideByHolder[holder]
                val bound = entry?.payload
                if (bound != null && bound.songId == songId && bound.rawSourceKey == source &&
                    (revision == null || bound.revision == revision) &&
                    entry.scope.matches(adapterOwner, adapterPosition)
                ) {
                    lineWideByHolder.remove(holder)
                }
            }
            if (songId == lineWideSongId && (revision == null || lineWideRevision == revision)) {
                val display = displayKeyByRawSource[source]
                val entry = display?.let(lineWideBySource::get)
                // A native word plan for one chorus does not revoke a
                // different known row's reading. Unknown legacy entries
                // retain the existing source-based invalidation semantics.
                if (entry != null && entry.scope.matches(adapterOwner, adapterPosition)) {
                    displayKeyByRawSource.remove(source)
                    lineWideBySource.remove(display)
                }
                // Conflicting display aliases stay ambiguous for this revision.
            }
        }
    }

    internal companion object {
        /** Retain a bounded recent history for late row binds and song revisits. */
        const val MAX_LANGUAGE_SONGS = 256

        /** Kept equal to the pre-migration inline cap in registerApplePronunciationRenderPlan. */
        const val MAX_RENDER_PLANS = 256
    }
}

/**
 * Owns the "已处理过该 View" identity sets used by the loading-overlay and translation-button
 * suppression paths. Views belong to Apple's lifecycle: de-duplication must not keep them alive.
 */
internal class AppleLyricsViewTracking {
    private val suppressedLoadingViews = WeakIdentityMap<Any, Unit>()
    private val forcedTranslationButtons = WeakIdentityMap<Any, Unit>()

    fun markLoadingViewSuppressedIfNew(view: Any): Boolean =
        suppressedLoadingViews.putIfAbsent(view, Unit)

    fun markTranslationButtonForcedIfNew(view: Any): Boolean =
        forcedTranslationButtons.putIfAbsent(view, Unit)
}

/**
 * Debug-only signature de-duplication for the three pronunciation diagnostic streams.
 * No production decision reads these sets; release builds must not add entries here.
 */
internal class AppleLyricsPronunciationDiagnostics {
    /** Debug-only recent keys: a long music session must not permanently
     * retain every earlier track, adapter and pronunciation attempt. */
    private class RecentKeys {
        private val entries = LinkedHashMap<String, Unit>(32, 0.75f, true)

        @Synchronized fun add(key: String): Boolean {
            if (entries.put(key, Unit) != null) return false
            if (entries.size > MAX_KEYS_PER_STREAM) {
                val oldest = entries.entries.iterator()
                oldest.next()
                oldest.remove()
            }
            return true
        }
    }

    private val songSnapshotSignatures = RecentKeys()
    private val runtimeKeys = RecentKeys()
    private val bindingKeys = RecentKeys()

    fun markSongSnapshotLogged(signature: String): Boolean = songSnapshotSignatures.add(signature)

    fun markRuntimeReported(songId: String, dedupeKey: String): Boolean =
        runtimeKeys.add("$songId|$dedupeKey")

    fun markBindingReported(songId: String, dedupeKey: String): Boolean =
        bindingKeys.add("$songId|$dedupeKey")

    companion object {
        private const val MAX_KEYS_PER_STREAM = 1024

        /** A retry after track materialization or a song-model revision must
         * be observable even if an earlier advertised language was identical. */
        fun selectionKey(revision: Long, language: String, result: Boolean?): String =
            "pronunciation_selection_applied:$revision:$language:${result ?: "unknown"}"
    }
}

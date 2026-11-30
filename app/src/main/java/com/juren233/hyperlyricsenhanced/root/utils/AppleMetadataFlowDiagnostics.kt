/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */
package com.juren233.hyperlyricsenhanced.root.utils

import android.os.SystemClock
import com.juren233.hyperlyricsenhanced.BuildConfig
import com.juren233.hyperlyricsenhanced.common.lyric.LyricMetadataKeys
import com.juren233.hyperlyricsenhanced.lyric.model.Song as LocalSong
import io.github.proify.lyricon.lyric.model.Song as ProviderSong
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Metadata only: no lyric text, payload serialization, extra hooks, or release tracing. */
internal object AppleMetadataFlowDiagnostics {
    private const val TAG = "AppleMetadataFlow"
    private val history by lazy { AppleMetadataTraceBuffer() }
    // Generated independently for each host process. Never persist/log the key:
    // a static hash would permit dictionary attacks against familiar song names.
    private val traceTokenKey by lazy {
        ByteArray(16).also { SecureRandom().nextBytes(it) }
    }
    private val traceMac = ThreadLocal.withInitial {
        Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(traceTokenKey, "HmacSHA256"))
        }
    }
    private val knownSourceNames = setOf("QM", "NE", "KUWO", "KUGOU", "LB")

    fun record(stage: String, changedOnly: Boolean = false, details: () -> String) {
        if (!BuildConfig.DEBUG) return
        runCatching {
            history.record(now(), stage, details(), changedOnly)?.let(::emit)
        }
    }

    /** Replays bounded history so a busy logcat does not erase the song-start evidence. */
    fun checkpoint(stage: String, details: () -> String) {
        if (!BuildConfig.DEBUG) return
        runCatching { history.checkpoint(now(), stage, details).forEach(::emit) }
    }

    fun local(song: LocalSong?): String = if (song == null) "null" else snapshot(
        song.id, song.name, song.artist, song.lyrics.orEmpty().size,
        song.metadata?.getString(LyricMetadataKeys.APPLE_ORIGINAL_ARTIST),
        song.metadata?.getString(LyricMetadataKeys.APPLE_MISSING_LYRICS_SOURCE),
        song.metadata?.getString(LyricMetadataKeys.APPLE_MISSING_LYRICS_SUPPLEMENT),
        System.identityHashCode(song),
    )

    fun provider(song: ProviderSong?): String = if (song == null) "null" else snapshot(
        song.id, song.name, song.artist, song.lyrics.orEmpty().size,
        song.metadata?.getString(LyricMetadataKeys.APPLE_ORIGINAL_ARTIST),
        song.metadata?.getString(LyricMetadataKeys.APPLE_MISSING_LYRICS_SOURCE),
        song.metadata?.getString(LyricMetadataKeys.APPLE_MISSING_LYRICS_SUPPLEMENT),
        System.identityHashCode(song),
    )

    /** Only decimal catalog IDs retain their exact value for cross-process
     * correlation. An arbitrary media ID remains confidential. */
    fun id(value: String?): String =
        value?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: text(value)

    /** Hook logs can be exported. Never return free-form song or artist
     * substrings, even inside debug checkpoints. */
    fun text(value: Any?): String {
        val original = value?.toString()
        if (original.isNullOrBlank()) {
            return "p=0,l=${original?.length ?: 0}"
        }
        // Encode UTF-16 code units explicitly: CharsetEncoder would replace
        // malformed surrogates, collapsing distinct metadata into one token.
        val codeUnits = ByteArray(original.length * 2)
        for (index in original.indices) {
            val code = original[index].code
            codeUnits[index * 2] = (code ushr 8).toByte()
            codeUnits[index * 2 + 1] = code.toByte()
        }
        val digest = traceMac.get().doFinal(codeUnits)
        val token = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(digest.copyOfRange(0, 9))
        return "p=1,l=${original.length},h=$token"
    }

    private fun snapshot(
        id: String?, title: String?, artist: String?, lines: Int,
        originalArtist: String?, source: String?, supplement: String?, identity: Int,
    ): String {
        val safeId = this.id(id)
        val safeSource = when {
            source == null -> "none"
            source in knownSourceNames -> source
            else -> "other"
        }
        return "{id=$safeId,title=${text(title)},artist=${text(artist)}," +
            "originalArtist=${text(originalArtist)},source=$safeSource," +
            "supplement=${supplement == "true"},lines=$lines,obj=$identity}"
    }

    private fun now(): Long = SystemClock.elapsedRealtime()

    private fun emit(message: String) {
        // INFO survives the normal Debug export level; failures must not affect playback.
        runCatching { HookLogger.i(TAG, "[AM_META_FLOW] build=${BuildConfig.VERSION_CODE} $message") }
    }
}

/** Pure bounded recorder; sequence/time are retained when a checkpoint replays old events. */
internal class AppleMetadataTraceBuffer(
    private val capacity: Int = 64,
    private val checkpointIntervalMs: Long = 30_000L,
) {
    init {
        require(capacity > 0)
        require(checkpointIntervalMs > 0)
    }

    private val events = ArrayDeque<String>()
    private val lastChangedDetails = linkedMapOf<String, String>()
    private var sequence = 0L
    private var lastCheckpointAt: Long? = null

    @Synchronized
    fun record(now: Long, stage: String, details: String, changedOnly: Boolean = false): String? {
        val boundedStage = clean(stage, 64)
        val boundedDetails = clean(details, 1_000)
        if (changedOnly) {
            if (lastChangedDetails[boundedStage] == boundedDetails) return null
            lastChangedDetails[boundedStage] = boundedDetails
            if (lastChangedDetails.size > capacity) {
                lastChangedDetails.remove(lastChangedDetails.keys.first())
            }
        }
        val event = "seq=${++sequence} elapsedMs=$now stage=$boundedStage $boundedDetails"
        events.addLast(event)
        while (events.size > capacity) events.removeFirst()
        return event
    }

    @Synchronized
    fun checkpoint(now: Long, stage: String, details: () -> String): List<String> {
        val previous = lastCheckpointAt
        if (previous != null && now - previous < checkpointIntervalMs) return emptyList()
        lastCheckpointAt = now
        return listOf(
            "checkpoint elapsedMs=$now stage=${clean(stage, 64)} ${clean(details(), 1_000)}"
        ) + events.map { "replay $it" }
    }

    private fun clean(value: String, limit: Int): String = value
        .replace('\n', ' ').replace('\r', ' ').take(limit)
}

package com.juren233.hyperlyricsenhanced.service.source

import com.juren233.hyperlyricsenhanced.lyric.LrcLine
import com.juren233.hyperlyricsenhanced.lyric.ILyricProvider
import com.juren233.hyperlyricsenhanced.lyric.LyricSearchParams

class OnlineLyricSource(private val lyricProvider: ILyricProvider) : ServiceLyricSource {
    override val id = "online"
    override val displayName = "Online"

    override suspend fun getLyrics(data: SyncData): List<LrcLine>? {
        // A provider's null result is "no lyrics". Exceptions are retryable
        // failures and must reach AppLyricSink rather than poisoning the cache
        // with a permanent empty result for the current song.
        return lyricProvider.fetchLyrics(
            LyricSearchParams(
                title = data.identityTitle,
                artist = data.identityArtist,
                album = data.identityAlbum,
                packageName = data.currentPackageName,
                duration = data.duration
            )
        )
    }
}

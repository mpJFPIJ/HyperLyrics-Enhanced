package com.juren233.hyperlyricsenhanced.online

import com.juren233.hyperlyricsenhanced.lyric.LrcLine

/** Recover old annotations only when every fetched original line and timestamp matches. */
internal object LrcCacheAnnotationReusePolicy {
    fun enrich(fetched: List<LrcLine>, legacy: List<LrcLine>?): List<LrcLine> {
        if (fetched.isEmpty() || legacy == null || fetched.size != legacy.size) return fetched
        if (fetched.indices.any { index ->
                fetched[index].startTimeMs != legacy[index].startTimeMs ||
                    fetched[index].content != legacy[index].content
            }
        ) return fetched

        return fetched.mapIndexed { index, line ->
            val old = legacy[index]
            line.copy(
                translation = line.translation?.takeIf(String::isNotBlank)
                    ?: old.translation?.takeIf(String::isNotBlank),
                romanization = line.romanization?.takeIf(String::isNotBlank)
                    ?: old.romanization?.takeIf(String::isNotBlank),
            )
        }
    }
}

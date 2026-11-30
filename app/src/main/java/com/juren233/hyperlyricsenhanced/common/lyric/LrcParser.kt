package com.juren233.hyperlyricsenhanced.common.lyric

import com.juren233.hyperlyricsenhanced.lyric.LrcLine

object LrcParser {
    fun parse(lrcText: String): List<LrcLine> {
        val lines = mutableListOf<LrcLine>()
        // LRC allows whole-second stamps and one/two/three fraction digits;
        // some providers (notably Netease) use a colon for centiseconds.
        val timeRegex = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
        lrcText.lines().forEach { line ->
            val trimmedLine = line.trim()
            if (trimmedLine.isEmpty()) return@forEach

            val matches = timeRegex.findAll(trimmedLine).toList()
            if (matches.isNotEmpty()) {
                val content = trimmedLine.replace(timeRegex, "").trim()
                if (content.isNotEmpty()) {
                    matches.forEach { match ->
                        val min = match.groupValues[1].toLong()
                        val sec = match.groupValues[2].toLong()
                        val msRaw = match.groupValues[3]
                        val ms = msRaw.takeIf(String::isNotEmpty)?.let {
                            when {
                                msRaw.length == 1 -> msRaw.toLong() * 100L
                                msRaw.length == 2 -> msRaw.toLong() * 10L
                                else -> msRaw.toLong()
                            }
                        } ?: 0L
                        val timeMs = min * 60000 + sec * 1000 + ms
                        lines.add(LrcLine(timeMs, content))
                    }
                }
            }
        }
        return lines.sortedBy { it.startTimeMs }
    }
}

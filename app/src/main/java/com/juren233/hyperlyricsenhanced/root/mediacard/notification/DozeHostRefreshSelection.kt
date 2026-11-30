package com.juren233.hyperlyricsenhanced.root.mediacard.notification

/** Preserve AOD plugin fallback without ticking the wrong installed Doze host. */
internal object DozeHostRefreshSelection {
    fun <T : Any> choose(
        requestedLoader: ClassLoader?,
        requestedLoaderHasDozeApi: Boolean,
        liveApis: List<Pair<ClassLoader, T>>
    ): T? {
        val matching = requestedLoader?.let { loader ->
            liveApis.firstOrNull { it.first === loader }?.second
        }
        if (matching != null || requestedLoaderHasDozeApi) return matching
        return liveApis.firstOrNull()?.second
    }
}

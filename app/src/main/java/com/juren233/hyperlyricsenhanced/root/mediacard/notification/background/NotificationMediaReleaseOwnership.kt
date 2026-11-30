package com.juren233.hyperlyricsenhanced.root.mediacard.notification.background

/** A cleared active map must not make an older queued release current again. */
internal object NotificationMediaReleaseOwnership {
    fun isCurrent(snapshotGeneration: Long, latestGeneration: Long?): Boolean =
        snapshotGeneration == latestGeneration
}

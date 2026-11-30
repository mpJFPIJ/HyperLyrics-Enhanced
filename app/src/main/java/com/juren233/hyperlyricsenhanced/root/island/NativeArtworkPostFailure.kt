package com.juren233.hyperlyricsenhanced.root.island

/** Do not let one rejected/throwing native View post skip later delay attempts. */
internal fun attemptNativeArtworkPost(
    post: () -> Boolean,
    reportRejected: () -> Unit,
    reportFailure: (Throwable) -> Unit,
): Boolean {
    val attempted = runCatching(post)
    attempted.exceptionOrNull()?.let { failure ->
        runCatching { reportFailure(failure) }
        return false
    }
    val accepted = attempted.getOrDefault(false)
    if (!accepted) runCatching(reportRejected)
    return accepted
}

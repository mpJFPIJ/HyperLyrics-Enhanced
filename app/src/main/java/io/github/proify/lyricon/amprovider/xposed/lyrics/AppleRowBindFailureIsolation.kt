package io.github.proify.lyricon.amprovider.xposed

/** A pronunciation row is optional; a bad native geometry/view binding must
 * not suppress the independent translation layer in the same holder pass. */
internal object AppleRowBindFailureIsolation {
    fun bindPronunciation(bind: () -> Boolean, recover: (Throwable) -> Unit): Boolean =
        try {
            bind()
        } catch (failure: Throwable) {
            runCatching { recover(failure) }
            false
        }
}

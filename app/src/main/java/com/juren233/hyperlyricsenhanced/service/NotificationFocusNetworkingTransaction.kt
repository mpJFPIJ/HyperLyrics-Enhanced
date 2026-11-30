package com.juren233.hyperlyricsenhanced.service

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/** XMSF networking is external process state, not a disposable coroutine
 * effect. The coroutine that attempted a temporary cut must restore it before
 * another presenter/service instance may attempt a new cut. */
internal object NotificationFocusNetworkingTransaction {
    /** Process-wide: LiveLyricService can recreate a presenter while the old
     * canceled notification job is still finishing its defensive restore. */
    private val mutex = Mutex()

    suspend fun run(
        setNetworkingEnabled: suspend (Boolean) -> Boolean,
        publish: suspend () -> Unit,
        holdMs: Long,
    ) {
        // This acquisition is deliberately cancellable. A waiting job that
        // is retired before acquiring the lock must never touch networking.
        mutex.lock()
        try {
            // Mutex.lock() can return without suspension if uncontended even
            // after its caller was canceled. Check the acquired owner's Job
            // before any synchronous Shizuku/Binder networking mutation.
            currentCoroutineContext().ensureActive()
            var cutAttempted = false
            try {
                cutAttempted = true
                setNetworkingEnabled(false)
                publish()
                delay(holdMs.coerceAtLeast(0L))
            } finally {
                if (cutAttempted) {
                    // The app's ServiceScope can be canceled immediately
                    // after a successful cut, including while waiting for
                    // the Main dispatcher. Restoring in the same canceled
                    // context would silently skip this critical operation.
                    withContext(NonCancellable) {
                        setNetworkingEnabled(true)
                    }
                }
            }
        } finally {
            mutex.unlock()
        }
    }
}

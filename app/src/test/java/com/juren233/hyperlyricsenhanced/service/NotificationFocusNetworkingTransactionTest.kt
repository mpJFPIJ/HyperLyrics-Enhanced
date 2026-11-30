package com.juren233.hyperlyricsenhanced.service

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class NotificationFocusNetworkingTransactionTest {
    @Test fun cancellationAfterCutRestoresBeforeAnotherPresenterCanCut() = runBlocking {
        val events = Collections.synchronizedList(mutableListOf<String>())
        val firstCut = CompletableDeferred<Unit>()
        val restoreEntered = CompletableDeferred<Unit>()
        val allowRestore = CompletableDeferred<Unit>()
        val firstScope = CoroutineScope(Job() + Dispatchers.Default)
        val secondScope = CoroutineScope(Job() + Dispatchers.Default)
        val first = firstScope.launch {
            NotificationFocusNetworkingTransaction.run(
                setNetworkingEnabled = { enabled ->
                    events += if (enabled) "restore-1" else "cut-1"
                    if (enabled) {
                        restoreEntered.complete(Unit)
                        allowRestore.await()
                        events += "restore-1-done"
                    } else firstCut.complete(Unit)
                    true
                },
                publish = { awaitCancellation() },
                holdMs = 100L,
            )
        }
        var second: Job? = null
        try {
            withTimeout(2_000L) { firstCut.await() }
            firstScope.cancel()
            withTimeout(2_000L) { restoreEntered.await() }
            second = secondScope.launch(start = CoroutineStart.UNDISPATCHED) {
                NotificationFocusNetworkingTransaction.run(
                    setNetworkingEnabled = { enabled ->
                        events += if (enabled) "restore-2" else "cut-2"
                        true
                    },
                    publish = { },
                    holdMs = 0L,
                )
            }
            assertEquals(listOf("cut-1", "restore-1"), events.toList())
            allowRestore.complete(Unit)
            withTimeout(2_000L) { first.join(); second?.join() }
            assertEquals(listOf(
                "cut-1", "restore-1", "restore-1-done", "cut-2", "restore-2",
            ), events.toList())
        } finally {
            allowRestore.complete(Unit)
            firstScope.cancel()
            secondScope.cancel()
            withTimeout(2_000L) { first.join(); second?.join() }
        }
    }

    @Test fun canceledWaiterDoesNotDisableOrRestoreNetworkWithoutLockOwnership() = runBlocking {
        val firstCut = CompletableDeferred<Unit>()
        val allowFirst = CompletableDeferred<Unit>()
        val events = Collections.synchronizedList(mutableListOf<Boolean>())
        val first = launch(Dispatchers.Default) {
            NotificationFocusNetworkingTransaction.run(
                setNetworkingEnabled = { enabled ->
                    events += enabled
                    if (!enabled) firstCut.complete(Unit)
                    true
                },
                publish = { allowFirst.await() },
                holdMs = 0L,
            )
        }
        withTimeout(2_000L) { firstCut.await() }
        val waiting = launch(start = CoroutineStart.UNDISPATCHED) {
            NotificationFocusNetworkingTransaction.run(
                setNetworkingEnabled = { enabled -> events += enabled; true },
                publish = { }, holdMs = 0L,
            )
        }
        waiting.cancel()
        allowFirst.complete(Unit)
        withTimeout(2_000L) { joinAll(first, waiting) }
        assertEquals(listOf(false, true), events.toList())
    }

    @Test fun canceledFastPathLockOwnerNeverAttemptsNetworkCut() = runBlocking {
        val events = mutableListOf<Boolean>()
        val canceled = launch(start = CoroutineStart.UNDISPATCHED) {
            coroutineContext.cancel()
            NotificationFocusNetworkingTransaction.run(
                setNetworkingEnabled = { enabled -> events += enabled; true },
                publish = { }, holdMs = 0L,
            )
        }
        canceled.join()
        assertEquals(emptyList<Boolean>(), events)
    }

    @Test fun throwingAfterPartialCutStillAttemptsNetworkRestore() = runBlocking {
        val events = mutableListOf<Boolean>()
        var failed = false
        try {
            NotificationFocusNetworkingTransaction.run(
                setNetworkingEnabled = { enabled ->
                    events += enabled
                    if (!enabled) throw IllegalStateException("incomplete cut")
                    true
                },
                publish = { throw AssertionError("must not publish after cut failure") },
                holdMs = 100L,
            )
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
        assertEquals(listOf(false, true), events)
    }
}

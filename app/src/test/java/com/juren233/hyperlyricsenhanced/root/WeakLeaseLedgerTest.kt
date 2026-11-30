package com.juren233.hyperlyricsenhanced.root

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WeakLeaseLedgerTest {
    @Test
    fun `explicit release is idempotent even if token later enters queue`() {
        val released = mutableListOf<String>()
        val ledger = WeakLeaseLedger<Any, String> { released += it }
        val token = ledger.track(Any(), "live")

        ledger.release(token)
        ledger.release(token)
        token.enqueue()
        ledger.drain()

        assertEquals(listOf("live"), released)
        assertEquals(0, ledger.size())
    }

    @Test
    fun `queued weak token releases the lease once`() {
        val released = mutableListOf<Int>()
        val ledger = WeakLeaseLedger<Any, Int> { released += it }
        val token = ledger.track(Any(), 7)

        // An owner collected between track() and enqueue() may have already
        // queued this token; either way drain() must release the lease once.
        token.enqueue()
        ledger.drain()
        ledger.drain()
        ledger.release(token)

        assertEquals(listOf(7), released)
        assertEquals(0, ledger.size())
    }

    @Test
    fun `release all clears live and queued tokens once`() {
        val released = mutableListOf<String>()
        val ledger = WeakLeaseLedger<Any, String> { released += it }
        val one = ledger.track(Any(), "one")
        val two = ledger.track(Any(), "two")
        one.enqueue()

        ledger.releaseAll()
        ledger.drain()
        ledger.release(one)
        ledger.release(two)

        assertEquals(setOf("one", "two"), released.toSet())
        assertEquals(2, released.size)
        assertEquals(0, ledger.size())
    }

    @Test
    fun `queued owner callback failure still releases later queued tokens`() {
        val released = mutableListOf<String>()
        val ledger = WeakLeaseLedger<Any, String> { value ->
            released += value
            if (value == "broken") error("recycle failed")
        }
        val first = ledger.track(Any(), "broken")
        val second = ledger.track(Any(), "healthy")
        first.enqueue()
        second.enqueue()

        assertNotNull(runCatching { ledger.drain() }.exceptionOrNull())
        assertEquals(setOf("broken", "healthy"), released.toSet())
        assertEquals(2, released.size)
        ledger.drain()
        assertEquals(0, ledger.size())
    }

    @Test
    fun `bulk release callback failure still closes every token once`() {
        val released = mutableListOf<String>()
        val ledger = WeakLeaseLedger<Any, String> { value ->
            released += value
            if (value == "broken") error("bitmap")
        }
        val broken = ledger.track(Any(), "broken")
        val healthy = ledger.track(Any(), "healthy")

        assertNotNull(runCatching { ledger.releaseAll() }.exceptionOrNull())
        ledger.release(broken)
        ledger.release(healthy)
        ledger.drain()
        assertEquals(setOf("broken", "healthy"), released.toSet())
        assertEquals(2, released.size)
        assertEquals(0, ledger.size())
    }

    @Test
    fun `explicit callback failure does not permit releasing same token twice`() {
        var callbacks = 0
        val ledger = WeakLeaseLedger<Any, String> {
            callbacks++
            error("native")
        }
        val token = ledger.track(Any(), "only")

        assertNotNull(runCatching { ledger.release(token) }.exceptionOrNull())
        ledger.release(token)
        token.enqueue()
        ledger.drain()
        assertEquals(1, callbacks)
        assertEquals(0, ledger.size())
    }
}

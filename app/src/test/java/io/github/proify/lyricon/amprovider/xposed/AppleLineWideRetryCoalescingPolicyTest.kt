package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleLineWideRetryCoalescingPolicyTest {
    @Test fun nativeLayoutRecheckCoalescesWithPendingHolderRetry() {
        val owner = AppleLineWideRetryOwner(
            generation = 7L, songId = "song-a", revision = 42L,
        )
        assertTrue(AppleLineWideRetryCoalescingPolicy.sameOwner(owner, owner.copy()))
        // t=0 queues bind retry=1 at +36 ms. A native layout event at
        // t=16 queues retry=4 for +40ms; one earliest wake must preserve
        // retry=1's later 120-ms fallback so a slow relayout is not stranded.
        assertEquals(1, AppleLineWideRetryCoalescingPolicy.mergedAttempt(
            existing = 1, incoming = 4,
        ))
        assertEquals(2, AppleLineWideRetryCoalescingPolicy.mergedAttempt(
            existing = 4, incoming = 2,
        ))
        // Another observer may arrive while retry=2 is waiting 120ms.
        // Source-only reset at 50ms needs a 40ms retry, not the old 156ms.
        assertTrue(AppleLineWideRetryCoalescingPolicy.shouldPullDeadlineEarlier(
            existingDueAtMs = 156L, nowMs = 50L, newDelayMs = 40L,
        ))
        assertFalse(AppleLineWideRetryCoalescingPolicy.shouldPullDeadlineEarlier(
            existingDueAtMs = 90L, nowMs = 50L, newDelayMs = 120L,
        ))
        assertFalse(AppleLineWideRetryCoalescingPolicy.shouldPullDeadlineEarlier(
            existingDueAtMs = 90L, nowMs = 50L, newDelayMs = 40L,
        ))
    }

    @Test fun replacingSongRevisionOrGenerationRetiresOldPendingOwner() {
        val owner = AppleLineWideRetryOwner(7L, "song-a", 42L)
        assertFalse(AppleLineWideRetryCoalescingPolicy.sameOwner(
            owner, owner.copy(generation = 8L),
        ))
        assertFalse(AppleLineWideRetryCoalescingPolicy.sameOwner(
            owner, owner.copy(songId = "song-b"),
        ))
        assertFalse(AppleLineWideRetryCoalescingPolicy.sameOwner(
            owner, owner.copy(revision = 43L),
        ))
        val oldTicket = Any()
        val newerTicket = Any()
        assertFalse(AppleLineWideRetryCoalescingPolicy.ownsSlot(
            currentTicket = newerTicket, callbackTicket = oldTicket,
        ))
        assertTrue(AppleLineWideRetryCoalescingPolicy.ownsSlot(
            currentTicket = newerTicket, callbackTicket = newerTicket,
        ))
    }
}

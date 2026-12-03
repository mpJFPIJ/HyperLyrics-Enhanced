package io.github.proify.lyricon.amprovider.xposed.hooks

/**
 * Serializes completed player reads with Exo seeks and source changes.
 *
 * A read ticket is captured BEFORE calling Apple's position getter. If a seek,
 * pause, or player replacement arrives while that getter is in flight, the
 * ticket cannot publish its old value, even if it finishes much later.
 *
 * The supplied publication action runs under the same short critical section
 * as the explicit seek action so a remote position tick cannot arrive after
 * the seek and silently rewind an attached lyric client. These actions should
 * perform only bounded position/bridge publication, never a network request.
 */
internal class ApplePlaybackClockEventGate {
    private val lock = Any()
    private var generation = 0L
    private var sequence = 0L
    private var readOrder = 0L
    private var lastPublishedReadOrder = 0L

    internal data class ReadTicket(val generation: Long, val order: Long)

    fun readTicket(): ReadTicket = synchronized(lock) {
        ReadTicket(generation, ++readOrder)
    }

    private fun isCurrent(ticket: ReadTicket): Boolean =
        ticket.generation == generation && ticket.order >= lastPublishedReadOrder

    /** A synchronous UI getter must obey the same seek/player generation as
     * coroutine publications. Run only a bounded, side-effect-free selection
     * under the gate; the potentially slow native getter runs outside it. */
    fun <T> readIfCurrent(
        ticket: ReadTicket,
        stillCurrent: () -> Boolean,
        select: () -> T,
    ): T? = synchronized(lock) {
        if (!isCurrent(ticket) || !stillCurrent() || !isCurrent(ticket)) null
        else select().takeIf { isCurrent(ticket) }
    }

    fun invalidate() {
        synchronized(lock) { generation++ }
    }

    fun acceptSeek(
        stillCurrent: () -> Boolean = { true },
        publish: (sequence: Long) -> Unit,
    ): Boolean = synchronized(lock) {
        if (!stillCurrent()) return@synchronized false
        generation++
        publish(++sequence)
        true
    }

    fun publishIfCurrent(
        ticket: ReadTicket,
        stillCurrent: () -> Boolean,
        publish: (sequence: Long) -> Unit,
    ): Boolean = synchronized(lock) {
        // A read that began earlier must not rewind a newer committed
        // sample even when no seek or player replacement occurred. Recheck
        // after stillCurrent in case a host callback reentered the gate.
        if (!isCurrent(ticket) || !stillCurrent() || !isCurrent(ticket) ||
            ticket.order <= lastPublishedReadOrder
        ) return@synchronized false
        lastPublishedReadOrder = ticket.order
        publish(++sequence)
        true
    }
}

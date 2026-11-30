package com.juren233.hyperlyricsenhanced.root

import com.juren233.hyperlyricsenhanced.root.utils.RuntimeResourceCleanup
import java.lang.ref.ReferenceQueue
import java.lang.ref.WeakReference

/**
 * Accounts for a resource used by a weakly owned object. An explicit release,
 * queued collection and full shutdown must never release the same lease twice.
 *
 * The ledger holds only weak owner tokens and resource values; callers must
 * ensure that the resource itself does not reference its owner.
 */
internal class WeakLeaseLedger<Owner : Any, Resource : Any>(
    private val onRelease: (Resource) -> Unit
) {
    private val lock = Any()
    private val queue = ReferenceQueue<Owner>()
    private val tokens = HashSet<Token<Owner, Resource>>()

    class Token<Owner : Any, Resource : Any> internal constructor(
        owner: Owner,
        val resource: Resource,
        queue: ReferenceQueue<Owner>
    ) : WeakReference<Owner>(owner, queue)

    fun track(owner: Owner, resource: Resource): Token<Owner, Resource> {
        val token = Token(owner, resource, queue)
        synchronized(lock) { tokens.add(token) }
        return token
    }

    fun release(token: Token<Owner, Resource>?) {
        token ?: return
        val wasLive = synchronized(lock) { tokens.remove(token) }
        token.clear()
        if (wasLive) onRelease(token.resource)
    }

    fun drain() {
        val cleanup = RuntimeResourceCleanup()
        while (true) {
            val queued = queue.poll() ?: break
            cleanup.attempt("queued weak lease") {
                @Suppress("UNCHECKED_CAST")
                release(queued as Token<Owner, Resource>)
            }
        }
        cleanup.throwIfFailed()
    }

    fun releaseAll() {
        val outstanding = synchronized(lock) { tokens.toList().also { tokens.clear() } }
        val cleanup = RuntimeResourceCleanup()
        outstanding.forEach { token ->
            token.clear()
            cleanup.attempt("outstanding weak lease") { onRelease(token.resource) }
        }
        cleanup.throwIfFailed()
    }

    fun size(): Int = synchronized(lock) { tokens.size }
}

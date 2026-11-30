package com.juren233.hyperlyricsenhanced.root.mediacard.island.background

/** Keeps unrelated expanded-background release work alive after a native setter failure. */
internal object ExpandedBackgroundReleaseCleanup {
    /** Release records can outlive the active map; the generation cannot. */
    fun isCurrentGeneration(snapshotGeneration: Long, latestGeneration: Long?): Boolean =
        snapshotGeneration == latestGeneration

    /** A queued shutdown may not mutate a View now owned by a newer state. */
    fun isUnreplaced(snapshotOwner: Any, currentOwner: Any?): Boolean =
        currentOwner == null || currentOwner === snapshotOwner

    private fun attempt(action: () -> Unit, onFailure: (Throwable) -> Unit) {
        runCatching(action).onFailure { error -> runCatching { onFailure(error) } }
    }

    fun <Target> invalidateTargets(
        targets: List<Target>,
        invalidateTarget: (Target) -> Unit,
        onFailure: (Throwable) -> Unit = {}
    ) {
        targets.forEach { target -> attempt({ invalidateTarget(target) }, onFailure) }
    }

    fun <Target, Fake> restore(
        targets: List<Target>,
        fakeStates: List<Fake>,
        restoreTarget: (Target) -> Unit,
        restoreFake: (Fake) -> Boolean,
        retainFailedFake: (Fake) -> Unit,
        drainCollectedLeases: () -> Unit,
        onFailure: (Throwable) -> Unit = {}
    ) {
        targets.forEach { target -> attempt({ restoreTarget(target) }, onFailure) }

        fakeStates.forEach { fake ->
            val restored = runCatching { restoreFake(fake) }
                .onFailure { error -> runCatching { onFailure(error) } }
                .getOrDefault(false)
            if (!restored) {
                attempt({ retainFailedFake(fake) }, onFailure)
            }
        }

        // Successful states release their own tokens in restoreFake. A newer
        // fake can acquire a token after this shutdown snapshot, even if its
        // registry was cleared by another overlapping release. Never bulk
        // release the shared ledger; only collected owners are safe to drain.
        attempt(drainCollectedLeases, onFailure)
    }
}

/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.amprovider.xposed

import android.app.Notification
import io.github.proify.lyricon.amprovider.xposed.internal.WeakIdentityMap

internal fun inAppPlaybackItemAccess(
    contract: InAppPlaybackItemContract,
    field: InAppPlaybackItemField,
): InAppPlaybackItemAccess? = when (contract) {
    InAppPlaybackItemContract.STANDARD -> when (field) {
        InAppPlaybackItemField.TITLE -> InAppPlaybackItemAccess(
            AppleMusicRuntimeMember.CONTENT_ITEM_TITLE_FIELD,
            readViaMethod = false,
            setter = AppleMusicRuntimeMember.CONTENT_ITEM_SET_TITLE_METHOD,
        )
        InAppPlaybackItemField.ARTIST ->
            InAppPlaybackItemAccess(
                AppleMusicRuntimeMember.CONTENT_ITEM_ARTIST_FIELD,
                readViaMethod = false,
                setter = AppleMusicRuntimeMember.CONTENT_ITEM_SET_ARTIST_METHOD,
            )
        InAppPlaybackItemField.ALBUM ->
            InAppPlaybackItemAccess(
                AppleMusicRuntimeMember.CONTENT_ITEM_COLLECTION_FIELD,
                readViaMethod = false,
                setter = AppleMusicRuntimeMember.CONTENT_ITEM_SET_COLLECTION_METHOD,
            )
    }
    InAppPlaybackItemContract.HISTORY -> when (field) {
        InAppPlaybackItemField.TITLE -> InAppPlaybackItemAccess(
            AppleMusicRuntimeMember.CONTENT_ITEM_TITLE_GETTER,
            readViaMethod = true,
            setter = AppleMusicRuntimeMember.CONTENT_ITEM_SET_TITLE_METHOD,
        )
        InAppPlaybackItemField.ARTIST ->
            InAppPlaybackItemAccess(
                AppleMusicRuntimeMember.CONTENT_ITEM_SUBTITLE_GETTER,
                readViaMethod = true,
                setter = AppleMusicRuntimeMember.CONTENT_ITEM_SET_SUBTITLE_METHOD,
            )
        InAppPlaybackItemField.ALBUM -> null
    }
}

internal enum class AppleContentItemGetter {
    TITLE,
    NOW_PLAYING_TITLE,
    ARTIST,
    NOW_PLAYING_SUBTITLE,
    SUBTITLE,
    COLLECTION,
}

internal fun isInAppHistoryQueueEntryClassName(
    className: String,
    historyEntryClassName: String,
): Boolean = className == historyEntryClassName

internal fun shouldApplyInAppPlaybackItemAlias(
    expectedMediaId: String,
    currentMediaId: String?,
): Boolean = expectedMediaId == currentMediaId

internal fun selectTrustworthyMediaId(
    explicitMediaId: String?,
    inferredMediaIds: Collection<String>,
): String? {
    explicitMediaId
        ?.trim()
        ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        ?.let { return it }
    return inferredMediaIds.asSequence()
        .map(String::trim)
        .filter { it.isNotEmpty() && it.all(Char::isDigit) }
        .distinct()
        .singleOrNull()
}

internal fun composeVisibleMetadataResolutionIds(
    capturedMediaIds: Collection<String>,
    fallbackMediaIds: Collection<String>,
    limit: Int,
): List<String> {
    if (limit <= 0) return emptyList()
    val captured = normalizedRecyclerBindingMediaIds(capturedMediaIds)
    val candidates = if (captured.isNotEmpty()) {
        captured
    } else {
        normalizedRecyclerBindingMediaIds(fallbackMediaIds)
    }
    return candidates.take(limit)
}

internal fun shouldRefreshInAppLibraryComposeAlias(
    appliedAliases: Map<String, AppliedMetadataAlias>?,
    mediaId: String,
    requestedAlias: AppliedMetadataAlias?,
): Boolean = requestedAlias == null || appliedAliases?.get(mediaId) != requestedAlias

internal fun shouldRefreshInAppSurface(
    surfaceRelevant: Boolean,
    hasVisibleExactConsumer: Boolean,
    hasActiveVisibleLease: Boolean = false,
): Boolean = surfaceRelevant || hasVisibleExactConsumer || hasActiveVisibleLease

internal fun shouldRefreshExactBoundTarget(
    surfaceRelevant: Boolean,
    mediaIdMatches: Boolean,
    rootVisible: Boolean,
): Boolean = mediaIdMatches && (surfaceRelevant || rootVisible)

internal fun inAppLibraryControllerBuildStrategy(
    hasAlbumBuildData: Boolean,
    hasArtistBuildData: Boolean,
    isPlaylistPageController: Boolean,
): InAppLibraryControllerBuildStrategy = when {
    hasAlbumBuildData -> InAppLibraryControllerBuildStrategy.ALBUM_SET_DATA
    hasArtistBuildData -> InAppLibraryControllerBuildStrategy.ARTIST_SET_DATA
    isPlaylistPageController ->
        InAppLibraryControllerBuildStrategy.PLAYLIST_FORCE_MODEL_BUILD
    else -> InAppLibraryControllerBuildStrategy.GENERIC_REQUEST_MODEL_BUILD
}

internal fun selectInAppArtworkContinuityUrls(
    currentUrls: Collection<String>,
    cachedUrls: Collection<String>?,
    cachedAtUptimeMillis: Long?,
    nowUptimeMillis: Long,
    ttlMillis: Long,
): List<String>? {
    if (currentUrls.any(String::isNotBlank)) return null
    val normalizedCachedUrls = cachedUrls
        ?.map(String::trim)
        ?.filter(String::isNotEmpty)
        ?.distinct()
        .orEmpty()
    if (normalizedCachedUrls.isEmpty()) return null
    val capturedAt = cachedAtUptimeMillis ?: return null
    val ageMillis = nowUptimeMillis - capturedAt
    if (ageMillis < 0L || ageMillis > ttlMillis.coerceAtLeast(0L)) return null
    return normalizedCachedUrls
}

internal fun changedAssociatedArtistAlias(
    previousAlias: Alias?,
    updatedAlias: Alias?,
): Alias? = updatedAlias?.takeIf { it != previousAlias }

internal fun shouldPublishAssociatedArtistAliasToCurrentPlayback(
    mediaId: String,
    currentPlaybackMediaId: String?,
): Boolean = mediaId.isNotBlank() && mediaId == currentPlaybackMediaId

internal fun inAppLibraryControllerRefreshDelayMillis(
    strategy: InAppLibraryControllerBuildStrategy,
    lastBuildUptimeMillis: Long?,
    nowUptimeMillis: Long,
    albumDebounceMillis: Long,
    playlistIntervalMillis: Long,
): Long {
    if (strategy == InAppLibraryControllerBuildStrategy.ALBUM_SET_DATA) {
        return albumDebounceMillis.coerceAtLeast(0L)
    }
    if (
        strategy != InAppLibraryControllerBuildStrategy.PLAYLIST_FORCE_MODEL_BUILD ||
        lastBuildUptimeMillis == null
    ) {
        return 0L
    }
    val elapsed = (nowUptimeMillis - lastBuildUptimeMillis).coerceAtLeast(0L)
    return (playlistIntervalMillis - elapsed).coerceAtLeast(0L)
}

internal fun localizedEntityTypeForInAppLibraryKind(
    kind: InAppLibraryEntityKind,
): LocalizedEntityType = when (kind) {
    InAppLibraryEntityKind.ALBUM -> LocalizedEntityType.ALBUM
    InAppLibraryEntityKind.SONG -> LocalizedEntityType.SONG
    InAppLibraryEntityKind.ARTIST -> LocalizedEntityType.ARTIST
}

/** Classifies only entities whose concrete runtime classes carry a profiled library kind. */
internal fun inAppLibraryEntityKindForProfileClasses(
    entity: Any,
    resolvedClasses: Iterable<ResolvedAppleMusicHookClass>,
): InAppLibraryEntityKind? = inAppLibraryEntityKindForProfileKinds(
    resolvedClasses.asSequence()
        .filter { resolved -> resolved.clazz.isAssignableFrom(entity.javaClass) }
        .map { resolved ->
            resolved.target.runtimeMemberNameOrNull(AppleMusicRuntimeMember.LIBRARY_ENTITY_KIND)
        }
        .toList(),
)

internal fun inAppLibraryEntityKindForProfileKinds(
    profileKinds: Iterable<String?>,
): InAppLibraryEntityKind? = profileKinds.mapNotNull { kind ->
    when (kind) {
        "artist" -> InAppLibraryEntityKind.ARTIST
        "album" -> InAppLibraryEntityKind.ALBUM
        "song" -> InAppLibraryEntityKind.SONG
        else -> null
    }
}.distinct().singleOrNull()

internal fun mediaApiAttributeArtistIds(
    attributes: Any?,
    getterNames: Iterable<String>,
): List<String> {
    attributes ?: return emptyList()
    return getterNames
        .mapNotNull { getter ->
            runCatching { AppleReflection.call(attributes, getter) }
                .getOrNull()
                ?.toString()
                ?.trim()
                ?.takeIf { value ->
                    value.isNotEmpty() && value != "0" && value.all(Char::isDigit)
                }
        }
        .distinct()
}

internal fun libraryAssociatedArtistIds(
    kind: InAppLibraryEntityKind,
    mediaId: String,
    attributeArtistIds: List<String>,
    associationKeys: Set<String>,
): List<String> = if (kind == InAppLibraryEntityKind.ARTIST) {
    listOf(mediaId)
} else {
    (
        attributeArtistIds +
            AppleMetadataResolutionEngine.artistIdsFromAssociationKeys(associationKeys)
        ).distinct()
}

internal fun inferredOriginalArtistLanguage(
    kind: InAppLibraryEntityKind,
    artist: String?,
    associatedArtistIds: List<String>,
    genres: Collection<String>,
): String? {
    if (associatedArtistIds.size != 1) return null
    if (
        kind != InAppLibraryEntityKind.ARTIST &&
        isCollaborationArtistName(artist.orEmpty())
    ) return null
    return languageTagsForOriginalMetadata(
        genre = null,
        catalogGenres = genres,
        isrc = null,
    ).singleOrNull()
}

internal fun artistIdsFromAssociationKeys(keys: Collection<String>): List<String> =
    AppleMetadataResolutionEngine.artistIdsFromAssociationKeys(keys)

internal fun sharedAssociatedArtistId(
    artistIds: Collection<String>,
    artistCredit: String? = null,
): String? = AppleMetadataResolutionEngine.sharedAssociatedArtistId(
    artistIds = artistIds,
    artistCredit = artistCredit,
)

internal fun shouldUseAssociatedArtistEntities(
    artistIds: Collection<String>,
    artistCredit: String? = null,
): Boolean = AppleMetadataResolutionEngine.shouldUseAssociatedArtistEntities(
    artistIds = artistIds,
    artistCredit = artistCredit,
)

internal fun shouldShareAssociatedArtistAlias(
    artistId: String,
    targetArtistIds: Collection<String>,
    targetArtistCredit: String?,
): Boolean = AppleMetadataResolutionEngine.shouldShareAssociatedArtistAlias(
    artistId = artistId,
    targetArtistIds = targetArtistIds,
    targetArtistCredit = targetArtistCredit,
)

internal fun associatedArtistCredit(
    entityType: LocalizedEntityType?,
    accountTitle: String?,
    accountArtist: String?,
): String? = AppleMetadataResolutionEngine.associatedArtistCredit(
    entityType = entityType,
    accountTitle = accountTitle,
    accountArtist = accountArtist,
)

internal fun shouldAcceptAssociatedArtistResolution(
    requestedArtistIds: Collection<String>,
    currentArtistIds: Collection<String>,
    artistCredit: String?,
): Boolean = AppleMetadataResolutionEngine.shouldAcceptAssociatedArtistResolution(
    requestedArtistIds = requestedArtistIds,
    currentArtistIds = currentArtistIds,
    artistCredit = artistCredit,
)

internal fun localizedEntityTypeForQueueItem(
    historyEntry: Boolean,
    classNames: Collection<String>,
): LocalizedEntityType? =
    AppleMetadataResolutionEngine.localizedEntityTypeForQueueItem(
        historyEntry = historyEntry,
        classNames = classNames,
    )

internal fun localizedEntityTypeForContentItemClassNames(
    classNames: Collection<String>,
): LocalizedEntityType? =
    AppleMetadataResolutionEngine.localizedEntityTypeForContentItemClassNames(classNames)

internal fun confirmedOriginalSongAlias(
    resolution: OriginalResolution,
): Alias? = resolution.alias

internal fun validatedOriginalSongAlias(
    alias: Alias?,
    localizedTitle: String?,
    localizedArtist: String?,
): Alias? = alias?.takeIf {
    isConfidentOriginalSongAlias(
        alias = it,
        localizedTitle = localizedTitle.orEmpty(),
        localizedArtist = localizedArtist.orEmpty(),
    )
}

internal fun originalSongRetryLanguage(
    resolution: OriginalResolution,
): String? = resolution.language?.takeIf {
    resolution.alias == null && resolution.originKnown
}

internal fun originalArtistLanguageFromSongResolution(
    resolution: OriginalResolution,
    localizedArtist: String?,
): String? {
    if (!resolution.originKnown ||
        !shouldUseAssociatedArtistEntities(
            artistIds = resolution.artistIds,
            artistCredit = localizedArtist,
        )
    ) {
        return null
    }
    return resolution.language?.let(
        ::supportedOriginalLanguageOrNull
    )
}

internal fun stableArtistCacheKeys(keys: Collection<String>): Set<String> =
    AppleMetadataResolutionEngine.stableArtistCacheKeys(keys)

internal fun localizedArtistCacheKeys(keys: Collection<String>): Set<String> =
    AppleMetadataResolutionEngine.localizedArtistCacheKeys(keys)

internal fun associatedArtistAlias(
    artistIds: List<String>,
    aliases: Map<String, Alias>,
    language: String,
): Alias? =
    AppleMetadataResolutionEngine.associatedArtistAlias(
        artistIds = artistIds,
        aliases = aliases,
        language = language,
    )

internal fun selectEffectiveMetadataAlias(
    restoreOriginalEnabled: Boolean,
    originalMetadataResolved: Boolean,
    originalMetadata: Alias?,
    originalArtistResolved: Boolean,
    originalArtist: Alias?,
    localizedMetadata: Alias?,
    localizedArtist: Alias?,
): Alias? =
    AppleMetadataResolutionEngine.selectEffectiveMetadataAlias(
        restoreOriginalEnabled = restoreOriginalEnabled,
        originalMetadataResolved = originalMetadataResolved,
        originalMetadata = originalMetadata,
        originalArtistResolved = originalArtistResolved,
        originalArtist = originalArtist,
        localizedMetadata = localizedMetadata,
        localizedArtist = localizedArtist,
    )

internal fun selectIndependentArtistAlias(
    restoreOriginalEnabled: Boolean,
    canUseAssociatedArtist: Boolean,
    originalArtist: Alias?,
    localizedArtist: Alias?,
): Alias? =
    AppleMetadataResolutionEngine.selectIndependentArtistAlias(
        restoreOriginalEnabled = restoreOriginalEnabled,
        canUseAssociatedArtist = canUseAssociatedArtist,
        originalArtist = originalArtist,
        localizedArtist = localizedArtist,
    )

internal fun shouldRequestEffectiveMetadataResolution(
    restoreOriginalEnabled: Boolean,
    originalMetadataResolved: Boolean,
    hasOriginalMetadata: Boolean,
    hasAssociatedArtists: Boolean,
    originalArtistResolved: Boolean,
    hasLocalizedMetadata: Boolean,
): Boolean = AppleMetadataResolutionEngine.shouldRequestEffectiveMetadataResolution(
    restoreOriginalEnabled = restoreOriginalEnabled,
    originalMetadataResolved = originalMetadataResolved,
    hasOriginalMetadata = hasOriginalMetadata,
    hasAssociatedArtists = hasAssociatedArtists,
    originalArtistResolved = originalArtistResolved,
    hasLocalizedMetadata = hasLocalizedMetadata,
)

internal fun inAppOriginalResolutionPlan(
    mediaIds: Collection<String>,
    awaitingLocalizedIds: Set<String>,
    mode: InAppOriginalResolutionMode,
): InAppOriginalResolutionPlan = AppleMetadataResolutionEngine.inAppOriginalResolutionPlan(
    mediaIds = mediaIds,
    awaitingLocalizedIds = awaitingLocalizedIds,
    mode = mode,
)

internal fun collectionPageOriginalResolutionMode(
    pageType: String,
): InAppOriginalResolutionMode =
    AppleMetadataResolutionEngine.collectionPageOriginalResolutionMode(pageType)

internal fun localizedVisibleText(
    field: VisibleTextField,
    alias: Alias,
): String = when (field) {
    VisibleTextField.TITLE -> alias.title
    VisibleTextField.ARTIST -> alias.artist
    VisibleTextField.ALBUM -> alias.album.ifBlank { alias.title }
}

internal fun visibleTextFieldForMediaApiAttribute(
    kind: InAppLibraryEntityKind,
    getter: AppleMediaApiTextAttribute,
): VisibleTextField? = when (getter) {
    AppleMediaApiTextAttribute.NAME -> when (kind) {
        InAppLibraryEntityKind.SONG -> VisibleTextField.TITLE
        InAppLibraryEntityKind.ALBUM -> VisibleTextField.ALBUM
        InAppLibraryEntityKind.ARTIST -> VisibleTextField.ARTIST
    }
    AppleMediaApiTextAttribute.ARTIST_NAME -> VisibleTextField.ARTIST
    AppleMediaApiTextAttribute.ALBUM_NAME -> VisibleTextField.ALBUM
}

internal fun contentItemMetadataOverride(
    entityType: LocalizedEntityType,
    getter: AppleContentItemGetter,
    alias: Alias,
    original: String?,
): String? = when (getter) {
    AppleContentItemGetter.TITLE -> when (entityType) {
        LocalizedEntityType.SONG -> alias.title
        LocalizedEntityType.ALBUM ->
            alias.album.ifBlank { alias.title }
        LocalizedEntityType.ARTIST ->
            alias.artist.ifBlank { alias.title }
    }
    AppleContentItemGetter.NOW_PLAYING_TITLE ->
        alias.title.takeIf {
            entityType == LocalizedEntityType.SONG
        }
    AppleContentItemGetter.ARTIST -> alias.artist
    AppleContentItemGetter.NOW_PLAYING_SUBTITLE ->
        alias.artist.takeIf {
            entityType == LocalizedEntityType.SONG
        }
    AppleContentItemGetter.SUBTITLE ->
        alias.artist.takeIf {
            entityType == LocalizedEntityType.SONG ||
                entityType == LocalizedEntityType.ALBUM
        }
    AppleContentItemGetter.COLLECTION ->
        alias.album.takeIf {
            entityType == LocalizedEntityType.SONG
        }
}?.takeIf { it.isNotBlank() } ?: original

internal fun catalogMetadataResolutionPlan(
    overrideAccountLanguage: Boolean,
    restoreCjkOriginalMetadata: Boolean,
): CatalogMetadataResolutionPlan = AppleMetadataResolutionEngine.catalogMetadataResolutionPlan(
    overrideAccountLanguage = overrideAccountLanguage,
    restoreCjkOriginalMetadata = restoreCjkOriginalMetadata,
)

internal fun shouldRetryOriginalMetadataCacheProbe(
    originalResolved: Boolean,
    lastMissUptimeMillis: Long?,
    nowUptimeMillis: Long,
    retryAfterMillis: Long = AppleMetadataResolutionEngine.ORIGINAL_METADATA_CACHE_MISS_RETRY_MS,
): Boolean = AppleMetadataResolutionEngine.shouldRetryOriginalMetadataCacheProbe(
    originalResolved = originalResolved,
    lastMissUptimeMillis = lastMissUptimeMillis,
    nowUptimeMillis = nowUptimeMillis,
    retryAfterMillis = retryAfterMillis,
)

internal fun shouldResolveMetadataFromGetter(
    priority: RequestPriority,
): Boolean = priority == RequestPriority.VISIBLE

internal fun appleNativeSupplementTracks(
    pronunciationSelected: Boolean,
    translationSelected: Boolean,
): List<AppleNativeSupplementTrack> = buildList {
    if (translationSelected) add(AppleNativeSupplementTrack.TRANSLATION)
    if (pronunciationSelected) add(AppleNativeSupplementTrack.PRONUNCIATION)
}

internal fun shouldCompleteAppleLyricsProgrammaticRecenter(
    scrollState: Int,
    pendingTargetPosition: Int?,
    focusPositions: Set<Int>,
    visiblePositions: Set<Int>,
): Boolean = scrollState == 0 && pendingTargetPosition != null &&
    pendingTargetPosition in focusPositions && pendingTargetPosition in visiblePositions

internal fun appleLyricsBlurFocusPositions(
    activePositions: Set<Int>,
    instrumentalPositions: Set<Int>,
    writersCreditsPositions: Set<Int> = emptySet(),
): Set<Int> {
    if (instrumentalPositions.isNotEmpty()) return instrumentalPositions
    if (activePositions.isEmpty()) return emptySet()
    val trailingWritersCredits = writersCreditsPositions.filterTo(linkedSetOf()) { position ->
        position - 1 in activePositions
    }
    return activePositions + trailingWritersCredits
}

/** A host may report both outgoing and incoming karaoke rows as active.
 * Keep the outgoing visual focus until it actually leaves the native set. */
internal object AppleLyricsBlurTransitionPolicy {
    fun singleActiveFocus(nativeActive: Set<Int>, previousFocus: Int?): Int? =
        previousFocus?.takeIf(nativeActive::contains) ?: nativeActive.minOrNull()

    /** A valid native song clock wins over a lingering outgoing active row.
     * Without fresh clock proof, retain only a previously observed focus.
     * A new/revised presentation with multiple active rows and no previous
     * focus is ambiguous: clear our blur instead of dimming an arbitrary row. */
    fun clockAwareFocus(
        nativeActive: Set<Int>,
        playbackAdapterPosition: Int?,
        previousFocus: Int?,
    ): Int? = playbackAdapterPosition?.takeIf(nativeActive::contains)
        ?: previousFocus?.takeIf(nativeActive::contains)
        ?: nativeActive.singleOrNull()

    /** A failed adapter reflection is not proof that the last trusted focus
     * left the native active set. The caller may clear this frame's custom
     * blur, but should retain the prior focus for the next real observation. */
    fun nextFocusedPosition(
        observedNativeActive: Set<Int>?,
        resolvedFocus: Int?,
        previousFocus: Int?,
    ): Int? = if (observedNativeActive == null) previousFocus else resolvedFocus
}

/** Adapter row positions are NOT logical lyric indexes: Apple inserts
 * instrumental/header/credits rows. Only a line observed in the native
 * holder's own binding stack is a safe position↔clock mapping. */
internal object AppleLyricsNativeWindowBindingPolicy {
    fun presentationUnchanged(
        observedSongId: String?, observedRevision: Long,
        currentSongId: String?, currentRevision: Long,
    ): Boolean = !observedSongId.isNullOrBlank() &&
        observedSongId == currentSongId && observedRevision == currentRevision

    /** Reading a *native line* clock is independent of whether Korean meaning
     * was requested, returned usable text, or is hidden by the user. */
    fun canObserveClock(
        context: AppleLyricsBindingDiagnosticContext?, presentedSongId: String?,
        presentedRevision: Long,
    ): Boolean = !presentedSongId.isNullOrBlank() &&
        context?.songId == presentedSongId && context?.adapterInstance != null &&
        context?.presentationRevision == presentedRevision &&
            context?.position?.let { it >= 0 } == true
}

internal class AppleLyricsTimedAdapterWindowIndex {
    private companion object { const val MAX_BOUND_WINDOWS_PER_ADAPTER = 512 }
    private data class Window(val beginMs: Long, val endMs: Long)
    private var songId: String? = null
    private var revision = -1L
    // Native row numbers are local to each Apple RecyclerView adapter. Never
    // let another adapter's row 6 borrow a different source line's time.
    private val byAdapter = WeakIdentityMap<Any, MutableMap<Int, Window>>()

    @Synchronized
    fun remember(
        currentSongId: String?,
        currentRevision: Long,
        adapterOwner: Any?,
        adapterPosition: Int,
        beginMs: Long,
        endMs: Long,
    ) {
        if (currentSongId.isNullOrBlank() || adapterPosition < 0 || beginMs < 0L ||
            endMs <= beginMs
        ) return
        // Only a real holder-bound adapter row can replace the time axis.
        // Probes outside a bind must not clear every live adapter's windows.
        adapterOwner ?: return
        if (songId != currentSongId || revision != currentRevision) {
            songId = currentSongId
            revision = currentRevision
            byAdapter.clear()
        }
        val windows = byAdapter[adapterOwner] ?: LinkedHashMap()
        // A 514th bound lyric must not erase all 513 earlier, still-valid
        // native clock proofs. Discard only the oldest actually bound row,
        // and treat a holder rebind as fresh evidence for that same row.
        windows.remove(adapterPosition)
        while (windows.size >= MAX_BOUND_WINDOWS_PER_ADAPTER) {
            val entries = windows.keys.iterator()
            entries.next()
            entries.remove()
        }
        windows[adapterPosition] = Window(beginMs, endMs)
        byAdapter[adapterOwner] = windows
    }

    @Synchronized
    fun matchesKnownWindow(
        currentSongId: String?, currentRevision: Long, adapterOwner: Any?,
        adapterPosition: Int, playbackPositionMs: Long?,
    ): Boolean? {
        if (songId != currentSongId || revision != currentRevision ||
            playbackPositionMs == null
        ) return null
        val windows = adapterOwner?.let { byAdapter[it] } ?: return null
        val window = windows[adapterPosition] ?: return null
        return playbackPositionMs >= window.beginMs && playbackPositionMs < window.endMs
    }

    @Synchronized
    fun focus(
        currentSongId: String?,
        currentRevision: Long,
        adapterOwner: Any?,
        nativeActive: Set<Int>,
        playbackPositionMs: Long?,
    ): Int? {
        if (currentSongId != songId || currentRevision != revision ||
            playbackPositionMs == null
        ) return null
        val windows = adapterOwner?.let { byAdapter[it] } ?: return null
        var focusedPosition: Int? = null
        var latestBeginMs = Long.MIN_VALUE
        var ambiguous = false
        nativeActive.forEach { position ->
            val window = windows[position] ?: return@forEach
            if (playbackPositionMs < window.beginMs || playbackPositionMs >= window.endMs)
                return@forEach
            when {
                window.beginMs > latestBeginMs -> {
                    latestBeginMs = window.beginMs
                    focusedPosition = position
                    ambiguous = false
                }
                window.beginMs == latestBeginMs -> {
                    // Adapter position is a row ID, not a tiebreaking clock.
                    // Never recenter to an arbitrary sibling with the same
                    // native start or claim it owns a blank meaning veto.
                    ambiguous = true
                }
            }
        }
        return focusedPosition.takeUnless { ambiguous }
    }
}

internal object AppleLyricsBlurOwnershipPolicy {
    fun shouldSkipZeroRadiusRequest(
        radiusPx: Int,
        previouslyBlurred: Boolean,
        hasAppliedMode: Boolean,
    ): Boolean = radiusPx <= 0 && !previouslyBlurred && !hasAppliedMode

    fun shouldClearNativeEffect(
        knownBlurred: Boolean,
        hasAppliedMode: Boolean,
        trackedBlurred: Boolean,
    ): Boolean = knownBlurred || hasAppliedMode || trackedBlurred
}

/** Recovery is permitted only after the native follow has failed to settle;
 * never override a lyric list being scrolled or browsed by the listener. */
internal object AppleLyricsFollowRecoveryPolicy {
    private const val RECOVERY_COOLDOWN_MS = 4_000L

    /** A different native row can become active while an earlier automatic
     * recovery still owns its cooldown. Its one settled check must wake once
     * that cooldown expires, even if Apple emits no more Recycler callbacks.
     * Return null when no cooldown remains. A reversed monotonic timestamp
     * cannot authorize a premature second scroll. */
    fun cooldownRemainingMs(nowMs: Long, lastRecoveryAtMs: Long): Long? {
        if (lastRecoveryAtMs <= 0L) return null
        val elapsed = nowMs - lastRecoveryAtMs
        return if (elapsed >= RECOVERY_COOLDOWN_MS) null
            else if (elapsed < 0L) RECOVERY_COOLDOWN_MS
            else RECOVERY_COOLDOWN_MS - elapsed
    }

    fun shouldRecover(
        active: Set<Int>,
        visible: Set<Int>,
        scrollState: Int,
        suspendedForBrowse: Boolean,
        playing: Boolean,
        nowMs: Long,
        lastRecoveryAtMs: Long,
        /** Single active native row is authoritative unless its clock disproves
         * it; overlapping rows require an explicitly verified clock focus. */
        focusTarget: Int? = active.singleOrNull(),
    ): Boolean = playing && !suspendedForBrowse && scrollState == 0 &&
        active.isNotEmpty() && visible.isNotEmpty() &&
        focusTarget != null && focusTarget in active && focusTarget !in visible &&
        cooldownRemainingMs(nowMs, lastRecoveryAtMs) == null
}

internal fun shouldDeferAppleLyricsOutgoingBlur(
    isPendingOutgoing: Boolean,
    rowBottomY: Float?,
    currentZoneTopY: Float?,
    currentFocusResolved: Boolean = false,
): Boolean =
    isPendingOutgoing && !currentFocusResolved &&
        (rowBottomY == null || currentZoneTopY == null || rowBottomY > currentZoneTopY)

internal fun resolvePlaybackPositionSource(
    mediaPlayer: Any?,
    currentPositionMethodName: String = "getCurrentPosition",
): PlaybackPositionSource? {
    mediaPlayer ?: return null
    val method = runCatching {
        AppleReflection.findMethod(
            mediaPlayer.javaClass,
            currentPositionMethodName,
            parameterCount = 0
        )
    }.getOrNull() ?: return null
    return PlaybackPositionSource(mediaPlayer, method)
}


internal fun isActivePlaybackCallback(callbackPlayer: Any?, activePlayer: Any?): Boolean =
    callbackPlayer != null && callbackPlayer === activePlayer

internal fun shouldNotifyInAppModelChange(
    mediaId: String,
    activeMediaId: String?,
    hasBoundConsumer: Boolean = false,
): Boolean = mediaId == activeMediaId || hasBoundConsumer

internal fun mergeDeferredMetadataResolution(
    previous: DeferredMetadataResolution?,
    incoming: DeferredMetadataResolution,
): DeferredMetadataResolution {
    if (previous == null) return incoming
    return DeferredMetadataResolution(
        priority = if (incoming.priority.ordinal > previous.priority.ordinal) {
            incoming.priority
        } else {
            previous.priority
        },
        originalResolutionMode = if (
            previous.originalResolutionMode == InAppOriginalResolutionMode.ORIGINAL_FIRST ||
            incoming.originalResolutionMode == InAppOriginalResolutionMode.ORIGINAL_FIRST
        ) {
            InAppOriginalResolutionMode.ORIGINAL_FIRST
        } else {
            InAppOriginalResolutionMode.AFTER_LOCALIZED
        },
    )
}

internal fun shouldOpenFullPlayerFromNotification(
    category: String?,
    hasMediaSession: Boolean,
): Boolean = category == Notification.CATEGORY_TRANSPORT || hasMediaSession

internal fun appleLyricsStringArrayParameterIndexes(
    parameterTypes: Array<Class<*>>,
): List<Int> = parameterTypes.indices.filter { parameterTypes[it] == Array<String>::class.java }

internal fun isAppleLyricsRequestPath(pathSegments: List<String>): Boolean =
    pathSegments.getOrNull(3) == "songs" &&
        pathSegments.lastOrNull()?.contains("lyrics") == true

internal fun expandAppleLyricsPronunciationLanguages(
    original: List<String>,
    hangulFirst: Boolean = false,
): List<String> =
    (
        // Apple's request uses an ordered language array. When the user asks
        // for Hangul-first, advertise the official Japanese Hangul scripts
        // before the host's original Latin candidates, without dropping them.
        (if (hangulFirst) listOf("ja-Hang", "ja-Kore") else emptyList()) +
        original + listOf(
            "ja-Latn",
            "ko-Latn",
            "zh-Latn",
        ) + (if (hangulFirst) emptyList() else listOf("ja-Hang", "ja-Kore"))
    )
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()

internal fun expandAppleLyricsTranslationLanguages(original: List<String>): List<String> =
    original
        .flatMap { language ->
            when (normalizedAppleLyricsLanguageTag(language)) {
                "zh-hans", "zh-hans-cn", "zh-cn" ->
                    listOf(language, "zh-Hans", "zh-Hans-CN", "zh-CN")
                "zh-hans-sg", "zh-sg" ->
                    listOf(language, "zh-Hans", "zh-Hans-SG", "zh-SG", "zh-Hans-CN")
                "zh-hant", "zh-hant-tw", "zh-tw" ->
                    listOf(language, "zh-Hant", "zh-Hant-TW", "zh-TW", "zh-Hant-HK")
                "zh-hant-hk", "zh-hk", "zh-hant-mo", "zh-mo" ->
                    listOf(language, "zh-Hant", "zh-Hant-HK", "zh-HK", "zh-Hant-TW")
                else -> listOf(language)
            }
        }
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinctBy(::normalizedAppleLyricsLanguageTag)

internal fun selectAppleLyricsTranslationLanguage(
    systemLanguage: String,
    availableLanguages: List<String>,
): String? {
    val system = appleLyricsLanguageParts(systemLanguage) ?: return null
    val available = availableLanguages.mapNotNull { language ->
        appleLyricsLanguageParts(language)?.let { parts -> language to parts }
    }
    return available.firstOrNull { (_, parts) -> parts.normalized == system.normalized }?.first
        ?: available.firstOrNull { (_, parts) ->
            parts.language == system.language &&
                parts.script != null &&
                parts.script == system.script
        }?.first
        ?: available.firstOrNull { (_, parts) ->
            parts.language == system.language &&
                parts.region != null &&
                parts.region == system.region
        }?.first
        ?: available.firstOrNull { (_, parts) -> parts.language == system.language }?.first
}

private fun normalizedAppleLyricsLanguageTag(language: String): String =
    language.trim().replace('_', '-').lowercase()

private fun appleLyricsLanguageParts(language: String): AppleLyricsLanguageParts? {
    val normalized = normalizedAppleLyricsLanguageTag(language)
    val segments = normalized.split('-').filter(String::isNotEmpty)
    val primary = segments.firstOrNull() ?: return null
    val explicitScript = segments.drop(1).firstOrNull { it.length == 4 }
    val region = segments.drop(1).firstOrNull { segment ->
        segment.length == 2 || segment.length == 3 && segment.all(Char::isDigit)
    }
    val inferredScript = explicitScript ?: when {
        primary != "zh" -> null
        region in setOf("tw", "hk", "mo") -> "hant"
        region in setOf("cn", "sg") -> "hans"
        else -> null
    }
    return AppleLyricsLanguageParts(
        normalized = normalized,
        language = primary,
        script = inferredScript,
        region = region,
    )
}

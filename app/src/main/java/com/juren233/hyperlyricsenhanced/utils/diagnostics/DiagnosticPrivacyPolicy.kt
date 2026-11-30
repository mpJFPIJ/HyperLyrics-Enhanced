package com.juren233.hyperlyricsenhanced.utils.diagnostics

/** Only structured, allowlisted diagnostics leave the phone; never raw log lines. */
internal object DiagnosticPrivacyPolicy {
    private const val MAX_BYTES = 64 * 1024
    private const val MAX_EVENTS = 200
    private val repositoryPattern = Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,38}/[A-Za-z0-9][A-Za-z0-9_.-]{0,99}")
    private val stagePattern = Regex("(?:^|\\s)stage=([a-z][a-z0-9_]{1,63})(?=\\s|$)")
    private val fieldPattern = Regex("(?:^|\\s)([A-Za-z_]+)=([A-Za-z0-9_.-]{1,70})(?=\\s|$)")
    private val numericFields = setOf(
        "code", "attempt", "lines", "translated", "expected", "pronounced", "pronouncedLines",
        "read_timeout_ms", "duration_ms", "max_tokens", "cooldown_ms", "remaining_ms",
        "tracked", "woken",
        "originalLines", "translationLines", "readingLines", "alignedLines", "lineWideLines",
        "missingLines", "rowBound", "rowOverflow", "holderWidth", "holderHeight",
        "holderChildren", "holderGroup", "position", "activeCount", "visibleCount",
        // Bounded, content-free layout measurements for visual bugs.
        "sample", "hostW", "hostH", "flexW", "readingW", "readingH",
        "readingTop", "readingLines", "firstInkTop", "lastInkBottom",
        "sourceWords", "sourceTopSpan", "wrappedSourceViews", "maxSourceLines",
        "nativeCells", "fontPaddingAdded", "shaders", "unmeasuredCells",
        "sourceCells", "visualRows", "nativeTimedWords", "timedWords",
        "sourceSpans", "sourcePhoneticSpans", "readingChars",
        "uiViews", "meaningCells", "readingCells", "gradientParents",
        // K: paint-owner booleans and native alpha takeover counts. Never
        // emit text, song ID, a View identity or per-glyph color values.
        "foregroundReady", "nativeVisible", "foregroundVisible", "nativeAlphaReclaims",
        "spannedTexts", "paintShaders",
        "fullSourceSpanLines", "partialSourceSpanLines", "missingSourceSpanLines",
        "alignedWordRows",
        "nativeWrappedCells", "verifiedProjection", "rawCellValid", "geometryPending",
        "fallbackGate",
        "flexRows", "nativeSingleLineWords", "multiWordCells",
        "wrappedSourceChildren", "wrappedWithPeers", "wrappedMultiWordChildren",
        "additionalNativeSoftLines", "nativeHardBreakLines",
        "crossRowSweepFragments", "terminalWrappedCell",
        "nativeInkOverTop", "nativeInkOverBottom", "nativeHolderOverTop",
        "nativeHolderOverBottom", "nativeTopClippedCount",
        "nativeBottomClippedCount", "nativeShaderCells", "nativeSourceWordCount",
        "canvasBeforeTop", "canvasBeforeBottom", "canvasAfterTop", "canvasAfterBottom",
        "inkTop", "inkBottom", "manualLostTop", "manualLostBottom",
        "transformedAncestors",
        "nativeWordMinPm", "nativeWordMaxPm", "flexToHolderPm",
        "overlayWordMinPm", "overlayWordMaxPm", "sharedAlphaLayers", "alphaPathValid",
        // Counts from Apple's 6.5.3 native gradient Flexbox; no row text or
        // runtime object identities cross the rootless process boundary.
        "injectedReadingRows", "hostFlexRows", "nativeOnlyFlexRows",
        "nativeMaskEntries", "maskAvailable", "maskRectCount", "maskEdgeInkCells",
        "maskMeasuredCells", "maskGeometryComplete", "maskLineEdgeRows",
        "maskLineGeometryComplete",
        // E-7: 6.5.3 mask-cache population comparison. No individual mask
        // keys or row text are transferable across the NPatch boundary.
        "flexLineKeys", "topCacheKeys", "bottomCacheKeys", "orphanTopKeys",
        "orphanBottomKeys", "unpairedMaskKeys", "cacheKeyComplete", "probeClass",
        // E-8: same-key immutable mask-geometry drift. Only aggregate counts;
        // never transmit constructor coordinates or native cache identifiers.
        "liveFlexLines", "topStoredMasks", "bottomStoredMasks",
        "comparedTopMasks", "comparedBottomMasks", "topEdgeMismatch",
        "bottomEdgeMismatch", "incomparableMasks", "immutableComplete",
        // E-10: 6.5.3 cached draw-Rect/shader state. No actual Rect coordinate,
        // native line key or gradient array is transferred.
        "maskRectTopEntries", "maskRectBottomEntries", "maskRectCleanCompared",
        "maskRectDirty", "maskRectMismatch", "maskRectEmpty",
        "maskRectUnresolved", "maskRectComplete", "maskLayerActive",
        // E-12: aggregate native DST_IN Rect / gradient-alpha potential.
        // Actual gradient colors, stop offsets and Rect coordinates are never
        // released across the rootless process boundary.
        "compTopEntries", "compBottomEntries", "compDrawableRects",
        "compOverlapPairs", "compTranslucentRects", "compTranslucentPairs",
        "compDirtyEntries", "compMissingShaders", "compStopAnomalies",
        "compComplete",
        // Per-syllable counts only; no source/reading tokens or song identity.
        "timingVariants", "timingSyllables", "timingWordMin", "timingGroupMax",
        "timingCoarseVariants", "timingMissingMax",
        "ownerDecision", "attachedRows",
        // Numeric-only Korean meaning focus: no row text, song identifier,
        // runtime view identity or raw playback telemetry is exported.
        "timedCandidates", "paintOwnedCandidates", "verifiedRowKnown", "knownAdapterRows",
        // C: incomplete JavaCPP word-vector reads and ambiguous native word
        // identity are diagnosed with counts only, never raw keys or lyrics.
        "enumeratedCells", "missingNativeKeys", "duplicateNativeKeys",
    )
    private val signedGeometryFields = setOf(
        "flexW", "readingTop", "firstInkTop", "lastInkBottom", "sourceTopSpan",
        "canvasBeforeTop", "canvasBeforeBottom", "canvasAfterTop", "canvasAfterBottom",
        "inkTop", "inkBottom",
    )
    private val signedNumberPattern = Regex("-?[0-9]{1,6}")
    // The first twelve safe fields survive the bounded diagnostic snapshot.
    // Prioritize the measurements that reveal a clipped or internally wrapped row.
    private val layoutFieldPriority = listOf(
        "build", "sample", "hostH", "readingTop", "readingH", "firstInkTop",
        "lastInkBottom", "readingLines", "wrappedSourceViews", "maxSourceLines",
        "sourceWords", "sourceTopSpan",
    )
    private val fallbackFieldPriority = listOf(
        "build", "sample", "sourceCells", "flexRows", "nativeSingleLineWords",
        "nativeWrappedCells", "multiWordCells", "sourcePhoneticSpans",
        "verifiedProjection", "rawCellValid", "geometryPending", "fallbackGate",
    )
    private val multiWrapFieldPriority = listOf(
        "build", "sample", "sourceCells", "sourceWords", "flexRows",
        "nativeWrappedCells", "wrappedSourceChildren", "wrappedWithPeers",
        "wrappedMultiWordChildren", "additionalNativeSoftLines",
        "nativeHardBreakLines", "sourcePhoneticSpans",
    )
    private val overlayClipFieldPriority = listOf(
        "build", "sample", "hostH", "canvasBeforeTop", "canvasBeforeBottom",
        "canvasAfterTop", "canvasAfterBottom", "inkTop", "inkBottom",
        "manualLostTop", "manualLostBottom", "transformedAncestors",
    )
    private val alphaPathFieldPriority = listOf(
        "build", "sample", "sourceWords", "nativeWordMinPm", "nativeWordMaxPm",
        "flexToHolderPm", "overlayWordMinPm", "overlayWordMaxPm",
        "sharedAlphaLayers", "alphaPathValid",
    )
    // The IPC preserves at most twelve numeric fields. Prioritize actual
    // mask-edge coverage over fields duplicated by measured-row diagnostics.
    // There are two distinctly qualified measurements: shaped single-line
    // glyph ink and nominal per-line rectangles (including wrapped source).
    private val nativeMaskFieldPriority = listOf(
        "build", "sample", "nativeCells", "injectedReadingRows",
        "hostFlexRows", "nativeOnlyFlexRows", "nativeMaskEntries",
        "maskRectCount", "maskEdgeInkCells", "maskGeometryComplete",
        "maskLineEdgeRows", "maskLineGeometryComplete",
    )
    private val nativeMaskCacheKeyFieldPriority = listOf(
        "build", "sample", "probeClass", "flexLineKeys", "topCacheKeys", "bottomCacheKeys",
        "orphanTopKeys", "orphanBottomKeys", "unpairedMaskKeys",
        "cacheKeyComplete",
    )
    private val nativeMaskImmutableFieldPriority = listOf(
        "build", "sample", "liveFlexLines", "topStoredMasks", "bottomStoredMasks",
        "comparedTopMasks", "comparedBottomMasks", "topEdgeMismatch",
        "bottomEdgeMismatch", "incomparableMasks", "immutableComplete",
    )
    private val nativeMaskDrawRectFieldPriority = listOf(
        "build", "sample", "maskRectTopEntries", "maskRectBottomEntries",
        "maskRectCleanCompared", "maskRectDirty", "maskRectMismatch",
        "maskRectEmpty", "maskRectUnresolved", "maskRectComplete",
        "maskLayerActive",
    )
    private val nativeMaskCompositionFieldPriority = listOf(
        "build", "sample", "compTopEntries", "compBottomEntries",
        "compDrawableRects", "compOverlapPairs", "compTranslucentRects",
        "compTranslucentPairs", "compDirtyEntries", "compMissingShaders",
        "compStopAnomalies", "compComplete",
    )
    private val timingCoverageFieldPriority = listOf(
        "build", "sample", "sourceCells", "visualRows", "timingVariants",
        "timingSyllables", "timingWordMin", "timingGroupMax",
        "timingCoarseVariants", "timingMissingMax",
    )
    private val meaningFocusFieldPriority = listOf(
        "build", "sample", "ownerDecision", "position", "attachedRows",
        "activeCount", "timedCandidates", "paintOwnedCandidates",
        "verifiedRowKnown", "knownAdapterRows",
    )
    private val meaningOwnerFieldPriority = listOf(
        "build", "sample", "foregroundReady", "nativeVisible", "foregroundVisible",
        "nativeAlphaReclaims", "meaningCells",
    )
    private val safeType = Regex("[A-Za-z][A-Za-z0-9]{0,45}(?:Exception|Error)")
    private val safeReasons = setOf(
        "network_error", "retry_exhausted", "empty_response", "quality_invalid",
        "cache", "missing_api_key", "no_translatable_lines", "disabled", "timeout",
        "remote_unavailable", "config_incomplete", "invalid_request", "stale",
        "response_format", "model_unavailable", "invalid_argument", "unspecified",
        "temperature", "top_p", "max_tokens", "presence_penalty",
        "frequency_penalty", "api_key_invalid", "quota",
    )
    private val timePattern = Regex("[0-9 T:.-]{1,35}")

    fun repository(value: String): String? = value.trim().takeIf { candidate ->
        repositoryPattern.matches(candidate) && candidate.substringAfter('/') !in setOf(".", "..") &&
            candidate.substringBefore('/') !in setOf(".", "..")
    }

    fun event(timestamp: String, source: String, message: String): String? {
        if (!timePattern.matches(timestamp) || source !in setOf("app", "xposed")) return null
        val safe = safeEventBody(message) ?: return null
        return "$timestamp $source $safe"
    }

    /** A timestamp-free form of the same allowlist for Apple Music's rootless
     * IPC. Only canonical content-free fields cross the process boundary. */
    fun safeEventBody(message: String): String? {
        val stage = stagePattern.find(message)?.groupValues?.get(1) ?: return null
        val safeFields = fieldPattern.findAll(message).mapNotNull { match ->
            val key = match.groupValues[1]
            val value = match.groupValues[2]
            val sanitized = when {
                key in numericFields && value.all(Char::isDigit) -> "$key=$value"
                key in signedGeometryFields && signedNumberPattern.matches(value) -> "$key=$value"
                key == "buildCommit" && (value == "local" || value.matches(Regex("[0-9a-f]{12,40}"))) -> "$key=$value"
                key in setOf("build", "buildRun") &&
                    (value == "local" || value.matches(Regex("[0-9]{1,20}"))) -> "$key=$value"
                key == "type" && safeType.matches(value) -> "$key=$value"
                key == "reason" && (value in safeReasons || Regex("http_[1-5][0-9]{2}").matches(value)) -> "$key=$value"
                else -> null
            }
            sanitized?.let { key to it }
        }.toList()
        val priority = when (stage) {
            "linewide_measured_geometry" -> layoutFieldPriority
            "linewide_fallback_geometry" -> fallbackFieldPriority
            "linewide_multiwrap_geometry" -> multiWrapFieldPriority
            "linewide_alpha_path" -> alphaPathFieldPriority
            "linewide_host_gradient_mask" -> nativeMaskFieldPriority
            "linewide_host_mask_cache_keys" -> nativeMaskCacheKeyFieldPriority
            "linewide_host_mask_immutable" -> nativeMaskImmutableFieldPriority
            "linewide_host_mask_rect_state" -> nativeMaskDrawRectFieldPriority
            "linewide_host_mask_composition" -> nativeMaskCompositionFieldPriority
            "linewide_timing_coverage" -> timingCoverageFieldPriority
            "meaning_focus_unresolved" -> meaningFocusFieldPriority
            "translation_painter_active", "translation_painter_inactive",
            "meaning_native_alpha_takeover" -> meaningOwnerFieldPriority
            "linewide_paint_clip" -> overlayClipFieldPriority
            "meaning_paint_clip" -> overlayClipFieldPriority
            "softwrap_paint_clip" -> overlayClipFieldPriority
            else -> emptyList()
        }
        // E-8/E-10/E-12 expose only aggregate comparisons, even when a caller
        // supplies another globally allowed numeric coordinate field.
        val aggregateOnly = stage == "linewide_host_mask_immutable" ||
            stage == "linewide_host_mask_rect_state" ||
            stage == "linewide_host_mask_composition"
        val extraFields = if (aggregateOnly) emptyList() else
            safeFields.filter { it.first !in priority }
        val prioritized = priority.mapNotNull { key -> safeFields.firstOrNull { it.first == key } } +
            extraFields
        val extras = prioritized.take(12).joinToString(" ") { it.second }
        return "stage=$stage" + if (extras.isEmpty()) "" else " $extras"
    }

    fun snapshot(events: List<String>): String {
        val output = StringBuilder("HyperLyrics Enhanced structured diagnostics (no lyrics or credentials)\n")
        var count = 0
        for (event in events) {
            if (count >= MAX_EVENTS) break
            val line = event.take(512) + "\n"
            if ((output.length + line.length) * 4 > MAX_BYTES) break
            output.append(line)
            count++
        }
        return output.toString()
    }
}

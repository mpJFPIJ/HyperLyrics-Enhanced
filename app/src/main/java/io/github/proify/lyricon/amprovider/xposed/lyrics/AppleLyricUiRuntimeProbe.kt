package io.github.proify.lyricon.amprovider.xposed

import android.text.Spanned
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.juren233.hyperlyricsenhanced.BuildConfig
import com.juren233.hyperlyricsenhanced.common.bridge.sendAppleDirectBroadcast
import com.juren233.hyperlyricsenhanced.utils.diagnostics.AppleUiTraceTransportPolicy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Narrow, bounded diagnostics for the *actual* Apple 6.5.3 lyric UI pipeline.
 * Never log user lyric text, tokens, keys, or unbounded view snapshots.
 * Unlike the old whole-frame profiler, this samples only a few binding events.
 */
internal object AppleLyricUiRuntimeProbe {
    private val samples = ConcurrentHashMap<String, AtomicInteger>()
    private val maskCaptures = AtomicInteger()

    /** One positive process-local ID for all five observations in a single
     * posted native-mask callback. Do not derive it from any lyric/View key. */
    fun nextMaskCapture(): Int = maskCaptures.incrementAndGet()

    fun record(stage: String, details: String, root: View? = null) =
        recordLazy(stage, root) { details }

    /** Expensive geometry is calculated only for the first bounded samples,
     * never for every subsequently measured RecyclerView holder. */
    fun recordLazy(
        stage: String, root: View? = null, captureSample: Int? = null,
        budget: AppleUiProbeSampleBudget? = null,
        details: () -> String,
    ) {
        // ProviderLogger.debug and the rootless transport already drop
        // release output; never traverse up to 120 views or reflect native
        // geometry just to discard its diagnostics afterward.
        if (!AppleUiProbeExecutionPolicy.enabled(BuildConfig.DEBUG)) return
        val key = AppleUiProbeSampleBudgetPolicy.counterKey(stage, budget)
        val number = samples.computeIfAbsent(key) { AtomicInteger() }
            .incrementAndGet()
        if (!AppleUiProbeSamplingPolicy.shouldRecord(number)) return
        val reportedSample = AppleUiProbeCaptureSamplePolicy.emittedSample(
            number, captureSample,
        ) ?: return
        // These three E stages are aggregate-only by the rootless privacy
        // contract; scanning the same 120-view hierarchy for each one
        // cannot add a field that reaches the investigator.
        // These samples run inside the *host's* binding/draw callbacks. A
        // partially detached View tree or a new obfuscated mask shape must
        // never turn optional DEBUG evidence into an Apple Music crash.
        // Discard the failing sample without shipping an exception message.
        val viewSummary = if (root == null ||
            !AppleUiProbeViewShapePolicy.needsSummary(stage)
        ) "" else (runCatching { viewShapeSummary(root) }.getOrNull() ?: return)
        val description = runCatching { details() }.getOrNull() ?: return
        runCatching {
            ProviderLogger.debug(
                "[HLE_UX_TRACE] build=${BuildConfig.HLE_BUILD_RUN} " +
                    "stage=$stage sample=$reportedSample $description $viewSummary"
            )
        }
        // The patched Apple process is often rootless, so its LSPosed logs
        // cannot be opened with `su` by the separately installed app. Route
        // only allowlisted geometry through an authenticated broadcast; never
        // include a lyric line, raw exception, song ID or API credential.
        if (BuildConfig.DEBUG && root != null) {
            val safe = runCatching {
                AppleUiTraceTransportPolicy.encode(
                    stage = stage, build = BuildConfig.HLE_BUILD_RUN.toString(),
                    details = "sample=$reportedSample $description $viewSummary",
                )
            }.getOrNull()
            if (safe != null) runCatching {
                root.context.sendAppleDirectBroadcast(
                    Intent(AppleUiTraceTransportPolicy.ACTION)
                        .setPackage(BuildConfig.APPLICATION_ID)
                        .putExtra(AppleUiTraceTransportPolicy.EXTRA_SAFE_TRACE, safe),
                )
            }
        }
    }

    private fun viewShapeSummary(root: View): String {
        var views = 0
        var meaning = 0
        var reading = 0
        var original = 0
        var gradients = 0
        var textSpans = 0
        var paintShaders = 0
        val pending = ArrayDeque<View>()
        pending.add(root)
        while (pending.isNotEmpty() && views < 120) {
            val view = pending.removeFirst()
            views++
            if (view.javaClass.simpleName.contains(
                    "AlphaGradient", ignoreCase = true,
                )
            ) gradients++
            if (view is TextView) {
                val name = runCatching {
                    view.resources.getResourceEntryName(view.id)
                }.getOrNull().orEmpty()
                if (name.contains("translation", ignoreCase = true)) meaning++
                if (name.contains("pronunciation", ignoreCase = true)) reading++
                if (name.contains("song_lyrics_word")) original++
                val spans = view.text as? Spanned
                if (spans != null && spans.getSpans(
                        0, spans.length, Any::class.java,
                    ).isNotEmpty()
                ) textSpans++
                if (view.paint.shader != null) paintShaders++
            } else if (view is ViewGroup) {
                for (i in 0 until view.childCount) pending.add(view.getChildAt(i))
            }
        }
        return "uiViews=$views meaningCells=$meaning readingCells=$reading " +
            "sourceCells=$original gradientParents=$gradients " +
            "spannedTexts=$textSpans paintShaders=$paintShaders"
    }
}

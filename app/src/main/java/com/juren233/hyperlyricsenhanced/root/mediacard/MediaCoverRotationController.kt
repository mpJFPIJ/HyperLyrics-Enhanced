package com.juren233.hyperlyricsenhanced.root.mediacard

import android.animation.ValueAnimator
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import com.juren233.hyperlyricsenhanced.root.utils.HookLogger
import java.lang.ref.WeakReference
import java.util.WeakHashMap

internal object MediaCoverRotationController {
    private const val ROTATION_DURATION_MS = 20_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val states = WeakHashMap<ImageView, RotationState>()
    private val attachStateListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) {
            val imageView = view as? ImageView ?: return
            states[imageView]?.let { startIfNeeded(imageView, it) }
        }

        override fun onViewDetachedFromWindow(view: View) {
            val imageView = view as? ImageView ?: return
            states[imageView]?.let { stopAnimator(imageView, it, resetRotation = false) }
        }
    }

    fun attach(view: ImageView, playbackActive: Boolean) {
        runOnMain {
            val state = states.getOrPut(view) {
                view.addOnAttachStateChangeListener(attachStateListener)
                RotationState()
            }
            state.playbackActive = playbackActive
            if (playbackActive) {
                startIfNeeded(view, state)
            } else {
                pause(state)
            }
        }
    }

    fun detach(view: ImageView) {
        runOnMain {
            val state = states.remove(view) ?: return@runOnMain
            runCatching { view.removeOnAttachStateChangeListener(attachStateListener) }
                .onFailure { logCleanupFailure("remove attach listener", it) }
            stopAnimator(view, state, resetRotation = true)
        }
    }

    fun cleanup() {
        runOnMain {
            states.toList().forEach { (view, state) ->
                runCatching { view.removeOnAttachStateChangeListener(attachStateListener) }
                    .onFailure { logCleanupFailure("cleanup attach listener", it) }
                runCatching { stopAnimator(view, state, resetRotation = true) }
                    .onFailure { logCleanupFailure("cleanup animator", it) }
            }
            states.clear()
        }
    }

    private fun startIfNeeded(view: ImageView, state: RotationState) {
        if (!state.playbackActive || !view.isAttachedToWindow) return

        state.animator?.let { animator ->
            if (animator.isPaused) animator.resume()
            return
        }
        val viewReference = WeakReference(view)
        state.animator = ValueAnimator.ofFloat(view.rotation, view.rotation + 360f).apply {
            duration = ROTATION_DURATION_MS
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            addUpdateListener { animation ->
                val liveView = viewReference.get() ?: run {
                    if (state.animator === animation) state.animator = null
                    runCatching { animation.removeAllUpdateListeners() }
                    runCatching { animation.cancel() }
                    return@addUpdateListener
                }
                liveView.rotation = animation.animatedValue as Float
            }
            start()
        }
    }

    private fun pause(state: RotationState) {
        state.animator?.takeIf { it.isStarted && !it.isPaused }?.pause()
    }

    private fun stopAnimator(
        view: ImageView,
        state: RotationState,
        resetRotation: Boolean
    ) {
        val animator = state.animator
        state.animator = null
        runCatching { animator?.removeAllUpdateListeners() }
            .onFailure { logCleanupFailure("remove animator update listener", it) }
        runCatching { animator?.cancel() }
            .onFailure { logCleanupFailure("cancel animator", it) }
        if (resetRotation) {
            runCatching { view.rotation = 0f }
                .onFailure { logCleanupFailure("reset native rotation", it) }
        }
    }

    private fun logCleanupFailure(stage: String, error: Throwable) {
        runCatching { HookLogger.e("MediaCoverRotationController", "媒体封面旋转清理失败: $stage", error) }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    private data class RotationState(
        var playbackActive: Boolean = false,
        var animator: ValueAnimator? = null
    )
}

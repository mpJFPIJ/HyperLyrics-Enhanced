/*
 * Copyright 2026 juren233
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */
package io.github.proify.lyricon.amprovider.xposed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference

class AppleLyricsSupplementStateOwnersTest {
    private fun context(songId: String? = "a", languages: List<String> = emptyList()) =
        ApplePronunciationContext(songId = songId, pronunciationLanguages = languages)

    @Test
    fun `install dedup reports the first registration only and stays per family`() {
        val family = AppleLyricsMethodInstallDedup()
        val method = String::class.java.getDeclaredMethod("length")
        assertTrue(family.markInstalled(method))
        assertFalse(family.markInstalled(method))

        // A different family must not observe the other family's registration.
        val other = AppleLyricsMethodInstallDedup()
        assertTrue(other.markInstalled(method))
    }

    @Test
    fun `languages map is keyed by song and returns the remembered list`() {
        val state = AppleLyricsPronunciationState()
        assertNull(state.languages("a"))
        state.rememberLanguages("a", listOf("ja", "en"))
        assertEquals(listOf("ja", "en"), state.languages("a"))
        assertNull(state.languages("b"))
    }

    @Test
    fun `languages map evicts only the oldest song beyond its history cap`() {
        val state = AppleLyricsPronunciationState()
        repeat(AppleLyricsPronunciationState.MAX_LANGUAGE_SONGS) { index ->
            state.rememberLanguages("song-$index", listOf("ja"))
        }
        assertEquals(listOf("ja"), state.languages("song-0"))
        state.rememberLanguages("new-song", listOf("ko"))
        assertNull(state.languages("song-0"))
        assertEquals(listOf("ja"), state.languages("song-1"))
        assertEquals(listOf("ko"), state.languages("new-song"))
    }

    @Test
    fun `remembering an old song updates its languages and refreshes retention`() {
        val state = AppleLyricsPronunciationState()
        state.rememberLanguages("revisited", listOf("ja"))
        repeat(AppleLyricsPronunciationState.MAX_LANGUAGE_SONGS - 1) { index ->
            state.rememberLanguages("song-$index", listOf("en"))
        }
        state.rememberLanguages("revisited", listOf("ja-Hang"))
        state.rememberLanguages("revisited", listOf("ja-Hang"))
        state.rememberLanguages("new-song", listOf("ko"))

        assertEquals(listOf("ja-Hang"), state.languages("revisited"))
        assertNull(state.languages("song-0"))
        assertEquals(listOf("en"), state.languages("song-1"))
        assertEquals(listOf("ko"), state.languages("new-song"))
    }

    @Test
    fun `concurrent language updates do not evict still-active song ids`() {
        val state = AppleLyricsPronunciationState()
        val start = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>()
        val workers = (0 until 4).map { worker ->
            Thread {
                try {
                    start.await()
                    repeat(512) { index ->
                        state.rememberLanguages("song-${index % 32}", listOf("lang-$worker"))
                    }
                } catch (error: Throwable) {
                    failure.compareAndSet(null, error)
                }
            }.apply { start() }
        }
        start.countDown()
        workers.forEach { it.join(10_000L) }
        assertTrue("language writer threads must finish", workers.none { it.isAlive })
        assertNull(failure.get())
        repeat(32) { index ->
            assertTrue("song-$index must remain cached", state.languages("song-$index") != null)
        }
        // Contended updates to the same 32 IDs must not leave phantom queue
        // entries that evict active IDs after the history fills up.
        repeat(AppleLyricsPronunciationState.MAX_LANGUAGE_SONGS - 32) { index ->
            state.rememberLanguages("later-$index", listOf("en"))
        }
        assertEquals(AppleLyricsPronunciationState.MAX_LANGUAGE_SONGS, retainedLanguageCount(state))
        repeat(32) { index ->
            assertTrue("song-$index should survive history fill", state.languages("song-$index") != null)
        }
        state.rememberLanguages("overflow", listOf("ko"))
        assertEquals(AppleLyricsPronunciationState.MAX_LANGUAGE_SONGS, retainedLanguageCount(state))
        assertNull(state.languages("song-0"))
        assertEquals(listOf("ko"), state.languages("overflow"))
    }

    @Test
    fun `concurrent distinct song updates retain exactly the bounded history`() {
        val state = AppleLyricsPronunciationState()
        val start = CountDownLatch(1)
        val failures = AtomicReference<Throwable?>()
        val workers = (0 until 4).map { worker ->
            Thread {
                try {
                    start.await()
                    repeat(256) { index ->
                        state.rememberLanguages("worker-$worker-song-$index", listOf("ja"))
                    }
                } catch (error: Throwable) {
                    failures.compareAndSet(null, error)
                }
            }.apply { start() }
        }
        start.countDown()
        workers.forEach { it.join(10_000L) }
        assertTrue("language writer threads must finish", workers.none { it.isAlive })
        assertNull(failures.get())
        assertEquals(AppleLyricsPronunciationState.MAX_LANGUAGE_SONGS, retainedLanguageCount(state))
    }

    @Test
    fun `word render context nests and unwinds like a thread-local stack`() {
        val state = AppleLyricsPronunciationState()
        assertNull(state.currentWordRenderContext())
        val outer = wordContext("outer")
        val inner = wordContext("inner")
        state.pushWordRenderContext(outer)
        assertSame(outer, state.currentWordRenderContext())
        state.pushWordRenderContext(inner)
        assertSame(inner, state.currentWordRenderContext())
        state.popWordRenderContext()
        assertSame(outer, state.currentWordRenderContext())
        state.popWordRenderContext()
        assertNull(state.currentWordRenderContext())
        // Popping an empty stack is a no-op, not an error.
        state.popWordRenderContext()
        assertNull(state.currentWordRenderContext())
    }

    @Test
    fun `render plan is one-shot per vector identity`() {
        val state = AppleLyricsPronunciationState()
        val vector = Any()
        state.registerRenderPlan(vector, ApplePronunciationRenderPlan("ka"))
        assertEquals("ka", state.consumeRenderPlan(vector)?.pronunciation)
        // The first consumer wins; the plan is not reusable.
        assertNull(state.consumeRenderPlan(vector))

        state.registerRenderPlan(vector, ApplePronunciationRenderPlan("mi"))
        state.clearRenderPlans()
        assertNull(state.consumeRenderPlan(vector))
    }

    @Test fun `late pronunciation fallback belongs to one holder and never enters source cache`() {
        val state = AppleLyricsPronunciationState()
        val holder = Any()
        val otherHolder = Any()
        val payload = AppleLineWidePronunciationPayload(
            songId = "song-a", lineKey = "60:61", sourceText = "溺れ死にそう",
            pronunciation = "오보레 시니소", revision = 71L,
        )
        state.rememberLateLineWideForHolder(payload, holder)
        assertSame(payload, state.lineWideForHolder(holder, "song-a", null, 71L))
        assertNull(state.lineWideForHolder(otherHolder, "song-a", null, 71L))
        assertNull(state.lineWideForHolder(
            otherHolder, "song-a", null, 71L,
            listOf("溺れ", "死にそう", "한국어 뜻"),
        ))
        state.beginHolderBinding(holder)
        assertNull(state.lineWideForHolder(holder, "song-a", null, 71L))
    }

    @Test fun `scoped reading never lends its chorus clock to another row`() {
        val state = AppleLyricsPronunciationState()
        val holder = Any()
        val adapter = Any()
        val otherAdapter = Any()
        val payload = AppleLineWidePronunciationPayload(
            songId = "song", lineKey = "first", sourceText = "愛",
            pronunciation = "아이", revision = 9L,
        )
        state.rememberLineWide(payload, holder, adapter, 12)
        assertSame(payload, state.lineWideForHolder(
            holder, "song", null, 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
        assertNull(state.lineWideForHolder(
            holder, "song", "愛", 9L, adapterOwner = adapter, adapterPosition = 13,
        ))
        assertNull(state.lineWideForHolder(
            holder, "song", "愛", 9L, adapterOwner = otherAdapter, adapterPosition = 12,
        ))
        assertNull(state.lineWideForHolder(holder, "song", "愛", 9L))
        assertFalse(state.hasLineWide("song", "愛", 9L, holder = holder,
            adapterOwner = adapter, adapterPosition = 13))
        assertTrue(state.hasLineWide("song", "愛", 9L, holder = holder,
            adapterOwner = adapter, adapterPosition = 12))
        // A later unscoped observation must not erase existing row proof.
        state.rememberLineWide(payload, null)
        assertNull(state.lineWideForHolder(
            Any(), "song", "愛", 9L, adapterOwner = adapter, adapterPosition = 13,
        ))
        assertEquals(payload, state.lineWideForHolder(
            Any(), "song", "愛", 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
    }

    @Test fun `fresh scoped bind replaces stale holder and late fallback is scoped`() {
        val state = AppleLyricsPronunciationState()
        val holder = Any()
        val adapter = Any()
        val first = AppleLineWidePronunciationPayload(
            songId = "song", lineKey = "first", sourceText = "愛",
            pronunciation = "아이", revision = 9L,
        )
        val second = first.copy(lineKey = "second")
        state.rememberLineWide(first, holder, adapter, 12)
        state.beginHolderBinding(holder)
        state.rememberLateLineWideForHolder(second, holder, adapter, 13)
        assertSame(second, state.lineWideForHolder(
            holder, "song", null, 9L, adapterOwner = adapter, adapterPosition = 13,
        ))
        assertNull(state.lineWideForHolder(
            holder, "song", "別", 9L, adapterOwner = adapter, adapterPosition = 13,
        ))
        assertNull(state.lineWideForHolder(
            holder, "song", "愛", 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
        state.beginHolderBinding(holder)
        assertNull(state.lineWideForHolder(
            holder, "song", "愛", 9L, adapterOwner = adapter, adapterPosition = 13,
        ))
    }

    @Test fun `reading invalidation only revokes its known adapter row and revision`() {
        val state = AppleLyricsPronunciationState()
        val holder = Any()
        val adapter = Any()
        val payload = AppleLineWidePronunciationPayload(
            songId = "song", lineKey = "first", sourceText = "愛",
            pronunciation = "아이", revision = 9L,
        )
        state.rememberLineWide(payload, holder, adapter, 12)
        state.forgetLineWide("song", "愛", holder, 9L, adapter, 13)
        state.forgetLineWide("song", "愛", holder, 8L, adapter, 12)
        state.forgetLineWide("song", "愛", holder, 9L, Any(), 12)
        assertSame(payload, state.lineWideForHolder(
            holder, "song", null, 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
        assertEquals(payload, state.lineWideForHolder(
            Any(), "song", "愛", 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
        state.forgetLineWide("song", "愛", holder, 9L, adapter, 12)
        assertNull(state.lineWideForHolder(
            holder, "song", "愛", 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
    }

    @Test fun `unscoped changed timing cannot inherit a proven reading row`() {
        val state = AppleLyricsPronunciationState()
        val holder = Any()
        val adapter = Any()
        val first = AppleLineWidePronunciationPayload(
            songId = "song", lineKey = "same", sourceText = "愛",
            pronunciation = "아이", revision = 9L,
            lineBeginMs = 1_000L, lineEndMs = 2_000L,
            timedWords = listOf(AppleTimedSourceWord("愛", 1_000L, 1_500L)),
        )
        val changed = first.copy(
            timedWords = listOf(AppleTimedSourceWord("愛", 1_100L, 1_900L)),
        )
        state.rememberLineWide(first, holder, adapter, 12)
        state.rememberLineWide(changed, null)
        assertSame(first, state.lineWideForHolder(
            holder, "song", null, 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
        assertNull(state.lineWideForHolder(
            Any(), "song", "愛", 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
        // A weaker observation on the same holder cannot overwrite its proof.
        state.rememberLineWide(changed, holder)
        assertNull(state.lineWideForHolder(
            holder, "song", null, 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
        state.beginHolderBinding(holder)
        state.rememberLineWide(changed, holder, adapter, 12)
        assertSame(changed, state.lineWideForHolder(
            holder, "song", null, 9L, adapterOwner = adapter, adapterPosition = 12,
        ))
    }

    @Test
    fun `lyric object context is addressed by identity`() {
        class Line {
            override fun equals(other: Any?) = other is Line
            override fun hashCode() = 1
        }
        val state = AppleLyricsPronunciationState()
        val first = Line()
        val second = Line()
        state.putContext(first, context(songId = "first"))
        state.putContext(second, context(songId = "second"))
        // Equal-but-distinct native lines must not share a context.
        assertEquals("first", state.contextFor(first)?.songId)
        assertEquals("second", state.contextFor(second)?.songId)
    }

    @Test
    fun `view tracking de-duplicates each identity set independently`() {
        val tracking = AppleLyricsViewTracking()
        val view = Any()
        assertTrue(tracking.markLoadingViewSuppressedIfNew(view))
        assertFalse(tracking.markLoadingViewSuppressedIfNew(view))
        // The button set is a separate identity set.
        assertTrue(tracking.markTranslationButtonForcedIfNew(view))
        assertTrue(tracking.markTranslationButtonForcedIfNew(Any()))
    }

    @Test
    fun `pronunciation diagnostics de-duplicate per stream`() {
        val diagnostics = AppleLyricsPronunciationDiagnostics()
        assertTrue(diagnostics.markSongSnapshotLogged("song|ja|1|1|0|1"))
        assertFalse(diagnostics.markSongSnapshotLogged("song|ja|1|1|0|1"))

        assertTrue(diagnostics.markRuntimeReported("a", "stage"))
        assertFalse(diagnostics.markRuntimeReported("a", "stage"))
        assertTrue(diagnostics.markRuntimeReported("b", "stage"))

        assertTrue(diagnostics.markBindingReported("a", "line"))
        assertFalse(diagnostics.markBindingReported("a", "line"))
    }

    @Test
    fun `diagnostic dedup does not retain every song forever`() {
        val diagnostics = AppleLyricsPronunciationDiagnostics()
        assertTrue(diagnostics.markSongSnapshotLogged("old-snapshot"))
        assertTrue(diagnostics.markRuntimeReported("old-song", "selection"))
        assertTrue(diagnostics.markBindingReported("old-song", "row"))

        repeat(1024) { index ->
            assertTrue(diagnostics.markSongSnapshotLogged("snapshot-$index"))
            assertTrue(diagnostics.markRuntimeReported("song-$index", "selection"))
            assertTrue(diagnostics.markBindingReported("song-$index", "row"))
        }

        // Old diagnostics must be sampled again on revisits, instead of
        // retaining every historical song identity for the whole process.
        assertTrue(diagnostics.markSongSnapshotLogged("old-snapshot"))
        assertTrue(diagnostics.markRuntimeReported("old-song", "selection"))
        assertTrue(diagnostics.markBindingReported("old-song", "row"))
        assertFalse(diagnostics.markRuntimeReported("old-song", "selection"))
    }

    @Test
    fun `pronunciation selection diagnostic distinguishes revision and setter result`() {
        val diagnostics = AppleLyricsPronunciationDiagnostics()
        val unmaterialized = AppleLyricsPronunciationDiagnostics.selectionKey(
            revision = 3L, language = "ja-Hang", result = null,
        )
        val accepted = AppleLyricsPronunciationDiagnostics.selectionKey(
            revision = 3L, language = "ja-Hang", result = true,
        )
        val nextRevision = AppleLyricsPronunciationDiagnostics.selectionKey(
            revision = 4L, language = "ja-Hang", result = true,
        )
        assertTrue(diagnostics.markRuntimeReported("same-song", unmaterialized))
        assertFalse(diagnostics.markRuntimeReported("same-song", unmaterialized))
        assertTrue(diagnostics.markRuntimeReported("same-song", accepted))
        assertTrue(diagnostics.markRuntimeReported("same-song", nextRevision))
    }

    private fun wordContext(label: String) = ApplePronunciationWordRenderContext(
        displayTextByWord = emptyMap(),
        wordIdMethod = label,
        beginMethod = "",
        endMethod = "",
    )

    private fun retainedLanguageCount(state: AppleLyricsPronunciationState): Int {
        val field = AppleLyricsPronunciationState::class.java.getDeclaredField("languagesBySongId")
        field.isAccessible = true
        return (field.get(state) as Map<*, *>).size
    }
}

package com.juren233.hyperlyricsenhanced.root.mediacard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnedMediaSampleSubmissionTest {
    @Test
    fun `accepted asynchronous submission transfers sample without disposal`() {
        val sample = Any()
        val events = mutableListOf<String>()
        val accepted = submitOwnedMediaSample(
            sample = sample,
            submit = { assertSame(sample, it); events += "submit" },
            discard = { events += "discard" },
            reportFailure = { events += "warn" },
        )
        assertTrue(accepted)
        assertEquals(listOf("submit"), events)
    }

    @Test
    fun `DEBUG setup failure before enqueue releases owned sample`() {
        val events = mutableListOf<String>()
        val accepted = submitOwnedMediaSample(
            sample = Any(),
            submit = { events += "debug"; error("logger unavailable") },
            discard = { events += "discard" },
            reportFailure = { events += "warn" },
        )
        assertEquals(false, accepted)
        assertEquals(listOf("debug", "discard", "warn"), events)
    }

    @Test
    fun `executor rejection releases owned sample instead of leaking it`() {
        val sample = Any()
        val events = mutableListOf<String>()
        val accepted = submitOwnedMediaSample(
            sample = sample,
            submit = { events += "enqueue"; throw java.util.concurrent.RejectedExecutionException() },
            discard = { assertSame(sample, it); events += "discard" },
        )
        assertEquals(false, accepted)
        assertEquals(listOf("enqueue", "discard"), events)
    }

    @Test
    fun `sample recycling error and warning error both stay contained`() {
        val events = mutableListOf<String>()
        val accepted = submitOwnedMediaSample(
            sample = Any(),
            submit = { error("submit failed") },
            discard = { events += "discard"; error("recycle failed") },
            reportFailure = { events += "warn"; error("logger failed") },
        )
        events += "continued"
        assertEquals(false, accepted)
        assertEquals(listOf("discard", "warn", "continued"), events)
    }

    @Test
    fun `sample failure reporter receives original submission throwable`() {
        val sourceFailure = IllegalStateException("queue failure")
        var failure: Throwable? = null
        val accepted = submitOwnedMediaSample(
            sample = Any(),
            submit = { throw sourceFailure },
            discard = {},
            reportFailure = { failure = it },
        )
        assertEquals(false, accepted)
        assertSame(sourceFailure, failure)
    }

    @Test
    fun `actual island icon palette owns bitmap until executor and worker finally`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/island/IslandExpandedAmbientFlowTheme.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val fastPath = source.substringAfter("fun IslandExpandedMediaAmbientFlowHooker.onIslandAlbumIconUpdated(")
            .substringBefore("fun IslandExpandedMediaAmbientFlowHooker.applyCoverPalette(")

        assertTrue(fastPath.contains("submitOwnedMediaSample("))
        assertTrue(fastPath.indexOf("submitOwnedMediaSample(") < fastPath.indexOf("colorExecutor.execute"))
        assertTrue(fastPath.contains("discard ="))
        assertTrue(fastPath.contains("finally {"))
        assertTrue(fastPath.contains("sample.recycle()"))
    }

    @Test
    fun `binder palette worker releases sampled bitmap on stale or failing extraction`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/island/IslandExpandedAmbientFlowTheme.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val cover = source.substringAfter("fun IslandExpandedMediaAmbientFlowHooker.scheduleCoverColors(")
            .substringBefore("fun IslandExpandedMediaAmbientFlowHooker.onIslandAlbumIconUpdated(")

        assertTrue(cover.contains("submitOwnedMediaSample("))
        assertTrue(cover.indexOf("submitOwnedMediaSample(") < cover.indexOf("colorExecutor.execute"))
        assertTrue(cover.contains("return@execute"))
        assertTrue(cover.contains("finally {"))
        assertTrue(cover.contains("sample.recycle()"))
        assertTrue(cover.contains("discard ="))
    }

    @Test
    fun `custom-flow worker frees sample while keeping copied texture result`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/mediacard/island/IslandExpandedAmbientFlowTheme.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val custom = source.substringAfter("fun IslandExpandedMediaAmbientFlowHooker.scheduleCustomFlowColors(")
            .substringBefore("fun IslandExpandedMediaAmbientFlowHooker.removeCustomFlow(")

        assertTrue(custom.contains("submitOwnedMediaSample("))
        assertTrue(custom.indexOf("submitOwnedMediaSample(") < custom.indexOf("colorExecutor.execute"))
        assertTrue(custom.contains("MediaFlowArtwork.prepare(sample, blur = false)"))
        assertTrue(custom.contains("finally {"))
        assertTrue(custom.contains("sample.recycle()"))
        assertTrue(custom.contains("discard ="))
    }
}

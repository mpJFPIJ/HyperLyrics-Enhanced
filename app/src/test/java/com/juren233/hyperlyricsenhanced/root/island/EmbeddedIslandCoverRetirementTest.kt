package com.juren233.hyperlyricsenhanced.root.island

import com.juren233.hyperlyricsenhanced.root.utils.RuntimeResourceCleanup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmbeddedIslandCoverRetirementTest {
    @Test
    fun `broken native detach does not bypass other covers visibility or timer`() {
        val attempted = mutableListOf<String>()
        val retirement = RuntimeResourceCleanup()
        retirement.attempt("small cover") { attempted += "small"; error("native removeView") }
        retirement.attempt("big background") { attempted += "big" }
        retirement.attempt("original visibility") { attempted += "visibility" }
        retirement.attempt("buffering grace timer") { attempted += "timer" }

        assertEquals(listOf("small", "big", "visibility", "timer"), attempted)
        assertNotNull(retirement.failureOrNull())
    }

    @Test
    fun `failing owner preserves its retry record while successful owner retires`() {
        val owners = mutableMapOf("failed" to true, "released" to true)
        val retirement = RuntimeResourceCleanup()
        owners.keys.toList().forEach { owner ->
            retirement.attempt(owner) {
                if (owner == "failed") error("recycle refused")
                owners.remove(owner)
            }
        }

        assertEquals(mapOf("failed" to true), owners)
        assertNotNull(retirement.failureOrNull())
    }

    @Test
    fun `source keeps detach before recycle and only removes successful records`() {
        val relative = "src/main/java/com/juren233/hyperlyricsenhanced/root/island/EmbeddedIslandAlbumCoverController.kt"
        val source = listOf(File(relative), File("app/$relative")).first { it.isFile }.readText()
        val small = source.substringAfter("private fun retireSmallState(")
            .substringBefore("private fun retireBigState(")
        val big = source.substringAfter("private fun retireBigState(")
            .substringBefore("private fun applySmall(")
        val transfer = source.substringAfter("private fun retireBeforeArtworkTransfer(")
            .substringBefore("private fun applySmall(")
        val applySmall = source.substringAfter("private fun applySmall(")
            .substringBefore("private fun applyBig(")
        val applyBig = source.substringAfter("private fun applyBig(")
            .substringBefore("private fun monitorBackgroundOwnership(")
        val restore = source.substringAfter("fun restoreForSource(source: ImageView) {")
            .substringBefore("fun cleanup() {")
        val cleanup = source.substringAfter("fun cleanup() {")
            .substringBefore("private fun retireSmallState(")
        val selected = source.substringAfter("private fun releaseMatchingCoverStates(")
            .substringBefore("private fun retireSmallState(")
        val switch = source.substringAfter("private fun removeOtherStatesForSource(")
            .substringBefore("private fun findViewByNames(")

        assertTrue(small.contains("frame.removeView(cover)"))
        assertTrue(small.contains("cover.parent"))
        assertTrue(small.indexOf("frame.removeView(cover)") < small.indexOf("cover.release()"))
        assertTrue(small.indexOf("cover.release()") < small.indexOf("smallStates.remove(frame)"))
        assertTrue(big.contains("target.background = state.originalBackground"))
        assertTrue(big.contains("state.retirementPending = true"))
        assertTrue(big.indexOf("target.background = state.originalBackground") < big.indexOf("state.cover.release()"))
        assertTrue(big.indexOf("state.cover.release()") < big.indexOf("bigStates.remove(target)"))
        assertTrue(transfer.contains("removeOtherStatesForSource("))
        assertTrue(transfer.contains("artwork.owned && !artwork.bitmap.isRecycled"))
        assertTrue(transfer.contains("artwork.bitmap.recycle()"))
        assertTrue(applySmall.contains("retireBeforeArtworkTransfer("))
        assertTrue(applySmall.contains("retireSmallState(frame, stale)"))
        assertTrue(!applySmall.contains("previous?.coverRef?.get()?.release()"))
        assertTrue(applyBig.contains("retireBeforeArtworkTransfer("))
        assertTrue(applyBig.contains("bigStates[target]?.takeIf { it.retirementPending }"))
        assertTrue(applyBig.contains("retireBigState(target, retiring)"))
        assertTrue(restore.contains("retirement.attempt("))
        assertTrue(restore.contains("retirement.throwIfFailed()"))
        assertTrue(cleanup.contains("retirement.attempt("))
        assertTrue(cleanup.contains("restoreSourceVisibilityIfUnowned(view)"))
        assertTrue(cleanup.contains("hasCoverForSource(source)"))
        assertTrue(cleanup.contains("retirement.throwIfFailed()"))
        assertTrue(selected.contains("val bigOwners ="))
        assertTrue(selected.contains("smallOwners.forEach"))
        assertTrue(selected.indexOf("val bigOwners =") < selected.indexOf("smallOwners.forEach"))
        assertTrue(switch.contains("releaseMatchingCoverStates("))
        assertTrue(switch.contains("retirement.throwIfFailed()"))
    }
}

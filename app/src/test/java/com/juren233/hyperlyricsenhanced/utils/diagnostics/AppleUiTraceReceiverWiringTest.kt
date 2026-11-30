package com.juren233.hyperlyricsenhanced.utils.diagnostics

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Source wiring guard only; Android broadcast identity is device-verified at A–K. */
class AppleUiTraceReceiverWiringTest {
    private fun source(relative: String): String = listOf(
        File("app/src/main/$relative"),
        File("src/main/$relative"),
    ).first(File::isFile).readText()

    @Test fun rootlessReceiverRequiresDebugApi34AuthenticatedUidAndCanonicalPayload() {
        val receiver = source(
            "java/com/juren233/hyperlyricsenhanced/utils/diagnostics/AppleUiTraceReceiver.kt",
        )
        val debug = receiver.indexOf("if (!BuildConfig.DEBUG || Build.VERSION.SDK_INT < 34")
        val action = receiver.indexOf("intent.action != AppleUiTraceTransportPolicy.ACTION")
        val identity = receiver.indexOf("appleDirectSenderIdentity(")
        val exactUid = receiver.indexOf(
            "sender.decision != AppleDirectIdentityPolicy.Decision.AUTHENTICATED",
        )
        val canonical = receiver.indexOf("AppleUiTraceTransportPolicy.accept(")
        val log = receiver.indexOf("LogManager.i(\"AppleUiTrace\",")
        assertTrue(debug >= 0 && debug < action)
        assertTrue(action < identity && identity < exactUid)
        assertTrue(exactUid < canonical && canonical < log)
        // Do not replace exact AUTHENTICATED with the generic .accepted,
        // which also admits LEGACY_UNKNOWN_IDENTITY in other IPC paths.
        val afterIdentity = receiver.substring(identity, canonical)
        assertTrue(!afterIdentity.contains(".accepted"))
    }

    @Test fun exportedReceiverRetainsExactPackageVisibilityAndSenderIdentityOptIn() {
        val manifest = source("AndroidManifest.xml")
        assertTrue(manifest.contains("<package android:name=\"com.apple.android.music\" />"))
        val receiver = manifest.substringAfter(
            "android:name=\".utils.diagnostics.AppleUiTraceReceiver\"",
        ).substringBefore("</receiver>")
        assertTrue(receiver.contains("android:exported=\"true\""))
        assertTrue(receiver.contains(
            "com.juren233.hyperlyricsenhanced.applemusic.UI_TRACE",
        ))
        val sender = source(
            "java/com/juren233/hyperlyricsenhanced/common/bridge/AppleDirectBroadcastIdentity.kt",
        )
        assertTrue(sender.contains("setShareIdentityEnabled(true)"))
        assertTrue(sender.contains("if (Build.VERSION.SDK_INT >= 34)"))
    }
}

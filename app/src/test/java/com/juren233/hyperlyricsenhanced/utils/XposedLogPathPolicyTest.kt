package com.juren233.hyperlyricsenhanced.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XposedLogPathPolicyTest {
    private val root = "/data/adb/lspd/log"

    @Test
    fun `accepts only ordinary module log files inside the known root`() {
        assertEquals(
            "$root/modules.log",
            XposedLogPathPolicy.verifiedFile("$root/modules.log", root),
        )
        assertEquals(
            "$root/archive 2026/modules_02.log",
            XposedLogPathPolicy.verifiedFile("$root/archive 2026/modules_02.log", root),
        )
    }

    @Test
    fun `rejects banners unrelated paths and path traversal`() {
        listOf(
            "su: Permission denied",
            "/etc/shadow",
            "/data/adb/lspd/log-copy/modules.log",
            "$root/../other/modules.log",
            "$root/archive/./modules.log",
            "$root//modules.log",
            "$root/other.log",
            "$root/modules.log.bak",
            "$root/subdirectory/modules-not-a-log",
        ).forEach { value ->
            assertNull(value, XposedLogPathPolicy.verifiedFile(value, root))
        }
    }

    @Test
    fun `refuses embedded control characters and relative files`() {
        assertNull(XposedLogPathPolicy.verifiedFile("modules.log", root))
        assertNull(XposedLogPathPolicy.verifiedFile("$root/modules.log\r", root))
        assertNull(XposedLogPathPolicy.verifiedFile("$root/modules.log\u0000", root))
    }
}

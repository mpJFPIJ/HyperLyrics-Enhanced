package com.juren233.hyperlyricsenhanced.online.source.qm

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class QmResponseLimitTest {
    private fun response(text: String): Response = Response.Builder()
        .request(Request.Builder().url("https://u.y.qq.com/cgi-bin/musicu.fcg").build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(text.toResponseBody())
        .build()

    @Test
    fun `small response survives buffer cap before Retrofit deserialization`() {
        val bounded = QmResponseLimit.limit(response("OK"), 2)
        assertEquals("OK", bounded.body?.string())
    }

    @Test
    fun `large response is rejected before Retrofit deserialization`() {
        assertThrows(IOException::class.java) {
            QmResponseLimit.limit(response("oversized"), 2)
        }
    }
}

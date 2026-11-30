package com.juren233.hyperlyricsenhanced.online.source.qm

import com.juren233.hyperlyricsenhanced.online.OnlineBytePayloadLimit
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** Limit the decoded HTTP body before Retrofit builds a possibly large typed QQ response. */
internal object QmResponseLimit {
    private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024

    fun limit(response: Response, maxBytes: Int = MAX_RESPONSE_BYTES): Response {
        val originalBody = response.body ?: return response
        val bytes = originalBody.byteStream().use {
            OnlineBytePayloadLimit.read(it, maxBytes)
        }
        return response.newBuilder()
            .body(bytes.toResponseBody(originalBody.contentType()))
            .build()
    }
}

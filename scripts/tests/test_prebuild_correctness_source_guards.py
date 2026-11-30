"""Offline invariants for high-risk native/service code, not a replacement for JVM tests."""

import pathlib
import re
import unittest


ROOT = pathlib.Path(__file__).resolve().parents[2]


def source(relative: str) -> str:
    return (ROOT / relative).read_text(encoding="utf-8")


class PrebuildCorrectnessSourceGuards(unittest.TestCase):
    def test_no_clock_painter_requires_single_native_active_source(self):
        code = source("app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleNativeTranslationHighlight.kt")
        no_clock = code.split("// If the player clock is unavailable,", 1)[1].split("\n    }", 1)[0]
        self.assertRegex(no_clock, r"nativeActive\?\.singleOrNull\(\)")

    def test_exact_lrc_annotation_reserved_before_fuzzy_alignment(self):
        code = source("app/src/main/java/com/juren233/hyperlyricsenhanced/online/utils/LyricParsers.kt")
        merge = code.split("fun lyricsMerge(", 1)[1].split("MAX_ALIGNMENT_OFFSET_MS", 1)[0]
        self.assertIn("exactMatches", merge)
        self.assertIn("sortedTransLines[candidate].start == original.start", merge)
        self.assertIn("fuzzyPairs", code)
        self.assertIn("PriorityQueue", code)
        self.assertIn("TreeSet", code)
        self.assertNotIn("originalLines.indices.flatMap", code)

    def test_ticker_reads_current_lines_and_stops_on_null(self):
        code = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/scheduler/LyricScheduler.kt")
        ticker = code.split("private fun launchLyricScheduler", 1)[1].split("private fun launchProgressScheduler", 1)[0]
        self.assertIn("currentLyricLines ?: break", ticker)
        self.assertNotIn("launchLyricScheduler(lines)", code)

    def test_service_fetch_publishes_on_main_with_latest_song_state(self):
        sink = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricSink.kt")
        self.assertIn("scope.launch {", sink)
        self.assertNotIn("scope.launch(Dispatchers.Default)", sink)
        self.assertNotIn("scope.launch(Dispatchers.IO)", sink)
        self.assertIn("withContext(Dispatchers.IO) { source.getLyrics(data) }", sink)
        self.assertIn("val latest = currentSyncData", sink)
        self.assertIn("lyricScheduler.updateSyncData(latest)", sink)
        self.assertIn("notificationPresenter.dispatchLyricContent(noLyricText, latest, false)", sink)
        self.assertIn("withContext(Dispatchers.Default) { AlbumImageHelper.extractColors(data.albumBitmap) }", sink)

    def test_first_media_snapshot_and_new_song_notice_replay_to_late_subscriber(self):
        metadata = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MetadataSource.kt")
        flow_definitions = metadata.split("val lyricUpdateFlow =", 1)[1].split("private val mediaCallback", 1)[0]
        self.assertEqual(2, flow_definitions.count("MutableSharedFlow<"))
        self.assertEqual(2, flow_definitions.count("replay = 1"))

    def test_raw_lyric_input_uses_lossless_fields_not_hashcode(self):
        sink = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricSink.kt")
        policy = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricFetchPolicy.kt")
        self.assertIn("AppLyricFetchPolicy.inputKey(", sink)
        self.assertIn("cachedRawInput", sink)
        self.assertIn("activeFetchRawInput", sink)
        self.assertNotIn("currentRawLyric?.hashCode()", sink)
        self.assertIn("data class AppLyricRawInputKey", policy)
        self.assertIn("LYRIC_SOURCE_AUTO", policy)

    def test_ai_metadata_and_malformed_utf16_use_unambiguous_identity_serialization(self):
        ai = source("app/src/main/java/com/juren233/hyperlyricsenhanced/root/aitrans/AITranslationKey.kt")
        catalog = source("app/src/main/java/com/juren233/hyperlyricsenhanced/root/aitrans/AiCachedSongCatalog.kt")
        self.assertIn("appendSongIdentity(", ai)
        self.assertIn("appendSongIdentity(", catalog)
        self.assertIn("containsUnpairedSurrogate", ai)
        self.assertIn("lyric-rows=utf16-codeunits-v3", ai)

    def test_same_song_content_refresh_preserves_fresh_lyric_source_clock(self):
        timeline = source("app/src/main/java/com/juren233/hyperlyricsenhanced/root/timeline/LocalTimelineDriver.kt")
        apply = timeline.split("private fun applyContent(", 1)[1].split("private fun applyTitleFallback(", 1)[0]
        self.assertIn("if (!sameTrack) resetSourceClock()", apply)

    def test_kuwo_header_and_plain_translation_attaches_to_following_original(self):
        kuwo = source("app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/kuwo/KuwoSource.kt")
        self.assertIn("raw.lineSequence().any", kuwo)
        self.assertIn("pendingPlainTranslation", kuwo)
        self.assertIn("val normalized = raw.trimStart()", kuwo)
        self.assertIn("val match = timestamp.find(normalized)", kuwo)

    def test_online_empty_result_has_bounded_in_song_retry(self):
        sink = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricSink.kt")
        policy = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricFetchPolicy.kt")
        self.assertIn("AppLyricFetchPolicy.onlineRetryDelayMs", sink)
        self.assertIn("delay(retryDelay)", sink)
        self.assertIn("fun onlineRetryDelayMs(", policy)

    def test_native_inline_softwrap_rejects_overlapping_trailing_peer_and_restores_opacity(self):
        native = source("app/src/main/java/io/github/proify/lyricon/amprovider/xposed/lyrics/AppleLineWidePronunciationRow.kt")
        inline = native.split("val softWrapRows =", 1)[1].split("// Compute native TextView.Layout topology", 1)[0]
        self.assertIn("wrappedSourceCellsIsolated", inline)
        compatibility = native.split("if (geometryPending && hasCompatibleExistingRows)", 1)[1].split("return true", 1)[0]
        self.assertIn("reading.nativeWordOpacityAligned = nativeWordOpacityAligned", compatibility)
        self.assertIn("expected.isEmpty()", native)

    def test_controller_switch_with_missing_metadata_retires_prior_song(self):
        metadata = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MetadataSource.kt")
        self.assertIn("fun retireMissingSelectedController", metadata)
        self.assertIn("if (!syncToGlobalData(playingController)) retireMissingSelectedController()", metadata)
        self.assertIn("hasTrackedMediaStateChanged(preferredController)", metadata)

    def test_new_song_clears_all_artwork_variants_not_just_main_bitmap(self):
        dynamic = source("app/src/main/java/com/juren233/hyperlyricsenhanced/lyric/DynamicLyricData.kt")
        metadata = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/MetadataSource.kt")
        sink = source("app/src/main/java/com/juren233/hyperlyricsenhanced/service/source/AppLyricSink.kt")
        self.assertIn("fun clearBitmaps()", dynamic)
        self.assertIn("DynamicLyricData.clearBitmaps()", metadata)
        self.assertIn("DynamicLyricData.clearBitmaps()", sink)

    def test_both_system_ui_marquees_gate_posted_callback_by_binding_generation(self):
        for relative in (
            "app/src/main/java/com/juren233/hyperlyricsenhanced/lyric/view/line/LyricLineView.kt",
            "app/src/main/java/com/juren233/hyperlyricsenhanced/lyric/view/line/SpaceGateLyricLineView.kt",
        ):
            with self.subTest(relative=relative):
                view = source(relative)
                self.assertIn("MarqueeStartPolicy.canDispatchQueuedStart(", view)
                self.assertIn("marqueeStartGeneration", view)
                self.assertIn("queuedModel", view)
                self.assertIn("marqueeStartPending", view)
                self.assertIn("revokePendingMarqueeStart()", view)

    def test_online_diagnostics_do_not_export_song_titles_artists_or_album_names(self):
        targeter = source("app/src/main/java/com/juren233/hyperlyricsenhanced/online/OnlineLyricTargeterPolicy.kt")
        fallback = source("app/src/main/java/com/juren233/hyperlyricsenhanced/root/source/LyriconSourceFallback.kt")
        self.assertNotIn('本地=\"$cleanLocalAlbum\"', targeter)
        self.assertNotIn('候选=\"$remoteAlbum\"', targeter)
        for raw in ('${baseSong.name}', '${baseSong.artist}', '${currentAppleSong?.name}', '${currentThirdPartySong?.name}'):
            self.assertNotIn(raw, fallback)
        root = source("app/src/main/java/com/juren233/hyperlyricsenhanced/root/source/LyriconSource.kt")
        for raw in ('${song?.name}', '${song?.artist}', '${currentAppleSong?.name}'):
            self.assertNotIn(raw, root)

    def test_lunabeat_manifest_etag_requires_durable_index(self):
        repo = source("app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/lunabeat/LunaBeatTtmlRepository.kt")
        self.assertIn("loadCachedIndex(context)?.revision == manifest.revision", repo)
        self.assertIn("if (writeAtomically(indexFile(context), indexBytes))", repo)
        self.assertIn("private fun writeAtomically(target: File, bytes: ByteArray): Boolean", repo)
        self.assertIn("LunaBeatEtagPolicy.canRevalidate(", repo)
        self.assertIn("KEY_ETAG_INDEX_REVISION", repo)

    def test_netease_response_streams_into_bounded_reader(self):
        api = source("app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/ne/NeApi.kt")
        client = source("app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/ne/NeSource.kt")
        self.assertIn("import retrofit2.http.Streaming", api)
        self.assertIn("@Streaming", api)
        self.assertIn("OnlineBytePayloadLimit.read(it, MAX_ENCRYPTED_RESPONSE_BYTES)", client)

    def test_rejected_netease_session_erases_persisted_cookies_before_next_init(self):
        source_text = source("app/src/main/java/com/juren233/hyperlyricsenhanced/online/source/ne/NeSource.kt")
        self.assertIn("NeSessionInvalidationPolicy.isSessionRejected(decrypted)", source_text)
        self.assertIn("initMutex.withLock", source_text)
        self.assertIn("remove(KEY_COOKIES)", source_text)
        self.assertIn("remove(KEY_USER_ID)", source_text)
        self.assertIn("cookieMap.toMap() == sentCookies", source_text)
        self.assertIn("jsonObject[\"code\"]", source_text)


if __name__ == "__main__":
    unittest.main()

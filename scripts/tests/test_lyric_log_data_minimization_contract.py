"""Keep personal lyric/song text out of persistable diagnostic messages."""

import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2] / "app/src/main/java/com/juren233/hyperlyricsenhanced"


class LyricLogDataMinimizationTest(unittest.TestCase):
    def assert_private_log_fields_absent(self, path, forbidden):
        source = (ROOT / path).read_text(encoding="utf-8-sig")
        for snippet in forbidden:
            with self.subTest(path=path, snippet=snippet):
                self.assertFalse(snippet in source, f"{path}: unsafe field {snippet}")

    def test_notification_and_aod_logs_do_not_persist_song_or_lyrics(self):
        self.assert_private_log_fields_absent("service/NotificationPresenter.kt", (
            "islandLeft=$finalIslandLeft", "islandRight=$finalIslandRight",
            "songInfo=$songInfo", "title=$title, artist=$artist",
            "song=$songInfo",
        ))

    def test_ai_translation_logs_do_not_persist_track_title(self):
        self.assert_private_log_fields_absent("root/aitrans/AITranslator.kt", (
            "${song.name}",
        ))

    def test_lrc_cache_logs_do_not_persist_title_artist_filename(self):
        self.assert_private_log_fields_absent("online/LrcCacheManager.kt", (
            "正在查找缓存: $fileName", "缓存未命中: $fileName",
            "缓存保存失败: $fileName", "${file.name}",
            "正在保存缓存: $fileName", "跳过过大的歌词缓存: $fileName",
        ))

    def test_lyric_provider_diagnostics_do_not_persist_song_metadata(self):
        self.assert_private_log_fields_absent("lyric/LyricProviderImpl.kt", (
            "${params.title}", "${params.artist}", "${params.album}",
        ))

    def test_search_logs_do_not_persist_queries_or_server_error_text(self):
        self.assert_private_log_fields_absent("online/OnlineLyricTargeter.kt", (
            "关键词=\"$keyword\"", "关键词=\"$variantKeyword\"",
            "关键词=\"$fallbackKeyword\"", "${bestSong?.title}",
            "${bestSong?.artist}", "${metadata.title}", "${metadata.artist}",
            "原始专辑=\"$album\"", "归一化=\"$cleanLocalAlbum\"",
            "${e.message}",
        ))

    def test_root_lyric_and_ai_queue_logs_do_not_persist_song_titles(self):
        self.assert_private_log_fields_absent("root/source/RootLyricSink.kt", (
            "${song.name}", "title=${MediaCardDiagnosticLogger.sanitize(title)}",
            "artist=${MediaCardDiagnosticLogger.sanitize(artist)}",
        ))
        self.assert_private_log_fields_absent("root/aitrans/AITranslationScheduler.kt", (
            "${song.name}", "${job.songName}", "${dropped.songName}",
            "${key.contentId}",
        ))
        self.assert_private_log_fields_absent("root/source/LyricInfoSource.kt", (
            "song=${track.title}", "${diagnosis.songName}", "${diagnosis.artist}",
            "${diagnosis.songId}", "diagnosis.lyricPreview.joinToString",
        ))

    def test_media_card_debug_snapshot_and_bridge_logs_do_not_store_track_identity(self):
        self.assert_private_log_fields_absent("root/utils/MediaCardDiagnosticLogger.kt", (
            "sanitize(song?.id)", "sanitize(song?.name)",
        ))
        self.assert_private_log_fields_absent("root/LyriconDataBridge.kt", (
            "${song?.name}", "${song.name}",
            "incomingId=${MediaCardDiagnosticLogger.sanitize(song?.id)}",
            "incomingTitle=${MediaCardDiagnosticLogger.sanitize(song?.name)}",
            "oldSongId=${MediaCardDiagnosticLogger.sanitize(currentSong?.id)}",
        ))
        self.assert_private_log_fields_absent("root/source/LyriconSource.kt", (
            "directTitle=${MediaCardDiagnosticLogger.sanitize(currentAppleSong?.name)}",
            "incomingId=${MediaCardDiagnosticLogger.sanitize(localSong?.id)}",
            "incomingTitle=${MediaCardDiagnosticLogger.sanitize(localSong?.name)}",
            "publishedId=${MediaCardDiagnosticLogger.sanitize(localSong?.id)}",
        ))


if __name__ == "__main__":
    unittest.main()

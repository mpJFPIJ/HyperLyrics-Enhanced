"""Source-only contract: exported hook debug logs must not contain song text.

Unlike a runtime JVM test, this checks concrete interpolation patterns in the
two identified logging producers. It does not prove the resulting APK works.
"""

from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]
COORDINATOR = ROOT / (
    "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/metadata/"
    "ApplePlaybackMetadataCoordinator.kt"
)
CATALOG = ROOT / (
    "app/src/main/java/io/github/proify/lyricon/amprovider/xposed/"
    "AppleInternalCatalogResolve.kt"
)


class AppleProviderMetadataLogPrivacyTest(unittest.TestCase):
    def assert_no_raw_interpolation(self, relative_path: str, forbidden: tuple[str, ...]):
        source = (ROOT / "app/src/main/java/io/github/proify/lyricon/amprovider/xposed" / relative_path).read_text(encoding="utf-8")
        for pattern in forbidden:
            with self.subTest(file=relative_path, interpolation=pattern):
                self.assertFalse(pattern in source, f"raw diagnostic interpolation: {relative_path}: {pattern}")

    def test_current_and_noncurrent_metadata_messages_do_not_include_raw_titles(self):
        source = COORDINATOR.read_text(encoding="utf-8")
        self.assertNotIn("标题=${publishedMetadata.title}", source)
        self.assertNotIn("标题=${metadata.title}", source)
        self.assertIn("titlePresent=", source)

    def test_debug_identity_detail_does_not_include_original_song_fields(self):
        source = COORDINATOR.read_text(encoding="utf-8")
        for raw in (
            "title=${publishedMetadata.title}",
            "artist=${publishedMetadata.artist}",
            "baseTitle=${metadata.title}",
            "baseArtist=${metadata.artist}",
            "title=${metadata.title}, artist=${metadata.artist}",
            "resolved=${alias?.title}/${alias?.artist}/${alias?.album}",
        ):
            with self.subTest(raw=raw):
                self.assertNotIn(raw, source)
        self.assertIn("aliasFound=", source)

    def test_original_metadata_lookup_messages_omit_song_title_and_artist(self):
        source = COORDINATOR.read_text(encoding="utf-8")
        self.assertNotIn('"artist=${metadata.artist}, reason=$reason"', source)
        self.assertIn("artistPresent=", source)

    def test_catalog_empty_identity_retry_does_not_print_song_title_or_artist(self):
        source = CATALOG.read_text(encoding="utf-8")
        self.assertNotIn('"title=${metadata.title}, artist=${metadata.artist}"', source)
        self.assertIn("titlePresent=", source)

    def test_catalog_results_and_candidates_do_not_log_raw_alias_names(self):
        self.assert_no_raw_interpolation("AppleInternalCatalogBatching.kt", (
            "value=${alias?.title}/${alias?.artist}/${alias?.album}",
            "value=${alias?.title}/${alias?.artist}",
            "selected=${originalAlias?.title}/${originalAlias?.artist}",
        ))
        self.assert_no_raw_interpolation("AppleInternalCatalogQuery.kt", (
            "value=${song?.alias?.title}/${song?.alias?.artist}",
        ))

    def test_catalog_relationship_diagnostic_does_not_log_artist_names(self):
        self.assert_no_raw_interpolation("AppleInternalCatalogReflection.kt", (
            "attributes=$attributeArtist, relationship=$artist",
        ))

    def test_queue_binding_diagnostic_does_not_log_raw_or_replaced_text(self):
        self.assert_no_raw_interpolation("metadata/AppleQueueMetadataHooks.kt", (
            "rawTitle=$rawTitle, rawSubtitle=$rawSubtitle",
            "alias=${alias?.title}/${alias?.artist}/${alias?.album}",
            "finalTitle=$finalTitle, finalSubtitle=$finalSubtitle",
        ))

    def test_media3_metadata_diagnostics_do_not_contain_raw_title_or_artist(self):
        self.assert_no_raw_interpolation("metadata/AppleMedia3MetadataCoordinator.kt", (
            "title=$title, artist=$artist",
            "alias=${alias?.title}/${alias?.artist}/${alias?.album}",
        ))

    def test_data_binding_messages_do_not_log_resolved_alias_or_subtitle(self):
        self.assert_no_raw_interpolation("metadata/AppleInAppMetadataApplier.kt", (
            "title=${alias.title}, artist=${alias.artist}, album=${alias.album}",
            "alias=${alias.title}/${alias.artist}/${alias.album}",
            "title=$title, subtitle=$subtitle",
        ))

    def test_visible_view_diagnostics_do_not_export_visible_text_or_alias(self):
        self.assert_no_raw_interpolation("diagnostics/AppleVisibleMetadataDiagnostics.kt", (
            "alias=${alias?.title}/${alias?.artist}",
            "text=${text.take(120)}",
        ))

    def test_action_sheet_diagnostics_omit_current_and_overridden_text(self):
        self.assert_no_raw_interpolation("metadata/AppleActionSheetMetadataHooks.kt", (
            "raw=$rawTitle, bound=$boundText",
            "alias=${alias?.title}/${alias?.artist}/${alias?.album}",
            "alias=${alias.title}/${alias.artist}/${alias.album}",
        ))

    def test_listen_now_binding_diagnostics_omit_built_and_effective_names(self):
        self.assert_no_raw_interpolation("metadata/AppleListenNowHooks.kt", (
            "buildAlias=${buildState?.builtAlias?.title}/",
            "${buildState?.builtAlias?.artist}, ",
            "effective=${alias.title}/${alias.artist}/${alias.album}",
        ))

    def test_data_binding_refresh_diagnostics_omit_default_and_alias_text(self):
        self.assert_no_raw_interpolation("metadata/AppleDataBindingMetadataHooks.kt", (
            "alias=${alias?.title}/${alias?.artist}/${alias?.album}",
            "values=${defaultValues?.title}/${defaultValues?.subtitle}",
        ))

    def test_collection_diagnostics_omit_entity_names_and_rendered_ui_text(self):
        self.assert_no_raw_interpolation("metadata/AppleCollectionSurfaceHooks.kt", (
            "alias=${alias.title}/${alias.artist}",
            "entity=$entityName/$entityArtist",
            "effective=${alias?.title}/${alias?.artist}/${alias?.album}",
            "texts=${root?.let(dataBindingHooks::renderedTexts)}",
        ))

    def test_artist_and_library_diagnostics_omit_effective_alias(self):
        self.assert_no_raw_interpolation("metadata/AppleArtistSurfaceHooks.kt", (
            "effective=${alias?.title}/${alias?.artist}/${alias?.album}",
        ))
        self.assert_no_raw_interpolation("metadata/AppleLibrarySurfaceCompose.kt", (
            "alias=${alias?.title}/${alias?.artist}/${alias?.album}",
        ))

    def test_media_api_diagnostics_omit_effective_alias(self):
        self.assert_no_raw_interpolation("metadata/AppleMediaApiMetadataCoordinator.kt", (
            "effective=${alias?.title}/${alias?.artist}/${alias?.album}",
        ))

    def test_resolution_and_artist_propagation_diagnostics_omit_names(self):
        self.assert_no_raw_interpolation("metadata/AppleInAppMetadataResolutionCoordinator.kt", (
            "resolved=${alias.title}/${alias.artist}/${alias.album}",
            "account=${account.title}/${account.artist}",
            "candidate=${alias.title}/${alias.artist}",
            "resolved=${alias?.title}/${alias?.artist}/${alias?.album}",
        ))
        self.assert_no_raw_interpolation("metadata/AppleMetadataOverrideApplicationCoordinator.kt", (
            "artist=${alias.artist}",
        ))

    def test_framework_session_override_log_omits_alias_names(self):
        self.assert_no_raw_interpolation("hooks/AppleFrameworkMetadataHooks.kt", (
            "title=${alias.title}, artist=${alias.artist}",
        ))

    def test_metadata_flow_emitter_never_replays_plain_song_text(self):
        source = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/utils/AppleMetadataFlowDiagnostics.kt").read_text(encoding="utf-8")
        self.assertFalse(".replace('\\n', ' ').replace('\\r', ' ').take(64)" in source,
                         "Metadata-flow emitter cannot output private text, even truncated")
        self.assertIn("p=0,l=", source)

    def test_flow_diagnostic_preserves_equal_length_identity_with_ephemeral_key(self):
        source = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/utils/AppleMetadataFlowDiagnostics.kt").read_text(encoding="utf-8")
        self.assertTrue("SecureRandom" in source and "HmacSHA256" in source,
                        "Equal-length tracks must remain distinguishable with a private process key")
        self.assertIn("Base64.getUrlEncoder()", source)
        self.assertIn("original[index].code", source)
        self.assertIn("ThreadLocal.withInitial", source)
        self.assertIn('"QM", "NE", "KUWO", "KUGOU", "LB"', source)
        island = (ROOT / "app/src/main/java/com/juren233/hyperlyricsenhanced/root/island/IslandSlotContentAssembler.kt").read_text(encoding="utf-8")
        self.assertIn("AppleMetadataFlowDiagnostics.id(LyriconDataBridge.currentSong?.id)", island)

    def test_shared_data_binding_snapshot_never_serializes_textview_content(self):
        self.assert_no_raw_interpolation("metadata/AppleDataBindingResolution.kt", (
            "dataBindingRenderedTexts(root).joinToString(prefix = \"[\", postfix = \"]\")",
            "rendered=$renderedTexts",
        ))
        self.assert_no_raw_interpolation("metadata/AppleDataBindingMetadataHooks.kt", (
            "values=${values?.title}/${values?.subtitle}",
        ))

    def test_remaining_ui_and_catalog_path_details_omit_song_strings(self):
        self.assert_no_raw_interpolation("metadata/AppleArtistSurfaceHooks.kt", (
            "modelTitle=${reflectiveField(model, titleField)}",
            "modelSubtitle=${reflectiveField(model, subtitleField)}",
            "modelCaption=${reflectiveField(model, captionField)}",
            "modelTitle=${reflectiveField(model, headerTitleField)}",
            "texts=${root?.let(dataBindingHooks::renderedTexts)}",
            "attributeName=${host.mediaApiAttribute(attributes, AppleMediaApiTextAttribute.NAME)}",
        ))
        self.assert_no_raw_interpolation("metadata/AppleActionSheetMetadataHooks.kt", (
            "type=$contentType, field=$field, raw=$rawTitle",
        ))
        self.assert_no_raw_interpolation("metadata/AppleInAppMetadataResolutionCoordinator.kt", (
            "title=${account?.title}, artist=${account?.artist}",
            "title=${account.title}, artist=${account.artist}",
        ))
        self.assert_no_raw_interpolation("metadata/AppleMetadataOverrideApplicationCoordinator.kt", (
            "effective=${effectiveAlias.title}/${effectiveAlias.artist}/${effectiveAlias.album}",
            "title=${effectiveAlias.title}",
            "artist=${effectiveAlias.artist}",
        ))
        self.assert_no_raw_interpolation("metadata/AppleAlbumComposeMetadataHooks.kt", (
            "alias=${host.effectiveAlias(id)}",
        ))
        self.assert_no_raw_interpolation("metadata/AppleListenNowSupport.kt", (
            'title=${trace.title ?: "none"}',
        ))

    def test_native_media_session_capture_and_notification_logs_do_not_export_text(self):
        self.assert_no_raw_interpolation("hooks/AppleFrameworkMetadataHooks.kt", (
            '"title=${metadata.getString(MediaMetadata.METADATA_KEY_TITLE)}',
            '"artist=${metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)}',
            '"field=${if (title) "title" else "artist"}, value=$value',
            "expected=$originalValues",
            "after=$rewritten",
        ))

    def test_action_sheet_and_playlist_row_logs_report_counts_not_live_text(self):
        self.assert_no_raw_interpolation("metadata/AppleActionSheetMetadataHooks.kt", (
            "before=$before, target=$value",
            "after=${titleViews.map { view -> view.text?.toString().orEmpty() }}",
        ))
        self.assert_no_raw_interpolation("metadata/AppleCollectionSurfaceHooks.kt", (
            "model=$modelTitle/$modelSubtitle",
            "accountArtist=$accountArtist",
        ))

    def test_stale_listen_now_and_artist_region_logs_do_not_emit_raw_fields(self):
        self.assert_no_raw_interpolation("metadata/AppleListenNowHooks.kt", (
            "expected=${values.title}/${values.subtitle}, rendered=$renderedTexts",
        ))
        self.assert_no_raw_interpolation("metadata/AppleInAppMetadataResolutionCoordinator.kt", (
            "before=${previousAlias?.title}/${previousAlias?.artist}/",
            "after=${updatedAlias.title}/${updatedAlias.artist}/",
            "artistKeys=$regionKeys",
        ))


if __name__ == "__main__":
    unittest.main()

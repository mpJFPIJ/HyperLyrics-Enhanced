"""Synthetic E-18 sanitized mask-trace correlator regressions.

These Python cases execute offline; they do not sample an actual Android frame.
"""

import re
import io
import contextlib
import tempfile
import unittest
from pathlib import Path

from scripts.audit_apple_mask_trace import (
    MAX_NATIVE_MASK_SAMPLED, SAFE_METRICS, STAGES, assess_lines,
    comparable_cohorts_by_build, main,
)


def event(stage, sample=1, build="123", **fields):
    payload = " ".join(f"{name}={value}" for name, value in fields.items())
    return f"stage={stage} build={build} sample={sample} {payload}"


def complete_events(sample=1):
    return [
        event("linewide_host_gradient_mask", sample,
              maskGeometryComplete=0, maskLineGeometryComplete=1,
              maskEdgeInkCells=0, maskLineEdgeRows=1,
              nativeMaskEntries=3, hostFlexRows=4, maskRectCount=3),
        event("linewide_host_mask_cache_keys", sample,
              cacheKeyComplete=1, orphanTopKeys=0, orphanBottomKeys=0,
              topCacheKeys=1, bottomCacheKeys=2, flexLineKeys=4,
              probeClass=1, unpairedMaskKeys=1),
        event("linewide_host_mask_immutable", sample,
              immutableComplete=1, topEdgeMismatch=0, bottomEdgeMismatch=0,
              topStoredMasks=1, bottomStoredMasks=2, incomparableMasks=0,
              comparedTopMasks=1, comparedBottomMasks=2, liveFlexLines=4),
        event("linewide_host_mask_rect_state", sample,
              maskLayerActive=1, maskRectComplete=1, maskRectMismatch=0,
              maskRectDirty=0, maskRectTopEntries=1, maskRectBottomEntries=2,
              maskRectCleanCompared=3, maskRectEmpty=0, maskRectUnresolved=0),
        event("linewide_host_mask_composition", sample,
              compComplete=1, compTranslucentPairs=1,
              compTranslucentRects=2, compTopEntries=1, compBottomEntries=2,
              compDrawableRects=3, compOverlapPairs=1,
              compDirtyEntries=0, compMissingShaders=0, compStopAnomalies=0),
    ]


def ordinary_events(sample=1):
    events = complete_events(sample)
    events[1] = event("linewide_host_mask_cache_keys", sample,
                      cacheKeyComplete=1, orphanTopKeys=0, orphanBottomKeys=0,
                      topCacheKeys=1, bottomCacheKeys=2, flexLineKeys=4,
                      probeClass=0, unpairedMaskKeys=1)
    return events


class MaskTraceCorrelatorTest(unittest.TestCase):
    def test_offline_fields_are_emitted_by_actual_kotlin_metric_details(self):
        root = Path(__file__).resolve().parents[2]
        source = (root / "app/src/main/java/io/github/proify/lyricon/"
                  "amprovider/xposed/lyrics/AppleUiProbeSamplingPolicy.kt")
        policy = source.read_text(encoding="utf-8")
        mask_producer = (root / "app/src/main/java/io/github/proify/lyricon/"
                         "amprovider/xposed/lyrics/AppleHangulReadingForeground.kt")
        mask_source = mask_producer.read_text(encoding="utf-8")
        self.assertRegex(policy, rf"const val MAX_SAMPLED\s*=\s*{MAX_NATIVE_MASK_SAMPLED}\b")
        producer_types = (
            "AppleNativeGradientMaskMetrics",
            "AppleNativeMaskCacheKeyMetrics",
            "AppleNativeMaskImmutableGeometryMetrics",
            "AppleNativeMaskDrawRectMetrics",
            "AppleNativeMaskLayerCompositionMetrics",
        )
        for stage, data_class in zip(STAGES, producer_types):
            marker = f"internal data class {data_class}("
            self.assertIn(marker, policy, stage)
            source_block = policy.split(marker, 1)[1].split("\n}\n", 1)[0]
            details_marker = "fun details(): String ="
            self.assertIn(details_marker, source_block, stage)
            detail_expression = source_block.split(details_marker, 1)[1]
            # Only actual quoted fragments of the emitted Kotlin message
            # count. A comment mentioning `someField=` must never satisfy
            # this cross-language producer contract.
            string_literals = re.findall(r'"([^"\\]*(?:\\.[^"\\]*)*)"',
                                         detail_expression)
            self.assertTrue(string_literals, stage)
            output_fields = set(re.findall(
                r"(?<![A-Za-z_])([A-Za-z_]+)=", " ".join(string_literals),
            ))
            expected_fields = set(SAFE_METRICS[stage])
            if stage == "linewide_host_mask_cache_keys":
                # The ordinary/wrapped class is chosen by the host callback,
                # not the pure cache-key metric type. Audit its real emission.
                expected_fields.remove("probeClass")
                emitted = mask_source.split('"linewide_host_mask_cache_keys"', 1)[1]
                emitted = emitted.split("// The E-7 population snapshot", 1)[0]
                self.assertIn(').details() + " probeClass=$probeClass"', emitted)
                self.assertIn("val probeClass = if (ordinary) 0 else 1", mask_source)
            self.assertTrue(expected_fields <= output_fields,
                            (stage, expected_fields - output_fields))

    def test_both_comparable_cohorts_in_one_build_are_counted(self):
        records = assess_lines(complete_events(1) + ordinary_events(2))
        self.assertEqual({"123": (1, 1)}, comparable_cohorts_by_build(records))

    def test_comparable_cohorts_from_different_builds_do_not_form_pair(self):
        other_build = [line.replace("build=123", "build=456")
                       for line in ordinary_events(2)]
        records = assess_lines(complete_events(1) + other_build)
        self.assertEqual({"123": (0, 1), "456": (1, 0)},
                         comparable_cohorts_by_build(records))

    def test_incomplete_or_duplicated_cohort_is_not_counted(self):
        incomplete = ordinary_events(2)[:-1]
        duplicate = ordinary_events(3)
        duplicate.append(duplicate[0])
        records = assess_lines(complete_events(1) + incomplete + duplicate)
        self.assertEqual({"123": (0, 1)}, comparable_cohorts_by_build(records))

    def test_strict_cli_fails_without_same_build_pair_and_preserves_default(self):
        different_build = [line.replace("build=123", "build=456")
                           for line in ordinary_events(2)]
        with tempfile.TemporaryDirectory() as directory:
            trace = Path(directory) / "sanitized.txt"
            trace.write_text("\n".join(complete_events(1) + different_build),
                             encoding="utf-8")
            output, errors = io.StringIO(), io.StringIO()
            with contextlib.redirect_stdout(output), contextlib.redirect_stderr(errors):
                strict_code = main(["audit_apple_mask_trace.py", str(trace), "--require-both"])
            self.assertEqual(1, strict_code)
            self.assertIn("same_build_cohort_coverage_incomplete", errors.getvalue())
            self.assertIn("cohort_build=123 ordinary=0 wrapped=1 both=0", output.getvalue())
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(0, main(["audit_apple_mask_trace.py", str(trace)]))

            trace.write_text("\n".join(complete_events(1) + ordinary_events(2)),
                             encoding="utf-8")
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(0, main(["audit_apple_mask_trace.py", str(trace),
                                          "--require-both"]))


    def test_offline_fields_match_actual_kotlin_ipc_allowlist_and_stage_priority(self):
        # This detects cross-language schema drift without invoking an Android
        # class, Gradle task or local APK build.
        root = Path(__file__).resolve().parents[2]
        policy = (
            root / "app/src/main/java/com/juren233/hyperlyricsenhanced/"
            "utils/diagnostics/DiagnosticPrivacyPolicy.kt"
        ).read_text(encoding="utf-8")

        def field_list(name):
            block = re.search(
                rf"private val {re.escape(name)} = (?:setOf|listOf)\((.*?)\n    \)",
                policy, flags=re.DOTALL,
            )
            self.assertIsNotNone(block, name)
            return set(re.findall(r'"([A-Za-z_]+)"', block.group(1)))

        numeric = field_list("numericFields")
        priorities = (
            "nativeMaskFieldPriority", "nativeMaskCacheKeyFieldPriority",
            "nativeMaskImmutableFieldPriority", "nativeMaskDrawRectFieldPriority",
            "nativeMaskCompositionFieldPriority",
        )
        for stage, priority_name in zip(STAGES, priorities):
            priority = field_list(priority_name)
            self.assertLessEqual(len(priority), 12, stage)
            self.assertTrue({"build", "sample"} <= priority, stage)
            self.assertTrue(set(SAFE_METRICS[stage]) <= priority, stage)
            self.assertTrue(set(SAFE_METRICS[stage]) <= numeric, stage)

    def test_qualified_edge_and_alpha_overlap_remain_only_candidates(self):
        assessed = assess_lines(complete_events())
        self.assertEqual(1, len(assessed))
        record = assessed[0]
        self.assertTrue(record.complete)
        self.assertEqual((), record.missing)
        self.assertIn("glyph_edge_candidate", record.signals)
        self.assertIn("stored_alpha_overlap_candidate", record.signals)
        self.assertNotIn("native_clipping_proven", record.signals)

    def test_missing_stage_is_not_zero_and_cannot_be_complete(self):
        assessed = assess_lines(complete_events()[:-1])[0]
        self.assertFalse(assessed.complete)
        self.assertEqual(("linewide_host_mask_composition",), assessed.missing)
        self.assertNotIn("no_stored_alpha_candidate", assessed.signals)

    def test_incomplete_composition_does_not_qualify_positive_or_negative(self):
        events = complete_events()
        events[-1] = event("linewide_host_mask_composition",
                           compComplete=0, compTranslucentPairs=3,
                           compTranslucentRects=3)
        assessed = assess_lines(events)[0]
        self.assertFalse(assessed.complete)
        self.assertIn("unqualified_alpha_state", assessed.signals)
        self.assertNotIn("stored_alpha_overlap_candidate", assessed.signals)

    def test_completeness_flag_without_required_metric_fields_is_not_complete(self):
        events = complete_events()
        events[-1] = event("linewide_host_mask_composition",
                           compComplete=1, compTranslucentPairs=0)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unqualified_alpha_state", record.signals)
        self.assertNotIn("no_stored_alpha_candidate", record.signals)

    def test_cross_stage_cache_population_mismatch_invalidates_assessment(self):
        events = complete_events()
        events[3] = event("linewide_host_mask_rect_state",
                          maskLayerActive=1, maskRectComplete=1,
                          maskRectMismatch=0, maskRectDirty=0,
                          maskRectTopEntries=1, maskRectBottomEntries=3)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("cross_stage_cache_disagreement", record.signals)

    def test_getAllMasks_total_must_match_both_cache_populations(self):
        events = complete_events()
        events[0] = event("linewide_host_gradient_mask",
                          maskGeometryComplete=0, maskLineGeometryComplete=1,
                          maskEdgeInkCells=0, maskLineEdgeRows=1,
                          nativeMaskEntries=2)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("cross_stage_cache_disagreement", record.signals)

    def test_missing_cache_population_is_unknown_and_cannot_be_comparable(self):
        events = complete_events()
        events[-1] = event("linewide_host_mask_composition",
                           compComplete=1, compTranslucentPairs=0,
                           compTranslucentRects=0, compTopEntries=1)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unverified_cache_alignment", record.signals)
        self.assertNotIn("cross_stage_cache_disagreement", record.signals)

    def test_incomplete_rect_stage_zero_counts_are_not_known_disagreement(self):
        events = complete_events()
        events[3] = event("linewide_host_mask_rect_state",
                          maskRectComplete=0, maskLayerActive=0,
                          maskRectTopEntries=0, maskRectBottomEntries=0,
                          maskRectCleanCompared=0, maskRectDirty=0,
                          maskRectMismatch=0, maskRectUnresolved=0,
                          maskRectEmpty=0)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unverified_cache_alignment", record.signals)
        self.assertNotIn("cross_stage_cache_disagreement", record.signals)

    def test_incomplete_composition_zero_counts_are_not_known_disagreement(self):
        events = complete_events()
        events[4] = event("linewide_host_mask_composition",
                          compComplete=0, compTopEntries=0,
                          compBottomEntries=0, compDrawableRects=0,
                          compOverlapPairs=0, compTranslucentRects=0,
                          compTranslucentPairs=0, compDirtyEntries=0,
                          compMissingShaders=0, compStopAnomalies=0)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unverified_cache_alignment", record.signals)
        self.assertNotIn("cross_stage_cache_disagreement", record.signals)

    def test_incomplete_edge_inventory_zero_cannot_prove_cache_disagreement(self):
        events = complete_events()
        events[0] = event("linewide_host_gradient_mask",
                          maskGeometryComplete=0, maskLineGeometryComplete=0,
                          maskEdgeInkCells=0, maskLineEdgeRows=0,
                          nativeMaskEntries=0, maskRectCount=0,
                          hostFlexRows=4)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unverified_cache_alignment", record.signals)
        self.assertNotIn("cross_stage_cache_disagreement", record.signals)

    def test_native_flex_line_populations_must_agree_across_same_capture(self):
        events = complete_events()
        events[1] = event("linewide_host_mask_cache_keys",
                          cacheKeyComplete=1, orphanTopKeys=0,
                          orphanBottomKeys=0, topCacheKeys=1,
                          bottomCacheKeys=2, flexLineKeys=5)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("cross_stage_flex_row_disagreement", record.signals)
        self.assertNotIn("cross_stage_cache_disagreement", record.signals)

    def test_ordinary_and_wrapped_capture_labels_are_numerically_distinct(self):
        wrapped = assess_lines(complete_events())[0]
        self.assertTrue(wrapped.complete)
        self.assertEqual("wrapped", wrapped.probe_class)
        ordinary = assess_lines(ordinary_events())[0]
        self.assertTrue(ordinary.complete)
        self.assertEqual("ordinary", ordinary.probe_class)

    def test_missing_safe_immutable_comparison_count_blocks_full_capture(self):
        events = complete_events()
        events[2] = events[2].replace("comparedTopMasks=1 ", "")
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertEqual((), record.inconsistent)
        self.assertIn("missing_safe_stage_fields", record.signals)

    def test_missing_safe_rect_unresolved_counter_blocks_full_capture(self):
        events = complete_events()
        events[3] = events[3].replace("maskRectUnresolved=0", "")
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertEqual((), record.inconsistent)
        self.assertIn("missing_safe_stage_fields", record.signals)

    def test_missing_safe_key_difference_cannot_count_as_both_class_coverage(self):
        wrapped = complete_events(1)
        ordinary = ordinary_events(2)
        ordinary[1] = ordinary[1].replace("unpairedMaskKeys=1", "")
        records = assess_lines(wrapped + ordinary)
        self.assertEqual({"123": (0, 1)}, comparable_cohorts_by_build(records))
        self.assertIn("missing_safe_stage_fields", records[1].signals)

    def test_unlabeled_mask_capture_cannot_claim_full_coverage(self):
        events = complete_events()
        events[1] = event("linewide_host_mask_cache_keys",
                          cacheKeyComplete=1, orphanTopKeys=0,
                          orphanBottomKeys=0, topCacheKeys=1,
                          bottomCacheKeys=2, flexLineKeys=4)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertEqual("unknown", record.probe_class)
        self.assertIn("unverified_probe_class", record.signals)

    def test_invalid_probe_class_cannot_be_interpreted_as_wrapped(self):
        events = complete_events()
        events[1] = event("linewide_host_mask_cache_keys",
                          cacheKeyComplete=1, orphanTopKeys=0,
                          orphanBottomKeys=0, topCacheKeys=1,
                          bottomCacheKeys=2, flexLineKeys=4,
                          probeClass=2)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertEqual("unknown", record.probe_class)
        self.assertIn("linewide_host_mask_cache_keys", record.inconsistent)

    def test_missing_native_flex_line_metric_is_not_assumed_zero(self):
        events = complete_events()
        events[0] = event("linewide_host_gradient_mask",
                          maskGeometryComplete=0, maskLineGeometryComplete=1,
                          maskEdgeInkCells=0, maskLineEdgeRows=1,
                          nativeMaskEntries=3)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unverified_flex_row_alignment", record.signals)
        self.assertNotIn("cross_stage_flex_row_disagreement", record.signals)

    def test_unmatched_immutable_masks_prevent_full_comparability(self):
        events = complete_events()
        events[2] = event("linewide_host_mask_immutable",
                          immutableComplete=1, topEdgeMismatch=1,
                          bottomEdgeMismatch=0, topStoredMasks=1,
                          bottomStoredMasks=2, incomparableMasks=1)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unmatched_immutable_masks", record.signals)
        self.assertIn("immutable_edge_drift_candidate", record.signals)

    def test_missing_unmatched_mask_count_is_unknown_not_zero(self):
        events = complete_events()
        events[2] = event("linewide_host_mask_immutable",
                          immutableComplete=1, topEdgeMismatch=0,
                          bottomEdgeMismatch=0, topStoredMasks=1,
                          bottomStoredMasks=2)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unqualified_immutable_coverage", record.signals)

    def test_impossible_alpha_pair_count_cannot_be_a_positive_candidate(self):
        events = complete_events()
        events[-1] = event("linewide_host_mask_composition",
                           compComplete=1, compTranslucentPairs=2,
                           compTranslucentRects=2, compOverlapPairs=2,
                           compDrawableRects=2, compTopEntries=1,
                           compBottomEntries=2)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertEqual(("linewide_host_mask_composition",), record.inconsistent)
        self.assertIn("inconsistent_stage_metrics", record.signals)
        self.assertNotIn("stored_alpha_overlap_candidate", record.signals)

    def test_immutable_accounting_contradiction_is_not_reported_as_drift(self):
        events = complete_events()
        events[2] = event("linewide_host_mask_immutable",
                          immutableComplete=1, topStoredMasks=1,
                          bottomStoredMasks=2, comparedTopMasks=1,
                          comparedBottomMasks=2, incomparableMasks=1,
                          topEdgeMismatch=1, bottomEdgeMismatch=0)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_immutable", record.inconsistent)
        self.assertNotIn("immutable_edge_drift_candidate", record.signals)

    def test_complete_rect_population_cannot_have_dirty_entries(self):
        events = complete_events()
        events[3] = event("linewide_host_mask_rect_state",
                          maskLayerActive=1, maskRectComplete=1,
                          maskRectCleanCompared=3, maskRectDirty=1,
                          maskRectMismatch=1, maskRectTopEntries=1,
                          maskRectBottomEntries=2)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_rect_state", record.inconsistent)
        self.assertNotIn("cached_rect_mismatch_candidate", record.signals)

    def test_complete_rect_state_cannot_claim_inactive_mask_layer(self):
        events = complete_events()
        events[3] = events[3].replace("maskLayerActive=1", "maskLayerActive=0")
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_rect_state", record.inconsistent)
        self.assertNotIn("native_mask_layer_inactive", record.signals)

    def test_complete_rect_state_cannot_have_empty_top_cache(self):
        events = complete_events()
        events[3] = (events[3].replace("maskRectTopEntries=1", "maskRectTopEntries=0")
                     .replace("maskRectCleanCompared=3", "maskRectCleanCompared=2"))
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_rect_state", record.inconsistent)

    def test_complete_composition_cannot_have_empty_top_cache(self):
        events = complete_events()
        events[4] = event("linewide_host_mask_composition",
                          compComplete=1, compTopEntries=0,
                          compBottomEntries=2, compDrawableRects=2,
                          compOverlapPairs=1, compTranslucentRects=2,
                          compTranslucentPairs=1, compDirtyEntries=0,
                          compMissingShaders=0, compStopAnomalies=0)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_composition", record.inconsistent)
        self.assertNotIn("stored_alpha_overlap_candidate", record.signals)

    def test_rect_mismatch_cannot_exceed_clean_rect_comparison_count(self):
        events = complete_events()
        events[3] = event("linewide_host_mask_rect_state",
                          maskLayerActive=1, maskRectComplete=1,
                          maskRectCleanCompared=3, maskRectDirty=0,
                          maskRectMismatch=4, maskRectEmpty=0,
                          maskRectTopEntries=1, maskRectBottomEntries=2)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_rect_state", record.inconsistent)
        self.assertNotIn("cached_rect_mismatch_candidate", record.signals)

    def test_e4_drawable_rects_cannot_exceed_native_mask_inventory(self):
        events = complete_events()
        events[0] = event("linewide_host_gradient_mask",
                          maskGeometryComplete=0, maskLineGeometryComplete=1,
                          maskEdgeInkCells=0, maskLineEdgeRows=1,
                          nativeMaskEntries=3, maskRectCount=4,
                          hostFlexRows=4)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_gradient_mask", record.inconsistent)
        self.assertNotIn("glyph_edge_candidate", record.signals)

    def test_shaped_complete_cannot_use_partial_mask_rect_inventory(self):
        events = complete_events()
        events[0] = event("linewide_host_gradient_mask",
                          maskGeometryComplete=1, maskLineGeometryComplete=0,
                          maskEdgeInkCells=1, maskLineEdgeRows=0,
                          nativeMaskEntries=3, maskRectCount=2, hostFlexRows=4)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_gradient_mask", record.inconsistent)
        self.assertNotIn("glyph_edge_candidate", record.signals)

    def test_line_envelope_complete_cannot_use_partial_mask_inventory(self):
        events = complete_events()
        events[0] = event("linewide_host_gradient_mask",
                          maskGeometryComplete=0, maskLineGeometryComplete=1,
                          maskEdgeInkCells=0, maskLineEdgeRows=1,
                          nativeMaskEntries=3, maskRectCount=2, hostFlexRows=4)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_gradient_mask", record.inconsistent)
        self.assertNotIn("glyph_edge_candidate", record.signals)

    def test_full_native_mask_inventory_retains_complete_edge_candidate(self):
        record = assess_lines(complete_events())[0]
        self.assertTrue(record.complete)
        self.assertIn("glyph_edge_candidate", record.signals)

    def test_unpaired_cache_key_count_cannot_exceed_both_inventories(self):
        events = complete_events()
        events[1] = event("linewide_host_mask_cache_keys",
                          cacheKeyComplete=1, topCacheKeys=1,
                          bottomCacheKeys=2, orphanTopKeys=0,
                          orphanBottomKeys=0, unpairedMaskKeys=4,
                          flexLineKeys=4, probeClass=1)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_cache_keys", record.inconsistent)

    def test_unpaired_key_count_cannot_be_smaller_than_population_difference(self):
        events = complete_events()
        events[1] = event("linewide_host_mask_cache_keys",
                          cacheKeyComplete=1, topCacheKeys=1,
                          bottomCacheKeys=2, orphanTopKeys=0,
                          orphanBottomKeys=0, unpairedMaskKeys=0,
                          flexLineKeys=4, probeClass=1)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_cache_keys", record.inconsistent)
        self.assertNotIn("cache_orphan_candidate", record.signals)

    def test_unpaired_key_count_must_have_symmetric_difference_parity(self):
        events = complete_events()
        events[1] = event("linewide_host_mask_cache_keys",
                          cacheKeyComplete=1, topCacheKeys=1,
                          bottomCacheKeys=2, orphanTopKeys=0,
                          orphanBottomKeys=0, unpairedMaskKeys=2,
                          flexLineKeys=4, probeClass=1)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_cache_keys", record.inconsistent)

    def test_both_valid_odd_unpaired_counts_are_preserved(self):
        single = complete_events()
        disjoint = complete_events(sample=2)
        disjoint[1] = event("linewide_host_mask_cache_keys", sample=2,
                            cacheKeyComplete=1, topCacheKeys=1,
                            bottomCacheKeys=2, orphanTopKeys=0,
                            orphanBottomKeys=0, unpairedMaskKeys=3,
                            flexLineKeys=4, probeClass=1)
        records = assess_lines(single + disjoint)
        self.assertEqual(2, len(records))
        self.assertTrue(all(record.complete for record in records))

    def test_non_boolean_mask_status_flags_cannot_be_treated_as_readiness(self):
        flags = (
            (0, "maskGeometryComplete"),
            (0, "maskLineGeometryComplete"),
            (1, "cacheKeyComplete"),
            (2, "immutableComplete"),
            (3, "maskRectComplete"),
            (3, "maskLayerActive"),
            (4, "compComplete"),
        )
        for stage_index, flag in flags:
            with self.subTest(stage=STAGES[stage_index], flag=flag):
                events = complete_events()
                events[stage_index] = re.sub(
                    rf"\b{flag}=[01]\b", f"{flag}=2", events[stage_index],
                )
                record = assess_lines(events)[0]
                self.assertFalse(record.complete)
                self.assertIn(STAGES[stage_index], record.inconsistent)

    def test_complete_native_stage_cannot_exceed_bounded_source_inventory(self):
        cases = (
            (0, (("nativeMaskEntries=3", "nativeMaskEntries=25"),
                 ("maskRectCount=3", "maskRectCount=25"))),
            (1, (("flexLineKeys=4", "flexLineKeys=25"),)),
            (2, (("liveFlexLines=4", "liveFlexLines=25"),)),
            (3, (("maskRectTopEntries=1", "maskRectTopEntries=25"),
                 ("maskRectCleanCompared=3", "maskRectCleanCompared=27"))),
            (4, (("compTopEntries=1", "compTopEntries=25"),)),
        )
        for stage_index, replacements in cases:
            with self.subTest(stage=STAGES[stage_index]):
                events = complete_events()
                for before, after in replacements:
                    self.assertIn(before, events[stage_index])
                    events[stage_index] = events[stage_index].replace(before, after)
                record = assess_lines(events)[0]
                self.assertFalse(record.complete)
                self.assertIn(STAGES[stage_index], record.inconsistent)

    def test_complete_flex_key_stage_cannot_have_zero_native_lines(self):
        events = complete_events()
        events[1] = events[1].replace("flexLineKeys=4", "flexLineKeys=0")
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_cache_keys", record.inconsistent)

    def test_composition_disjoint_state_counts_cannot_exceed_inventory(self):
        events = complete_events()
        events[-1] = event("linewide_host_mask_composition",
                           compComplete=0, compTopEntries=1,
                           compBottomEntries=2, compDrawableRects=2,
                           compDirtyEntries=1, compMissingShaders=1,
                           compStopAnomalies=0, compOverlapPairs=0,
                           compTranslucentRects=0, compTranslucentPairs=0)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_composition", record.inconsistent)
        self.assertNotIn("stored_dirty_mask_candidate", record.signals)

    def test_composition_completeness_cannot_hide_shader_anomalies(self):
        events = complete_events()
        events[-1] = event("linewide_host_mask_composition",
                           compComplete=1, compTranslucentPairs=1,
                           compTranslucentRects=2, compMissingShaders=1,
                           compTopEntries=1, compBottomEntries=2)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("linewide_host_mask_composition", record.inconsistent)
        self.assertNotIn("stored_alpha_overlap_candidate", record.signals)

    def test_incomplete_composition_reports_positive_diagnostic_reasons_only(self):
        events = complete_events()
        events[-1] = event("linewide_host_mask_composition",
                           compComplete=0, compTopEntries=1,
                           compBottomEntries=2, compDirtyEntries=1,
                           compMissingShaders=1, compStopAnomalies=1,
                           compDrawableRects=0, compOverlapPairs=0,
                           compTranslucentRects=0, compTranslucentPairs=0)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertEqual((), record.inconsistent)
        self.assertIn("stored_dirty_mask_candidate", record.signals)
        self.assertIn("stored_missing_shader_candidate", record.signals)
        self.assertIn("stored_gradient_stop_anomaly", record.signals)
        self.assertIn("unqualified_alpha_state", record.signals)
        self.assertNotIn("no_stored_alpha_candidate", record.signals)

    def test_unresolved_rect_counts_are_reported_even_without_completeness(self):
        events = complete_events()
        events[3] = event("linewide_host_mask_rect_state",
                          maskLayerActive=1, maskRectComplete=0,
                          maskRectTopEntries=1, maskRectBottomEntries=2,
                          maskRectCleanCompared=2, maskRectDirty=0,
                          maskRectUnresolved=1, maskRectMismatch=0)
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn("unresolved_rect_snapshot", record.signals)
        self.assertNotIn("cached_rect_mismatch_candidate", record.signals)

    def test_possible_count_invariants_do_not_invalidate_source_consistent_data(self):
        events = complete_events()
        events[2] = event("linewide_host_mask_immutable",
                          immutableComplete=1, topStoredMasks=1,
                          bottomStoredMasks=2, comparedTopMasks=1,
                          comparedBottomMasks=2, incomparableMasks=0,
                          topEdgeMismatch=0, bottomEdgeMismatch=0,
                          liveFlexLines=4)
        events[3] = event("linewide_host_mask_rect_state",
                          maskLayerActive=1, maskRectComplete=1,
                          maskRectCleanCompared=3, maskRectDirty=0,
                          maskRectUnresolved=0, maskRectMismatch=0, maskRectEmpty=0,
                          maskRectTopEntries=1, maskRectBottomEntries=2)
        events[4] = event("linewide_host_mask_composition",
                          compComplete=1, compTranslucentPairs=1,
                          compTranslucentRects=2, compOverlapPairs=1,
                          compDrawableRects=3, compTopEntries=1,
                          compBottomEntries=2, compDirtyEntries=0,
                          compMissingShaders=0, compStopAnomalies=0)
        record = assess_lines(events)[0]
        self.assertTrue(record.complete)
        self.assertEqual((), record.inconsistent)

    def test_duplicate_stage_invalidates_group_instead_of_mixing_runs(self):
        events = complete_events()
        events.append(events[0])
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertEqual(("linewide_host_gradient_mask",), record.duplicate)

    def test_duplicate_metric_in_one_line_fails_closed_without_overwriting(self):
        events = complete_events()
        # A last-wins dict would silently rewrite a complete observation.
        events[-1] += " compComplete=0"
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertEqual(("linewide_host_mask_composition",), record.missing)
        self.assertNotIn("stored_alpha_overlap_candidate", record.signals)

    def test_duplicate_unknown_export_fields_do_not_drop_safe_metrics(self):
        # Export tooling may add repeated, untrusted metadata. The parser
        # promises to ignore unknown fields, while still rejecting duplicated
        # stage/build/sample and native metric names.
        events = complete_events()
        events[0] = "vendor=opaque " + events[0] + " vendor=opaque"
        record = assess_lines(events)[0]
        self.assertTrue(record.complete)
        self.assertEqual((), record.missing)

    def test_duplicate_sample_identity_fails_closed(self):
        events = complete_events()
        events[0] += " sample=2"
        record = assess_lines(events)[0]
        self.assertFalse(record.complete)
        self.assertIn(STAGES[0], record.missing)

    def test_different_samples_never_merge_into_one_frame(self):
        events = complete_events(1)[:3] + complete_events(2)[3:]
        records = assess_lines(events)
        self.assertEqual([1, 2], [record.sample for record in records])
        self.assertTrue(all(not record.complete for record in records))
        self.assertTrue(all(record.missing for record in records))

    def test_large_positive_java_capture_id_survives_offline_round_trip(self):
        # E-28 emits a Java AtomicInteger capture, not a six-digit counter.
        sample = 2_147_483_647
        record = assess_lines(complete_events(sample))[0]
        self.assertEqual(sample, record.sample)
        self.assertTrue(record.complete)

    def test_out_of_range_or_negative_capture_cannot_join_a_group(self):
        self.assertEqual([], assess_lines(complete_events(2_147_483_648)))
        self.assertEqual([], assess_lines(complete_events(-1)))

    def test_unknown_lines_and_unsafe_text_never_appear_in_result(self):
        records = assess_lines([
            "anything secret=private stage=unsafe_build build=123 sample=1",
            event("linewide_host_mask_rect_state", 1,
                  maskLayerActive=0, maskRectComplete=0) + " lyric=PRIVATE",
        ])
        self.assertEqual(1, len(records))
        record = records[0]
        self.assertFalse(record.complete)
        self.assertIn("native_mask_layer_inactive", record.signals)
        self.assertNotIn("PRIVATE", repr(record))


if __name__ == "__main__":
    unittest.main()

"""Correlate sanitized Apple lyric mask diagnostics without exporting text.

Usage: python3 scripts/audit_apple_mask_trace.py ONE_PROCESS_SAFE_TRACE.txt [--require-both]

The input must already be the rootless diagnostic's privacy-sanitized text,
collected from **one** app process. The tool does not decode source lyrics,
read a native APK, or treat sparse asynchronous samples as captured pixels.
Any raw text or unknown field is ignored, never echoed.
"""

from __future__ import annotations

import re
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Iterable


STAGES = (
    "linewide_host_gradient_mask",
    "linewide_host_mask_cache_keys",
    "linewide_host_mask_immutable",
    "linewide_host_mask_rect_state",
    "linewide_host_mask_composition",
)

SAFE_METRICS = {
    STAGES[0]: (
        "maskGeometryComplete", "maskLineGeometryComplete", "maskEdgeInkCells",
        "maskLineEdgeRows", "maskRectCount", "nativeMaskEntries", "hostFlexRows",
    ),
    STAGES[1]: (
        "cacheKeyComplete", "orphanTopKeys", "orphanBottomKeys",
        "unpairedMaskKeys", "topCacheKeys", "bottomCacheKeys", "flexLineKeys",
        "probeClass",
    ),
    STAGES[2]: (
        "immutableComplete", "topEdgeMismatch", "bottomEdgeMismatch",
        "incomparableMasks", "topStoredMasks", "bottomStoredMasks",
        "comparedTopMasks", "comparedBottomMasks", "liveFlexLines",
    ),
    STAGES[3]: (
        "maskRectComplete", "maskLayerActive", "maskRectDirty",
        "maskRectMismatch", "maskRectUnresolved", "maskRectCleanCompared",
        "maskRectEmpty",
        "maskRectTopEntries", "maskRectBottomEntries",
    ),
    STAGES[4]: (
        "compComplete", "compTranslucentPairs", "compTranslucentRects",
        "compOverlapPairs", "compDrawableRects", "compDirtyEntries", "compMissingShaders",
        "compStopAnomalies", "compTopEntries", "compBottomEntries",
    ),
}
BOOLEAN_METRICS = {
    STAGES[0]: ("maskGeometryComplete", "maskLineGeometryComplete"),
    STAGES[1]: ("cacheKeyComplete",),
    STAGES[2]: ("immutableComplete",),
    STAGES[3]: ("maskRectComplete", "maskLayerActive"),
    STAGES[4]: ("compComplete",),
}
MAX_LINES = 10_000
MAX_METRIC = 999_999
MAX_NATIVE_MASK_SAMPLED = 24  # AppleNativeMaskGeometryCoverage.MAX_SAMPLED.
MAX_CAPTURE_SAMPLE = 2_147_483_647  # Kotlin AtomicInteger from E-28.
FIELD = re.compile(r"(?:^|\s)([A-Za-z_]+)=([A-Za-z0-9_.-]{1,70})(?=\s|$)")


@dataclass(frozen=True)
class TraceAssessment:
    build: str
    sample: int
    probe_class: str
    missing: tuple[str, ...]
    duplicate: tuple[str, ...]
    inconsistent: tuple[str, ...]
    signals: tuple[str, ...]
    complete: bool


def _parse(line: str) -> tuple[str, int, str, dict[str, int]] | None:
    # A rootless canonical payload is shorter than 1024 chars. Some exports
    # prepend timestamp/source markers; ignore them without quoting text.
    if len(line) > 1024:
        return None
    fields = FIELD.findall(line)
    parsed = dict(fields)
    stage = parsed.get("stage")
    # Unknown export metadata is ignored even when repeated. Reject only
    # collisions that could rewrite sample identity or this stage's metrics
    # through Python dict's last-wins behavior.
    protected = {"stage", "build", "sample", *SAFE_METRICS.get(stage, ())}
    names = [name for name, _ in fields if name in protected]
    if len(set(names)) != len(names):
        return None
    build = parsed.get("build")
    sample = parsed.get("sample", "")
    if stage not in STAGES or not build or not (
        build == "local" or build.isascii() and build.isdecimal() and len(build) <= 20
    ) or not (sample.isascii() and sample.isdecimal() and 1 <= len(sample) <= 10):
        return None
    sample_number = int(sample)
    if not 1 <= sample_number <= MAX_CAPTURE_SAMPLE:
        return None
    metrics: dict[str, int] = {}
    for key in SAFE_METRICS[stage]:
        raw = parsed.get(key, "")
        if raw.isascii() and raw.isdecimal() and len(raw) <= 6:
            value = int(raw)
            if value <= MAX_METRIC:
                metrics[key] = value
    return build, sample_number, stage, metrics


def _positive(fields: dict[str, int], key: str) -> bool:
    return fields.get(key, 0) > 0


def _is_complete(fields: dict[str, int], key: str) -> bool:
    return fields.get(key) == 1


def _has_fields(fields: dict[str, int], *keys: str) -> bool:
    return all(key in fields for key in keys)


def _consistent(stage: str, values: dict[str, int]) -> bool:
    """Check source-side count identities, without treating absent values as zero."""
    # Kotlin emits these as 0/1, never a generic positive integer.
    if any(values[key] not in (0, 1) for key in BOOLEAN_METRICS[stage]
           if key in values):
        return False

    def within(child: str, parent: str) -> bool:
        return not _has_fields(values, child, parent) or (
            values[child] <= values[parent]
        )

    def complete_bounded(flag: str, bounds: tuple[tuple[str, int], ...]) -> bool:
        return values.get(flag) != 1 or all(
            key not in values or lower <= values[key] <= MAX_NATIVE_MASK_SAMPLED
            for key, lower in bounds
        )

    if stage == STAGES[0]:
        if not (
            complete_bounded("maskGeometryComplete", (("nativeMaskEntries", 0),)) and
            complete_bounded("maskLineGeometryComplete", (("nativeMaskEntries", 0),))
        ):
            return False
        if not within("maskRectCount", "nativeMaskEntries"):
            return False
        if _has_fields(values, "maskRectCount", "nativeMaskEntries") and (
            _is_complete(values, "maskGeometryComplete") or
            _is_complete(values, "maskLineGeometryComplete")
        ):
            return values["maskRectCount"] == values["nativeMaskEntries"]
        return True
    if stage == STAGES[1]:
        if not complete_bounded("cacheKeyComplete", (
            ("flexLineKeys", 1), ("topCacheKeys", 0), ("bottomCacheKeys", 0),
        )):
            return False
        if not (values.get("probeClass", 0) in (0, 1) and
                within("orphanTopKeys", "topCacheKeys") and
                within("orphanBottomKeys", "bottomCacheKeys")):
            return False
        if _has_fields(values, "unpairedMaskKeys", "topCacheKeys", "bottomCacheKeys"):
            top = values["topCacheKeys"]
            bottom = values["bottomCacheKeys"]
            unpaired = values["unpairedMaskKeys"]
            # Producer counts the symmetric difference of two sets of
            # unique cache keys. (top + bottom - unpaired) is 2*intersection.
            return (abs(top - bottom) <= unpaired <= top + bottom and
                    (top + bottom - unpaired) % 2 == 0)
    if stage == STAGES[2]:
        if not complete_bounded("immutableComplete", (
            ("liveFlexLines", 1), ("topStoredMasks", 0), ("bottomStoredMasks", 0),
        )):
            return False
        if not (within("comparedTopMasks", "topStoredMasks") and
                within("comparedBottomMasks", "bottomStoredMasks") and
                within("topEdgeMismatch", "comparedTopMasks") and
                within("bottomEdgeMismatch", "comparedBottomMasks")):
            return False
        if _has_fields(values, "incomparableMasks", "topStoredMasks",
                       "bottomStoredMasks", "comparedTopMasks", "comparedBottomMasks"):
            return (values["incomparableMasks"] + values["comparedTopMasks"] +
                    values["comparedBottomMasks"] ==
                    values["topStoredMasks"] + values["bottomStoredMasks"])
    if stage == STAGES[3]:
        if not complete_bounded("maskRectComplete", (
            ("maskRectTopEntries", 1), ("maskRectBottomEntries", 0),
        )):
            return False
        if not (within("maskRectMismatch", "maskRectCleanCompared") and
                within("maskRectEmpty", "maskRectCleanCompared")):
            return False
        if values.get("maskRectComplete") == 1:
            if values.get("maskLayerActive") == 0 or values.get("maskRectTopEntries") == 0:
                return False
            for key in ("maskRectDirty", "maskRectUnresolved"):
                if values.get(key, 0) > 0:
                    return False
            if _has_fields(values, "maskRectCleanCompared", "maskRectTopEntries",
                           "maskRectBottomEntries") and values["maskRectCleanCompared"] != (
                values["maskRectTopEntries"] + values["maskRectBottomEntries"]
            ):
                return False
    if stage == STAGES[4]:
        if not complete_bounded("compComplete", (
            ("compTopEntries", 1), ("compBottomEntries", 0),
        )):
            return False
        if values.get("compComplete") == 1 and values.get("compTopEntries") == 0:
            return False
        if not (within("compTranslucentRects", "compDrawableRects") and
                within("compTranslucentPairs", "compOverlapPairs")):
            return False
        if _has_fields(values, "compDrawableRects", "compTopEntries", "compBottomEntries"):
            if values["compDrawableRects"] > (
                values["compTopEntries"] + values["compBottomEntries"]
            ):
                return False
        if _has_fields(values, "compDrawableRects", "compDirtyEntries",
                       "compMissingShaders", "compStopAnomalies",
                       "compTopEntries", "compBottomEntries"):
            if sum(values[key] for key in (
                "compDrawableRects", "compDirtyEntries", "compMissingShaders",
                "compStopAnomalies",
            )) > values["compTopEntries"] + values["compBottomEntries"]:
                return False
        for pair_count, rect_count in (
            ("compOverlapPairs", "compDrawableRects"),
            ("compTranslucentPairs", "compTranslucentRects"),
        ):
            if _has_fields(values, pair_count, rect_count):
                n = values[rect_count]
                if values[pair_count] > n * (n - 1) // 2:
                    return False
        if values.get("compComplete") == 1 and any(
            values.get(key, 0) > 0 for key in (
                "compDirtyEntries", "compMissingShaders", "compStopAnomalies"
            )
        ):
            return False
    return True


def assess_lines(lines: Iterable[str]) -> list[TraceAssessment]:
    groups: dict[tuple[str, int], dict[str, list[dict[str, int]]]] = {}
    for ordinal, line in enumerate(lines):
        if ordinal >= MAX_LINES:
            # Never silently discard records and claim an exhaustive trace.
            raise ValueError("too_many_trace_lines")
        event = _parse(line)
        if event is None:
            continue
        build, sample, stage, metrics = event
        groups.setdefault((build, sample), {}).setdefault(stage, []).append(metrics)

    assessments: list[TraceAssessment] = []
    for (build, sample), observations in sorted(groups.items()):
        missing = tuple(stage for stage in STAGES if stage not in observations)
        duplicate = tuple(stage for stage in STAGES
                          if len(observations.get(stage, ())) > 1)
        unique = {stage: values[0] for stage, values in observations.items()
                  if len(values) == 1}
        inconsistent = tuple(stage for stage, fields in unique.items()
                             if not _consistent(stage, fields))
        for stage in inconsistent:
            del unique[stage]  # Contradictory data cannot establish a candidate.
        signals: list[str] = ["inconsistent_stage_metrics"] if inconsistent else []
        if any(not _has_fields(fields, *SAFE_METRICS[stage])
               for stage, fields in unique.items()):
            # Never print an untrusted value or raw line. This fixed reason
            # distinguishes E-47's partial stage from a missing whole stage.
            signals.append("missing_safe_stage_fields")
        probe_value = unique.get(STAGES[1], {}).get("probeClass")
        probe_class = {0: "ordinary", 1: "wrapped"}.get(probe_value, "unknown")
        if probe_class == "unknown":
            signals.append("unverified_probe_class")

        # These are four independently sampled views of the same O/P
        # SparseArrays. E-4's getAllMasks() must enumerate their sum.
        # Missing fields are unknown, never implicit zero populations.
        cache_pairs: list[tuple[int, int]] = []
        for stage, top, bottom in (
            (STAGES[1], "topCacheKeys", "bottomCacheKeys"),
            (STAGES[2], "topStoredMasks", "bottomStoredMasks"),
            (STAGES[3], "maskRectTopEntries", "maskRectBottomEntries"),
            (STAGES[4], "compTopEntries", "compBottomEntries"),
        ):
            fields = unique.get(stage)
            if fields is None or not _has_fields(fields, top, bottom):
                break
            cache_pairs.append((fields[top], fields[bottom]))
        raw_inventory = unique.get(STAGES[0])
        cache_known = len(cache_pairs) == 4 and raw_inventory is not None and (
            "nativeMaskEntries" in raw_inventory
        ) and any(_is_complete(raw_inventory, flag) for flag in (
            "maskGeometryComplete", "maskLineGeometryComplete",
        )) and all(
            _is_complete(unique[stage], flag) for stage, flag in (
                (STAGES[1], "cacheKeyComplete"),
                (STAGES[2], "immutableComplete"),
                (STAGES[3], "maskRectComplete"),
                (STAGES[4], "compComplete"),
            )
        )
        cache_aligned = cache_known and all(
            pair == cache_pairs[0] for pair in cache_pairs
        ) and raw_inventory["nativeMaskEntries"] == sum(cache_pairs[0])
        if not cache_known:
            signals.append("unverified_cache_alignment")
        elif not cache_aligned:
            signals.append("cross_stage_cache_disagreement")

        # E-4/E-7/E-8 each invokes getFlexLines() inside the same posted
        # capture. Complete native row populations must describe one source
        # layout; their equality is independent of O/P cache populations.
        edge_rows = unique.get(STAGES[0])
        key_rows = unique.get(STAGES[1])
        immutable_rows = unique.get(STAGES[2])
        flex_known = (edge_rows is not None and key_rows is not None and
                      immutable_rows is not None and
                      _has_fields(edge_rows, "hostFlexRows") and
                      _is_complete(key_rows, "cacheKeyComplete") and
                      _has_fields(key_rows, "flexLineKeys") and
                      _is_complete(immutable_rows, "immutableComplete") and
                      _has_fields(immutable_rows, "liveFlexLines"))
        flex_aligned = flex_known and (
            edge_rows["hostFlexRows"] == key_rows["flexLineKeys"] ==
            immutable_rows["liveFlexLines"]
        )
        if not flex_known:
            signals.append("unverified_flex_row_alignment")
        elif not flex_aligned:
            signals.append("cross_stage_flex_row_disagreement")

        edge = unique.get(STAGES[0])
        shaped = edge is not None and _is_complete(
            edge, "maskGeometryComplete"
        ) and _has_fields(edge, "maskEdgeInkCells")
        nominal = edge is not None and _is_complete(
            edge, "maskLineGeometryComplete"
        ) and _has_fields(edge, "maskLineEdgeRows")
        if edge is not None:
            if (shaped and _positive(edge, "maskEdgeInkCells")) or (
                nominal and _positive(edge, "maskLineEdgeRows")
            ):
                signals.append("glyph_edge_candidate")
            elif not (shaped or nominal):
                signals.append("unqualified_glyph_geometry")

        keys = unique.get(STAGES[1])
        keys_qualified = keys is not None and _is_complete(
            keys, "cacheKeyComplete"
        ) and _has_fields(keys, "orphanTopKeys", "orphanBottomKeys")
        if keys_qualified and (
            _positive(keys, "orphanTopKeys") or _positive(keys, "orphanBottomKeys")
        ):
            signals.append("cache_orphan_candidate")

        immutable = unique.get(STAGES[2])
        immutable_populations_read = immutable is not None and _is_complete(
            immutable, "immutableComplete"
        ) and _has_fields(immutable, "topEdgeMismatch", "bottomEdgeMismatch")
        immutable_qualified = immutable_populations_read and _has_fields(
            immutable, "incomparableMasks"
        ) and immutable["incomparableMasks"] == 0
        if immutable_populations_read and _positive(immutable, "incomparableMasks"):
            signals.append("unmatched_immutable_masks")
        elif immutable is not None and not immutable_qualified:
            signals.append("unqualified_immutable_coverage")
        if immutable_populations_read and (
            _positive(immutable, "topEdgeMismatch") or
            _positive(immutable, "bottomEdgeMismatch")
        ):
            signals.append("immutable_edge_drift_candidate")

        rects = unique.get(STAGES[3])
        rects_qualified = rects is not None and _is_complete(
            rects, "maskRectComplete"
        ) and _is_complete(rects, "maskLayerActive") and _has_fields(
            rects, "maskRectDirty", "maskRectMismatch"
        )
        if rects is not None:
            if rects.get("maskLayerActive") == 0:
                signals.append("native_mask_layer_inactive")
            if _positive(rects, "maskRectDirty"):
                signals.append("dirty_rect_state")
            if _positive(rects, "maskRectUnresolved"):
                signals.append("unresolved_rect_snapshot")
            if rects_qualified and _positive(
                rects, "maskRectMismatch"
            ):
                signals.append("cached_rect_mismatch_candidate")

        alpha = unique.get(STAGES[4])
        alpha_qualified = alpha is not None and _is_complete(
            alpha, "compComplete"
        ) and _has_fields(alpha, "compTranslucentRects", "compTranslucentPairs")
        if alpha is not None:
            # A failed completeness flag hides multiple distinct causes.
            # Positive producer counts are still useful stored-state clues,
            # never proof that the corresponding Rect was drawn on screen.
            if _positive(alpha, "compDirtyEntries"):
                signals.append("stored_dirty_mask_candidate")
            if _positive(alpha, "compMissingShaders"):
                signals.append("stored_missing_shader_candidate")
            if _positive(alpha, "compStopAnomalies"):
                signals.append("stored_gradient_stop_anomaly")
            if alpha_qualified:
                if _positive(alpha, "compTranslucentPairs"):
                    signals.append("stored_alpha_overlap_candidate")
                elif _positive(alpha, "compTranslucentRects"):
                    signals.append("single_or_separate_alpha_candidates")
                elif alpha.get("compTranslucentRects") == 0:
                    signals.append("no_stored_alpha_candidate")
            else:
                signals.append("unqualified_alpha_state")

        # All SAFE_METRICS are Kotlin-emitted fields in the stage's rootless
        # priority list. Missing one must not silently disable an invariant
        # while the run is still labeled fully comparable.
        all_stage_fields = all(
            stage in unique and _has_fields(unique[stage], *SAFE_METRICS[stage])
            for stage in STAGES
        )
        fully_observed = not missing and not duplicate and not inconsistent and all((
            probe_class != "unknown",
            shaped or nominal, keys_qualified, immutable_qualified,
            rects_qualified, alpha_qualified, cache_aligned, flex_aligned,
            all_stage_fields,
        ))
        assessments.append(TraceAssessment(
            build=build, sample=sample, probe_class=probe_class,
            missing=missing, duplicate=duplicate,
            inconsistent=inconsistent, signals=tuple(signals), complete=fully_observed,
        ))
    return assessments


def comparable_cohorts_by_build(
    records: Iterable[TraceAssessment],
) -> dict[str, tuple[int, int]]:
    """Count only complete ordinary/wrapped captures per sanitized build."""
    counted: dict[str, list[int]] = {}
    for record in records:
        cohort = {"ordinary": 0, "wrapped": 1}.get(record.probe_class)
        if not record.complete or cohort is None:
            continue
        counted.setdefault(record.build, [0, 0])[cohort] += 1
    return {build: (counts[0], counts[1]) for build, counts in sorted(counted.items())}


def main(argv: list[str]) -> int:
    if len(argv) not in (2, 3) or (len(argv) == 3 and argv[2] != "--require-both"):
        print(
            "usage: audit_apple_mask_trace.py ONE_PROCESS_SAFE_TRACE.txt [--require-both]",
            file=sys.stderr,
        )
        return 2
    try:
        with Path(argv[1]).open("r", encoding="utf-8", errors="replace") as source:
            records = assess_lines(source)
    except (OSError, ValueError):
        # Do not echo a path, an untrusted trace line or a user's lyric text.
        print("unable_to_analyze_sanitized_trace", file=sys.stderr)
        return 2
    if not records:
        print("no_valid_mask_trace_samples")
        return 1
    for record in records:
        missing = ",".join(record.missing) or "none"
        duplicate = ",".join(record.duplicate) or "none"
        inconsistent = ",".join(record.inconsistent) or "none"
        signals = ",".join(record.signals) or "insufficient_evidence"
        print(
            f"build={record.build} sample={record.sample} probe={record.probe_class} "
            f"comparable={int(record.complete)} missing={missing} "
            f"duplicate={duplicate} inconsistent={inconsistent} signals={signals}"
        )
    if len(argv) == 3:
        cohorts = comparable_cohorts_by_build(records)
        for build, (ordinary, wrapped) in cohorts.items():
            print(f"cohort_build={build} ordinary={ordinary} wrapped={wrapped} "
                  f"both={int(ordinary > 0 and wrapped > 0)}")
        if not any(ordinary > 0 and wrapped > 0 for ordinary, wrapped in cohorts.values()):
            print("same_build_cohort_coverage_incomplete", file=sys.stderr)
            return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))

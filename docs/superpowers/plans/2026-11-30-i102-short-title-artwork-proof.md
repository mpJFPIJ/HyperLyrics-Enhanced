# I102 artwork short-title proof: implementation plan

1. Add Kotlin RED scenarios to `WaveArtworkProvenancePolicyTest` and an offline RED wiring assertion to `test_wave_artwork_provenance.py`. Execute the offline assertion to confirm its initial failure.
2. Restrict fuzzy substring admission in `WaveArtworkProvenancePolicy.hasPositiveTrackEvidence`, preserving exact normalized equality and current hooker call sites.
3. Re-run the dedicated offline test and the full Python source suite. Check `git diff --check`; record that Kotlin behavior tests still await a real Android toolchain.
4. Review for adjacent behavior regressions and commit only this scoped change plus its docs.

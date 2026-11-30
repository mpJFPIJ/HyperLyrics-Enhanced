# C — `溺れ` / `死にそう` boundary audit (source-only candidate)

Date: 2026-11-28. Target: Apple Music 6.5.3 on rootless NPatch, Android 16.

**Evidence level:** Source inspection and unexecuted regression fixtures. **No** fresh device trace, APK, Gradle/JVM test run or compiler output. The original video predates these source changes.

## 1. Exact boundary that must remain intact

| Japanese original span (UTF-16) | Source token | Korean phonetic token | Native word ownership |
|---|---|---|---|
| `[0, 2)` | `瞳孔` | `도코` | First Japanese word |
| `[2, 4)` | `バチ` | `바치` | Second Japanese word |
| `[4, 7)` | `開いて` | `히라이테` | Third Japanese word |
| `[7, 9)` | **`溺れ`** | **`오보레`** | **Fourth Japanese word, including `레`** |
| `[9, 13)` | **`死にそう`** | **`시니소`** | **Fifth Japanese word, starting with `시`** |

The exact source word vector is an existing regression fixture, **not a verified dump of the recorded device's Apple word vector**. If the host instead exposes `溺` and `れ` as distinct timed cells, a dictionary-verified boundary can place `오보` under `溺` and `레` under `れ`, without attributing `레` to `死にそう`.

The visual-row fixture places the first four Japanese words on row 1, the fifth on row 2. Its required Korean rows are `도코 바치 히라이테 오보레` and `시니소`. This also does not prove that the actual recorded host layout had those same native cell/row boundaries.

## 2. Source paths examined

| Stage | Code | What the current source guarantees | What it does **not** establish |
|---|---|---|---|
| Local Japanese phonetic analyzer | `SourceReadingSpan.kt`, `AppleMusicSourcePhonetics.kt` | Complete source-matched spans are retained; partial dictionary evidence does not create fabricated words | That the device-selected AI/official phonetics actually correspond to the displayed video |
| Selected provider/store | `AppleNativeOnlineTranslationStore.kt` | Complete/partial saved spans are accepted only for exact source and matching complete Hangul sounds; Unicode/codepoint guards reject malformed content | Which provider and revision won for the C frame |
| Native cell projection | `AppleNativeReadingProjection.kt`, `AppleWordReadingAlignment.kt`, `VerifiedJapaneseFragmentReading.kt` | No old proportional split; grouped Kanji token cannot claim a guessed native clock; exact kana fragment/residual may establish a boundary | Which main-word vector Apple actually supplied at 60–62 s |
| Native display path | `AppleLyricsSupplementPronunciationSupport.kt`, `ApplePronunciationPolicy.kt` | Source-aligned Hangul must match the real native cell count/order/text; otherwise full reading uses line-wide path | That an official native vector has correct phonetic cell content merely because it has matching timestamps |
| Render-context word key | `AppleLyricsSupplementModels.kt`, pronunciation render adapter | The new guard rejects missing/duplicate native key ownership instead of overwriting one cell's phonetics with a later cell | Whether duplicate JavaCPP keys occur in the target recording |
| Measured visual rows | `AppleInterleavedReadingPolicy.kt`, `AppleLineWidePronunciationRow.kt` | A source↔sound boundary is projected only onto measured Flex rows with verified phonetic segmentation; unsupported rows remain line-wide | That a line-wide `TextView` cannot itself wrap visually at narrow widths |

### Existing targeted regression fixtures

- `AppleNativeReadingProjectionTest.noPhoneticProofCannotShiftOboreSyllablesIntoTheNextNativeClock`: no invented projection without anchors.
- `AppleNativeReadingProjectionTest.completeFinePhoneticProofPreservesEveryOriginalNativeWordClock`: complete `오보레`/`시니소` ownership.
- `AppleNativeReadingProjectionTest.oboreAndShinisouUseVerifiedKanaSuffixWithoutStealingNativeClocks`: explicit split `溺`/`れ` and `死に`/`そう`.
- `AppleInterleavedReadingPolicyTest.native visual wrap inserts reading immediately after each source row`: the exact two visual rows for the IRIS OUT line.
- `AppleInterleavedReadingPolicyTest.native timed cells and measured wrapped rows use identical phonetic proof`: native cell/visual row parity.
- `AppleTimedPronunciationHighlightPolicyTest`: whole-word timing groups and no invented syllable clocks.

These tests already existed before C and have **not** been executed in this C pass.

## 3. Newly identified deterministic risk: ambiguous native word key

In the pre-C render-context code, each native vector entry was indexed by `(wordId, begin, end)` into a `LinkedHashMap`. The code simply assigned each successive Hangul string to `displayTextByWord[key]`, so if **two distinct native vector cells exposed the same key**, the second string overwrote the first. If a key could not be read, that cell was skipped, allowing the original Japanese glyph getter to remain visible as a pronunciation. This is a **source-demonstrable failure mode given a duplicate/missing key**, not proof that a duplicate actually caused the original `레시니소` video.

The C candidate changes two boundaries:

1. Before selecting native aligned-word rendering, require stable non-null word keys for the **whole** actual native vector. The reported vector size must equal the number of successfully enumerated cells, and may not exceed 256. Two keys may coincide only when **both** cells are positively marked as whitespace and independently contain blank raw text; a spoken cell may never share a key. Otherwise the complete selected Korean pronunciation is retained in the line-wide fallback. Key reflection is deferred until a complete phonetic projection is already available.
2. When Apple consumes the vector in the word-rendering adapter, rebuild the Hangul display map only if the then-current complete vector passes the **same** source/silence ownership check and each content word has a distinct key in it. A changed, missing or ambiguous vector cannot silently overwrite a previous mapped word. The older Latin romanization branch retains its pre-C behavior.
3. If the *render-time* vector no longer passes proof, distinguish an early empty native probe from a genuinely populated but unmappable Hangul vector. For a late failure, require the **same weakly referenced native binding-context instance, holder object, actual adapter object and adapter position**, plus song/revision, source priority and currently visible Hangul configuration. Register a *holder-only*, never source-global, line-wide fallback only if every native pronunciation word key remains readable and can be overridden with the invisible `U+200B` marker inside that same scoped pronunciation renderer. Consume the invalid one-shot plan only after this registration and suppression are both possible. Otherwise leave the Hangul fallback absent to avoid double painting the old native Japanese pronunciation cells and preserve the possibility of a later readable native render. The fallback does not invent any word clock; it samples surviving real native word windows at the failure point. This is a guarded emergency recovery, **not device evidence** that zero-width suppression always affects the intended 6.5.3 word renderer.

The new `ApplePronunciationWordRenderMapPolicyTest.kt` includes the target two Japanese words, duplicate keys, missing keys, truncated/skipped native vector entries, whitespace collision, unmatched/repeated content keys, distinct IDs with equal timestamps, all-word suppressibility, populated-vs-provisional render probes, and stale song/revision/holder/adapter/position rejection. `AppleLyricsSupplementStateOwnersTest.kt` adds the holder-only, non-source-global fallback invariant. `DiagnosticPrivacyPolicyTest.kt` adds a count-only rootless rejection event. **All new tests are authored, not run**.

The bounded `ApplePronunciationAnchorReporter` stages `native_word_key_ambiguous_fallback`, `render_word_key_ambiguous`, and `render_word_fallback_registered` emit **only numeric word counts** in new messages: reported/enumerated native counts, missing/duplicate key counts, and aligned cell counts. No lyric, song identifier or key value is included. Do not treat the absence of those events as proof of correct rendering: the selected word path and video need correlation.

## 4. Competing mechanisms still unproven for the C video

1. **Provider text already misplaced:** the chosen Hangul may arrive with an incorrect sound or word boundary. An externally supplied reading cannot be corrected solely from source glyph lengths. Capture chosen source/provenance and verified spans without exporting raw lyrics.
2. **Host native vector differs from fixture:** `溺`, `れ`, `死にそう` may be segmented differently from `溺れ`, `死にそう`. Only actual native word/text/time data can establish that boundary.
3. **Official pronunciation path:** a compatible Apple-native pronunciation vector is used unchanged. Its begin-time compatibility does not independently verify the Hangul-to-Japanese cell text boundary; a different official-vector symptom would need separate evidence and a narrower fix.
4. **Visual wrap inside the fallback reading:** a correct `오보레` text assigned to row 1 may itself wrap to two `TextView.Layout` lines when narrow. `fitReadingTextPx` shrinks only a small overflow; it intentionally allows large natural wraps. This can look like a syllable associated with row 2 even when phonetic span ownership is correct. Treat this as a measured visual-layout condition; avoid changing D/E behavior without evidence.
5. **Stale/recycled row:** an old holder may display a reading from a different presentation. Existing song/revision, source text, holder and measured-layout guards must be checked on the same frame.

## 5. Final integrated C acceptance checklist

1. Run all existing named C test cases and the new render-map policy tests at the **final A–K build gate**, with explicit compiled/test-count evidence; do not import test results from an earlier build.
2. From the installed **matching-build** NPatch trace, determine selected pronunciation path (`OFFICIAL`, `ALIGNED_WORDS`, `LINE_WIDE`), raw native word vector keys/counts, pronunciation span coverage, actual Flex row grouping and internal reading `Layout.lineCount` for the reported 60–62 s.
3. Match a screen capture and trace by song/revision, holder, time window and playback state without exposing plaintext lyrics or song IDs in exported diagnostics.
4. Verify the visible final syllable `레` stays with `溺れ`, and the next Japanese word's Korean reading starts `시니소` rather than `레시니소`, in normal and narrow font/width configurations.
5. Repeat after seek backward/forward, pause/resume, repeated chorus, RecyclerView recycle and rotation; ensure no regression in native source timing (A) or meaning ownership (B).

**Disposition:** The known proportional cross-cell misallocation is already rejected in current source; the additional key-collision/missing-key path has a fail-closed implementation candidate. C cannot be marked completely resolved, and a new root cause cannot be attributed to the historical video, until final integrated tests and matching-build device evidence exist.

# Isolated native inner-wrap rows — design

## Goal and scope

Reduce pooled Hangul-at-end fallback when a Japanese native TextView has
multiple internal `Layout` lines but its **whole native Flexbox child** is
measured on a Flex row with no peer. Honor the user's priority of original
Japanese text first and corresponding Hangul immediately below it without
fabricating a separate visual row or timing clock inside Apple's TextView.

The prior `AppleInterleavedReadingPolicy.plan()` allows a sole terminal
internally wrapped native cell but rejects the same measured, peer-free
wrapped cell if any native source cell follows. This is an insertion-order
gate, not missing source/reading evidence. We can use the existing entire
native-cell boundary as an atomic insertion point for any peer-free wrapped
cell, without mutating the Japanese view or splitting its internal lines.

## Approaches

1. **Continue to refuse all earlier internally wrapped cells:** safest but
   needlessly pools verified readings under the final source cell when the
   wrapped child occupies its own complete measured Flex row.
2. **Chosen: atomic per-Flex-row placement for isolated wrapped cells.**
   Require every internally wrapped cell to have no native source-row peer,
   contain actual source letters, and retain complete source→reading proof.
   Insert the whole verified pronunciation after that cell and before the
   next native row. Preserve host TextView, shader and seek target unchanged.
3. **Multi-child inline overlay:** reserve extra spacing and paint Hangul
   between every TextView.Layout line. This would meet per-internal-line
   placement but depends on unavailable matching-build geometry, host clipping,
   transforms, and row ownership; defer to runtime evidence.

## Safety contract

- An isolated wrapped native word remains **one atomic source cell**: we do
  not claim the Hangul maps to each internal `Layout` line. Intra-TextView
  1:1 remains unimplemented.
- A wrapped native child sharing its Flex row with any source sibling is
  ineligible, regardless of exact phonetic spans.
- A trailing non-source native Flex child (such as translation/host content)
  also disqualifies any earlier wrapped source cell whose vertical bounds it
  overlaps. Checking only the terminal source TextView misses that peer.
- Wrapped punctuation-only source cells remain ineligible; a silent cell
  cannot establish its own Hangul row. A `ー`-only cell has a source offset
  but **no independent Hangul**: confirmed row assignments must contain two
  audible rows before any wrapped source cell may receive a reading.
- Keep the existing measured Flex row, complete source/phonetic projection,
  timing projection and settled-geometry/rebind requirements.
- Never guess UTF-16 soft-wrap boundaries, clone Apple source word views,
  invent native timestamps, or push changes to remote.

## Verification limitations

Behavior tests are Kotlin JUnit in this repository; the Gradle 9.5.0
distribution is unavailable in this workspace. Run offline regression
guards as preliminary evidence only, and explicitly mark Kotlin/Android
integration/device validation pending.

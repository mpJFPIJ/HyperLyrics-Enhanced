# I-24 implementation plan

1. Audit notification UI callback ordering and Bitmap ownership when
   a native View setter throws.
2. Author source regression contracts before source changes (unexecuted).
3. Wrap application in an exception-safe completion boundary, recover
   module Drawable ownership after partial paint, and clear pending
   plus committed metadata on failure without recycling live bitmaps.
4. Request independent read-only review, record device failure
   injection and commit; defer all executable checks to final A–K.

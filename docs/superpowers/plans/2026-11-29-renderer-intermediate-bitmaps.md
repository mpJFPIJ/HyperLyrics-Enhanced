# I-18 implementation plan

1. Map temporary Bitmap aliases and GPU resource ownership in each
   notification background renderer style.
2. Author source-level regression contracts first, without executing.
3. Add try/finally for cover/blur/gradient intermediates, alias-aware
   crop and transformation cleanup, and nested GPU resource cleanup.
4. Request independent source review, record A–K device measurements,
   then commit without any early test/build invocation.

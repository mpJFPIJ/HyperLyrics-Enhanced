# I-30 implementation plan — notification Ambient Flow teardown

1. Author structural source tests: failed peer cleanup cannot prevent
   scheduling the main-thread cleanup; each controller, state and cache
   must have an independent action; native pause cannot prevent View
   removal; retained parent means retained state.
2. Reuse the I-29 pure cleanup runner in the release entry point, and
   build one deterministic ordered list in the runnable.
3. Make `disposeState` cleanup independently best effort and condition
   its state retirement on actual parent detachment.
4. Review the changes against binding/hot-reload callers and append
   A–K gate requirements, without running any executable gate yet.
5. Read-only diff and reviewer assessment, then commit I-30.

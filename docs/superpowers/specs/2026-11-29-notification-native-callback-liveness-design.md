# I-32 — notification Ambient Flow must not suppress native callbacks

## Failure mode

`NotificationMediaAmbientFlowHooker.ControllerHook.intercept` runs
three unguarded actions before forwarding a native DETACH callback:
injected View cleanup, background-controller cleanup and reflective
theme restoration. If any throws, `chain.proceed()` is never called.
The same exposure exists when the feature gate is disabled. A
`restoreBeforeNativeBind` failure is caught, but its logging callback
could throw before the native BIND call.

## Design

- Introduce one private pre-detach helper that independently removes
  active-controller ownership, disposes module View ownership,
  releases background state, and restores the host theme. Invoke it
  for **both** enabled and disabled native DETACH branches.
- Isolate pre-native bind restoration and failure logging. Native
  `chain.proceed()` is forwarded exactly once with its original return
  value or original exception; module cleanup errors must not replace
  native exceptions.
- Isolate pre/post diagnostic logging and the preparation-error logger
  where they can suppress forwarding or its return.
- Keep the order of module teardown, native callback, and post-native
  attach/bind work unchanged. No modification to native host behavior
  other than preventing module-originated suppression.

## Verification

Source contract verifies both feature branches, per-action guards and
native forwarding. Existing I-29 best-effort runner behavioral tests
cover throwing cleanup actions/logger. All executables remain deferred
to final A–K gate with native callback count and fault injection.

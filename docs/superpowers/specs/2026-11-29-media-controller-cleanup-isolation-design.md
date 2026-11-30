# I-23 — isolate media cleanup failures per native View

Both notification and expanded media background controllers retire
multiple native media Views during `releaseAll()`. They currently
perform restoration in unguarded `forEach` loops. A single throwing
host setter can short-circuit all subsequent restoration, including
notification state/cache clearing or expanded fake-transition lease
reconciliation. An inactive notification preference refresh can
likewise abort before calling the native refresh writer.

Cleanup is best effort per independent View, without suppressing the
native host's own detach/rebind or preventing the remaining Views from
recovering. Wrap individual native restore/tint invocations in
independent exception boundaries, report errors through the existing
module logger, and always continue to the next View. Preserve the
expanded fake-bitmap safety invariant: do not release all leases when
any fake background could still be displayed. An exceptional fake
restore must set the same conservative failure flag as an explicit
`restoreFakeState == false` result.

Do not alter the visual styles, image filters or ownership identity
checks. Author source regression contracts without executing them;
the consolidated A–K device gate must inject throwing View setters
into both teardown and preference-refresh paths.

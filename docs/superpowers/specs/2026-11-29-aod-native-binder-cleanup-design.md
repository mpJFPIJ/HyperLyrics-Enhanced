# I-28 — AOD native binder survives action restore failures

`NotificationMediaAodLyricHooker.ControllerHook` restores the previously
hidden action buttons before native `bindMediaData` and `detach`
`chain.proceed()`. `restoreActions` currently assigns all native View
visibilities in one unguarded loop and clears its map only afterward.
One throwing View setter can leave the map uncleared and prevent the
native binder/detach from ever running. On detach, an exception from
`removeOverlay` can likewise suppress `chain.proceed()`.

Restore every saved action independently, even when an earlier setter
throws. The old action snapshot must retire before invoking setters so
a synchronous host rebind cannot mingle old and new owner entries.
Use one pure best-effort restore helper with an executable JVM behavior
test to prove all entries are attempted and the map is cleared after
a failure. Catch and log overlay cleanup exceptions independently in
the pre-native hook; never swallow `chain.proceed()` exceptions.

Do not change AOD visuals or native method ordering. Defer all test
execution until the final A–K consolidated gate, which must inject a
throwing old action View and a failing overlay removal during native
rebind/detach.

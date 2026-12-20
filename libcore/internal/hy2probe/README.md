# Hysteria2 pending-offer probe

This is a characterization test for the `sing-quic` version pinned by `libcore/go.mod`.
It does not use a real server, the network or credentials: a bound UDP socket never
replies, so the Hysteria2 QUIC handshake stays pending.

Run from `libcore`:

```sh
go test ./internal/hy2probe -run TestPendingOfferOutlivesCallerTimeout -v
```

The test currently **passes while the defect exists**. It records three facts:

1. a 250 ms caller context times out and opens one UDP socket;
2. a second 250 ms caller times out too, but opens **no new socket** — it joined the
   pending offer left by the first caller;
3. `Client.CloseWithError(...)` invalidates that pending offer, and the next caller
   opens a second socket.

When the dependency is fixed so that a timed-out caller cannot leave a stuck pending
offer behind, this test must be replaced with the new expected contract (the second
caller opens a new socket or otherwise gets a fresh attempt). Do not treat its
current green result as a pass for connection-test reliability.

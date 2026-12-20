# Hysteria2 pending-offer probe

These tests exercise the `sing-quic` version pinned by `libcore/go.mod` through the
local `../../sing-quic` replacement. Run `buildScript/lib/core/get_source.sh` from
the repository root first so the pinned patched sibling checkout exists. The tests
do not use a real server, the network or credentials: a bound UDP socket never
replies, so the Hysteria2 QUIC handshake stays pending.

Run from `libcore`:

```sh
go test ./internal/hy2probe -v
```

What the two tests mean:

- `TestPendingOfferOutlivesCallerTimeout` characterizes the shared-offer design.
  A 250 ms caller context times out and opens one UDP socket; a second caller
  also times out, but opens **no new socket** because it joined the first
  caller's pending offer. `CloseWithError(...)` must detach that offer
  synchronously so an immediate retry opens a second socket.
- `TestCancelPendingStartsFreshOffer` is the contract used by the connection
  test. After an explicit `CancelPending(...)`, the next caller must open a
  new UDP socket immediately. On an unpatched `sing-quic v0.7.2` this test
  cannot compile because the pending-only API does not exist. The local patch
  is `buildScript/lib/core/sing-quic-0.7.2-neko.patch`.
- `TestLiveServerCancelPendingKeepsEstablishedConnection` is opt-in: set
  `HY2_E2E_ADDR=127.0.0.1:24443` with a local Hysteria2 server using password
  `probe-password`. It verifies on a real QUIC session that `CancelPending`
  returns false while a connection is established and that a second dial
  reuses that session (one UDP socket). It is skipped by default.
- `TestTransientLossMatchesDeviceSymptom` is also opt-in with the same env.
  A local UDP relay drops every client-to-server datagram during the first
  5-second call. The call times out after the UDP socket is ready (the phone
  log's shape). After `CancelPending` and restoring the path, an immediate
  fresh call succeeds through a second socket. It demonstrated that transient
  UDP loss alone is sufficient to produce the observed mobile-network stall.

A green probe verifies the handshake-lifecycle contract only; it is not a
substitute for the Android cold-start/real-traffic acceptance tests.

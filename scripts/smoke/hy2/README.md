# Hysteria2 fault-injection fixture

`server.template.json` is a minimal sing-box 1.14.10 Hysteria2 inbound used by the
nightly `Runtime Smoke` workflow. It listens on `127.0.0.1:__HY2_PORT__` with
password `probe-password` and the self-signed `../vmess-tls/cert.pem` test
certificate (CN=localhost, loopback only — not a release credential).

The workflow renders the template, starts `sing-box run -c`, and then runs the
opt-in probes in `libcore/internal/hy2probe` with `HY2_E2E_ADDR=127.0.0.1:<port>`:

- `TestLiveServerCancelPendingKeepsEstablishedConnection` — an established
  session must survive `CancelPending` and be reused.
- `TestTransientLossMatchesDeviceSymptom` — total client→server loss for the
  first 5s call, then `CancelPending` plus a restored path must make the next
  call succeed on a fresh UDP socket.

Without `HY2_E2E_ADDR` those two tests skip, which is what the per-push CI job
does; the nightly job is where the real handshake runs.

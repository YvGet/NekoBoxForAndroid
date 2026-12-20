package hy2probe

import (
	"context"
	"errors"
	"net"
	"net/netip"
	"sync/atomic"
	"testing"
	"time"

	"github.com/sagernet/sing-box/common/tls"
	"github.com/sagernet/sing-box/log"
	"github.com/sagernet/sing-box/option"
	"github.com/sagernet/sing-quic/hysteria2"
	M "github.com/sagernet/sing/common/metadata"
	N "github.com/sagernet/sing/common/network"
)

// countingDialer counts the UDP sockets actually opened by the Hysteria2
// client. A socket is only opened when the client starts a new offer.
type countingDialer struct {
	calls atomic.Int32
}

func (d *countingDialer) DialContext(ctx context.Context, network string, destination M.Socksaddr) (net.Conn, error) {
	d.calls.Add(1)
	return net.DialUDP("udp4", nil, &net.UDPAddr{
		IP:   destination.Addr.AsSlice(),
		Port: int(destination.Port),
	})
}

func (d *countingDialer) ListenPacket(ctx context.Context, destination M.Socksaddr) (net.PacketConn, error) {
	return nil, errors.New("not used")
}

var _ N.Dialer = (*countingDialer)(nil)

type probeClient struct {
	client *hysteria2.Client
	dialer *countingDialer
}

// newProbeClient creates a Hysteria2 client pointing at a local UDP socket
// that never replies. No real server, network or credentials are involved.
func newProbeClient(t *testing.T) *probeClient {
	t.Helper()
	blackhole, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { _ = blackhole.Close() })

	tlsConfig, err := tls.NewSTDClient(context.Background(), log.NewNOPFactory().Logger(), "127.0.0.1",
		option.OutboundTLSOptions{Enabled: true, ServerName: "example.com", Insecure: true})
	if err != nil {
		t.Fatal(err)
	}

	dialer := &countingDialer{}
	destination := M.SocksaddrFrom(netip.AddrFrom4([4]byte{127, 0, 0, 1}), uint16(blackhole.LocalAddr().(*net.UDPAddr).Port))
	client, err := hysteria2.NewClient(hysteria2.ClientOptions{
		Context:       context.Background(),
		Dialer:        dialer,
		Logger:        log.NewNOPFactory().Logger(),
		ServerAddress: destination,
		Password:      "probe-password",
		TLSConfig:     tlsConfig,
		ChromeParrot:  true,
	})
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { _ = client.CloseWithError(errors.New("probe cleanup")) })
	return &probeClient{client: client, dialer: dialer}
}

func (p *probeClient) attempt(timeout time.Duration) error {
	ctx, cancel := context.WithTimeout(context.Background(), timeout)
	defer cancel()
	conn, err := p.client.DialConn(ctx, M.ParseSocksaddr("example.com:80"))
	if conn != nil {
		_ = conn.Close()
	}
	return err
}

func requireDeadline(t *testing.T, err error, label string, started time.Time) {
	t.Helper()
	if err == nil || !errors.Is(err, context.DeadlineExceeded) {
		t.Fatalf("%s: want context deadline exceeded, got %v after %s", label, err, time.Since(started))
	}
}

func waitForCalls(t *testing.T, dialer *countingDialer, want int32) {
	t.Helper()
	deadline := time.Now().Add(time.Second)
	for dialer.calls.Load() != want && time.Now().Before(deadline) {
		time.Sleep(10 * time.Millisecond)
	}
	if got := dialer.calls.Load(); got != want {
		t.Fatalf("opened %d UDP sockets, want %d", got, want)
	}
}

// TestPendingOfferOutlivesCallerTimeout characterizes the shared-offer
// semantics: a waited-on offer survives its caller's context timeout and the
// next caller joins it instead of opening a new UDP socket.
func TestPendingOfferOutlivesCallerTimeout(t *testing.T) {
	probe := newProbeClient(t)

	started := time.Now()
	requireDeadline(t, probe.attempt(250*time.Millisecond), "first attempt", started)
	waitForCalls(t, probe.dialer, 1)

	started = time.Now()
	requireDeadline(t, probe.attempt(250*time.Millisecond), "second attempt", started)
	// The second call did not send a new offer.
	time.Sleep(50 * time.Millisecond)
	if got := probe.dialer.calls.Load(); got != 1 {
		t.Fatalf("second attempt created %d UDP sockets, want 1 (it joined the pending offer)", got)
	}

	if err := probe.client.CloseWithError(errors.New("probe reset")); err != nil {
		t.Fatal(err)
	}
	started = time.Now()
	requireDeadline(t, probe.attempt(250*time.Millisecond), "attempt after CloseWithError", started)
	// No sleep here: CancelPending/CloseWithError must detach the pending offer
	// synchronously so that an immediate retry starts its own UDP socket.
	waitForCalls(t, probe.dialer, 2)
}

// TestCancelPendingStartsFreshOffer is the contract used by the connection
// test: explicitly discard only the pending offer, without CloseWithError,
// then the next attempt must own a fresh UDP socket immediately. It fails on
// the unpatched sing-quic v0.7.2 (no CancelPending method) and passes after
// the pending-only fix.
func TestCancelPendingStartsFreshOffer(t *testing.T) {
	probe := newProbeClient(t)

	started := time.Now()
	requireDeadline(t, probe.attempt(250*time.Millisecond), "initial attempt", started)
	waitForCalls(t, probe.dialer, 1)

	if !probe.client.CancelPending(errors.New("connection test: restart pending handshake")) {
		t.Fatal("CancelPending returned false, want true for an in-flight offer")
	}
	if probe.client.CancelPending(errors.New("no pending offer")) {
		t.Fatal("second CancelPending returned true, want false")
	}

	started = time.Now()
	requireDeadline(t, probe.attempt(250*time.Millisecond), "fresh attempt", started)
	waitForCalls(t, probe.dialer, 2)
}

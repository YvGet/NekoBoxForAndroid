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

func TestPendingOfferOutlivesCallerTimeout(t *testing.T) {
	// A bound socket that never replies. It keeps the QUIC handshake pending
	// without depending on any real server, network or credentials.
	blackhole, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	if err != nil {
		t.Fatal(err)
	}
	defer blackhole.Close()

	tlsConfig, err := tls.NewSTDClient(context.Background(), log.NewNOPFactory().Logger(), "127.0.0.1",
		option.OutboundTLSOptions{Enabled: true, ServerName: "example.com", Insecure: true})
	if err != nil {
		t.Fatal(err)
	}

	dialer := &countingDialer{}
	destination := M.SocksaddrFrom(netipAddr(127, 0, 0, 1), uint16(blackhole.LocalAddr().(*net.UDPAddr).Port))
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
	defer client.CloseWithError(errors.New("probe cleanup"))

	attempt := func(timeout time.Duration) error {
		ctx, cancel := context.WithTimeout(context.Background(), timeout)
		defer cancel()
		conn, err := client.DialConn(ctx, M.ParseSocksaddr("example.com:80"))
		if conn != nil {
			conn.Close()
		}
		return err
	}

	start := time.Now()
	err = attempt(250 * time.Millisecond)
	if err == nil || !errors.Is(err, context.DeadlineExceeded) {
		t.Fatalf("first attempt: want context deadline exceeded, got %v after %s", err, time.Since(start))
	}
	waitForCalls(t, dialer, 1)

	start = time.Now()
	err = attempt(250 * time.Millisecond)
	if err == nil || !errors.Is(err, context.DeadlineExceeded) {
		t.Fatalf("second attempt: want context deadline exceeded, got %v after %s", err, time.Since(start))
	}
	// This is the regression: the second call joins the first pending offer;
	// no new UDP socket is opened and the timed-out offer stays alive.
	time.Sleep(50 * time.Millisecond)
	if got := dialer.calls.Load(); got != 1 {
		t.Fatalf("second attempt created %d UDP sockets, want 1 (it joined the pending offer)", got)
	}

	client.CloseWithError(errors.New("probe reset"))
	// completeOffer clears c.pending on its own goroutine; wait for it to
	// process the discard before starting the next offer.
	time.Sleep(100 * time.Millisecond)

	start = time.Now()
	err = attempt(250 * time.Millisecond)
	if err == nil || !errors.Is(err, context.DeadlineExceeded) {
		t.Fatalf("third attempt: want context deadline exceeded, got %v after %s", err, time.Since(start))
	}
	waitForCalls(t, dialer, 2)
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

func netipAddr(a, b, c, d byte) netip.Addr {
	return netip.AddrFrom4([4]byte{a, b, c, d})
}

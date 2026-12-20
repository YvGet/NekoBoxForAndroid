package hy2probe

import (
	"context"
	"errors"
	"log"
	"net"
	"net/netip"
	"os"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/sagernet/sing-box/common/tls"
	boxlog "github.com/sagernet/sing-box/log"
	"github.com/sagernet/sing-box/option"
	"github.com/sagernet/sing-quic/hysteria2"
	M "github.com/sagernet/sing/common/metadata"
)

// lossyUDPProxy sits between one Hysteria2 client and the local test server.
// While blocked is true it drops every client-to-server datagram, which is the
// packet-loss shape suggested by the device log (UDP socket ready, no auth
// completion for 5 seconds).
type lossyUDPProxy struct {
	front *net.UDPConn
	back  *net.UDPConn

	blocked   atomic.Bool
	dropped   atomic.Int32
	forwarded atomic.Int32

	clientsAccess sync.Mutex
	clients       map[string]*net.UDPAddr
}

func newLossyUDPProxy(t *testing.T, target *net.UDPAddr) *lossyUDPProxy {
	t.Helper()
	front, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	if err != nil {
		t.Fatal(err)
	}
	back, err := net.DialUDP("udp4", nil, target)
	if err != nil {
		front.Close()
		t.Fatal(err)
	}
	p := &lossyUDPProxy{front: front, back: back, clients: make(map[string]*net.UDPAddr)}
	t.Cleanup(func() {
		_ = front.Close()
		_ = back.Close()
	})
	go p.clientToServer()
	go p.serverToClient()
	return p
}

func (p *lossyUDPProxy) address() M.Socksaddr {
	addr := p.front.LocalAddr().(*net.UDPAddr)
	return M.SocksaddrFrom(netip.AddrFrom4([4]byte{127, 0, 0, 1}), uint16(addr.Port))
}

func (p *lossyUDPProxy) clientToServer() {
	buf := make([]byte, 65535)
	for {
		n, addr, err := p.front.ReadFromUDP(buf)
		if err != nil {
			return
		}
		p.clientsAccess.Lock()
		p.clients[addr.String()] = addr
		p.clientsAccess.Unlock()
		if p.blocked.Load() {
			p.dropped.Add(1)
			continue
		}
		p.forwarded.Add(1)
		_, _ = p.back.Write(buf[:n])
	}
}

func (p *lossyUDPProxy) serverToClient() {
	buf := make([]byte, 65535)
	for {
		n, err := p.back.Read(buf)
		if err != nil {
			return
		}
		p.clientsAccess.Lock()
		for _, addr := range p.clients {
			_, _ = p.front.WriteToUDP(buf[:n], addr)
		}
		p.clientsAccess.Unlock()
	}
}

// TestTransientLossMatchesDeviceSymptom is opt-in (HY2_E2E_ADDR). It starts
// with a temporary total loss on the client->server path: the first 5s call
// times out after UDP socket creation, exactly like the phone log. After
// CancelPending and restoring the path, the immediate fresh call succeeds.
func TestTransientLossMatchesDeviceSymptom(t *testing.T) {
	serverAddress := os.Getenv("HY2_E2E_ADDR")
	if serverAddress == "" {
		t.Skip("set HY2_E2E_ADDR to run against the local Hysteria2 server")
	}
	target, err := net.ResolveUDPAddr("udp4", serverAddress)
	if err != nil {
		t.Fatal(err)
	}
	proxy := newLossyUDPProxy(t, target)
	proxy.blocked.Store(true)

	tlsConfig, err := tls.NewSTDClient(context.Background(), boxlog.NewNOPFactory().Logger(), "localhost",
		option.OutboundTLSOptions{Enabled: true, ServerName: "localhost", Insecure: true})
	if err != nil {
		t.Fatal(err)
	}
	dialer := &countingDialer{}
	client, err := hysteria2.NewClient(hysteria2.ClientOptions{
		Context:       context.Background(),
		Dialer:        dialer,
		Logger:        boxlog.NewNOPFactory().Logger(),
		ServerAddress: proxy.address(),
		Password:      "probe-password",
		TLSConfig:     tlsConfig,
		ChromeParrot:  true,
	})
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { _ = client.CloseWithError(errors.New("loss test cleanup")) })

	firstStarted := time.Now()
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	_, firstErr := client.DialConn(ctx, M.ParseSocksaddr("example.com:80"))
	cancel()
	_ = firstErr
	if firstErr == nil || !errors.Is(firstErr, context.DeadlineExceeded) {
		t.Fatalf("first dial want deadline exceeded after loss, got %v", firstErr)
	}
	if elapsed := time.Since(firstStarted); elapsed < 4*time.Second {
		t.Fatalf("loss timeout happened too early: %s", elapsed)
	}
	if !client.CancelPending(errors.New("connection test: restart pending handshake")) {
		t.Fatal("CancelPending found no pending offer after the lost handshake")
	}
	droppedAtTimeout := proxy.dropped.Load()
	if droppedAtTimeout == 0 {
		t.Fatal("the proxy dropped no client datagrams during the failure")
	}
	log.Printf("loss probe: dropped %d client datagrams; restoring path", droppedAtTimeout)

	proxy.blocked.Store(false)
	secondStarted := time.Now()
	ctx, cancel = context.WithTimeout(context.Background(), 5*time.Second)
	conn, secondErr := client.DialConn(ctx, M.ParseSocksaddr("example.com:80"))
	cancel()
	if secondErr != nil {
		t.Fatalf("fresh dial after cleanup failed: %v (after %s)", secondErr, time.Since(secondStarted))
	}
	_ = conn.Close()
	t.Logf("first attempt: 5s timeout with %d datagrams dropped; immediate fresh attempt succeeded in %s (%d UDP sockets)",
		droppedAtTimeout, time.Since(secondStarted), dialer.calls.Load())
}

package hy2probe

import (
	"context"
	"errors"
	"net"
	"os"
	"testing"
	"time"

	"github.com/sagernet/sing-box/common/tls"
	"github.com/sagernet/sing-box/log"
	"github.com/sagernet/sing-box/option"
	"github.com/sagernet/sing-quic/hysteria2"
	M "github.com/sagernet/sing/common/metadata"
)

// TestLiveServerCancelPendingKeepsEstablishedConnection is an opt-in probe
// against a real local Hysteria2 server. Set HY2_E2E_ADDR=127.0.0.1:24443 to
// run it. It verifies that CancelPending returns false while a connection is
// already established and that the next dial reuses that established session.
func TestLiveServerCancelPendingKeepsEstablishedConnection(t *testing.T) {
	address := os.Getenv("HY2_E2E_ADDR")
	if address == "" {
		t.Skip("set HY2_E2E_ADDR to run against a local Hysteria2 server")
	}
	serverAddress := M.ParseSocksaddr(address)
	tlsConfig, err := tls.NewSTDClient(context.Background(), log.NewNOPFactory().Logger(), "localhost",
		option.OutboundTLSOptions{Enabled: true, ServerName: "localhost", Insecure: true})
	if err != nil {
		t.Fatal(err)
	}
	dialer := &countingDialer{}
	client, err := hysteria2.NewClient(hysteria2.ClientOptions{
		Context:       context.Background(),
		Dialer:        dialer,
		Logger:        log.NewNOPFactory().Logger(),
		ServerAddress: serverAddress,
		Password:      "probe-password",
		TLSConfig:     tlsConfig,
		ChromeParrot:  true,
	})
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { _ = client.CloseWithError(errors.New("probe cleanup")) })

	dial := func() net.Conn {
		ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		defer cancel()
		conn, dialErr := client.DialConn(ctx, M.ParseSocksaddr("example.com:80"))
		if dialErr != nil {
			t.Fatalf("dial live Hysteria2 server: %v", dialErr)
		}
		return conn
	}

	first := dial()
	defer first.Close()
	if client.CancelPending(errors.New("connection test: restart pending handshake")) {
		t.Fatal("CancelPending reported a pending offer while a connection is established")
	}
	second := dial()
	second.Close()
	if got := dialer.calls.Load(); got != 1 {
		t.Fatalf("established session was not reused: opened %d UDP sockets, want 1", got)
	}
}

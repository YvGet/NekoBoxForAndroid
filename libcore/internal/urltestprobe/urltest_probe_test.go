package urltestprobe

import (
	"net/http"
	"net/http/httptest"
	"sync/atomic"
	"testing"
	"time"

	"github.com/matsuridayo/libneko/speedtest"
	"github.com/sagernet/sing-box/boxapi"
)

// The old boxapi client capped every URL test at three seconds for TLS and
// response headers, independently of the caller's (previously 3s, then 5s)
// context. The connection test must have a single owner for its budget.
func TestProxyHttpClientDoesNotOverrideCallerTimeout(t *testing.T) {
	client := boxapi.CreateProxyHttpClient(nil, nil)
	transport, ok := client.Transport.(*http.Transport)
	if !ok {
		t.Fatalf("unexpected transport type %T", client.Transport)
	}
	if transport.TLSHandshakeTimeout != 0 || transport.ResponseHeaderTimeout != 0 {
		t.Fatalf("hidden client timeouts: tls=%s responseHeader=%s", transport.TLSHandshakeTimeout, transport.ResponseHeaderTimeout)
	}
}

func TestSingleRequestModeMakesExactlyOneGet(t *testing.T) {
	var requests atomic.Int32
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		requests.Add(1)
		w.WriteHeader(http.StatusNoContent)
	}))
	defer server.Close()

	client := boxapi.CreateProxyHttpClient(nil, nil)
	latency, err := speedtest.UrlTest(client, server.URL, 5_000, speedtest.UrlTestStandard_FisrtHandshake)
	if err != nil {
		t.Fatal(err)
	}
	if got := requests.Load(); got != 1 {
		t.Fatalf("single-request connection test sent %d requests, want 1", got)
	}
	if latency < 0 {
		t.Fatalf("negative latency: %d", latency)
	}
}

// A 3.2s response used to fail inside boxapi's fixed 3s ResponseHeaderTimeout
// even though the caller allowed 5s. The transport must now obey the context.
func TestResponseHeaderWaitIsGovernedByCallerContext(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		time.Sleep(3_200 * time.Millisecond)
		w.WriteHeader(http.StatusNoContent)
	}))
	defer server.Close()

	client := boxapi.CreateProxyHttpClient(nil, nil)
	if _, err := speedtest.UrlTest(client, server.URL, 5_000, speedtest.UrlTestStandard_FisrtHandshake); err != nil {
		t.Fatalf("3.2s response failed inside 5s caller timeout: %v", err)
	}
}

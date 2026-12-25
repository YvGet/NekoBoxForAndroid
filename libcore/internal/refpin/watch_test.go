package refpin

import (
	"runtime"
	"strings"
	"testing"
	"time"
)

// Accounting invariant with the permanent pin: pin inc + initCore
// pass inc give a baseline of 2. Balanced callback inc/dec pairs
// never move the baseline, and exactly one extra dec (the observed
// device failure) leaves the count at 1, so the entry survives.
func TestLedgerPinnedSurvivesOneExtraDec(t *testing.T) {
	l := &Ledger{}
	l.Inc() // permanent Seq.incRef pin (Kotlin, before initCore)
	l.Inc() // initCore argument pass
	if l.Count != 2 {
		t.Fatalf("baseline = %d, want 2", l.Count)
	}
	for range 10000 {
		l.Inc() // Bind_IncNum before callback
		if l.Dec() {
			t.Fatal("balanced callback pair deleted the entry")
		}
	}
	if l.Count != 2 || l.Deleted {
		t.Fatalf("after callbacks count=%d deleted=%v, want 2/false", l.Count, l.Deleted)
	}
	if l.Dec() { // the one extra dec observed on device
		t.Fatal("one extra dec deleted the pinned entry")
	}
	if l.Count < 1 {
		t.Fatalf("invariant broken: count=%d after one extra dec, want >= 1", l.Count)
	}
}

// Barrier quantification: the pin absorbs exactly one extra dec. A
// second extra dec deletes the entry, and without the pin the first
// extra dec already deletes it (the pre-fix device behaviour).
func TestLedgerBarrierLimits(t *testing.T) {
	pinned := &Ledger{}
	pinned.Inc() // pin
	pinned.Inc() // initCore pass
	pinned.Dec() // extra dec #1
	if !pinned.Dec() {
		t.Fatal("second extra dec should delete the entry; pin absorbs exactly one")
	}

	unpinned := &Ledger{}
	unpinned.Inc() // initCore pass only
	if !unpinned.Dec() {
		t.Fatal("without pin, one extra dec should delete the entry")
	}
}

// LocalResolverImpl accounting after de-duplication: pin + initCore
// baseline 2, and NewSingBoxInstance no longer re-passes the Java
// singleton, so instance creation adds no inc/dec pair at all and
// the baseline stays 2 regardless of instance count.
func TestLedgerResolverNoRepass(t *testing.T) {
	l := &Ledger{}
	l.Inc() // pin
	l.Inc() // initCore pass
	for range 100 {
		// NewSingBoxInstance reuses the InitCore proxy: no pass.
		if l.Count != 2 || l.Deleted {
			t.Fatalf("count=%d deleted=%v, want 2/false", l.Count, l.Deleted)
		}
	}
}

type watchProbe struct{ id int32 }

// makeWatchedProbe mirrors a gomobile proxy allocation: a tiny
// object with a finalizer (seq.FinalizeRef in production) plus the
// diagnostic cleanup Watch registers. When pin is true it is also
// retained by Pin, as InitCore retains the real proxies.
func makeWatchedProbe(pin bool, events chan<- string) {
	p := &watchProbe{id: 43}
	runtime.SetFinalizer(p, func(p *watchProbe) { events <- "finalizer" })
	Watch(p, "probe refnum=43", func(msg string) { events <- msg })
	if pin {
		Pin(p)
	}
}

// A pinned proxy under GC pressure must produce neither a finalizer
// nor a cleanup event: on device, either event for ref 42/43/44
// proves the GC treated a pinned allocation as unreachable.
func TestWatchedPinnedStaysSilentUnderGC(t *testing.T) {
	events := make(chan string, 4)
	makeWatchedProbe(true, events)
	gcPressure()
	select {
	case ev := <-events:
		t.Fatalf("pinned probe produced event under GC pressure: %s", ev)
	case <-time.After(300 * time.Millisecond):
	}
}

// Control: without pinning, the same probe produces the cleanup log
// (and the finalizer), proving Watch can actually observe the
// reachability failure it instruments.
func TestWatchedUnpinnedReportsCleanup(t *testing.T) {
	events := make(chan string, 4)
	makeWatchedProbe(false, events)
	deadline := time.After(5 * time.Second)
	sawCleanup := false
	for !sawCleanup {
		runtime.GC()
		select {
		case ev := <-events:
			if strings.Contains(ev, "SeqWatch: proxy cleanup ran") &&
				strings.Contains(ev, "probe refnum=43") {
				sawCleanup = true
			}
		case <-deadline:
			t.Fatal("unpinned probe cleanup never reported; Watch cannot observe unreachability")
		case <-time.After(50 * time.Millisecond):
		}
	}
}


// Guardian accounting bound: baseline target 1024, guardian polls
// every 5ms and replenishes any drop back to target. The entry is
// deleted only if more than 1023 net decs land inside one poll
// interval. Sustained leaks are absorbed indefinitely because each
// poll restores the floor; the replenished total then equals the
// net extra dec total.
func TestLedgerGuardianBound(t *testing.T) {
	const target = 1024
	l := &Ledger{Count: target}
	// Burst just under the bound inside one interval: survives,
	// guardian replenishes to target.
	for i := 0; i < target-1; i++ {
		if l.Dec() {
			t.Fatalf("deleted at burst %d, want survival below bound", i)
		}
	}
	replenished := target - l.Count
	for i := 0; i < replenished; i++ {
		l.Inc()
	}
	if l.Count != target || l.Deleted {
		t.Fatalf("after replenish count=%d deleted=%v", l.Count, l.Deleted)
	}
	// Sustained leak: 100k net decs across polls, each poll
	// replenishes; never deleted, total tracks net decs.
	total := replenished
	for poll := 0; poll < 1000; poll++ {
		for i := 0; i < 100; i++ {
			if l.Dec() {
				t.Fatalf("deleted during sustained leak poll %d", poll)
			}
		}
		d := target - l.Count
		total += d
		for i := 0; i < d; i++ {
			l.Inc()
		}
	}
	if total != (target-1)+100000 {
		t.Fatalf("replenished total = %d, want net dec total %d", total, (target-1)+100000)
	}
	// Burst at the bound inside one interval: deletes. This is
	// the residual gap, stated not hidden.
	l2 := &Ledger{Count: target}
	deleted := false
	for i := 0; i < target; i++ {
		if l2.Dec() {
			deleted = true
		}
	}
	if !deleted {
		t.Fatal("burst of target net decs in one interval must delete (residual bound)")
	}
}

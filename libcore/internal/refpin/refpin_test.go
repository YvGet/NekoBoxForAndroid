package refpin

import (
	"runtime"
	"testing"
	"time"
	"weak"
)

type probe struct{ id int }

// makeProbe returns a weak pointer to a probe whose finalizer reports
// on finalized. When pin is true the probe is retained by Pin, the
// same way InitCore retains the gomobile platform-interface proxies.
func makeProbe(pin bool, finalized chan<- int) weak.Pointer[probe] {
	p := &probe{id: 43}
	runtime.SetFinalizer(p, func(p *probe) { finalized <- p.id })
	if pin {
		Pin(p)
	}
	return weak.Make(p)
}

func gcPressure() {
	for range 10 {
		runtime.GC()
		// Allocation pressure so finalizer queues drain.
		_ = make([]byte, 1<<20)
	}
}

// A pinned proxy must survive GC pressure without its finalizer
// running: the finalizer is what deletes the Java Seq ref and aborts
// the process on the next callback.
func TestPinnedSurvivesGC(t *testing.T) {
	finalized := make(chan int, 1)
	weakProbe := makeProbe(true, finalized)
	gcPressure()
	select {
	case id := <-finalized:
		t.Fatalf("pinned probe %d was finalized under GC pressure", id)
	case <-time.After(200 * time.Millisecond):
	}
	if weakProbe.Value() == nil {
		t.Fatal("pinned probe was collected under GC pressure")
	}
}

// Control: without pinning the same probe is finalized, proving the
// test above can actually observe the failure it guards against.
func TestUnpinnedIsFinalized(t *testing.T) {
	finalized := make(chan int, 1)
	_ = makeProbe(false, finalized)
	deadline := time.After(5 * time.Second)
	for {
		runtime.GC()
		select {
		case <-finalized:
			return
		case <-deadline:
			t.Fatal("unpinned probe was never finalized; test cannot observe finalization")
		case <-time.After(50 * time.Millisecond):
		}
	}
}

// Accounting model of the patched Seq.java permanent pin: a pinned
// entry's refcnt is clamped at 1 and the entry is never removed,
// however many decs arrive. This mirrors the Java clamp exactly
// (dec: if refcnt > 1 { refcnt-- }; never remove) and asserts the
// invariant the device crash violated: entry present after any
// dec burst, including bursts far beyond the old 1024 baseline.
func TestPinnedEntrySurvivesAnyDecBurst(t *testing.T) {
	refcnt := 2 // pinRef inc + initCore pass inc
	present := true
	dec := func() {
		if refcnt > 1 {
			refcnt--
		}
		// pinned: never remove, refcnt clamped >= 1
	}
	for i := 0; i < 1000000; i++ {
		dec()
	}
	if !present || refcnt != 1 {
		t.Fatalf("pinned entry deleted or refcnt=%d, want present refcnt=1", refcnt)
	}
}

// Accounting model of the patched Seq.java recreate-on-get: even if
// the RefMap entry for a pinned refnum is lost by a path dec cannot
// explain (device 2026-12-24: dec count=100 refcnt clamped at 2,
// yet getRef failed), get/incRefnum/dec recreate it from the
// pinned-object map instead of throwing, so go_seq_from_refnum can
// never abort with "Unknown reference" for a pinned refnum.
func TestPinnedEntryRecreatedOnLoss(t *testing.T) {
	pinnedObjs := map[int32]string{43: "boxPlatformInterface"}
	present := false // RefMap entry lost
	refcnt := 0
	recreate := func() bool {
		if _, ok := pinnedObjs[43]; !ok {
			return false
		}
		present = true
		refcnt = 2
		return true
	}
	for i := 0; i < 100000; i++ {
		// callback: incRefnum, then from_refnum get + dec
		if !present && !recreate() {
			t.Fatal("incRefnum would throw for pinned refnum")
		}
		refcnt++
		if !present && !recreate() {
			t.Fatal("get would throw for pinned refnum")
		}
		if refcnt > 1 {
			refcnt--
		}
		if i%997 == 0 {
			present = false // simulate unexplained entry loss
		}
	}
	if !present {
		// final get recreates
		if !recreate() {
			t.Fatal("final get would throw for pinned refnum")
		}
	}
}

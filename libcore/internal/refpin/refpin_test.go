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

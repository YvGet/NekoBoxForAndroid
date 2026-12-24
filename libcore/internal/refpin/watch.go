package refpin

import "runtime"

// Watch registers a runtime cleanup on ptr that reports through logf
// if the allocation ever becomes unreachable. It is diagnostic
// instrumentation for the Seq ref crash: a gomobile proxy allocation
// (a seq.Ref) carries seq.FinalizeRef as its finalizer, and that
// finalizer is the suspected source of the one extra tracker dec
// that deleted ref 43 on device. A cleanup is independent of the
// finalizer (it does not replace it) and runs on the same
// reachability determination, so:
//
//   - cleanup log present: the GC considered the pinned proxy
//     unreachable despite the process-lifetime pin, which is the
//     smoking gun for the finalizer hypothesis;
//   - refcnt drop observed on the Java side with no cleanup log:
//     the extra dec did not come from this proxy allocation's
//     finalizer (e.g. a second FromRefNum proxy for the same refnum
//     was finalized, or another dec path exists).
//
// The info string must not reference ptr; it is the only thing the
// cleanup captures.
func Watch[T any](ptr *T, info string, logf func(string)) {
	runtime.AddCleanup(ptr, func(info string) {
		logf("SeqWatch: proxy cleanup ran (allocation unreachable): " + info)
	}, info)
}

// Ledger models one Java Seq tracker entry (go/Seq.java RefTracker)
// for accounting assertions: inc raises the count, dec lowers it and
// deletes the entry when the count reaches zero or below, after
// which any callback through the refnum aborts the process with
// "Unknown reference".
type Ledger struct {
	Count   int
	Deleted bool
}

// Inc models Seq.incRef / incRefnum for an existing entry.
func (l *Ledger) Inc() {
	l.Count++
}

// Dec models Seq.decRef. It returns true if this dec deleted the
// entry.
func (l *Ledger) Dec() bool {
	l.Count--
	if l.Count <= 0 {
		l.Deleted = true
		return true
	}
	return false
}

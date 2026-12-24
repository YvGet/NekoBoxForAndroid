package libcore

import (
	"fmt"
	"libcore/internal/refpin"
	"log"
	"reflect"
	"sync/atomic"
	"unsafe"

	"golang.org/x/mobile/bind/seq"
)

// SeqWatch instrumentation for the ref 43 "Unknown reference" crash.
//
// What it covers: whether the exact gomobile proxy allocations handed
// to InitCore (and each LocalResolverImpl proxy handed to
// NewSingBoxInstance) ever become unreachable to the Go GC while
// pinned. A runtime cleanup is registered on the proxy allocation
// itself; it does not replace seq.FinalizeRef, so if the suspected
// finalizer dec happens, the cleanup log line appears in the same GC
// cycle and names the interface and refnum.
//
// What it cannot cover: a dec that does not come from these
// allocations' finalizers, e.g. a second FromRefNum proxy for the
// same refnum created inside generated code and finalized, or a
// duplicate decRef call. That case is separated by the Java-side
// refcnt watcher (SeqRefWatcher): refcnt baseline drop with no
// SeqWatch cleanup line means the dec came from elsewhere; cleanup
// line plus refcnt drop means this allocation was finalized despite
// the pin. Neither watcher intercepts individual callback inc/dec
// pairs, which are balanced and would flood the log; only baseline
// changes, first observations and anomalies are logged.

var (
	seqWatchInitCoreCalls   atomic.Int64
	seqWatchInstanceCalls   atomic.Int64
	seqWatchSkippedReported atomic.Bool
)

// watchSeqProxy registers the cleanup diagnostic on one gomobile
// proxy. The generated proxy type is a defined type with underlying
// seq.Ref (type proxylibcore_X seq.Ref), so the interface value's
// data pointer is the *seq.Ref allocation that carries the
// FinalizeRef finalizer. Any shape mismatch is logged once and the
// watch is skipped rather than risking the process.
func watchSeqProxy(name string, iface any) {
	v := reflect.ValueOf(iface)
	if v.Kind() != reflect.Pointer || v.IsNil() ||
		v.Type().Elem().Size() != unsafe.Sizeof(seq.Ref{}) {
		if seqWatchSkippedReported.CompareAndSwap(false, true) {
			log.Printf("SeqWatch: unexpected proxy shape for %s (%T), watch skipped", name, iface)
		}
		return
	}
	ref := (*seq.Ref)(v.UnsafePointer())
	info := fmt.Sprintf("name=%s refnum=%d ptr=%p", name, ref.Bind_Num, ref)
	log.Printf("SeqWatch: watching proxy %s", info)
	refpin.Watch(ref, info, func(msg string) { log.Print(msg) })
}

// watchInitCoreInterfaces is called once per InitCore invocation. The
// call count itself is evidence: a second InitCore would create a
// second set of proxies for the same refnums (candidate mechanism
// (a) in the investigation report).
func watchInitCoreInterfaces(if1 NB4AInterface, if2 BoxPlatformInterface, if3 LocalDNSTransport) {
	n := seqWatchInitCoreCalls.Add(1)
	log.Printf("SeqWatch: InitCore call #%d", n)
	watchSeqProxy("nb4aInterface", if1)
	watchSeqProxy("boxPlatformInterface", if2)
	watchSeqProxy("localResolver", if3)
}

// watchInstanceResolver watches each LocalResolverImpl proxy created
// by a NewSingBoxInstance pass. Unlike the InitCore proxies these
// are expected to be finalized after the instance is discarded (the
// pass inc and the finalizer dec balance), so a cleanup line here is
// accounting evidence, not an anomaly by itself.
func watchInstanceResolver(localTransport LocalDNSTransport) {
	n := seqWatchInstanceCalls.Add(1)
	log.Printf("SeqWatch: NewSingBoxInstance call #%d", n)
	watchSeqProxy(fmt.Sprintf("localResolver-instance-%d", n), localTransport)
}

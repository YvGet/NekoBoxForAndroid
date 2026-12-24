package libcore

import (
	"fmt"
	"libcore/internal/refpin"
	"log"
	"reflect"
	"runtime"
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
// Java SeqPin logcat lines: pinned dec count rising with no
// SeqWatch cleanup line means the dec came from elsewhere. Neither watcher intercepts individual callback inc/dec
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
	// Process-lifetime proxies must never run seq.FinalizeRef: it
	// decs the Java tracker. The Java side permanently pins these
	// refnums (Seq.pinRef), so deletion is impossible regardless;
	// clearing the finalizer removes the dec source itself. The
	// AddCleanup watch below is separate and still reports if the
	// allocation ever becomes unreachable.
	runtime.SetFinalizer(ref, nil)
	log.Printf("SeqWatch: watching proxy %s (finalizer cleared)", info)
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

// countingBoxPlatform wraps the BoxPlatformInterface proxy with
// exact per-method callback counters. Reconciling the Java SeqPin
// pinned-dec count (logcat) against these counts identifies which
// callback path leaks decs. Counts are logged at 1/10/100/1000 and
// every 10000 thereafter per method.
type countingBoxPlatform struct {
	BoxPlatformInterface
	counts [8]atomic.Int64
}

var boxCallbackNames = [8]string{
	"AutoDetectInterfaceControl", "OpenTun", "UseProcFS",
	"FindConnectionOwner", "PackageNameByUid", "UIDByPackageName",
	"WIFIState", "GetInterfaces",
}

func (c *countingBoxPlatform) count(i int) {
	n := c.counts[i].Add(1)
	if n == 1 || n == 10 || n == 100 || n == 1000 || n%10000 == 0 {
		log.Printf("SeqWatch: callback %s count=%d", boxCallbackNames[i], n)
	}
}

func (c *countingBoxPlatform) AutoDetectInterfaceControl(fd int32) error {
	c.count(0)
	return c.BoxPlatformInterface.AutoDetectInterfaceControl(fd)
}

func (c *countingBoxPlatform) OpenTun(a, b string) (int, error) {
	c.count(1)
	return c.BoxPlatformInterface.OpenTun(a, b)
}

func (c *countingBoxPlatform) UseProcFS() bool {
	c.count(2)
	return c.BoxPlatformInterface.UseProcFS()
}

func (c *countingBoxPlatform) FindConnectionOwner(ipProtocol int32, sourceAddress string, sourcePort int32, destinationAddress string, destinationPort int32) (int32, error) {
	c.count(3)
	return c.BoxPlatformInterface.FindConnectionOwner(ipProtocol, sourceAddress, sourcePort, destinationAddress, destinationPort)
}

func (c *countingBoxPlatform) PackageNameByUid(uid int32) (string, error) {
	c.count(4)
	return c.BoxPlatformInterface.PackageNameByUid(uid)
}

func (c *countingBoxPlatform) UIDByPackageName(packageName string) (int32, error) {
	c.count(5)
	return c.BoxPlatformInterface.UIDByPackageName(packageName)
}

func (c *countingBoxPlatform) WIFIState() string {
	c.count(6)
	return c.BoxPlatformInterface.WIFIState()
}

func (c *countingBoxPlatform) GetInterfaces() (string, error) {
	c.count(7)
	return c.BoxPlatformInterface.GetInterfaces()
}

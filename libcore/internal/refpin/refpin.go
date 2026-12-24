// Package refpin keeps gomobile proxies for Java platform interfaces
// reachable for the process lifetime.
//
// A gomobile proxy for a Java-implemented interface carries a
// finalizer (seq.FinalizeRef) that decrements the Java Seq tracker
// count; at zero the tracker deletes the ref and the next callback
// into Java aborts the process with "go/Seq Unknown reference".
// Pinning the proxies in a package-level slice keeps them reachable
// so the finalizer never runs. The Java side additionally takes one
// permanent Seq.incRef count per process-lifetime interface (see
// SagerNet.onCreate), so even a stray finalizer decrement cannot
// reach zero.
package refpin

var pinned []any

// Pin retains values for the process lifetime. It is intended to be
// called once at core initialization with the platform interfaces;
// it deliberately never releases them.
func Pin(values ...any) {
	pinned = append(pinned, values...)
}

// Len reports how many values have been pinned. It exists so tests
// and diagnostics can observe the pin set without exposing it.
func Len() int {
	return len(pinned)
}

package libcore

import (
	"testing"

	"github.com/sagernet/sing/common/control"
)

func TestMonitorNoNetworkClearsAndFires(t *testing.T) {
	m := &platformDefaultInterfaceMonitor{}
	var fired []*control.Interface
	m.RegisterCallback(func(iface *control.Interface, flags int) {
		fired = append(fired, iface)
	})
	m.UpdateDefaultInterface("", -1)
	if m.DefaultInterface() != nil {
		t.Fatal("expected nil default interface")
	}
	if len(fired) != 1 || fired[0] != nil {
		t.Fatalf("expected one nil callback, got %v", fired)
	}
}

func TestMonitorLookupFailureKeepsPrevious(t *testing.T) {
	m := &platformDefaultInterfaceMonitor{}
	previous := &control.Interface{Name: "wlan0", Index: 3}
	m.defaultInterface = previous
	m.initialized = true
	fired := 0
	m.RegisterCallback(func(iface *control.Interface, flags int) { fired++ })
	// No networkManager: resolution fails, previous value must survive.
	m.UpdateDefaultInterface("rmnet0", 7)
	if m.DefaultInterface() != previous {
		t.Fatal("lookup failure must keep the previous interface")
	}
	if fired != 0 {
		t.Fatal("no callback expected on lookup failure")
	}
}

func TestMonitorUnregisterStopsCallbacks(t *testing.T) {
	m := &platformDefaultInterfaceMonitor{}
	fired := 0
	element := m.RegisterCallback(func(iface *control.Interface, flags int) { fired++ })
	m.UnregisterCallback(element)
	m.UpdateDefaultInterface("", -1)
	if fired != 0 {
		t.Fatal("unregistered callback must not fire")
	}
}

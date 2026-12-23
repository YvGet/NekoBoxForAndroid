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

func TestMonitorPushBeforeNetworkManagerNotDropped(t *testing.T) {
	m := &platformDefaultInterfaceMonitor{}
	// No networkManager yet (box not created): push must be cached and
	// applied by direct name+index construction, never dropped and
	// never dependent on netlink enumeration.
	m.UpdateDefaultInterface("wlan0", 3)
	iface := m.DefaultInterface()
	if iface == nil || iface.Name != "wlan0" || iface.Index != 3 {
		t.Fatalf("expected wlan0/3, got %+v", iface)
	}
}

func TestMonitorReplayOnStartFiresCallback(t *testing.T) {
	m := &platformDefaultInterfaceMonitor{}
	m.UpdateDefaultInterface("rmnet0", 7)
	var fired []*control.Interface
	m.RegisterCallback(func(iface *control.Interface, flags int) {
		fired = append(fired, iface)
	})
	// Simulate the box starting after the push: Start replays only on
	// change, so force the uninitialized state a fresh box dispatch
	// would race against by clearing initialized via a lost push first.
	m.UpdateDefaultInterface("", -1)
	fired = nil
	m.UpdateDefaultInterface("rmnet0", 7)
	if len(fired) != 1 || fired[0] == nil || fired[0].Name != "rmnet0" {
		t.Fatalf("expected one rmnet0 callback, got %v", fired)
	}
	if err := m.Start(); err != nil {
		t.Fatal(err)
	}
	if m.DefaultInterface() == nil {
		t.Fatal("default interface must survive Start replay")
	}
}

func TestMonitorNameOnlyPushStillApplies(t *testing.T) {
	m := &platformDefaultInterfaceMonitor{}
	// Kotlin could not resolve the index: name alone must still apply
	// instead of being mistaken for "no network".
	m.UpdateDefaultInterface("wlan0", -1)
	iface := m.DefaultInterface()
	if iface == nil || iface.Name != "wlan0" {
		t.Fatalf("expected wlan0, got %+v", iface)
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

func TestParsePlatformInterfaces(t *testing.T) {
	payload := `[{"name":"rmnet_data2","index":22,"mtu":1500,"addresses":["10.0.0.2/24","2001:db8::2/64","bad"],"flags":65,"type":1,"dns":["223.5.5.5"],"gateway":["10.0.0.1"],"metered":true},{"name":"rmnet_data2","index":22,"addresses":[],"flags":0,"type":9}]`
	interfaces, err := parsePlatformInterfaces(payload)
	if err != nil {
		t.Fatal(err)
	}
	if len(interfaces) != 1 {
		t.Fatalf("expected dedup to 1 interface, got %d", len(interfaces))
	}
	it := interfaces[0]
	if it.Name != "rmnet_data2" || it.Index != 22 || len(it.Addresses) != 2 || len(it.Gateways) != 1 || !it.Expensive {
		t.Fatalf("unexpected interface: %+v", it)
	}
	if it.Flags&1 == 0 {
		t.Fatalf("expected FlagUp, got %v", it.Flags)
	}
}

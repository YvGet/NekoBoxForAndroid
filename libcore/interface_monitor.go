package libcore

import (
	"sync"

	"github.com/sagernet/sing-box/adapter"
	tun "github.com/sagernet/sing-tun"
	"github.com/sagernet/sing/common/control"
	"github.com/sagernet/sing/common/x/list"
)

// platformDefaultInterfaceMonitor receives the Android default network
// from Kotlin (ConnectivityManager callbacks) and feeds it to sing-box.
//
// Previously this was a stub that always reported no interface:
// sing-box 1.14 pauses the network on every interface dispatch when
// DefaultInterface() is nil, and the one-shot wake after Box.Start
// could not recover from later dispatches, leaving the core stuck in
// "missing default interface" after network transitions.
type platformDefaultInterfaceMonitor struct {
	access           sync.Mutex
	networkManager   adapter.NetworkManager
	defaultInterface *control.Interface
	initialized      bool
	callbacks        list.List[tun.DefaultInterfaceUpdateCallback]
	myInterfaces     []string
	// Latest push from Kotlin, cached unconditionally. Pushes that
	// arrive before the box exists (networkManager == nil) must never
	// be dropped: they are replayed from setNetworkManager and Start.
	// Dropping them made startup depend on callback timing luck.
	pendingName  string
	pendingIndex int32
	hasPending   bool
	// Last interface-table refresh, to skip redundant
	// UpdateInterfaces calls for unchanged pushes: each refresh
	// re-dispatches the available-networks set in the core.
	lastRefreshManager adapter.NetworkManager
	lastRefreshName    string
	lastRefreshIndex   int32
	hasRefreshed       bool
}

// The monitor is a process-wide singleton: Kotlin pushes interface
// updates before and after the box exists, and the box must observe
// the latest value when it starts.
var defaultInterfaceMonitor = &platformDefaultInterfaceMonitor{}

func (m *platformDefaultInterfaceMonitor) setNetworkManager(networkManager adapter.NetworkManager) {
	m.access.Lock()
	m.networkManager = networkManager
	iface, callbacks, fire := m.applyPendingLocked()
	m.access.Unlock()
	if fire {
		for _, callback := range callbacks {
			callback(iface, 0)
		}
	}
}

func (m *platformDefaultInterfaceMonitor) Start() error {
	// Replay the latest cached push so the first interface dispatch
	// after Start sees the real default interface even when every
	// Kotlin push raced ahead of box creation.
	m.access.Lock()
	iface, callbacks, fire := m.applyPendingLocked()
	m.access.Unlock()
	if fire {
		for _, callback := range callbacks {
			callback(iface, 0)
		}
	}
	return nil
}

// applyPendingLocked materializes the cached push into
// defaultInterface. The interface is constructed directly from the
// name+index pushed by Kotlin (ConnectivityManager/LinkProperties):
// resolving via InterfaceFinder relies on netlink enumeration, which
// Android 16 SELinux denies to untrusted_app (bind
// netlink_route_socket), leaving the core paused forever.
// Caller must hold m.access. Returns the interface to dispatch,
// callbacks to notify, and whether to notify them.
func (m *platformDefaultInterfaceMonitor) applyPendingLocked() (*control.Interface, []tun.DefaultInterfaceUpdateCallback, bool) {
	if !m.hasPending {
		return m.defaultInterface, nil, false
	}
	var newInterface *control.Interface
	if m.pendingName != "" {
		index := int(m.pendingIndex)
		if index < 0 {
			index = 0
		}
		newInterface = &control.Interface{Name: m.pendingName, Index: index}
		// Prefer the full platform-table entry (addresses/MTU/flags)
		// when the network manager has one; fall back to the direct
		// name+index construction, never to netlink enumeration.
		if m.networkManager != nil && index > 0 {
			if full, err := m.networkManager.InterfaceFinder().ByIndex(index); err == nil && full != nil && full.Name == m.pendingName {
				newInterface = full
			}
		}
	}
	oldInterface := m.defaultInterface
	m.defaultInterface = newInterface
	changed := !m.initialized ||
		(oldInterface == nil) != (newInterface == nil) ||
		(oldInterface != nil && newInterface != nil &&
			(oldInterface.Name != newInterface.Name || oldInterface.Index != newInterface.Index))
	m.initialized = true
	if !changed {
		return newInterface, nil, false
	}
	return newInterface, m.callbacks.Array(), true
}

func (m *platformDefaultInterfaceMonitor) Close() error {
	return nil
}

func (m *platformDefaultInterfaceMonitor) DefaultInterface() *control.Interface {
	m.access.Lock()
	defer m.access.Unlock()
	return m.defaultInterface
}

func (m *platformDefaultInterfaceMonitor) OverrideAndroidVPN() bool {
	return false
}

func (m *platformDefaultInterfaceMonitor) AndroidVPNEnabled() bool {
	return false
}

func (m *platformDefaultInterfaceMonitor) RegisterCallback(callback tun.DefaultInterfaceUpdateCallback) *list.Element[tun.DefaultInterfaceUpdateCallback] {
	m.access.Lock()
	defer m.access.Unlock()
	return m.callbacks.PushBack(callback)
}

func (m *platformDefaultInterfaceMonitor) UnregisterCallback(element *list.Element[tun.DefaultInterfaceUpdateCallback]) {
	m.access.Lock()
	defer m.access.Unlock()
	m.callbacks.Remove(element)
}

func (m *platformDefaultInterfaceMonitor) RegisterMyInterface(interfaceName string) {
	m.access.Lock()
	defer m.access.Unlock()
	m.myInterfaces = append(m.myInterfaces, interfaceName)
}

func (m *platformDefaultInterfaceMonitor) MyInterfaces() []string {
	m.access.Lock()
	defer m.access.Unlock()
	return m.myInterfaces
}

// UpdateDefaultInterface is called from Kotlin on every Android
// default-network change. Empty name with index < 0 means no default
// network. The push is always cached first, then applied immediately
// by direct construction, whether or not the box exists yet.
func (m *platformDefaultInterfaceMonitor) UpdateDefaultInterface(interfaceName string, interfaceIndex int32) {
	m.access.Lock()
	m.pendingName = interfaceName
	m.pendingIndex = interfaceIndex
	m.hasPending = true
	networkManager := m.networkManager
	unchanged := m.hasRefreshed &&
		m.lastRefreshManager == networkManager &&
		m.lastRefreshName == interfaceName &&
		m.lastRefreshIndex == interfaceIndex
	if networkManager != nil && !unchanged {
		m.lastRefreshManager = networkManager
		m.lastRefreshName = interfaceName
		m.lastRefreshIndex = interfaceIndex
		m.hasRefreshed = true
	}
	m.access.Unlock()
	if networkManager != nil && !unchanged {
		// Official libbox order: refresh the platform interface
		// table first, then resolve and dispatch the default
		// interface from it, so consumers never see a default
		// interface missing from the table.
		_ = networkManager.UpdateInterfaces()
	}
	m.access.Lock()
	iface, callbacks, fire := m.applyPendingLocked()
	m.access.Unlock()
	if fire {
		for _, callback := range callbacks {
			callback(iface, 0)
		}
	}
}

// UpdateDefaultInterface is the gomobile-exported entry point used by
// the Android side (Libcore.updateDefaultInterface).
func UpdateDefaultInterface(interfaceName string, interfaceIndex int32) {
	defaultInterfaceMonitor.UpdateDefaultInterface(interfaceName, interfaceIndex)
}

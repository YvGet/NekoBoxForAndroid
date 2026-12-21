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
}

// The monitor is a process-wide singleton: Kotlin pushes interface
// updates before and after the box exists, and the box must observe
// the latest value when it starts.
var defaultInterfaceMonitor = &platformDefaultInterfaceMonitor{}

func (m *platformDefaultInterfaceMonitor) setNetworkManager(networkManager adapter.NetworkManager) {
	m.access.Lock()
	defer m.access.Unlock()
	m.networkManager = networkManager
}

func (m *platformDefaultInterfaceMonitor) Start() error {
	return nil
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
// default-network change. index < 0 means no default network.
func (m *platformDefaultInterfaceMonitor) UpdateDefaultInterface(interfaceName string, interfaceIndex int32) {
	m.access.Lock()
	networkManager := m.networkManager
	m.access.Unlock()
	if networkManager != nil {
		// Non-fatal on error: fall through and try to resolve.
		_ = networkManager.UpdateInterfaces()
	}

	m.access.Lock()
	if interfaceIndex < 0 {
		m.defaultInterface = nil
		m.initialized = true
		callbacks := m.callbacks.Array()
		m.access.Unlock()
		for _, callback := range callbacks {
			callback(nil, 0)
		}
		return
	}
	oldInterface := m.defaultInterface
	var newInterface *control.Interface
	if networkManager != nil {
		resolved, err := networkManager.InterfaceFinder().ByIndex(int(interfaceIndex))
		if err == nil {
			newInterface = resolved
		}
	}
	if newInterface == nil {
		// Keep the previous value rather than pausing the network on a
		// transient lookup failure; only a genuine "no network" push
		// (index < 0) clears the interface.
		m.access.Unlock()
		return
	}
	m.defaultInterface = newInterface
	if m.initialized && oldInterface != nil &&
		oldInterface.Name == newInterface.Name &&
		oldInterface.Index == newInterface.Index {
		m.access.Unlock()
		return
	}
	m.initialized = true
	callbacks := m.callbacks.Array()
	m.access.Unlock()
	for _, callback := range callbacks {
		callback(newInterface, 0)
	}
}

// UpdateDefaultInterface is the gomobile-exported entry point used by
// the Android side (Libcore.updateDefaultInterface).
func UpdateDefaultInterface(interfaceName string, interfaceIndex int32) {
	defaultInterfaceMonitor.UpdateDefaultInterface(interfaceName, interfaceIndex)
}

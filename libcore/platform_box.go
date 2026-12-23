package libcore

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"libcore/procfs"
	"log"
	"net"
	"net/netip"
	"strings"
	"syscall"

	"github.com/matsuridayo/libneko/neko_log"
	"github.com/sagernet/sing-box/adapter"
	C "github.com/sagernet/sing-box/constant"
	sblog "github.com/sagernet/sing-box/log"
	"github.com/sagernet/sing-box/option"
	tun "github.com/sagernet/sing-tun"
	"github.com/sagernet/sing/common/control"
	E "github.com/sagernet/sing/common/exceptions"
	"github.com/sagernet/sing/common/logger"
	N "github.com/sagernet/sing/common/network"
)

var _ adapter.PlatformInterface = (*boxPlatformInterfaceWrapper)(nil)

var boxPlatformInterfaceInstance adapter.PlatformInterface = &boxPlatformInterfaceWrapper{}

type boxPlatformInterfaceWrapper struct {
	myTunAddress []netip.Addr
}

func (w *boxPlatformInterfaceWrapper) Initialize(networkManager adapter.NetworkManager) error {
	defaultInterfaceMonitor.setNetworkManager(networkManager)
	return nil
}

func (w *boxPlatformInterfaceWrapper) ReadWIFIState(ctx context.Context) adapter.WIFIState {
	state := strings.Split(intfBox.WIFIState(), ",")
	if len(state) < 2 {
		return adapter.WIFIState{SSID: state[0]}
	}
	return adapter.WIFIState{
		SSID:  state[0],
		BSSID: state[1],
	}
}

func (w *boxPlatformInterfaceWrapper) UsePlatformAutoDetectInterfaceControl() bool {
	return true
}

func (w *boxPlatformInterfaceWrapper) AutoDetectInterfaceControl(fd int) error {
	// call protect_path
	if !isBgProcess {
		// Do not swallow: a failed protect means the socket stays in
		// the tunnel and the dial times out with no explanation.
		return sendFdToProtect(fd, "protect_path")
	}
	// bg process call VPNService
	return intfBox.AutoDetectInterfaceControl(int32(fd))
}

func (w *boxPlatformInterfaceWrapper) UsePlatformInterface() bool {
	return true
}

func (w *boxPlatformInterfaceWrapper) ProcessPlatformOptions(options option.TunPlatformOptions) error {
	return nil
}

func (w *boxPlatformInterfaceWrapper) OpenInterface(options *tun.Options, platformOptions option.TunPlatformOptions) (tun.Tun, error) {
	if len(options.IncludeUID) > 0 || len(options.ExcludeUID) > 0 {
		return nil, E.New("android: unsupported uid options")
	}
	if len(options.IncludeAndroidUser) > 0 {
		return nil, E.New("android: unsupported android_user option")
	}
	a, _ := json.Marshal(options)
	b, _ := json.Marshal(platformOptions)
	tunFd, err := intfBox.OpenTun(string(a), string(b))
	if err != nil {
		return nil, fmt.Errorf("intfBox.OpenTun: %v", err)
	}
	// Do you want to close it?
	tunFd, err = syscall.Dup(tunFd)
	if err != nil {
		return nil, fmt.Errorf("syscall.Dup: %v", err)
	}
	//
	options.FileDescriptor = int(tunFd)
	w.myTunAddress = tunInterfaceAddresses(options)
	return tun.New(*options)
}

func tunInterfaceAddresses(options *tun.Options) []netip.Addr {
	addresses := make([]netip.Addr, 0, len(options.Inet4Address)+len(options.Inet6Address))
	for _, prefix := range options.Inet4Address {
		addresses = append(addresses, prefix.Addr())
	}
	for _, prefix := range options.Inet6Address {
		addresses = append(addresses, prefix.Addr())
	}
	return addresses
}

func (w *boxPlatformInterfaceWrapper) MyInterfaceAddress() []netip.Addr {
	return w.myTunAddress
}

func (w *boxPlatformInterfaceWrapper) UsePlatformDefaultInterfaceMonitor() bool {
	return true
}

func (w *boxPlatformInterfaceWrapper) CreateDefaultInterfaceMonitor(logger.Logger) tun.DefaultInterfaceMonitor {
	return defaultInterfaceMonitor
}

func (w *boxPlatformInterfaceWrapper) UsePlatformNetworkInterfaces() bool {
	// Align with official libbox/SFA: the platform supplies the
	// interface table from ConnectivityManager/LinkProperties.
	// Returning false made sing-box fall back to netlink enumeration
	// (denied by Android 16 SELinux) and left the interface table
	// empty, so the network-strategy dialer never engaged.
	return true
}

type platformInterfaceJSON struct {
	Name      string   `json:"name"`
	Index     int      `json:"index"`
	MTU       int      `json:"mtu"`
	Addresses []string `json:"addresses"`
	Flags     uint32   `json:"flags"`
	Type      int      `json:"type"`
	DNS       []string `json:"dns"`
	Gateway   []string `json:"gateway"`
	Metered   bool     `json:"metered"`
}

func linkFlags(raw uint32) net.Flags {
	var f net.Flags
	if raw&syscall.IFF_UP != 0 {
		f |= net.FlagUp
	}
	if raw&syscall.IFF_RUNNING != 0 {
		f |= net.FlagRunning
	}
	if raw&syscall.IFF_BROADCAST != 0 {
		f |= net.FlagBroadcast
	}
	if raw&syscall.IFF_LOOPBACK != 0 {
		f |= net.FlagLoopback
	}
	if raw&syscall.IFF_POINTOPOINT != 0 {
		f |= net.FlagPointToPoint
	}
	if raw&syscall.IFF_MULTICAST != 0 {
		f |= net.FlagMulticast
	}
	return f
}

func parsePlatformInterfaces(payload string) ([]adapter.NetworkInterface, error) {
	var raw []platformInterfaceJSON
	if err := json.Unmarshal([]byte(payload), &raw); err != nil {
		return nil, err
	}
	interfaces := make([]adapter.NetworkInterface, 0, len(raw))
	seen := make(map[string]bool, len(raw))
	for _, it := range raw {
		if it.Name == "" || seen[it.Name] {
			continue
		}
		seen[it.Name] = true
		var addresses []netip.Prefix
		for _, a := range it.Addresses {
			if prefix, err := netip.ParsePrefix(a); err == nil {
				addresses = append(addresses, prefix)
			}
		}
		var gateways []netip.Addr
		for _, g := range it.Gateway {
			if addr, err := netip.ParseAddr(g); err == nil {
				gateways = append(gateways, addr.Unmap().WithZone(""))
			}
		}
		typ := it.Type
		if typ < 0 || typ > 3 {
			typ = 3
		}
		interfaces = append(interfaces, adapter.NetworkInterface{
			Interface:  controlInterface(it, addresses),
			Type:       interfaceType(typ),
			DNSServers: it.DNS,
			Gateways:   gateways,
			Expensive:  it.Metered,
		})
	}
	return interfaces, nil
}

func (w *boxPlatformInterfaceWrapper) NetworkInterfaces() ([]adapter.NetworkInterface, error) {
	payload, err := intfBox.GetInterfaces()
	if err != nil {
		return nil, err
	}
	interfaces, err := parsePlatformInterfaces(payload)
	if err != nil {
		return nil, err
	}
	// Defense in depth, mirroring official libbox: never report our
	// own TUN as an available interface, even if the platform table
	// included it. Kotlin already filters VPN networks by transport.
	myInterfaces := defaultInterfaceMonitor.MyInterfaces()
	if len(myInterfaces) > 0 {
		filtered := interfaces[:0]
		for _, it := range interfaces {
			own := false
			for _, name := range myInterfaces {
				if it.Name == name {
					own = true
					break
				}
			}
			if !own {
				filtered = append(filtered, it)
			}
		}
		interfaces = filtered
	}
	for _, it := range interfaces {
		log.Printf("platform interface: %s index=%d type=%s addresses=%d dns=%d gateways=%d flags=%v",
			it.Name, it.Index, it.Type, len(it.Addresses), len(it.DNSServers), len(it.Gateways), it.Flags)
	}
	return interfaces, nil
}

func (w *boxPlatformInterfaceWrapper) UnderNetworkExtension() bool {
	return false
}

func (w *boxPlatformInterfaceWrapper) UnderAppStore() bool {
	return false
}

func (w *boxPlatformInterfaceWrapper) NetworkExtensionIncludeAllNetworks() bool {
	return false
}

func (w *boxPlatformInterfaceWrapper) ClearDNSCache() {
}

func (w *boxPlatformInterfaceWrapper) RequestPermissionForWIFIState() error {
	return nil
}

func (w *boxPlatformInterfaceWrapper) UsePlatformWIFIMonitor() bool {
	return true
}

func (w *boxPlatformInterfaceWrapper) UsePlatformConnectionOwnerFinder() bool {
	return true
}

func (w *boxPlatformInterfaceWrapper) FindConnectionOwner(request *adapter.FindConnectionOwnerRequest) (*adapter.ConnectionOwner, error) {
	var uid int32
	if useProcfs {
		var network string
		switch request.IpProtocol {
		case syscall.IPPROTO_TCP:
			network = N.NetworkTCP
		case syscall.IPPROTO_UDP:
			network = N.NetworkUDP
		default:
			return nil, E.New("procfs: unknown protocol: ", request.IpProtocol)
		}
		sourceAddr, err := netip.ParseAddr(request.SourceAddress)
		if err != nil {
			return nil, E.Cause(err, "procfs: invalid source address")
		}
		destinationAddr, err := netip.ParseAddr(request.DestinationAddress)
		if err != nil {
			return nil, E.Cause(err, "procfs: invalid destination address")
		}
		uid = procfs.ResolveSocketByProcSearch(
			network,
			netip.AddrPortFrom(sourceAddr, uint16(request.SourcePort)),
			netip.AddrPortFrom(destinationAddr, uint16(request.DestinationPort)),
		)
		if uid == -1 {
			return nil, E.New("procfs: not found")
		}
	} else {
		var err error
		uid, err = intfBox.FindConnectionOwner(
			request.IpProtocol,
			request.SourceAddress,
			request.SourcePort,
			request.DestinationAddress,
			request.DestinationPort,
		)
		if err != nil {
			return nil, err
		}
	}
	owner := &adapter.ConnectionOwner{UserId: uid}
	if packageName, _ := intfBox.PackageNameByUid(uid); packageName != "" {
		owner.AndroidPackageNames = []string{packageName}
	}
	return owner, nil
}

func (w *boxPlatformInterfaceWrapper) UsePlatformNotification() bool {
	return false
}

func (w *boxPlatformInterfaceWrapper) SendNotification(notification *adapter.Notification) error {
	return nil
}

func (w *boxPlatformInterfaceWrapper) CancelNotification(identifier string, typeID int32) error {
	return nil
}

func (w *boxPlatformInterfaceWrapper) UsePlatformNeighborResolver() bool {
	return false
}

func (w *boxPlatformInterfaceWrapper) StartNeighborMonitor(listener adapter.NeighborUpdateListener) error {
	return nil
}

func (w *boxPlatformInterfaceWrapper) CloseNeighborMonitor(listener adapter.NeighborUpdateListener) error {
	return nil
}

func (w *boxPlatformInterfaceWrapper) UsePlatformShell() bool {
	return false
}

func (w *boxPlatformInterfaceWrapper) CheckPlatformShell() error {
	return nil
}

func (w *boxPlatformInterfaceWrapper) OpenShellSession(user *adapter.PlatformUser, command string, env []string, term string, rows int32, cols int32) (adapter.ShellSession, error) {
	return nil, errors.New("platform shell is not supported")
}

func (w *boxPlatformInterfaceWrapper) LookupUser(username string) (*adapter.PlatformUser, error) {
	return nil, errors.New("platform shell is not supported")
}

func (w *boxPlatformInterfaceWrapper) LookupSFTPServer() (string, error) {
	return "", errors.New("platform shell is not supported")
}

func (w *boxPlatformInterfaceWrapper) ReadSystemSSHHostKey() ([]byte, error) {
	return nil, errors.New("platform shell is not supported")
}

func (w *boxPlatformInterfaceWrapper) TailscaleHostname() string {
	return ""
}

func (w *boxPlatformInterfaceWrapper) UsePlatformBridge() bool {
	return false
}

func (w *boxPlatformInterfaceWrapper) CreateBridge(options adapter.BridgeOptions) (adapter.BridgeSession, error) {
	return nil, errors.New("platform bridge is not supported")
}

// io.Writer

var disableSingBoxLog = false

func (w *boxPlatformInterfaceWrapper) Write(p []byte) (n int, err error) {
	// use neko_log
	if !disableSingBoxLog {
		log.Print(string(p))
	}
	return len(p), nil
}

// 日志

type boxPlatformLogWriterWrapper struct {
}

var boxPlatformLogWriter sblog.PlatformWriter = &boxPlatformLogWriterWrapper{}

func (w *boxPlatformLogWriterWrapper) DisableColors() bool { return true }

func (w *boxPlatformLogWriterWrapper) WriteMessage(level uint8, message string) {
	if !strings.HasSuffix(message, "\n") {
		message += "\n"
	}
	neko_log.LogWriter.Write([]byte(message))
}

func controlInterface(it platformInterfaceJSON, addresses []netip.Prefix) control.Interface {
	return control.Interface{
		Index:     it.Index,
		MTU:       it.MTU,
		Name:      it.Name,
		Addresses: addresses,
		Flags:     linkFlags(it.Flags),
	}
}

func interfaceType(t int) C.InterfaceType {
	return C.InterfaceType(t)
}

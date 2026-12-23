package libcore

var intfBox BoxPlatformInterface
var intfNB4A NB4AInterface

// pinnedJavaInterfaces keeps the gomobile proxies for the Java
// platform interfaces reachable for the process lifetime. If a proxy
// is GC-finalized, gomobile deletes the Seq ref and the next callback
// into Java aborts with "Unknown reference".
var pinnedJavaInterfaces []any

var useProcfs bool
var isBgProcess bool

type NB4AInterface interface {
	UseOfficialAssets() bool
	Selector_OnProxySelected(selectorTag string, tag string)
}

type BoxPlatformInterface interface {
	AutoDetectInterfaceControl(fd int32) error
	OpenTun(singTunOptionsJson, tunPlatformOptionsJson string) (int, error)
	UseProcFS() bool
	FindConnectionOwner(ipProtocol int32, sourceAddress string, sourcePort int32, destinationAddress string, destinationPort int32) (int32, error)
	PackageNameByUid(uid int32) (string, error)
	UIDByPackageName(packageName string) (int32, error)
	WIFIState() string
	// GetInterfaces returns a JSON array of platform network
	// interfaces (name/index/mtu/addresses/flags/type/dns/gateway/
	// metered), mirroring libbox GetInterfaces in SFA.
	GetInterfaces() (string, error)
}

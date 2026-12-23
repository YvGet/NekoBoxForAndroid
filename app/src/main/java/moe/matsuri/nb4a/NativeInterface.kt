package moe.matsuri.nb4a

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.system.OsConstants
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Build.VERSION_CODES
import androidx.annotation.RequiresApi
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.bg.ServiceNotification
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.app
import io.nekohasekai.sagernet.ktx.runOnDefaultDispatcher
import io.nekohasekai.sagernet.utils.PackageCache
import libcore.BoxPlatformInterface
import libcore.Libcore
import libcore.NB4AInterface
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.NetworkInterface as JavaNetworkInterface
import org.json.JSONArray
import org.json.JSONObject

class NativeInterface : BoxPlatformInterface, NB4AInterface {

    //  libbox interface

    override fun autoDetectInterfaceControl(fd: Int) {
        val service = DataStore.vpnService
        if (service == null) {
            ProtectDiagnostics.record(ProtectDiagnostics.Outcome.NO_SERVICE)
                ?.let { Logs.w(it) }
            ProtectDiagnostics.evaluate(hasService = false, protectResult = null)
            return
        }
        val result = service.protect(fd)
        if (result) {
            ProtectDiagnostics.record(ProtectDiagnostics.Outcome.OK)
                ?.let { Logs.d(it) }
        } else {
            ProtectDiagnostics.record(ProtectDiagnostics.Outcome.FAILED)
                ?.let { Logs.w(it) }
        }
        // Throws on failure so the Go dialer sees the error instead of
        // a silent timeout.
        ProtectDiagnostics.evaluate(hasService = true, protectResult = result)
    }

    override fun openTun(singTunOptionsJson: String, tunPlatformOptionsJson: String): Long {
        if (DataStore.vpnService == null) {
            throw Exception("no VpnService")
        }
        return DataStore.vpnService!!.startVpn(singTunOptionsJson, tunPlatformOptionsJson).toLong()
    }

    override fun useProcFS(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun findConnectionOwner(
        ipProto: Int, srcIp: String, srcPort: Int, destIp: String, destPort: Int
    ): Int {
        return SagerNet.connectivity.getConnectionOwnerUid(
            ipProto, InetSocketAddress(srcIp, srcPort), InetSocketAddress(destIp, destPort)
        )
    }

    override fun packageNameByUid(uid: Int): String {
        PackageCache.awaitLoadSync()

        if (uid <= 1000L) {
            return "android"
        }

        val packageNames = PackageCache.uidMap[uid]
        if (!packageNames.isNullOrEmpty()) for (packageName in packageNames) {
            return packageName
        }

        error("unknown uid $uid")
    }

    override fun uidByPackageName(packageName: String): Int {
        PackageCache.awaitLoadSync()
        return PackageCache[packageName] ?: 0
    }

    // TODO: 'getter for connectionInfo: WifiInfo!' is deprecated
    override fun wifiState(): String {
        val wifiManager =
            app.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val connectionInfo = wifiManager.connectionInfo
        return "${connectionInfo.ssid},${connectionInfo.bssid}"
    }

    // Platform interface table for sing-box (libbox GetInterfaces
    // equivalent): ConnectivityManager networks + LinkProperties +
    // java.net.NetworkInterface, returned as JSON for the Go side.
    // Without this, sing-box falls back to netlink enumeration,
    // which Android 16 SELinux denies to untrusted_app.
    override fun getInterfaces(): String {
        val connectivity = SagerNet.connectivity
        val javaInterfaces = runCatching {
            JavaNetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        }.getOrDefault(emptyList())
        val result = JSONArray()
        for (network in connectivity.allNetworks) {
            val linkProperties = connectivity.getLinkProperties(network) ?: continue
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            // Never report a VPN network (above all our own tun) as an
            // available platform interface: sing-box then treats tun0
            // as an egress network, every establish changes the
            // available-networks set, and the service loops
            // disconnect/reconnect. Official libbox filters its own
            // TUN by name; filtering by transport covers any VPN.
            if (PlatformInterfaceFilter.isVpnNetwork(
                    hasVpnTransport = capabilities.hasTransport(
                        NetworkCapabilities.TRANSPORT_VPN
                    ),
                    hasNotVpnCapability = capabilities.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_NOT_VPN
                    )
                )
            ) continue
            val name = linkProperties.interfaceName ?: continue
            val javaInterface = javaInterfaces.find { it.name == name } ?: continue
            val type = when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 0
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 1
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 2
                else -> 3
            }
            var flags = 0
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                flags = flags or OsConstants.IFF_UP or OsConstants.IFF_RUNNING
            }
            runCatching {
                if (javaInterface.isLoopback) flags = flags or OsConstants.IFF_LOOPBACK
                if (javaInterface.isPointToPoint) flags = flags or OsConstants.IFF_POINTOPOINT
                if (javaInterface.supportsMulticast()) flags = flags or OsConstants.IFF_MULTICAST
            }
            val addresses = JSONArray()
            runCatching {
                javaInterface.interfaceAddresses.forEach { ia ->
                    val addr = ia.address ?: return@forEach
                    val host = if (addr is Inet6Address) {
                        Inet6Address.getByAddress(addr.address).hostAddress
                    } else {
                        addr.hostAddress
                    }
                    if (host != null) addresses.put("$host/${ia.networkPrefixLength}")
                }
            }
            val dns = JSONArray()
            linkProperties.dnsServers.mapNotNull { it.hostAddress }.forEach { dns.put(it) }
            val gateway = JSONArray()
            linkProperties.routes
                .filter { it.destination.prefixLength == 0 }
                .mapNotNull { it.gateway }
                .filterNot { it.isAnyLocalAddress }
                .mapNotNull { it.hostAddress }
                .forEach { gateway.put(it) }
            result.put(
                JSONObject()
                    .put("name", name)
                    .put("index", javaInterface.index)
                    .put("mtu", runCatching { javaInterface.mtu }.getOrDefault(0))
                    .put("addresses", addresses)
                    .put("flags", flags)
                    .put("type", type)
                    .put("dns", dns)
                    .put("gateway", gateway)
                    .put(
                        "metered",
                        !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    )
            )
        }
        Logs.d("getInterfaces: ${result.length()} platform interfaces")
        return result.toString()
    }

    // nb4a interface

    override fun useOfficialAssets(): Boolean {
        return DataStore.rulesProvider == 0
    }

    override fun selector_OnProxySelected(selectorTag: String, tag: String) {
        if (selectorTag != "proxy") {
            Logs.d("other selector: $selectorTag")
            return
        }
        Libcore.resetAllConnections(true)
        DataStore.baseService?.apply {
            runOnDefaultDispatcher {
                val id = data.proxy!!.config.profileTagMap
                    .filterValues { it == tag }.keys.firstOrNull() ?: -1
                val ent = SagerDatabase.proxyDao.getById(id) ?: return@runOnDefaultDispatcher
                // traffic & title
                data.proxy?.apply {
                    looper?.selectMain(id)
                    displayProfileName = ServiceNotification.genTitle(ent)
                    data.notification?.postNotificationTitle(displayProfileName)
                }
                // post binder
                data.binder.broadcast { b ->
                    b.cbSelectorUpdate(id)
                }
            }
        }
    }

}

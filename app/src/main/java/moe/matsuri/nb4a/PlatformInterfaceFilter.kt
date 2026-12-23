package moe.matsuri.nb4a

/**
 * Pure filter logic for the platform interface table, kept separate
 * from Android types so it is unit-testable.
 */
object PlatformInterfaceFilter {

    /**
     * A network is a VPN network when it carries TRANSPORT_VPN or
     * lacks NET_CAPABILITY_NOT_VPN. Such networks (above all our own
     * tun) must never enter the platform interface table: sing-box
     * would treat the tun as an available egress network, every
     * establish would change the available-networks set, and the
     * service would loop disconnect/reconnect.
     */
    fun isVpnNetwork(hasVpnTransport: Boolean, hasNotVpnCapability: Boolean): Boolean =
        hasVpnTransport || !hasNotVpnCapability
}

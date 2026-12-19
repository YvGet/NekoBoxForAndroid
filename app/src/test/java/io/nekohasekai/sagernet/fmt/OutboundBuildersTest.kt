package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.fmt.shadowsocks.ShadowsocksBean
import io.nekohasekai.sagernet.fmt.shadowsocks.buildSingBoxOutboundShadowsocksBean
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import io.nekohasekai.sagernet.fmt.socks.buildSingBoxOutboundSocksBean
import io.nekohasekai.sagernet.fmt.ssh.SSHBean
import io.nekohasekai.sagernet.fmt.ssh.buildSingBoxOutboundSSHBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class OutboundBuildersTest {

    @Test
    fun shadowsocksOutboundKeepsWireFields() {
        val bean = ShadowsocksBean().apply {
            initializeDefaultValues()
            serverAddress = "ss.example"
            serverPort = 8388
            method = "aes-256-gcm"
            password = "secret"
        }

        val map = buildSingBoxOutboundShadowsocksBean(bean).asMap()
        assertEquals("shadowsocks", map["type"])
        assertEquals("ss.example", map["server"])
        assertEquals(8388, (map["server_port"] as Number).toInt())
        assertEquals("aes-256-gcm", map["method"])
        assertEquals("secret", map["password"])
        assertFalse(map.containsKey("plugin"))
    }

    @Test
    fun socks5OutboundKeepsCredentialsAndVersion() {
        val bean = SOCKSBean().apply {
            initializeDefaultValues()
            serverAddress = "127.0.0.1"
            serverPort = 1080
            protocol = SOCKSBean.PROTOCOL_SOCKS5
            username = "user"
            password = "pass"
        }

        val map = buildSingBoxOutboundSocksBean(bean).asMap()
        assertEquals("socks", map["type"])
        assertEquals("127.0.0.1", map["server"])
        assertEquals(1080, (map["server_port"] as Number).toInt())
        assertEquals("user", map["username"])
        assertEquals("pass", map["password"])
        assertEquals("5", map["version"])
    }

    @Test
    fun sshOutboundUsesPasswordAuthentication() {
        val bean = SSHBean().apply {
            initializeDefaultValues()
            serverAddress = "ssh.example"
            serverPort = 22
            username = "root"
            authType = SSHBean.AUTH_TYPE_PASSWORD
            password = "secret"
        }

        val map = buildSingBoxOutboundSSHBean(bean).asMap()
        assertEquals("ssh", map["type"])
        assertEquals("ssh.example", map["server"])
        assertEquals(22, (map["server_port"] as Number).toInt())
        assertEquals("root", map["user"])
        assertEquals("secret", map["password"])
        assertFalse(map.containsKey("private_key"))
    }
}

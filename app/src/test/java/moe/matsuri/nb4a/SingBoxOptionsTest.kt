package moe.matsuri.nb4a

import org.junit.Assert.assertEquals
import org.junit.Test

class SingBoxOptionsTest {

    @Test
    fun asMapSerializesNestedOptionsByRuntimeType() {
        val options = SingBoxOptions.MyOptions().apply {
            log = SingBoxOptions.LogOptions().apply { level = "debug" }
            outbounds = listOf(
                SingBoxOptions.Outbound().apply {
                    type = "direct"
                    tag = "direct"
                },
                SingBoxOptions.Outbound_Hysteria2Options().apply {
                    type = "hysteria2"
                    tag = "hy2"
                    server = "example.com"
                    server_port = 443
                }
            )
        }

        val map = options.asMap()
        assertEquals("debug", (map["log"] as Map<*, *>)["level"])
        val outbounds = map["outbounds"] as List<*>
        assertEquals(2, outbounds.size)
        assertEquals("direct", (outbounds[0] as Map<*, *>)["type"])
        val hysteria2 = outbounds[1] as Map<*, *>
        assertEquals("hysteria2", hysteria2["type"])
        assertEquals("example.com", hysteria2["server"])
        assertEquals(443, (hysteria2["server_port"] as Number).toInt())
    }

    @Test
    fun asMapAppliesPerOptionOverrides() {
        val options = SingBoxOptions.Outbound_DirectOptions().apply {
            type = "direct"
            tag = "direct"
            _hack_config_map["custom"] = "value"
            _hack_custom_config = "{\"extra\":42}"
        }

        val map = options.asMap()
        assertEquals("value", map["custom"])
        assertEquals(42, (map["extra"] as Number).toInt())
    }

    @Test
    fun asMapUsesCustomJsonForCustomOption() {
        val options = SingBoxOptions.CustomSingBoxOption(
            "{\"type\":\"wireguard\",\"server\":\"example.com\"}"
        ).apply {
            _hack_config_map["mtu"] = 1280
            _hack_custom_config = "{\"peer\":\"example\"}"
        }

        val map = options.asMap()
        assertEquals("wireguard", map["type"])
        assertEquals("example.com", map["server"])
        assertEquals(1280, (map["mtu"] as Number).toInt())
        assertEquals("example", map["peer"])
    }
}

package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.fmt.KryoConverters
import io.nekohasekai.sagernet.fmt.trojan_go.TrojanGoBean
import moe.matsuri.nb4a.utils.Util
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Backup container format (version 1): section structure and version
 * gate. Parcel marshalling itself is Android-only and stays covered by
 * device tests; entries here are the same opaque Base64 strings the
 * fragment writes.
 */
class BackupCodecTest {

    @Test
    fun fullBackupRoundTripsAllSections() {
        val encoded = BackupCodec.encode(
            profiles = listOf("profile-a", "profile-b"),
            groups = listOf("group-a"),
            rules = listOf("rule-a"),
            settings = listOf("setting-a", "setting-b"),
        )
        assertEquals(1, encoded.getInt("version"))

        // Through the actual file text, as export/import does.
        val sections = BackupCodec.decode(JSONObject(encoded.toString()))
        assertEquals(listOf("profile-a", "profile-b"), sections.profiles)
        assertEquals(listOf("group-a"), sections.groups)
        assertEquals(listOf("rule-a"), sections.rules)
        assertEquals(listOf("setting-a", "setting-b"), sections.settings)
    }

    @Test
    fun omittedSectionsStayAbsent() {
        val encoded = BackupCodec.encode(
            profiles = null,
            groups = null,
            rules = listOf("rule-a"),
            settings = null,
        )
        assertFalse(encoded.has("profiles"))
        assertFalse(encoded.has("groups"))
        assertFalse(encoded.has("settings"))

        val sections = BackupCodec.decode(JSONObject(encoded.toString()))
        assertNull(sections.profiles)
        assertNull(sections.groups)
        assertEquals(listOf("rule-a"), sections.rules)
        assertNull(sections.settings)
    }

    @Test
    fun profilesAlwaysCarryGroupsSection() {
        val encoded = BackupCodec.encode(
            profiles = listOf("profile-a"),
            groups = null,
            rules = null,
            settings = null,
        )
        assertTrue(encoded.has("groups"))
        assertEquals(0, encoded.getJSONArray("groups").length())
    }

    @Test
    fun profilesWithoutGroupsIsMalformed() {
        val malformed = JSONObject("""{"version":1,"profiles":["profile-a"]}""")
        try {
            BackupCodec.decode(malformed)
            fail("profiles without groups must be rejected")
        } catch (expected: JSONException) {
            // expected
        }
    }

    @Test
    fun onlyVersionOneIsSupported() {
        assertTrue(BackupCodec.isSupportedVersion(JSONObject("""{"version":1}""")))
        assertFalse(BackupCodec.isSupportedVersion(JSONObject("""{"version":0}""")))
        assertFalse(BackupCodec.isSupportedVersion(JSONObject("""{"version":2}""")))
        assertFalse(BackupCodec.isSupportedVersion(JSONObject("""{}""")))
    }

    @Test
    fun storedPluginProfileSurvivesBackupContainer() {
        // A stored trojan-go profile entry (Kryo bytes, Base64 as in the
        // backup file) must come back readable and still marked
        // unsupported after plugin removal; backup restore must not
        // drop or corrupt it.
        val bean = TrojanGoBean().apply {
            serverAddress = "tg.example.com"
            serverPort = 443
            password = "pw"
            initializeDefaultValues()
        }
        val entry = Util.b64EncodeUrlSafe(KryoConverters.serialize(bean))

        val encoded = BackupCodec.encode(
            profiles = listOf(entry),
            groups = emptyList(),
            rules = null,
            settings = null,
        )
        val sections = BackupCodec.decode(JSONObject(encoded.toString()))
        val restored = KryoConverters.trojanGoDeserialize(
            Util.b64Decode(sections.profiles!!.single())
        )
        assertEquals("tg.example.com", restored.serverAddress)
        assertEquals("pw", restored.password)
        assertTrue(
            ProxyEntity(type = ProxyEntity.TYPE_TROJAN_GO, trojanGoBean = restored)
                .isUnsupportedPlugin()
        )
    }
}

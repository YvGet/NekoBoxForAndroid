package io.nekohasekai.sagernet.ui

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure JSON container layer of the full backup format (version 1).
 *
 * Each entry is an opaque Base64 string (a marshalled Parcel in
 * [BackupFragment]); this codec only owns the section structure and the
 * version gate so the format can be pinned by plain JVM unit tests.
 * The wire format is a compatibility surface: section names, the
 * version field and profiles/groups being written together must not
 * change without a version bump.
 */
internal object BackupCodec {

    const val VERSION = 1

    class Sections(
        val profiles: List<String>?,
        val groups: List<String>?,
        val rules: List<String>?,
        val settings: List<String>?,
    )

    fun encode(
        profiles: List<String>?,
        groups: List<String>?,
        rules: List<String>?,
        settings: List<String>?,
    ): JSONObject {
        return JSONObject().apply {
            put("version", VERSION)
            if (profiles != null) {
                put("profiles", JSONArray(profiles))
                put("groups", JSONArray(groups ?: emptyList<String>()))
            }
            if (rules != null) put("rules", JSONArray(rules))
            if (settings != null) put("settings", JSONArray(settings))
        }
    }

    fun isSupportedVersion(content: JSONObject): Boolean {
        val version = content.optInt("version", 0)
        return version in VERSION..VERSION
    }

    /**
     * @throws org.json.JSONException if a present section is malformed,
     * including profiles without the groups section written with them.
     */
    fun decode(content: JSONObject): Sections {
        fun entries(name: String): List<String>? {
            if (!content.has(name)) return null
            val array = content.getJSONArray(name)
            return List(array.length()) { array[it] as String }
        }
        val profiles = entries("profiles")
        // groups is written together with profiles; a backup carrying
        // profiles but no groups is malformed, not an empty group list.
        val groups = if (profiles != null) {
            val array = content.getJSONArray("groups")
            List(array.length()) { array[it] as String }
        } else {
            entries("groups")
        }
        return Sections(profiles, groups, entries("rules"), entries("settings"))
    }
}

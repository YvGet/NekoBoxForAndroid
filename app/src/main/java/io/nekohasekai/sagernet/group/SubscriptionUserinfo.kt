package io.nekohasekai.sagernet.group

/**
 * Parsed `Subscription-Userinfo` response header
 * (`upload=..; download=..; total=..; expire=..`).
 *
 * Panels emit this header with loose formatting (spaces, floats,
 * negatives, expire=0 for "no expiry"); parsing must tolerate all of it
 * and never fabricate values: absent fields stay null.
 */
data class SubscriptionUserinfo(
    val upload: Long?,
    val download: Long?,
    val total: Long?,
    /** Epoch seconds; null when absent or 0 ("no expiry"). */
    val expire: Long?,
) {
    val used: Long get() = (upload ?: 0L) + (download ?: 0L)

    val remaining: Long? get() = total?.let { (it - used).coerceAtLeast(0L) }

    /** Used percentage 0..100, null when total is unknown or zero. */
    val usedPercent: Int?
        get() = total?.takeIf { it > 0 }?.let {
            ((used * 100) / it).toInt().coerceIn(0, 100)
        }

    fun isExpired(nowSeconds: Long): Boolean =
        expire != null && expire in 1 until nowSeconds

    val hasTraffic: Boolean get() = used > 0 || (total ?: 0L) > 0

    companion object {
        fun parse(header: String?): SubscriptionUserinfo? {
            if (header.isNullOrBlank()) return null
            fun field(name: String): Long? {
                val match = Regex("""$name\s*=\s*(-?\d+(?:\.\d+)?)""")
                    .find(header) ?: return null
                val value = match.groupValues[1].toDoubleOrNull() ?: return null
                return value.toLong().coerceAtLeast(0L)
            }

            val parsed = SubscriptionUserinfo(
                upload = field("upload"),
                download = field("download"),
                total = field("total"),
                expire = field("expire")?.takeIf { it > 0 },
            )
            return if (parsed.upload == null && parsed.download == null &&
                parsed.total == null && parsed.expire == null
            ) {
                null
            } else {
                parsed
            }
        }

        /**
         * Parses a `profile-update-interval` header (hours) into minutes,
         * clamped to the WorkManager periodic minimum and one week.
         */
        fun parseUpdateIntervalMinutes(header: String?): Int? {
            val hours = header?.trim()?.toDoubleOrNull() ?: return null
            if (hours <= 0) return null
            return (hours * 60).toInt().coerceIn(15, 7 * 24 * 60)
        }
    }
}

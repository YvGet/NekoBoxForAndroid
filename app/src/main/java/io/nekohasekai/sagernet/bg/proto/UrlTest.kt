package io.nekohasekai.sagernet.bg.proto

import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProxyEntity

class UrlTest {

    companion object {
        // The in-app connection test passes this to Libcore.urlTestOnce (one
        // request); the node list uses it for UrlTest's two-request RTT loop.
        // A slow path is reported as a timeout, never retried into a fake pass.
        const val TIMEOUT_MS = 5000
    }

    val link = DataStore.connectionTestURL
    private val timeout = TIMEOUT_MS

    suspend fun doTest(profile: ProxyEntity): Int {
        return TestInstance(profile, link, timeout).doTest()
    }

}

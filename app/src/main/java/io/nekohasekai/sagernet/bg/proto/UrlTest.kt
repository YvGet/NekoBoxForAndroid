package io.nekohasekai.sagernet.bg.proto

import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProxyEntity

class UrlTest {

    companion object {
        // Also used by the in-app connection test (BaseService.urlTest). Keep the
        // two paths on the same per-attempt budget so a slow handshake does not
        // turn into a false "超时" on the status bar before the node list would
        // time out.
        const val TIMEOUT_MS = 5000
    }

    val link = DataStore.connectionTestURL
    private val timeout = TIMEOUT_MS

    suspend fun doTest(profile: ProxyEntity): Int {
        return TestInstance(profile, link, timeout).doTest()
    }

}

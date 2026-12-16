package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import androidx.preference.PreferenceManager
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.router.RouterNanoHTTPD

class Router(
    port: Int,
    private val context: Context,
) : RouterNanoHTTPD(resolveBindHost(context), port) {
    init {
        contentType = ContentType("; charset=UTF-8").contentTypeHeader
        addMappings()
        start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
    }

    override fun addMappings() {
        addRoute("/", RouteHandler::class.java, context)
        addRoute("/localaudio/(.)+", LocalAudioRouteHandler::class.java, context)
        // For some reason none of these work, so the above is used instead.
        // addRoute("/localaudio/:source/(.)+", LocalAudioRouteHandler::class.java, context)
        // addRoute("/localaudio/:source/:file", LocalAudioRouteHandler::class.java, context)
    }

    companion object {
        // Loopback only by default: the intended client (Yomitan in a browser on this device)
        // connects to localhost:8765, and keeping the listening socket off the Wi-Fi interface
        // stops it from holding the Wi-Fi chip awake. The "allow_lan_access" preference restores
        // the wildcard bind for users who need to reach the server from another device.
        private const val LOOPBACK_HOST = "127.0.0.1"

        @Volatile
        var contentType: String = "text/json"
    }
}

/**
 * Returns the address to bind, or `null` for the wildcard (all interfaces). A null host makes
 * NanoHTTPD use `new InetSocketAddress(port)`.
 */
private fun resolveBindHost(context: Context): String? {
    val allowLan =
        PreferenceManager
            .getDefaultSharedPreferences(context)
            .getBoolean("allow_lan_access", false)
    return if (allowLan) null else "127.0.0.1"
}

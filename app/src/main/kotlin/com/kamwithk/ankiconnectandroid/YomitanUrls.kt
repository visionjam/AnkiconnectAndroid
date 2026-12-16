package com.kamwithk.ankiconnectandroid

import android.content.Context
import com.kamwithk.ankiconnectandroid.routing.ApiKey

/**
 * Ready-to-paste URLs for Yomitan, so users don't have to assemble them from the documentation.
 *
 * <p>The local audio and Forvo URLs embed the API key only when the user has opted into requiring
 * the key from loopback; the AnkiConnect URL never does because Yomitan keeps the key in a separate
 * settings field.
 */
object YomitanUrls {
    private const val LOOPBACK = "127.0.0.1"

    /** Base URL for Yomitan's Anki integration (no path and no template). */
    fun ankiConnect(): String = "http://$LOOPBACK:${Service.PORT}"

    /** Custom audio-source URL for the imported local audio database. */
    fun localAudio(context: Context): String =
        withKey(context, "http://localhost:${Service.PORT}/localaudio/get/?term={term}&reading={reading}")

    /** Custom audio-source URL for the scraped Forvo source (root path). */
    fun forvo(context: Context): String = withKey(context, "http://localhost:${Service.PORT}/?term={term}&reading={reading}")

    private fun withKey(
        context: Context,
        url: String,
    ): String {
        if (ApiKey.isRequired(context, LOOPBACK)) {
            return "$url&key=${ApiKey.getOrCreateApiKey(context)}"
        }
        return url
    }
}

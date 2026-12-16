package com.kamwithk.ankiconnectandroid.routing.localaudiosource

import android.net.Uri
import com.kamwithk.ankiconnectandroid.Service
import com.kamwithk.ankiconnectandroid.routing.database.Entry

open class LocalAudioSource(
    private val sourceId: String,
    private val mediaDir: String,
) {
    open fun getSourceName(entry: Entry): String = sourceId

    fun getMediaDir(): String = mediaDir

    fun constructFileURL(filePath: String): String {
        val netloc = "localhost:${Service.PORT}"
        return Uri
            .Builder()
            .scheme("http")
            // Encoded so the ':' character is not escaped.
            .encodedAuthority(netloc)
            .appendPath("localaudio")
            .appendPath(sourceId)
            .appendPath(filePath)
            .build()
            .toString()
    }
}

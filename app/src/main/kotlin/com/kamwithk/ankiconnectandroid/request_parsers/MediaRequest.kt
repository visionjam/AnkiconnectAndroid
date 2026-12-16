package com.kamwithk.ankiconnectandroid.request_parsers

import android.util.Base64
import com.google.gson.JsonElement

/**
 * Simple class that encodes the media passed into an addNote, updateNoteFields, etc request.
 * Currently very limited; only supports the type, data, filename, and fields[] part of the request.
 */
class MediaRequest(
    val mediaType: MediaType,
    val filename: String,
    val fields: List<String>,
) {
    var data: ByteArray? = null
    var url: String? = null

    enum class MediaType {
        AUDIO,
        VIDEO,
        PICTURE,
    }

    companion object {
        fun fromJson(
            mediaFile: JsonElement,
            mediaType: MediaType,
        ): MediaRequest {
            // Expected format:
            // {
            //  "url": "https://www.example.com/audio.mp3",
            //  "filename": "audio_自転車_2023-03-24T15:39:17.151Z",
            //  "fields": ["Audio"]
            // }
            val mediaObject = mediaFile.asJsonObject

            val filename = mediaObject.get("filename").asString
            val fields = mediaObject.get("fields").asJsonArray
            val fieldsList = ArrayList<String>()
            for (index in 0 until fields.size()) {
                fieldsList.add(fields.get(index).asString)
            }

            val request = MediaRequest(mediaType, filename, fieldsList)

            if (mediaObject.has("url")) {
                request.url = mediaObject.get("url").asString
            }
            if (mediaObject.has("data")) {
                request.data = Base64.decode(mediaObject.get("data").asString, Base64.DEFAULT)
            }
            return request
        }
    }
}

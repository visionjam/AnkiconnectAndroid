package com.kamwithk.ankiconnectandroid.ankidroid_api

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.ichi2.anki.FlashCardsContract
import com.ichi2.anki.api.AddContentApi
import com.kamwithk.ankiconnectandroid.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class MediaAPI(
    private val context: Context,
) {
    private val api = AddContentApi(context)

    /** Stores the given file and returns its name, without the initial slash. */
    fun storeMediaFile(
        filename: String,
        data: ByteArray,
    ): String {
        // TODO: investigate why filename gets a number attached to it, i.e. file.png -> file_123456789.png
        val lastPathSegment = Uri.parse(filename).lastPathSegment ?: filename
        val file = File(context.cacheDir, lastPathSegment)

        // Write to a temporary file.
        try {
            FileOutputStream(file).use { it.write(data) }
        } catch (e: Exception) {
            Log.w("Error", e)
            throw e
        }

        val fileUri = FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID, file)
        context.grantUriPermission("com.ichi2.anki", fileUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val contentValues =
            ContentValues().apply {
                put(FlashCardsContract.AnkiMedia.FILE_URI, fileUri.toString())
                put(FlashCardsContract.AnkiMedia.PREFERRED_NAME, lastPathSegment.replace(Regex("\\..*"), ""))
            }

        val returnUri =
            context.contentResolver.insert(FlashCardsContract.AnkiMedia.CONTENT_URI, contentValues)
                ?: throw IOException("Could not store media file: $filename")

        // Remove temporary file.
        file.deleteOnExit()

        return File(returnUri.path.orEmpty()).toString().substring(1)
    }

    /**
     * Download the requested audio file from the internet and store it on the disk.
     *
     * @return The path to the audio file.
     */
    fun downloadAndStoreBinaryFile(
        fileName: String,
        url: String,
    ): String {
        val data = downloadMediaFile(url)
        return storeMediaFile(fileName, data)
    }

    fun downloadMediaFile(audioUri: String): ByteArray {
        val url = URL(audioUri)
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS

        conn.inputStream.use { input ->
            ByteArrayOutputStream().use { out ->
                val buffer = ByteArray(1024 * 5)
                while (true) {
                    val bytesRead = input.read(buffer)
                    if (bytesRead == -1) {
                        break
                    }
                    out.write(buffer, 0, bytesRead)
                }
                return out.toByteArray()
            }
        }
    }

    companion object {
        // Bound outbound downloads so a stalled server cannot pin a request thread (and keep the
        // radio awake) indefinitely. URLConnection defaults to no timeout at all.
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 10_000
    }
}

package com.kamwithk.ankiconnectandroid.routing

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.kamwithk.ankiconnectandroid.request_parsers.Parser
import com.kamwithk.ankiconnectandroid.routing.database.Entry
import com.kamwithk.ankiconnectandroid.routing.database.LocalAudioDatabase
import com.kamwithk.ankiconnectandroid.routing.localaudiosource.ForvoAudioSource
import com.kamwithk.ankiconnectandroid.routing.localaudiosource.JPodAltAudioSource
import com.kamwithk.ankiconnectandroid.routing.localaudiosource.JPodAudioSource
import com.kamwithk.ankiconnectandroid.routing.localaudiosource.LocalAudioSource
import com.kamwithk.ankiconnectandroid.routing.localaudiosource.NHK16AudioSource
import com.kamwithk.ankiconnectandroid.routing.localaudiosource.Shinmeikai8AudioSource
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.newFixedLengthResponse
import java.io.ByteArrayInputStream
import java.lang.reflect.Type
import java.net.URLDecoder
import java.util.Collections

/**
 * Local audio in AnkiconnectAndroid works similarly to the original Python script found at
 * https://github.com/Aquafina-water-bottle/jmdict-english-yomichan/tree/master/local_audio
 *
 * Here are the main differences:
 * - The memory-based version is not supported. Only the SQL version is supported.
 * - The SQLite3 database is *NOT* dynamically created: the user must import the generated
 *   entries.db into the app. The database is not created dynamically to keep this feature simple.
 * - The URIs are different:
 *   - initial get:
 *     python:  http://localhost:5050/?sources=jpod,jpod_alternate,nhk16,forvo&term={term}&reading={reading}
 *     android: http://localhost:8765/localaudio/get/&sources=jpod,jpod_alternate,nhk16,forvo&term={term}&reading={reading}
 *   - audio file get:
 *     python:  http://localhost:5050/SOURCE/FILE_PATH_TO_AUDIO_FILE
 *     android: http://localhost:8765/localaudio/SOURCE/FILE_PATH_TO_AUDIO_FILE
 *  - NHK98 is not supported (because the audio files aren't available for the original anyways)
 */
class LocalAudioAPIRouting(
    private val context: Context,
) {
    // sourceIdToSource is a LinkedHashMap to preserve insertion order.
    private val sourceIdToSource: LinkedHashMap<String, LocalAudioSource> =
        linkedMapOf(
            "nhk16" to NHK16AudioSource(),
            "shinmeikai8" to Shinmeikai8AudioSource(),
            "forvo" to ForvoAudioSource(),
            "jpod" to JPodAudioSource(),
            "jpod_alternate" to JPodAltAudioSource(),
        )

    private fun getDb(): SQLiteDatabase {
        // Reuse a single handle across requests instead of opening (and leaking) one per request;
        // see LocalAudioDatabase.
        val databaseFile = LocalAudioDatabase.resolveDatabaseFile(context)
        return LocalAudioDatabase.get(context, databaseFile.absolutePath)
    }

    fun getAudioSourcesHandleError(parameters: Map<String, List<String>>): NanoHTTPD.Response = getAudioSourcesHandleError(parameters, null)

    /**
     * @param urlKey when non-null, appended to the generated file URLs so a client that had to
     *   authenticate can also fetch the audio files themselves.
     */
    fun getAudioSourcesHandleError(
        parameters: Map<String, List<String>>,
        urlKey: String?,
    ): NanoHTTPD.Response {
        val term = getTerm(parameters)
        val reading = getReading(parameters)
        val sources = getSources(parameters)
        val users = getUser(parameters)

        val audioSourcesResult = ArrayList<Map<String, String>>()
        val args = ArrayList<String>()

        // Opens the database (creates it if it doesn't exist).
        val db = getDb()

        // Query generator based on the original plugin:
        // https://github.com/Aquafina-water-bottle/local-audio-yomichan/blob/master/plugin/db_utils.py
        var selection = "expression = ?\n" + "AND (reading IS NULL OR reading = ?)\n"
        args.add(term)
        args.add(reading)

        // Filters by sources if necessary.
        if (sources.size != sourceIdToSource.size) {
            val nQuestionMarks = Collections.nCopies(sources.size, "?").joinToString(",")
            selection += "AND (source in ($nQuestionMarks))\n"
            args.addAll(sources)
        }

        // Filters by speakers if necessary.
        if (users.isNotEmpty()) {
            val nQuestionMarks = Collections.nCopies(users.size, "?").joinToString(",")
            selection += "AND (speaker IS NULL or speaker in ($nQuestionMarks))\n"
            args.addAll(users)
        }

        // How the results are sorted in the resulting cursor: order by source.
        val sortOrder = StringBuilder("(CASE source ")
        for (index in sources.indices) {
            sortOrder.append("WHEN ? THEN ").append(index).append("\n")
            args.add(sources[index])
        }
        sortOrder.append(" END)\n")

        // Order by speakers if necessary.
        if (users.isNotEmpty()) {
            sortOrder.append(", (CASE speaker ")
            for (index in users.indices) {
                sortOrder.append("WHEN ? THEN ").append(index).append("\n")
                args.add(users[index])
            }
            sortOrder.append(" END)\n")
        }

        val queryString =
            "\n" + "SELECT * FROM entries WHERE (" + selection + ")\n" + "ORDER BY " + sortOrder + ", reading;"

        val entries = queryEntries(db, queryString, args)

        for (entry in entries) {
            val source = entry.source
            val file = entry.file

            val audioSource = sourceIdToSource[entry.source]
            if (audioSource == null) {
                Log.w("AnkiConnectAndroid", "Unknown audio source: $source")
                continue
            }

            val name = audioSource.getSourceName(entry)
            var url = audioSource.constructFileURL(file)
            if (urlKey != null) {
                url += "?key=$urlKey"
            }

            val audioSourceEntry = HashMap<String, String>()
            audioSourceEntry["name"] = name
            audioSourceEntry["url"] = url
            audioSourcesResult.add(audioSourceEntry)
        }

        val typeToken: Type = object : TypeToken<ArrayList<HashMap<String, String>>>() {}.type

        val response = JsonObject()
        response.addProperty("type", "audioSourceList")
        response.add("audioSources", Parser.gson.toJsonTree(audioSourcesResult, typeToken))

        return newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/json", Parser.gson.toJson(response))
    }

    private fun audioError(msg: String): NanoHTTPD.Response {
        Log.w("AnkiConnectAndroid", msg)
        // 400, mimics the Python script.
        return newFixedLengthResponse(NanoHTTPD.Response.Status.BAD_REQUEST, NanoHTTPD.MIME_PLAINTEXT, msg)
    }

    private fun getTerm(parameters: Map<String, List<String>>): String {
        val term = parameters["term"]
        if (!term.isNullOrEmpty()) {
            return term[0]
        }
        return parameters.getValue("expression")[0]
    }

    private fun getReading(parameters: Map<String, List<String>>): String = parameters.getValue("reading")[0]

    private fun getUser(parameters: Map<String, List<String>>): List<String> {
        val user = parameters["user"]
        return if (!user.isNullOrEmpty()) {
            user[0].split(",")
        } else {
            emptyList()
        }
    }

    private fun getSources(parameters: Map<String, List<String>>): List<String> {
        val sources = parameters["sources"]
        if (sources != null && sources.size == 1) {
            return sources[0].split(",")
        }
        // Default order.
        return ArrayList(sourceIdToSource.keys)
    }

    fun getAudioHandleError(
        source: String,
        path: String,
    ): NanoHTTPD.Response {
        if (!sourceIdToSource.containsKey(source)) {
            return audioError("Unknown source: $source")
        }

        val db = getDb()

        val pathDecoded =
            try {
                URLDecoder.decode(path, "UTF-8")
            } catch (_: Exception) {
                path
            }

        val data =
            queryAudioData(db, pathDecoded, source)
                ?: return audioError("No audio data for source '$source' and file '$pathDecoded'")

        // https://developer.mozilla.org/en-US/docs/Web/HTTP/Basics_of_HTTP/MIME_types/Common_types
        val mimeType =
            when {
                path.endsWith(".mp3") -> "audio/mpeg"
                path.endsWith(".aac") -> "audio/aac"
                path.endsWith(".m4a") -> "audio/mp4"
                path.endsWith(".ogg") || path.endsWith(".oga") || path.endsWith(".opus") -> "audio/ogg"
                path.endsWith(".flac") -> "audio/flac"
                path.endsWith(".wav") -> "audio/wav"
                else -> return audioError("File is not a supported audio file: $path")
            }

        return newFixedLengthResponse(
            NanoHTTPD.Response.Status.OK,
            mimeType,
            ByteArrayInputStream(data),
            data.size.toLong(),
        )
    }

    private fun queryEntries(
        db: SQLiteDatabase,
        query: String,
        args: List<String>,
    ): List<Entry> {
        val entries = ArrayList<Entry>()
        db.rawQuery(query, args.toTypedArray()).use { cursor ->
            val idIdx = cursor.getColumnIndex("id")
            val expressionIdx = cursor.getColumnIndex("expression")
            val readingIdx = cursor.getColumnIndex("reading")
            val sourceIdx = cursor.getColumnIndex("source")
            val speakerIdx = cursor.getColumnIndex("speaker")
            val displayIdx = cursor.getColumnIndex("display")
            val fileIdx = cursor.getColumnIndex("file")

            while (cursor.moveToNext()) {
                entries.add(
                    Entry(
                        id = if (idIdx >= 0) cursor.getInt(idIdx) else 0,
                        expression = if (expressionIdx >= 0) cursor.getString(expressionIdx) ?: "" else "",
                        reading = if (readingIdx >= 0) cursor.getString(readingIdx) else null,
                        source = if (sourceIdx >= 0) cursor.getString(sourceIdx) ?: "" else "",
                        speaker = if (speakerIdx >= 0) cursor.getString(speakerIdx) else null,
                        display = if (displayIdx >= 0) cursor.getString(displayIdx) else null,
                        file = if (fileIdx >= 0) cursor.getString(fileIdx) ?: "" else "",
                    ),
                )
            }
        }
        return entries
    }

    private fun queryAudioData(
        db: SQLiteDatabase,
        file: String,
        source: String,
    ): ByteArray? =
        db.rawQuery("SELECT data FROM android WHERE file = ? AND source = ?", arrayOf(file, source)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getBlob(0) else null
        }
}

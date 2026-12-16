package com.kamwithk.ankiconnectandroid.ankidroid_api

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.ichi2.anki.FlashCardsContract
import com.ichi2.anki.api.AddContentApi
import com.kamwithk.ankiconnectandroid.R
import com.kamwithk.ankiconnectandroid.request_parsers.MediaRequest
import com.kamwithk.ankiconnectandroid.request_parsers.NoteRequest
import java.io.IOException
import java.util.Locale

class IntegratedAPI(
    private val context: Context,
) {
    val deckAPI = DeckAPI(context)
    val modelAPI = ModelAPI(context)
    val noteAPI = NoteAPI(context)
    val cardAPI = CardAPI(context, noteAPI, modelAPI, deckAPI)
    val mediaAPI = MediaAPI(context)
    private val api = AddContentApi(context)

    @Throws(Exception::class)
    fun canAddNotes(notesToTest: ArrayList<NoteRequest>): ArrayList<Boolean> {
        if (notesToTest.isEmpty()) {
            return ArrayList()
        }

        val noteOptions = notesToTest[0].options ?: throw Exception("missing note options")
        val checksums = ArrayList<Long>(notesToTest.size)
        val canAddNote = ArrayList<Boolean>(notesToTest.size)

        // If duplicate scope is "deck" or "deck root", extra information is needed to figure out
        // whether the DID matches. For "deck root" the children are included.
        val deckIds = HashSet<Long>()
        val deckNamesToIds = deckAPI.deckNamesAndIds()
        var deckName = noteOptions.deckName
        if (deckName == null) {
            // Deck, not root.
            deckName = notesToTest[0].deckName
            deckNamesToIds[deckName]?.let { deckIds.add(it) }
        } else {
            for (name in deckNamesToIds.keys) {
                if (name.contains(deckName)) {
                    deckNamesToIds[name]?.let { deckIds.add(it) }
                }
            }
        }

        for (note in notesToTest) {
            checksums.add(Utility.getFieldChecksum(note.fieldValue))
        }

        // If duplicates are allowed, just need to see if they are valid notes (checksum != 0).
        if (noteOptions.allowDuplicate) {
            for (checksum in checksums) {
                canAddNote.add(checksum != 0L)
            }
            return canAddNote
        }

        // Grab the note options and model for the first note and assume the rest are the same.
        // This is true for Yomitan but might not be for other applications.
        val modelName = notesToTest[0].modelName
        val modelId = modelAPI.modelNamesAndIds(0)[modelName]

        var selectionQuery = ""
        if (!noteOptions.checkAllModels) {
            selectionQuery = String.format(Locale.US, "%s=%d and ", FlashCardsContract.Note.MID, modelId)
        }
        selectionQuery +=
            String.format(
                Locale.US,
                "%s in (%s)",
                FlashCardsContract.Note.CSUM,
                TextUtils.join(",", checksums),
            )

        val cursor =
            context.contentResolver.query(
                FlashCardsContract.Note.CONTENT_URI_V2,
                NOTE_PROJECTION,
                selectionQuery,
                null,
                null,
            )

        if (cursor == null || cursor.count == 0) {
            for (index in notesToTest.indices) {
                canAddNote.add(true)
            }
            cursor?.close()
        } else {
            val queryChecksums =
                findChecksumsInQuery(
                    cursor,
                    noteOptions.duplicateScope == "deck",
                    deckIds,
                )

            for (checksum in checksums) {
                canAddNote.add(!queryChecksums.contains(checksum))
            }
        }

        return canAddNote
    }

    private fun findChecksumsInQuery(
        cursor: Cursor,
        isDuplicateScopeDeck: Boolean,
        deckIds: Set<Long>,
    ): LinkedHashSet<Long> {
        val queryChecksums = LinkedHashSet<Long>()

        cursor.use {
            while (it.moveToNext()) {
                // Build the list of CSUM. If an entry is also in checksums we have a duplicate; if
                // the scope is "deck", these duplicates need to be checked against the deck again.
                val idIdx = it.getColumnIndexOrThrow(FlashCardsContract.Note._ID)
                val csumIdx = it.getColumnIndexOrThrow(FlashCardsContract.Note.CSUM)

                val queryNid = it.getLong(idIdx)
                val queryCsum = it.getLong(csumIdx)

                if (!isDuplicateScopeDeck || isNoteInDeck(queryNid, deckIds)) {
                    queryChecksums.add(queryCsum)
                }
            }
        }

        return queryChecksums
    }

    private fun isNoteInDeck(
        noteId: Long,
        deckIds: Set<Long>,
    ): Boolean {
        // Search all cards with the same note ID and see if they exist in one of the decks.
        val noteUri = Uri.withAppendedPath(FlashCardsContract.Note.CONTENT_URI, noteId.toString())
        val cardUri = Uri.withAppendedPath(noteUri, "cards")
        val cardCursor = context.contentResolver.query(cardUri, CARD_PROJECTION, null, null, null)

        cardCursor?.use {
            while (it.moveToNext()) {
                val didIdx = it.getColumnIndexOrThrow(FlashCardsContract.Card.DECK_ID)
                if (deckIds.contains(it.getLong(didIdx))) {
                    return true
                }
            }
        }
        return false
    }

    @Throws(Exception::class)
    fun canAddNotesWithErrorDetail(notesToTest: ArrayList<NoteRequest>): List<CanAddWithError> {
        val canAddWithErrorList = ArrayList<CanAddWithError>()
        for (canAdd in canAddNotes(notesToTest)) {
            canAddWithErrorList.add(
                if (canAdd) CanAddWithError(true, null) else CanAddWithError(false, CAN_ADD_ERROR_REASON),
            )
        }
        return canAddWithErrorList
    }

    /**
     * Add flashcards to AnkiDroid through the instant add API.
     *
     * @param data Map of (field name, field value) pairs
     * @return The id of the note added
     */
    @Throws(Exception::class)
    fun addNote(
        data: Map<String, String>,
        deckName: String,
        modelName: String,
        tags: Set<String>?,
    ): Long? {
        val deckId = deckAPI.getDeckID(deckName)
        val modelId = modelAPI.getModelID(modelName, data.size)
        val noteId = noteAPI.addNote(data, deckId, modelId, tags)

        if (noteId != null) {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(context, context.getString(R.string.toast_card_added), Toast.LENGTH_SHORT).show()
            }
            return noteId
        }

        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, context.getString(R.string.toast_card_add_failed), Toast.LENGTH_SHORT).show()
        }
        throw Exception("Couldn't add note")
    }

    /**
     * Adds the media to the collection and updates noteValues.
     *
     * @param noteValues Map from field name to field value
     */
    @Throws(Exception::class)
    fun addMedia(
        noteValues: MutableMap<String, String>,
        mediaRequests: List<MediaRequest>,
    ) {
        for (media in mediaRequests) {
            // storeMediaFile() doesn't store under the passed-in filename; use the returned one.
            val storedFilename =
                when {
                    media.data != null -> mediaAPI.storeMediaFile(media.filename, media.data!!)

                    media.url != null -> mediaAPI.downloadAndStoreBinaryFile(media.filename, media.url!!)

                    else -> throw Exception(
                        "You must provide a \"data\" or \"url\" field. Note that \"path\" is currently " +
                            "not supported on AnkiConnectAndroid.",
                    )
                }

            val enclosedFilename =
                when (media.mediaType) {
                    MediaRequest.MediaType.AUDIO, MediaRequest.MediaType.VIDEO -> "[sound:$storedFilename]"
                    MediaRequest.MediaType.PICTURE -> "<img src=\"$storedFilename\">"
                }

            for (field in media.fields) {
                val existingValue = noteValues[field]
                noteValues[field] =
                    if (existingValue == null) {
                        enclosedFilename
                    } else {
                        existingValue + enclosedFilename
                    }
            }
        }
    }

    @Throws(Exception::class)
    fun updateNoteFields(
        noteId: Long,
        newFields: Map<String, String>,
        mediaRequests: ArrayList<MediaRequest>,
    ) {
        /*
         * Fields is an incomplete list of fields, and the Anki API expects the passed-in field list
         * to be complete. So get the existing fields and only update them if present in the request.
         * Also reverse-map each media file back to the field it will be included in and append it
         * enclosed in either <img> or [sound:].
         */
        val modelId = noteAPI.getNoteModelId(noteId) ?: throw Exception("Couldn't get model ID")
        val modelFieldNames = modelAPI.modelFieldNames(modelId) ?: throw Exception("Couldn't get fields")
        val originalFields = noteAPI.getNoteFields(noteId)

        val cardFields = HashMap<String, String>()
        for (index in modelFieldNames.indices) {
            val fieldName = modelFieldNames[index]
            val newValue = newFields[fieldName]
            when {
                newValue != null -> cardFields[fieldName] = newValue

                // AnkiDroid's getFields() won't return empty fields at the end of the array, so
                // originalFields may contain fewer fields than modelFieldNames.
                originalFields.size >= index + 1 -> cardFields[fieldName] = originalFields[index]

                else -> cardFields[fieldName] = ""
            }
        }

        addMedia(cardFields, mediaRequests)
        noteAPI.updateNoteFields(noteId, cardFields)
    }

    @Throws(IOException::class)
    fun storeMediaFile(binaryFile: BinaryFile): String = mediaAPI.storeMediaFile(binaryFile.filename, binaryFile.data)

    fun guiBrowse(query: String): ArrayList<Long> {
        // AnkiDroid's documented deep link (anki://x-callback-url/browser) always scopes the search
        // to the last selected deck, so a note added to a different deck looks like it does not
        // exist. Where AnkiDroid exports CardBrowser (up to at least 2.24.x), launch it directly
        // with all_decks=true. Newer AnkiDroid keeps CardBrowser unexported, so fall back to the
        // deep link in that case.
        val browserIntent =
            Intent().apply {
                setClassName("com.ichi2.anki", "com.ichi2.anki.CardBrowser")
                putExtra("search_query", query)
                putExtra("all_decks", true)
                applyBrowseFlags(this)
            }
        try {
            context.startActivity(browserIntent)
            return ArrayList()
        } catch (_: ActivityNotFoundException) {
            // Fall through to the public deep link.
        } catch (_: SecurityException) {
            // Fall through to the public deep link.
        }

        // https://github.com/ankidroid/Anki-Android/pull/11899
        val webpage =
            Uri
                .parse("anki://x-callback-url/browser")
                .buildUpon()
                .appendQueryParameter("search", query)
                .build()
        val webIntent =
            Intent(Intent.ACTION_VIEW, webpage).apply {
                setPackage("com.ichi2.anki")
                applyBrowseFlags(this)
            }
        context.startActivity(webIntent)

        // The result doesn't seem to be used by Yomichan at all, so it can be safely ignored.
        return ArrayList()
    }

    private fun applyBrowseFlags(intent: Intent) {
        // FLAG_ACTIVITY_NEW_TASK is needed to display the intent from a different app.
        // FLAG_ACTIVITY_CLEAR_TOP and FLAG_ACTIVITY_TASK_ON_HOME avoid a long chain of activities
        // within AnkiDroid (browser <- word <- browser <- ...). CLEAR_TOP also lets the browser
        // window refresh with the new word if AnkiDroid was already on the card browser activity.
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_TASK_ON_HOME
    }

    /** One entry of `canAddNotesWithErrorDetail`. Field names are the JSON keys. */
    data class CanAddWithError(
        val canAdd: Boolean,
        val error: String?,
    )

    companion object {
        // From the anki-connect repo.
        private const val CAN_ADD_ERROR_REASON = "cannot create note because it is a duplicate"

        private val NOTE_PROJECTION = arrayOf(FlashCardsContract.Note._ID, FlashCardsContract.Note.CSUM)
        private val CARD_PROJECTION = arrayOf(FlashCardsContract.Card.DECK_ID)

        fun authenticate(context: Context) {
            val permission = ContextCompat.checkSelfPermission(context, AddContentApi.READ_WRITE_PERMISSION)
            if (permission != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    context as Activity,
                    arrayOf(AddContentApi.READ_WRITE_PERMISSION),
                    0,
                )
            }
        }
    }
}

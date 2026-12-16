package com.kamwithk.ankiconnectandroid.ankidroid_api

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.text.TextUtils
import com.ichi2.anki.FlashCardsContract
import com.ichi2.anki.api.AddContentApi
import java.util.Collections

class NoteAPI(
    private val context: Context,
) {
    private val resolver = context.contentResolver
    private val api = AddContentApi(context)

    /** Adds flashcards to AnkiDroid through the instant-add API. */
    @Throws(Exception::class)
    fun addNote(
        data: Map<String, String>,
        deckId: Long,
        modelId: Long,
        tags: Set<String>?,
    ): Long? {
        val allFieldNames = api.getFieldList(modelId) ?: throw Exception("Couldn't get fields")

        // Get list in correct order.
        val fields = Array(allFieldNames.size) { index -> data[allFieldNames[index]] ?: "" }
        return api.addNote(modelId, deckId, fields, tags ?: emptySet())
    }

    @Throws(Exception::class)
    fun getNoteFields(noteId: Long): Array<String> = (api.getNote(noteId) ?: throw Exception("note was not found: $noteId")).getFields()

    @Throws(Exception::class)
    fun updateNoteFields(
        noteId: Long,
        data: Map<String, String>,
    ): Boolean {
        val modelId = getNoteModelId(noteId)
        val allFieldNames =
            api.getFieldList(modelId ?: throw Exception("Couldn't get fields"))
                ?: throw Exception("Couldn't get fields")

        // Get list in correct order.
        val fields = Array(data.size) { index -> data[allFieldNames[index]] ?: "" }
        return api.updateNoteFields(noteId, fields)
    }

    fun getNoteModelId(noteId: Long): Long? {
        // Manually queries the note with a specific projection to get the model ID.
        val noteUri = Uri.withAppendedPath(FlashCardsContract.Note.CONTENT_URI, noteId.toString())
        val cursor = resolver.query(noteUri, MODEL_PROJECTION, null, null, null) ?: return null
        try {
            if (!cursor.moveToNext()) {
                return null
            }
            val index = cursor.getColumnIndexOrThrow(FlashCardsContract.Note.MID)
            return cursor.getLong(index)
        } finally {
            cursor.close()
        }
    }

    /**
     * Reads a note's tags as the single space-separated string AnkiDroid stores.
     *
     * @throws Exception when the note does not exist
     */
    @Throws(Exception::class)
    fun getNoteTags(noteId: Long): String {
        resolver.query(noteUri(noteId), NOTE_TAGS_PROJECTION, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                throw Exception("note was not found: $noteId")
            }
            return cursor.getString(0) ?: ""
        }
        throw Exception("note was not found: $noteId")
    }

    /**
     * Replaces a note's tags. The provider only accepts `FLDS` and `TAGS` on note updates, so this
     * writes exactly one column.
     */
    @Throws(Exception::class)
    fun updateNoteTags(
        noteId: Long,
        tags: String,
    ) {
        val values = ContentValues().apply { put(FlashCardsContract.Note.TAGS, tags) }
        val updated = resolver.update(noteUri(noteId), values, null, null)
        if (updated <= 0) {
            throw Exception("note was not found: $noteId")
        }
    }

    /** Adds tags to each note, keeping the existing ones. */
    @Throws(Exception::class)
    fun addTags(
        noteIds: ArrayList<Long>,
        tags: String,
    ) {
        for (noteId in noteIds) {
            updateNoteTags(noteId, TagUtils.mergeTags(getNoteTags(noteId), tags))
        }
    }

    /** Removes the given tags from each note; other tags are left untouched. */
    @Throws(Exception::class)
    fun removeTags(
        noteIds: ArrayList<Long>,
        tags: String,
    ) {
        for (noteId in noteIds) {
            updateNoteTags(noteId, TagUtils.subtractTags(getNoteTags(noteId), tags))
        }
    }

    /** Returns every distinct tag in the collection, sorted. */
    fun getTags(): ArrayList<String> {
        val tagStrings = ArrayList<String?>()
        resolver.query(FlashCardsContract.Note.CONTENT_URI, NOTE_TAGS_PROJECTION, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                tagStrings.add(cursor.getString(0))
            }
        }
        return ArrayList(TagUtils.collectSorted(tagStrings))
    }

    /** Deletes notes (and their cards). AnkiDroid removes them for real, not just from a deck. */
    @Throws(Exception::class)
    fun deleteNotes(noteIds: ArrayList<Long>) {
        for (noteId in noteIds) {
            val deleted = resolver.delete(noteUri(noteId), null, null)
            if (deleted <= 0) {
                throw Exception("note was not found: $noteId")
            }
        }
    }

    fun findNotes(query: String): ArrayList<Long> {
        val noteIds = ArrayList<Long>()
        resolver.query(FlashCardsContract.Note.CONTENT_URI, NOTE_ID_PROJECTION, query, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                noteIds.add(cursor.getLong(0))
            }
        }
        return noteIds
    }

    @Throws(Exception::class)
    fun notesInfo(noteIds: ArrayList<Long>): List<NoteInfo>? {
        val notesInfoList = ArrayList<NoteInfo>()
        val nidQuery = "nid:" + TextUtils.join(",", noteIds)
        val cache = HashMap<Long, Model>()

        val cursor =
            resolver.query(
                FlashCardsContract.Note.CONTENT_URI,
                NOTES_INFO_PROJECTION,
                nidQuery,
                null,
                null,
                null,
            ) ?: return null

        cursor.use {
            while (it.moveToNext()) {
                val idIdx = it.getColumnIndexOrThrow(FlashCardsContract.Note._ID)
                val midIdx = it.getColumnIndexOrThrow(FlashCardsContract.Note.MID)
                val tagsIdx = it.getColumnIndexOrThrow(FlashCardsContract.Note.TAGS)
                val fldsIdx = it.getColumnIndexOrThrow(FlashCardsContract.Note.FLDS)

                val id = it.getLong(idIdx)
                val mid = it.getLong(midIdx)
                val tags = (Utility.splitTags(it.getString(tagsIdx)) ?: emptyArray()).toList()
                val fieldValues = Utility.splitFields(it.getString(fldsIdx)) ?: emptyArray()

                val model =
                    cache[mid] ?: run {
                        val fieldNames = api.getFieldList(mid) ?: emptyArray()
                        val modelName = api.getModelName(mid) ?: ""
                        Model(mid, modelName, fieldNames).also { created -> cache[mid] = created }
                    }

                val fields = HashMap<String, NoteInfoField>()
                val fieldNames = model.fieldNames
                for (index in fieldNames.indices) {
                    fields[fieldNames[index]] = NoteInfoField(fieldValues.getOrElse(index) { "" }, index)
                }
                // AnkiDroid does not expose real card IDs to third-party apps, so Yomitan gets an
                // empty (but non-null) list. It must not be null: Gson serializes nulls here, which
                // Yomitan rejects.
                notesInfoList.add(NoteInfo(id, model.modelName, tags, Collections.emptyList(), fields))
            }
        }
        return notesInfoList
    }

    private fun noteUri(noteId: Long): Uri = Uri.withAppendedPath(FlashCardsContract.Note.CONTENT_URI, noteId.toString())

    /** One field value plus its position in the note type. Field names are the JSON keys. */
    data class NoteInfoField(
        val value: String,
        val order: Int,
    )

    /** AnkiConnect-shaped note information. Field names are the JSON keys. */
    data class NoteInfo(
        val noteId: Long,
        val modelName: String,
        val tags: List<String>,
        val cards: List<Long>,
        val fields: Map<String, NoteInfoField>,
    )

    private data class Model(
        val modelId: Long,
        val modelName: String,
        val fieldNames: Array<String>,
    )

    companion object {
        private val MODEL_PROJECTION = arrayOf(FlashCardsContract.Note.MID)
        private val NOTE_ID_PROJECTION = arrayOf(FlashCardsContract.Note._ID)
        private val NOTES_INFO_PROJECTION =
            arrayOf(
                FlashCardsContract.Note._ID,
                FlashCardsContract.Note.MID,
                FlashCardsContract.Note.TAGS,
                FlashCardsContract.Note.FLDS,
            )
        private val NOTE_TAGS_PROJECTION = arrayOf(FlashCardsContract.Note.TAGS)

        @Suppress("unused")
        internal fun escapeQueryStr(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }
}

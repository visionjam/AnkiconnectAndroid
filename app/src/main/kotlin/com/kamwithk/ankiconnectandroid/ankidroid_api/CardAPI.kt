package com.kamwithk.ankiconnectandroid.ankidroid_api

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import com.ichi2.anki.FlashCardsContract
import com.ichi2.anki.api.AddContentApi

/**
 * Implements the card-level AnkiConnect actions against AnkiDroid's content provider.
 *
 * <p>Unlike the older upstream fork, this version uses the real card IDs exposed by the `cards`
 * route ([FlashCardsContract.Card._ID]) instead of synthesising `noteId << 10 | ord`. The
 * provider's `cards` query accepts Anki search syntax and returns the same IDs Anki desktop uses.
 */
class CardAPI(
    context: Context,
    private val noteAPI: NoteAPI,
    private val modelAPI: ModelAPI,
    private val deckAPI: DeckAPI,
) {
    private val resolver: ContentResolver = context.contentResolver
    private val api = AddContentApi(context)

    /**
     * Returns the real card IDs matching an Anki search query.
     *
     * <p>The provider runs `col.findCards(query)` for the `cards` route and accepts Anki search
     * syntax (not SQL). Note that the provider renders every matching card even when only `_id` is
     * requested, so very broad queries are slower than on desktop.
     */
    fun findCards(query: String): ArrayList<Long> {
        val cardIds = ArrayList<Long>()
        resolver.query(FlashCardsContract.Card.CONTENT_URI, CARD_ID_PROJECTION, query, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                cardIds.add(cursor.getLong(0))
            }
        }
        return cardIds
    }

    /**
     * Returns AnkiConnect-shaped card information for the given card IDs.
     *
     * <p>Unknown card IDs are skipped (matching the desktop behaviour of only reporting cards that
     * still exist).
     */
    @Throws(Exception::class)
    fun cardsInfo(cardIds: ArrayList<Long>): ArrayList<CardInfo> {
        val result = ArrayList<CardInfo>()
        if (cardIds.isEmpty()) {
            return result
        }

        val noteIds = ArrayList<Long>()
        val rows = ArrayList<CardRow>()
        for (cardId in cardIds) {
            val row =
                try {
                    readCardRow(cardId)
                } catch (_: IllegalArgumentException) {
                    // AnkiDroid throws for an unknown card id; AnkiConnect only reports existing cards.
                    null
                }
            if (row != null) {
                rows.add(row)
                noteIds.add(row.noteId)
            }
        }

        val notes = HashMap<Long, NoteAPI.NoteInfo>()
        val noteInfos = if (noteIds.isEmpty()) null else noteAPI.notesInfo(noteIds)
        noteInfos?.forEach { notes[it.noteId] = it }

        val deckNames = HashMap<Long, String?>()
        val modelCss = HashMap<String, String>()

        for (row in rows) {
            val noteInfo = notes[row.noteId]
            val modelName = noteInfo?.modelName
            val fields = noteInfo?.fields ?: emptyMap()

            var deckName = deckNames[row.deckId]
            if (deckName == null && !deckNames.containsKey(row.deckId)) {
                deckName =
                    try {
                        api.getDeckName(row.deckId)
                    } catch (_: Exception) {
                        null
                    }
                deckNames[row.deckId] = deckName
            }

            var css = ""
            if (modelName != null) {
                css = modelCss[modelName] ?: run {
                    val computed =
                        try {
                            modelAPI.modelStyling(modelAPI.getModelID(modelName, 0))
                        } catch (_: Exception) {
                            ""
                        }
                    modelCss[modelName] = computed
                    computed
                }
            }

            result.add(
                CardInfo(
                    row.cardId,
                    row.noteId,
                    row.ord,
                    row.ord,
                    deckName,
                    modelName,
                    fields,
                    row.question,
                    row.answer,
                    css,
                    row.factor,
                    row.interval,
                    row.type,
                    row.queue,
                    row.due,
                    row.reps,
                    row.lapses,
                    row.left,
                ),
            )
        }

        return result
    }

    /** Suspends every given (real) card ID. Returns true only if every card was suspended. */
    fun suspendCards(cardIds: ArrayList<Long>): Boolean {
        var allSuspended = true
        for (cardId in cardIds) {
            try {
                val ref = readCardRef(cardId)
                if (ref == null) {
                    allSuspended = false
                    continue
                }
                val values =
                    ContentValues().apply {
                        put(FlashCardsContract.ReviewInfo.NOTE_ID, ref.noteId)
                        put(FlashCardsContract.ReviewInfo.CARD_ORD, ref.ord)
                        put(FlashCardsContract.ReviewInfo.SUSPEND, 1)
                    }
                val updated = resolver.update(FlashCardsContract.ReviewInfo.CONTENT_URI, values, null, null)
                allSuspended = allSuspended && updated > 0
            } catch (_: Exception) {
                allSuspended = false
            }
        }
        return allSuspended
    }

    /** Reports whether each given card is suspended (queue `-1`). */
    fun areSuspended(cardIds: ArrayList<Long>): ArrayList<Boolean> {
        val suspended = ArrayList<Boolean>(cardIds.size)
        for (cardId in cardIds) {
            var isSuspended = false
            try {
                val cardUri = Uri.withAppendedPath(FlashCardsContract.Card.CONTENT_URI, cardId.toString())
                resolver.query(cardUri, arrayOf(FlashCardsContract.Card.RAW_QUEUE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        isSuspended = cursor.getInt(0) == -1
                    }
                }
            } catch (_: Exception) {
                isSuspended = false
            }
            suspended.add(isSuspended)
        }
        return suspended
    }

    /**
     * Moves every given card into `deckName`.
     *
     * <p>AnkiDroid only allows card-level updates of `DECK_ID` and `FLAGS`, and refuses filtered
     * decks.
     */
    @Throws(Exception::class)
    fun changeDeck(
        cardIds: ArrayList<Long>,
        deckName: String,
    ) {
        val deckId = deckAPI.getDeckID(deckName)
        for (cardId in cardIds) {
            val ref = readCardRef(cardId) ?: throw Exception("card was not found: $cardId")

            val values = ContentValues().apply { put(FlashCardsContract.Card.DECK_ID, deckId) }
            val updated = resolver.update(cardUri(ref.noteId, ref.ord), values, null, null)
            if (updated <= 0) {
                throw Exception("card was not found: $cardId")
            }
        }
    }

    private fun readCardRow(cardId: Long): CardRow? {
        val cardUri = Uri.withAppendedPath(FlashCardsContract.Card.CONTENT_URI, cardId.toString())
        resolver.query(cardUri, CARD_INFO_PROJECTION, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                return null
            }
            return CardRow(
                cardId = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card._ID)),
                noteId = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.NOTE_ID)),
                ord = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.CARD_ORD)),
                deckId = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.DECK_ID)),
                question = cursor.getString(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.QUESTION)),
                answer = cursor.getString(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.ANSWER)),
                queue = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.RAW_QUEUE)),
                due = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.RAW_DUE)),
                interval = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.INTERVAL)),
                factor = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.RAW_SM2_FACTOR)),
                reps = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.REPS)),
                lapses = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.LAPSES)),
                left = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.RAW_LEFT)),
                type = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.TYPE)),
            )
        }
        return null
    }

    private fun readCardRef(cardId: Long): CardRef? {
        val cardUri = Uri.withAppendedPath(FlashCardsContract.Card.CONTENT_URI, cardId.toString())
        resolver.query(cardUri, CARD_NOTE_PROJECTION, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) {
                return null
            }
            return CardRef(
                noteId = cursor.getLong(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.NOTE_ID)),
                ord = cursor.getInt(cursor.getColumnIndexOrThrow(FlashCardsContract.Card.CARD_ORD)),
            )
        }
        return null
    }

    private fun cardUri(
        noteId: Long,
        ord: Int,
    ): Uri =
        Uri.withAppendedPath(
            Uri.withAppendedPath(
                Uri.withAppendedPath(FlashCardsContract.Note.CONTENT_URI, noteId.toString()),
                "cards",
            ),
            ord.toString(),
        )

    private data class CardRow(
        val cardId: Long,
        val noteId: Long,
        val ord: Int,
        val deckId: Long,
        val question: String?,
        val answer: String?,
        val queue: Int,
        val due: Long,
        val interval: Long,
        val factor: Int,
        val reps: Int,
        val lapses: Int,
        val left: Int,
        val type: Int,
    )

    private data class CardRef(
        val noteId: Long,
        val ord: Int,
    )

    /** AnkiConnect-compatible card information object. Field names are the JSON keys. */
    data class CardInfo(
        val cardId: Long,
        val note: Long,
        val ord: Int,
        val fieldOrder: Int,
        val deckName: String?,
        val modelName: String?,
        val fields: Map<String, NoteAPI.NoteInfoField>,
        val question: String?,
        val answer: String?,
        val css: String,
        val factor: Int,
        val interval: Long,
        val type: Int,
        val queue: Int,
        val due: Long,
        val reps: Int,
        val lapses: Int,
        val left: Int,
        val mod: Long = 0,
    )

    companion object {
        private val CARD_ID_PROJECTION = arrayOf(FlashCardsContract.Card._ID)
        private val CARD_NOTE_PROJECTION =
            arrayOf(
                FlashCardsContract.Card.NOTE_ID,
                FlashCardsContract.Card.CARD_ORD,
            )
        private val CARD_INFO_PROJECTION =
            arrayOf(
                FlashCardsContract.Card._ID,
                FlashCardsContract.Card.NOTE_ID,
                FlashCardsContract.Card.CARD_ORD,
                FlashCardsContract.Card.DECK_ID,
                FlashCardsContract.Card.QUESTION,
                FlashCardsContract.Card.ANSWER,
                FlashCardsContract.Card.RAW_QUEUE,
                FlashCardsContract.Card.RAW_DUE,
                FlashCardsContract.Card.INTERVAL,
                FlashCardsContract.Card.RAW_SM2_FACTOR,
                FlashCardsContract.Card.REPS,
                FlashCardsContract.Card.LAPSES,
                FlashCardsContract.Card.RAW_LEFT,
                FlashCardsContract.Card.TYPE,
            )
    }
}

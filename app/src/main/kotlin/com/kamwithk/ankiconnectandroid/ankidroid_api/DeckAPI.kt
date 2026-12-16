package com.kamwithk.ankiconnectandroid.ankidroid_api

import android.content.Context
import com.google.gson.annotations.SerializedName
import com.ichi2.anki.FlashCardsContract
import com.ichi2.anki.api.AddContentApi
import org.json.JSONException

class DeckAPI(
    context: Context,
) {
    private val api = AddContentApi(context)
    private val resolver = context.contentResolver

    @Throws(Exception::class)
    fun deckNames(): Array<String> {
        val decks = api.deckList ?: throw Exception("Couldn't get deck names")
        return decks.values.toTypedArray()
    }

    @Throws(Exception::class)
    fun deckNamesAndIds(): Map<String, Long> {
        val temporary = api.deckList ?: throw Exception("Couldn't get deck names and IDs")
        val decks = HashMap<String, Long>()
        // Reverse the map to get entries of (name, id).
        for ((id, name) in temporary) {
            decks[name] = id
        }
        return decks
    }

    @Throws(Exception::class)
    fun getDeckID(name: String): Long {
        for ((deckName, id) in deckNamesAndIds()) {
            if (deckName.equals(name, ignoreCase = true)) {
                return id
            }
        }
        throw Exception("Couldn't get deck ID")
    }

    /** Creates a deck and returns its ID. AnkiDroid rejects duplicate or invalid names. */
    @Throws(Exception::class)
    fun addDeck(name: String): Long = api.addNewDeck(name) ?: throw Exception("Couldn't create deck: $name")

    /**
     * Returns due counts for one deck.
     *
     * <p>AnkiDroid's provider exposes [FlashCardsContract.Deck.DECK_COUNTS] as a JSON array in the
     * order `[learning, review, new]`. The counts include subdecks, like the deck picker.
     *
     * <p>`total_in_deck` is the number of cards Anki reports for the deck. The provider has no
     * direct "count cards in deck" route, so this uses the Anki search `deck:"name"` and falls back
     * to the due-count sum when the search returns nothing.
     */
    @Throws(Exception::class)
    fun deckStats(deckName: String): DeckStats {
        val deckId = getDeckID(deckName)

        var learning = 0
        var review = 0
        var newCount = 0
        try {
            val cursor =
                resolver.query(
                    FlashCardsContract.Deck.CONTENT_ALL_URI,
                    DECK_STATS_PROJECTION,
                    null,
                    null,
                    null,
                ) ?: throw Exception("Couldn't get decks")
            try {
                val nameIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.Deck.DECK_NAME)
                val countsIdx = cursor.getColumnIndexOrThrow(FlashCardsContract.Deck.DECK_COUNTS)

                while (cursor.moveToNext()) {
                    if (!deckName.equals(cursor.getString(nameIdx), ignoreCase = true)) {
                        continue
                    }
                    val countsJson = cursor.getString(countsIdx) ?: break
                    val counts = org.json.JSONArray(countsJson)
                    learning = counts.optInt(0)
                    review = counts.optInt(1)
                    newCount = counts.optInt(2)
                    break
                }
            } finally {
                cursor.close()
            }
        } catch (e: JSONException) {
            throw Exception("Couldn't read deck counts: ${e.message}")
        }

        var totalInDeck = countCardsInDeck(deckName)
        if (totalInDeck == 0L) {
            totalInDeck = (learning + review + newCount).toLong()
        }

        return DeckStats(deckId, deckName, newCount, learning, review, totalInDeck)
    }

    private fun countCardsInDeck(deckName: String): Long {
        val escaped = deckName.replace("\\", "\\\\").replace("\"", "\\\"")
        return try {
            resolver
                .query(
                    FlashCardsContract.Card.CONTENT_URI,
                    arrayOf(FlashCardsContract.Card._ID),
                    "deck:\"$escaped\"",
                    null,
                    null,
                )?.use { it.count.toLong() } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    /** AnkiConnect-compatible `deckStats` payload. Field names are the JSON keys. */
    data class DeckStats(
        @SerializedName("deck_id") val deckId: Long,
        @SerializedName("name") val name: String,
        @SerializedName("new_count") val newCount: Int,
        @SerializedName("learn_count") val learnCount: Int,
        @SerializedName("review_count") val reviewCount: Int,
        @SerializedName("total_in_deck") val totalInDeck: Long,
    )

    companion object {
        private val DECK_STATS_PROJECTION =
            arrayOf(
                FlashCardsContract.Deck.DECK_NAME,
                FlashCardsContract.Deck.DECK_ID,
                FlashCardsContract.Deck.DECK_COUNTS,
            )
    }
}

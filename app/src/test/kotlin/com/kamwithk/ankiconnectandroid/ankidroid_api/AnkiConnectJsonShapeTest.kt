package com.kamwithk.ankiconnectandroid.ankidroid_api

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the JSON shape AnkiConnect clients expect from `cardsInfo` and `deckStats`. Gson
 * serialises private fields, so renaming a property silently changes the wire format.
 */
class AnkiConnectJsonShapeTest {
    @Test
    fun cardInfoUsesAnkiConnectKeys() {
        val fields = linkedMapOf("Front" to NoteAPI.NoteInfoField("hello", 0))

        val info =
            CardAPI.CardInfo(
                111L,
                222L,
                0,
                0,
                "Default",
                "Basic",
                fields,
                "<b>hello</b>",
                "<i>world</i>",
                ".card{}",
                2500,
                12L,
                2,
                2,
                180L,
                5,
                1,
                0,
            )

        val json = JsonParser.parseString(Gson().toJson(info)).asJsonObject

        assertTrue(json.has("cardId"))
        assertTrue(json.has("note"))
        assertTrue(json.has("ord"))
        assertTrue(json.has("fieldOrder"))
        assertTrue(json.has("fields"))
        assertTrue(json.has("question"))
        assertTrue(json.has("answer"))
        assertTrue(json.has("modelName"))
        assertTrue(json.has("deckName"))
        assertTrue(json.has("queue"))
        assertTrue(json.has("due"))
        assertTrue(json.has("interval"))
        assertTrue(json.has("factor"))
        assertTrue(json.has("reps"))
        assertTrue(json.has("lapses"))
        assertTrue(json.has("left"))
        assertFalse("deckId is not part of AnkiConnect's cardsInfo", json.has("deckId"))
    }

    @Test
    fun deckStatsUsesAnkiConnectKeys() {
        val stats = DeckAPI.DeckStats(1L, "Default", 3, 2, 1, 42L)

        val json = JsonParser.parseString(Gson().toJson(stats)).asJsonObject

        assertTrue(json.has("deck_id"))
        assertTrue(json.has("name"))
        assertTrue(json.has("new_count"))
        assertTrue(json.has("learn_count"))
        assertTrue(json.has("review_count"))
        assertTrue(json.has("total_in_deck"))
    }
}
